package main.api

import main.Execution.Queue
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.*

class ApiHandlerTest {
    @Test
    fun testRoot() = testApplication {
        val queue = Queue()
        application {
            configureRouting(queue)
        }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("This is a simple API"))
    }

    @Test
    fun testHealthcheck() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }
        val response = client.get("/healthcheck")
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.body<Map<String, String>>()
        assertEquals("OK", body["status"])
    }

    @Test
    fun testNotFound() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }
        val response = client.get("/api/not-found")
        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = response.body<Map<String, String>>()
        assertEquals("Not Found", body["error"])
    }

    @Test
    fun testBadRequest() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }
        val response = client.get("/api/status") // Missing id
        assertEquals(HttpStatusCode.BadRequest, response.status)
        val body = response.body<Map<String, String>>()
        assertTrue(body["error"]!!.contains("Missing id"))

        val executeResponse = client.post("/api/execute") {
            contentType(ContentType.Application.Json)
            setBody("{}") // Empty or invalid body
        }
        assertEquals(HttpStatusCode.BadRequest, executeResponse.status)
        val executeBody = executeResponse.body<Map<String, String>>()
        assertTrue(executeBody["error"]!!.contains("Invalid request"))
    }

    @Test
    fun testExecuteAndStatus() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }

        // 1. Execute command
        val executeResponse = client.post("/api/execute") {
            contentType(ContentType.Application.Json)
            setBody(ExecuteRequest(command = "echo 'test'"))
        }
        assertEquals(HttpStatusCode.OK, executeResponse.status)
        val executeBody = executeResponse.body<Map<String, String>>()
        val id = executeBody["id"]!!

        // 2. Check status (wait for completion)
        var jobStatus = ""
        repeat(10) {
            val statusResponse = client.get("/api/status?id=$id")
            assertEquals(HttpStatusCode.OK, statusResponse.status)
            jobStatus = statusResponse.body<Map<String, String>>()["status"]!!
            if (jobStatus == "COMPLETED") return@repeat
            kotlinx.coroutines.delay(500)
        }
        assertEquals("COMPLETED", jobStatus)

        // 3. Get logs
        val logResponse = client.get("/api/log?id=$id")
        assertEquals(HttpStatusCode.OK, logResponse.status)
        val logs = logResponse.body<Map<String, String>>()["logs"]!!
        assertEquals("test", logs.trim())
    }

    @Test
    fun testQueue() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }

        client.post("/api/execute") {
            contentType(ContentType.Application.Json)
            setBody(ExecuteRequest(command = "sleep 1"))
        }

        val queueResponse = client.get("/api/queue")
        assertEquals(HttpStatusCode.OK, queueResponse.status)
        val jobs = queueResponse.body<List<JsonObject>>()
        assertTrue(jobs.isNotEmpty())
        assertEquals("sleep 1", jobs[0]["command"]?.jsonPrimitive?.content)
    }

    @Test
    fun testCancel() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }

        // 1. Submit a long job
        val executeResponse = client.post("/api/execute") {
            contentType(ContentType.Application.Json)
            setBody(ExecuteRequest(command = "sleep 10"))
        }
        val id = executeResponse.body<Map<String, String>>()["id"]!!

        // 2. Cancel it
        val cancelResponse = client.delete("/api/cancel?id=$id")
        assertEquals(HttpStatusCode.OK, cancelResponse.status)
        assertEquals("Cancelled", cancelResponse.body<Map<String, String>>()["status"])

        // 3. Verify status
        val statusResponse = client.get("/api/status?id=$id")
        assertEquals("CANCELLED", statusResponse.body<Map<String, String>>()["status"])
    }

    @Test
    fun testTimeout() = testApplication {
        val queue = Queue()
        val client = createClient {
            install(ContentNegotiation) {
                json()
            }
        }
        application {
            configureRouting(queue)
        }

        // 1. Submit with small timeout
        val executeResponse = client.post("/api/execute") {
            contentType(ContentType.Application.Json)
            setBody(ExecuteRequest(command = "sleep 5", timeoutMs = 100))
        }
        val id = executeResponse.body<Map<String, String>>()["id"]!!

        // 2. Wait and check status
        var jobStatus = ""
        repeat(10) {
            val statusResponse = client.get("/api/status?id=$id")
            jobStatus = statusResponse.body<Map<String, String>>()["status"]!!
            if (jobStatus == "FAILED") return@repeat
            kotlinx.coroutines.delay(500)
        }
        assertEquals("FAILED", jobStatus)

        // 3. Verify logs contain timeout
        val logResponse = client.get("/api/log?id=$id")
        assertTrue(logResponse.body<Map<String, String>>()["logs"]!!.contains("timed out"))
    }
}
