package io.github.readwell.server

import io.github.readwell.server.persistence.SqliteBookRepository
import io.github.readwell.server.persistence.SqliteDatabase
import io.github.readwell.shared.ApiError
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookListResponse
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.HealthResponse
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ProgressRequest
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatusRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiContractTest {
    @Test
    fun `health and OpenAPI documents are available`() = withApi { client, _ ->
        val health = client.get("/health")
        assertEquals(HttpStatusCode.OK, health.status)
        assertEquals("UP", health.body<HealthResponse>().database)

        val openApi = client.get("/openapi.yaml")
        assertEquals(HttpStatusCode.OK, openApi.status)
        assertTrue(openApi.body<String>().contains("openapi: 3.1.0"))
    }

    @Test
    fun `create list and search return shared contract objects`() = withApi { client, _ ->
        val created = client.post("/api/v1/books") {
            contentType(ContentType.Application.Json)
            setBody(validRequest())
        }
        assertEquals(HttpStatusCode.Created, created.status)
        val book = created.body<BookDto>()
        assertEquals("Dune", book.title)
        assertTrue(created.headers["Location"]?.endsWith(book.id) == true)

        val list = client.get("/api/v1/books?priority=HIGH&sort=TITLE").body<BookListResponse>()
        assertEquals(1, list.total)
        assertEquals(book.id, list.items.single().id)

        val search = client.get("/api/v1/books/search?q=herbert").body<BookListResponse>()
        assertEquals(1, search.total)
    }

    @Test
    fun `validation duplicate and malformed requests return defined errors`() = withApi { client, _ ->
        val invalid = client.post("/api/v1/books") {
            contentType(ContentType.Application.Json)
            setBody(validRequest().copy(title = " ", totalPages = 0))
        }
        assertEquals(HttpStatusCode.UnprocessableEntity, invalid.status)
        assertEquals("VALIDATION_ERROR", invalid.body<ApiError>().code)

        val valid = validRequest()
        client.post("/api/v1/books") {
            contentType(ContentType.Application.Json)
            setBody(valid)
        }
        val duplicate = client.post("/api/v1/books") {
            contentType(ContentType.Application.Json)
            setBody(valid)
        }
        assertEquals(HttpStatusCode.Conflict, duplicate.status)
        assertEquals("DUPLICATE_BOOK", duplicate.body<ApiError>().code)

        val malformed = client.post("/api/v1/books") {
            contentType(ContentType.Application.Json)
            setBody("{broken-json")
        }
        assertEquals(HttpStatusCode.BadRequest, malformed.status)
        assertEquals("MALFORMED_REQUEST", malformed.body<ApiError>().code)
    }

    @Test
    fun `reading lifecycle persists progress and ratings`() = withApi { client, _ ->
        val book = createBook(client)
        val invalidProgress = client.post("/api/v1/books/${book.id}/progress") {
            contentType(ContentType.Application.Json)
            setBody(ProgressRequest(10))
        }
        assertEquals(HttpStatusCode.Conflict, invalidProgress.status)

        val reading = client.post("/api/v1/books/${book.id}/status") {
            contentType(ContentType.Application.Json)
            setBody(StatusRequest(ReadingStatus.READING))
        }.body<BookDto>()
        assertEquals(ReadingStatus.READING, reading.status)

        val progressed = client.post("/api/v1/books/${book.id}/progress") {
            contentType(ContentType.Application.Json)
            setBody(ProgressRequest(120))
        }.body<BookDto>()
        assertEquals(120, progressed.progressPages)

        val finished = client.post("/api/v1/books/${book.id}/status") {
            contentType(ContentType.Application.Json)
            setBody(StatusRequest(ReadingStatus.FINISHED, 5))
        }.body<BookDto>()
        assertEquals(412, finished.progressPages)
        assertEquals(5, finished.rating)
    }

    @Test
    fun `not found delete history statistics and query errors are defined`() = withApi { client, _ ->
        val missing = client.get("/api/v1/books/missing")
        assertEquals(HttpStatusCode.NotFound, missing.status)
        assertEquals("BOOK_NOT_FOUND", missing.body<ApiError>().code)

        val invalidFilter = client.get("/api/v1/books?status=SOMEDAY")
        assertEquals(HttpStatusCode.UnprocessableEntity, invalidFilter.status)

        val created = createBook(client)
        assertEquals(HttpStatusCode.NoContent, client.delete("/api/v1/books/${created.id}").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/api/v1/books/${created.id}").status)
        assertTrue(client.get("/api/v1/history?limit=10").status == HttpStatusCode.OK)
        assertTrue(client.get("/api/v1/statistics").status == HttpStatusCode.OK)
    }

    private fun withApi(block: suspend (HttpClient, BookService) -> Unit) = testApplication {
        val database = SqliteDatabase(databasePath())
        val repository = SqliteBookRepository(database)
        val ids = AtomicInteger()
        val service = BookService(repository, idFactory = { "00000000-0000-4000-8000-${ids.incrementAndGet().toString().padStart(12, '0')}" })
        application {
            readWellModule(service, "test")
        }
        val client = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = false })
            }
        }
        try {
            block(client, service)
        } finally {
            repository.close()
        }
    }

    private suspend fun createBook(client: HttpClient): BookDto =
        client.post("/api/v1/books") {
            contentType(ContentType.Application.Json)
            setBody(validRequest())
        }.body()

    private fun validRequest(): CreateBookRequest = CreateBookRequest(
        title = "Dune",
        author = "Frank Herbert",
        publicationYear = 1965,
        totalPages = 412,
        priority = Priority.HIGH,
        tags = setOf("classic", "scifi"),
    )

    private fun databasePath(): Path {
        val directory = Path.of("build", "test-data", "api")
        Files.createDirectories(directory)
        return directory.resolve("readwell-${UUID.randomUUID()}.db")
    }
}
