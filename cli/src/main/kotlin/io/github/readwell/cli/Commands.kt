package io.github.readwell.cli

import io.github.readwell.shared.BookSort
import io.github.readwell.shared.CreateBookRequest
import io.github.readwell.shared.Priority
import io.github.readwell.shared.ReadingStatus
import io.github.readwell.shared.RequestValidationException
import io.github.readwell.shared.SharedValidation
import java.util.concurrent.Callable
import picocli.CommandLine.Command
import picocli.CommandLine.Option
import picocli.CommandLine.Parameters
import picocli.CommandLine.ParentCommand
import picocli.CommandLine.Spec
import picocli.CommandLine.Model.CommandSpec

@Command(name = "health", description = ["Check service and database health."], mixinStandardHelpOptions = true)
class HealthCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    override fun call(): Int {
        val health = root.gateway().health()
        spec.commandLine().out.println("Service: ${health.status}  Version: ${health.version}  Database: ${health.database}")
        return 0
    }
}

@Command(name = "add", description = ["Add a book through the REST API."], mixinStandardHelpOptions = true)
class AddCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--title"], required = true)
    lateinit var title: String

    @Option(names = ["--author"], required = true)
    lateinit var author: String

    @Option(names = ["--year"], required = true)
    var year: Int = 0

    @Option(names = ["--pages"], required = true)
    var pages: Int = 0

    @Option(names = ["--priority"], required = true)
    lateinit var priority: Priority

    @Option(names = ["--tag"])
    var tags: MutableList<String> = mutableListOf()

    override fun call(): Int {
        val currentYear = java.time.Year.now().value
        val request = SharedValidation.validateCreate(
            CreateBookRequest(title, author, year, pages, priority, tags.toSet()),
            currentYear,
        )
        val book = root.gateway().add(request)
        spec.commandLine().out.println("Added ${book.id.take(8)}: ${book.title}")
        return 0
    }
}

@Command(name = "list", description = ["List books from the service."], mixinStandardHelpOptions = true)
class ListCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--status"])
    var status: ReadingStatus? = null

    @Option(names = ["--priority"])
    var priority: Priority? = null

    @Option(names = ["--sort"], defaultValue = "PRIORITY")
    var sort: BookSort = BookSort.PRIORITY

    override fun call(): Int {
        spec.commandLine().out.println(TextFormat.bookTable(root.gateway().list(status, priority, sort)))
        return 0
    }
}

@Command(name = "search", description = ["Search the service catalogue."], mixinStandardHelpOptions = true)
class SearchCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", paramLabel = "QUERY")
    lateinit var query: String

    override fun call(): Int {
        spec.commandLine().out.println(TextFormat.bookTable(root.gateway().search(query)))
        return 0
    }
}

@Command(name = "show", description = ["Show a book by ID."], mixinStandardHelpOptions = true)
class ShowCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", paramLabel = "ID")
    lateinit var id: String

    override fun call(): Int {
        spec.commandLine().out.println(TextFormat.bookDetails(root.gateway().show(id)))
        return 0
    }
}

@Command(name = "progress", description = ["Record current-page progress."], mixinStandardHelpOptions = true)
class ProgressCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", paramLabel = "ID")
    lateinit var id: String

    @Option(names = ["--pages"], required = true)
    var pages: Int = 0

    override fun call(): Int {
        val book = root.gateway().progress(id, pages)
        spec.commandLine().out.println("Progress: ${book.progressPages}/${book.totalPages} (${book.progressPercent}%)")
        return 0
    }
}

@Command(name = "status", description = ["Change reading status."], mixinStandardHelpOptions = true)
class StatusCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", paramLabel = "ID")
    lateinit var id: String

    @Option(names = ["--set"], required = true)
    lateinit var status: ReadingStatus

    @Option(names = ["--rating"])
    var rating: Int? = null

    override fun call(): Int {
        val book = root.gateway().changeStatus(id, status, rating)
        spec.commandLine().out.println("${book.title}: ${book.status}")
        return 0
    }
}

@Command(name = "remove", description = ["Remove a book after confirmation."], mixinStandardHelpOptions = true)
class RemoveCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Parameters(index = "0", paramLabel = "ID")
    lateinit var id: String

    @Option(names = ["--yes"], description = ["Confirm removal."])
    var confirmed: Boolean = false

    override fun call(): Int {
        if (!confirmed) {
            throw RequestValidationException("confirmation", "Refusing removal without --yes.")
        }
        val book = root.gateway().remove(id)
        spec.commandLine().out.println("Removed: ${book.title}")
        return 0
    }
}

@Command(name = "history", description = ["Show recent activity."], mixinStandardHelpOptions = true)
class HistoryCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    @Option(names = ["--limit"], defaultValue = "$DEFAULT_HISTORY_LIMIT")
    var limit: Int = DEFAULT_HISTORY_LIMIT

    override fun call(): Int {
        spec.commandLine().out.println(TextFormat.history(root.gateway().history(limit)))
        return 0
    }
}

private const val DEFAULT_HISTORY_LIMIT = 50

@Command(name = "stats", description = ["Show reading statistics."], mixinStandardHelpOptions = true)
class StatsCommand : Callable<Int> {
    @ParentCommand
    lateinit var root: RootCommand

    @Spec
    lateinit var spec: CommandSpec

    override fun call(): Int {
        spec.commandLine().out.println(TextFormat.statistics(root.gateway().statistics()))
        return 0
    }
}

