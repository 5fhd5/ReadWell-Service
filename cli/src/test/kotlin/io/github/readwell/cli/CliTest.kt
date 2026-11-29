package io.github.readwell.cli

import io.github.readwell.shared.ActivityDto
import io.github.readwell.shared.BookDto
import io.github.readwell.shared.BookSort
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.HealthResponse
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.StatisticsResponse
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import picocli.CommandLine

class CliTest {
    @Test
    fun `parses server option and add fields`() {
        val root = RootCommand(FakeGateway())
        val commandLine = CommandLine(root)
        commandLine.parseArgs(
            "--server",
            "http://api:9090",
            "add",
            "--title",
            "Dune",
            "--author",
            "Frank Herbert",
            "--year",
            "1965",
            "--pages",
            "412",
            "--priority",
            "HIGH",
            "--tag",
            "classic",
        )
        val add = commandLine.subcommands["add"]?.commandSpec?.userObject() as AddCommand
        assertEquals("http://api:9090", root.serverUrl)
        assertEquals("Dune", add.title)
        assertEquals(listOf("classic"), add.tags)
    }

    @Test
    fun `executes list and lifecycle commands through gateway`() {
        val gateway = FakeGateway()
        val root = RootCommand(gateway)
        assertTrue(execute(root, "health").stdout.contains("Database: UP"))
        val added = execute(
            root,
            "add",
            "--title",
            "Dune",
            "--author",
            "Frank Herbert",
            "--year",
            "1965",
            "--pages",
            "300",
            "--priority",
            "HIGH",
        )
        assertEquals(0, added.exitCode)
        assertTrue(added.stdout.contains("Added"))
        val list = execute(root, "list")
        assertEquals(0, list.exitCode)
        assertTrue(list.stdout.contains("Dune"))
        assertTrue(execute(root, "search", "Dune").stdout.contains("Dune"))
        assertTrue(execute(root, "show", BOOK.id).stdout.contains("Frank Herbert"))

        val status = execute(root, "status", BOOK.id, "--set", "READING")
        assertEquals(0, status.exitCode)
        assertTrue(status.stdout.contains("READING"))
        val progress = execute(root, "progress", BOOK.id, "--pages", "42")
        assertEquals(0, progress.exitCode)
        assertTrue(progress.stdout.contains("42/300"))
        assertTrue(execute(root, "stats").stdout.contains("Total books"))
        assertTrue(execute(root, "history").stdout.contains("BOOK_ADDED"))
    }

    @Test
    fun `remove requires explicit confirmation`() {
        val root = RootCommand(FakeGateway())
        val refused = execute(root, "remove", BOOK.id)
        assertEquals(3, refused.exitCode)
        assertTrue(refused.stderr.contains("--yes"))
        val removed = execute(root, "remove", BOOK.id, "--yes")
        assertEquals(0, removed.exitCode)
        assertTrue(removed.stdout.contains("Removed: Dune"))
    }

    @Test
    fun `service outage produces graceful exit code and message`() {
        val gateway = FakeGateway().apply { unavailable = true }
        val result = execute(RootCommand(gateway), "health")
        assertEquals(8, result.exitCode)
        assertTrue(result.stderr.contains("unavailable"))
        assertTrue(result.stderr.contains("Start the ReadWell server"))
        assertTrue(!result.stderr.contains("Exception"))
    }

    @Test
    fun `API and validation failures produce defined exit codes`() {
        val root = RootCommand(FakeGateway())
        val validation = execute(
            root,
            "add",
            "--title",
            " ",
            "--author",
            "Author",
            "--year",
            "2020",
            "--pages",
            "100",
            "--priority",
            "HIGH",
        )
        assertEquals(3, validation.exitCode)

        val notFound = execute(RootCommand(FakeGateway().apply { failure = bookNotFound }), "show", "missing")
        assertEquals(4, notFound.exitCode)
        assertTrue(notFound.stderr.contains("BOOK_NOT_FOUND"))
    }

    @Test
    fun `help and invalid arguments use standard CLI output`() {
        val root = RootCommand(FakeGateway())
        assertTrue(execute(root, "--help").stdout.contains("Usage: readwell"))
        val invalid = execute(root, "list", "--status", "SOMEDAY")
        assertEquals(2, invalid.exitCode)
    }

    private fun execute(root: RootCommand, vararg args: String): CommandResult {
        val stdout = StringWriter()
        val stderr = StringWriter()
        val code = runApplication(
            args.toList().toTypedArray(),
            root,
            PrintWriter(stdout, true),
            PrintWriter(stderr, true),
        )
        return CommandResult(code, stdout.toString(), stderr.toString())
    }

    private data class CommandResult(val exitCode: Int, val stdout: String, val stderr: String)

    private class FakeGateway : ReadWellGateway {
        var unavailable: Boolean = false
        var failure: ApiFailure? = null
        private var current = BOOK

        override fun health(): HealthResponse {
            outage()
            return HealthResponse("UP", "test", "UP")
        }

        override fun add(request: CreateBookRequest): BookDto {
            outage()
            return current
        }

        override fun list(status: ReadingStatus?, priority: Priority?, sort: BookSort): List<BookDto> {
            outage()
            return listOf(current)
        }

        override fun search(query: String): List<BookDto> {
            outage()
            return listOf(current)
        }

        override fun show(id: String): BookDto {
            outage()
            return current
        }

        override fun progress(id: String, pages: Int): BookDto {
            outage()
            current = current.copy(progressPages = pages)
            return current
        }

        override fun changeStatus(id: String, status: ReadingStatus, rating: Int?): BookDto {
            outage()
            current = current.copy(status = status, rating = rating)
            return current
        }

        override fun remove(id: String): BookDto {
            outage()
            return current
        }

        override fun history(limit: Int): List<ActivityDto> {
            outage()
            return listOf(ActivityDto(NOW, io.github.readwell.shared.ActivityKind.BOOK_ADDED, BOOK.id, "Added"))
        }

        override fun statistics(): StatisticsResponse {
            outage()
            return StatisticsResponse(1, 1, 0, 0, null, 0, emptyList())
        }

        private fun outage() {
            if (unavailable) {
                throw ServiceUnavailableException("http://localhost:8080")
            }
            failure?.let { throw it }
        }
    }

    private companion object {
        const val NOW = "2026-11-29T00:00:00Z"
        val BOOK = BookDto(
            id = "00000000-0000-4000-8000-000000000001",
            title = "Dune",
            author = "Frank Herbert",
            publicationYear = 1965,
            totalPages = 300,
            priority = Priority.HIGH,
            status = ReadingStatus.TO_READ,
            progressPages = 0,
            tags = listOf("classic"),
            addedAt = NOW,
            updatedAt = NOW,
        )
        val bookNotFound = ApiFailure(404, "BOOK_NOT_FOUND", "No book", "request-1")
    }
}

