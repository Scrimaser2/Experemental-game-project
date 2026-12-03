package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalTerrainSnapshot
import java.util.concurrent.CompletableFuture

/** Bounded synchronous access to L1 terrain built from one canonical world context. */
interface RegionalTerrainProvider {
    val spatialConfig: WorldSpatialConfig get() = WorldSpatialConfig.BASELINE
    /** Returns an immutable access view; mutable numeric buffers are copied when requested. */
    fun getRegion(key: RegionId): RegionalTerrainSnapshot

    /** Removes one cached result so a later request regenerates it from the canonical context. */
    fun invalidate(key: RegionId): Boolean

    /** Clears all generated regions while retaining immutable world and contract data. */
    fun clearRegionCache()

    /** Returns aggregated cache and setup counters. */
    fun cacheStatistics(): RegionCacheStatistics

    /** Stable provider configuration fingerprint for request/cache isolation. */
    fun authoritativeContextRevision(): String = "provider-context-unspecified"

    /** Async-compatible boundary. The current provider serializes misses to protect shared context. */
    fun getRegionAsync(key: RegionId): CompletableFuture<RegionalTerrainSnapshot> =
        CompletableFuture.supplyAsync { getRegion(key) }
}
