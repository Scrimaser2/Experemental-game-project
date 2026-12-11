package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalLakeShorelineQualificationEvidence
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RegionalLakeShorelineQualificationEvidenceTest {
    @Test
    fun `authoritative geometry bound accepts equality and rejects only a discrepancy beyond it`() {
        val fixture = fixture()
        val base = qualify(fixture)
        assertNull(base.failure, "rasterizer and independent flood agree with authoritative fractional area")
        assertTrue(base.fractionalFootprintsValid)

        val bound = fixture.shoreline.rasterizationAreaErrorBoundM2
        val within = fixture.shoreline.copy(floodedAreaM2 = fixture.area + bound * .5)
        assertNull(qualify(fixture.copy(shoreline = within)).failure)

        val reachesBound = fixture.shoreline.copy(floodedAreaM2 = fixture.area + bound)
        assertNull(qualify(fixture.copy(shoreline = reachesBound)).failure,
            "the existing comparison is strict and includes the configured 1e-9 numerical allowance")

        val beyondBound = fixture.shoreline.copy(floodedAreaM2 = fixture.area + bound + 1e-6)
        val geometricFailure = qualify(fixture.copy(shoreline = beyondBound)).failure
        assertTrue(geometricFailure!!.startsWith("lake lake shoreline area discrepancy "))
        assertTrue(geometricFailure.contains("fixed ${fixture.shoreline.rasterizationAreaErrorBoundM2} m² rasterization bound"))
    }

    @Test
    fun `independent terrain flood is measured separately from selected shoreline geometry`() {
        val fixture = fixture()
        val originalMeasurement = fixture.shoreline.terrainFloodMeasurement!!
        assertEquals(fixture.area, originalMeasurement.floodedAreaM2)
        assertEquals(fixture.shoreline.floodedAreaM2, fixture.footprint.authoritativeFloodedAreaM2)
        assertNull(qualify(fixture).failure)

        val terrainFlood = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
            DoubleArray(100 * 100) { 10.0 }, setOf(5), 100, 100, 62.5, 20.0,
            authoritativeFootprintSubcells = setOf(5)
        )
        assertTrue(terrainFlood.floodedAreaM2 > fixture.area)
        assertTrue(terrainFlood.floodedCellsOutsideAuthoritativeFootprint > 0)
        val geometryStillMatches = fixture.shoreline.copy(terrainFloodMeasurement = terrainFlood)
        assertEquals(fixture.area, geometryStillMatches.floodedAreaM2)
        val independentFailure = qualify(fixture.copy(shoreline = geometryStillMatches)).failure
        assertTrue(independentFailure!!.startsWith(
            "lake lake independent terrain-threshold flooded area discrepancy "
        ))
        assertTrue(independentFailure.contains("exceeds geometric bound"))

        val selectedGeometryAlsoFails = fixture.shoreline.copy(
            floodedAreaM2 = fixture.area + fixture.shoreline.rasterizationAreaErrorBoundM2 + 1e-6,
            terrainFloodMeasurement = terrainFlood
        )
        val firstFailure = qualify(fixture.copy(shoreline = selectedGeometryAlsoFails)).failure
        assertTrue(firstFailure!!.startsWith("lake lake shoreline area discrepancy "),
            "geometric area diagnostics retain precedence over independent terrain flooding")
    }

    @Test
    fun `ordered qualification preserves first failure across surface shape area and audit checks`() {
        val fixture = fixture()

        assertEquals("lake lake has no generated shoreline fragment",
            evaluate(fixture, shorelines = emptyMap(), surface = emptyMap()).failure)

        val withoutMeasurement = fixture.shoreline.copy(terrainFloodMeasurement = null)
        assertEquals("lake lake has no independent terrain-threshold flood measurement",
            qualify(fixture.copy(shoreline = withoutMeasurement), surface = emptyMap()).failure,
            "missing measurement precedes surface validation")

        assertEquals("lake lake shoreline does not use its authoritative water surface",
            qualify(fixture, surface = emptyMap()).failure)
        assertEquals("lake lake shoreline does not use its authoritative water surface",
            qualify(fixture.copy(shoreline = fixture.shoreline.copy(waterSurfaceElevationM = 21.0))).failure)
        assertEquals("lake lake wet terrain exceeds its authoritative water surface by 1.0 m",
            qualify(fixture.copy(shoreline = fixture.shoreline.copy(maximumWetTerrainM = 21.0))).failure)

        val emptyShape = fixture.shoreline.copy(
            candidateSubcellCount = 0, wetL1Cells = emptySet(), shorelineLengthM = 0.0, shorelineSegments = emptyList()
        )
        assertEquals("lake lake shoreline footprint or contour is empty",
            qualify(fixture.copy(shoreline = emptyShape)).failure)

        val nonfiniteSegment = fixture.shoreline.copy(
            shorelineSegments = listOf(RegionalShorelineSegment(Double.NaN, 0.0, 1.0, 1.0))
        )
        assertEquals("lake lake shoreline segment lies outside its regional bounds",
            qualify(fixture.copy(shoreline = nonfiniteSegment)).failure)
        val outsideSegment = fixture.shoreline.copy(
            shorelineSegments = listOf(RegionalShorelineSegment(251.0, 0.0, 250.0, 1.0))
        )
        assertEquals("lake lake shoreline segment lies outside its regional bounds",
            qualify(fixture.copy(shoreline = outsideSegment)).failure)

        val invalidAudit = RegionalLakeBathymetryCellAudit(
            10.0, 20.0, 30.0, 40.0, 50.0, 10.0, 10.0, 20.0, 10.0, true, false
        )
        val badBathymetry = fixture.shoreline.copy(bathymetryAuditBySubcell = mapOf(5 to invalidAudit))
        val bathymetryFailure = qualify(fixture.copy(shoreline = badBathymetry)).failure
        assertEquals(
            "lake lake has 1 wet / 0 dry subcells over the combined 100.0 m terrain budget or on the wrong side of the water surface; " +
                "maximum displacement=20.0 m",
            bathymetryFailure
        )
    }

    private fun fixture(): Fixture {
        val region = RegionId(0, 0)
        val bounds = OwnedRegionBounds(region, 0.0, 0.0, 250.0, 250.0)
        val footprint = RegionalLakeFootprintRefiner.refine(
            listOf(AuthoritativeLakeParentFraction("lake", 0, .25, 15_625.0, 125.0, 125.0, region)),
            bounds, 1, 1, 250
        ).getValue("lake")
        val area = footprint.authoritativeFloodedAreaM2
        val fineTerrain = DoubleArray(16) { 30.0 }.also { it[5] = 10.0 }
        val rasterized = RegionalLakeShorelineRasterizer.rasterize(
            "lake", 20.0, setOf(5), bounds, 4, 4, 62.5, mapOf(5 to 1.0)
        )
        val flood = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
            fineTerrain, setOf(5), 4, 4, 62.5, 20.0, setOf(5)
        )
        val shoreline = rasterized.copy(
            candidateSubcellCount = 1,
            minimumCandidateTerrainM = 10.0,
            maximumCandidateTerrainM = 30.0,
            maximumWetTerrainM = 10.0,
            terrainFloodMeasurement = flood
        )
        assertEquals(area, shoreline.floodedAreaM2, 1e-9)
        assertEquals(area, flood.floodedAreaM2, 1e-9)
        return Fixture(bounds, footprint, area, shoreline)
    }

    private fun qualify(
        fixture: Fixture,
        shoreline: RegionalLakeShorelineGeometry = fixture.shoreline,
        surface: Map<String, Double> = mapOf("lake" to 20.0)
    ) = evaluate(fixture, mapOf("lake" to shoreline), surface)

    private fun evaluate(
        fixture: Fixture,
        shorelines: Map<String, RegionalLakeShorelineGeometry>,
        surface: Map<String, Double>
    ) = RegionalLakeShorelineQualificationEvidence().evaluate(
        mapOf("lake" to fixture.footprint), shorelines, surface, fixture.bounds, 250, 100.0
    )

    private data class Fixture(
        val bounds: OwnedRegionBounds,
        val footprint: RegionalLakeFootprintFragment,
        val area: Double,
        val shoreline: RegionalLakeShorelineGeometry
    )
}
