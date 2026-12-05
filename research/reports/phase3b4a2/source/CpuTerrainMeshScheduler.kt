package com.dungeonMaster.rendering.terrain

import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.terrain.GameplayTerrainSurface
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

data class TerrainMeshRequestKey(val chunk: ChunkKey, val lod: RenderLod, val fingerprint: String)

data class TerrainMeshBuildResult(
    val key: TerrainMeshRequestKey,
    val epoch: Long,
    val data: TerrainMeshData?,
    val failure: Throwable?,
    val queueWaitNanos: Long,
    val buildNanos: Long,
    val completedNanos: Long
)

/** Owns CPU mesh work and keeps equivalent requests deduplicated until the caller publishes or discards them. */
class CpuTerrainMeshScheduler(
    queueCapacity: Int = 63,
    completionCapacity: Int = 32,
    private val maximumOutstandingBytes: Long = 64L * 1024 * 1024,
    private val build: (ExperimentalChunkSnapshot, RenderLod, GameplayTerrainSurface) -> TerrainMeshData = TerrainMeshBuilder::build,
    private val onFatalWorkerFailure: ((Throwable) -> Unit)? = null
) : AutoCloseable {
    private val lock = Any()
    private val outstanding = HashSet<TerrainMeshRequestKey>()
    private val reservedBytes = HashMap<TerrainMeshRequestKey, Long>()
    private val tasks = HashMap<TerrainMeshRequestKey, Runnable>()
    private val completed = ArrayBlockingQueue<TerrainMeshBuildResult>(completionCapacity)
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(queueCapacity), { task -> Thread(task, "terrain-cpu-mesh").apply {
            isDaemon = true
            onFatalWorkerFailure?.let { handler ->
                uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, failure -> handler(failure) }
            }
        } },
        ThreadPoolExecutor.AbortPolicy())
    @Volatile private var closed = false
    private var outstandingBytes = 0L

    init {
        require(queueCapacity > 0 && completionCapacity > 0 && maximumOutstandingBytes > 0L)
    }

    /** Returns false for duplicate work or when the bounded worker queue cannot accept the request. */
    fun submit(key: TerrainMeshRequestKey, epoch: Long, snapshot: ExperimentalChunkSnapshot,
               surface: GameplayTerrainSurface): Boolean = synchronized(lock) {
        check(!closed) { "Mesh scheduler is closed" }
        if (key in outstanding) return@synchronized false
        val reservation = estimateMaximumMeshBytes(snapshot)
        if (outstandingBytes + reservation > maximumOutstandingBytes) return@synchronized false
        outstanding.add(key)
        reservedBytes[key] = reservation
        outstandingBytes += reservation
        val queuedAt = System.nanoTime()
        val task = Runnable {
            val startedAt = System.nanoTime()
            val result = try {
                TerrainMeshBuildResult(key, epoch, build(snapshot, key.lod, surface), null,
                    startedAt - queuedAt, System.nanoTime() - startedAt, System.nanoTime())
            } catch (failure: Exception) {
                TerrainMeshBuildResult(key, epoch, null, failure,
                    startedAt - queuedAt, System.nanoTime() - startedAt, System.nanoTime())
            } catch (fatal: Throwable) {
                synchronized(lock) { releaseLocked(key) }
                throw fatal
            } finally {
                synchronized(lock) { tasks.remove(key) }
            }
            publishCompletion(result)
        }
        tasks[key] = task
        try {
            worker.execute(task)
            true
        } catch (_: RejectedExecutionException) {
            tasks.remove(key)
            releaseLocked(key)
            false
        }
    }

    fun pollCompleted(): TerrainMeshBuildResult? = completed.poll()

    /** Releases a completed request only after GPU publication or an explicit stale/failure discard. */
    fun release(key: TerrainMeshRequestKey) = synchronized(lock) { releaseLocked(key) }

    fun isPending(key: TerrainMeshRequestKey): Boolean = synchronized(lock) { key in outstanding }

    fun cancelQueued(predicate: (TerrainMeshRequestKey) -> Boolean): Int = synchronized(lock) {
        val cancelled = tasks.keys.filter(predicate)
        cancelled.count { key ->
            val task = tasks[key] ?: return@count false
            if (!worker.queue.remove(task)) return@count false
            tasks.remove(key)
            releaseLocked(key)
            true
        }
    }

    fun workerQueueSize(): Int = worker.queue.size
    fun completionQueueSize(): Int = completed.size
    fun outstandingByteReservation(): Long = synchronized(lock) { outstandingBytes }
    /** A non-interruptible build may outlive close; callers can observe that honestly. */
    fun workerTerminated(): Boolean = worker.isTerminated
    fun awaitWorkerTermination(timeout: Long, unit: TimeUnit): Boolean = worker.awaitTermination(timeout, unit)

    private fun publishCompletion(result: TerrainMeshBuildResult) {
        while (true) {
            val published = synchronized(lock) { !closed && completed.offer(result) }
            if (published) return
            if (closed || Thread.currentThread().isInterrupted) {
                synchronized(lock) { releaseLocked(result.key) }
                return
            }
            try { Thread.sleep(10) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        }
    }

    private fun releaseLocked(key: TerrainMeshRequestKey): Boolean {
        if (!outstanding.remove(key)) return false
        outstandingBytes -= reservedBytes.remove(key) ?: 0L
        return true
    }

    private fun estimateMaximumMeshBytes(snapshot: ExperimentalChunkSnapshot): Long {
        val vertices = snapshot.width.toLong() * snapshot.height
        val cells = (snapshot.width - 1L).coerceAtLeast(0L) * (snapshot.height - 1L).coerceAtLeast(0L)
        return vertices * 36L + cells * 12L
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            val cancelled = worker.shutdownNow()
            cancelled.forEach { task ->
                val key = tasks.entries.firstOrNull { it.value === task }?.key ?: return@forEach
                tasks.remove(key)
                releaseLocked(key)
            }
            while (true) {
                val result = completed.poll() ?: break
                releaseLocked(result.key)
            }
        }
    }
}
