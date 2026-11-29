package io.github.readwell.server.persistence

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.nio.file.Files
import java.nio.file.Path

class SqliteDatabase(databasePath: Path) : AutoCloseable {
    private val dataSource: HikariDataSource

    init {
        databasePath.toAbsolutePath().parent?.let(Files::createDirectories)
        val config = HikariConfig().apply {
            jdbcUrl = "jdbc:sqlite:${databasePath.toAbsolutePath()}"
            driverClassName = "org.sqlite.JDBC"
            maximumPoolSize = MAX_POOL_SIZE
            minimumIdle = 1
            connectionTimeout = CONNECTION_TIMEOUT_MS
            connectionInitSql = "PRAGMA foreign_keys=ON"
            poolName = "readwell-sqlite"
        }
        dataSource = HikariDataSource(config)
        migrate()
    }

    fun <T> connection(block: (java.sql.Connection) -> T): T = dataSource.connection.use(block)

    fun healthy(): Boolean =
        runCatching {
            connection { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT 1").use { result -> result.next() }
                }
            }
        }.getOrDefault(false)

    override fun close() {
        dataSource.close()
    }

    private fun migrate() {
        connection { connection ->
            connection.autoCommit = false
            try {
                connection.createStatement().use { statement ->
                    SCHEMA.forEach(statement::execute)
                }
                connection.commit()
            } catch (exception: java.sql.SQLException) {
                connection.rollback()
                throw exception
            } finally {
                connection.autoCommit = true
            }
        }
    }

    private companion object {
        const val MAX_POOL_SIZE = 8
        const val CONNECTION_TIMEOUT_MS = 10_000L

        val SCHEMA = listOf(
            """
            CREATE TABLE IF NOT EXISTS books (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                publication_year INTEGER NOT NULL,
                total_pages INTEGER NOT NULL,
                priority TEXT NOT NULL,
                status TEXT NOT NULL,
                progress_pages INTEGER NOT NULL,
                rating INTEGER,
                added_at TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS book_tags (
                book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                tag TEXT NOT NULL,
                PRIMARY KEY (book_id, tag)
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS activity (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                occurred_at TEXT NOT NULL,
                kind TEXT NOT NULL,
                book_id TEXT NOT NULL,
                detail TEXT NOT NULL
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS idx_books_status_priority ON books(status, priority)",
            "CREATE INDEX IF NOT EXISTS idx_books_updated_at ON books(updated_at DESC)",
            "CREATE INDEX IF NOT EXISTS idx_activity_occurred_at ON activity(occurred_at DESC)",
        )
    }
}

