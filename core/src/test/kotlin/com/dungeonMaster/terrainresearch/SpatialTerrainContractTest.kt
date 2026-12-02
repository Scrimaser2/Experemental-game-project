package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import kotlin.system.measureNanoTime
import org.junit.jupiter.api.Assertions.assertArrayEquals

class SpatialTerrainContractTest {
    private fun contract() = L1SpatialContract(
        provider = object : RegionalTerrainProvider {
            override fun getRegion(key: RegionId): RegionalTerrainSnapshot = throw UnsupportedOperationException("Provider not needed for pure addressing")
            override fun invalidate(key: RegionId) = false
            override fun clearRegionCache() = Unit
            override fun cacheStatistics() = RegionCacheStatistics(0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0)
        }, worldId = "world-a", configurationId = "config-a"
    )

    @Test fun `region ownership is half open and includes the closed world edge`() {
        val c = contract()
        assertEquals(RegionId(0, 0), c.regionAt(WorldPosition(0.0, 0.0)))
        assertEquals(RegionId(1, 1), c.regionAt(WorldPosition(16_000.0, 16_000.0)))
        assertEquals(RegionId(21, 21), c.regionAt(WorldPosition(350_000.0, 350_000.0)))
        assertThrows(IllegalArgumentException::class.java) { c.regionAt(WorldPosition(-0.001, 0.0)) }
    }

    @Test fun `chunk identity is stable across content revisions and changes by location`() {
        val a = ChunkSpatialIdentity("w", "c", ChunkKey(2, 3))
        val regenerated = ChunkSpatialIdentity("w", "c", ChunkKey(2, 3))
        assertEquals(a.stableId, regenerated.stableId)
        assertNotEquals(a.stableId, ChunkSpatialIdentity("w", "c", ChunkKey(3, 3)).stableId)
        assertNotEquals(a.stableId, ChunkSpatialIdentity("w2", "c", ChunkKey(2, 3)).stableId)
    }

    @Test fun `experimental chunks reproduce content and share absolute-coordinate edges`() {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 2)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val generator = ExperimentalChunkGenerator(l1)
        val runtime = Runtime.getRuntime()
        val heapBefore = runtime.totalMemory() - runtime.freeMemory()
        lateinit var west: ExperimentalChunkSnapshot
        val generationNanos = measureNanoTime { west = generator.generate(ChunkKey(640, 1_216)) }
        val east = generator.generate(ChunkKey(641, 1_216))
        val repeated = generator.generate(ChunkKey(640, 1_216))
        assertArrayEquals(west.originalElevationM(), repeated.originalElevationM())
        assertEquals(west.identity.stableId, repeated.identity.stableId)
        assertEquals(west.contentRevision.fingerprint, repeated.contentRevision.fingerprint)
        assertEquals(west.originalElevationM()[1], east.originalElevationM()[0])
        assertEquals(west.conditionedElevationM()[1], east.conditionedElevationM()[0])
        assertEquals(RegionId(10, 19), west.sourceRegions.single())
        val heapAfter = runtime.totalMemory() - runtime.freeMemory()
        println("SPATIAL_CHUNK_METRICS seed=24301 key=640,1216 source_region=10,19 samples=${west.width * west.height} generation_ns=$generationNanos heap_used_delta_bytes=${heapAfter - heapBefore} cache=${provider.cacheStatistics()}")
    }
}
