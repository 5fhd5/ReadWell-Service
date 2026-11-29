package io.github.readwell.cli

import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.HealthResponse
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ProgressRequest
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatisticsResponse
import io.github.readwell.shared.StatusRequest

interface ReadWellGateway {
    fun health(): HealthResponse

    fun add(request: CreateBookRequest): BookDto

    fun list(status: ReadingStatus?, priority: Priority?, sort: BookSort): List<BookDto>

    fun search(query: String): List<BookDto>

    fun show(id: String): BookDto

    fun progress(id: String, pages: Int): BookDto

    fun changeStatus(id: String, status: ReadingStatus, rating: Int?): BookDto

    fun remove(id: String): BookDto

    fun history(limit: Int): List<ActivityDto>

    fun statistics(): StatisticsResponse
}

class ServiceUnavailableException(
    val serverUrl: String,
    cause: Throwable? = null,
) : RuntimeException("ReadWell service is unavailable at $serverUrl.", cause)

data class ApiFailure(
    val statusCode: Int,
    val code: String,
    val serverMessage: String,
    val requestId: String?,
) : RuntimeException(serverMessage)

