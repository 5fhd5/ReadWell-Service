package io.github.readwell.server

import io.github.readwell.server.persistence.SqliteBookRepository
import io.github.readwell.server.persistence.SqliteDatabase
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

fun main(args: Array<String>) {
    val config = ServerConfig.from(args)
    val database = SqliteDatabase(config.databasePath)
    val repository = SqliteBookRepository(database, config.tagLoading)
    val service = BookService(repository)
    embeddedServer(
        factory = Netty,
        host = config.host,
        port = config.port,
    ) {
        monitor.subscribe(ApplicationStopped) {
            repository.close()
        }
        readWellModule(service)
    }.start(wait = true)
}

