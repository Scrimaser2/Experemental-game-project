package com.dungeonMaster.runtime.streaming

import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import java.util.PriorityQueue

internal data class ChunkStreamingEntry(
    var state: ChunkMaterializationState,
    var snapshot: ExperimentalChunkSnapshot? = null,
    var failure: String? = null,
    var epoch: Long = 0,
    var queuedAtNanos: Long = 0L,
    var lastUse: Long = 0,
    var interested: Boolean = false
)

internal class ChunkInterestCounters {
    var requiredCount = 0
    var prefetchCount = 0
    var budgetDeferredCandidates = 0
    var deferredCandidates = 0
    var queueHighWaterMark = 0
    var cancelledQueuedRequests = 0L
    var obsoleteRunningRequests = 0L
    var deduplicatedRequests = 0L
    var cacheHits = 0L
    var cacheMisses = 0L
}

internal data class ChunkInterestReconciliationContext(
    val config: ChunkStreamingConfig,
    val candidateSelector: ChunkCandidateSelector,
    val interests: Map<InterestSourceId, SpatialInterest>,
    val entries: MutableMap<MaterializationRequestKey, ChunkStreamingEntry>,
    val cache: LinkedHashMapLru<MaterializationRequestKey, ExperimentalChunkSnapshot>,
    val queue: PriorityQueue<ChunkRequestCandidate>,
    val deferred: MutableMap<MaterializationRequestKey, ChunkRequestCandidate>,
    val counters: ChunkInterestCounters,
    val requestKey: (ChunkKey, String) -> MaterializationRequestKey,
    val putCache: (MaterializationRequestKey, ExperimentalChunkSnapshot) -> Unit,
    val removeCachedBytes: () -> Unit,
    val isSuitableForGameplay: (ExperimentalChunkSnapshot) -> Boolean,
    val runningKey: () -> MaterializationRequestKey?,
    val dispatchNext: () -> Unit,
    val reprioritizeQueue: () -> Unit
)

/** Deduplicates consumer footprints and reconciles the manager's single authoritative lifecycle map. */
internal class ChunkInterestReconciler(private val context: ChunkInterestReconciliationContext) {
    fun reconcile() {
        val selection = context.candidateSelector.select(context.interests, context.requestKey) { key ->
            context.entries[key]?.queuedAtNanos?.takeIf { it > 0L }
        }
        context.counters.requiredCount = selection.requiredCount
        context.counters.prefetchCount = selection.prefetchCount
        val allowed = admitCandidateFootprints(selection)
        context.counters.budgetDeferredCandidates = selection.candidates.size - allowed.size
        context.counters.deferredCandidates = context.counters.budgetDeferredCandidates
        val requiredKeys = allowed.filter { it.required }.map { it.key }.toSet()
        refreshExistingEntries(allowed, requiredKeys)
        removeObsoleteEntries()
        invalidateObsoleteRunningRequest()
        context.queue.clear()
        context.deferred.clear()
        allowed.forEach(::scheduleOrReuseCandidate)
        context.counters.queueHighWaterMark = maxOf(context.counters.queueHighWaterMark, context.queue.size)
        context.counters.deferredCandidates = context.counters.budgetDeferredCandidates + context.deferred.size
        context.reprioritizeQueue()
        context.dispatchNext()
    }

    private fun admitCandidateFootprints(selection: ChunkCandidateSelection): List<ChunkRequestCandidate> =
        selection.candidates.filter { it.required }.take(context.config.maximumActiveChunks) +
            selection.candidates.filterNot { it.required }.take(context.config.maximumPrefetchChunks)

    private fun refreshExistingEntries(allowed: List<ChunkRequestCandidate>, requiredKeys: Set<MaterializationRequestKey>) {
        context.entries.values.forEach { it.interested = false }
        context.entries.entries.toList().forEach { (key, entry) ->
            updateExistingEntryInterest(key, entry, allowed.any { it.key == key }, key in requiredKeys)
        }
    }

    private fun updateExistingEntryInterest(
        key: MaterializationRequestKey,
        entry: ChunkStreamingEntry,
        desired: Boolean,
        required: Boolean
    ) {
        entry.interested = desired
        if (!desired && entry.state == ChunkMaterializationState.QUEUED) {
            entry.state = ChunkMaterializationState.CANCELLED
            entry.epoch++
            context.counters.cancelledQueuedRequests++
        }
        if ((!desired || !required) && entry.state in setOf(ChunkMaterializationState.ACTIVE, ChunkMaterializationState.RESTRICTED)) {
            entry.state = if (entry.snapshot != null) ChunkMaterializationState.CACHED else ChunkMaterializationState.UNLOADED
            entry.snapshot?.let { context.putCache(key, it) }
        }
        if (desired && required && entry.state == ChunkMaterializationState.CACHED) activateCachedEntry(key, entry)
    }

    private fun activateCachedEntry(key: MaterializationRequestKey, entry: ChunkStreamingEntry) {
        val snapshot = entry.snapshot ?: return
        context.cache.remove(key)
        context.removeCachedBytes()
        entry.state = if (context.isSuitableForGameplay(snapshot)) ChunkMaterializationState.ACTIVE else ChunkMaterializationState.RESTRICTED
        context.counters.cacheHits++
    }

    private fun removeObsoleteEntries() {
        context.entries.entries.removeIf { (key, entry) ->
            !entry.interested && key != context.runningKey() && entry.snapshot == null &&
                entry.state in setOf(ChunkMaterializationState.CANCELLED, ChunkMaterializationState.FAILED, ChunkMaterializationState.UNLOADED)
        }
    }

    private fun invalidateObsoleteRunningRequest() {
        val key = context.runningKey() ?: return
        val entry = context.entries[key] ?: return
        if (!entry.interested) {
            context.counters.obsoleteRunningRequests++
            entry.epoch++
        }
    }

    private fun scheduleOrReuseCandidate(candidate: ChunkRequestCandidate) {
        val existing = context.entries[candidate.key]
        if (existing?.state == ChunkMaterializationState.QUEUED) {
            context.queue += candidate
            return
        }
        if (existing != null && existing.state !in setOf(ChunkMaterializationState.UNLOADED, ChunkMaterializationState.CANCELLED)) {
            if (existing.state == ChunkMaterializationState.GENERATING || existing.snapshot != null)
                context.counters.deduplicatedRequests++
            return
        }
        val cached = context.cache.remove(candidate.key)
        if (cached != null) {
            restoreCachedCandidate(candidate, existing, cached)
            return
        }
        context.counters.cacheMisses++
        queueOrDeferCandidate(candidate, existing)
    }

    private fun restoreCachedCandidate(
        candidate: ChunkRequestCandidate,
        existing: ChunkStreamingEntry?,
        snapshot: ExperimentalChunkSnapshot
    ) {
        context.removeCachedBytes()
        context.counters.cacheHits++
        val entry = existing ?: ChunkStreamingEntry(ChunkMaterializationState.CACHED).also { context.entries[candidate.key] = it }
        entry.snapshot = snapshot
        entry.interested = true
        entry.state = when {
            !candidate.required -> ChunkMaterializationState.CACHED
            context.isSuitableForGameplay(snapshot) -> ChunkMaterializationState.ACTIVE
            else -> ChunkMaterializationState.RESTRICTED
        }
    }

    private fun queueOrDeferCandidate(candidate: ChunkRequestCandidate, existing: ChunkStreamingEntry?) {
        val entry = existing ?: ChunkStreamingEntry(ChunkMaterializationState.UNLOADED).also { context.entries[candidate.key] = it }
        if (context.queue.size >= context.config.maximumQueuedRequests) {
            entry.interested = true
            context.deferred[candidate.key] = candidate
            return
        }
        entry.state = ChunkMaterializationState.QUEUED
        entry.interested = true
        entry.epoch++
        entry.queuedAtNanos = candidate.queuedAtNanos
        context.queue += candidate
    }
}
