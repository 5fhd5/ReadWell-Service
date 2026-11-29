package io.github.readwell.server

import io.github.readwell.server.persistence.RepositoryFilter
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
import io.github.readwell.shared.ReadingRuleException
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.RequestValidationException
import io.github.readwell.shared.StatusRequest
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.serialization.kotlinx.json.json
import java.util.UUID
import kotlinx.serialization.json.Json
import org.slf4j.event.Level

fun Application.readWellModule(
    service: BookService,
    version: String = System.getenv("READWELL_VERSION") ?: "1.0.0",
) {
    install(DefaultHeaders)
    install(CallLogging) {
        level = Level.INFO
    }
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = false
                encodeDefaults = true
            },
        )
    }
    install(StatusPages) {
        exception<RequestValidationException> { call, cause ->
            call.respondError(
                HttpStatusCode.UnprocessableEntity,
                "VALIDATION_ERROR",
                cause.message ?: "Request validation failed.",
                mapOf(cause.field to (cause.message ?: "Invalid value.")),
            )
        }
        exception<ReadingRuleException> { call, cause ->
            call.respondError(HttpStatusCode.Conflict, "INVALID_STATE", cause.message ?: "Invalid state transition.")
        }
        exception<BookNotFoundException> { call, cause ->
            call.respondError(HttpStatusCode.NotFound, "BOOK_NOT_FOUND", cause.message ?: "Book not found.")
        }
        exception<DuplicateBookException> { call, cause ->
            call.respondError(HttpStatusCode.Conflict, "DUPLICATE_BOOK", cause.message ?: "Duplicate book.")
        }
        exception<BadRequestException> { call, cause ->
            call.respondError(
                HttpStatusCode.BadRequest,
                "MALFORMED_REQUEST",
                cause.message ?: "Malformed request.",
            )
        }
        exception<Throwable> { call, cause ->
            this@readWellModule.log.error("Unhandled API failure", cause)
            call.respondError(
                HttpStatusCode.InternalServerError,
                "INTERNAL_ERROR",
                "The service could not complete the request.",
            )
        }
    }

    routing {
        get("/health") {
            val databaseStatus = if (service.healthy()) "UP" else "DOWN"
            val status = if (databaseStatus == "UP") HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable
            call.respond(status, HealthResponse(if (databaseStatus == "UP") "UP" else "DEGRADED", version, databaseStatus))
        }
        get("/openapi.yaml") {
            val specification = readResource("openapi.yaml")
            if (specification == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "OpenAPI document unavailable"))
            } else {
                call.respondText(specification, contentType = io.ktor.http.ContentType.parse("application/yaml"))
            }
        }
        get("/docs") {
            call.respondText(SWAGGER_HTML, io.ktor.http.ContentType.Text.Html)
        }
        route("/api/v1") {
            route("/books") {
                get {
                    val filter = RepositoryFilter(
                        status = call.enumQuery<ReadingStatus>("status"),
                        priority = call.enumQuery<Priority>("priority"),
                        sort = call.enumQuery<BookSort>("sort") ?: BookSort.PRIORITY,
                    )
                    val books = service.list(filter)
                    call.respond(BookListResponse(books, books.size))
                }
                post {
                    val book = service.create(call.receive<CreateBookRequest>())
                    call.response.headers.append("Location", "/api/v1/books/${book.id}")
                    call.respond(HttpStatusCode.Created, book)
                }
                get("/search") {
                    val query = call.request.queryParameters["q"] ?: ""
                    val books = service.search(query)
                    call.respond(BookListResponse(books, books.size))
                }
                get("/{id}") {
                    call.respond(service.get(call.bookId()))
                }
                delete("/{id}") {
                    service.remove(call.bookId())
                    call.respond(HttpStatusCode.NoContent)
                }
                post("/{id}/progress") {
                    call.respond(service.progress(call.bookId(), call.receive<ProgressRequest>()))
                }
                post("/{id}/status") {
                    call.respond(service.changeStatus(call.bookId(), call.receive<StatusRequest>()))
                }
            }
            get("/history") {
                val limit = call.intQuery("limit", DEFAULT_HISTORY_LIMIT)
                call.respond(ActivityListResponse(service.history(limit)))
            }
            get("/statistics") {
                call.respond(service.statistics())
            }
        }
    }
}

private suspend fun ApplicationCall.respondError(
    status: HttpStatusCode,
    code: String,
    message: String,
    details: Map<String, String> = emptyMap(),
) {
    val requestId = UUID.randomUUID().toString()
    response.headers.append("X-Request-Id", requestId)
    respond(status, ApiError(code, message, details, requestId))
}

private fun ApplicationCall.bookId(): String = parameters["id"].orEmpty()

private inline fun <reified T : Enum<T>> ApplicationCall.enumQuery(name: String): T? {
    val raw = request.queryParameters[name] ?: return null
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
        ?: throw RequestValidationException(name, "$name must be one of ${enumValues<T>().joinToString()}")
}

private fun ApplicationCall.intQuery(name: String, default: Int): Int {
    val raw = request.queryParameters[name] ?: return default
    return raw.toIntOrNull() ?: throw RequestValidationException(name, "$name must be an integer.")
}

private fun readResource(name: String): String? =
    Thread.currentThread().contextClassLoader.getResource(name)?.readText()

private const val DEFAULT_HISTORY_LIMIT = 50

private const val SWAGGER_HTML = """
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <title>ReadWell API</title>
  <link rel="stylesheet" href="https://unpkg.com/swagger-ui-dist/swagger-ui.css">
</head>
<body>
  <div id="swagger-ui"></div>
  <script src="https://unpkg.com/swagger-ui-dist/swagger-ui-bundle.js"></script>
  <script>SwaggerUIBundle({url: '/openapi.yaml', dom_id: '#swagger-ui'});</script>
</body>
</html>
"""

