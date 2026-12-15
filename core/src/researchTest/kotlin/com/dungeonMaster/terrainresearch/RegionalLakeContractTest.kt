package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalLakeContractTest {
    @Test fun `graph cascade identity does not depend on regional closure membership`() {
        // The canonical graph edge remains the transfer identity when this run does not
        // materialize it in the regional generation subset. Physical measurement status is
        // qualified separately by the replay runner.
        assertEquals("lake-overflow:61",
            canonicalLakeCascadeIdentity("lake-overflow:61", "56", 1, true))
        assertEquals(null,
            canonicalLakeCascadeIdentity("lake-overflow:61", "56", 2, true))
        assertEquals(null,
            canonicalLakeCascadeIdentity("lake-overflow:61", "56", 1, false))
        assertEquals(null,
            canonicalLakeCascadeIdentity("", "56", 1, true))
        assertEquals(null,
            canonicalLakeCascadeIdentity("lake-overflow:61", null, 1, true))
    }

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

    @Test fun `a fully flooded lake parent remains contained in its one regional footprint`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val fragment = RegionalLakeFootprintRefiner.refine(listOf(
            AuthoritativeLakeParentFraction("contained", 4, 1.0, 250_000.0,
                500.0, 500.0, RegionId(0, 0))
        ), bounds, 4, 4, 250).getValue("contained")

        assertEquals(250_000.0, fragment.authoritativeFloodedAreaM2)
        assertEquals(250_000.0, fragment.refinedFloodedAreaM2)
        assertEquals(1, fragment.connectedComponents)
        assertEquals(1, fragment.physicalParentCells.size)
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

    @Test fun `one logical lake footprint conserves across two neighboring regions`() {
        val parent = AuthoritativeLakeParentFraction("lake-span", 7, .5, 1_000_000.0,
            1000.0, 500.0, RegionId(0, 0))
        val west = RegionalLakeFootprintRefiner.refine(listOf(parent),
            OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0), 4, 4, 250).getValue("lake-span")
        val east = RegionalLakeFootprintRefiner.refine(listOf(parent),
            OwnedRegionBounds(RegionId(1, 0), 1000.0, 0.0, 2000.0, 1000.0), 4, 4, 250).getValue("lake-span")

        assertEquals(250_000.0, west.authoritativeFloodedAreaM2)
        assertEquals(250_000.0, east.authoritativeFloodedAreaM2)
        assertEquals(500_000.0, west.authoritativeFloodedAreaM2 + east.authoritativeFloodedAreaM2)
    }

    @Test fun `one authoritative flooded cell conserves across a four region corner`() {
        val parent = AuthoritativeLakeParentFraction("lake-corner", 8, .25, 1_000_000.0,
            1000.0, 1000.0, RegionId(0, 0))
        val bounds = listOf(
            OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0),
            OwnedRegionBounds(RegionId(1, 0), 1000.0, 0.0, 2000.0, 1000.0),
            OwnedRegionBounds(RegionId(0, 1), 0.0, 1000.0, 1000.0, 2000.0),
            OwnedRegionBounds(RegionId(1, 1), 1000.0, 1000.0, 2000.0, 2000.0)
        )
        val fragments = bounds.map { region ->
            RegionalLakeFootprintRefiner.refine(listOf(parent), region, 4, 4, 250).getValue("lake-corner")
        }

        assertEquals(listOf(62_500.0, 62_500.0, 62_500.0, 62_500.0),
            fragments.map { it.authoritativeFloodedAreaM2 })
        assertEquals(250_000.0, fragments.sumOf { it.refinedFloodedAreaM2 })
    }

    @Test fun `disconnected fragments retain one logical lake identity`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 2000.0, 1000.0)
        val fragment = RegionalLakeFootprintRefiner.refine(listOf(
            AuthoritativeLakeParentFraction("lake-disconnected", 4, .5, 10_000.0, 250.0, 250.0, RegionId(0, 0)),
            AuthoritativeLakeParentFraction("lake-disconnected", 5, .5, 10_000.0, 1750.0, 750.0, RegionId(0, 0))
        ), bounds, 8, 4, 250).getValue("lake-disconnected")

        assertEquals(2, fragment.connectedComponents)
        assertEquals(10_000.0, fragment.authoritativeFloodedAreaM2)
        assertEquals(setOf(4, 5), fragment.physicalParentCells)
    }

    @Test fun `lakes outside regional bounds do not create empty ghost fragments`() {
        val bounds = OwnedRegionBounds(RegionId(1, 0), 1000.0, 0.0, 2000.0, 1000.0)
        val fragments = RegionalLakeFootprintRefiner.refine(listOf(
            AuthoritativeLakeParentFraction("near", 4, .5, 1_000_000.0, 1000.0, 500.0, RegionId(0, 0)),
            AuthoritativeLakeParentFraction("far", 5, .5, 1_000_000.0, -5000.0, 500.0, RegionId(-5, 0))
        ), bounds, 4, 4, 250)

        assertEquals(setOf("near"), fragments.keys)
        assertEquals(true, fragments.getValue("near").floodedCoverageByL1Cell.isNotEmpty())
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

    @Test fun `independent lake shorelines preserve a narrow dry barrier`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val west = RegionalLakeShorelineRasterizer.rasterize("west", 70.0, setOf(5), bounds, 4, 4, 250.0)
        val east = RegionalLakeShorelineRasterizer.rasterize("east", 71.0, setOf(7), bounds, 4, 4, 250.0)

        assertEquals(1, west.connectedComponents)
        assertEquals(1, east.connectedComponents)
        assertEquals(5, west.wetL1Cells.single())
        assertEquals(7, east.wetL1Cells.single())
        assertEquals(false, west.wetL1Cells.intersect(east.wetL1Cells).isNotEmpty())
    }

    @Test fun `shoreline rasterizer exports canonical closed cell-edge geometry`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val geometry = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0,
            setOf(5, 6, 9, 10), bounds, 4, 4, 250.0)

        assertEquals(250_000.0, geometry.floodedAreaM2)
        assertEquals(250_000.0, geometry.contourPolygonAreaM2)
        assertTrue(geometry.fractionalAreaMatchesContour)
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

    @Test fun `shoreline rasterizer accounts fractional subcell area without rounding it away`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val geometry = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0,
            setOf(5), bounds, 4, 4, 250.0, mapOf(5 to .125))

        assertEquals(7_812.5, geometry.floodedAreaM2)
        assertEquals(.125, geometry.wetSubcellCoverage.getValue(5))
        assertEquals(1, geometry.wetL1Cells.size)
        assertEquals(7_812.5, geometry.contourPolygonAreaM2)
        assertTrue(geometry.fractionalAreaMatchesContour)
        val incorrectFullCellContour = geometry.copy(fractionalCellPolygons = mapOf(5 to listOf(
            RegionalShorelinePoint(250.0, 250.0), RegionalShorelinePoint(500.0, 250.0),
            RegionalShorelinePoint(500.0, 500.0), RegionalShorelinePoint(250.0, 500.0)
        )))
        assertEquals(7_812.5, incorrectFullCellContour.floodedAreaM2)
        assertEquals(62_500.0, incorrectFullCellContour.contourPolygonAreaM2)
        assertFalse(incorrectFullCellContour.fractionalAreaMatchesContour,
            "matching accounting area must fail when exported polygon geometry encloses a full cell")
    }

    @Test fun `wet subcell selection preserves each parent area and prefers footprint interior`() {
        val width = 3
        val refinement = 4
        val fineWidth = width * refinement
        val coverage = (0 until 9).associateWith { if (it == 4) .125 else 1.0 }
        val terrain = DoubleArray(fineWidth * fineWidth)
        val selected = RegionalLakeWetSubcellSelector.selectDeepInterior(
            DeepInteriorGrid(terrain, width, width, refinement), coverage
        )

        assertEquals(130.0, selected.values.sum(), 1e-12)
        assertEquals(2, selected.keys.count { (it / fineWidth / refinement) * width + (it % fineWidth) / refinement == 4 })
        assertTrue(selected.keys.any { (it / fineWidth / refinement) * width + (it % fineWidth) / refinement == 4 })
        assertTrue(selected.values.all { it in 0.0..1.0 })
    }

    @Test fun `wet subcell selection chooses assignments feasible within the shared terrain budget`() {
        val refinement = 4
        val terrain = DoubleArray(refinement * refinement) { cell ->
            val x = cell % refinement
            val y = cell / refinement
            if ((x == 1 && y == 1) || (x == 1 && y == 2)) 20.0 else 0.0
        }
        val selected = RegionalLakeWetSubcellSelector.selectDeepInterior(
            DeepInteriorGrid(terrain, 1, 1, refinement), mapOf(0 to .125),
            DeepInteriorConditioning(
                waterSurfaceElevationM = 10.0,
                hydrologyCorrectionByL1CellM = doubleArrayOf(0.0),
                maximumTerrainModificationM = 5.0
            )
        )
        assertEquals(2.0, selected.values.sum(), 1e-12)
        assertTrue(selected.keys.all { terrain[it] < 10.0 },
            "Select the eight subcells that can be wet within the shared 5 m budget")
    }

    @Test fun `submerged bed reconciliation changes only wet subcells and preserves lake surface`() {
        val bed = RegionalLakeShorelineRasterizer.reconcileSubmergedBed(72.0,
            mapOf(3 to 75.0, 4 to 65.0))

        assertEquals(71.99, bed.getValue(3))
        assertEquals(65.0, bed.getValue(4))
        assertEquals(true, bed.values.all { it < 72.0 })
    }

    @Test fun `bathymetry audit combines conditioning and bed correction in one terrain budget`() {
        val audit = RegionalLakeBathymetryAuditor.auditCell(
            originalElevationM = 200.0,
            conditionedElevationM = 150.0,
            lakeBedCandidateElevationM = 150.0,
            finalLakeBedElevationM = 99.99,
            authoritativeWaterSurfaceM = 100.0
        )

        assertEquals(50.0, audit.hydrologicalCorrectionM)
        assertEquals(50.01, audit.additionalBedCorrectionM, 1e-9)
        assertEquals(100.01, audit.totalEffectiveDisplacementM, 1e-9)
        assertEquals(false, audit.withinTerrainBudget)
    }

    @Test fun `bathymetry audit counts water depth separately from terrain displacement`() {
        val audit = RegionalLakeBathymetryAuditor.auditCell(
            originalElevationM = 70.0,
            conditionedElevationM = 75.0,
            lakeBedCandidateElevationM = 65.0,
            finalLakeBedElevationM = 65.0,
            authoritativeWaterSurfaceM = 72.0
        )

        assertEquals(5.0, audit.totalEffectiveDisplacementM)
        assertEquals(7.0, audit.waterDepthM)
        assertEquals(true, audit.withinTerrainBudget)
    }

    @Test fun `dry footprint reconciliation must clear the water surface within the shared budget`() {
        val raised = RegionalLakeBathymetryAuditor.auditCell(
            originalElevationM = 68.0,
            conditionedElevationM = 63.0,
            lakeBedCandidateElevationM = 68.0,
            finalLakeBedElevationM = 70.01,
            authoritativeWaterSurfaceM = 70.0,
            maximumTerrainDisplacementM = 10.0,
            isWetSubcell = false
        )
        val overBudget = RegionalLakeBathymetryAuditor.auditCell(
            originalElevationM = 68.0,
            conditionedElevationM = 63.0,
            lakeBedCandidateElevationM = 68.0,
            finalLakeBedElevationM = 70.01,
            authoritativeWaterSurfaceM = 70.0,
            maximumTerrainDisplacementM = 6.0,
            isWetSubcell = false
        )

        assertEquals(7.01, raised.totalEffectiveDisplacementM, 1e-9)
        assertEquals(true, raised.withinTerrainBudget)
        assertEquals(false, overBudget.withinTerrainBudget)
        assertEquals(false, raised.isWetSubcell)
    }

    @Test fun `fractional lake footprint stays unqualified when no dry subcell fits the terrain budget`() {
        val surface = 1417.8211669921875
        val conditioned = doubleArrayOf(
            1314.2370961057763, 1317.0, 1319.77, 1322.55,
            1314.90, 1317.68, 1320.45, 1323.23,
            1315.59, 1318.37, 1321.15, 1323.93,
            1316.31, 1319.10, 1321.88, 1324.6674206115588
        )
        val original = doubleArrayOf(
            1263.42, 1266.18, 1268.95, 1271.73,
            1264.08, 1266.85, 1269.63, 1272.41,
            1264.77, 1267.54, 1270.32, 1273.11,
            1265.49, 1268.28, 1271.06, 1273.8461532703122
        )
        val requiredWetCells = 15 // Authoritative fractional area is 15/16 of this L1 parent.
        val hydrologyCorrection = 50.82126734124654
        val availableDryRaise = 100.0 - hydrologyCorrection
        val minimumRequiredDryRaise = surface + 0.01 - conditioned.maxOrNull()!!

        assertEquals(16, conditioned.size)
        assertTrue(minimumRequiredDryRaise > availableDryRaise)
        assertTrue(conditioned.all { surface + 0.01 - it > availableDryRaise })

        val dryCandidate = RegionalLakeBathymetryAuditor.auditCell(
            originalElevationM = original.last(),
            conditionedElevationM = conditioned.last(),
            lakeBedCandidateElevationM = conditioned.last(),
            finalLakeBedElevationM = conditioned.last() + availableDryRaise,
            authoritativeWaterSurfaceM = surface,
            maximumTerrainDisplacementM = 100.0,
            isWetSubcell = false
        )

        assertEquals(15, requiredWetCells)
        assertEquals(100.0, dryCandidate.totalEffectiveDisplacementM, 1e-9)
        assertTrue(dryCandidate.waterDepthM > 0.0)
        assertFalse(dryCandidate.withinTerrainBudget,
            "A 15/16 footprint needs one dry cell, but every candidate remains below water after the full budget")
    }

    @Test fun `terrain threshold flood measures connected geometry independently from allocated fraction`() {
        val terrain = DoubleArray(15) { 80.0 }.also {
            it[5] = 60.0
            it[6] = 65.0
            it[7] = 68.0
            it[14] = 60.0 // A disconnected low pocket is not part of this lake's flooded basin.
        }
        val measured = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
            terrainElevationM = terrain,
            seedCells = setOf(5),
            width = 5,
            height = 3,
            cellSizeM = 10.0,
            waterSurfaceM = 70.0,
            authoritativeFootprintSubcells = setOf(5, 6)
        )

        assertEquals(setOf(5, 6, 7), measured.floodedCells)
        assertEquals(300.0, measured.floodedAreaM2)
        assertEquals(1, measured.seedCellCount)
        assertEquals(1, measured.floodedCellsOutsideAuthoritativeFootprint)
        assertEquals(1, measured.floodedBoundaryCellCount)
        assertEquals(2.000000001, measured.minimumUniformRaiseToDryLeakM, 1e-12)
    }

    @Test fun `shared lake boundary rejects mismatched terrain threshold wet intervals`() {
        val westBounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val eastBounds = OwnedRegionBounds(RegionId(1, 0), 1000.0, 0.0, 2000.0, 1000.0)
        val west = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(5), westBounds, 4, 4, 250.0)
            .copy(terrainFloodMeasurement = RegionalLakeTerrainFloodMeasurement(
                floodedCells = setOf(2 * 16 + 15), floodedAreaM2 = 100.0, shorelineLengthM = 4.0, seedCellCount = 1))
        val east = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(0), eastBounds, 4, 4, 250.0)
            .copy(terrainFloodMeasurement = RegionalLakeTerrainFloodMeasurement(
                floodedCells = setOf(3 * 16), floodedAreaM2 = 100.0, shorelineLengthM = 4.0, seedCellCount = 1))

        val validation = RegionalLakeBoundaryValidator.validate(
            BoundarySide(westBounds, west), BoundarySide(eastBounds, east), SharedEdgeGrid(4, 4, 250.0, refinement = 4))

        assertFalse(validation.valid)
        assertEquals(2, validation.terrainThresholdEdgeSymmetricDifferenceCount)
        assertTrue(validation.issues.any { it.startsWith("INCOMPATIBLE_TERRAIN_THRESHOLD_BOUNDARY_WET_INTERVALS") })
    }

    @Test fun `independent lake outflow comes from measured inputs and expected edge is comparison only`() {
        val evidence = IndependentLakeWaterBalanceEvidence(
            expectedInflowM3PerYear = 100.0,
            measuredLocalTerrestrialInflowM3PerYear = 80.0,
            measuredPhysicalPortInflowM3PerYear = 20.0,
            expectedUpstreamLakeInflowM3PerYear = 0.0,
            measuredUpstreamLakeInflowM3PerYear = 0.0,
            expectedLakePrecipitationM3PerYear = 10.0,
            measuredLakePrecipitationM3PerYear = 10.0,
            expectedLakeLossesM3PerYear = 5.0,
            measuredLakeLossesM3PerYear = 5.0,
            expectedOutflowM3PerYear = 103.0,
            dependencyClosureComplete = true,
            outletDestinationResolved = true,
            outgoingEdgeCount = 1,
            measuredOutletDischargeM3PerYear = 105.0
        )

        val result = IndependentLakeWaterBalanceReconstructor.reconstruct(evidence)

        assertEquals(105.0, result.measuredOutflowM3PerYear)
        assertEquals(2.0, result.outflowDiscrepancyM3PerYear)
        assertEquals("FAIL_MEASURED_OUTFLOW_DISCREPANCY", result.measurementCompleteness)
        assertEquals(false, result.passed)
    }

    @Test fun `measured upstream discharge enters downstream cascade once`() {
        val upstream = IndependentLakeWaterBalanceReconstructor.reconstruct(
            IndependentLakeWaterBalanceEvidence(
                expectedInflowM3PerYear = 80.0,
                measuredLocalTerrestrialInflowM3PerYear = 80.0,
                measuredPhysicalPortInflowM3PerYear = 0.0,
                expectedUpstreamLakeInflowM3PerYear = 0.0,
                measuredUpstreamLakeInflowM3PerYear = 0.0,
                expectedLakePrecipitationM3PerYear = 20.0,
                measuredLakePrecipitationM3PerYear = 20.0,
                expectedLakeLossesM3PerYear = 5.0,
                measuredLakeLossesM3PerYear = 5.0,
                expectedOutflowM3PerYear = 95.0,
                dependencyClosureComplete = true,
                outletDestinationResolved = true,
                outgoingEdgeCount = 1,
                measuredOutletDischargeM3PerYear = 95.0
            )
        )
        val downstream = IndependentLakeWaterBalanceReconstructor.reconstruct(
            IndependentLakeWaterBalanceEvidence(
                expectedInflowM3PerYear = 125.0,
                measuredLocalTerrestrialInflowM3PerYear = 30.0,
                measuredPhysicalPortInflowM3PerYear = 0.0,
                expectedUpstreamLakeInflowM3PerYear = 95.0,
                measuredUpstreamLakeInflowM3PerYear = upstream.measuredOutflowM3PerYear,
                expectedLakePrecipitationM3PerYear = 10.0,
                measuredLakePrecipitationM3PerYear = 10.0,
                expectedLakeLossesM3PerYear = 5.0,
                measuredLakeLossesM3PerYear = 5.0,
                expectedOutflowM3PerYear = 130.0,
                dependencyClosureComplete = upstream.passed,
                outletDestinationResolved = true,
                outgoingEdgeCount = 1,
                measuredOutletDischargeM3PerYear = 130.0
            )
        )

        assertEquals(95.0, upstream.measuredOutflowM3PerYear)
        assertEquals(95.0, downstream.measuredInflowM3PerYear!! - 30.0)
        assertEquals(130.0, downstream.measuredOutflowM3PerYear)
        assertEquals(true, downstream.passed)
    }

    @Test fun `lake with unmeasured upstream contribution cannot publish measured outflow`() {
        val result = IndependentLakeWaterBalanceReconstructor.reconstruct(
            IndependentLakeWaterBalanceEvidence(
                expectedInflowM3PerYear = 100.0,
                measuredLocalTerrestrialInflowM3PerYear = 80.0,
                measuredPhysicalPortInflowM3PerYear = 0.0,
                expectedUpstreamLakeInflowM3PerYear = 20.0,
                measuredUpstreamLakeInflowM3PerYear = null,
                expectedLakePrecipitationM3PerYear = 0.0,
                measuredLakePrecipitationM3PerYear = 0.0,
                expectedLakeLossesM3PerYear = 0.0,
                measuredLakeLossesM3PerYear = 0.0,
                expectedOutflowM3PerYear = 100.0,
                dependencyClosureComplete = false,
                outletDestinationResolved = true,
                outgoingEdgeCount = 1
            )
        )

        assertEquals(null, result.measuredOutflowM3PerYear)
        assertEquals("INCOMPLETE_MEASUREMENT_SCOPE", result.measurementCompleteness)
    }

    @Test fun `conservation reconstruction without measured outlet route is unqualified`() {
        val evidence = IndependentLakeWaterBalanceEvidence(
            expectedInflowM3PerYear = 80.0,
            measuredLocalTerrestrialInflowM3PerYear = 80.0,
            measuredPhysicalPortInflowM3PerYear = 0.0,
            expectedUpstreamLakeInflowM3PerYear = 0.0,
            measuredUpstreamLakeInflowM3PerYear = 0.0,
            expectedLakePrecipitationM3PerYear = 10.0,
            measuredLakePrecipitationM3PerYear = 10.0,
            expectedLakeLossesM3PerYear = 5.0,
            measuredLakeLossesM3PerYear = 5.0,
            expectedOutflowM3PerYear = 85.0,
            dependencyClosureComplete = true,
            outletDestinationResolved = true,
            outgoingEdgeCount = 1
        )
        val result = IndependentLakeWaterBalanceReconstructor.reconstruct(evidence)
        assertFalse(result.passed)
        assertEquals("UNQUALIFIED_ACTUAL_OUTLET_DISCHARGE_MISSING", result.measurementCompleteness)
        assertEquals(null, result.measuredOutflowM3PerYear)
    }

    @Test fun `regional state fingerprint includes coverage bed and physical source terms`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0)
        val drainage = RegionalDrainageResult("PASS", intArrayOf(-1), doubleArrayOf(10.0),
            doubleArrayOf(2.0), setOf(0), emptySet(), 0.0, doubleArrayOf(0.0), 0.0)
        val geometry = RegionalLakeShorelineGeometry("lake-a", 20.0, setOf(0), mapOf(0 to .5),
            emptyList(), 31_250.0, 0.0, 1, 0, submergedBedElevationM = mapOf(0 to 5.0),
            fractionalCellPolygons = mapOf(0 to listOf(RegionalShorelinePoint(0.0, 0.0),
                RegionalShorelinePoint(125.0, 0.0), RegionalShorelinePoint(125.0, 250.0),
                RegionalShorelinePoint(0.0, 250.0))))
        val baseline = RegionalTerrainResult("PASS", bounds.id, bounds, 250, 1, 1,
            doubleArrayOf(10.0), doubleArrayOf(10.0), doubleArrayOf(10.0), doubleArrayOf(4.0),
            doubleArrayOf(1.0), doubleArrayOf(3.0), drainage, 0, 0.0, "graph",
            lakeShorelines = mapOf("lake-a" to geometry))
        val baselineHash = TerrainHierarchyPhase3A2bReplay.hashResult(baseline)
        val baselineFingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(baseline, 42L,
            com.dungeonMaster.generation.HydrologyConfig(), RegionalTerrainConfig())

        val coverageChanged = baseline.copy(lakeShorelines = mapOf("lake-a" to
            geometry.copy(wetSubcellCoverage = mapOf(0 to .75))))
        val bedChanged = baseline.copy(lakeShorelines = mapOf("lake-a" to
            geometry.copy(submergedBedElevationM = mapOf(0 to 4.5))))
        val sourceChanged = baseline.copy(localNetRunoffM3PerYear = doubleArrayOf(2.5))
        val coverageFingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(coverageChanged, 42L,
            com.dungeonMaster.generation.HydrologyConfig(), RegionalTerrainConfig())
        val bedFingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(bedChanged, 42L,
            com.dungeonMaster.generation.HydrologyConfig(), RegionalTerrainConfig())
        val sourceFingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(sourceChanged, 42L,
            com.dungeonMaster.generation.HydrologyConfig(), RegionalTerrainConfig())
        assertNotEquals(baselineHash, TerrainHierarchyPhase3A2bReplay.hashResult(coverageChanged))
        assertNotEquals(baselineHash, TerrainHierarchyPhase3A2bReplay.hashResult(bedChanged))
        assertNotEquals(baselineHash, TerrainHierarchyPhase3A2bReplay.hashResult(sourceChanged))
        assertNotEquals(baselineFingerprint.sha256, coverageFingerprint.sha256)
        assertNotEquals(baselineFingerprint.components["lake_geometry_and_bathymetry"],
            coverageFingerprint.components["lake_geometry_and_bathymetry"])
        assertNotEquals(baselineFingerprint.components["lake_geometry_and_bathymetry"],
            bedFingerprint.components["lake_geometry_and_bathymetry"])
        assertNotEquals(baselineFingerprint.components["terrain_and_sources"],
            sourceFingerprint.components["terrain_and_sources"])
        assertEquals(baselineFingerprint.components.keys, coverageFingerprint.components.keys)
        val changedRunConfig = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(baseline, 43L,
            com.dungeonMaster.generation.HydrologyConfig(minimumLakeDepthMeters = .75f), RegionalTerrainConfig())
        assertNotEquals(baselineFingerprint.sha256, changedRunConfig.sha256)
        assertNotEquals(baselineFingerprint.components["run_identity"], changedRunConfig.components["run_identity"])
    }

    @Test fun `graph identity streams records and is independent of input ordering`() {
        val nodes = (0 until 20_000).map { EffectiveHydrologyNode("node:$it", "CELL") }
        val edges = (0 until 20_000).map { index ->
            EffectiveFlowEdge("edge:$index", "node:$index", "node:${index + 1}", index.toDouble(),
                "D8", provenance = "fixture")
        }
        val sources = (0 until 20_000).map { index ->
            HydrologicalSource("source:$index", "node:$index", index.toDouble(), "PRECIPITATION", index)
        }
        val forward = EffectiveHydrologyGraphV1(nodes, edges, sources, emptyList(), emptySet())
        val reversed = forward.copy(nodes = nodes.reversed(), edges = edges.reversed(), sources = sources.reversed())
        assertEquals(RegionalTerrainGenerator.graphIdentity(forward), RegionalTerrainGenerator.graphIdentity(reversed))
        assertNotEquals(RegionalTerrainGenerator.graphIdentity(forward),
            RegionalTerrainGenerator.graphIdentity(forward.copy(edges = edges.dropLast(1) + edges.last().copy(annualVolumeM3 = -1.0))))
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

    @Test fun `authoritative spillway may cross a regional boundary as one typed physical edge`() {
        val graph = RegionalLakeGraph(setOf("lake-node:4", "port:4:east"), listOf(
            RegionalLakeGraphEdge("lake4-spillway-east", "lake-node:4", "port:4:east",
                RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 837_915_266.4489746)
        ))

        val validation = RegionalLakeGraphValidator.validate(graph,
            authoritativeOutletByLake = mapOf("4" to "port:4:east"))
        assertEquals(true, validation.valid, validation.issues.toString())
    }

    @Test fun `two lake cascade conserves multiple tributaries through the authoritative outlet`() {
        val graph = RegionalLakeGraph(setOf("cell:r1", "cell:r2", "lake-node:a", "lake-node:b", "cell:outlet"), listOf(
            RegionalLakeGraphEdge("r1-a", "cell:r1", "lake-node:a", RegionalLakeEdgeKind.SHORELINE_INFLOW, 5.0),
            RegionalLakeGraphEdge("r2-a", "cell:r2", "lake-node:a", RegionalLakeEdgeKind.SHORELINE_INFLOW, 7.0),
            RegionalLakeGraphEdge("a-b", "lake-node:a", "lake-node:b", RegionalLakeEdgeKind.LAKE_CASCADE, 12.0),
            RegionalLakeGraphEdge("b-out", "lake-node:b", "cell:outlet", RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 12.0)
        ))

        val validation = RegionalLakeGraphValidator.validate(graph,
            authoritativeOutletByLake = mapOf("a" to "lake-node:b", "b" to "cell:outlet"),
            authoritativeLakeByInflowSource = mapOf("cell:r1" to "a", "cell:r2" to "a"))

        assertEquals(true, validation.valid, validation.issues.toString())
        assertEquals(12.0, graph.edges.filter { it.toNode == "lake-node:a" }.sumOf { it.annualVolumeM3PerYear })
        assertEquals(12.0, graph.edges.single { it.id == "a-b" }.annualVolumeM3PerYear)
        assertEquals(12.0, graph.edges.single { it.id == "b-out" }.annualVolumeM3PerYear)
    }

    @Test fun `imported regional transit reaches the authoritative lake through typed shoreline inflow`() {
        val graph = RegionalLakeGraph(
            setOf("port:west", "cell:receiver", "lake-node:17", "port:east"),
            listOf(
                RegionalLakeGraphEdge("transit-in", "port:west", "cell:receiver",
                    RegionalLakeEdgeKind.PHYSICAL_PORT, 23.0),
                RegionalLakeGraphEdge("shoreline-entry", "cell:receiver", "lake-node:17",
                    RegionalLakeEdgeKind.SHORELINE_INFLOW, 23.0),
                RegionalLakeGraphEdge("authoritative-spillway", "lake-node:17", "port:east",
                    RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 23.0)
            )
        )

        val validation = RegionalLakeGraphValidator.validate(
            graph,
            authoritativeOutletByLake = mapOf("17" to "port:east"),
            authoritativeLakeByInflowSource = mapOf("cell:receiver" to "17")
        )

        assertEquals(true, validation.valid, validation.issues.toString())
        assertEquals(23.0, graph.edges.single { it.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW }.annualVolumeM3PerYear)
    }

    @Test fun `cascade source spillway excludes same terminal shoreline inflow from discharge measurement`() {
        val localShorelineInflow = 155_088_908.47
        val reconstructedCascade = 9_362_051_532.18

        assertEquals(reconstructedCascade,
            LakeCascadePortFlowResolver.measuredOutflow(localShorelineInflow, reconstructedCascade,
                sourceLakeTerminalAtCrossing = true), .01)
        assertEquals(reconstructedCascade + 10_000.0,
            LakeCascadePortFlowResolver.measuredOutflow(10_000.0, reconstructedCascade,
                sourceLakeTerminalAtCrossing = false), .01)
    }

    @Test fun `lake footprint and shoreline output do not depend on parent input order`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 2000.0, 1000.0)
        val parents = listOf(
            AuthoritativeLakeParentFraction("stable", 4, .375, 250_000.0, 500.0, 500.0, RegionId(0, 0)),
            AuthoritativeLakeParentFraction("stable", 5, .625, 250_000.0, 1500.0, 500.0, RegionId(0, 0))
        )
        fun output(input: List<AuthoritativeLakeParentFraction>) = RegionalLakeFootprintRefiner
            .refine(input, bounds, 8, 4, 250).getValue("stable")
        val forward = output(parents)
        val reverse = output(parents.reversed())

        assertEquals(forward, reverse)
    }

    @Test fun `neighboring shoreline geometry stitches edge masks and rejects incompatible lake identity`() {
        val westBounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1000.0, 1000.0)
        val eastBounds = OwnedRegionBounds(RegionId(1, 0), 1000.0, 0.0, 2000.0, 1000.0)
        val west = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(7), westBounds, 4, 4, 250.0)
        val eastAligned = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(4), eastBounds, 4, 4, 250.0)
        val eastCracked = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(8), eastBounds, 4, 4, 250.0)
        val wrongIdentity = RegionalLakeShorelineRasterizer.rasterize("lake-5", 72.0, setOf(4), eastBounds, 4, 4, 250.0)

        val aligned = RegionalLakeBoundaryValidator.validate(
            BoundarySide(westBounds, west), BoundarySide(eastBounds, eastAligned), SharedEdgeGrid(4, 4, 250.0))
        assertEquals(true, aligned.valid, aligned.issues.toString())
        assertEquals(1, aligned.sharedEdgeWetCellOverlapCount)
        assertEquals(0, aligned.sharedEdgeWetCellSymmetricDifferenceCount)
        val edgeMaskDifference = RegionalLakeBoundaryValidator.validate(
            BoundarySide(westBounds, west), BoundarySide(eastBounds, eastCracked), SharedEdgeGrid(4, 4, 250.0))
        assertEquals(false, edgeMaskDifference.valid, edgeMaskDifference.issues.toString())
        assertEquals(2, edgeMaskDifference.sharedEdgeWetCellSymmetricDifferenceCount)
        assertEquals(true, edgeMaskDifference.issues.any { it.startsWith("INCOMPATIBLE_GEOMETRIC_BOUNDARY_WET_INTERVALS_M:") })
        val westFraction = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(7),
            westBounds, 4, 4, 250.0, mapOf(7 to .5))
        val eastFraction = RegionalLakeShorelineRasterizer.rasterize("lake-4", 72.0, setOf(4),
            eastBounds, 4, 4, 250.0, mapOf(4 to .25))
        val fractionalMismatch = RegionalLakeBoundaryValidator.validate(
            BoundarySide(westBounds, westFraction), BoundarySide(eastBounds, eastFraction), SharedEdgeGrid(4, 4, 250.0))
        assertEquals(false, fractionalMismatch.valid)
        assertEquals(62.5, fractionalMismatch.sharedEdgeWetSymmetricDifferenceLengthM)
        val incompatible = RegionalLakeBoundaryValidator.validate(
            BoundarySide(westBounds, west), BoundarySide(eastBounds, wrongIdentity), SharedEdgeGrid(4, 4, 250.0))
        assertEquals(false, incompatible.valid)
        assertEquals(true, incompatible.issues.any { it.startsWith("INCOMPATIBLE_LAKE_ID:") })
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

    @Test fun `authoritative terminal lake remains valid without an outlet`() {
        val graph = RegionalLakeGraph(setOf("cell:river", "lake-node:end"), listOf(
            RegionalLakeGraphEdge("in", "cell:river", "lake-node:end", RegionalLakeEdgeKind.SHORELINE_INFLOW, 8.0)
        ))
        val validation = RegionalLakeGraphValidator.validate(graph,
            authoritativeOutletByLake = mapOf("end" to null),
            authoritativeLakeByInflowSource = mapOf("cell:river" to "end"))

        assertEquals(true, validation.valid, validation.issues.toString())
    }

    @Test fun `spillway profile must descend from the authoritative lake surface`() {
        assertEquals(true, LakeSpillwayProfileValidator.validate(72.0, listOf(72.0, 70.0, 64.0)).valid)
        val invalid = LakeSpillwayProfileValidator.validate(72.0, listOf(72.0, 70.0, 71.0))
        assertEquals(false, invalid.valid)
        assertEquals(true, invalid.issues.any { it.startsWith("INVALID_DOWNSTREAM_SPILLWAY_ELEVATION:") })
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

    @Test fun `regional lake fragments reject duplicate physical ownership and flooded fractions`() {
        val west = regionalFragment("lake-17", 143.25, 10, RegionId(0, 0))
        val east = regionalFragment("lake-17", 143.25, 10, RegionId(1, 0))
        val validation = RegionalLakeFragmentValidator.validate(listOf(west, east))

        assertEquals(false, validation.valid)
        assertEquals(true, validation.issues.any { it.startsWith("DUPLICATED_LAKE_PHYSICAL_OWNERSHIP:") })
        assertEquals(true, validation.issues.any { it.startsWith("DUPLICATED_FLOODED_FRACTION:") })
    }

    @Test fun `regional lake contract rejects duplicated accounting and physical crossing IDs`() {
        val region = RegionId(0, 0)
        val accounting = LakeAccountingTransfer("lake-in:17:west-east", "lake-17", region,
            RegionId(1, 0), 5.0)
        val crossing = PhysicalBoundaryTransfer("raster:9:10", 9, 10, RegionId(-1, 0), region,
            5.0, 0.0, 0.0)
        val base = regionalFragment("lake-17", 143.25, 10, region)

        assertThrows(IllegalArgumentException::class.java) {
            base.copy(lakeAccountingTransfers = listOf(accounting, accounting))
        }
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(physicalInflowCrossings = listOf(crossing, crossing))
        }
        assertThrows(IllegalArgumentException::class.java) {
            base.copy(lakeAccountingTransfers = listOf(accounting), physicalInflowCrossings = listOf(
                crossing.copy(id = accounting.id)
            ))
        }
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
