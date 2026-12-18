package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeContract
import com.dungeonMaster.geography.RegionalLakeShorelineGeometry
import com.dungeonMaster.geography.RegionalLakeShorelineRasterizer
import com.dungeonMaster.geography.RegionalTerrainResult

internal data class ShorelineValidation(
    val areaDelta: Double?,
    val relativeAreaDelta: Double?,
    val contourAreaDelta: Double?,
    val contourGeometryAreaValid: Boolean,
    val terrainMeasurement: com.dungeonMaster.geography.RegionalLakeTerrainFloodMeasurement?,
    val terrainAreaDelta: Double?,
    val terrainAreaBound: Double?,
    val terrainGeometryValid: Boolean,
    val shorelineValid: Boolean
)

/** Shoreline validation, subcell layers and terrain-threshold segment exports. */
internal class ReplayLakeSubcellExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val artifacts: ReplayArtifacts
) {
    fun exportLakeGeometry(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        footprint: com.dungeonMaster.geography.RegionalLakeFootprintFragment
    ) {
        artifacts.lakeFootprintRows += listOf(seedContext.seed, transferId, region, lakeId,
            footprint.authoritativeFloodedAreaM2, footprint.refinedFloodedAreaM2,
            footprint.absoluteAreaDiscrepancyM2, footprint.relativeAreaDiscrepancy,
            footprint.connectedComponents, footprint.fractionalShorelineCellCount,
            footprint.regionBoundaryIntersectionCount, footprint.geometryValid)
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        val shoreline = result.lakeShorelines[lakeId]
        val validation = shorelineValidation(result, lakeId, lake, footprint, shoreline)
        val status = shorelineStatus(result, lake, shoreline, validation)
        artifacts.shorelineRows += (listOf(seedContext.seed, transferId, region, lakeId, shoreline != null,
            result.lakeShorelines.keys.sorted().joinToString("|"), footprint.authoritativeFloodedAreaM2) +
            shorelineAreaFields(shoreline, validation) + shorelineGeometryFields(shoreline, footprint) +
            listOf(status) + terrainMeasurementFields(validation))
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (status != "PASS_WITH_RASTERIZATION_TOLERANCE") {
            exportShorelineFailure(region, lakeId, status, footprint, validation)
        }
        shoreline?.shorelineSegments.orEmpty().forEach { segment ->
            artifacts.shorelineSegmentRows += listOf(seedContext.seed, transferId, region, lakeId,
                segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
        exportWetSubcells(region, result, lakeId, shoreline)
        exportFractionalPolygons(region, lakeId, shoreline)
        exportReconciliation(region, lakeId, shoreline)
        exportTerrainSegments(region, result, lakeId, shoreline)
    }

    private data class TerrainAreaTerms(val areaDelta: Double?, val areaBound: Double?, val geometryValid: Boolean)

    private fun shorelineValidation(
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        footprint: com.dungeonMaster.geography.RegionalLakeFootprintFragment,
        shoreline: RegionalLakeShorelineGeometry?
    ): ShorelineValidation {
        val areaDelta = shoreline?.floodedAreaM2?.let { kotlin.math.abs(it - footprint.authoritativeFloodedAreaM2) }
        val relativeAreaDelta = areaDelta?.div(footprint.authoritativeFloodedAreaM2.coerceAtLeast(1.0))
        val contourAreaDelta = shoreline?.let { kotlin.math.abs(it.contourPolygonAreaM2 - it.floodedAreaM2) }
        val contourGeometryAreaValid = shoreline?.fractionalAreaMatchesContour == true
        val terrainMeasurement = shoreline?.terrainFloodMeasurement
        val terrain = terrainAreaTerms(result, footprint, terrainMeasurement)
        val shorelineValid = shoreline != null && baselineShorelineValid(shoreline, lakeId, lake) &&
            segmentsWithinBounds(shoreline, result) && areaToleranceValid(shoreline, areaDelta,
            contourGeometryAreaValid, terrain.geometryValid) &&
            shoreline.bathymetryAuditBySubcell.values.all { it.withinTerrainBudget }
        return ShorelineValidation(areaDelta, relativeAreaDelta, contourAreaDelta, contourGeometryAreaValid,
            terrainMeasurement, terrain.areaDelta, terrain.areaBound, terrain.geometryValid, shorelineValid)
    }

    private fun terrainAreaTerms(
        result: RegionalTerrainResult,
        footprint: com.dungeonMaster.geography.RegionalLakeFootprintFragment,
        terrainMeasurement: com.dungeonMaster.geography.RegionalLakeTerrainFloodMeasurement?
    ): TerrainAreaTerms {
        val delta = terrainMeasurement?.let { kotlin.math.abs(it.floodedAreaM2 - footprint.authoritativeFloodedAreaM2) }
        val bound = terrainMeasurement?.let {
            RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(it.shorelineLengthM, result.cellSizeM / 4.0)
        }
        val valid = delta != null && bound != null &&
            terrainMeasurement?.seedCellCount?.let { it > 0 } == true && delta <= bound + 1e-9
        return TerrainAreaTerms(delta, bound, valid)
    }

    private fun baselineShorelineValid(
        shoreline: RegionalLakeShorelineGeometry,
        lakeId: String,
        lake: RegionalLakeContract
    ): Boolean = shoreline.lakeId == lakeId &&
        kotlin.math.abs(shoreline.waterSurfaceElevationM - lake.authoritativeSurfaceElevationM) <= 1e-9 &&
        shoreline.candidateSubcellCount > 0 && shoreline.wetL1Cells.isNotEmpty() &&
        shoreline.connectedComponents > 0 && shoreline.shorelineLengthM > 0.0 &&
        shoreline.maximumWetTerrainM?.let { it <= lake.authoritativeSurfaceElevationM + 1e-9 } == true &&
        shoreline.shorelineSegments.isNotEmpty()

    private fun segmentsWithinBounds(shoreline: RegionalLakeShorelineGeometry, result: RegionalTerrainResult): Boolean =
        shoreline.shorelineSegments.all { segment ->
            segment.x1M.isFinite() && segment.y1M.isFinite() && segment.x2M.isFinite() && segment.y2M.isFinite() &&
                segment.x1M in result.bounds.minX..result.bounds.maxX &&
                segment.x2M in result.bounds.minX..result.bounds.maxX &&
                segment.y1M in result.bounds.minY..result.bounds.maxY &&
                segment.y2M in result.bounds.minY..result.bounds.maxY
        }

    private fun areaToleranceValid(
        shoreline: RegionalLakeShorelineGeometry,
        areaDelta: Double?,
        contourGeometryAreaValid: Boolean,
        terrainGeometryValid: Boolean
    ): Boolean = areaDelta != null && areaDelta <= shoreline.rasterizationAreaErrorBoundM2 + 1e-9 &&
        contourGeometryAreaValid && terrainGeometryValid

    private fun shorelineAreaFields(
        shoreline: RegionalLakeShorelineGeometry?,
        validation: ShorelineValidation
    ): List<Any> = listOf(
        shoreline?.floodedAreaM2 ?: "",
        validation.areaDelta ?: "",
        validation.relativeAreaDelta ?: "",
        shoreline?.contourPolygonAreaM2 ?: "",
        validation.contourAreaDelta ?: "",
        validation.contourGeometryAreaValid,
        shoreline?.rasterizationAreaErrorBoundM2 ?: ""
    )

    private fun shorelineGeometryFields(
        shoreline: RegionalLakeShorelineGeometry?,
        footprint: com.dungeonMaster.geography.RegionalLakeFootprintFragment
    ): List<Any> = listOf(
        shoreline?.shorelineLengthM ?: "",
        shoreline?.connectedComponents ?: "",
        footprint.fractionalShorelineCellCount,
        shoreline?.regionBoundaryIntersections ?: "",
        shoreline?.shorelineSegments?.size ?: "",
        shoreline?.candidateSubcellCount ?: "",
        shoreline?.minimumCandidateTerrainM ?: "",
        shoreline?.maximumCandidateTerrainM ?: "",
        shoreline?.maximumWetTerrainM ?: "",
        shoreline?.waterSurfaceElevationM ?: ""
    )

    private fun terrainMeasurementFields(validation: ShorelineValidation): List<Any> = listOf(
        validation.terrainMeasurement?.floodedAreaM2 ?: "",
        validation.terrainAreaDelta ?: "",
        validation.terrainAreaBound ?: "",
        validation.terrainMeasurement?.floodedCells?.size ?: "",
        validation.terrainMeasurement?.floodedCellsOutsideAuthoritativeFootprint ?: "",
        validation.terrainMeasurement?.floodedBoundaryCellCount ?: "",
        validation.terrainMeasurement?.minimumUniformRaiseToDryLeakM ?: ""
    )

    private fun exportShorelineFailure(
        region: RegionId,
        lakeId: String,
        status: String,
        footprint: com.dungeonMaster.geography.RegionalLakeFootprintFragment,
        validation: ShorelineValidation
    ) {
        artifacts.failureRows += listOf(seedContext.seed, transferId, region, "regional lake shoreline", lakeId, status,
            footprint.authoritativeFloodedAreaM2, validation.terrainMeasurement?.floodedAreaM2 ?: "",
            validation.terrainAreaBound ?: "unavailable",
            "Terrain-threshold geometry failed; outside parent support=" +
                (validation.terrainMeasurement?.floodedCellsOutsideAuthoritativeFootprint ?: "unmeasured") +
                "; flooded regional edge cells=" +
                (validation.terrainMeasurement?.floodedBoundaryCellCount ?: "unmeasured") +
                "; uniform raise to dry leaked mask=" +
                (validation.terrainMeasurement?.minimumUniformRaiseToDryLeakM ?: "unmeasured") + " m (outside-footprint change prohibited)")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }
    private fun shorelineStatus(
        result: RegionalTerrainResult,
        lake: RegionalLakeContract,
        shoreline: RegionalLakeShorelineGeometry?,
        validation: ShorelineValidation
    ): String = if (shoreline == null) "NOT_GENERATED_REGION_FAILURE:${result.status}"
        else if (shoreline.maximumWetTerrainM?.let { it > lake.authoritativeSurfaceElevationM + 1e-9 } == true)
            "FAIL_WET_TERRAIN_ABOVE_SURFACE"
        else if (validation.areaDelta != null && validation.areaDelta > shoreline.rasterizationAreaErrorBoundM2 + 1e-9)
            "FAIL_AREA_TOLERANCE"
        else if (!validation.contourGeometryAreaValid) "UNQUALIFIED_FRACTIONAL_GEOMETRY_AREA_MISMATCH"
        else if (!validation.terrainGeometryValid) "UNQUALIFIED_INDEPENDENT_TERRAIN_GEOMETRY"
        else if (shoreline.bathymetryAuditBySubcell.values.any { !it.withinTerrainBudget })
            "UNQUALIFIED_COMBINED_TERRAIN_BUDGET"
        else if (validation.shorelineValid) "PASS_WITH_RASTERIZATION_TOLERANCE" else "FAIL_SHORELINE_GEOMETRY"

    private fun exportWetSubcells(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry?
    ) {
        shoreline?.wetSubcellCoverage.orEmpty().forEach { (cell, coverage) ->
            artifacts.shorelineCoverageRows += listOf(seedContext.seed, transferId, region, lakeId, cell, coverage)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
            val bed = shoreline?.submergedBedElevationM?.get(cell) ?: Double.NaN
            val correction = shoreline?.bedCorrectionBySubcellM?.get(cell) ?: 0.0
            val originalBed = bed + correction
            artifacts.lakeConditioningRows += listOf(seedContext.seed, transferId, region, lakeId, cell,
                shoreline?.waterSurfaceElevationM ?: Double.NaN, originalBed, bed, correction, coverage,
                shoreline?.maximumBedCorrectionM ?: Double.NaN).joinToString(",") { ReplayCsv.quote(it.toString()) }
            val audit = shoreline?.bathymetryAuditBySubcell?.get(cell)
            if (audit != null) {
                val row = listOf(seedContext.seed, transferId, region, lakeId, cell,
                    audit.originalElevationM, audit.conditionedElevationM,
                    audit.lakeBedCandidateElevationM, audit.finalLakeBedElevationM,
                    audit.authoritativeWaterSurfaceM, audit.hydrologicalCorrectionM,
                    audit.additionalBedCorrectionM, audit.totalEffectiveDisplacementM,
                    audit.waterDepthM, if (audit.withinTerrainBudget) "PASS" else "UNQUALIFIED_BUDGET_OR_DEPTH")
                    .joinToString(",") { ReplayCsv.quote(it.toString()) }
                artifacts.bathymetryRows += row
                artifacts.displacementRows += row
                if (!audit.withinTerrainBudget) artifacts.failureRows += listOf(seedContext.seed, transferId, region,
                    "lake subcell", "combined_terrain_budget_and_water_depth", "UNQUALIFIED_BUDGET_OR_DEPTH",
                    "total displacement <= 100 m and water depth > 0 m",
                    "displacement=${audit.totalEffectiveDisplacementM} m; depth=${audit.waterDepthM} m",
                    "100 m; positive depth", "lake=$lakeId subcell=$cell")
                    .joinToString(",") { ReplayCsv.quote(it.toString()) }
            }
        }
    }

    private fun exportFractionalPolygons(
        region: RegionId,
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry?
    ) {
        shoreline?.fractionalCellPolygons.orEmpty().forEach { (cell, polygon) ->
            polygon.forEachIndexed { vertex, point ->
                artifacts.shorelinePolygonRows += listOf(seedContext.seed, transferId, region, lakeId, cell, vertex,
                    point.xM, point.yM).joinToString(",") { ReplayCsv.quote(it.toString()) }
            }
        }
    }

    private fun exportReconciliation(region: RegionId, lakeId: String, shoreline: RegionalLakeShorelineGeometry?) {
        shoreline?.bathymetryAuditBySubcell?.toSortedMap()?.forEach { (cell, audit) ->
            val localCorrection = if (audit.isWetSubcell) audit.additionalBedCorrectionM
                else shoreline.terrainReconciliationCorrectionBySubcellM[cell] ?: 0.0
            artifacts.reconciliationRows += listOf(seedContext.seed, transferId, region, lakeId, cell,
                audit.isWetSubcell, audit.originalElevationM, audit.conditionedElevationM,
                audit.finalLakeBedElevationM, audit.authoritativeWaterSurfaceM,
                audit.hydrologicalCorrectionM, localCorrection, audit.totalEffectiveDisplacementM,
                audit.waterDepthM,
                if (audit.withinTerrainBudget) "PASS" else "UNQUALIFIED_BUDGET_OR_WATER_SIDE")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportTerrainSegments(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry?
    ) {
        shoreline?.terrainFloodMeasurement?.let { measurement ->
            val physicalContour = RegionalLakeShorelineRasterizer.rasterize(
                lakeId, shoreline.waterSurfaceElevationM, measurement.floodedCells,
                result.bounds, result.width * 4, result.height * 4, result.cellSizeM / 4.0
            )
            physicalContour.shorelineSegments.forEach { segment ->
                artifacts.terrainShorelineRows += listOf(seedContext.seed, transferId, region, lakeId,
                    segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                    .joinToString(",") { ReplayCsv.quote(it.toString()) }
            }
        }
    }
}
