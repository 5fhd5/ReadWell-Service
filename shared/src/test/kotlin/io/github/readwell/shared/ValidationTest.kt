package io.github.readwell.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ValidationTest {
    @Test
    fun `normalizes a valid create request`() {
        val result = SharedValidation.validateCreate(
            CreateBookRequest(
                title = "  The   Left Hand ",
                author = " Ursula  K. Le Guin ",
                publicationYear = 1969,
                totalPages = 300,
                priority = Priority.HIGH,
                tags = setOf(" #SciFi ", "science-fiction"),
            ),
            2026,
        )
        assertEquals("The Left Hand", result.title)
        assertEquals("Ursula K. Le Guin", result.author)
        assertEquals(setOf("scifi", "science-fiction"), result.tags)
    }

    @Test
    fun `rejects invalid request fields`() {
        val valid = CreateBookRequest("Dune", "Frank Herbert", 1965, 412, Priority.HIGH)
        assertFailsWith<RequestValidationException> {
            SharedValidation.validateCreate(valid.copy(title = " "), 2026)
        }.also { assertEquals("title", it.field) }
        assertFailsWith<RequestValidationException> {
            SharedValidation.validateCreate(valid.copy(publicationYear = 999), 2026)
        }.also { assertEquals("publicationYear", it.field) }
        assertFailsWith<RequestValidationException> {
            SharedValidation.validateCreate(valid.copy(totalPages = 0), 2026)
        }.also { assertEquals("totalPages", it.field) }
        assertFailsWith<RequestValidationException> {
            SharedValidation.validateCreate(valid.copy(tags = setOf("bad tag")), 2026)
        }.also { assertEquals("tags", it.field) }
    }

    @Test
    fun `validates progress rating and lifecycle`() {
        SharedValidation.validateProgress(100, 200)
        SharedValidation.validateRating(5)
        assertFailsWith<RequestValidationException> { SharedValidation.validateProgress(201, 200) }
        assertFailsWith<RequestValidationException> { SharedValidation.validateRating(6) }

        ReadingRules.validateTransition(ReadingStatus.TO_READ, ReadingStatus.READING)
        assertEquals(
            200,
            ReadingRules.targetProgress(200, ReadingStatus.READING, ReadingStatus.FINISHED, 100),
        )
        assertFailsWith<ReadingRuleException> {
            ReadingRules.validateTransition(ReadingStatus.FINISHED, ReadingStatus.FINISHED)
        }
    }
}

