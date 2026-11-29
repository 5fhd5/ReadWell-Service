package io.github.readwell.server.persistence

import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatisticsResponse

data class RepositoryFilter(
    val status: ReadingStatus? = null,
    val priority: Priority? = null,
    val sort: BookSort = BookSort.PRIORITY,
)

interface BookRepository : AutoCloseable {
    fun healthy(): Boolean

    fun findAll(filter: RepositoryFilter = RepositoryFilter()): List<BookDto>

    fun findById(id: String): BookDto?

    fun search(query: String): List<BookDto>

    fun create(book: BookDto, activity: ActivityDto): BookDto

    fun update(book: BookDto, activity: ActivityDto): Boolean

    fun delete(id: String, activity: ActivityDto): BookDto?

    fun history(limit: Int): List<ActivityDto>

    fun statistics(): StatisticsResponse

    override fun close() = Unit
}

