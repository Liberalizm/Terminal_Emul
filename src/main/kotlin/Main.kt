package main

import main.Execution.Queue
import main.api.configureRouting
import io.ktor.server.engine.*
import io.ktor.server.netty.*

fun main() {
    val queue = Queue(checkIntervalMs = 500)
    
    // Ensure queue is shut down when the application stops
    Runtime.getRuntime().addShutdownHook(Thread {
        println("Shutting down Queue...")
        queue.shutdown()
    })
    
    println("Starting Ktor server on port 8080...")
    embeddedServer(Netty, port = 8080) {
        configureRouting(queue)
    }.start(wait = true)
}