package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertTrue
import kotlin.system.measureNanoTime
import java.lang.management.ManagementFactory
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertNotNull

class SpatialTerrainContractTest {
    private fun emptyProvider() = object : RegionalTerrainProvider {
        override fun getRegion(key: RegionId): RegionalTerrainSnapshot = throw UnsupportedOperationException("Provider not needed for pure addressing")
        override fun invalidate(key: RegionId) = false
        override fun clearRegionCache() = Unit
        override fun cacheStatistics() = RegionCacheStatistics(0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0)
    }
    private fun contract() = L1SpatialContract(emptyProvider(), "world-a", "config-a")

    @Test fun `sample cap rejects oversized grids before coordinate or elevation allocation`() {
        assertThrows(IllegalArgumentException::class.java) { ChunkConfig(maximumSamples = ChunkConfig.HARD_MAXIMUM_SAMPLES + 1) }
        val hugeExtent = L1SpatialContract(emptyProvider(), "huge", "config", worldExtentM = 1_000_000_000_000.0)
        val hugeChunk = ExperimentalChunkGenerator(hugeExtent, ChunkConfig(chunkSizeM = Int.MAX_VALUE, sampleSpacingM = 1))
        assertThrows(IllegalArgumentException::class.java) { hugeChunk.generate(ChunkKey(0, 0)) }
    }

    @Test fun `region ownership is half open and includes the closed world edge`() {
        val c = contract()
        assertEquals(RegionId(0, 0), c.regionAt(WorldPosition(0.0, 0.0)))
        assertEquals(RegionId(1, 1), c.regionAt(WorldPosition(16_000.0, 16_000.0)))
        assertEquals(RegionId(21, 21), c.regionAt(WorldPosition(350_000.0, 350_000.0)))
        assertThrows(IllegalArgumentException::class.java) { c.regionAt(WorldPosition(-0.001, 0.0)) }
        assertThrows(IllegalArgumentException::class.java) { c.regionAt(WorldPosition(Double.NaN, 0.0)) }
        assertThrows(IllegalArgumentException::class.java) { c.regionAt(WorldPosition(Double.POSITIVE_INFINITY, 0.0)) }
        assertEquals(RegionId(1, 0), c.regionAt(WorldPosition(16_000.0, 15_999.999)))
    }

    @Test fun `canonical coordinates retain positive-side boundaries and partial final chunks`() {
        val coordinates = WorldCoordinateSystem(WorldSpatialConfig(worldExtentM = 1_025.0, regionSizeM = 400.0, chunkSizeM = 250))
        assertEquals(RegionId(0, 0), coordinates.regionAt(WorldPosition(0.0, 0.0)))
        assertEquals(RegionId(1, 0), coordinates.regionAt(WorldPosition(400.0, 399.999)))
        assertEquals(ChunkKey(1, 1), coordinates.chunkAt(WorldPosition(250.0, 250.0)))
        assertEquals(ChunkKey(4, 4), coordinates.chunkAt(WorldPosition(1_025.0, 1_025.0)))
        assertEquals(SpatialBounds(1_000.0, 1_000.0, 1_025.0, 1_025.0), coordinates.chunkBounds(ChunkKey(4, 4)))
        assertEquals(null, coordinates.chunkBounds(ChunkKey(5, 4)))
        assertThrows(IllegalArgumentException::class.java) { coordinates.chunkAt(WorldPosition(-0.001, 0.0)) }
    }

    @Test fun `dependency plan includes edge-only region without sample or anchor center`() {
        val spatial = L1SpatialContract(emptyProvider(), "world", "config", worldExtentM = 1_000.0,
            regionSizeM = 40.0, cellSizeM = 250)
        val plan = ChunkDependencyResolver(spatial, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 250,
            constraintInfluenceRadiusM = 0.0)).resolve(ChunkKey(1, 1))
        val edgeOnly = RegionId(7, 7)
        assertTrue(edgeOnly in plan.footprintRegions)
        assertTrue(edgeOnly !in plan.sampleRegions)
        assertTrue(edgeOnly !in plan.anchorRegions)
        assertTrue(edgeOnly in plan.regionsToLoad)
    }

    @Test fun `chunk identity is stable across content revisions and changes by location`() {
        val a = ChunkSpatialIdentity("w", "c", ChunkKey(2, 3))
        val regenerated = ChunkSpatialIdentity("w", "c", ChunkKey(2, 3))
        assertEquals(a.stableId, regenerated.stableId)
        assertNotEquals(a.stableId, ChunkSpatialIdentity("w", "c", ChunkKey(3, 3)).stableId)
        assertNotEquals(a.stableId, ChunkSpatialIdentity("w2", "c", ChunkKey(2, 3)).stableId)
        assertNotEquals(a.stableId, ChunkSpatialIdentity("w", "c", ChunkKey(2, 3), partitionId = "square:500m@0,0").stableId)
        val coarseSampling = ChunkSpatialIdentity("w", "c", ChunkKey(2, 3), partitionId = "square:250m@0,0")
        val fineSampling = ChunkSpatialIdentity("w", "c", ChunkKey(2, 3), partitionId = "square:250m@0,0")
        assertEquals(coarseSampling.stableId, fineSampling.stableId)
        assertEquals(coarseSampling.spatialChunkId, fineSampling.spatialChunkId)
        assertNotEquals(ChunkContentRevision("terrain-v1", emptyList(), "source-a").sourceContentRevision,
            ChunkContentRevision("terrain-v1", emptyList(), "source-b").sourceContentRevision)
    }

    @Test fun `experimental chunks reproduce content and share absolute-coordinate edges`() {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 2)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        // This historical seam fixture compares adjacent 250 m samples; Phase 3B.1's stream profile is 25 m.
        val generator = ExperimentalChunkGenerator(l1, ChunkConfig(sampleSpacingM = 250))
        val runtime = Runtime.getRuntime()
        val heapBefore = runtime.totalMemory() - runtime.freeMemory()
        lateinit var west: ExperimentalChunkSnapshot
        val generationNanos = measureNanoTime { west = generator.generate(ChunkKey(640, 1_216)) }
        val east = generator.generate(ChunkKey(641, 1_216))
        val repeated = generator.generate(ChunkKey(640, 1_216))
        assertArrayEquals(west.originalElevationM(), repeated.originalElevationM())
        assertEquals(west.identity.stableId, repeated.identity.stableId)
        assertEquals(west.contentRevision.fingerprint, repeated.contentRevision.fingerprint)
        assertNotNull(west.sourceAnchorGrid)
        assertEquals(west.sourceAnchorGrid!!.fingerprint, repeated.sourceAnchorGrid!!.fingerprint)
        assertEquals(ReconstructedGameplayTerrainSurface(west).contentRevision,
            ReconstructedGameplayTerrainSurface(repeated).contentRevision)
        assertEquals(west.originalElevationM()[1], east.originalElevationM()[0])
        assertEquals(west.conditionedElevationM()[1], east.conditionedElevationM()[0])
        assertEquals(250.0, west.sampleXCoordinatesM.last() - west.sampleXCoordinatesM.first())
        assertEquals(160_000.0, west.sampleXCoordinatesM.first())
        val twentyFive = ExperimentalChunkGenerator(l1, ChunkConfig(sampleSpacingM = 25)).generate(ChunkKey(640, 1_216))
        val five = ExperimentalChunkGenerator(l1, ChunkConfig(sampleSpacingM = 5)).generate(ChunkKey(640, 1_216))
        val sixty = ExperimentalChunkGenerator(l1, ChunkConfig(sampleSpacingM = 60)).generate(ChunkKey(640, 1_216))
        val overwide = ExperimentalChunkGenerator(l1, ChunkConfig(sampleSpacingM = 300)).generate(ChunkKey(640, 1_216))
        assertEquals(11, twentyFive.width)
        assertEquals(51, five.width)
        assertEquals(6, sixty.width)
        assertEquals(160_250.0, sixty.sampleXCoordinatesM.last())
        assertEquals(160_240.0, sixty.sampleXCoordinatesM[sixty.width - 2])
        assertEquals(west.identity.stableId, five.identity.stableId)
        assertNotEquals(west.contentRevision.fingerprint, five.contentRevision.fingerprint)
        assertEquals(west.sampleXCoordinatesM.toList(), overwide.sampleXCoordinatesM.toList())
        assertNotEquals(west.contentRevision.fingerprint, overwide.contentRevision.fingerprint)
        assertThrows(IllegalArgumentException::class.java) { ChunkConfig(sampleSpacingM = 0) }
        assertThrows(IllegalArgumentException::class.java) {
            ExperimentalChunkGenerator(l1, ChunkConfig(maximumSamples = 3)).generate(ChunkKey(640, 1_216))
        }
        val north = generator.generate(ChunkKey(640, 1_217))
        val northeast = generator.generate(ChunkKey(641, 1_217))
        assertEquals(west.originalAt(west.width * (west.height - 1)), north.originalAt(0))
        assertEquals(west.originalAt(west.width * west.height - 1), northeast.originalAt(0))
        assertEquals(west.boundaries.single { it.side == ChunkBoundarySide.EAST }.positions.last(),
            east.boundaries.single { it.side == ChunkBoundarySide.WEST }.positions.last())
        val mutated = west.originalElevationM()
        mutated[0] = Double.NaN
        val mutatedCoordinates = west.sampleXCoordinatesM
        mutatedCoordinates[0] = Double.NaN
        assertEquals(west.originalAt(0), repeated.originalAt(0))
        assertEquals(160_000.0, west.sampleXCoordinatesM.first())
        assertThrows(UnsupportedOperationException::class.java) { (west.waterFeatures as MutableList).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (west.adaptiveNodes as MutableList).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (west.contentRevision.sourceRevisions as MutableList).clear() }
        val edgeContract = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m", worldExtentM = 350_123.0)
        val partialEdge = ExperimentalChunkGenerator(edgeContract).generate(ChunkKey(1_400, 0))
        assertEquals(350_123.0, partialEdge.bounds.maxX)
        assertEquals(350_123.0, partialEdge.sampleXCoordinatesM.last())
        assertEquals(123.0, partialEdge.sampleXCoordinatesM.last() - partialEdge.sampleXCoordinatesM.first())
        assertEquals(ChunkBoundarySide.EAST, partialEdge.boundaries.single { it.side == ChunkBoundarySide.EAST }.side)
        val allocationBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        if (allocationBean?.isThreadAllocatedMemorySupported == true && !allocationBean.isThreadAllocatedMemoryEnabled)
            allocationBean.isThreadAllocatedMemoryEnabled = true
        val threadId = Thread.currentThread().id
        for (spacing in listOf(250, 25, 5, 1)) {
            val measuredGenerator = ExperimentalChunkGenerator(l1, ChunkConfig(sampleSpacingM = spacing))
            measuredGenerator.generate(ChunkKey(640, 1_216)) // warm-up
            measuredGenerator.generate(ChunkKey(640, 1_216)) // warm-up
            val beforeAllocated = allocationBean?.getThreadAllocatedBytes(threadId) ?: -1L
            lateinit var measured: ExperimentalChunkSnapshot
            val elapsed = measureNanoTime { measured = measuredGenerator.generate(ChunkKey(640, 1_216)) }
            val afterAllocated = allocationBean?.getThreadAllocatedBytes(threadId) ?: -1L
            val allocated = if (beforeAllocated >= 0 && afterAllocated >= beforeAllocated) afterAllocated - beforeAllocated else -1L
            println("SPATIAL_SAMPLING_METRIC spacing_m=$spacing sample_count=${measured.width * measured.height} generation_ns=$elapsed allocated_bytes=$allocated primitive_elevation_bytes=${measured.width.toLong() * measured.height * 16}")
        }
        assertEquals(RegionId(10, 19), west.sourceRegions.single())
        assertTrue(west.waterFeatures.none { it.kind == "lake-footprint" })
        val heapAfter = runtime.totalMemory() - runtime.freeMemory()
        println("SPATIAL_CHUNK_METRICS seed=24301 key=640,1216 source_region=10,19 samples=${west.width * west.height} generation_ns=$generationNanos heap_used_delta_bytes=${heapAfter - heapBefore} cache=${provider.cacheStatistics()}")
    }

    @Test fun `snapshot publication detaches mutable materialization buffers`() {
        val region = RegionId(0, 0)
        val regions = mutableListOf(region)
        val statuses = mutableMapOf(region to "PASS")
        val xs = doubleArrayOf(0.0, 10.0)
        val ys = doubleArrayOf(0.0, 10.0)
        val original = doubleArrayOf(1.0, 2.0, 3.0, 4.0)
        val conditioned = doubleArrayOf(1.0, 2.0, 3.0, 4.0)
        val sampleOwners = MutableList(4) { region }
        val sampleStatuses = MutableList(4) { "PASS" }
        val feature = CanonicalWaterFeature("feature-a", "test", null, false)
        val features = mutableListOf(feature)
        val input = ExperimentalChunkSnapshotData(
            ChunkSpatialIdentity("immutable-world", "fixture", ChunkKey(0, 0)), SpatialBounds(0.0, 0.0, 10.0, 10.0),
            SnapshotRegionQualifications(regions, emptyList(), statuses),
            SnapshotGridData(SnapshotGridGeometry(10, 2, 2, xs, ys), SnapshotElevationValues(original, conditioned),
                sampleOwners, sampleStatuses),
            SnapshotFeatureData(emptyList(), emptyList(), features, emptyList(), 25.0),
            SnapshotSourceProvenance(ChunkContentRevision("fixture", emptyList(), "stable"), null))
        val snapshot = ExperimentalChunkSnapshot(input)
        original[0] = Double.NaN
        conditioned[0] = Double.NaN
        xs[0] = Double.NaN
        ys[0] = Double.NaN
        regions.clear()
        statuses[region] = "MUTATED"
        sampleStatuses[0] = "MUTATED"
        features.clear()
        assertEquals(1.0, snapshot.originalAt(0))
        assertEquals(1.0, snapshot.conditionedAt(0))
        assertEquals(0.0, snapshot.sampleXCoordinatesM.first())
        assertEquals(0.0, snapshot.sampleYCoordinatesM.first())
        assertEquals(listOf(region), snapshot.sourceRegions)
        assertEquals("PASS", snapshot.qualificationStatuses[region])
        assertEquals("PASS", snapshot.boundaries.first().qualificationStatuses.first())
        assertEquals(listOf(feature), snapshot.waterFeatures)
    }

    @Test fun `indexed point access does not invoke bulk elevation array copies`() {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 1)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val snapshot = provider.getRegion(RegionId(10, 19))
        val before = snapshot.elevationArrayCopiesForVerification
        repeat(20) { i -> l1.sampleElevation(WorldPosition(160_000.0 + i, 304_000.0 + i), snapshot) }
        assertEquals(before, snapshot.elevationArrayCopiesForVerification)
        assertEquals(snapshot.originalAt(0), snapshot.originalElevationM()[0])
        assertEquals(before + 1, snapshot.elevationArrayCopiesForVerification)
        val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        if (bean?.isThreadAllocatedMemorySupported == true && !bean.isThreadAllocatedMemoryEnabled) bean.isThreadAllocatedMemoryEnabled = true
        val threadId = Thread.currentThread().id
        val sampleCount = 2_601
        repeat(2) { i -> snapshot.originalElevationM()[i]; snapshot.conditionedElevationM()[i] }
        val oldStartBytes = bean?.getThreadAllocatedBytes(threadId) ?: -1L
        val oldNanos = measureNanoTime { repeat(sampleCount) { i ->
            val index = i % (snapshot.width * snapshot.height)
            snapshot.originalElevationM()[index] + snapshot.conditionedElevationM()[index]
        } }
        val oldEndBytes = bean?.getThreadAllocatedBytes(threadId) ?: -1L
        val copyCountBeforeIndexed = snapshot.elevationArrayCopiesForVerification
        val indexedStartBytes = bean?.getThreadAllocatedBytes(threadId) ?: -1L
        val indexedNanos = measureNanoTime { repeat(sampleCount) { i ->
            val index = i % (snapshot.width * snapshot.height)
            snapshot.originalAt(index) + snapshot.conditionedAt(index)
        } }
        val indexedEndBytes = bean?.getThreadAllocatedBytes(threadId) ?: -1L
        val oldBytes = if (oldStartBytes >= 0 && oldEndBytes >= oldStartBytes) oldEndBytes - oldStartBytes else -1L
        val indexedBytes = if (indexedStartBytes >= 0 && indexedEndBytes >= indexedStartBytes) indexedEndBytes - indexedStartBytes else -1L
        assertEquals(copyCountBeforeIndexed, snapshot.elevationArrayCopiesForVerification)
        if (oldBytes >= 0 && indexedBytes >= 0) assertTrue(oldBytes > indexedBytes)
        println("SPATIAL_POINT_ALLOCATION sample_count=$sampleCount before_bytes=$oldBytes before_ns=$oldNanos after_bytes=$indexedBytes after_ns=$indexedNanos before_full_array_copies=${sampleCount * 2} after_full_array_copies=0")
    }

    @Test fun `content fingerprint covers coordinates capabilities water geometry and canonical order`() {
        val identity = ChunkSpatialIdentity("w", "c", ChunkKey(0, 0), partitionId = "square:250m@0,0")
        val bounds = SpatialBounds(0.0, 0.0, 10.0, 10.0)
        val xs = doubleArrayOf(0.0, 10.0); val ys = doubleArrayOf(0.0, 10.0)
        val originals = doubleArrayOf(1.0, 2.0, 3.0, 4.0)
        val conditioned = doubleArrayOf(1.0, 2.0, 3.0, 4.0)
        val cap = ComponentCapability("elevation", SpatialCapability.AVAILABLE, "regional")
        val status = mapOf(RegionId(0, 0) to "PASS")
        val westFeature = CanonicalWaterFeature("river:r1", "river-crossing", null, false,
            WorldPosition(10.0, 5.0), direction = "east", annualVolumeM3PerYear = 0.0,
            geometry = listOf(WorldPosition(9.0, 5.0), WorldPosition(10.0, 5.0)), qualificationScope = "regional")
        val base = SpatialFingerprintInput("test-v3", 10, identity, bounds, xs, ys, 2, 2,
            originals, conditioned, listOf("0,0:PASS:graph-a"), listOf(cap), status, listOf(westFeature), emptyList(), emptyList(), emptyList())
        fun hash(input: SpatialFingerprintInput = base) = SpatialSnapshotFingerprintBuilder.build(input)
        val baseline = hash()
        assertEquals(baseline, hash())
        val capB = ComponentCapability("drainage", SpatialCapability.PARTIALLY_QUALIFIED, "scoped")
        val featureB = westFeature.copy(id = "river:r2", position = WorldPosition(5.0, 10.0))
        val ordered = hash(base.copy(sourceRevisions = listOf("1,0:PASS:graph-b", "0,0:PASS:graph-a"),
            capabilities = listOf(cap, capB), features = listOf(westFeature, featureB)))
        val reversed = hash(base.copy(sourceRevisions = listOf("0,0:PASS:graph-a", "1,0:PASS:graph-b"),
            capabilities = listOf(capB, cap), features = listOf(featureB, westFeature)))
        assertEquals(ordered, reversed)
        assertNotEquals(baseline, hash(base.copy(capabilities = listOf(cap.copy(state = SpatialCapability.PARTIALLY_QUALIFIED)))))
        assertNotEquals(baseline, hash(base.copy(features = listOf(westFeature.copy(
            geometry = listOf(WorldPosition(9.5, 5.0), WorldPosition(10.0, 5.0)))))))
        assertNotEquals(baseline, hash(base.copy(sampleXs = doubleArrayOf(0.0, 9.0))))
        assertNotEquals(baseline, hash(base.copy(sampleSpacingM = 11)))
        val adaptive = SpatialAdaptiveNode(RefinedCellId(1, 2, 3), WorldPosition(4.0, 5.0), 62.5, 6.0, 7.0, "PASS")
        assertNotEquals(baseline, hash(base.copy(adaptiveNodes = listOf(adaptive))))
        val adaptiveVertex = SpatialAdaptiveVertex(RefinedCellId(2, 1, 4), WorldPosition(5.0, 6.0), 7.0, 8.0, "PASS")
        assertNotEquals(baseline, hash(base.copy(adaptiveVertices = listOf(adaptiveVertex))))
        assertNotEquals(baseline, hash(base.copy(identity = identity.copy(key = ChunkKey(1, 0)))))
    }

    @Test fun `cache eviction and regeneration preserve deterministic chunk content`() {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 1)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val generator = ExperimentalChunkGenerator(l1)
        val original = generator.generate(ChunkKey(640, 1_216))
        generator.generate(ChunkKey(704, 1_216))
        assertTrue(provider.cacheStatistics().evictions > 0)
        val regenerated = generator.generate(ChunkKey(640, 1_216))
        assertEquals(original.identity.stableId, regenerated.identity.stableId)
        assertEquals(original.contentRevision.fingerprint, regenerated.contentRevision.fingerprint)
        assertArrayEquals(original.originalElevationM(), regenerated.originalElevationM())
    }
}
