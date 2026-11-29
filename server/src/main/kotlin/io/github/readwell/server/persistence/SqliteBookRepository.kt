package io.github.readwell.server.persistence

import io.github.readwell.server.TagLoading
import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.ActivityKind
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatisticsResponse
import io.github.readwell.shared.TagCount
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet

class SqliteBookRepository(
    private val database: SqliteDatabase,
    private val tagLoading: TagLoading = TagLoading.BATCH,
) : BookRepository {
    override fun healthy(): Boolean = database.healthy()

    override fun findAll(filter: RepositoryFilter): List<BookDto> {
        val where = mutableListOf<String>()
        val arguments = mutableListOf<Any>()
        filter.status?.let {
            where += "status = ?"
            arguments += it.name
        }
        filter.priority?.let {
            where += "priority = ?"
            arguments += it.name
        }
        val whereSql = where.takeIf { it.isNotEmpty() }?.joinToString(" AND ", prefix = " WHERE ") ?: ""
        val orderSql = when (filter.sort) {
            BookSort.PRIORITY -> PRIORITY_ORDER
            BookSort.TITLE -> " ORDER BY title COLLATE NOCASE"
            BookSort.RECENT -> " ORDER BY updated_at DESC, title COLLATE NOCASE"
        }
        return database.connection { connection ->
            connection.prepareStatement("$BOOK_COLUMNS$whereSql$orderSql").use { statement ->
                arguments.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
                loadRowsWithTags(connection, statement)
            }
        }
    }

    override fun findById(id: String): BookDto? = database.connection { connection ->
        readBook(connection, id, tagsFor(connection, id))
    }

    override fun search(query: String): List<BookDto> {
        val pattern = "%${escapeLike(query)}%"
        val sql = """
            $BOOK_COLUMNS
            WHERE title LIKE ? ESCAPE '\' COLLATE NOCASE
               OR author LIKE ? ESCAPE '\' COLLATE NOCASE
               OR EXISTS (
                   SELECT 1 FROM book_tags t
                   WHERE t.book_id = books.id AND t.tag LIKE ? ESCAPE '\' COLLATE NOCASE
               )
            $PRIORITY_ORDER
        """.trimIndent()
        return database.connection { connection ->
            connection.prepareStatement(sql).use { statement ->
                statement.setString(1, pattern)
                statement.setString(2, pattern)
                statement.setString(3, pattern)
                loadRowsWithTags(connection, statement)
            }
        }
    }

    override fun create(book: BookDto, activity: ActivityDto): BookDto =
        database.connection { connection ->
            connection.withTransaction {
                connection.prepareStatement(
                    """
                    INSERT INTO books (
                        id, title, author, publication_year, total_pages, priority,
                        status, progress_pages, rating, added_at, updated_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                ).use { statement ->
                    statement.bindBook(book)
                    statement.executeUpdate()
                }
                replaceTags(connection, book)
                insertActivity(connection, activity)
            }
            book
        }

    override fun update(book: BookDto, activity: ActivityDto): Boolean =
        database.connection { connection ->
            val changed = connection.withTransaction {
                val count = connection.prepareStatement(
                    """
                    UPDATE books SET
                        title = ?, author = ?, publication_year = ?, total_pages = ?,
                        priority = ?, status = ?, progress_pages = ?, rating = ?, updated_at = ?
                    WHERE id = ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(UPDATE_TITLE, book.title)
                    statement.setString(UPDATE_AUTHOR, book.author)
                    statement.setInt(UPDATE_YEAR, book.publicationYear)
                    statement.setInt(UPDATE_PAGES, book.totalPages)
                    statement.setString(UPDATE_PRIORITY, book.priority.name)
                    statement.setString(UPDATE_STATUS, book.status.name)
                    statement.setInt(UPDATE_PROGRESS, book.progressPages)
                    book.rating?.let { statement.setInt(UPDATE_RATING, it) }
                        ?: statement.setNull(UPDATE_RATING, java.sql.Types.INTEGER)
                    statement.setString(UPDATE_UPDATED_AT, book.updatedAt)
                    statement.setString(UPDATE_ID, book.id)
                    statement.executeUpdate()
                }
                if (count == 1) {
                    replaceTags(connection, book)
                    insertActivity(connection, activity)
                }
                count
            }
            changed == 1
        }

    override fun delete(id: String, activity: ActivityDto): BookDto? =
        database.connection { connection ->
            connection.withTransaction {
                val existing = readBook(connection, id, tagsFor(connection, id))
                if (existing != null) {
                    connection.prepareStatement("DELETE FROM books WHERE id = ?").use { statement ->
                        statement.setString(1, id)
                        statement.executeUpdate()
                    }
                    insertActivity(connection, activity)
                }
                existing
            }
        }

    override fun history(limit: Int): List<ActivityDto> = database.connection { connection ->
        connection.prepareStatement(
            "SELECT occurred_at, kind, book_id, detail FROM activity ORDER BY id DESC LIMIT ?",
        ).use { statement ->
            statement.setInt(1, limit)
            statement.executeQuery().use { result -> generateSequence { result.takeIf(ResultSet::next) }.map(::readActivity).toList() }
        }
    }

    override fun statistics(): StatisticsResponse = database.connection { connection ->
        val totals = mutableMapOf<ReadingStatus, Int>()
        connection.createStatement().use { statement ->
            statement.executeQuery(
                """
                SELECT status, COUNT(*) AS book_count
                FROM books GROUP BY status
                """.trimIndent(),
            ).use { result ->
                while (result.next()) {
                    totals[ReadingStatus.valueOf(result.getString("status"))] = result.getInt("book_count")
                }
            }
        }
        var averageRating: Double? = null
        var totalPagesRead = 0
        connection.createStatement().use { statement ->
            statement.executeQuery(
                "SELECT AVG(rating) AS average_rating, SUM(progress_pages) AS pages_read FROM books",
            ).use { result ->
                if (result.next()) {
                    averageRating = result.getObject("average_rating")?.toString()?.toDoubleOrNull()
                    totalPagesRead = result.getInt("pages_read")
                }
            }
        }
        val topTags = mutableListOf<TagCount>()
        connection.createStatement().use { statement ->
            statement.executeQuery(
                """
                SELECT tag, COUNT(*) AS tag_count
                FROM book_tags GROUP BY tag
                ORDER BY tag_count DESC, tag ASC LIMIT 5
                """.trimIndent(),
            ).use { result ->
                while (result.next()) {
                    topTags += TagCount(result.getString("tag"), result.getInt("tag_count"))
                }
            }
        }
        StatisticsResponse(
            totalBooks = totals.values.sum(),
            toRead = totals[ReadingStatus.TO_READ] ?: 0,
            reading = totals[ReadingStatus.READING] ?: 0,
            finished = totals[ReadingStatus.FINISHED] ?: 0,
            averageRating = averageRating,
            totalPagesRead = totalPagesRead,
            topTags = topTags,
        )
    }

    override fun close() {
        database.close()
    }

    private fun loadRowsWithTags(connection: Connection, statement: PreparedStatement): List<BookDto> {
        val rows = statement.executeQuery().use { result ->
            generateSequence { result.takeIf(ResultSet::next) }
                .map { result -> readBook(result, emptyList()) }
                .toList()
        }
        if (rows.isEmpty()) {
            return rows
        }
        val allTags = when (tagLoading) {
            TagLoading.BATCH -> tagsFor(connection, rows.map(BookDto::id))
            TagLoading.PER_BOOK -> rows.associate { it.id to tagsFor(connection, it.id) }
        }
        return rows.map { it.copy(tags = allTags[it.id].orEmpty()) }
    }

    private fun tagsFor(connection: Connection, id: String): List<String> =
        connection.prepareStatement("SELECT tag FROM book_tags WHERE book_id = ? ORDER BY tag").use { statement ->
            statement.setString(1, id)
            statement.executeQuery().use(::readTags)
        }

    private fun tagsFor(connection: Connection, ids: Collection<String>): Map<String, List<String>> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        val placeholders = ids.joinToString(",") { "?" }
        val sql = "SELECT book_id, tag FROM book_tags WHERE book_id IN ($placeholders) ORDER BY book_id, tag"
        return connection.prepareStatement(sql).use { statement ->
            ids.forEachIndexed { index, id -> statement.setString(index + 1, id) }
            val result = linkedMapOf<String, MutableList<String>>()
            statement.executeQuery().use { rows ->
                while (rows.next()) {
                    result.getOrPut(rows.getString("book_id")) { mutableListOf() } += rows.getString("tag")
                }
            }
            result
        }
    }

    private fun readBook(connection: Connection, id: String, tags: List<String>): BookDto? =
        connection.prepareStatement("$BOOK_COLUMNS WHERE id = ?").use { statement ->
            statement.setString(1, id)
            statement.executeQuery().use { result -> result.takeIf(ResultSet::next)?.let { readBook(it, tags) } }
        }

    private fun readBook(result: ResultSet, tags: List<String>): BookDto = BookDto(
        id = result.getString("id"),
        title = result.getString("title"),
        author = result.getString("author"),
        publicationYear = result.getInt("publication_year"),
        totalPages = result.getInt("total_pages"),
        priority = Priority.valueOf(result.getString("priority")),
        status = ReadingStatus.valueOf(result.getString("status")),
        progressPages = result.getInt("progress_pages"),
        rating = result.getObject("rating")?.toString()?.toIntOrNull(),
        tags = tags,
        addedAt = result.getString("added_at"),
        updatedAt = result.getString("updated_at"),
    )

    private fun replaceTags(connection: Connection, book: BookDto) {
        connection.prepareStatement("DELETE FROM book_tags WHERE book_id = ?").use { statement ->
            statement.setString(1, book.id)
            statement.executeUpdate()
        }
        if (book.tags.isEmpty()) {
            return
        }
        connection.prepareStatement("INSERT INTO book_tags(book_id, tag) VALUES (?, ?)").use { statement ->
            book.tags.distinct().forEach { tag ->
                statement.setString(1, book.id)
                statement.setString(2, tag)
                statement.addBatch()
            }
            statement.executeBatch()
        }
    }

    private fun insertActivity(connection: Connection, activity: ActivityDto) {
        connection.prepareStatement(
            "INSERT INTO activity(occurred_at, kind, book_id, detail) VALUES (?, ?, ?, ?)",
        ).use { statement ->
            statement.setString(1, activity.occurredAt)
            statement.setString(2, activity.kind.name)
            statement.setString(3, activity.bookId)
            statement.setString(4, activity.detail)
            statement.executeUpdate()
        }
    }

    private fun <T> Connection.withTransaction(block: () -> T): T {
        val previousAutoCommit = autoCommit
        autoCommit = false
        return try {
            block().also { commit() }
        } catch (exception: java.sql.SQLException) {
            rollback()
            throw exception
        } finally {
            autoCommit = previousAutoCommit
        }
    }

    private fun PreparedStatement.bindBook(book: BookDto) {
        setString(INSERT_ID, book.id)
        setString(INSERT_TITLE, book.title)
        setString(INSERT_AUTHOR, book.author)
        setInt(INSERT_YEAR, book.publicationYear)
        setInt(INSERT_PAGES, book.totalPages)
        setString(INSERT_PRIORITY, book.priority.name)
        setString(INSERT_STATUS, book.status.name)
        setInt(INSERT_PROGRESS, book.progressPages)
        book.rating?.let { setInt(INSERT_RATING, it) } ?: setNull(INSERT_RATING, java.sql.Types.INTEGER)
        setString(INSERT_ADDED_AT, book.addedAt)
        setString(INSERT_UPDATED_AT, book.updatedAt)
    }

    private fun readActivity(result: ResultSet): ActivityDto = ActivityDto(
        occurredAt = result.getString("occurred_at"),
        kind = ActivityKind.valueOf(result.getString("kind")),
        bookId = result.getString("book_id"),
        detail = result.getString("detail"),
    )

    private fun readTags(result: ResultSet): List<String> = buildList {
        while (result.next()) {
            add(result.getString(1))
        }
    }

    private fun escapeLike(value: String): String =
        value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private companion object {
        const val BOOK_COLUMNS =
            "SELECT id, title, author, publication_year, total_pages, priority, status, " +
                "progress_pages, rating, added_at, updated_at FROM books"
        const val PRIORITY_ORDER =
            " ORDER BY CASE priority WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END, title COLLATE NOCASE"
        const val INSERT_ID = 1
        const val INSERT_TITLE = 2
        const val INSERT_AUTHOR = 3
        const val INSERT_YEAR = 4
        const val INSERT_PAGES = 5
        const val INSERT_PRIORITY = 6
        const val INSERT_STATUS = 7
        const val INSERT_PROGRESS = 8
        const val INSERT_RATING = 9
        const val INSERT_ADDED_AT = 10
        const val INSERT_UPDATED_AT = 11
        const val UPDATE_TITLE = 1
        const val UPDATE_AUTHOR = 2
        const val UPDATE_YEAR = 3
        const val UPDATE_PAGES = 4
        const val UPDATE_PRIORITY = 5
        const val UPDATE_STATUS = 6
        const val UPDATE_PROGRESS = 7
        const val UPDATE_RATING = 8
        const val UPDATE_UPDATED_AT = 9
        const val UPDATE_ID = 10
    }
}

