package main.api

import main.Execution.Executor
import main.Execution.Queue
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable

@Serializable
data class ExecuteRequest(
    val command: String,
    val user: String? = null,
    val workingDir: String? = null,
    val maxCpuLoad: Double? = null,
    val maxMemoryUsage: Double? = null,
    val timeoutMs: Long? = null
)

fun Application.configureRouting(queue: Queue) {
    install(ContentNegotiation) {
        json()
    }

    install(StatusPages) {
        status(HttpStatusCode.NotFound) { call, status ->
            if (call.request.uri != "/") {
                call.respond(status, mapOf("error" to "Not Found"))
            }
        }
        exception<Throwable> { call, cause ->
            call.respond(HttpStatusCode.InternalServerError, mapOf("error" to (cause.message ?: "Internal Server Error")))
        }
    }

    routing {
        get("/") {
            call.respondText("""
                Remote Shell Execution API.
                You can use the following endpoints:
                - GET / : This message.
                - GET /healthcheck : Check if the server is running.
                - POST /api/execute : Trigger command execution.
                - GET /api/queue : Get queue status.
                - GET /api/status?id=ID : Check status of a specific process.
                - GET /api/log?id=ID : Get logs of a specific process.
                - DELETE /api/cancel?id=ID : Cancel a job.
            """.trimIndent())
        }

        post("/api/execute") {
            try {
                val request = call.receive<ExecuteRequest>()
                val id = queue.enqueue(
                    command = request.command,
                    maxCpuLoad = request.maxCpuLoad ?: Executor.DEFAULT_MAX_CPU_LOAD,
                    maxMemoryUsage = request.maxMemoryUsage ?: Executor.DEFAULT_MAX_MEMORY_USAGE,
                    timeoutMs = request.timeoutMs,
                    user = request.user,
                    workingDir = request.workingDir
                )
                call.respond(mapOf("id" to id))
            } catch (e: Exception) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid request: ${e.message}"))
            }
        }

        get("/api/queue") {
            call.respond(queue.getAllJobs())
        }

        get("/api/status") {
            val id = call.request.queryParameters["id"]
            if (id == null) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing id parameter"))
                return@get
            }
            val job = queue.getJob(id)
            if (job == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "Job not found"))
                return@get
            }
            call.respond(mapOf("status" to job.status))
        }

        get("/api/log") {
            val id = call.request.queryParameters["id"]
            if (id == null) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing id parameter"))
                return@get
            }
            val job = queue.getJob(id)
            if (job == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "Job not found"))
                return@get
            }
            call.respond(mapOf("logs" to job.logs))
        }

        delete("/api/cancel") {
            val id = call.request.queryParameters["id"]
            if (id == null) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing id parameter"))
                return@delete
            }
            val success = queue.cancelJob(id)
            if (success) {
                call.respond(mapOf("status" to "Cancelled"))
            } else {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "Job not found or cannot be cancelled"))
            }
        }

        get("/healthcheck") {
            call.respond(mapOf("status" to "OK"))
        }
    }
}
