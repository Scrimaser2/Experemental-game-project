package com.dungeonMaster.runtime.streaming

import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*

import java.util.ArrayDeque
import java.util.PriorityQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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
) {
    /** Constructed only when a request is actually dispatched; candidate reconciliation creates many transient keys. */
    fun snapshotIdentity() = MaterializedSnapshotId(
        CanonicalSurfaceId(
            ChunkSpatialIdentity(worldId, configurationId, chunk, partitionId = partitionId).spatialChunkId,
            SourceContentRevision(authoritativeContextRevision),
            "$spatialContractVersion|spacing=${sampleSpacingM}m|constraint=${constraintInfluenceRadiusM}m",
            generationRevision
        ),
        "$profile|spacing=${sampleSpacingM}m"
    )

    fun matchesSnapshotIdentity(identity: MaterializedSnapshotId): Boolean {
        val surface = identity.canonicalSurface
        val location = surface.location
        return identity.materializationProfile == "$profile|spacing=${sampleSpacingM}m" &&
            location.world.value == worldId && location.configuration.value == configurationId &&
            location.partitionId == partitionId && location.coordinates == chunk &&
            surface.sourceContentRevision.value == authoritativeContextRevision &&
            surface.surfaceConfigurationRevision == "$spatialContractVersion|spacing=${sampleSpacingM}m|constraint=${constraintInfluenceRadiusM}m" &&
            surface.algorithmVersion == generationRevision
    }

    fun matchesSpatialIdentity(identity: ChunkSpatialIdentity): Boolean =
        identity.worldId == worldId && identity.configurationId == configurationId && identity.key == chunk &&
            identity.partitionId == partitionId && identity.schemaVersion == 2
}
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
    val requiredChunks: Int, val prefetchCandidates: Int, val queuedRequests: Int, val inFlightTasks: Int, val pendingCompletions: Int,
    val readyChunks: Int, val activeChunks: Int, val cachedInactiveChunks: Int, val restrictedChunks: Int,
    val failedRequests: Long, val completedRequests: Long, val deduplicatedRequests: Long,
    val cancelledQueuedRequests: Long, val obsoleteRunningRequests: Long, val discardedStaleResults: Long,
    val cacheHits: Long, val cacheMisses: Long, val cacheEvictions: Long, val estimatedRetainedSnapshotBytes: Long,
    val queueHighWaterMark: Int, val deferredCandidates: Int, val completionBudgetOverruns: Long,
    val reservedMaterializationBytes: Long,
    val lastQueueWaitNanos: Long, val lastEndToEndNanos: Long, val lastMaterializationNanos: Long,
    val totalMaterializationNanos: Long, val workerUtilizationPercent: Double,
    val l1ProviderCache: RegionCacheStatistics?
)

/** One bounded worker materializes immutable snapshots; all lifecycle and interest mutations are serialized here. */
class ChunkStreamingManager(
    private val generator: ChunkMaterializer,
    private val config: ChunkStreamingConfig = ChunkStreamingConfig(),
    private val workerCount: Int = 1,
    private val estimatedBytes: (ExperimentalChunkSnapshot) -> Long = ::estimateSnapshotBytes,
    private val estimatedRequestBytes: (ChunkKey) -> Long = {
        val samples = (config.chunkSizeM / config.sampleSpacingM + 1L)
        samples * samples * 8L + 512L
    }
) : AutoCloseable {
    private data class Completion(val key: MaterializationRequestKey, val requestId: ChunkRequestId,
        val snapshot: ExperimentalChunkSnapshot?, val error: Throwable?, val elapsedNanos: Long,
        val providerStatistics: RegionCacheStatistics?)
    private val lock = Any()
    private val runtimeSessionId = RuntimeSessionId.create()
    private val coordinates = WorldCoordinateSystem(config.spatialConfig)
    private val candidateSelector = ChunkCandidateSelector(config, coordinates)
    private val interests = linkedMapOf<InterestSourceId, SpatialInterest>()
    private val entries = linkedMapOf<MaterializationRequestKey, ChunkStreamingEntry>()
    private val cache = LinkedHashMapLru<MaterializationRequestKey, ExperimentalChunkSnapshot>()
    private val completions = java.util.concurrent.ArrayBlockingQueue<Completion>(1)
    private val materializationReservations = mutableMapOf<ChunkRequestId, Long>()
    private val worker = ThreadPoolExecutor(workerCount, workerCount, 0L, TimeUnit.MILLISECONDS,
        java.util.concurrent.ArrayBlockingQueue(1), { task -> Thread(task, "chunk-materializer").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy())
    private val queue = PriorityQueue<ChunkRequestCandidate>(ChunkCandidateSelector.candidateOrder())
    private val deferred = linkedMapOf<MaterializationRequestKey, ChunkRequestCandidate>()
    private var running: MaterializationRequestKey? = null
    private var sequence = 0L
    private var closed = false
    private var paused = false
    private var failed = 0L; private var completed = 0L; private var discardedStale = 0L
    private var evictions = 0L; private var budgetOverruns = 0L
    private var lastQueueWait = 0L; private var lastEndToEnd = 0L; private var lastMaterialize = 0L; private var totalMaterialize = 0L
    private val managerStartedNanos = System.nanoTime()
    private var retainedBytes = 0L
    private var reservedBytes = 0L
    @Volatile private var lastProviderCacheStatistics: RegionCacheStatistics? = null
    private val interestCounters = ChunkInterestCounters()
    private val snapshotCachePolicy by lazy { SnapshotCachePolicy() }
    private val requestScheduler by lazy { BoundedRequestScheduler() }
    private val completionPublisher by lazy { CompletionPublisher() }
    private val requestIdentityFactory by lazy { RequestIdentityFactory() }
    private val interestReconciler by lazy {
        ChunkInterestReconciler(ChunkInterestReconciliationContext(
            config, candidateSelector, interests, entries, cache, queue, deferred, interestCounters,
            requestKey = requestIdentityFactory::requestKey,
            putCache = snapshotCachePolicy::putCache,
            removeCachedBytes = snapshotCachePolicy::recountBytes,
            isSuitableForGameplay = { it.gameplaySuitability == SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY },
            runningKey = { running },
            dispatchNext = requestScheduler::dispatchNext,
            reprioritizeQueue = requestScheduler::reprioritizeQueue
        ))
    }

    init {
        require(workerCount == 1) { "Only one provider-safe materialization worker is currently supported" }
        require(generator.config.chunkSizeM == config.chunkSizeM && generator.config.sampleSpacingM == config.sampleSpacingM)
        require(generator.config.algorithmVersion == config.generationRevision) { "Request revision must match the configured generator" }
    }

    fun updateInterest(id: InterestSourceId, interest: SpatialInterest) = synchronized(lock) {
        check(!closed) { "Chunk streaming manager is closed" }
        require(coordinates.ownsWorldPosition(interest.position)) { "Interest position outside world bounds" }
        require(id in interests || interests.size < config.maximumInterestSources) { "Spatial interest source budget reached" }
        interests[id] = interest; interestReconciler.reconcile()
    }
    fun removeInterest(id: InterestSourceId) = synchronized(lock) {
        interests.remove(id); interestReconciler.reconcile()
        requestScheduler.refillQueue(); requestScheduler.dispatchNext()
    }
    fun setSchedulingPaused(value: Boolean) = synchronized(lock) { paused = value; if (!value) requestScheduler.dispatchNext() }
    fun clearEligibleInactiveCache() = synchronized(lock) { snapshotCachePolicy.clearEligibleInactiveCache() }

    /** Publishes only already-finished work; generation never runs on this caller's thread. */
    fun update() = synchronized(lock) {
        check(!closed) { "Chunk streaming manager is closed" }
        requestScheduler.reprioritizeQueue()
        requestScheduler.refillQueue()
        val start = System.nanoTime(); var count = 0
        while (count < config.maxCompletionsPerUpdate && System.nanoTime() - start < config.completionBudgetNanos) {
            val result = completions.poll() ?: break
            count++
            completionPublisher.processCompletion(result)
        }
        if (completions.isNotEmpty() && System.nanoTime() - start >= config.completionBudgetNanos) budgetOverruns++
        requestScheduler.refillQueue()
        requestScheduler.dispatchNext()
    }

    private inner class CompletionPublisher {
    fun processCompletion(result: Completion) {
        lastProviderCacheStatistics = result.providerStatistics ?: lastProviderCacheStatistics
        val entry = entries[result.key]
        if (running == result.key) running = null
        if (!isCurrentCompletion(result, entry)) {
            discardStaleCompletion(entry)
            return
        }
        val currentEntry = checkNotNull(entry)
        recordCompletionTiming(currentEntry, result)
        val snapshot = result.snapshot
        if (result.error != null || snapshot == null) {
            fail(currentEntry, result.error?.let { "${it::class.simpleName}: ${it.message}" } ?: "No snapshot")
            return
        }
        if (!result.key.matchesSpatialIdentity(snapshot.identity)) {
            fail(currentEntry, "Materialized identity mismatch")
            return
        }
        currentEntry.failure = null
        completed++
        admitCompletedSnapshot(result.key, currentEntry, snapshot)
    }

    private fun isCurrentCompletion(result: Completion, entry: ChunkStreamingEntry?): Boolean =
        entry != null && entry.epoch == result.requestId.requestEpoch && result.requestId.runtimeSession == runtimeSessionId &&
            result.key.matchesSnapshotIdentity(result.requestId.snapshot) && entry.interested && result.key.worldId == requestIdentityFactory.generatorWorldId() &&
            result.key.configurationId == requestIdentityFactory.generatorConfigurationId() &&
            result.key.authoritativeContextRevision == generator.authoritativeContextRevision()

    private fun discardStaleCompletion(entry: ChunkStreamingEntry?) {
        discardedStale++
        if (entry != null && entry.snapshot == null)
            entry.state = if (entry.interested) ChunkMaterializationState.UNLOADED else ChunkMaterializationState.CANCELLED
        interestReconciler.reconcile()
    }

    private fun recordCompletionTiming(entry: ChunkStreamingEntry, result: Completion) {
        lastEndToEnd = System.nanoTime() - entry.queuedAtNanos
        lastQueueWait = max(0L, lastEndToEnd - result.elapsedNanos)
        lastMaterialize = result.elapsedNanos
        totalMaterialize += result.elapsedNanos
    }

    private fun admitCompletedSnapshot(key: MaterializationRequestKey, entry: ChunkStreamingEntry, snapshot: ExperimentalChunkSnapshot) {
        val activating = requestIdentityFactory.isActive(key)
        val activeCount = entries.values.count { it.state == ChunkMaterializationState.ACTIVE || it.state == ChunkMaterializationState.RESTRICTED }
        if (activating && activeCount < config.maximumActiveChunks) snapshotCachePolicy.makeRoomForActive(key, estimatedBytes(snapshot))
        val otherSnapshotBytes = entries.filterKeys { it != key }.values.sumOf { it.snapshot?.let(estimatedBytes) ?: 0L }
        if (activating && (activeCount >= config.maximumActiveChunks ||
                otherSnapshotBytes + estimatedBytes(snapshot) > config.estimatedSnapshotBudgetBytes)) {
            if (estimatedBytes(snapshot) > config.estimatedSnapshotBudgetBytes) {
                fail(entry, "Snapshot exceeds the configured estimated memory budget")
                return
            }
            entry.state = ChunkMaterializationState.UNLOADED
            deferred[key] = ChunkRequestCandidate(key, true, 0.0, InterestPriority.URGENT.rank,
                "${key.chunk.x}:${key.chunk.y}:${key.profile}", entry.queuedAtNanos)
            interestCounters.budgetDeferredCandidates++
            return
        }
        entry.snapshot = snapshot
        when {
            activating && snapshot.gameplaySuitability != SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY -> entry.state = ChunkMaterializationState.RESTRICTED
            activating -> entry.state = ChunkMaterializationState.ACTIVE
            else -> {
                entry.state = ChunkMaterializationState.CACHED
                snapshotCachePolicy.putCache(key, snapshot)
            }
        }
    }

    fun fail(entry: ChunkStreamingEntry, reason: String) {
        entry.state = ChunkMaterializationState.FAILED
        entry.failure = reason
        failed++
    }

    }

    /** Baseline-suitable snapshots only; restricted diagnostic data is available through lifecycle(). */
    fun activeChunks(): List<ExperimentalChunkSnapshot> = synchronized(lock) { entries.values.filter { it.state == ChunkMaterializationState.ACTIVE }.mapNotNull { it.snapshot } }
    fun lifecycle(): List<ChunkLifecycleView> = synchronized(lock) { entries.map { (key, value) -> ChunkLifecycleView(key, value.state, value.snapshot, value.failure) } }
    fun statistics(): ChunkStreamingStatistics = synchronized(lock) {
        ChunkStreamingStatistics(interestCounters.requiredCount, interestCounters.prefetchCount, queue.size, if (running == null) 0 else 1, completions.size,
            entries.values.count { it.state == ChunkMaterializationState.READY }, entries.values.count { it.state == ChunkMaterializationState.ACTIVE },
            cache.size, entries.values.count { it.state == ChunkMaterializationState.RESTRICTED }, failed, completed, interestCounters.deduplicatedRequests,
            interestCounters.cancelledQueuedRequests, interestCounters.obsoleteRunningRequests, discardedStale,
            interestCounters.cacheHits, interestCounters.cacheMisses, evictions,
        accountedSnapshotBytes(), interestCounters.queueHighWaterMark,
            interestCounters.deferredCandidates,
            budgetOverruns, reservedBytes, lastQueueWait, lastEndToEnd, lastMaterialize, totalMaterialize,
            (totalMaterialize.toDouble() / (System.nanoTime() - managerStartedNanos).coerceAtLeast(1L) * 100.0).coerceAtMost(100.0),
            lastProviderCacheStatistics)
    }

    /** Aging changes are applied only at explicit scheduler ticks, then the heap is rebuilt. */
    private inner class BoundedRequestScheduler {
    fun reprioritizeQueue() {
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
    fun refillQueue() {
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
        interestCounters.deferredCandidates = interestCounters.budgetDeferredCandidates + deferred.size
        interestCounters.queueHighWaterMark = max(interestCounters.queueHighWaterMark, queue.size)
    }

    fun dispatchNext() {
        if (paused || closed || running != null || completions.isNotEmpty() || queue.isEmpty()) return
        val candidate = queue.poll() ?: return
        val entry = entries[candidate.key] ?: return
        if (!entry.interested) {
            cancelUninterested(entry)
            dispatchNext()
            return
        }
        entry.state = ChunkMaterializationState.GENERATING
        val epoch = entry.epoch
        val requestId = ChunkRequestId(candidate.key.snapshotIdentity(), runtimeSessionId, epoch)
        val reservation = estimatedRequestBytes(candidate.key.chunk).coerceAtLeast(0L)
        if (!reserve(candidate, entry, reservation)) return
        materializationReservations[requestId] = reservation
        reservedBytes += reservation
        running = candidate.key
        try {
            worker.execute { materializeAndPublish(candidate, requestId) }
        } catch (e: RuntimeException) {
            releaseReservation(requestId)
            running = null
            failEntry(entry, e.message ?: "Worker submission failed")
        }
    }

    private fun cancelUninterested(entry: ChunkStreamingEntry) {
        entry.state = ChunkMaterializationState.CANCELLED
        interestCounters.cancelledQueuedRequests++
    }

    private fun reserve(
        candidate: ChunkRequestCandidate,
        entry: ChunkStreamingEntry,
        reservation: Long
    ): Boolean {
        snapshotCachePolicy.makeRoomForReservation(reservation)
        if (reservation > config.estimatedSnapshotBudgetBytes) {
            failEntry(entry, "Materialization reservation exceeds the configured estimated memory budget")
            return false
        }
        if (accountedSnapshotBytes() + reservedBytes + reservation <= config.estimatedSnapshotBudgetBytes) return true
        entry.state = ChunkMaterializationState.UNLOADED
        deferred[candidate.key] = candidate
        interestCounters.budgetDeferredCandidates++
        interestCounters.deferredCandidates = interestCounters.budgetDeferredCandidates + deferred.size
        return false
    }

    private fun releaseReservation(requestId: ChunkRequestId) {
        materializationReservations.remove(requestId)?.let { reservedBytes -= it }
    }

    private fun failEntry(entry: ChunkStreamingEntry, reason: String) {
        entry.state = ChunkMaterializationState.FAILED
        entry.failure = reason
        failed++
    }

    private fun materializeAndPublish(candidate: ChunkRequestCandidate, requestId: ChunkRequestId) {
        val start = System.nanoTime()
        var snapshot: ExperimentalChunkSnapshot? = null
        var error: Throwable? = null
        try { snapshot = generator.generate(candidate.key.chunk) } catch (t: Throwable) { error = t }
        val elapsed = System.nanoTime() - start
        val providerStatistics = try { generator.providerCacheStatistics() } catch (_: Throwable) { null }
        val completion = Completion(candidate.key, requestId, snapshot, error, elapsed, providerStatistics)
        publishOrDiscardLateCompletion(completion)
        synchronized(lock) { if (!closed) { reprioritizeQueue(); refillQueue(); dispatchNext() } }
    }

    private fun publishOrDiscardLateCompletion(completion: Completion) {
        var finished = false
        while (!finished) {
            val published = synchronized(lock) {
                if (closed) {
                    releaseReservation(completion.requestId)
                    running = null
                    finished = true
                    true
                } else if (completions.offer(completion)) {
                    releaseReservation(completion.requestId)
                    finished = true
                    true
                } else false
            }
            if (!published) try { Thread.sleep(10) } catch (_: InterruptedException) { /* finish ownership cleanup even after shutdownNow */ }
        }
    }

    }

    private inner class RequestIdentityFactory {
    fun requestKey(chunk: ChunkKey, profile: String) = MaterializationRequestKey(generatorWorldId(), generatorConfigurationId(),
        generator.authoritativeContextRevision(), "square:${config.chunkSizeM}m@0,0", chunk,
        config.sampleSpacingM, config.spatialContractVersion, config.generationRevision,
        generator.config.constraintInfluenceRadiusM, profile)
    fun generatorWorldId() = generator.identityContext().first
    fun generatorConfigurationId() = generator.identityContext().second
    fun isActive(key: MaterializationRequestKey): Boolean = interests.values.any { interest ->
        if (interest.materializationProfile != key.profile) return@any false
        val center = coordinates.chunkAt(interest.position)
        kotlin.math.abs(key.chunk.x - center.x) <= interest.activeRadiusChunks &&
            kotlin.math.abs(key.chunk.y - center.y) <= interest.activeRadiusChunks
    }
    }

    /** Estimated resident ownership, deduplicated by snapshot object identity across cache and entries. */
    private fun accountedSnapshotBytes(): Long {
        val owned = java.util.IdentityHashMap<ExperimentalChunkSnapshot, Boolean>()
        entries.values.forEach { it.snapshot?.let { snapshot -> owned[snapshot] = true } }
        cache.values().forEach { owned[it] = true }
        completions.forEach { it.snapshot?.let { snapshot -> owned[snapshot] = true } }
        return owned.keys.sumOf(estimatedBytes)
    }

    private inner class SnapshotCachePolicy {
    fun putCache(key: MaterializationRequestKey, snapshot: ExperimentalChunkSnapshot) {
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

    fun makeRoomForActive(protectedKey: MaterializationRequestKey, requiredBytes: Long) {
        while (entries.filterKeys { it != protectedKey }.values.sumOf { it.snapshot?.let(estimatedBytes) ?: 0L } + requiredBytes > config.estimatedSnapshotBudgetBytes) {
            val victim = cache.firstKey() ?: return
            val removed = cache.remove(victim) ?: return
            retainedBytes -= estimatedBytes(removed)
            entries.remove(victim)
            evictions++
        }
    }

    fun makeRoomForReservation(requiredBytes: Long) {
        while (accountedSnapshotBytes() + reservedBytes + requiredBytes > config.estimatedSnapshotBudgetBytes) {
            val victim = cache.firstKey() ?: return
            val removed = cache.remove(victim) ?: return
            retainedBytes -= estimatedBytes(removed)
            entries.remove(victim)
            evictions++
        }
    }
        fun recountBytes() { retainedBytes = cache.values().sumOf(estimatedBytes) }

        fun clearEligibleInactiveCache() {
            val victims = cache.keys().toList()
            victims.forEach { key -> cache.remove(key); entries.remove(key); evictions++ }
            recountBytes()
        }
    }

    /** Initiates cancellation without waiting for a possibly noninterruptible source generation. */
    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true; queue.clear(); interests.clear()
            deferred.clear()
            entries.values.forEach { it.snapshot = null }
            entries.clear()
            cache.keys().forEach { cache.remove(it) }
            retainedBytes = 0L
            val hadCompletedWorker = completions.isNotEmpty()
            completions.clear()
            if (hadCompletedWorker) running = null
            if (running == null) {
                materializationReservations.clear()
                reservedBytes = 0L
            }
        }
        worker.shutdown()
        worker.shutdownNow()
    }

    /** Allows an owner outside the render/update thread to observe eventual worker termination. */
    fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = worker.awaitTermination(timeout, unit)
}

internal class LinkedHashMapLru<K, V> {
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
