package io.github.readwell.server

import java.nio.file.Path
import java.nio.file.Paths

data class ServerConfig(
    val host: String,
    val port: Int,
    val databasePath: Path,
    val tagLoading: TagLoading,
) {
    companion object {
        fun from(args: Array<String>, environment: Map<String, String> = System.getenv()): ServerConfig {
            val options = args
                .filter { it.startsWith("--") && it.contains('=') }
                .associate { option ->
                    option.removePrefix("--").substringBefore('=') to option.substringAfter('=')
                }
            val port = options["port"]?.toIntOrNull()
                ?: environment["READWELL_PORT"]?.toIntOrNull()
                ?: DEFAULT_PORT
            if (port !in MIN_PORT..MAX_PORT) {
                error("Port must be between $MIN_PORT and $MAX_PORT.")
            }
            return ServerConfig(
                host = options["host"] ?: environment["READWELL_HOST"] ?: "0.0.0.0",
                port = port,
                databasePath = Paths.get(
                    options["db"]
                        ?: environment["READWELL_DB_PATH"]
                        ?: Paths.get(System.getProperty("user.home"), ".readwell-service", "readwell.db").toString(),
                ),
                tagLoading = TagLoading.from(
                    options["tag-loading"] ?: environment["READWELL_TAG_LOADING"] ?: "batch",
                ),
            )
        }

        private const val DEFAULT_PORT = 8080
        private const val MIN_PORT = 1
        private const val MAX_PORT = 65_535
    }
}

enum class TagLoading {
    BATCH,
    PER_BOOK,
    ;

    companion object {
        fun from(raw: String): TagLoading =
            entries.firstOrNull { it.name.equals(raw.replace('-', '_'), ignoreCase = true) }
                ?: error("Tag-loading mode must be 'batch' or 'per-book'.")
    }
}

