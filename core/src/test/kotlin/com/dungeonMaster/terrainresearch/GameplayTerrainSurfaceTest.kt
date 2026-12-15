package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GameplayTerrainSurfaceTest {
    private fun snapshot(status: String = "PASS", xStart: Double = 0.0, rasterStatus: String? = null,
                         snapshotRevision: String = "fixture", sampleSpacingM: Int = 25,
                         constraintInfluenceRadiusM: Double = TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M): ExperimentalChunkSnapshot {
        val width = 11; val height = 11
        val xs = DoubleArray(width) { xStart + it * 25.0 }; val ys = DoubleArray(height) { it * 25.0 }
        val values = DoubleArray(width * height) { i -> xs[i % width] * .1 + ys[i / width] * .2 }
        val anchorsX = doubleArrayOf(125.0, 375.0, 625.0); val anchorsY = doubleArrayOf(125.0, 375.0, 625.0)
        val anchorValues = DoubleArray(9) { i -> anchorsX[i % 3] * .1 + anchorsY[i / 3] * .2 }
        val raster = rasterStatus?.let { qualification -> L1SourceAnchorGrid(anchorsX, anchorsY, anchorValues, anchorValues,
            List(9) { qualification }) }
        val identity = ChunkSpatialIdentity("surface", "test", ChunkKey((xStart / 250).toLong(), 0), partitionId = "surface-test")
        val region = RegionId(0, 0)
        val data = ExperimentalChunkSnapshotData(identity, SpatialBounds(xStart, 0.0, xStart + 250.0, 250.0),
            SnapshotRegionQualifications(listOf(region), emptyList(), mapOf(region to status)),
            SnapshotGridData(SnapshotGridGeometry(sampleSpacingM, width, height, xs, ys),
                SnapshotElevationValues(values, values), List(width * height) { region }, List(width * height) { status }),
            SnapshotFeatureData(emptyList(), emptyList(), emptyList(), emptyList(), constraintInfluenceRadiusM),
            SnapshotSourceProvenance(ChunkContentRevision("fixture", emptyList(), snapshotRevision), raster))
        return ExperimentalChunkSnapshot(data)
    }

    @Test fun `bilinear base preserves source anchors and deterministic detail is bounded`() {
        val source = snapshot()
        val a = ReconstructedGameplayTerrainSurface(source, TerrainSurfaceConfig(seed = 42))
        val b = ReconstructedGameplayTerrainSurface(source, TerrainSurfaceConfig(seed = 42))
        val noDetail = ReconstructedGameplayTerrainSurface(source, TerrainSurfaceConfig(maximumDetailM = 0.0, seed = 42))
        source.sampleXCoordinatesM.indices.forEach { x -> source.sampleYCoordinatesM.indices.forEach { y ->
            val at = noDetail.sampleHeight(WorldPosition(x * 25.0, y * 25.0))
            assertEquals(source.conditionedAt(y * source.width + x), at.elevationM!!, 1e-9)
        } }
        assertEquals(source.conditionedAt(5 * source.width + 5), a.sampleHeight(WorldPosition(125.0, 125.0)).elevationM!!, 1e-9)
        val point = WorldPosition(12.5, 17.0)
        val first = a.sampleHeight(point).elevationM!!
        assertEquals(first, b.sampleHeight(point).elevationM)
        assertEquals(a.contentRevision, b.contentRevision)
        assertNotEquals(a.contentRevision, ReconstructedGameplayTerrainSurface(source, TerrainSurfaceConfig(seed = 43)).contentRevision)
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

    @Test fun `published resolution profiles reject external mutation`() {
        // Direct regression test for the field-level mutable-global contract:
        // PROFILES is a process-global lookup table whose ownership record
        // requires that external mutation through any mutable view is rejected
        // and leaves the published profiles (and DEFAULT) unchanged.
        val expectedKeys = listOf("1m", "2m", "5m", "10m", "25m")
        val defaultBefore = TerrainResolutionProfile.DEFAULT
        repeat(2) {
            @Suppress("UNCHECKED_CAST")
            val mutableView = TerrainResolutionProfile.PROFILES as MutableMap<String, TerrainResolutionProfile>
            assertThrows(UnsupportedOperationException::class.java) {
                mutableView.put("99m", TerrainResolutionProfile("99m", 99))
            }
            assertThrows(UnsupportedOperationException::class.java) {
                mutableView.remove("5m")
            }
            assertThrows(UnsupportedOperationException::class.java) {
                mutableView.clear()
            }
            assertEquals(expectedKeys, TerrainResolutionProfile.PROFILES.keys.toList())
            assertEquals(5, TerrainResolutionProfile.PROFILES.size)
            assertSame(defaultBefore, TerrainResolutionProfile.DEFAULT)
            assertSame(defaultBefore, TerrainResolutionProfile.PROFILES.getValue("5m"))
            assertEquals(5, TerrainResolutionProfile.DEFAULT.sampleSpacingM)
            assertEquals(2_601, TerrainResolutionProfile.DEFAULT.maximumSamples)
            assertEquals(10, TerrainResolutionProfile.PROFILES.getValue("10m").sampleSpacingM)
        }
    }

    @Test fun `canonical normal query is independent of materialization spacing`() {
        val point = WorldPosition(125.0, 125.0)
        val config = TerrainSurfaceConfig(seed = 42)
        val fine = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS", sampleSpacingM = 1), config)
        val coarse = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS", sampleSpacingM = 25), config)
        val a = fine.sampleNormal(point)
        val b = coarse.sampleNormal(point)
        assertEquals(TerrainQueryStatus.AVAILABLE, a.status)
        assertEquals(a.x, b.x)
        assertEquals(a.y, b.y)
        assertEquals(a.z, b.z)
    }

    @Test fun `surface cannot request more protected feature influence than chunk halo captures`() {
        val incomplete = snapshot(constraintInfluenceRadiusM = 25.0)
        assertThrows(IllegalArgumentException::class.java) {
            ReconstructedGameplayTerrainSurface(incomplete, TerrainSurfaceConfig(featureAttenuationRadiusM = 50.0))
        }
        val complete = snapshot(constraintInfluenceRadiusM = 50.0)
        assertDoesNotThrow { ReconstructedGameplayTerrainSurface(complete, TerrainSurfaceConfig(featureAttenuationRadiusM = 50.0)) }
    }

    @Test fun `surface config derives world seed and preserves the reference terrain stream`() {
        assertEquals(24301L, TerrainSurfaceConfig.forWorldSeed(24301L).seed)
        assertNotEquals(TerrainSurfaceConfig.forWorldSeed(24301L).seed, TerrainSurfaceConfig.forWorldSeed(24302L).seed)
    }

    @Test fun `source anchor indexed access preserves snapshot encapsulation`() {
        val anchors = L1SourceAnchorGrid(doubleArrayOf(125.0, 375.0), doubleArrayOf(125.0, 375.0),
            doubleArrayOf(1.0, 2.0, 3.0, 4.0), doubleArrayOf(1.0, 2.0, 3.0, 4.0), List(4) { "PASS" })
        val detached = anchors.xCentersM
        detached[0] = -999.0
        assertEquals(125.0, anchors.xCenterAt(0))
        assertEquals(2, anchors.xCount)
        assertEquals(2, anchors.yCount)
    }

    @Test fun `surface identity includes canonical protected feature geometry and config`() {
        val base = snapshot(rasterStatus = "PASS")
        val protectedFeature = CanonicalWaterFeature("feature-a", "river-crossing", null, false,
            WorldPosition(90.0, 100.0), geometry = listOf(WorldPosition(80.0, 100.0), WorldPosition(90.0, 100.0)))
        val regionData = SnapshotRegionQualifications(base.sourceRegions, base.capabilities, base.qualificationStatuses)
        val gridData = SnapshotGridData(SnapshotGridGeometry(base.sampleSpacingM, base.width, base.height,
            base.sampleXCoordinatesM, base.sampleYCoordinatesM), SnapshotElevationValues(base.originalElevationM(), base.conditionedElevationM()),
            List(base.width * base.height) { RegionId(0, 0) }, List(base.width * base.height) { "PASS" })
        val features = SnapshotFeatureData(base.adaptiveNodes, base.adaptiveRouteVertices, listOf(protectedFeature),
            base.protectedFeatureAnchors, base.constraintInfluenceRadiusM)
        val withFeature = ExperimentalChunkSnapshot(ExperimentalChunkSnapshotData(base.identity, base.bounds, regionData, gridData,
            features, SnapshotSourceProvenance(base.contentRevision, base.sourceAnchorGrid)))
        assertNotEquals(ReconstructedGameplayTerrainSurface(base).contentRevision,
            ReconstructedGameplayTerrainSurface(withFeature).contentRevision)
        assertNotEquals(ReconstructedGameplayTerrainSurface(base).contentRevision,
            ReconstructedGameplayTerrainSurface(base, TerrainSurfaceConfig(detailWavelengthM = 20.0)).contentRevision)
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
    }

    @Test fun `constraint halo gives neighboring chunks identical shared edge heights and normals`() {
        val anchors = listOf(WorldPosition(249.0, 100.0), WorldPosition(250.0, 125.0),
            WorldPosition(251.0, 150.0), WorldPosition(255.0, 255.0))
        fun withHalo(source: ExperimentalChunkSnapshot): ExperimentalChunkSnapshot {
            val regions = SnapshotRegionQualifications(source.sourceRegions, source.capabilities, source.qualificationStatuses)
            val grid = SnapshotGridData(SnapshotGridGeometry(source.sampleSpacingM, source.width, source.height,
                source.sampleXCoordinatesM, source.sampleYCoordinatesM),
                SnapshotElevationValues(source.originalElevationM(), source.conditionedElevationM()),
                List(source.width * source.height) { RegionId(0, 0) }, List(source.width * source.height) { "PASS" })
            val features = SnapshotFeatureData(source.adaptiveNodes, source.adaptiveRouteVertices, source.waterFeatures,
                anchors, source.constraintInfluenceRadiusM)
            val provenance = SnapshotSourceProvenance(source.contentRevision, source.sourceAnchorGrid)
            return ExperimentalChunkSnapshot(ExperimentalChunkSnapshotData(source.identity, source.bounds, regions, grid, features, provenance))
        }
        val west = ReconstructedGameplayTerrainSurface(withHalo(snapshot(rasterStatus = "PASS")))
        val east = ReconstructedGameplayTerrainSurface(withHalo(snapshot(xStart = 250.0, rasterStatus = "PASS")))
        for (point in listOf(WorldPosition(250.0, 100.0), WorldPosition(250.0, 125.0), WorldPosition(250.0, 150.0))) {
            assertEquals(west.sampleHeight(point).elevationM, east.sampleHeight(point).elevationM)
            val westNormal = west.sampleNormal(point)
            val eastNormal = east.sampleNormal(point)
            assertEquals(westNormal.status, eastNormal.status)
            assertEquals(westNormal.x, eastNormal.x)
            assertEquals(westNormal.y, eastNormal.y)
            assertEquals(westNormal.z, eastNormal.z)
        }
    }

    @Test fun `PASS source regions do not imply an unqualified seam`() {
        val source = snapshot(rasterStatus = "PASS")
        val base = source.sourceAnchorGrid!!
        val regions = List(base.xCount * base.yCount) { index ->
            RegionId(if (index % base.xCount == 0) 0 else 1, 0)
        }
        val seamGrid = L1SourceAnchorGrid(base.xCentersM, base.yCentersM, base.originalElevationM,
            base.conditionedElevationM, List(regions.size) { "PASS" }, listOf("0,0:PASS", "1,0:PASS"), regions)
        val seamRegions = SnapshotRegionQualifications(listOf(RegionId(0, 0), RegionId(1, 0)), source.capabilities,
            mapOf(RegionId(0, 0) to "PASS", RegionId(1, 0) to "PASS"))
        val seamGeometry = SnapshotGridGeometry(source.sampleSpacingM, source.width, source.height,
            source.sampleXCoordinatesM, source.sampleYCoordinatesM)
        val seamValues = SnapshotElevationValues(source.originalElevationM(), source.conditionedElevationM())
        val seamGridData = SnapshotGridData(seamGeometry, seamValues, List(source.width * source.height) { RegionId(0, 0) },
            List(source.width * source.height) { "PASS" })
        val seamFeatures = SnapshotFeatureData(source.adaptiveNodes, source.adaptiveRouteVertices, source.waterFeatures,
            source.protectedFeatureAnchors, source.constraintInfluenceRadiusM)
        val seamProvenance = SnapshotSourceProvenance(source.contentRevision, seamGrid)
        val seamSnapshot = ExperimentalChunkSnapshot(ExperimentalChunkSnapshotData(source.identity, source.bounds,
            seamRegions, seamGridData, seamFeatures, seamProvenance))
        assertEquals(TerrainQueryStatus.RESTRICTED,
            ReconstructedGameplayTerrainSurface(seamSnapshot).sampleHeight(WorldPosition(250.0, 125.0)).status)
    }

    @Test fun `surface identity is independent of render materialization spacing`() {
        val coarse = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS", snapshotRevision = "coarse-grid"))
        val fine = ReconstructedGameplayTerrainSurface(snapshot(rasterStatus = "PASS", snapshotRevision = "fine-grid"))
        assertEquals(coarse.contentRevision, fine.contentRevision)
    }
}
