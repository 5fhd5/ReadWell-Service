package io.github.readwell.shared

import kotlinx.serialization.Serializable

@Serializable
enum class Priority {
    LOW,
    MEDIUM,
    HIGH,
}

@Serializable
enum class ReadingStatus {
    TO_READ,
    READING,
    FINISHED,
}

@Serializable
enum class ActivityKind {
    BOOK_ADDED,
    PROGRESS_RECORDED,
    STATUS_CHANGED,
    BOOK_REMOVED,
}

@Serializable
enum class BookSort {
    PRIORITY,
    TITLE,
    RECENT,
}

@Serializable
data class BookDto(
    val id: String,
    val title: String,
    val author: String,
    val publicationYear: Int,
    val totalPages: Int,
    val priority: Priority,
    val status: ReadingStatus,
    val progressPages: Int,
    val rating: Int? = null,
    val tags: List<String> = emptyList(),
    val addedAt: String,
    val updatedAt: String,
) {
    val progressPercent: Int
        get() = (progressPages.toLong() * 100L / totalPages).toInt()
}

@Serializable
data class CreateBookRequest(
    val title: String,
    val author: String,
    val publicationYear: Int,
    val totalPages: Int,
    val priority: Priority,
    val tags: Set<String> = emptySet(),
)

@Serializable
data class ProgressRequest(
    val pages: Int,
)

@Serializable
data class StatusRequest(
    val status: ReadingStatus,
    val rating: Int? = null,
)

@Serializable
data class BookListResponse(
    val items: List<BookDto>,
    val total: Int,
)

@Serializable
data class ActivityDto(
    val occurredAt: String,
    val kind: ActivityKind,
    val bookId: String,
    val detail: String,
)

@Serializable
data class ActivityListResponse(
    val items: List<ActivityDto>,
)

@Serializable
data class StatisticsResponse(
    val totalBooks: Int,
    val toRead: Int,
    val reading: Int,
    val finished: Int,
    val averageRating: Double?,
    val totalPagesRead: Int,
    val topTags: List<TagCount>,
)

@Serializable
data class TagCount(
    val tag: String,
    val count: Int,
)

@Serializable
data class HealthResponse(
    val status: String,
    val version: String,
    val database: String,
)

@Serializable
data class ApiError(
    val code: String,
    val message: String,
    val details: Map<String, String> = emptyMap(),
    val requestId: String,
)

