package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GameplayTerrainSurfaceTest {
    private fun snapshot(status: String = "PASS", xStart: Double = 0.0, rasterStatus: String? = null,
                         snapshotRevision: String = "fixture"): ExperimentalChunkSnapshot {
        val width = 11; val height = 11
        val xs = DoubleArray(width) { xStart + it * 25.0 }; val ys = DoubleArray(height) { it * 25.0 }
        val values = DoubleArray(width * height) { i -> xs[i % width] * .1 + ys[i / width] * .2 }
        val anchorsX = doubleArrayOf(125.0, 375.0, 625.0); val anchorsY = doubleArrayOf(125.0, 375.0, 625.0)
        val anchorValues = DoubleArray(9) { i -> anchorsX[i % 3] * .1 + anchorsY[i / 3] * .2 }
        val raster = rasterStatus?.let { qualification -> L1SourceAnchorGrid(anchorsX, anchorsY, anchorValues, anchorValues,
            List(9) { qualification }) }
        return ExperimentalChunkSnapshot(ChunkSpatialIdentity("surface", "test", ChunkKey((xStart / 250).toLong(), 0), partitionId = "surface-test"),
            SpatialBounds(xStart, 0.0, xStart + 250.0, 250.0), listOf(RegionId(0, 0)), emptyList(), mapOf(RegionId(0, 0) to status),
            25, values, values, width, height, xs, ys, List(width * height) { RegionId(0, 0) }, List(width * height) { status },
            emptyList(), emptyList(), emptyList(), ChunkContentRevision("fixture", emptyList(), snapshotRevision), raster)
    }

    @Test fun `bilinear base preserves source anchors and deterministic detail is bounded`() {
        val source = snapshot()
        val a = ReconstructedGameplayTerrainSurface(source, seed = 42)
        val b = ReconstructedGameplayTerrainSurface(source, seed = 42)
        val noDetail = ReconstructedGameplayTerrainSurface(source, maximumDetailM = 0.0, seed = 42)
        source.sampleXCoordinatesM.indices.forEach { x -> source.sampleYCoordinatesM.indices.forEach { y ->
            val at = noDetail.sampleHeight(WorldPosition(x * 25.0, y * 25.0))
            assertEquals(source.conditionedAt(y * source.width + x), at.elevationM!!, 1e-9)
        } }
        assertEquals(source.conditionedAt(5 * source.width + 5), a.sampleHeight(WorldPosition(125.0, 125.0)).elevationM!!, 1e-9)
        val point = WorldPosition(12.5, 17.0)
        val first = a.sampleHeight(point).elevationM!!
        assertEquals(first, b.sampleHeight(point).elevationM)
        assertEquals(a.contentRevision, b.contentRevision)
        assertNotEquals(a.contentRevision, ReconstructedGameplayTerrainSurface(source, seed = 43).contentRevision)
        assertTrue(kotlin.math.abs(first - (point.xMeters * .1 + point.yMeters * .2)) <= 3.0)
        assertEquals(TerrainQueryStatus.AVAILABLE, a.sampleSlope(point).status)
        assertEquals(TerrainQueryStatus.AVAILABLE, a.intersectVertical(point, 100.0).status)
        assertEquals(TerrainWaterClass.UNKNOWN, a.classifyWater(point).classification)
    }

    @Test fun `unsupported source is rejected by gameplay queries`() {
        val surface = ReconstructedGameplayTerrainSurface(snapshot("NOT_EVALUATED"))
        assertEquals(TerrainQueryStatus.RESTRICTED, surface.sampleHeight(WorldPosition(100.0, 100.0)).status)
        assertEquals(TerrainQueryStatus.RESTRICTED, surface.sampleNormal(WorldPosition(100.0, 100.0)).status)
    }

    @Test fun `materialization profiles are bounded and independent of render lod`() {
        assertEquals(5, TerrainResolutionProfile.DEFAULT.sampleSpacingM)
        assertEquals(2_601, TerrainResolutionProfile.DEFAULT.maximumSamples)
        assertEquals(10, TerrainResolutionProfile.PROFILES.getValue("10m").chunkConfig().sampleSpacingM)
    }

    @Test fun `terrain relative camera altitude works below at and above legacy elevation`() {
        assertEquals(620.0, cameraWorldElevation(-120.0, 740.0))
        assertEquals(620.0, cameraWorldElevation(0.0, 620.0))
        assertEquals(1_120.0, cameraWorldElevation(800.0, 320.0))
        assertEquals(250.0, cameraWorldElevation(null, 620.0, absoluteElevationMode = true, absoluteElevationM = 250.0))
        assertNull(cameraWorldElevation(null, 620.0))
    }

    @Test fun `crossing observations never fabricate a connected river route`() {
        val crossing = CanonicalWaterFeature("river:port-1", "river-crossing", null, false,
            WorldPosition(100.0, 100.0), annualVolumeM3PerYear = 3.0)
        val geometry = riverGeometry(crossing)
        assertEquals(RiverGeometryStatus.CROSSING_ONLY, geometry.status)
        assertTrue(geometry.centerline.isEmpty())
        val route = riverGeometry(crossing.copy(geometry = listOf(WorldPosition(90.0, 100.0), WorldPosition(100.0, 100.0))))
        assertEquals(RiverGeometryStatus.PARTIALLY_QUALIFIED_ROUTE, route.status)
        assertEquals(2, route.centerline.size)
        val terrain = ReconstructedGameplayTerrainSurface(snapshot())
        assertEquals(TerrainWaterClass.UNKNOWN, terrain.classifyWater(WorldPosition(100.0, 100.0)).classification)
    }

    @Test fun `cell centered halo gives neighboring chunks the same boundary height`() {
        val west = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS"))
        val east = ReconstructedGameplayTerrainSurface(snapshot(xStart = 250.0, rasterStatus = "PASS"))
        assertEquals(west.sampleHeight(WorldPosition(250.0, 125.0)).elevationM!!,
            east.sampleHeight(WorldPosition(250.0, 125.0)).elevationM!!, 1e-9)
        val unsupported = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "UNSATISFIED"))
        assertEquals(TerrainQueryStatus.RESTRICTED, unsupported.sampleHeight(WorldPosition(200.0, 125.0)).status)
        assertTrue(TerrainMeshBuilder.build(snapshot(rasterStatus = "UNSATISFIED"), RenderLod.NEAR).restricted)
    }

    @Test fun `surface identity is independent of render materialization spacing`() {
        val coarse = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS", snapshotRevision = "coarse-grid"))
        val fine = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS", snapshotRevision = "fine-grid"))
        assertEquals(coarse.contentRevision, fine.contentRevision)
    }
}
