package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RegionalLakeBathymetryReconciliationTest {
    @Test
    fun `wet audit treats negative hydrology movement by magnitude and accepts exact shared budget exhaustion`() {
        val footprint = footprint()
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0)
        val exactBudgetGeometry = wetGeometry(bounds, surface = 200.0, bed = 199.99, bedCorrection = 0.0)
        val exactBudget = reconcile(
            footprint, exactBudgetGeometry, original = 0.0, conditioned = 50.0,
            sampledFineTerrain = DoubleArray(16) { 199.99 }
        ).getValue("lake").bathymetryAuditBySubcell.getValue(5)

        assertEquals(50.0, exactBudget.hydrologicalCorrectionM)
        assertEquals(50.0, exactBudget.additionalBedCorrectionM, 1e-9)
        assertEquals(100.0, exactBudget.totalEffectiveDisplacementM, 1e-9)
        assertEquals(.01, exactBudget.waterDepthM, 1e-9)
        assertTrue(exactBudget.isWetSubcell)
        assertTrue(exactBudget.withinTerrainBudget)

        val negativeCorrectionGeometry = wetGeometry(bounds, surface = 100.0, bed = 90.0, bedCorrection = 0.0)
        val negative = reconcile(
            footprint, negativeCorrectionGeometry, original = 50.0, conditioned = 0.0,
            sampledFineTerrain = DoubleArray(16) { 90.0 }
        ).getValue("lake").bathymetryAuditBySubcell.getValue(5)

        assertEquals(50.0, negative.hydrologicalCorrectionM)
        assertEquals(0.0, negative.additionalBedCorrectionM)
        assertEquals(50.0, negative.totalEffectiveDisplacementM)
        assertTrue(negative.withinTerrainBudget)
        assertTrue(negative.waterDepthM > 0.0)
    }

    @Test
    fun `dry terrain uses remaining combined budget and reports unresolved wet-side cells`() {
        val footprint = footprint()
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0)
        val noWetCells = RegionalLakeShorelineRasterizer.rasterize(
            "lake", 150.0, emptySet(), bounds, 4, 4, 62.5
        )
        val result = reconcile(
            footprint, noWetCells, original = 0.0, conditioned = 80.0,
            sampledFineTerrain = DoubleArray(16) { 10.0 }
        ).getValue("lake")

        assertEquals(16, result.terrainReconciliationCorrectionBySubcellM.size)
        assertTrue(result.terrainReconciliationCorrectionBySubcellM.values.all { it == 20.0 })
        assertEquals(16, result.bathymetryAuditBySubcell.size)
        assertTrue(result.bathymetryAuditBySubcell.values.all { audit ->
            !audit.isWetSubcell && audit.hydrologicalCorrectionM == 80.0 &&
                audit.additionalBedCorrectionM == 20.0 && audit.totalEffectiveDisplacementM == 100.0 &&
                audit.finalLakeBedElevationM < audit.authoritativeWaterSurfaceM && !audit.withinTerrainBudget
        }, "the correction exhausts the 100 m shared budget while leaving dry cells below the surface")
    }

    @Test
    fun `dry reconciliation retains exact near zero skip threshold`() {
        val footprint = footprint()
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0)
        val dry = RegionalLakeShorelineRasterizer.rasterize("lake", 20.0, emptySet(), bounds, 4, 4, 62.5)
        val exactThreshold = reconcile(
            footprint, dry, original = 0.0, conditioned = 1e-12,
            sampledFineTerrain = DoubleArray(16) { 30.0 }
        ).getValue("lake")
        assertTrue(exactThreshold.terrainReconciliationCorrectionBySubcellM.isEmpty())
        assertTrue(exactThreshold.bathymetryAuditBySubcell.isEmpty())

        val aboveThreshold = Math.nextUp(1e-12)
        val measured = reconcile(
            footprint, dry, original = 0.0, conditioned = aboveThreshold,
            sampledFineTerrain = DoubleArray(16) { 30.0 }
        ).getValue("lake")
        assertEquals(16, measured.bathymetryAuditBySubcell.size)
        assertEquals(16, measured.terrainReconciliationCorrectionBySubcellM.size)
        assertTrue(measured.bathymetryAuditBySubcell.values.all { it.withinTerrainBudget && !it.isWetSubcell })
    }

    private fun footprint(): RegionalLakeFootprintFragment {
        val region = RegionId(0, 0)
        return RegionalLakeFootprintRefiner.refine(
            listOf(AuthoritativeLakeParentFraction("lake", 0, 1.0, 62_500.0, 125.0, 125.0, region)),
            OwnedRegionBounds(region, 0.0, 0.0, 250.0, 250.0), 1, 1, 250
        ).getValue("lake")
    }

    private fun wetGeometry(
        bounds: OwnedRegionBounds,
        surface: Double,
        bed: Double,
        bedCorrection: Double
    ) = RegionalLakeShorelineRasterizer.rasterize(
        "lake", surface, setOf(5), bounds, 4, 4, 62.5, mapOf(5 to 1.0)
    ).copy(
        submergedBedElevationM = mapOf(5 to bed),
        bedCorrectionBySubcellM = mapOf(5 to bedCorrection)
    )

    private fun reconcile(
        footprint: RegionalLakeFootprintFragment,
        geometry: RegionalLakeShorelineGeometry,
        original: Double,
        conditioned: Double,
        sampledFineTerrain: DoubleArray
    ) = RegionalLakeBathymetryReconciliation().reconcile(
        RegionalLakeBathymetryInput(
            shorelines = mapOf("lake" to geometry),
            footprints = mapOf("lake" to footprint),
            width = 1,
            fineHeight = 4,
            fineCellSizeM = 62.5,
            originalElevationM = doubleArrayOf(original),
            conditionedElevationM = doubleArrayOf(conditioned),
            sampledFineTerrainM = sampledFineTerrain,
            maximumTerrainDisplacementM = 100.0
        )
    )
}
