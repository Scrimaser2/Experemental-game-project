package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.floor

/** Focused source-corpus acceptance; deliberately avoids the historical full replay. */
class Phase3A4d1AcceptanceTest {
    private fun provider(seed: Long, capacity: Int = 4) = CachedRegionalTerrainProvider(seed = seed, mapSize = 5_600, cacheCapacity = capacity)
    private fun chunkKey(x: Double, y: Double, size: Int = 250) = ChunkKey(floor(x / size).toLong(), floor(y / size).toLong())

    @Test fun `case B preserves canonical river crossing position and provenance`() {
        val provider = provider(285101L)
        val l1 = L1SpatialContract(provider, "seed:285101", "regional-terrain-v1|250m")
        val source = provider.getRegion(RegionId(11, 16)).copyResult()
        assertTrue(source.physicalBoundaryPorts.isNotEmpty(), "expected source physical crossings in transit fixture")
        val port = source.physicalBoundaryPorts.first()
        val key = chunkKey(port.crossingX_M, port.crossingY_M)
        val generator = ExperimentalChunkGenerator(l1)
        val first = generator.generate(key)
        val feature = first.waterFeatures.single { it.id == "river:${port.crossingId}" }
        assertEquals(WorldPosition(port.crossingX_M, port.crossingY_M), feature.position)
        assertEquals(port.direction, feature.direction)
        assertEquals(port.annualVolumeM3PerYear, feature.annualVolumeM3PerYear)
        assertFalse(feature.qualified)
        assertNotNull(feature.qualificationReason)
        assertNotNull(feature.sourceRegion)
        assertNotNull(feature.destinationRegion)
        assertNotNull(feature.qualificationScope)
        assertThrows(UnsupportedOperationException::class.java) { (feature.geometry as MutableList).clear() }
        val repeated = generator.generate(key)
        assertEquals(feature.id, repeated.waterFeatures.single { it.id == feature.id }.id)
        assertEquals(first.contentRevision.fingerprint, repeated.contentRevision.fingerprint)
        assertTrue(first.boundaries.isNotEmpty())
    }

    @Test fun `case C preserves adaptive node identity position and elevation`() {
        val provider = provider(285101L)
        val view = L1SpatialContract(provider, "seed:285101", "regional-terrain-v1|250m").regionView(RegionId(12, 16))
        val source = provider.getRegion(RegionId(12, 16)).copyResult()
        // The provider exposes only source-available detail; empty route data stays explicit.
        val sourceNodes = source.adaptiveRefinementPatches.flatMap { it.nodes }.associateBy { it.id }
        val sourceVertices = source.typedAdaptiveConnectorRoutes.flatMap { it.vertices }.associateBy { it.id }
        assertEquals(sourceNodes.size, view.adaptiveNodes.size)
        assertEquals(sourceVertices.size, view.adaptiveRouteVertices.size)
        if (sourceNodes.isNotEmpty()) {
            val first = view.adaptiveNodes.first()
            val sourceNode = sourceNodes.getValue(first.id)
            assertEquals(WorldPosition(sourceNode.xM, sourceNode.yM), first.position)
            assertEquals(sourceNode.elevationM, first.originalElevationM)
            assertEquals(sourceNode.conditionedElevationM, first.conditionedElevationM)
            assertEquals(source.status, first.qualificationStatus)
        }
        if (sourceVertices.isNotEmpty()) {
            val first = view.adaptiveRouteVertices.first()
            val sourceVertex = sourceVertices.getValue(first.id)
            assertEquals(WorldPosition(sourceVertex.xM, sourceVertex.yM), first.position)
            assertEquals(sourceVertex.originalElevationM, first.originalElevationM)
            assertEquals(sourceVertex.conditionedElevationM, first.conditionedElevationM)
            assertEquals(source.status, first.qualificationStatus)
        }
        val repeated = L1SpatialContract(provider, "seed:285101", "regional-terrain-v1|250m").regionView(RegionId(12, 16))
        assertEquals(view.adaptiveNodes, repeated.adaptiveNodes)
        assertEquals(view.adaptiveRouteVertices, repeated.adaptiveRouteVertices)
        println("PHASE3A4D1_CASE_C status=${view.qualificationStatus} adaptive_nodes=${view.adaptiveNodes.size} route_vertices=${view.adaptiveRouteVertices.size} source_typed_routes=${source.typedAdaptiveConnectorRoutes.size}")
        assertTrue(view.capabilities.any { it.component == "effective-drainage" })
        assertNotNull(view.qualificationStatus)
    }

    @Test fun `case D reports actual adjacent regional boundary evidence without qualifying the seam`() {
        val provider = provider(24301L)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val west = l1.regionView(RegionId(10, 19))
        val east = l1.regionView(RegionId(11, 19))
        assertEquals(west.bounds.maxX, east.bounds.minX)
        assertEquals(west.bounds.minY, east.bounds.minY)
        // Regional statuses and actual boundary ports are source evidence; coordinate adjacency alone is not seam qualification.
        assertNotNull(west.qualificationStatus)
        assertNotNull(east.qualificationStatus)
        assertTrue(west.capabilities.any { it.component == "physical-river-crossings" })
        assertTrue(east.capabilities.any { it.component == "physical-river-crossings" })
        assertTrue(west.riverCrossings.all { it.position != null })
        assertTrue(east.riverCrossings.all { it.position != null })
        assertTrue(west.capabilities.any { it.state == SpatialCapability.AVAILABLE || it.state == SpatialCapability.PARTIALLY_QUALIFIED || it.state == SpatialCapability.UNSATISFIED })
        assertTrue(east.capabilities.any { it.state == SpatialCapability.AVAILABLE || it.state == SpatialCapability.PARTIALLY_QUALIFIED || it.state == SpatialCapability.UNSATISFIED })
        val generator = ExperimentalChunkGenerator(l1)
        val westChunk = generator.generate(ChunkKey(703, 1_216))
        val eastChunk = generator.generate(ChunkKey(704, 1_216))
        assertEquals(westChunk.bounds.maxX, eastChunk.bounds.minX)
        assertEquals(westChunk.originalAt(westChunk.width - 1), eastChunk.originalAt(0))
        assertEquals(westChunk.conditionedAt(westChunk.width - 1), eastChunk.conditionedAt(0))
        assertTrue(westChunk.qualificationStatuses.containsKey(RegionId(10, 19)))
        assertTrue(westChunk.qualificationStatuses.containsKey(RegionId(11, 19)))
        assertTrue(eastChunk.qualificationStatuses.containsKey(RegionId(11, 19)))
        val commonCrossings = west.riverCrossings.associateBy { it.id }.keys intersect east.riverCrossings.map { it.id }.toSet()
        commonCrossings.forEach { id ->
            assertEquals(west.riverCrossings.single { it.id == id }.position, east.riverCrossings.single { it.id == id }.position)
        }
        println("PHASE3A4D1_CASE_D west_status=${west.qualificationStatus} east_status=${east.qualificationStatus} coordinate_agreement=true sample_agreement=true common_crossings=${commonCrossings.size} source_seam_qualified=false")
    }

    @Test fun `case E filters lake features to actual regional footprint and leaves shoreline unsupported`() {
        val provider = provider(24301L)
        val region = RegionId(9, 14)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val source = provider.getRegion(region).copyResult()
        val footprint = source.refinedLakeFootprints["46"] ?: source.refinedLakeFootprints.values.first()
        val cells = footprint.floodedCoverageByL1Cell.keys
        assertTrue(cells.isNotEmpty())
        val centerX = source.bounds.minX + (cells.minOf { it % source.width } + cells.maxOf { it % source.width } + 1) * source.cellSizeM / 2.0
        val centerY = source.bounds.minY + (cells.minOf { it / source.width } + cells.maxOf { it / source.width } + 1) * source.cellSizeM / 2.0
        val generator = ExperimentalChunkGenerator(l1)
        val wet = generator.generate(chunkKey(centerX, centerY))
        val id = "lake:${footprint.lakeId}"
        assertTrue(wet.waterFeatures.any { it.id == id && it.bounds != null && !it.qualified })
        assertEquals(SpatialCapability.UNSUPPORTED, wet.capabilities.single { it.component == "lake-shoreline-and-bathymetry" }.state)
        assertEquals(SpatialGameplaySuitability.UNSUITABLE, wet.gameplaySuitability)
        val dry = generator.generate(chunkKey(source.bounds.minX + 1, source.bounds.minY + 1))
        if (dry.identity != wet.identity) assertTrue(!dry.waterFeatures.any { it.id == id })
    }

    @Test fun `case F propagates known unsatisfied source status`() {
        val provider = provider(229668L)
        val l1 = L1SpatialContract(provider, "seed:229668", "regional-terrain-v1|250m")
        val source = provider.getRegion(RegionId(13, 18))
        assertEquals("UNSATISFIED_CONSTRAINTS", source.status)
        val result = ExperimentalChunkGenerator(l1).generate(ChunkKey(208_000L / 250, 288_000L / 250))
        assertTrue(result.qualificationStatuses.values.contains("UNSATISFIED_CONSTRAINTS"))
        assertTrue(result.capabilities.any { it.component == "original-elevation" && it.state == SpatialCapability.UNSATISFIED })
        assertEquals(SpatialGameplaySuitability.UNSUITABLE, result.gameplaySuitability)
    }
}
