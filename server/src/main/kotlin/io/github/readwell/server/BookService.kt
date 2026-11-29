package io.github.readwell.server

import io.github.readwell.server.persistence.BookRepository
import io.github.readwell.server.persistence.RepositoryFilter
import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.ActivityKind
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.ProgressRequest
import io.github.readwell.shared.ReadingRules
import io.github.readwell.shared.RequestValidationException
import io.github.readwell.shared.SharedValidation
import io.github.readwell.shared.StatisticsResponse
import io.github.readwell.shared.StatusRequest
import java.time.Clock
import java.time.Instant
import java.util.UUID

class BookNotFoundException(id: String) : RuntimeException("No book exists with id '$id'.")

class DuplicateBookException(title: String, author: String) :
    RuntimeException("'$title' by $author is already in the reading list.")

class BookService(
    private val repository: BookRepository,
    private val clock: Clock = Clock.systemUTC(),
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    @Synchronized
    fun create(request: CreateBookRequest): BookDto {
        val currentYear = clock.instant().atZone(clock.zone).year
        val validated = SharedValidation.validateCreate(request, currentYear)
        val duplicate = repository.findAll().any {
            it.title.equals(validated.title, ignoreCase = true) &&
                it.author.equals(validated.author, ignoreCase = true)
        }
        if (duplicate) {
            throw DuplicateBookException(validated.title, validated.author)
        }
        val now = Instant.now(clock).toString()
        val book = BookDto(
            id = idFactory(),
            title = validated.title,
            author = validated.author,
            publicationYear = validated.publicationYear,
            totalPages = validated.totalPages,
            priority = validated.priority,
            status = io.github.readwell.shared.ReadingStatus.TO_READ,
            progressPages = 0,
            tags = validated.tags.sorted(),
            addedAt = now,
            updatedAt = now,
        )
        return repository.create(
            book,
            ActivityDto(now, ActivityKind.BOOK_ADDED, book.id, "Added '${book.title}' by ${book.author}"),
        )
    }

    fun list(filter: RepositoryFilter): List<BookDto> = repository.findAll(filter)

    fun get(id: String): BookDto = repository.findById(id) ?: throw BookNotFoundException(id)

    fun search(query: String): List<BookDto> {
        val normalized = query.trim()
        if (normalized.isEmpty()) {
            throw RequestValidationException("q", "Search query cannot be blank.")
        }
        if (normalized.length > MAX_QUERY_LENGTH) {
            throw RequestValidationException("q", "Search query must be at most $MAX_QUERY_LENGTH characters.")
        }
        return repository.search(normalized)
    }

    @Synchronized
    fun progress(id: String, request: ProgressRequest): BookDto {
        val book = get(id)
        if (book.status != io.github.readwell.shared.ReadingStatus.READING) {
            throw io.github.readwell.shared.ReadingRuleException(
                "Progress can only be recorded for a READING book. Current state: ${book.status}.",
            )
        }
        SharedValidation.validateProgress(request.pages, book.totalPages)
        if (request.pages == book.progressPages) {
            throw RequestValidationException("pages", "Progress is already ${request.pages} pages.")
        }
        val now = Instant.now(clock).toString()
        val updated = book.copy(progressPages = request.pages, updatedAt = now)
        update(
            updated,
            ActivityDto(
                now,
                ActivityKind.PROGRESS_RECORDED,
                id,
                "Progress on '${book.title}' set to ${request.pages}/${book.totalPages} pages",
            ),
        )
        return updated
    }

    @Synchronized
    fun changeStatus(id: String, request: StatusRequest): BookDto {
        val book = get(id)
        SharedValidation.validateRating(request.rating)
        if (request.status != io.github.readwell.shared.ReadingStatus.FINISHED && request.rating != null) {
            throw RequestValidationException("rating", "A rating may only be supplied when marking FINISHED.")
        }
        ReadingRules.validateTransition(book.status, request.status)
        val now = Instant.now(clock).toString()
        val updated = book.copy(
            status = request.status,
            progressPages = ReadingRules.targetProgress(book.totalPages, book.status, request.status, book.progressPages),
            rating = request.rating.takeIf { request.status == io.github.readwell.shared.ReadingStatus.FINISHED },
            updatedAt = now,
        )
        update(
            updated,
            ActivityDto(now, ActivityKind.STATUS_CHANGED, id, "Status changed from ${book.status} to ${request.status}"),
        )
        return updated
    }

    @Synchronized
    fun remove(id: String): BookDto {
        val now = Instant.now(clock).toString()
        val book = get(id)
        return repository.delete(
            id,
            ActivityDto(now, ActivityKind.BOOK_REMOVED, id, "Removed '${book.title}' by ${book.author}"),
        ) ?: throw BookNotFoundException(id)
    }

    fun history(limit: Int): List<ActivityDto> {
        if (limit !in 1..MAX_HISTORY_LIMIT) {
            throw RequestValidationException("limit", "History limit must be between 1 and $MAX_HISTORY_LIMIT.")
        }
        return repository.history(limit)
    }

    fun statistics(): StatisticsResponse = repository.statistics()

    fun healthy(): Boolean = repository.healthy()

    private fun update(book: BookDto, activity: ActivityDto) {
        if (!repository.update(book, activity)) {
            throw BookNotFoundException(book.id)
        }
    }

    private companion object {
        const val MAX_QUERY_LENGTH = 80
        const val MAX_HISTORY_LIMIT = 200
    }
}

