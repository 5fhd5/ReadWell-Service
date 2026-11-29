package io.github.readwell.cli

import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookListResponse
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.HealthResponse
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatisticsResponse
import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.ActivityKind
import io.github.readwell.shared.ActivityListResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RemoteGatewayTest {
    @Test
    fun `deserializes list contract from service`() {
        val engine = MockEngine {
            respond(
                content = Json.encodeToString(BookListResponse(listOf(BOOK), 1)),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        client(engine).use { gateway ->
            assertEquals(BOOK, gateway.list(null, Priority.HIGH, BookSort.PRIORITY).single())
        }
    }

    @Test
    fun `maps HTTP error response to API failure`() {
        val engine = MockEngine {
            respond(
                content = """
                    {"code":"BOOK_NOT_FOUND","message":"Missing","details":{},"requestId":"req-1"}
                """.trimIndent(),
                status = HttpStatusCode.NotFound,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        client(engine).use { gateway ->
            val error = assertFailsWith<ApiFailure> { gateway.show("missing") }
            assertEquals(404, error.statusCode)
            assertEquals("req-1", error.requestId)
        }
    }

    @Test
    fun `maps transport failure to service unavailable`() {
        val engine = MockEngine { throw IOException("connection refused") }
        client(engine).use { gateway ->
            assertFailsWith<ServiceUnavailableException> { gateway.health() }
        }
    }

    @Test
    fun `covers every remote operation against the published contract`() {
        val engine = MockEngine { request ->
            val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
            when {
                request.url.encodedPath == "/health" -> respond(
                    Json.encodeToString(HealthResponse("UP", "1.0.0", "UP")),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.url.encodedPath == "/api/v1/books" &&
                    request.method == io.ktor.http.HttpMethod.Post -> respond(
                    Json.encodeToString(BOOK),
                    HttpStatusCode.Created,
                    jsonHeaders,
                )
                request.url.encodedPath == "/api/v1/books" -> respond(
                    Json.encodeToString(BookListResponse(listOf(BOOK), 1)),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.url.encodedPath == "/api/v1/books/search" -> respond(
                    Json.encodeToString(BookListResponse(listOf(BOOK), 1)),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.url.encodedPath == "/api/v1/history" -> respond(
                    Json.encodeToString(ActivityListResponse(listOf(ACTIVITY))),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.url.encodedPath == "/api/v1/statistics" -> respond(
                    Json.encodeToString(StatisticsResponse(1, 1, 0, 0, null, 0, emptyList())),
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
                request.method == io.ktor.http.HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                else -> respond(Json.encodeToString(BOOK), HttpStatusCode.OK, jsonHeaders)
            }
        }
        client(engine).use { gateway ->
            assertEquals("UP", gateway.health().database)
            assertEquals(BOOK, gateway.add(CreateBookRequest("Dune", "Frank Herbert", 1965, 412, Priority.HIGH)))
            assertEquals(BOOK, gateway.search("Dune").single())
            assertEquals(BOOK, gateway.progress(BOOK.id, 42))
            assertEquals(BOOK, gateway.changeStatus(BOOK.id, ReadingStatus.READING, null))
            assertEquals(ACTIVITY, gateway.history(10).single())
            assertEquals(1, gateway.statistics().totalBooks)
            assertEquals(BOOK, gateway.remove(BOOK.id))
        }
    }

    private fun client(engine: MockEngine): RemoteReadWellGateway {
        val httpClient = HttpClient(engine) {
            expectSuccess = false
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = false })
            }
        }
        return RemoteReadWellGateway("http://localhost:8080", httpClient)
    }

    private companion object {
        val BOOK = BookDto(
            id = "00000000-0000-4000-8000-000000000001",
            title = "Dune",
            author = "Frank Herbert",
            publicationYear = 1965,
            totalPages = 412,
            priority = Priority.HIGH,
            status = ReadingStatus.TO_READ,
            progressPages = 0,
            tags = listOf("classic"),
            addedAt = "2026-11-29T00:00:00Z",
            updatedAt = "2026-11-29T00:00:00Z",
        )
        val ACTIVITY = ActivityDto(
            "2026-11-29T00:00:00Z",
            ActivityKind.BOOK_ADDED,
            BOOK.id,
            "Added Dune",
        )
    }
}
