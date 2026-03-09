package main.Execution

import kotlinx.coroutines.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.AfterEach
import java.io.File
import kotlin.test.*

class ExecutorTest {
    private lateinit var queue: Queue
    private lateinit var tempDir: File

    @BeforeEach
    fun setup() {
        queue = Queue(checkIntervalMs = 100)
        tempDir = File("temp_test_dir")
        tempDir.mkdir()
    }

    @AfterEach
    fun teardown() {
        queue.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun `test simple command`() = runBlocking {
        var finished = false
        var resultStdout = ""
        queue.enqueue("echo 'Hello world'") { status, logs ->
            resultStdout = logs.trim()
            finished = true
        }

        val startTime = System.currentTimeMillis()
        while (!finished && System.currentTimeMillis() - startTime < 5000) {
            delay(100)
        }

        assertTrue(finished, "Job did not finish in time")
        assertEquals("Hello world", resultStdout)
    }

    @Test
    fun `test working directory`() = runBlocking {
        var finished = false
        var resultStdout = ""
        queue.enqueue("pwd", workingDir = tempDir.absolutePath) { status, logs ->
            resultStdout = logs.trim()
            finished = true
        }

        val startTime = System.currentTimeMillis()
        while (!finished && System.currentTimeMillis() - startTime < 5000) {
            delay(100)
        }

        assertTrue(finished, "Job did not finish in time")
        assertTrue(resultStdout.contains("temp_test_dir"), "Output $resultStdout should contain temp_test_dir")
    }

    @Test
    fun `test resource limits`() = runBlocking {
        // Create an executor that will never run due to low limits
        var finished = false
        queue.enqueue("echo 'This should not run'", maxCpuLoad = -1.0, maxMemoryUsage = -1.0) { _, _ ->
            finished = true
        }

        delay(1000)
        assertFalse(finished, "Job should not have finished because of resource limits")
    }

    @Test
    fun `test reading logs while running`() = runBlocking {
        val executor = Executor()
        
        // This job takes some time
        val job = launch {
            executor.run("echo 'Line 1' && sleep 1 && echo 'Line 2'")
        }

        // Wait for first line
        val startTime = System.currentTimeMillis()
        while (!executor.getLogs().contains("Line 1") && System.currentTimeMillis() - startTime < 2000) {
            delay(100)
        }

        assertTrue(executor.getLogs().contains("Line 1"), "Should see 'Line 1' in logs")
        assertFalse(executor.getLogs().contains("Line 2"), "Should NOT see 'Line 2' yet")

        job.join()
        assertTrue(executor.getLogs().contains("Line 2"), "Should see 'Line 2' now")
    }

    @Test
    fun `test timeout`() = runBlocking {
        var finished = false
        var logs = ""
        var exitCode: Int? = -999
        
        queue.enqueue("sleep 5 && echo 'Done'", timeoutMs = 1000) { code, l ->
            exitCode = code
            logs = l
            finished = true
        }

        val startTime = System.currentTimeMillis()
        while (!finished && System.currentTimeMillis() - startTime < 3000) {
            delay(100)
        }

        assertTrue(finished, "Job did not finish after timeout")
        assertEquals(-1, exitCode, "Exit code should be -1 for timeout")
        assertTrue(logs.contains("timed out"), "Logs should contain timeout error")
    }

    @Test
    fun `test cancellation`() = runBlocking {
        val id = queue.enqueue("sleep 5 && echo 'Done'")
        
        delay(700) // Wait for initialization (500ms) and start running
        
        val job = queue.getJob(id)
        assertNotNull(job)
        assertTrue(job.status == JobStatus.RUNNING || job.status == JobStatus.INITIALIZING)
        
        val cancelled = queue.cancelJob(id)
        assertTrue(cancelled, "Job should be cancelled")
        assertEquals(JobStatus.CANCELLED, queue.getJob(id)?.status)
        
        delay(1000)
        // Ensure it didn't finish normally
        assertNotEquals(JobStatus.COMPLETED, queue.getJob(id)?.status)
    }
}
