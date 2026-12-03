package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.HydrologyConfig
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RuntimeRegionalTerrainProviderTest {
    @Test
    fun `bounded provider reuses immutable region state and regenerates deterministically after eviction`() {
        val provider = CachedRegionalTerrainProvider(
            seed = 285101L,
            mapSize = 3_072,
            regionSizeM = 16_000.0,
            cellSizeM = 250,
            cacheCapacity = 1
        )
        val region = RegionId(10, 10)
        val first = provider.getRegion(region)
        val baseline = first.downstream()
        first.originalElevationM()[0] = Double.NaN
        val repeated = provider.getRegion(region)
        repeated.copyResult().conditionedElevationM[0] = Double.NaN
        assertArrayEquals(baseline, repeated.downstream())
        assertTrue(repeated.originalElevationM()[0].isFinite())
        assertTrue(repeated.conditionedElevationM()[0].isFinite())
        assertEquals(first.status, repeated.copyResult().status)
        assertTrue(repeated.qualificationScope.contains("independent lake closure"))

        provider.getRegion(RegionId(11, 10))
        assertEquals(1, provider.cacheStatistics().currentEntries)
        val regenerated = provider.getRegion(region)
        assertArrayEquals(baseline, regenerated.downstream())
        val stats = provider.cacheStatistics()
        assertEquals(4, stats.requests)
        assertEquals(1, stats.hits)
        assertEquals(3, stats.misses)
        assertEquals(3, stats.generations)
        assertEquals(2, stats.evictions)
        assertEquals(1, stats.capacity)
    }

    @Test
    fun `regional cache identity includes world configuration and authoritative graph inputs`() {
        val key = RegionCacheKey(
            seed = 285101L,
            mapSize = 5_600,
            hydrologyConfig = HydrologyConfig(),
            regionSizeM = 16_000.0,
            cellSizeM = 250,
            regionalConfig = RegionalTerrainConfig(),
            algorithmVersion = "regional-terrain-v1",
            authoritativeHydrologyIdentity = "graph-a",
            region = RegionId(12, 16)
        )
        assertNotEquals(key, key.copy(seed = 285102L))
        assertNotEquals(key, key.copy(mapSize = 3_072))
        assertNotEquals(key, key.copy(hydrologyConfig = HydrologyConfig(maximumRiverSources = 23)))
        assertNotEquals(key, key.copy(regionSizeM = 32_000.0))
        assertNotEquals(key, key.copy(cellSizeM = 125))
        assertNotEquals(key, key.copy(regionalConfig = RegionalTerrainConfig(maxConditioningM = 99.0)))
        assertNotEquals(key, key.copy(algorithmVersion = "regional-terrain-v2"))
        assertNotEquals(key, key.copy(authoritativeHydrologyIdentity = "graph-b"))
        assertNotEquals(key, key.copy(region = RegionId(13, 16)))
    }

    @Test
    fun `explicit invalidation removes only the requested cached region`() {
        val provider = CachedRegionalTerrainProvider(
            seed = 24301L, mapSize = 3_072, regionSizeM = 16_000.0, cacheCapacity = 2
        )
        val region = RegionId(8, 8)
        val initial = provider.getRegion(region).downstream()
        assertTrue(provider.invalidate(region))
        assertTrue(!provider.invalidate(region))
        assertArrayEquals(initial, provider.getRegion(region).downstream())
        assertEquals(2, provider.cacheStatistics().generations)
    }
}
