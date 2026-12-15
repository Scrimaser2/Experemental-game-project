package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Borrowed inputs for shoreline construction. Arrays remain owned by the regional generation call. */
internal data class RegionalLakeShorelineConstructionInput(
    val footprints: Map<String, RegionalLakeFootprintFragment>,
    val surfaceElevationByLake: Map<String, Double>,
    val bounds: OwnedRegionBounds,
    val width: Int,
    val height: Int,
    val refinement: Int,
    val fineWidth: Int,
    val fineHeight: Int,
    val fineCellSizeM: Double,
    val sampledTerrainM: DoubleArray,
    val hydrologyCorrectionByL1CellM: DoubleArray,
    val maximumTerrainDisplacementM: Double
)

/** Shoreline geometry is selected first from authoritative coverage and sampled terrain. */
internal class RegionalLakeShorelineConstruction {
    fun construct(
        input: RegionalLakeShorelineConstructionInput,
        metrics: RegionalGenerationMetrics?
    ): Map<String, RegionalLakeShorelineGeometry> {
        val started = metrics?.let { System.nanoTime() }
        val result = input.footprints.keys.sorted().associateWith { lakeId ->
            val surface = input.surfaceElevationByLake.getValue(lakeId)
            val footprint = input.footprints.getValue(lakeId)
            val footprintCells = footprint.floodedCoverageByL1Cell.keys
            val parentAtChild = IntArray(input.sampledTerrainM.size) { -1 }
            for (child in input.sampledTerrainM.indices) {
                val x = child % input.fineWidth
                val y = child / input.fineWidth
                val l1Cell = (y / input.refinement) * input.width + x / input.refinement
                if (l1Cell in footprintCells) parentAtChild[child] = l1Cell
            }
            val candidateCells = input.sampledTerrainM.indices.filter { parentAtChild[it] >= 0 }
            val wetSubcellCoverage = RegionalLakeWetSubcellSelector.selectDeepInterior(
                DeepInteriorGrid(input.sampledTerrainM, input.width, input.height, input.refinement),
                footprint.floodedCoverageByL1Cell,
                DeepInteriorConditioning(surface, input.hydrologyCorrectionByL1CellM, input.maximumTerrainDisplacementM)
            )
            val wet = wetSubcellCoverage.keys
            val contour = RegionalLakeShorelineRasterizer.rasterize(
                lakeId, surface, wet, input.bounds, input.fineWidth,
                input.fineHeight, input.fineCellSizeM, wetSubcellCoverage
            )
            val submergedBed = RegionalLakeShorelineRasterizer.reconcileSubmergedBed(
                surface, wet.associateWith { input.sampledTerrainM[it] }
            )
            val bedCorrections = wet.associateWith { child ->
                (input.sampledTerrainM[child] - submergedBed.getValue(child)).coerceAtLeast(0.0)
            }
            val maximumBedCorrection = bedCorrections.values.maxOrNull() ?: 0.0
            val terrainFloodMeasurement = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
                input.sampledTerrainM, wet, input.fineWidth, input.fineHeight, input.fineCellSizeM, surface,
                authoritativeFootprintSubcells = candidateCells.toSet()
            )
            contour.copy(
                candidateSubcellCount = candidateCells.size,
                minimumCandidateTerrainM = candidateCells.minOfOrNull { input.sampledTerrainM[it] },
                maximumCandidateTerrainM = candidateCells.maxOfOrNull { input.sampledTerrainM[it] },
                maximumWetTerrainM = submergedBed.values.maxOrNull(),
                submergedBedElevationM = submergedBed,
                bedCorrectionBySubcellM = bedCorrections,
                maximumBedCorrectionM = maximumBedCorrection,
                terrainFloodMeasurement = terrainFloodMeasurement,
                rasterizationAreaErrorBoundM2 = contour.rasterizationAreaErrorBoundM2
            )
        }
        started?.let { metrics?.record("shoreline_geometry_and_bathymetry", System.nanoTime() - it) }
        return result
    }
}

/** Applies hydrology and bathymetry against the shared terrain displacement budget. */
internal data class RegionalLakeBathymetryInput(
    val shorelines: Map<String, RegionalLakeShorelineGeometry>,
    val footprints: Map<String, RegionalLakeFootprintFragment>,
    val width: Int,
    val fineHeight: Int,
    val fineCellSizeM: Double,
    val originalElevationM: DoubleArray,
    val conditionedElevationM: DoubleArray,
    val sampledFineTerrainM: DoubleArray,
    val maximumTerrainDisplacementM: Double
)

internal class RegionalLakeBathymetryReconciliation {
    fun reconcile(input: RegionalLakeBathymetryInput): Map<String, RegionalLakeShorelineGeometry> =
        input.shorelines.mapValues { (_, shoreline) -> reconcileLake(input, shoreline) }

    private fun reconcileLake(
        input: RegionalLakeBathymetryInput,
        shoreline: RegionalLakeShorelineGeometry
    ): RegionalLakeShorelineGeometry {
        val fineWidth = input.width * 4
        val footprintSubcells = footprintSubcells(input, shoreline.lakeId, fineWidth)
        val wetSubcells = shoreline.bedCorrectionBySubcellM.keys
        val audits = wetAudits(input, shoreline, fineWidth)
        val dryCorrections = dryTerrainAudits(input, shoreline, footprintSubcells, wetSubcells, fineWidth, audits)
        val finalBeds = wetSubcells.sorted().associateWith { audits.getValue(it).finalLakeBedElevationM }
        val finalCorrections = wetSubcells.sorted().associateWith { audits.getValue(it).additionalBedCorrectionM }
        val reconciledTerrain = reconciledTerrain(input, fineWidth, audits)
        val flood = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
            reconciledTerrain, wetSubcells, fineWidth, input.fineHeight, input.fineCellSizeM,
            shoreline.waterSurfaceElevationM, authoritativeFootprintSubcells = footprintSubcells
        )
        return shoreline.copy(
            submergedBedElevationM = finalBeds,
            bedCorrectionBySubcellM = finalCorrections,
            maximumBedCorrectionM = finalCorrections.values.maxOrNull() ?: 0.0,
            maximumWetTerrainM = finalBeds.values.maxOrNull(),
            bathymetryAuditBySubcell = audits,
            terrainReconciliationCorrectionBySubcellM = dryCorrections,
            terrainFloodMeasurement = flood
        )
    }

    private fun footprintSubcells(input: RegionalLakeBathymetryInput, lakeId: String, fineWidth: Int): Set<Int> =
        buildSet {
            input.footprints.getValue(lakeId).floodedCoverageByL1Cell.keys.forEach { l1Cell ->
                val coarseX = l1Cell % input.width
                val coarseY = l1Cell / input.width
                for (sy in 0 until 4) for (sx in 0 until 4) {
                    add((coarseY * 4 + sy) * fineWidth + coarseX * 4 + sx)
                }
            }
        }

    private fun wetAudits(
        input: RegionalLakeBathymetryInput,
        shoreline: RegionalLakeShorelineGeometry,
        fineWidth: Int
    ): LinkedHashMap<Int, RegionalLakeBathymetryCellAudit> = linkedMapOf<Int, RegionalLakeBathymetryCellAudit>().apply {
        shoreline.bedCorrectionBySubcellM.toSortedMap().forEach { (fineCell, bedCorrection) ->
            val x = fineCell % fineWidth
            val y = fineCell / fineWidth
            val l1Cell = (y / 4) * input.width + x / 4
            val finalBed = shoreline.submergedBedElevationM.getValue(fineCell)
            val sampledBed = finalBed + bedCorrection
            val hydroDelta = input.conditionedElevationM[l1Cell] - input.originalElevationM[l1Cell]
            val availableBedBudget = (input.maximumTerrainDisplacementM - kotlin.math.abs(hydroDelta)).coerceAtLeast(0.0)
            val conditionedBed = sampledBed + hydroDelta
            val requiredBedCorrection = (conditionedBed - (shoreline.waterSurfaceElevationM - .01)).coerceAtLeast(0.0)
            val boundedFinalBed = conditionedBed - minOf(requiredBedCorrection, availableBedBudget)
            this[fineCell] = RegionalLakeBathymetryAuditor.auditCell(
                originalElevationM = sampledBed,
                conditionedElevationM = conditionedBed,
                lakeBedCandidateElevationM = conditionedBed,
                finalLakeBedElevationM = boundedFinalBed,
                authoritativeWaterSurfaceM = shoreline.waterSurfaceElevationM,
                maximumTerrainDisplacementM = input.maximumTerrainDisplacementM
            )
        }
    }

    private fun dryTerrainAudits(
        input: RegionalLakeBathymetryInput,
        shoreline: RegionalLakeShorelineGeometry,
        footprintSubcells: Set<Int>,
        wetSubcells: Set<Int>,
        fineWidth: Int,
        audits: MutableMap<Int, RegionalLakeBathymetryCellAudit>
    ): Map<Int, Double> = linkedMapOf<Int, Double>().apply {
        (footprintSubcells - wetSubcells).sorted().forEach { fineCell ->
            val candidate = input.sampledFineTerrainM[fineCell]
            val x = fineCell % fineWidth
            val y = fineCell / fineWidth
            val l1Cell = (y / 4) * input.width + x / 4
            val hydroDelta = input.conditionedElevationM[l1Cell] - input.originalElevationM[l1Cell]
            val conditionedCandidate = candidate + hydroDelta
            if (conditionedCandidate > shoreline.waterSurfaceElevationM && kotlin.math.abs(hydroDelta) <= 1e-12) return@forEach
            val availableTerrainBudget = (input.maximumTerrainDisplacementM - kotlin.math.abs(hydroDelta)).coerceAtLeast(0.0)
            val requiredRaise = (shoreline.waterSurfaceElevationM + .01 - conditionedCandidate).coerceAtLeast(0.0)
            val finalDryTerrain = conditionedCandidate + minOf(requiredRaise, availableTerrainBudget)
            val audit = RegionalLakeBathymetryAuditor.auditCell(
                originalElevationM = candidate,
                conditionedElevationM = conditionedCandidate,
                lakeBedCandidateElevationM = conditionedCandidate,
                finalLakeBedElevationM = finalDryTerrain,
                authoritativeWaterSurfaceM = shoreline.waterSurfaceElevationM,
                maximumTerrainDisplacementM = input.maximumTerrainDisplacementM,
                isWetSubcell = false
            )
            audits[fineCell] = audit
            this[fineCell] = audit.finalLakeBedElevationM - conditionedCandidate
        }
    }

    private fun reconciledTerrain(
        input: RegionalLakeBathymetryInput,
        fineWidth: Int,
        audits: Map<Int, RegionalLakeBathymetryCellAudit>
    ): DoubleArray {
        val terrain = input.sampledFineTerrainM.copyOf()
        for (fineCell in terrain.indices) {
            val x = fineCell % fineWidth
            val y = fineCell / fineWidth
            val l1Cell = (y / 4) * input.width + x / 4
            terrain[fineCell] += input.conditionedElevationM[l1Cell] - input.originalElevationM[l1Cell]
        }
        audits.forEach { (fineCell, audit) -> terrain[fineCell] = audit.finalLakeBedElevationM }
        return terrain
    }
}

internal data class RegionalLakeShorelineQualification(
    val fractionalFootprintsValid: Boolean,
    val failure: String?
) {
    val shorelineQualified: Boolean get() = failure == null
}

/** Keeps the historical ordered first-failure checks and exact diagnostics. */
internal class RegionalLakeShorelineQualificationEvidence {
    fun evaluate(
        footprints: Map<String, RegionalLakeFootprintFragment>,
        shorelines: Map<String, RegionalLakeShorelineGeometry>,
        surfaceElevationByLake: Map<String, Double>,
        bounds: OwnedRegionBounds,
        cellSizeM: Int,
        maximumTerrainDisplacementM: Double
    ): RegionalLakeShorelineQualification {
        val fractionalFootprintsValid = footprints.values.all { it.geometryValid }
        val failure = footprints.entries.firstNotNullOfOrNull { (lakeId, footprint) ->
            failureForLake(lakeId, footprint, shorelines, surfaceElevationByLake, bounds, cellSizeM, maximumTerrainDisplacementM)
        }
        return RegionalLakeShorelineQualification(fractionalFootprintsValid, failure)
    }

    private fun failureForLake(
        lakeId: String,
        footprint: RegionalLakeFootprintFragment,
        shorelines: Map<String, RegionalLakeShorelineGeometry>,
        surfaceElevationByLake: Map<String, Double>,
        bounds: OwnedRegionBounds,
        cellSizeM: Int,
        maximumTerrainDisplacementM: Double
    ): String? {
        val shoreline = shorelines[lakeId] ?: return "lake $lakeId has no generated shoreline fragment"
        val areaDiscrepancy = kotlin.math.abs(shoreline.floodedAreaM2 - footprint.authoritativeFloodedAreaM2)
        val terrainMeasurement = shoreline.terrainFloodMeasurement
            ?: return "lake $lakeId has no independent terrain-threshold flood measurement"
        val terrainAreaDiscrepancy = kotlin.math.abs(terrainMeasurement.floodedAreaM2 - footprint.authoritativeFloodedAreaM2)
        val terrainAreaErrorBound = RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
            terrainMeasurement.shorelineLengthM, cellSizeM.toDouble() / 4.0
        )
        return surfaceFailure(lakeId, shoreline, surfaceElevationByLake)
            ?: shorelineShapeFailure(lakeId, shoreline, bounds)
            ?: areaFailure(lakeId, shoreline, areaDiscrepancy, terrainAreaDiscrepancy, terrainAreaErrorBound)
            ?: bathymetryFailure(lakeId, shoreline, maximumTerrainDisplacementM)
    }

    private fun surfaceFailure(
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry,
        surfaceElevationByLake: Map<String, Double>
    ): String? {
        val surface = surfaceElevationByLake[lakeId]
        if (surface == null || kotlin.math.abs(shoreline.waterSurfaceElevationM - surface) > 1e-9) {
            return "lake $lakeId shoreline does not use its authoritative water surface"
        }
        val wetMaximum = shoreline.maximumWetTerrainM
        return if (wetMaximum != null && wetMaximum > surface + 1e-9) {
            "lake $lakeId wet terrain exceeds its authoritative water surface by ${wetMaximum - surface} m"
        } else null
    }

    private fun shorelineShapeFailure(
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry,
        bounds: OwnedRegionBounds
    ): String? {
        if (shoreline.candidateSubcellCount <= 0 || shoreline.wetL1Cells.isEmpty() ||
            shoreline.connectedComponents <= 0 || shoreline.shorelineLengthM <= 0.0 || shoreline.shorelineSegments.isEmpty()
        ) return "lake $lakeId shoreline footprint or contour is empty"
        val outsideBounds = shoreline.shorelineSegments.any { segment ->
            !segment.x1M.isFinite() || !segment.y1M.isFinite() || !segment.x2M.isFinite() || !segment.y2M.isFinite() ||
                segment.x1M !in bounds.minX..bounds.maxX || segment.x2M !in bounds.minX..bounds.maxX ||
                segment.y1M !in bounds.minY..bounds.maxY || segment.y2M !in bounds.minY..bounds.maxY
        }
        return if (outsideBounds) "lake $lakeId shoreline segment lies outside its regional bounds" else null
    }

    private fun areaFailure(
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry,
        areaDiscrepancy: Double,
        terrainAreaDiscrepancy: Double,
        terrainAreaErrorBound: Double
    ): String? = when {
        areaDiscrepancy > shoreline.rasterizationAreaErrorBoundM2 + 1e-9 ->
            "lake $lakeId shoreline area discrepancy $areaDiscrepancy m² exceeds the fixed ${shoreline.rasterizationAreaErrorBoundM2} m² rasterization bound"
        terrainAreaDiscrepancy > terrainAreaErrorBound + 1e-9 ->
            "lake $lakeId independent terrain-threshold flooded area discrepancy $terrainAreaDiscrepancy m² exceeds geometric bound $terrainAreaErrorBound m²"
        else -> null
    }

    private fun bathymetryFailure(
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry,
        maximumTerrainDisplacementM: Double
    ): String? {
        val invalid = shoreline.bathymetryAuditBySubcell.values.filterNot { it.withinTerrainBudget }
        if (invalid.isEmpty()) return null
        val invalidWet = invalid.count { it.isWetSubcell }
        val invalidDry = invalid.size - invalidWet
        return "lake $lakeId has $invalidWet wet / $invalidDry dry subcells over the combined ${maximumTerrainDisplacementM} m terrain budget or on the wrong side of the water surface; " +
            "maximum displacement=${invalid.maxOfOrNull { it.totalEffectiveDisplacementM } ?: 0.0} m"
    }
}
