package io.github.readwell.cli

import picocli.CommandLine.Command
import picocli.CommandLine.Option
import picocli.CommandLine.ParameterException
import picocli.CommandLine.ScopeType
import picocli.CommandLine.Spec
import picocli.CommandLine.Model.CommandSpec

@Command(
    name = "readwell",
    mixinStandardHelpOptions = true,
    version = ["ReadWell client 1.0.0"],
    description = ["Command-line client for the ReadWell REST service."],
    subcommands = [
        HealthCommand::class,
        AddCommand::class,
        ListCommand::class,
        SearchCommand::class,
        ShowCommand::class,
        ProgressCommand::class,
        StatusCommand::class,
        RemoveCommand::class,
        HistoryCommand::class,
        StatsCommand::class,
    ],
)
class RootCommand(
    internal val injectedGateway: ReadWellGateway? = null,
) : Runnable {
    @Spec
    lateinit var commandSpec: CommandSpec

    @Option(
        names = ["--server"],
        scope = ScopeType.INHERIT,
        paramLabel = "URL",
        defaultValue = "http://localhost:8080",
        description = ["ReadWell service URL (default: \${DEFAULT-VALUE})."],
    )
    var serverUrl: String = "http://localhost:8080"

    private var gateway: ReadWellGateway? = null

    override fun run() {
        throw ParameterException(commandSpec.commandLine(), "Specify a command. Use --help to see commands.")
    }

    internal fun gateway(): ReadWellGateway =
        gateway ?: (injectedGateway ?: RemoteReadWellGateway(serverUrl)).also { gateway = it }

    internal fun close() {
        (gateway as? AutoCloseable)?.close()
    }
}

