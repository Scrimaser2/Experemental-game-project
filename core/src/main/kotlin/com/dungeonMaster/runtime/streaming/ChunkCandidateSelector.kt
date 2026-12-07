package com.dungeonMaster.runtime.streaming

import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.WorldCoordinateSystem
import kotlin.math.abs

/** Immutable scheduling candidate, independent of lifecycle storage and worker execution. */
internal data class ChunkRequestCandidate(
    val key: MaterializationRequestKey,
    val required: Boolean,
    val distanceSquared: Double,
    val consumerPriority: Int,
    val tieBreakKey: String,
    val queuedAtNanos: Long,
    val agingRank: Int = 0
)

internal data class ChunkCandidateSelection(
    val candidates: List<ChunkRequestCandidate>,
    val requiredCount: Int,
    val prefetchCount: Int
)

/** Merges independent consumer footprints into deduplicated compatible materialization requests. */
internal class ChunkCandidateSelector(
    private val config: ChunkStreamingConfig,
    private val coordinates: WorldCoordinateSystem
) {
    fun select(
        interests: Map<InterestSourceId, SpatialInterest>,
        requestKey: (ChunkKey, String) -> MaterializationRequestKey,
        queuedAtNanos: (MaterializationRequestKey) -> Long?
    ): ChunkCandidateSelection {
        val candidates = linkedMapOf<MaterializationRequestKey, ChunkRequestCandidate>()
        interests.values.forEach { interest -> collectInterestCandidates(interest, requestKey, queuedAtNanos, candidates) }
        val ordered = candidates.values.sortedWith(candidateOrder())
        return ChunkCandidateSelection(ordered, ordered.count { it.required }, ordered.count { !it.required })
    }

    private fun collectInterestCandidates(
        interest: SpatialInterest,
        requestKey: (ChunkKey, String) -> MaterializationRequestKey,
        queuedAtNanos: (MaterializationRequestKey) -> Long?,
        candidates: MutableMap<MaterializationRequestKey, ChunkRequestCandidate>
    ) {
        val center = coordinates.chunkAt(interest.position)
        val maxRadius = if (interest.prefetchEnabled) interest.prefetchRadiusChunks else interest.activeRadiusChunks
        for (dy in -maxRadius..maxRadius) for (dx in -maxRadius..maxRadius) {
            val candidate = candidateAt(interest, center.x + dx, center.y + dy, dx, dy, requestKey, queuedAtNanos) ?: continue
            retainHighestCompatibleInterest(candidate, candidates)
        }
    }

    private fun candidateAt(
        interest: SpatialInterest,
        x: Long,
        y: Long,
        dx: Int,
        dy: Int,
        requestKey: (ChunkKey, String) -> MaterializationRequestKey,
        queuedAtNanos: (MaterializationRequestKey) -> Long?
    ): ChunkRequestCandidate? {
        val minX = x * config.chunkSizeM.toDouble()
        val minY = y * config.chunkSizeM.toDouble()
        if (minX >= config.worldExtentM || minY >= config.worldExtentM ||
            minX + config.chunkSizeM <= 0.0 || minY + config.chunkSizeM <= 0.0) return null
        val key = requestKey(ChunkKey(x, y), interest.materializationProfile)
        return ChunkRequestCandidate(key, maxOf(abs(dx), abs(dy)) <= interest.activeRadiusChunks,
            dx * dx + dy * dy.toDouble(), interest.priority.rank,
            "${x.toString().padStart(12, '0')}:${y.toString().padStart(12, '0')}:${interest.materializationProfile}",
            queuedAtNanos(key) ?: System.nanoTime())
    }

    private fun retainHighestCompatibleInterest(
        candidate: ChunkRequestCandidate,
        candidates: MutableMap<MaterializationRequestKey, ChunkRequestCandidate>
    ) {
        val previous = candidates[candidate.key]
        if (previous == null || compareValuesBy(candidate, previous,
                { if (it.required) 1 else 0 }, { it.consumerPriority }, { -it.distanceSquared }) > 0) {
            candidates[candidate.key] = candidate
        }
    }

    companion object {
        fun candidateOrder() = compareByDescending<ChunkRequestCandidate> { it.required }
            .thenByDescending { it.consumerPriority + it.agingRank }
            .thenBy { it.queuedAtNanos }
            .thenBy { it.distanceSquared }
            .thenBy { it.tieBreakKey }
    }
}
