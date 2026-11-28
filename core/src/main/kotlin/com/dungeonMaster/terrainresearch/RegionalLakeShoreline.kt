package com.dungeonMaster.terrainresearch

/** One canonical world-coordinate shoreline segment on the L1 raster cell boundary. */
data class RegionalShorelineSegment(val x1M: Double, val y1M: Double, val x2M: Double, val y2M: Double)

data class RegionalLakeShorelineGeometry(
    val lakeId: String,
    val waterSurfaceElevationM: Double,
    val wetL1Cells: Set<Int>,
    val wetSubcellCoverage: Map<Int, Double>,
    val shorelineSegments: List<RegionalShorelineSegment>,
    val floodedAreaM2: Double,
    val shorelineLengthM: Double,
    val connectedComponents: Int,
    val regionBoundaryIntersections: Int,
    val candidateSubcellCount: Int = 0,
    val minimumCandidateTerrainM: Double? = null,
    val maximumCandidateTerrainM: Double? = null,
    val maximumWetTerrainM: Double? = null,
    val rasterizationAreaErrorBoundM2: Double = 0.0,
    /** Per-wet-subcell bed elevation after reconciling the parent lake fraction. */
    val submergedBedElevationM: Map<Int, Double> = emptyMap(),
    val bedCorrectionBySubcellM: Map<Int, Double> = emptyMap(),
    val maximumBedCorrectionM: Double = 0.0
)

data class RegionalLakeBoundaryValidation(
    val valid: Boolean,
    val issues: List<String>,
    val sharedEdgeWetCellOverlapCount: Int = 0,
    val sharedEdgeWetCellSymmetricDifferenceCount: Int = 0
)

/** Per-subcell terrain budget audit; water depth is not counted as terrain displacement. */
data class RegionalLakeBathymetryCellAudit(
    val originalElevationM: Double,
    val conditionedElevationM: Double,
    val lakeBedCandidateElevationM: Double,
    val finalLakeBedElevationM: Double,
    val authoritativeWaterSurfaceM: Double,
    val hydrologicalCorrectionM: Double,
    val additionalBedCorrectionM: Double,
    val totalEffectiveDisplacementM: Double,
    val waterDepthM: Double,
    val withinTerrainBudget: Boolean
)

/** Audits hydrological conditioning and bathymetry as one terrain modification budget. */
object RegionalLakeBathymetryAuditor {
    fun auditCell(
        originalElevationM: Double,
        conditionedElevationM: Double,
        lakeBedCandidateElevationM: Double,
        finalLakeBedElevationM: Double,
        authoritativeWaterSurfaceM: Double,
        maximumTerrainDisplacementM: Double = 100.0,
        elevationToleranceM: Double = 1e-9
    ): RegionalLakeBathymetryCellAudit {
        val values = listOf(originalElevationM, conditionedElevationM, lakeBedCandidateElevationM,
            finalLakeBedElevationM, authoritativeWaterSurfaceM, maximumTerrainDisplacementM, elevationToleranceM)
        require(values.all { it.isFinite() } && maximumTerrainDisplacementM >= 0.0 && elevationToleranceM >= 0.0)
        val hydroCorrection = kotlin.math.abs(conditionedElevationM - originalElevationM)
        val bedCorrection = kotlin.math.abs(finalLakeBedElevationM - lakeBedCandidateElevationM)
        // Both corrections act on the same physical column, so their magnitudes consume one budget.
        val totalDisplacement = hydroCorrection + bedCorrection
        val depth = authoritativeWaterSurfaceM - finalLakeBedElevationM
        return RegionalLakeBathymetryCellAudit(originalElevationM, conditionedElevationM,
            lakeBedCandidateElevationM, finalLakeBedElevationM, authoritativeWaterSurfaceM,
            hydroCorrection, bedCorrection, totalDisplacement, depth,
            totalDisplacement <= maximumTerrainDisplacementM + elevationToleranceM && depth > 0.0)
    }
}

/** Checks authoritative lake identity, surface and wet-cell continuity at a shared regional edge. */
object RegionalLakeBoundaryValidator {
    fun validate(
        firstBounds: OwnedRegionBounds,
        firstGeometry: RegionalLakeShorelineGeometry,
        secondBounds: OwnedRegionBounds,
        secondGeometry: RegionalLakeShorelineGeometry,
        width: Int,
        height: Int,
        cellSizeM: Double,
        surfaceToleranceM: Double = 1e-9,
        refinement: Int = 1
    ): RegionalLakeBoundaryValidation {
        require(width > 0 && height > 0 && cellSizeM > 0.0 && surfaceToleranceM >= 0.0 && refinement > 0)
        val fineWidth = width * refinement
        val fineHeight = height * refinement
        val issues = mutableListOf<String>()
        if (kotlin.math.abs(firstBounds.maxX - firstBounds.minX - width * cellSizeM) > 1e-6 ||
            kotlin.math.abs(firstBounds.maxY - firstBounds.minY - height * cellSizeM) > 1e-6 ||
            kotlin.math.abs(secondBounds.maxX - secondBounds.minX - width * cellSizeM) > 1e-6 ||
            kotlin.math.abs(secondBounds.maxY - secondBounds.minY - height * cellSizeM) > 1e-6)
            issues += "INCOMPATIBLE_SHARED_GRID_DIMENSIONS"
        if (firstGeometry.wetL1Cells.any { it !in 0 until fineWidth * fineHeight } ||
            secondGeometry.wetL1Cells.any { it !in 0 until fineWidth * fineHeight })
            issues += "WET_CELL_OUTSIDE_CANONICAL_SHARED_GRID"
        if (firstGeometry.lakeId != secondGeometry.lakeId)
            issues += "INCOMPATIBLE_LAKE_ID:${firstGeometry.lakeId}:${secondGeometry.lakeId}"
        if (kotlin.math.abs(firstGeometry.waterSurfaceElevationM - secondGeometry.waterSurfaceElevationM) > surfaceToleranceM)
            issues += "INCONSISTENT_LAKE_SURFACE:${firstGeometry.waterSurfaceElevationM}:${secondGeometry.waterSurfaceElevationM}"
        val vertical = when {
            kotlin.math.abs(firstBounds.maxX - secondBounds.minX) <= 1e-6 &&
                kotlin.math.abs(firstBounds.minY - secondBounds.minY) <= 1e-6 &&
                kotlin.math.abs(firstBounds.maxY - secondBounds.maxY) <= 1e-6 -> true
            kotlin.math.abs(secondBounds.maxX - firstBounds.minX) <= 1e-6 &&
                kotlin.math.abs(firstBounds.minY - secondBounds.minY) <= 1e-6 &&
                kotlin.math.abs(firstBounds.maxY - secondBounds.maxY) <= 1e-6 -> true
            else -> false
        }
        val horizontal = when {
            kotlin.math.abs(firstBounds.maxY - secondBounds.minY) <= 1e-6 &&
                kotlin.math.abs(firstBounds.minX - secondBounds.minX) <= 1e-6 &&
                kotlin.math.abs(firstBounds.maxX - secondBounds.maxX) <= 1e-6 -> true
            kotlin.math.abs(secondBounds.maxY - firstBounds.minY) <= 1e-6 &&
                kotlin.math.abs(firstBounds.minX - secondBounds.minX) <= 1e-6 &&
                kotlin.math.abs(firstBounds.maxX - secondBounds.maxX) <= 1e-6 -> true
            else -> false
        }
        var overlapCount = 0
        var symmetricDifferenceCount = 0
        if (!vertical && !horizontal) {
            issues += "REGIONS_DO_NOT_SHARE_CANONICAL_EDGE"
        } else if (vertical) {
            fun boundaryY(geometry: RegionalLakeShorelineGeometry, xCell: Int): Set<Int> =
                geometry.wetL1Cells.asSequence().filter { it % fineWidth == xCell }.map { it / fineWidth }.toSet()
            val a = if (kotlin.math.abs(firstBounds.maxX - secondBounds.minX) <= 1e-6)
                boundaryY(firstGeometry, fineWidth - 1) else boundaryY(firstGeometry, 0)
            val b = if (kotlin.math.abs(firstBounds.maxX - secondBounds.minX) <= 1e-6)
                boundaryY(secondGeometry, 0) else boundaryY(secondGeometry, fineWidth - 1)
            overlapCount = a.intersect(b).size
            symmetricDifferenceCount = a.union(b).size - overlapCount
        } else {
            fun boundaryX(geometry: RegionalLakeShorelineGeometry, yCell: Int): Set<Int> =
                geometry.wetL1Cells.asSequence().filter { it / fineWidth == yCell }.map { it % fineWidth }.toSet()
            val a = if (kotlin.math.abs(firstBounds.maxY - secondBounds.minY) <= 1e-6)
                boundaryX(firstGeometry, fineHeight - 1) else boundaryX(firstGeometry, 0)
            val b = if (kotlin.math.abs(firstBounds.maxY - secondBounds.minY) <= 1e-6)
                boundaryX(secondGeometry, 0) else boundaryX(secondGeometry, fineHeight - 1)
            overlapCount = a.intersect(b).size
            symmetricDifferenceCount = a.union(b).size - overlapCount
        }
        return RegionalLakeBoundaryValidation(issues.isEmpty(), issues, overlapCount, symmetricDifferenceCount)
    }
}

/** Extracts a deterministic cell-edge contour from a canonical L1 wet-cell mask. */
object RegionalLakeShorelineRasterizer {
    /** Clamp only wetted lake beds to a small depth below the authoritative water surface. */
    fun reconcileSubmergedBed(surfaceElevationM: Double, terrainByWetSubcell: Map<Int, Double>,
                              minimumDepthM: Double = 0.01): Map<Int, Double> {
        require(surfaceElevationM.isFinite() && minimumDepthM.isFinite() && minimumDepthM > 0.0)
        require(terrainByWetSubcell.values.all { it.isFinite() })
        val bedCeiling = surfaceElevationM - minimumDepthM
        return terrainByWetSubcell.toSortedMap().mapValues { (_, terrain) -> minOf(terrain, bedCeiling) }
    }

    fun rasterize(
        lakeId: String,
        surfaceElevationM: Double,
        wetCells: Set<Int>,
        bounds: OwnedRegionBounds,
        width: Int,
        height: Int,
        cellSizeM: Double,
        wetSubcellCoverage: Map<Int, Double> = emptyMap()
    ): RegionalLakeShorelineGeometry {
        require(lakeId.isNotBlank() && surfaceElevationM.isFinite())
        require(width > 0 && height > 0 && cellSizeM > 0)
        require(cellSizeM.isFinite() && cellSizeM > 0.0)
        require(kotlin.math.abs(bounds.maxX - bounds.minX - width * cellSizeM) <= 1e-6)
        require(kotlin.math.abs(bounds.maxY - bounds.minY - height * cellSizeM) <= 1e-6)
        require(wetCells.all { it in 0 until width * height })
        require(wetSubcellCoverage.keys.all { it in wetCells } &&
            wetSubcellCoverage.values.all { it.isFinite() && it > 0.0 && it <= 1.0 })
        val segments = mutableListOf<RegionalShorelineSegment>()
        var perimeterEdges = 0
        var boundaryIntersections = 0
        fun wet(x: Int, y: Int) = x in 0 until width && y in 0 until height && y * width + x in wetCells
        wetCells.sorted().forEach { cell ->
            val x = cell % width; val y = cell / width
            val x0 = bounds.minX + x * cellSizeM
            val x1 = x0 + cellSizeM
            val y0 = bounds.minY + y * cellSizeM
            val y1 = y0 + cellSizeM
            if (!wet(x, y - 1)) { segments += RegionalShorelineSegment(x0, y0, x1, y0); perimeterEdges++ }
            if (!wet(x + 1, y)) { segments += RegionalShorelineSegment(x1, y0, x1, y1); perimeterEdges++ }
            if (!wet(x, y + 1)) { segments += RegionalShorelineSegment(x1, y1, x0, y1); perimeterEdges++ }
            if (!wet(x - 1, y)) { segments += RegionalShorelineSegment(x0, y1, x0, y0); perimeterEdges++ }
            if ((x == 0 && wetCells.contains(cell)) || (x == width - 1 && wetCells.contains(cell)) ||
                (y == 0 && wetCells.contains(cell)) || (y == height - 1 && wetCells.contains(cell))) boundaryIntersections++
        }
        val remaining = wetCells.toMutableSet()
        var components = 0
        while (remaining.isNotEmpty()) {
            components++
            val queue = ArrayDeque<Int>()
            queue += remaining.first().also(remaining::remove)
            while (queue.isNotEmpty()) {
                val c = queue.removeFirst(); val x = c % width; val y = c / width
                listOfNotNull((x - 1).takeIf { it >= 0 }?.let { y * width + it },
                    (x + 1).takeIf { it < width }?.let { y * width + it },
                    (y - 1).takeIf { it >= 0 }?.let { it * width + x },
                    (y + 1).takeIf { it < height }?.let { it * width + x })
                    .filter { remaining.remove(it) }.forEach(queue::addLast)
            }
        }
        val floodedArea = if (wetSubcellCoverage.isEmpty()) wetCells.size * cellSizeM * cellSizeM
            else wetSubcellCoverage.values.sum() * cellSizeM * cellSizeM
        return RegionalLakeShorelineGeometry(lakeId, surfaceElevationM, wetCells.toSortedSet(),
            wetSubcellCoverage.toSortedMap(), segments, floodedArea, perimeterEdges * cellSizeM,
            components, boundaryIntersections,
            rasterizationAreaErrorBoundM2 = rasterizationAreaErrorBoundM2(perimeterEdges * cellSizeM, cellSizeM))
    }

    /** Conservative area uncertainty for a cell-edge raster contour at the declared raster size. */
    fun rasterizationAreaErrorBoundM2(shorelineLengthM: Double, cellSizeM: Double): Double {
        require(shorelineLengthM.isFinite() && shorelineLengthM >= 0.0)
        require(cellSizeM.isFinite() && cellSizeM > 0.0)
        val halfDiagonal = cellSizeM * kotlin.math.sqrt(2.0) / 2.0
        return shorelineLengthM * (2.0 * halfDiagonal) + Math.PI * halfDiagonal * halfDiagonal
    }
}
