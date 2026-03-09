package main.Execution

import java.io.File
import java.io.InputStream
import java.lang.management.ManagementFactory
import com.sun.management.OperatingSystemMXBean
import kotlinx.coroutines.*
import java.util.*

class Executor(
    private val maxCpuLoad: Double = DEFAULT_MAX_CPU_LOAD,
    private val maxMemoryUsage: Double = DEFAULT_MAX_MEMORY_USAGE
) {
    companion object {
        const val DEFAULT_MAX_CPU_LOAD = 1.0
        const val DEFAULT_MAX_MEMORY_USAGE = 1.0
    }
    private val osBean = ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean
    private val logs = Collections.synchronizedList(mutableListOf<String>())
    private var exitCode: Int? = null
    private var isRunning = false
    private var process: Process? = null

    fun canRun(): Boolean {
        val cpuLoad = osBean.cpuLoad
        val memoryUsage = getMemoryUsage()
        
        val cpuOk = if (cpuLoad >= 0) cpuLoad < maxCpuLoad else true
        val memOk = memoryUsage < maxMemoryUsage
        
        return cpuOk && memOk
    }

    private fun getMemoryUsage(): Double {
        val totalMemorySize = osBean.totalMemorySize
        val freeMemorySize = osBean.freeMemorySize
        if (totalMemorySize <= 0) return 0.0
        return (totalMemorySize - freeMemorySize).toDouble() / totalMemorySize
    }

    suspend fun run(
        command: String,
        workingDir: String? = null,
        user: String? = null,
        timeoutMs: Long? = null
    ): Int = withContext(Dispatchers.IO) {
        isRunning = true
        logs.clear()
        try {
            val fullCommand = if (user != null) {
                listOf("sudo", "-u", user, "/usr/bin/script", "-q", "/dev/null", "sh", "-c", command)
            } else {
                listOf("/usr/bin/script", "-q", "/dev/null", "sh", "-c", command)
            }

            val processBuilder = ProcessBuilder(fullCommand)
            workingDir?.let {
                val dir = File(it)
                if (dir.exists() && dir.isDirectory) {
                    processBuilder.directory(dir)
                } else {
                    throw IllegalArgumentException("Working directory does not exist or is not a directory: $it")
                }
            }

            val p = processBuilder.start()
            process = p
            
            val stdoutJob = launch { readStream(p.inputStream) }
            val stderrJob = launch { readStream(p.errorStream) }

            val code = if (timeoutMs != null) {
                if (p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    p.exitValue()
                } else {
                    p.destroyForcibly()
                    logs.add("Error: Execution timed out after $timeoutMs ms")
                    -1
                }
            } else {
                p.waitFor()
            }
            
            stdoutJob.join()
            stderrJob.join()
            exitCode = code
            code
        } catch (e: Exception) {
            logs.add("Error: ${e.message}")
            exitCode = -1
            -1
        } finally {
            isRunning = false
            process = null
        }
    }

    private suspend fun readStream(inputStream: InputStream) = withContext(Dispatchers.IO) {
        inputStream.bufferedReader().use { reader ->
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                logs.add(line)
            }
        }
    }

    fun getLogs(): String = logs.joinToString("\n")
    
    fun getExitCode(): Int? = exitCode
    
    fun isRunning(): Boolean = isRunning

    fun stop() {
        process?.destroyForcibly()
    }
}