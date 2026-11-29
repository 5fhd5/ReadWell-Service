package io.github.readwell.cli

import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.StatisticsResponse

object TextFormat {
    fun bookTable(books: List<BookDto>): String {
        if (books.isEmpty()) {
            return "No books match."
        }
        return buildString {
            appendLine("ID        PRIORITY  STATUS    PROGRESS  TITLE - AUTHOR")
            books.forEach { appendLine(bookRow(it)) }
            append("${books.size} book${if (books.size == 1) "" else "s"} shown.")
        }
    }

    fun bookDetails(book: BookDto): String = buildString {
        appendLine("ID:         ${book.id}")
        appendLine("Title:      ${book.title}")
        appendLine("Author:     ${book.author}")
        appendLine("Published:  ${book.publicationYear}")
        appendLine("Pages:      ${book.progressPages}/${book.totalPages} (${book.progressPercent}%)")
        appendLine("Priority:   ${book.priority}")
        appendLine("Status:     ${book.status}")
        appendLine("Rating:     ${book.rating?.let { "$it/5" } ?: "-"}")
        appendLine("Tags:       ${book.tags.joinToString(", ").ifEmpty { "-" }}")
        appendLine("Added:      ${book.addedAt}")
        append("Updated:    ${book.updatedAt}")
    }

    fun history(items: List<ActivityDto>): String =
        items.joinToString("\n") { "${it.occurredAt}  ${it.kind}  ${it.detail}" }
            .ifEmpty { "No activity yet." }

    fun statistics(value: StatisticsResponse): String = buildString {
        appendLine("Total books:  ${value.totalBooks}")
        appendLine("To read:      ${value.toRead}")
        appendLine("Reading:      ${value.reading}")
        appendLine("Finished:     ${value.finished}")
        appendLine("Pages read:   ${value.totalPagesRead}")
        appendLine("Average rate: ${value.averageRating?.let { "%.2f".format(it) } ?: "-"}")
        append(
            "Top tags:     ${
                value.topTags.joinToString(", ") { "#${it.tag} (${it.count})" }.ifEmpty { "-" }
            }",
        )
    }

    private fun bookRow(book: BookDto): String {
        val progress = "${book.progressPercent}%"
        return "${book.id.take(SHORT_ID).padEnd(ID_WIDTH)}${book.priority.name.padEnd(PRIORITY_WIDTH)}${
            book.status.name.padEnd(STATUS_WIDTH)
        }${progress.padEnd(PROGRESS_WIDTH)}${book.title} - ${book.author}"
    }

    private const val SHORT_ID = 8
    private const val ID_WIDTH = 10
    private const val PRIORITY_WIDTH = 10
    private const val STATUS_WIDTH = 10
    private const val PROGRESS_WIDTH = 10
}

