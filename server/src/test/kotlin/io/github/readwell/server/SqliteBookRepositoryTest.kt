package io.github.readwell.server

import io.github.readwell.server.persistence.RepositoryFilter
import io.github.readwell.server.persistence.SqliteBookRepository
import io.github.readwell.server.persistence.SqliteDatabase
import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.ActivityKind
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ReadingStatus
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqliteBookRepositoryTest {
    @Test
    fun `persists creates updates and deletes across database reopen`() {
        val path = databasePath()
        val original = book("book-1", "Dune")
        SqliteBookRepository(SqliteDatabase(path)).use { repository ->
            repository.create(original, activity(original, "Added"))
            assertEquals(original, repository.findById(original.id))

            val updated = original.copy(status = ReadingStatus.READING, progressPages = 42)
            assertTrue(repository.update(updated, activity(updated, "Started")))
            assertEquals(42, repository.findById(updated.id)?.progressPages)
        }

        SqliteBookRepository(SqliteDatabase(path)).use { reopened ->
            assertEquals("Dune", reopened.findById(original.id)?.title)
            assertNotNull(reopened.delete(original.id, activity(original, "Removed")))
            assertNull(reopened.findById(original.id))
        }
    }

    @Test
    fun `filters sorts and searches indexed fields`() {
        repository { repository ->
            val low = book("low", "Zebra", Priority.LOW, listOf("animals"), "Anonymous")
            val high = book("high", "Dune", Priority.HIGH, listOf("classic", "scifi"), "Frank Herbert")
            val medium = book("medium", "Emma", Priority.MEDIUM, listOf("classic"), "Jane Austen")
            listOf(low, high, medium).forEach { repository.create(it, activity(it, "Added")) }

            assertEquals(listOf("Dune", "Emma", "Zebra"), repository.findAll().map(BookDto::title))
            assertEquals(
                listOf("Dune"),
                repository.findAll(RepositoryFilter(priority = Priority.HIGH)).map(BookDto::title),
            )
            assertEquals(
                listOf("Dune", "Emma", "Zebra"),
                repository.findAll(RepositoryFilter(sort = BookSort.TITLE)).map(BookDto::title),
            )
            assertEquals(listOf("Dune"), repository.search("Frank").map(BookDto::title))
            assertEquals(listOf("Dune"), repository.search("scifi").map(BookDto::title))
        }
    }

    @Test
    fun `returns activity and aggregate statistics`() {
        repository { repository ->
            val first = book("one", "One", Priority.HIGH, listOf("fiction")).copy(
                status = ReadingStatus.FINISHED,
                progressPages = 300,
                rating = 4,
            )
            val second = book("two", "Two", Priority.LOW, listOf("fiction"))
            repository.create(first, activity(first, "Added one"))
            repository.create(second, activity(second, "Added two"))

            assertEquals(2, repository.history(20).size)
            assertEquals("Added two", repository.history(1).single().detail)
            val stats = repository.statistics()
            assertEquals(2, stats.totalBooks)
            assertEquals(1, stats.finished)
            assertEquals(4.0, stats.averageRating)
            assertEquals(300, stats.totalPagesRead)
            assertEquals("fiction", stats.topTags.first().tag)
        }
    }

    @Test
    fun `per-book tag loading mode returns the same contract`() {
        val path = databasePath()
        SqliteBookRepository(SqliteDatabase(path), io.github.readwell.server.TagLoading.PER_BOOK).use { repository ->
            val value = book("slow", "Slow Path", tags = listOf("a", "b"))
            repository.create(value, activity(value, "Added"))
            assertEquals(listOf("a", "b"), repository.findById(value.id)?.tags)
        }
    }

    private fun repository(block: (SqliteBookRepository) -> Unit) {
        SqliteBookRepository(SqliteDatabase(databasePath())).use(block)
    }

    private fun databasePath(): Path {
        val directory = Path.of("build", "test-data", "repository")
        Files.createDirectories(directory)
        return directory.resolve("readwell-${UUID.randomUUID()}.db")
    }

    private fun book(
        id: String,
        title: String,
        priority: Priority = Priority.MEDIUM,
        tags: List<String> = emptyList(),
        author: String = "Frank Herbert",
    ): BookDto = BookDto(
        id = id,
        title = title,
        author = author,
        publicationYear = 1965,
        totalPages = 300,
        priority = priority,
        status = ReadingStatus.TO_READ,
        progressPages = 0,
        tags = tags,
        addedAt = NOW,
        updatedAt = NOW,
    )

    private fun activity(book: BookDto, detail: String): ActivityDto =
        ActivityDto(NOW, ActivityKind.BOOK_ADDED, book.id, detail)

    private companion object {
        const val NOW = "2026-11-29T00:00:00Z"
    }
}

