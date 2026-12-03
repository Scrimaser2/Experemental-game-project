package com.dungeonMaster.runtime.streaming

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.terrainresearch.*

import java.util.ArrayDeque
import java.util.PriorityQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.floor
import kotlin.math.max

@JvmInline value class InterestSourceId(val value: String) { init { require(value.isNotBlank()) } }
enum class InterestPriority(val rank: Int) { BACKGROUND(0), NORMAL(1), IMPORTANT(2), URGENT(3) }
data class SpatialInterest(
    val position: WorldPosition,
    val activeRadiusChunks: Int = 2,
    val prefetchRadiusChunks: Int = 3,
    val priority: InterestPriority = InterestPriority.NORMAL,
    val materializationProfile: String = "baseline",
    val prefetchEnabled: Boolean = true
) {
    init { require(activeRadiusChunks >= 0 && prefetchRadiusChunks >= activeRadiusChunks && prefetchRadiusChunks <= 8 && materializationProfile.isNotBlank()) }
}
interface SpatialInterestSource { val id: InterestSourceId; fun currentInterest(): SpatialInterest }

data class MaterializationRequestKey(
    val worldId: String, val configurationId: String, val authoritativeContextRevision: String,
    val partitionId: String, val chunk: ChunkKey,
    val sampleSpacingM: Int, val spatialContractVersion: String, val generationRevision: String,
    val constraintInfluenceRadiusM: Double, val profile: String
)
enum class ChunkMaterializationState { UNLOADED, QUEUED, GENERATING, READY, ACTIVE, CACHED, CANCELLED, FAILED, RESTRICTED }
data class ChunkLifecycleView(val key: MaterializationRequestKey, val state: ChunkMaterializationState,
    val snapshot: ExperimentalChunkSnapshot? = null, val failure: String? = null)
data class ChunkStreamingConfig(
    val worldExtentM: Double = WorldSpatialConfig.BASELINE.worldExtentM,
    val chunkSizeM: Int = WorldSpatialConfig.BASELINE.chunkSizeM, val sampleSpacingM: Int = 25,
    val maximumActiveChunks: Int = 64, val maximumPrefetchChunks: Int = 64, val maximumQueuedRequests: Int = 128,
    val maximumCachedChunks: Int = 128, val estimatedSnapshotBudgetBytes: Long = 128L * 1024 * 1024,
    val maxCompletionsPerUpdate: Int = 4, val completionBudgetNanos: Long = 2_000_000L,
    val spatialContractVersion: String = "l1-spatial-v1", val generationRevision: String = "experimental-l2-v3",
    val maximumInterestSources: Int = 16,
    val spatialConfig: WorldSpatialConfig = WorldSpatialConfig(worldExtentM = worldExtentM, chunkSizeM = chunkSizeM)
) {
    init {
        require(worldExtentM == spatialConfig.worldExtentM && chunkSizeM == spatialConfig.chunkSizeM)
        require(worldExtentM > 0 && chunkSizeM > 0 && sampleSpacingM > 0)
        require(maximumActiveChunks > 0 && maximumPrefetchChunks >= 0 && maximumQueuedRequests > 0)
        require(maximumCachedChunks >= 0 && estimatedSnapshotBudgetBytes > 0 && maxCompletionsPerUpdate > 0 && completionBudgetNanos > 0 && maximumInterestSources > 0)
    }
}
data class ChunkStreamingStatistics(
    val requiredChunks: Int, val prefetchCandidates: Int, val queuedRequests: Int, val inFlightTasks: Int,
    val readyChunks: Int, val activeChunks: Int, val cachedInactiveChunks: Int, val restrictedChunks: Int,
    val failedRequests: Long, val completedRequests: Long, val deduplicatedRequests: Long,
    val cancelledQueuedRequests: Long, val obsoleteRunningRequests: Long, val discardedStaleResults: Long,
    val cacheHits: Long, val cacheMisses: Long, val cacheEvictions: Long, val estimatedRetainedSnapshotBytes: Long,
    val queueHighWaterMark: Int, val deferredCandidates: Int, val completionBudgetOverruns: Long,
    val lastQueueWaitNanos: Long, val lastEndToEndNanos: Long, val lastMaterializationNanos: Long,
    val totalMaterializationNanos: Long, val workerUtilizationPercent: Double,
    val l1ProviderCache: RegionCacheStatistics?
)

/** One bounded worker materializes immutable snapshots; all lifecycle and interest mutations are serialized here. */
class ChunkStreamingManager(
    private val generator: ChunkMaterializer,
    private val config: ChunkStreamingConfig = ChunkStreamingConfig(),
    private val workerCount: Int = 1,
    private val estimatedBytes: (ExperimentalChunkSnapshot) -> Long = ::estimateSnapshotBytes
) : AutoCloseable {
    private data class Entry(var state: ChunkMaterializationState, var snapshot: ExperimentalChunkSnapshot? = null,
        var failure: String? = null, var epoch: Long = 0, var queuedAtNanos: Long = 0L,
        var lastUse: Long = 0, var interested: Boolean = false)
    private data class Candidate(val key: MaterializationRequestKey, val active: Boolean, val distance: Double,
        val priority: Int, val tie: String, val queuedAtNanos: Long, val agingRank: Int = 0)
    private data class Completion(val key: MaterializationRequestKey, val epoch: Long,
        val snapshot: ExperimentalChunkSnapshot?, val error: Throwable?, val elapsedNanos: Long,
        val providerStatistics: RegionCacheStatistics?)
    private val lock = Any()
    private val interests = linkedMapOf<InterestSourceId, SpatialInterest>()
    private val entries = linkedMapOf<MaterializationRequestKey, Entry>()
    private val cache = LinkedHashMapLru<MaterializationRequestKey, ExperimentalChunkSnapshot>()
    private val completions = java.util.concurrent.ArrayBlockingQueue<Completion>(1)
    private val worker = ThreadPoolExecutor(workerCount, workerCount, 0L, TimeUnit.MILLISECONDS,
        java.util.concurrent.ArrayBlockingQueue(1), { task -> Thread(task, "chunk-materializer").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy())
    private val queue = PriorityQueue<Candidate>(candidateOrder())
    private val deferred = linkedMapOf<MaterializationRequestKey, Candidate>()
    private var running: MaterializationRequestKey? = null
    private var runningEpoch = 0L
    private var sequence = 0L
    private var closed = false
    private var paused = false
    private var requiredCount = 0
    private var prefetchCount = 0
    private var failed = 0L; private var completed = 0L; private var deduplicated = 0L
    private var cancelledQueued = 0L; private var obsoleteRunning = 0L; private var discardedStale = 0L
    private var cacheHits = 0L; private var cacheMisses = 0L; private var evictions = 0L
    private var queueHigh = 0; private var deferredCandidates = 0; private var budgetOverruns = 0L
    private var budgetDeferredCandidates = 0
    private var lastQueueWait = 0L; private var lastEndToEnd = 0L; private var lastMaterialize = 0L; private var totalMaterialize = 0L
    private val managerStartedNanos = System.nanoTime()
    private var retainedBytes = 0L
    @Volatile private var lastProviderCacheStatistics: RegionCacheStatistics? = null

    init {
        require(workerCount == 1) { "Only one provider-safe materialization worker is currently supported" }
        require(generator.config.chunkSizeM == config.chunkSizeM && generator.config.sampleSpacingM == config.sampleSpacingM)
        require(generator.config.algorithmVersion == config.generationRevision) { "Request revision must match the configured generator" }
    }

    fun updateInterest(id: InterestSourceId, interest: SpatialInterest) = synchronized(lock) {
        checkOpen()
        require(interest.position.xMeters in 0.0..config.worldExtentM && interest.position.yMeters in 0.0..config.worldExtentM) { "Interest position outside world bounds" }
        require(id in interests || interests.size < config.maximumInterestSources) { "Spatial interest source budget reached" }
        interests[id] = interest; reconcile()
    }
    fun removeInterest(id: InterestSourceId) = synchronized(lock) { interests.remove(id); reconcile() }
    fun setSchedulingPaused(value: Boolean) = synchronized(lock) { paused = value; if (!value) dispatchNext() }
    fun clearEligibleInactiveCache() = synchronized(lock) {
        val victims = cache.keys().toList()
        victims.forEach { key -> cache.remove(key); entries.remove(key); evictions++ }
        retainedBytes = cache.values().sumOf(estimatedBytes)
    }

    /** Publishes only already-finished work; generation never runs on this caller's thread. */
    fun update() = synchronized(lock) {
        checkOpen()
        reprioritizeQueue()
        refillQueue()
        val start = System.nanoTime(); var count = 0
        while (count < config.maxCompletionsPerUpdate && System.nanoTime() - start < config.completionBudgetNanos) {
            val result = completions.poll() ?: break
            count++
            lastProviderCacheStatistics = result.providerStatistics ?: lastProviderCacheStatistics
            val entry = entries[result.key]
            if (running == result.key) running = null
            val valid = entry != null && entry.epoch == result.epoch && entry.interested && result.key.worldId == generatorWorldId() &&
                result.key.configurationId == generatorConfigurationId() && result.key.authoritativeContextRevision == generator.authoritativeContextRevision()
            if (!valid) {
                discardedStale++
                if (entry != null && entry.snapshot == null) entry.state = if (entry.interested) ChunkMaterializationState.UNLOADED else ChunkMaterializationState.CANCELLED
                reconcile()
                continue
            }
            lastEndToEnd = System.nanoTime() - entry!!.queuedAtNanos
            lastQueueWait = max(0L, lastEndToEnd - result.elapsedNanos)
            lastMaterialize = result.elapsedNanos; totalMaterialize += result.elapsedNanos
            if (result.error != null || result.snapshot == null) {
                entry!!.state = ChunkMaterializationState.FAILED; entry.failure = result.error?.let { "${it::class.simpleName}: ${it.message}" } ?: "No snapshot"; failed++
            } else {
                val snapshot = result.snapshot
                if (snapshot.identity.stableId != result.resultKey()) {
                    entry!!.state = ChunkMaterializationState.FAILED; entry.failure = "Materialized identity mismatch"; failed++
                } else {
                    entry!!.failure = null; completed++
                    val activating = isActive(result.key.chunk)
                    val activeCount = entries.values.count { it.state == ChunkMaterializationState.ACTIVE || it.state == ChunkMaterializationState.RESTRICTED }
                    if (activating && activeCount < config.maximumActiveChunks) makeRoomForActive(result.key, estimatedBytes(snapshot))
                    val otherSnapshotBytes = entries.filterKeys { it != result.key }.values.sumOf { it.snapshot?.let(estimatedBytes) ?: 0L }
                    if (activating && (activeCount >= config.maximumActiveChunks || otherSnapshotBytes + estimatedBytes(snapshot) > config.estimatedSnapshotBudgetBytes)) {
                        entry.state = ChunkMaterializationState.FAILED
                        entry.failure = "Active snapshot resource budget reached; request requires a new interest revision to retry"
                        failed++
                    } else {
                        entry.snapshot = snapshot
                        if (activating && !isSuitableForGameplay(snapshot)) entry.state = ChunkMaterializationState.RESTRICTED
                        else if (activating) entry.state = ChunkMaterializationState.ACTIVE
                        else { entry.state = ChunkMaterializationState.CACHED; putCache(result.key, snapshot) }
                    }
                }
            }
        }
        if (completions.isNotEmpty() && System.nanoTime() - start >= config.completionBudgetNanos) budgetOverruns++
        refillQueue()
        dispatchNext()
    }

    /** Baseline-suitable snapshots only; restricted diagnostic data is available through lifecycle(). */
    fun activeChunks(): List<ExperimentalChunkSnapshot> = synchronized(lock) { entries.values.filter { it.state == ChunkMaterializationState.ACTIVE }.mapNotNull { it.snapshot } }
    fun lifecycle(): List<ChunkLifecycleView> = synchronized(lock) { entries.map { (key, value) -> ChunkLifecycleView(key, value.state, value.snapshot, value.failure) } }
    fun statistics(): ChunkStreamingStatistics = synchronized(lock) {
        ChunkStreamingStatistics(requiredCount, prefetchCount, queue.size, if (running == null) 0 else 1,
            entries.values.count { it.state == ChunkMaterializationState.READY }, entries.values.count { it.state == ChunkMaterializationState.ACTIVE },
            cache.size, entries.values.count { it.state == ChunkMaterializationState.RESTRICTED }, failed, completed, deduplicated,
            cancelledQueued, obsoleteRunning, discardedStale, cacheHits, cacheMisses, evictions,
            entries.values.sumOf { it.snapshot?.let(estimatedBytes) ?: 0L }, queueHigh, deferredCandidates,
            budgetOverruns, lastQueueWait, lastEndToEnd, lastMaterialize, totalMaterialize,
            (totalMaterialize.toDouble() / (System.nanoTime() - managerStartedNanos).coerceAtLeast(1L) * 100.0).coerceAtMost(100.0),
            lastProviderCacheStatistics)
    }

    private fun reconcile() {
        val candidates = linkedMapOf<MaterializationRequestKey, Candidate>()
        interests.values.forEach { interest ->
            val lastChunk = kotlin.math.ceil(config.worldExtentM / config.chunkSizeM).toLong() - 1
            val centerX = floor(interest.position.xMeters / config.chunkSizeM).toLong().coerceAtMost(lastChunk)
            val centerY = floor(interest.position.yMeters / config.chunkSizeM).toLong().coerceAtMost(lastChunk)
            val maxRadius = if (interest.prefetchEnabled) interest.prefetchRadiusChunks else interest.activeRadiusChunks
            for (dy in -maxRadius..maxRadius) for (dx in -maxRadius..maxRadius) {
                val x = centerX + dx; val y = centerY + dy
                val minX = x * config.chunkSizeM.toDouble(); val minY = y * config.chunkSizeM.toDouble()
                if (minX >= config.worldExtentM || minY >= config.worldExtentM || minX + config.chunkSizeM <= 0 || minY + config.chunkSizeM <= 0) continue
                val chunk = ChunkKey(x, y); val active = max(kotlin.math.abs(dx), kotlin.math.abs(dy)) <= interest.activeRadiusChunks
                val key = requestKey(chunk, interest.materializationProfile)
                val distance = dx * dx + dy * dy.toDouble()
                val next = Candidate(key, active, distance, interest.priority.rank,
                    "${x.toString().padStart(12, '0')}:${y.toString().padStart(12, '0')}:${interest.materializationProfile}",
                    entries[key]?.queuedAtNanos?.takeIf { it > 0L } ?: System.nanoTime())
                val old = candidates[key]
                if (old == null || compareValuesBy(next, old, { if (it.active) 1 else 0 }, { it.priority }, { -it.distance }) > 0) candidates[key] = next
            }
        }
        val ordered = candidates.values.sortedWith(candidateOrder())
        requiredCount = ordered.count { it.active }; prefetchCount = ordered.size - requiredCount
        val allowed = ordered.filter { it.active }.take(config.maximumActiveChunks) +
            ordered.filterNot { it.active }.take(config.maximumPrefetchChunks)
        budgetDeferredCandidates = ordered.size - allowed.size
        deferredCandidates = budgetDeferredCandidates
        val activeKeys = allowed.filter { it.active }.map { it.key }.toSet()
        entries.values.forEach { it.interested = false }
        entries.entries.toList().forEach { (key, entry) ->
            val desired = allowed.any { it.key == key }
            entry.interested = desired
            if (!desired && entry.state == ChunkMaterializationState.QUEUED) { entry.state = ChunkMaterializationState.CANCELLED; entry.epoch++; cancelledQueued++ }
            if ((!desired || key !in activeKeys) && (entry.state == ChunkMaterializationState.ACTIVE || entry.state == ChunkMaterializationState.RESTRICTED)) {
                entry.state = if (entry.snapshot != null) ChunkMaterializationState.CACHED else ChunkMaterializationState.UNLOADED
                entry.snapshot?.let { putCache(key, it) }
            }
            if (desired && entry.snapshot != null && key in activeKeys && entry.state == ChunkMaterializationState.CACHED) { cache.remove(key); retainedBytes = cache.values().sumOf(estimatedBytes); entry.state = if (isSuitableForGameplay(entry.snapshot!!)) ChunkMaterializationState.ACTIVE else ChunkMaterializationState.RESTRICTED; cacheHits++ }
        }
        entries.entries.removeIf { (key, entry) ->
            !entry.interested && key != running && entry.snapshot == null && entry.state in setOf(ChunkMaterializationState.CANCELLED, ChunkMaterializationState.FAILED, ChunkMaterializationState.UNLOADED)
        }
        if (running != null && entries[running]?.interested == false) { obsoleteRunning++; entries[running]?.epoch = (entries[running]?.epoch ?: 0) + 1 }
        queue.clear()
        deferred.clear()
        allowed.forEach { candidate ->
            val existing = entries[candidate.key]
            if (existing != null && existing.state == ChunkMaterializationState.QUEUED) { queue += candidate; return@forEach }
            if (existing != null && existing.state !in setOf(ChunkMaterializationState.UNLOADED, ChunkMaterializationState.CANCELLED)) { if (existing.state == ChunkMaterializationState.GENERATING || existing.snapshot != null) deduplicated++; return@forEach }
            val cached = cache.remove(candidate.key)
            if (cached != null) {
                retainedBytes = cache.values().sumOf(estimatedBytes); cacheHits++
                val e = existing ?: Entry(ChunkMaterializationState.CACHED).also { entries[candidate.key] = it }
                e.snapshot = cached; e.interested = true; e.state = if (candidate.active) if (isSuitableForGameplay(cached)) ChunkMaterializationState.ACTIVE else ChunkMaterializationState.RESTRICTED else ChunkMaterializationState.CACHED
                return@forEach
            }
            cacheMisses++
            val e = existing ?: Entry(ChunkMaterializationState.UNLOADED).also { entries[candidate.key] = it }
            if (queue.size >= config.maximumQueuedRequests) { e.interested = true; deferred[candidate.key] = candidate; return@forEach }
            e.state = ChunkMaterializationState.QUEUED; e.interested = true; e.epoch++; e.queuedAtNanos = candidate.queuedAtNanos
            queue += candidate
        }
        queueHigh = max(queueHigh, queue.size)
        deferredCandidates = budgetDeferredCandidates + deferred.size
        reprioritizeQueue()
        dispatchNext()
    }

    /** Aging changes are applied only at explicit scheduler ticks, then the heap is rebuilt. */
    private fun reprioritizeQueue() {
        val now = System.nanoTime()
        val queued = queue.toList().map { candidate ->
            candidate.copy(agingRank = ((now - candidate.queuedAtNanos) / TimeUnit.SECONDS.toNanos(5)).toInt().coerceIn(0, 6))
        }
        queue.clear(); queue.addAll(queued)
        deferred.replaceAll { _, candidate ->
            candidate.copy(agingRank = ((now - candidate.queuedAtNanos) / TimeUnit.SECONDS.toNanos(5)).toInt().coerceIn(0, 6))
        }
    }

    /** Promotes bounded deferred work whenever capacity opens, without requiring a new camera update. */
    private fun refillQueue() {
        if (closed || deferred.isEmpty()) return
        val iterator = deferred.entries.iterator()
        while (queue.size < config.maximumQueuedRequests && iterator.hasNext()) {
            val (key, candidate) = iterator.next()
            iterator.remove()
            val entry = entries[key] ?: continue
            if (!entry.interested || entry.state !in setOf(ChunkMaterializationState.UNLOADED, ChunkMaterializationState.CANCELLED)) continue
            entry.state = ChunkMaterializationState.QUEUED
            entry.epoch++
            entry.queuedAtNanos = candidate.queuedAtNanos
            queue += candidate
        }
        deferredCandidates = budgetDeferredCandidates + deferred.size
        queueHigh = max(queueHigh, queue.size)
    }

    private fun dispatchNext() {
        if (paused || closed || running != null || queue.isEmpty()) return
        val candidate = queue.poll() ?: return
        val entry = entries[candidate.key] ?: return
        if (!entry.interested) { entry.state = ChunkMaterializationState.CANCELLED; cancelledQueued++; dispatchNext(); return }
        entry.state = ChunkMaterializationState.GENERATING
        val epoch = entry.epoch; running = candidate.key; runningEpoch = epoch
        try {
            worker.execute {
                val start = System.nanoTime()
                var snapshot: ExperimentalChunkSnapshot? = null
                var error: Throwable? = null
                try { snapshot = generator.generate(candidate.key.chunk) } catch (t: Throwable) { error = t }
                val elapsed = System.nanoTime() - start
                val providerStatistics = try { generator.providerCacheStatistics() } catch (_: Throwable) { null }
                try { completions.put(Completion(candidate.key, epoch, snapshot, error, elapsed, providerStatistics)) }
                catch (_: InterruptedException) { Thread.currentThread().interrupt() }
                synchronized(lock) { if (!closed) { reprioritizeQueue(); refillQueue(); dispatchNext() } }
            }
        } catch (e: RuntimeException) { running = null; entry.state = ChunkMaterializationState.FAILED; entry.failure = e.message; failed++ }
    }

    private fun requestKey(chunk: ChunkKey, profile: String) = MaterializationRequestKey(generatorWorldId(), generatorConfigurationId(),
        generator.authoritativeContextRevision(), "square:${config.chunkSizeM}m@0,0", chunk,
        config.sampleSpacingM, config.spatialContractVersion, config.generationRevision,
        generator.config.constraintInfluenceRadiusM, profile)
    private fun candidateOrder() = compareByDescending<Candidate> { it.active }
        .thenByDescending { it.priority + it.agingRank }
        .thenBy { it.queuedAtNanos }
        .thenBy { it.distance }.thenBy { it.tie }
    private fun generatorWorldId() = generator.identityContext().first
    private fun generatorConfigurationId() = generator.identityContext().second
    private fun isActive(chunk: ChunkKey): Boolean = interests.values.any { interest ->
        val lastChunk = kotlin.math.ceil(config.worldExtentM / config.chunkSizeM).toLong() - 1
        val cx = floor(interest.position.xMeters / config.chunkSizeM).toLong().coerceAtMost(lastChunk)
        val cy = floor(interest.position.yMeters / config.chunkSizeM).toLong().coerceAtMost(lastChunk)
        kotlin.math.abs(chunk.x - cx) <= interest.activeRadiusChunks && kotlin.math.abs(chunk.y - cy) <= interest.activeRadiusChunks
    }
    private fun isSuitableForGameplay(snapshot: ExperimentalChunkSnapshot) = snapshot.gameplaySuitability == SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY
    private fun putCache(key: MaterializationRequestKey, snapshot: ExperimentalChunkSnapshot) {
        if (config.maximumCachedChunks == 0) { entries.remove(key); return }
        val bytes = estimatedBytes(snapshot)
        cache.remove(key)?.let { retainedBytes -= estimatedBytes(it) }
        cache.put(key, snapshot); retainedBytes += bytes
        val activeBytes = entries.filter { it.value.state == ChunkMaterializationState.ACTIVE || it.value.state == ChunkMaterializationState.RESTRICTED }
            .values.sumOf { it.snapshot?.let(estimatedBytes) ?: 0L }
        while (cache.size > config.maximumCachedChunks || retainedBytes + activeBytes > config.estimatedSnapshotBudgetBytes) {
            val victim = cache.firstKey() ?: break
            val removed = cache.remove(victim) ?: break
            retainedBytes -= estimatedBytes(removed); entries.remove(victim); evictions++
        }
    }
    private fun makeRoomForActive(protectedKey: MaterializationRequestKey, requiredBytes: Long) {
        while (entries.filterKeys { it != protectedKey }.values.sumOf { it.snapshot?.let(estimatedBytes) ?: 0L } + requiredBytes > config.estimatedSnapshotBudgetBytes) {
            val victim = cache.firstKey() ?: return
            val removed = cache.remove(victim) ?: return
            retainedBytes -= estimatedBytes(removed)
            entries.remove(victim)
            evictions++
        }
    }
    private fun MaterializationRequestKey.resultKeyStableId(): String = ChunkSpatialIdentity(worldId, configurationId, chunk, partitionId = partitionId).stableId
    private fun Completion.resultKey() = key.resultKeyStableId()
    private fun checkOpen() = check(!closed) { "Chunk streaming manager is closed" }
    /** Initiates cancellation without waiting for a possibly noninterruptible source generation. */
    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true; queue.clear(); interests.clear()
            deferred.clear()
            entries.values.forEach { entry ->
                if (entry.state == ChunkMaterializationState.QUEUED) entry.state = ChunkMaterializationState.CANCELLED
                if (entry.state == ChunkMaterializationState.ACTIVE || entry.state == ChunkMaterializationState.RESTRICTED) {
                    entry.state = ChunkMaterializationState.CACHED
                }
            }
            running?.let { key -> entries[key]?.let { it.interested = false; it.epoch++ } }
        }
        worker.shutdown()
        worker.shutdownNow()
    }

    /** Allows an owner outside the render/update thread to observe eventual worker termination. */
    fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = worker.awaitTermination(timeout, unit)
}

private class LinkedHashMapLru<K, V> {
    private val values = LinkedHashMap<K, V>(16, .75f, true)
    val size get() = values.size
    fun put(key: K, value: V) { values[key] = value }
    fun get(key: K): V? = values[key]
    fun remove(key: K): V? = values.remove(key)
    fun keys(): Set<K> = values.keys.toSet()
    fun values(): Collection<V> = values.values.toList()
    fun firstKey(): K? = values.keys.firstOrNull()
}

private fun estimateSnapshotBytes(snapshot: ExperimentalChunkSnapshot): Long {
    val cells = snapshot.width.toLong() * snapshot.height
    // Includes primitive arrays plus a conservative allowance for coordinates, boxed metadata and feature collections.
    val halo = snapshot.sourceAnchorGrid?.let { grid ->
        val anchors = grid.xCentersM.size.toLong() * grid.yCentersM.size
        anchors * 24L + (grid.xCentersM.size + grid.yCentersM.size) * 8L
    } ?: 0L
    return cells * 48L + (snapshot.width + snapshot.height) * 8L + halo + snapshot.sourceRegions.size * 256L + snapshot.waterFeatures.size * 512L + 1024L
}
