package io.github.readwell.shared

import java.util.Locale

class RequestValidationException(
    val field: String,
    message: String,
) : RuntimeException(message)

class ReadingRuleException(message: String) : RuntimeException(message)

object SharedValidation {
    private const val MAX_TITLE_LENGTH = 120
    private const val MAX_AUTHOR_LENGTH = 80
    private const val MIN_YEAR = 1000
    private const val FUTURE_YEAR_ALLOWANCE = 1
    private const val MIN_PAGES = 1
    private const val MAX_PAGES = 20_000
    private const val MIN_RATING = 1
    private const val MAX_RATING = 5
    private const val MAX_TAGS = 8
    private const val MAX_TAG_LENGTH = 24
    private val whitespace = Regex("\\s+")
    private val controlCharacter = Regex("[\\p{Cntrl}]")
    private val tagPattern = Regex("[a-z0-9][a-z0-9+.#-]*")

    fun normalizeText(value: String, field: String, maximumLength: Int): String {
        val normalized = value.trim().replace(whitespace, " ")
        val problem = when {
            normalized.isEmpty() -> "$field cannot be blank."
            normalized.length > maximumLength -> "$field must be at most $maximumLength characters."
            controlCharacter.containsMatchIn(normalized) -> "$field cannot contain control characters."
            else -> null
        }
        if (problem != null) {
            throw RequestValidationException(field, problem)
        }
        return normalized
    }

    fun validateCreate(request: CreateBookRequest, currentYear: Int): CreateBookRequest {
        val title = normalizeText(request.title, "title", MAX_TITLE_LENGTH)
        val author = normalizeText(request.author, "author", MAX_AUTHOR_LENGTH)
        if (request.publicationYear !in MIN_YEAR..currentYear + FUTURE_YEAR_ALLOWANCE) {
            throw RequestValidationException(
                "publicationYear",
                "Publication year must be between $MIN_YEAR and ${currentYear + FUTURE_YEAR_ALLOWANCE}.",
            )
        }
        if (request.totalPages !in MIN_PAGES..MAX_PAGES) {
            throw RequestValidationException(
                "totalPages",
                "Page count must be between $MIN_PAGES and $MAX_PAGES.",
            )
        }
        val tags = normalizeTags(request.tags)
        return request.copy(title = title, author = author, tags = tags)
    }

    fun validateProgress(pages: Int, totalPages: Int) {
        if (pages !in 0..totalPages) {
            throw RequestValidationException("pages", "Progress must be between 0 and $totalPages pages.")
        }
    }

    fun validateRating(rating: Int?) {
        if (rating != null && rating !in MIN_RATING..MAX_RATING) {
            throw RequestValidationException("rating", "Rating must be between $MIN_RATING and $MAX_RATING.")
        }
    }

    fun normalizeTags(rawTags: Collection<String>): Set<String> {
        val tags = rawTags
            .map { it.trim().removePrefix("#").lowercase(Locale.ROOT) }
            .filter(String::isNotEmpty)
            .toSet()
        if (tags.size > MAX_TAGS) {
            throw RequestValidationException("tags", "A book can have at most $MAX_TAGS distinct tags.")
        }
        val invalid = tags.firstOrNull { it.length > MAX_TAG_LENGTH || !tagPattern.matches(it) }
        if (invalid != null) {
            throw RequestValidationException(
                "tags",
                "Invalid tag '$invalid'. Use letters, digits, +, ., #, or - (maximum $MAX_TAG_LENGTH characters).",
            )
        }
        return tags
    }
}

object ReadingRules {
    fun validateTransition(from: ReadingStatus, to: ReadingStatus) {
        if (from == to) {
            throw ReadingRuleException("Book is already in $to state.")
        }
        val allowed = when (from) {
            ReadingStatus.TO_READ -> setOf(ReadingStatus.READING, ReadingStatus.FINISHED)
            ReadingStatus.READING -> setOf(ReadingStatus.TO_READ, ReadingStatus.FINISHED)
            ReadingStatus.FINISHED -> setOf(ReadingStatus.READING)
        }
        if (to !in allowed) {
            throw ReadingRuleException("Cannot change status from $from to $to.")
        }
    }

    fun targetProgress(totalPages: Int, previousStatus: ReadingStatus, target: ReadingStatus, current: Int): Int =
        when (target) {
            ReadingStatus.TO_READ -> 0
            ReadingStatus.READING -> if (previousStatus == ReadingStatus.FINISHED) 0 else current
            ReadingStatus.FINISHED -> totalPages
        }
}
