package main.Execution

import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue

@Serializable
enum class JobStatus {
    PENDING, INITIALIZING, RUNNING, COMPLETED, FAILED, CANCELLED
}

@Serializable
data class JobRecord(
    val id: String,
    val command: String,
    var status: JobStatus,
    var logs: String = "",
    var exitCode: Int? = null
)

class Queue(
    private val checkIntervalMs: Long = 1000
) {
    private val jobQueue = LinkedBlockingQueue<JobRequest>()
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val jobs = ConcurrentHashMap<String, JobRecord>()
    private val runningExecutors = ConcurrentHashMap<String, Executor>()

    data class JobRequest(
        val id: String,
        val command: String,
        val maxCpuLoad: Double,
        val maxMemoryUsage: Double,
        val timeoutMs: Long? = null,
        val user: String? = null,
        val workingDir: String? = null,
        val onComplete: (Int, String) -> Unit
    )

    init {
        scope.launch {
            processQueue()
        }
    }

    fun enqueue(
        command: String,
        maxCpuLoad: Double = Executor.DEFAULT_MAX_CPU_LOAD,
        maxMemoryUsage: Double = Executor.DEFAULT_MAX_MEMORY_USAGE,
        timeoutMs: Long? = null,
        user: String? = null,
        workingDir: String? = null,
        onComplete: (Int, String) -> Unit = { _, _ -> }
    ): String {
        val id = UUID.randomUUID().toString()
        val record = JobRecord(id, command, JobStatus.PENDING)
        jobs[id] = record
        jobQueue.put(JobRequest(id, command, maxCpuLoad, maxMemoryUsage, timeoutMs, user, workingDir, onComplete))
        return id
    }

    fun getJob(id: String): JobRecord? = jobs[id]

    fun getAllJobs(): List<JobRecord> = jobs.values.toList()

    fun cancelJob(id: String): Boolean {
        val job = jobs[id] ?: return false
        if (job.status == JobStatus.PENDING || job.status == JobStatus.INITIALIZING || job.status == JobStatus.RUNNING) {
            job.status = JobStatus.CANCELLED
            runningExecutors[id]?.stop()
            return true
        }
        return false
    }

    private suspend fun processQueue() {
        while (scope.isActive) {
            val job = jobQueue.peek()
            if (job != null) {
                val record = jobs[job.id]
                if (record?.status == JobStatus.CANCELLED) {
                    jobQueue.poll()
                    continue
                }

                val executor = Executor(job.maxCpuLoad, job.maxMemoryUsage)
                val canRun = executor.canRun()
                if (canRun) {
                    jobQueue.poll()
                    
                    record?.status = JobStatus.INITIALIZING
                    
                    // executor initialization
                    runningExecutors[job.id] = executor
                    
                    if (record?.status == JobStatus.CANCELLED) {
                        runningExecutors.remove(job.id)
                        continue
                    }
                    
                    record?.status = JobStatus.RUNNING
                    scope.launch {
                        try {
                            val exitCode = executor.run(job.command, job.workingDir, job.user, job.timeoutMs)
                            val logs = executor.getLogs()
                            
                            record?.let {
                                if (it.status != JobStatus.CANCELLED) {
                                    it.exitCode = exitCode
                                    it.logs = logs
                                    it.status = if (exitCode == 0) JobStatus.COMPLETED else JobStatus.FAILED
                                }
                            }
                            
                            job.onComplete(exitCode, logs)
                        } finally {
                            runningExecutors.remove(job.id)
                        }
                    }
                } else {
                    delay(checkIntervalMs)
                }
            } else {
                delay(checkIntervalMs)
            }
        }
    }

    fun shutdown() {
        scope.cancel()
    }
}