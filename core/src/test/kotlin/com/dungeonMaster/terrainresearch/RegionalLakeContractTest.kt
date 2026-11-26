package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class RegionalLakeContractTest {
    @Test fun `parent route destination is the first authoritative flooded lake`() {
        val destination = ParentRouteLakeDestinationResolver.resolve(0, intArrayOf(1, 2, 3, -1),
            mapOf(2 to "lake-node:17", 3 to "lake-node:secondary"))

        assertEquals("17", destination)
    }

    @Test fun `different shoreline entry cells resolve to one logical lake destination`() {
        val receivers = intArrayOf(2, 3, -1, -1)
        val lakes = mapOf(2 to "lake-node:17", 3 to "lake-node:17")

        assertEquals(RegionalRouteDestination.LogicalLake("17"),
            RegionalLakeDestinationResolver.resolve(0, receivers, lakes))
        assertEquals(RegionalRouteDestination.LogicalLake("17"),
            RegionalLakeDestinationResolver.resolve(1, receivers, lakes))
    }

    @Test fun `typed lake destination resolver preserves separate lake identities and rejects cycles`() {
        assertEquals(RegionalRouteDestination.LogicalLake("18"),
            RegionalLakeDestinationResolver.resolve(0, intArrayOf(1, -1), mapOf(1 to "lake-node:18")))
        assertEquals(null, RegionalLakeDestinationResolver.resolve(0, intArrayOf(1, 0), emptyMap()))
    }

    @Test fun `fractional parent water area is conserved on fixed L1 grid`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val fragment = RegionalLakeFootprintRefiner.refine(listOf(
            AuthoritativeLakeParentFraction("lake-a", 4, .375, 1_000_000.0, 500.0, 500.0, RegionId(0, 0))
        ), bounds, 4, 4, 250).getValue("lake-a")

        assertEquals(true, fragment.geometryValid)
        assertEquals(375_000.0, fragment.authoritativeFloodedAreaM2)
        assertEquals(fragment.authoritativeFloodedAreaM2, fragment.refinedFloodedAreaM2)
        assertEquals(.375, fragment.floodedCoverageByL1Cell.values.first())
    }

    @Test fun `region clipping preserves only the physical lake fragment`() {
        val bounds = OwnedRegionBounds(RegionId(1, 0), 1000.0, 0.0, 2000.0, 1000.0)
        val fragment = RegionalLakeFootprintRefiner.refine(listOf(
            AuthoritativeLakeParentFraction("lake-a", 4, .5, 1_000_000.0, 1000.0, 500.0, RegionId(0, 0))
        ), bounds, 4, 4, 250).getValue("lake-a")

        assertEquals(250_000.0, fragment.authoritativeFloodedAreaM2)
        assertEquals(fragment.authoritativeFloodedAreaM2, fragment.refinedFloodedAreaM2)
        assertEquals(true, fragment.regionBoundaryIntersectionCount > 0)
    }

    @Test fun `nearby independent lakes retain independent footprint identities`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 2000.0, 1000.0)
        val fragments = RegionalLakeFootprintRefiner.refine(listOf(
            AuthoritativeLakeParentFraction("lake-a", 4, .5, 250_000.0, 500.0, 500.0, RegionId(0, 0)),
            AuthoritativeLakeParentFraction("lake-b", 5, .5, 250_000.0, 1500.0, 500.0, RegionId(0, 0))
        ), bounds, 8, 4, 250)

        assertEquals(setOf("lake-a", "lake-b"), fragments.keys)
        assertEquals(1, fragments.getValue("lake-a").connectedComponents)
        assertEquals(1, fragments.getValue("lake-b").connectedComponents)
    }

    @Test fun `shoreline rasterizer exports canonical closed cell-edge geometry`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val geometry = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0,
            setOf(5, 6, 9, 10), bounds, 4, 4, 250.0)

        assertEquals(250_000.0, geometry.floodedAreaM2)
        assertEquals(2_000.0, geometry.shorelineLengthM)
        assertEquals(1, geometry.connectedComponents)
        assertEquals(8, geometry.shorelineSegments.size)
        assertEquals(72.0, geometry.waterSurfaceElevationM)
    }

    @Test fun `shoreline rasterizer preserves distinct nearby lake components`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val geometry = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0,
            setOf(5, 7), bounds, 4, 4, 250.0)

        assertEquals(2, geometry.connectedComponents)
        assertEquals(2, geometry.wetL1Cells.size)
        assertEquals(8, geometry.shorelineSegments.size)
    }

    @Test fun `parent route lake destination resolver does not invent lake for a cycle`() {
        assertEquals(null, ParentRouteLakeDestinationResolver.resolve(0, intArrayOf(1, 0), emptyMap()))
    }

    @Test fun `logical lake graph supports separate inflow and spillway edges`() {
        val graph = RegionalLakeGraph(setOf("cell:source", "lake-node:17", "cell:outlet"), listOf(
            RegionalLakeGraphEdge("in", "cell:source", "lake-node:17", RegionalLakeEdgeKind.SHORELINE_INFLOW, 4.0),
            RegionalLakeGraphEdge("out", "lake-node:17", "cell:outlet", RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 2.0)
        ))

        val validation = RegionalLakeGraphValidator.validate(graph)

        assertEquals(true, validation.valid, validation.issues.toString())
    }

    @Test fun `logical lake graph rejects lake cascade cycle`() {
        val graph = RegionalLakeGraph(setOf("lake-node:a", "lake-node:b"), listOf(
            RegionalLakeGraphEdge("ab", "lake-node:a", "lake-node:b", RegionalLakeEdgeKind.LAKE_CASCADE, 1.0),
            RegionalLakeGraphEdge("ba", "lake-node:b", "lake-node:a", RegionalLakeEdgeKind.LAKE_CASCADE, 1.0)
        ))

        val validation = RegionalLakeGraphValidator.validate(graph)

        assertEquals(false, validation.valid)
        assertEquals(true, validation.issues.any { it.startsWith("EFFECTIVE_DRAINAGE_CYCLE:") })
    }

    @Test fun `logical lake graph detects outlet mismatch and river bypass`() {
        val graph = RegionalLakeGraph(setOf("cell:river", "lake-node:a", "cell:wrong"), listOf(
            RegionalLakeGraphEdge("out", "lake-node:a", "cell:wrong", RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 3.0)
        ))

        val validation = RegionalLakeGraphValidator.validate(graph,
            authoritativeOutletByLake = mapOf("a" to "cell:outlet"),
            authoritativeLakeByInflowSource = mapOf("cell:river" to "a"))

        assertEquals(false, validation.valid)
        assertEquals(true, validation.issues.any { it.startsWith("AUTHORITATIVE_OUTLET_MISMATCH:") })
        assertEquals(true, validation.issues.any { it.startsWith("RIVER_BYPASSES_AUTHORITATIVE_LAKE:") })
    }

    @Test fun `logical terminal lake rejects an unauthorized spillway`() {
        val graph = RegionalLakeGraph(setOf("lake-node:end", "cell:exit"), listOf(
            RegionalLakeGraphEdge("fake", "lake-node:end", "cell:exit", RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 1.0)
        ))

        val validation = RegionalLakeGraphValidator.validate(graph, authoritativeOutletByLake = mapOf("end" to null))

        assertEquals(false, validation.valid)
        assertEquals(true, validation.issues.any { it.startsWith("UNAUTHORIZED_SECONDARY_SPILLWAY:") })
    }

    @Test fun `land and lake water terms conserve independently`() {
        val inventory = PhysicalCellInventory(cell = 4, precipitationM3PerYear = 100.0,
            lossesM3PerYear = 30.0, lakeId = "lake-17", lakePrecipitationM3PerYear = 40.0,
            lakeLossesM3PerYear = 11.0, floodedFraction = .4)

        val split = PhysicalWaterTermSplitter.split(inventory)

        assertEquals(60.0, split.landPrecipitationM3PerYear)
        assertEquals(19.0, split.landLossesM3PerYear)
        assertEquals(40.0, split.lakePrecipitationM3PerYear)
        assertEquals(11.0, split.lakeLossesM3PerYear)
        assertEquals(70.0, split.netPhysicalContributionM3PerYear)
        assertEquals(inventory.precipitationM3PerYear - inventory.lossesM3PerYear,
            split.netPhysicalContributionM3PerYear)
    }

    @Test fun `physical water splitter rejects lake terms exceeding source inventory`() {
        assertThrows(IllegalArgumentException::class.java) {
            PhysicalWaterTermSplitter.split(PhysicalCellInventory(cell = 4,
                precipitationM3PerYear = 10.0, lossesM3PerYear = 0.0,
                lakePrecipitationM3PerYear = 11.0))
        }
    }

    @Test fun `child allocation conserves four water terms separately`() {
        val split = SplitPhysicalWaterTerms(101.0, 33.0, 47.0, 19.0)
        val children = PhysicalWaterTermSplitter.allocate(split, listOf(9 to .2, 2 to .3, 5 to .5))

        assertEquals(101.0, children.values.sumOf { it.landPrecipitationM3PerYear })
        assertEquals(33.0, children.values.sumOf { it.landLossesM3PerYear })
        assertEquals(47.0, children.values.sumOf { it.lakePrecipitationM3PerYear })
        assertEquals(19.0, children.values.sumOf { it.lakeLossesM3PerYear })
    }

    @Test fun `one logical lake may describe regional fragments without owning a new level`() {
        val lake = RegionalLakeContract(
            lakeId = "lake-17",
            authoritativeSurfaceElevationM = 143.25,
            parentCellFloodedFractions = mapOf(10 to .25, 11 to 1.0),
            physicalParentCells = setOf(10, 11, 12),
            accountingParentCells = setOf(10, 11, 12),
            parentCellsRoutingToLake = setOf(9, 10, 11),
            parentCellOwnership = mapOf(10 to RegionId(0, 0), 11 to RegionId(0, 0), 12 to RegionId(0, 0)),
            lakePrecipitationM3PerYear = 12.0,
            lakeLossesM3PerYear = 5.0,
            accountingResidualM3PerYear = 0.0,
            importedLakeInflows = emptyList(), lakeAccountingTransfers = emptyList(),
            physicalInflowCrossings = emptyList(), physicalOutflowCrossings = emptyList(),
            incomingLakeEdges = emptyList(), outgoingLakeEdges = emptyList(),
            spillwayParentCells = 11 to 12,
            spillwayDestinationParentCell = 12,
            terminal = false,
            upstreamLakeIds = emptySet(), downstreamLakeIds = emptySet()
        )

        assertEquals("lake-17", lake.lakeId)
        assertEquals(143.25, lake.authoritativeSurfaceElevationM)
        assertEquals(.25, lake.parentCellFloodedFractions.getValue(10))
        assertEquals(12.0, lake.lakePrecipitationM3PerYear)
    }

    @Test fun `regional lake contract rejects invalid flooded fractions`() {
        assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeContract("lake-17", 143.25, mapOf(10 to 1.01), setOf(10), setOf(10), emptySet(),
                mapOf(10 to RegionId(0, 0)), 0.0, 0.0, 0.0, emptyList(), emptyList(), emptyList(), emptyList(),
                emptyList(), emptyList(), null, null,
                terminal = true, upstreamLakeIds = emptySet(), downstreamLakeIds = emptySet())
        }
    }

    @Test fun `regional fragments keep one authoritative lake surface and disjoint ownership`() {
        val west = regionalFragment("lake-17", 143.25, 10, RegionId(0, 0))
        val east = regionalFragment("lake-17", 143.25, 11, RegionId(1, 0))

        assertEquals(true, RegionalLakeFragmentValidator.validate(listOf(west, east)).valid)
    }

    @Test fun `regional fragment validator identifies inconsistent lake levels`() {
        val west = regionalFragment("lake-17", 143.25, 10, RegionId(0, 0))
        val east = regionalFragment("lake-17", 143.26, 11, RegionId(1, 0))

        val validation = RegionalLakeFragmentValidator.validate(listOf(west, east))

        assertEquals(false, validation.valid)
        assertEquals(true, validation.issues.any { it.startsWith("INCONSISTENT_LAKE_SURFACE:") })
    }

    private fun regionalFragment(lakeId: String, surface: Double, cell: Int, region: RegionId) = RegionalLakeContract(
        lakeId, surface, mapOf(cell to 1.0), setOf(cell), setOf(cell), setOf(cell), mapOf(cell to region), 1.0, .25, 0.0,
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
        spillwayParentCells = 20 to 21, spillwayDestinationParentCell = 21, terminal = false,
        upstreamLakeIds = emptySet(), downstreamLakeIds = emptySet())
}
