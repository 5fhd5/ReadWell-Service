package io.github.readwell.cli

import io.github.readwell.shared.RequestValidationException
import java.io.PrintWriter
import kotlin.system.exitProcess
import picocli.CommandLine

fun main(args: Array<String>) {
    exitProcess(runApplication(args))
}

internal fun runApplication(
    args: Array<String>,
    root: RootCommand = RootCommand(),
    stdout: PrintWriter = PrintWriter(System.out, true),
    stderr: PrintWriter = PrintWriter(System.err, true),
): Int {
    val commandLine = CommandLine(root).setOut(stdout).setErr(stderr)
    commandLine.parameterExceptionHandler = CommandLine.IParameterExceptionHandler { exception, _ ->
        stderr.println(exception.message)
        stderr.println("Try 'readwell --help' for usage.")
        2
    }
    commandLine.executionExceptionHandler = CommandLine.IExecutionExceptionHandler { exception, _, _ ->
        val exitCode = when (exception) {
            is ServiceUnavailableException -> {
                stderr.println(
                    "Error: ${exception.serverUrl} is unavailable. Start the ReadWell server or check --server.",
                )
                8
            }
            is ApiFailure -> {
                stderr.println("API error ${exception.statusCode} [${exception.code}]: ${exception.serverMessage}")
                exception.requestId?.let { stderr.println("Request ID: $it") }
                when (exception.statusCode) {
                    HTTP_NOT_FOUND -> 4
                    HTTP_UNPROCESSABLE -> 3
                    HTTP_CONFLICT -> 5
                    else -> EXIT_API_FAILURE
                }
            }
            is RequestValidationException -> {
                stderr.println("Error: ${exception.message}")
                3
            }
            else -> {
                stderr.println("Error: ${exception.message ?: exception::class.simpleName ?: "unexpected failure"}")
                1
            }
        }
        exitCode
    }
    @Suppress("SpreadOperator")
    return try {
        commandLine.execute(*args)
    } finally {
        root.close()
    }
}

private const val HTTP_NOT_FOUND = 404
private const val HTTP_UNPROCESSABLE = 422
private const val HTTP_CONFLICT = 409
private const val EXIT_API_FAILURE = 9
