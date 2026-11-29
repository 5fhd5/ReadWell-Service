package io.github.readwell.cli

import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.ActivityListResponse
import io.github.readwell.shared.ApiError
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookListResponse
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.HealthResponse
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ProgressRequest
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatisticsResponse
import io.github.readwell.shared.StatusRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class RemoteReadWellGateway(
    private val serverUrl: String,
    private val client: HttpClient = defaultClient(),
) : ReadWellGateway, AutoCloseable {
    private val baseUrl = serverUrl.trimEnd('/')

    override fun health(): HealthResponse = request { client.get("$baseUrl/health") }

    override fun add(request: CreateBookRequest): BookDto =
        request {
            client.post("$baseUrl/api/v1/books") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    override fun list(status: ReadingStatus?, priority: Priority?, sort: BookSort): List<BookDto> =
        request<BookListResponse> {
            client.get("$baseUrl/api/v1/books") {
                status?.let { parameter("status", it.name) }
                priority?.let { parameter("priority", it.name) }
                parameter("sort", sort.name)
            }
        }.items

    override fun search(query: String): List<BookDto> =
        request<BookListResponse> {
            client.get("$baseUrl/api/v1/books/search") {
                parameter("q", query)
            }
        }.items

    override fun show(id: String): BookDto = request { client.get("$baseUrl/api/v1/books/$id") }

    override fun progress(id: String, pages: Int): BookDto =
        request {
            client.post("$baseUrl/api/v1/books/$id/progress") {
                contentType(ContentType.Application.Json)
                setBody(ProgressRequest(pages))
            }
        }

    override fun changeStatus(id: String, status: ReadingStatus, rating: Int?): BookDto =
        request {
            client.post("$baseUrl/api/v1/books/$id/status") {
                contentType(ContentType.Application.Json)
                setBody(StatusRequest(status, rating))
            }
        }

    override fun remove(id: String): BookDto {
        val existing = show(id)
        try {
            runBlocking {
                val response = client.delete("$baseUrl/api/v1/books/$id")
                requireSuccess(response)
            }
        } catch (exception: IOException) {
            throw ServiceUnavailableException(baseUrl, exception)
        }
        return existing
    }

    override fun history(limit: Int): List<ActivityDto> =
        request<ActivityListResponse> {
            client.get("$baseUrl/api/v1/history") {
                parameter("limit", limit)
            }
        }.items

    override fun statistics(): StatisticsResponse = request { client.get("$baseUrl/api/v1/statistics") }

    override fun close() {
        client.close()
    }

    private inline fun <reified T> request(crossinline block: suspend () -> HttpResponse): T =
        try {
            runBlocking {
                val response = block()
                requireSuccess(response)
                response.body()
            }
        } catch (exception: IOException) {
            throw ServiceUnavailableException(baseUrl, exception)
        }

    private suspend fun requireSuccess(response: HttpResponse) {
        if (response.status.isSuccess()) {
            return
        }
        val error = runCatching { response.body<ApiError>() }.getOrNull()
        throw ApiFailure(
            statusCode = response.status.value,
            code = error?.code ?: "HTTP_${response.status.value}",
            serverMessage = error?.message ?: response.status.description,
            requestId = error?.requestId,
        )
    }

    companion object {
        private fun defaultClient(): HttpClient = HttpClient(CIO) {
            expectSuccess = false
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = false
                        encodeDefaults = true
                    },
                )
            }
        }
    }
}

private fun HttpStatusCode.isSuccess(): Boolean = value in SUCCESS_MIN..SUCCESS_MAX

private const val SUCCESS_MIN = 200
private const val SUCCESS_MAX = 299

