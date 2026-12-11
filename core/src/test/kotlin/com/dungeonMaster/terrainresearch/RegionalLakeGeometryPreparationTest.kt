package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.*
import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RegionalLakeGeometryPreparationTest {
    @Test
    fun `lake free preparation keeps derived grid metadata without allocating or sampling overlay`() {
        val region = RegionId(0, 0)
        val bounds = OwnedRegionBounds(region, 0.0, 0.0, 16_000.0, 16_000.0)
        val world = WorldModelGenerator(3).generate(WorldSeed(11L))
        var sampleCalls = 0
        val preparation = RegionalLakeGeometryPreparation { sampledWorld, x, y, config ->
            sampleCalls++
            HierarchyPhase3A.sampleTerrain(
                sampledWorld, x, y, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
            )
        }
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(), terminals = emptySet(),
            lakeEquilibria = listOf(LakeEquilibriumRecord("lake-node:metadata", 123.5, 120.0, 0.0, false))
        )

        val result = preparation.prepare(
            input(world, bounds, 64, 64, 5_000.0, emptyList(), graph), null
        )

        assertTrue(result.footprints.isEmpty())
        assertEquals(4, result.refinement)
        assertEquals(62.5, result.fineCellSizeM)
        assertEquals(256, result.fineWidth)
        assertEquals(256, result.fineHeight)
        assertEquals(0, result.sampledTerrainM.size)
        assertEquals(0, sampleCalls)
        assertEquals(mapOf("metadata" to 123.5), result.surfaceElevationByLake,
            "surface metadata continues to reflect the authoritative graph even without local footprints")
    }

    @Test
    fun `preparation filters empty inventory and returns clipped fractional footprints and sampled grid`() {
        val region = RegionId(0, 0)
        val bounds = OwnedRegionBounds(region, 0.0, 0.0, 500.0, 250.0)
        val world = WorldModelGenerator(3).generate(WorldSeed(12L))
        val observations = mutableListOf<Sample>()
        val inventory = listOf(
            PhysicalCellInventory(0, 0.0, 0.0, lakeId = "zero-area", lakePrecipitationM3PerYear = 0.0,
                physicalAreaM2 = 0.0, floodedFraction = .5),
            PhysicalCellInventory(3, 0.0, 0.0, lakeId = "zero-fraction", physicalAreaM2 = 62_500.0,
                floodedFraction = 0.0),
            PhysicalCellInventory(1, 0.0, 0.0, lakeId = "lake", physicalAreaM2 = 62_500.0,
                floodedFraction = .5)
        )
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(), terminals = emptySet(),
            lakeEquilibria = listOf(
                LakeEquilibriumRecord("lake-node:lake", 42.5, 40.0, 1.0, true),
                LakeEquilibriumRecord("lake-node:zero-area", 10.0, 9.0, 0.0, false),
                LakeEquilibriumRecord("lake-node:zero-fraction", 20.0, 19.0, 0.0, false)
            )
        )
        val preparation = RegionalLakeGeometryPreparation { sampledWorld, x, y, config ->
            val elevation = HierarchyPhase3A.sampleTerrain(
                sampledWorld, x, y, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
            )
            observations += Sample(x, y, elevation)
            elevation
        }

        val result = preparation.prepare(input(world, bounds, 2, 1, 250.0, inventory, graph), null)
        val footprint = result.footprints.getValue("lake")

        assertEquals(setOf("lake"), result.footprints.keys)
        assertEquals(mapOf("lake" to 42.5, "zero-area" to 10.0, "zero-fraction" to 20.0),
            result.surfaceElevationByLake)
        assertEquals(mapOf(1 to .5), footprint.authoritativeParentFractions)
        assertEquals(setOf(1), footprint.physicalParentCells)
        assertEquals(mapOf(1 to region), footprint.parentCellOwnership)
        assertEquals(15_625.0, footprint.authoritativeFloodedAreaM2, 1e-9,
            "cell 1 projects from parent coordinates (250,0), then clips at the southern region edge")
        assertEquals(footprint.authoritativeFloodedAreaM2, footprint.refinedFloodedAreaM2, 1e-9)
        assertEquals(0.0, footprint.absoluteAreaDiscrepancyM2, 1e-9)
        assertTrue(footprint.geometryValid)
        assertEquals(mapOf(0 to .125, 1 to .125), footprint.floodedCoverageByL1Cell)

        assertEquals(4, result.refinement)
        assertEquals(62.5, result.fineCellSizeM)
        assertEquals(8, result.fineWidth)
        assertEquals(4, result.fineHeight)
        val expectedCoordinates = (0 until 4).flatMap { y -> (0 until 8).map { x ->
            (bounds.minX + (x + .5) * 62.5) to (bounds.minY + (y + .5) * 62.5)
        } }
        assertEquals(expectedCoordinates, observations.map { it.x to it.y })
        assertEquals(observations.map { it.elevation }.toDoubleArray().toList(), result.sampledTerrainM.toList())
        assertTrue(result.sampledTerrainM.all(Double::isFinite))
    }

    @Test
    fun `adjacent clips preserve logical identity and partial world edge keeps lake grid aligned`() {
        val world = syntheticWorld(351)
        val adjacentInventory = listOf(
            PhysicalCellInventory(1, 0.0, 0.0, lakeId = "shared", physicalAreaM2 = 62_500.0,
                floodedFraction = .5)
        )
        val adjacentGraph = graph("shared", 77.0)
        val west = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0)
        val east = OwnedRegionBounds(RegionId(1, 0), 250.0, 0.0, 500.0, 250.0)
        val partition = partition(world.size, west.id)
        val westResult = RegionalLakeGeometryPreparation().prepare(
            RegionalLakeGeometryPreparationInput(world, west, 1, 1, 250, 250.0, adjacentInventory,
                adjacentGraph, partition, RegionalTerrainConfig()), null
        )
        val eastResult = RegionalLakeGeometryPreparation().prepare(
            RegionalLakeGeometryPreparationInput(world, east, 1, 1, 250, 250.0, adjacentInventory,
                adjacentGraph, partition, RegionalTerrainConfig()), null
        )

        assertEquals(setOf("shared"), westResult.footprints.keys)
        assertEquals(setOf("shared"), eastResult.footprints.keys)
        assertEquals(westResult.surfaceElevationByLake, eastResult.surfaceElevationByLake)
        assertEquals(15_625.0,
            westResult.footprints.getValue("shared").authoritativeFloodedAreaM2 +
                eastResult.footprints.getValue("shared").authoritativeFloodedAreaM2, 1e-9)
        assertEquals(west.id, westResult.footprints.getValue("shared").parentCellOwnership.getValue(1))
        assertEquals(west.id, eastResult.footprints.getValue("shared").parentCellOwnership.getValue(1),
            "the global parent owner remains authoritative while each region receives its clipped fragment")

        val edgeRegion = RegionId(21, 0)
        val edgeBounds = OwnedRegionBounds(edgeRegion, 336_000.0, 0.0, 350_000.0, 16_000.0)
        val edgeInventory = listOf(
            PhysicalCellInventory(349, 0.0, 0.0, lakeId = "edge-lake", physicalAreaM2 = 1_000_000.0,
                floodedFraction = .5)
        )
        val edgePrepared = RegionalLakeGeometryPreparation().prepare(
            RegionalLakeGeometryPreparationInput(
                world, edgeBounds, 56, 64, 250, 1_000.0, edgeInventory, graph("edge-lake", 1_600.0),
                partition(world.size, edgeRegion, edgeBounds), RegionalTerrainConfig()
            ), null
        )
        val edgeFootprint = edgePrepared.footprints.getValue("edge-lake")
        val edgeShoreline = RegionalLakeShorelineConstruction().construct(
            RegionalLakeShorelineConstructionInput(
                edgePrepared.footprints, edgePrepared.surfaceElevationByLake, edgeBounds, 56, 64,
                edgePrepared.refinement, edgePrepared.fineWidth, edgePrepared.fineHeight,
                edgePrepared.fineCellSizeM, edgePrepared.sampledTerrainM, DoubleArray(56 * 64), 100.0
            ), null
        ).getValue("edge-lake")

        assertEquals(224, edgePrepared.fineWidth)
        assertEquals(256, edgePrepared.fineHeight)
        assertEquals(62.5, edgePrepared.fineCellSizeM)
        assertEquals(250_000.0, edgeFootprint.authoritativeFloodedAreaM2, 1e-7)
        assertEquals(edgeFootprint.authoritativeFloodedAreaM2, edgeFootprint.refinedFloodedAreaM2, 1e-7)
        assertEquals(349, edgeFootprint.physicalParentCells.single())
        assertTrue(edgeShoreline.candidateSubcellCount > 0)
        assertTrue(edgeShoreline.floodedAreaM2 > 0.0)
        assertTrue(edgeShoreline.shorelineSegments.all { segment ->
            segment.x1M in edgeBounds.minX..edgeBounds.maxX && segment.x2M in edgeBounds.minX..edgeBounds.maxX &&
                segment.y1M in edgeBounds.minY..edgeBounds.maxY && segment.y2M in edgeBounds.minY..edgeBounds.maxY
        })
    }

    private fun input(
        world: GeneratedWorld,
        bounds: OwnedRegionBounds,
        width: Int,
        height: Int,
        parentSpacingM: Double,
        inventory: List<PhysicalCellInventory>,
        graph: EffectiveHydrologyGraphV1
    ) = RegionalLakeGeometryPreparationInput(
        world, bounds, width, height, 250, parentSpacingM, inventory, graph,
        partition(world.size, bounds.id, bounds), RegionalTerrainConfig()
    )

    private fun partition(size: Int, region: RegionId, bounds: OwnedRegionBounds? = null) = RegionalPartitionResult(
        seed = 0L,
        ownership = RegionOwnership(size, List(size * size) { region }, listOfNotNull(bounds)),
        physicalTransfers = emptyList(), lakeTransfers = emptyList(), ledgers = emptyList(),
        lakeRegionResidualsM3 = emptyMap(), partitionMillis = 0.0, canonicalHash = "geometry-fixture"
    )

    private fun graph(lakeId: String, surface: Double) = EffectiveHydrologyGraphV1(
        nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(), terminals = emptySet(),
        lakeEquilibria = listOf(LakeEquilibriumRecord("lake-node:$lakeId", surface, surface, 0.0, false))
    )

    private fun syntheticWorld(size: Int): GeneratedWorld {
        val count = size * size
        val fields = NoiseFields(
            height = Array(size) { FloatArray(size) { .43f } },
            temperature = Array(size) { FloatArray(size) { .5f } },
            moisture = Array(size) { FloatArray(size) { .5f } },
            precipitationMmPerYear = Array(size) { FloatArray(size) },
            evaporationMmPerYear = Array(size) { FloatArray(size) },
            infiltrationMmPerYear = Array(size) { FloatArray(size) },
            landness = Array(size) { FloatArray(size) { 1f } },
            landMask = Array(size) { BooleanArray(size) { true } }
        )
        val hydrology = Hydrology(
            downstream = IntArray(count) { -1 }, accumulation = FloatArray(count), localRunoffM3PerYear = FloatArray(count),
            landEvaporationM3PerYear = FloatArray(count), landInfiltrationM3PerYear = FloatArray(count),
            landConservationErrorM3PerYear = 0.0, filledHeight = FloatArray(count), watershedIds = IntArray(count) { -1 },
            depressionIds = IntArray(count) { -1 }, basins = emptyList(), lakes = emptyList(), cascadeTransfers = emptyList(),
            cascadeAdjustments = emptyList(), lakeIds = IntArray(count) { -1 }, riverMask = BooleanArray(count),
            riverThreshold = 0f, riverPaths = emptyList(), gridSize = size, cellSizeMeters = 1_000f,
            elevationRangeMeters = 0f
        )
        return GeneratedWorld(WorldSeed(13L), fields, hydrology, Array(size) { Array(size) { Biome.PLAINS } })
    }

    private data class Sample(val x: Double, val y: Double, val elevation: Double)
}
