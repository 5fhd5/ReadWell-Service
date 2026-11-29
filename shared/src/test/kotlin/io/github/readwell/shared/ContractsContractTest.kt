package io.github.readwell.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ContractsContractTest {
    @Test
    fun `book contract exposes a stable serializable representation`() {
        val book = sampleBook()
        assertEquals("book-1", book.component1())
        assertEquals("Dune", book.component2())
        assertEquals("Frank Herbert", book.component3())
        assertEquals(1965, book.component4())
        assertEquals(412, book.component5())
        assertEquals(Priority.HIGH, book.component6())
        assertEquals(ReadingStatus.READING, book.component7())
        assertEquals(42, book.component8())
        assertEquals(5, book.component9())
        assertEquals(listOf("classic"), book.component10())
        assertEquals(NOW, book.component11())
        assertEquals(NOW, book.component12())
        assertEquals(10, book.progressPercent)

        val encoded = Json.encodeToString(book)
        assertTrue(encoded.contains("\"title\":\"Dune\""))
        val decoded = Json.decodeFromString<BookDto>(encoded)
        assertEquals(book, decoded)
        assertEquals(book.hashCode(), decoded.hashCode())
        assertNotEquals(book, book.copy(title = "Different"))
        assertTrue(book.toString().contains("Dune"))
    }

    @Test
    fun `request and response contract components are accessible`() {
        val create = CreateBookRequest("Dune", "Frank Herbert", 1965, 412, Priority.HIGH)
        assertEquals(
            listOf<Any>("Dune", "Frank Herbert", 1965, 412, Priority.HIGH, emptySet<String>()),
            listOf(
                create.component1(),
                create.component2(),
                create.component3(),
                create.component4(),
                create.component5(),
                create.component6(),
            ),
        )
        assertTrue(create.copy().toString().contains("Dune"))

        val progress = ProgressRequest(42)
        val status = StatusRequest(ReadingStatus.FINISHED, 5)
        val list = BookListResponse(listOf(sampleBook()), 1)
        assertEquals(42, progress.pages)
        assertEquals(ReadingStatus.FINISHED, status.status)
        assertEquals(5, status.rating)
        assertEquals(1, list.total)
        assertEquals(sampleBook(), list.items.single())

        val activity = ActivityDto(NOW, ActivityKind.STATUS_CHANGED, "book-1", "Finished")
        val activities = ActivityListResponse(listOf(activity))
        assertEquals(ActivityKind.STATUS_CHANGED, activity.kind)
        assertEquals("Finished", activities.items.single().detail)

        val tag = TagCount("classic", 1)
        val statistics = StatisticsResponse(1, 0, 0, 1, 5.0, 412, listOf(tag))
        assertEquals(1, statistics.finished)
        assertEquals("classic", statistics.topTags.single().tag)

        val health = HealthResponse("UP", "1.0.0", "UP")
        val error = ApiError("BOOK_NOT_FOUND", "Missing", mapOf("id" to "book-2"), "request-1")
        assertEquals("UP", health.database)
        assertEquals("request-1", error.requestId)
    }

    private fun sampleBook(): BookDto = BookDto(
        id = "book-1",
        title = "Dune",
        author = "Frank Herbert",
        publicationYear = 1965,
        totalPages = 412,
        priority = Priority.HIGH,
        status = ReadingStatus.READING,
        progressPages = 42,
        rating = 5,
        tags = listOf("classic"),
        addedAt = NOW,
        updatedAt = NOW,
    )

    private companion object {
        const val NOW = "2026-11-29T00:00:00Z"
    }
}
