package com.dungeonMaster.spatial

import java.util.concurrent.atomic.AtomicLong

@JvmInline
value class WorldIdentity(val value: String) { init { require(value.isNotBlank()) } }

@JvmInline
value class WorldConfigurationIdentity(val value: String) { init { require(value.isNotBlank()) } }

@JvmInline
value class SourceContentRevision(val value: String) { init { require(value.isNotBlank()) } }

/** Location only: compatible snapshots may share this while source content revisions remain distinct. */
data class SpatialChunkId(
    val world: WorldIdentity,
    val configuration: WorldConfigurationIdentity,
    val partitionId: String,
    val coordinates: ChunkKey
) { init { require(partitionId.isNotBlank()) } }

/** Persistent terrain function identity, independent of render LOD and runtime request epochs. */
data class CanonicalSurfaceId(
    val location: SpatialChunkId,
    val sourceContentRevision: SourceContentRevision,
    val surfaceConfigurationRevision: String,
    val algorithmVersion: String
) {
    init { require(surfaceConfigurationRevision.isNotBlank() && algorithmVersion.isNotBlank()) }
}

/** Materialized representation identity; its profile may vary while the canonical terrain function stays fixed. */
data class MaterializedSnapshotId(
    val canonicalSurface: CanonicalSurfaceId,
    val materializationProfile: String
) { init { require(materializationProfile.isNotBlank()) } }

/** Process-local identity allocated per runtime instance; never participates in persistent content hashes. */
@JvmInline
value class RuntimeSessionId(val value: Long) {
    init { require(value > 0L) }

    companion object {
        private val next = AtomicLong(1L)
        fun create(): RuntimeSessionId = RuntimeSessionId(next.getAndIncrement())
    }
}

/** One runtime's attempt to publish one materialized snapshot. */
data class ChunkRequestId(
    val snapshot: MaterializedSnapshotId,
    val runtimeSession: RuntimeSessionId,
    val requestEpoch: Long
) { init { require(requestEpoch > 0L) } }
