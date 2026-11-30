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
    val maximumBedCorrectionM: Double = 0.0,
    /** Combined conditioning and bed displacement audit for each physical wet subcell. */
    val bathymetryAuditBySubcell: Map<Int, RegionalLakeBathymetryCellAudit> = emptyMap(),
    /** Signed local terrain edits used to keep dry subcells dry inside the authoritative parent support. */
    val terrainReconciliationCorrectionBySubcellM: Map<Int, Double> = emptyMap(),
    /** Independent threshold-flood measurement over sampled terrain, not allocated coverage weights. */
    val terrainFloodMeasurement: RegionalLakeTerrainFloodMeasurement? = null,
    /** Area enclosed by the exported cell-edge contour, independent of fractional accounting area. */
    val contourPolygonAreaM2: Double
) {
    val fractionalAreaMatchesContour: Boolean
        get() = kotlin.math.abs(contourPolygonAreaM2 - floodedAreaM2) <=
            maxOf(1e-6, kotlin.math.abs(floodedAreaM2) * 1e-12)
}

data class RegionalLakeBoundaryValidation(
    val valid: Boolean,
    val issues: List<String>,
    val sharedEdgeWetCellOverlapCount: Int = 0,
    val sharedEdgeWetCellSymmetricDifferenceCount: Int = 0,
    val terrainThresholdEdgeOverlapCount: Int = 0,
    val terrainThresholdEdgeSymmetricDifferenceCount: Int = 0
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
    val isWetSubcell: Boolean,
    val withinTerrainBudget: Boolean
)

data class RegionalLakeTerrainFloodMeasurement(
    val floodedCells: Set<Int>,
    val floodedAreaM2: Double,
    val shorelineLengthM: Double,
    val seedCellCount: Int,
    /** Connected terrain-threshold wet cells outside all positive-area authoritative parent cells. */
    val floodedCellsOutsideAuthoritativeFootprint: Int = 0,
    /** Count of flooded cells touching the regional raster edge. */
    val floodedBoundaryCellCount: Int = 0,
    /** Minimum uniform terrain uplift needed to dry every currently flooded cell outside the footprint. */
    val minimumUniformRaiseToDryLeakM: Double = 0.0
)

/** Measures terrain below a lake surface as a connected physical footprint, independent of fractional allocation. */
object RegionalLakeTerrainFloodMeasurer {
    fun measureConnectedFlood(
        terrainElevationM: DoubleArray,
        seedCells: Set<Int>,
        width: Int,
        height: Int,
        cellSizeM: Double,
        waterSurfaceM: Double,
        authoritativeFootprintSubcells: Set<Int>? = null
    ): RegionalLakeTerrainFloodMeasurement {
        require(width > 0 && height > 0 && terrainElevationM.size == width * height)
        require(cellSizeM.isFinite() && cellSizeM > 0.0 && waterSurfaceM.isFinite())
        require(terrainElevationM.all { it.isFinite() } && seedCells.all { it in terrainElevationM.indices })
        val visited = BooleanArray(terrainElevationM.size)
        val queue = IntArray(terrainElevationM.size)
        var head = 0
        var tail = 0
        var validSeeds = 0
        seedCells.sorted().forEach { seed ->
            if (!visited[seed] && terrainElevationM[seed] <= waterSurfaceM) {
                visited[seed] = true
                queue[tail++] = seed
                validSeeds++
            }
        }
        val wet = linkedSetOf<Int>()
        var perimeterEdges = 0
        while (head < tail) {
            val cell = queue[head++]
            wet += cell
            val x = cell % width
            val y = cell / width
            val neighbors = intArrayOf(
                if (y > 0) cell - width else -1,
                if (x + 1 < width) cell + 1 else -1,
                if (y + 1 < height) cell + width else -1,
                if (x > 0) cell - 1 else -1
            )
            neighbors.forEach { neighbor ->
                if (neighbor < 0 || terrainElevationM[neighbor] > waterSurfaceM) perimeterEdges++
                else if (!visited[neighbor]) {
                    visited[neighbor] = true
                    queue[tail++] = neighbor
                }
            }
        }
        val floodedOutsideFootprint = authoritativeFootprintSubcells?.let { footprint ->
            wet.filter { it !in footprint }
        }.orEmpty()
        val minimumUniformRaiseToDryLeakM = floodedOutsideFootprint.maxOfOrNull { cell ->
            (waterSurfaceM - terrainElevationM[cell]).coerceAtLeast(0.0)
        }?.plus(1e-9) ?: 0.0
        return RegionalLakeTerrainFloodMeasurement(
            wet,
            wet.size * cellSizeM * cellSizeM,
            perimeterEdges * cellSizeM,
            validSeeds,
            floodedOutsideFootprint.size,
            wet.count { cell ->
                val x = cell % width
                val y = cell / width
                x == 0 || x == width - 1 || y == 0 || y == height - 1
            },
            minimumUniformRaiseToDryLeakM
        )
    }
}

/** Deterministically chooses the required wet area in the interior of each authoritative support. */
object RegionalLakeWetSubcellSelector {
    fun selectDeepInterior(
        terrainElevationM: DoubleArray,
        width: Int,
        height: Int,
        refinement: Int,
        floodedCoverageByL1Cell: Map<Int, Double>,
        waterSurfaceElevationM: Double? = null,
        hydrologyCorrectionByL1CellM: DoubleArray? = null,
        maximumTerrainModificationM: Double = 100.0,
        minimumWetDepthM: Double = 0.01
    ): Map<Int, Double> {
        require(width > 0 && height > 0 && refinement > 0)
        val fineWidth = width * refinement
        val fineHeight = height * refinement
        require(terrainElevationM.size == fineWidth * fineHeight && terrainElevationM.all { it.isFinite() })
        require(floodedCoverageByL1Cell.keys.all { it in 0 until width * height })
        require(floodedCoverageByL1Cell.values.all { it.isFinite() && it in 0.0..1.0 })
        require(maximumTerrainModificationM.isFinite() && maximumTerrainModificationM >= 0.0)
        require(minimumWetDepthM.isFinite() && minimumWetDepthM > 0.0)
        require((waterSurfaceElevationM == null) == (hydrologyCorrectionByL1CellM == null))
        require(hydrologyCorrectionByL1CellM == null ||
            (hydrologyCorrectionByL1CellM.size == width * height && hydrologyCorrectionByL1CellM.all { it.isFinite() }))
        require(waterSurfaceElevationM == null || waterSurfaceElevationM.isFinite())
        val support = buildSet {
            floodedCoverageByL1Cell.keys.sorted().forEach { parent ->
                val px = parent % width
                val py = parent / width
                for (sy in 0 until refinement) for (sx in 0 until refinement)
                    add((py * refinement + sy) * fineWidth + px * refinement + sx)
            }
        }
        val distance = IntArray(terrainElevationM.size) { Int.MAX_VALUE }
        val queue = IntArray(support.size)
        var head = 0
        var tail = 0
        fun neighbors(cell: Int): IntArray {
            val x = cell % fineWidth
            val y = cell / fineWidth
            return intArrayOf(
                if (y > 0) cell - fineWidth else -1,
                if (x + 1 < fineWidth) cell + 1 else -1,
                if (y + 1 < fineHeight) cell + fineWidth else -1,
                if (x > 0) cell - 1 else -1
            )
        }
        support.forEach { cell ->
            if (neighbors(cell).any { it < 0 || it !in support }) {
                distance[cell] = 0
                queue[tail++] = cell
            }
        }
        while (head < tail) {
            val cell = queue[head++]
            neighbors(cell).filter { it in support }.forEach { next ->
                if (distance[next] > distance[cell] + 1) {
                    distance[next] = distance[cell] + 1
                    queue[tail++] = next
                }
            }
        }
        val selected = linkedMapOf<Int, Double>()
        floodedCoverageByL1Cell.toSortedMap().forEach { (parent, fraction) ->
            var remainingArea = fraction * refinement * refinement
            val px = parent % width
            val py = parent / width
            val candidates = buildList {
                for (sy in 0 until refinement) for (sx in 0 until refinement)
                    add((py * refinement + sy) * fineWidth + px * refinement + sx)
            }.sortedWith(compareByDescending<Int> { distance[it] }
                .thenBy { cell ->
                    val surface = waterSurfaceElevationM ?: return@thenBy 0
                    val hydro = requireNotNull(hydrologyCorrectionByL1CellM)[parent]
                    val conditioned = terrainElevationM[cell] + hydro
                    val available = (maximumTerrainModificationM - kotlin.math.abs(hydro)).coerceAtLeast(0.0)
                    val wetCorrection = (conditioned - (surface - minimumWetDepthM)).coerceAtLeast(0.0)
                    val wetFinal = conditioned - minOf(wetCorrection, available)
                    val wetValid = kotlin.math.abs(hydro) + minOf(wetCorrection, available) <=
                        maximumTerrainModificationM + 1e-9 && wetFinal < surface
                    val dryCorrection = (surface + minimumWetDepthM - conditioned).coerceAtLeast(0.0)
                    val dryFinal = conditioned + minOf(dryCorrection, available)
                    val dryValid = kotlin.math.abs(hydro) + minOf(dryCorrection, available) <=
                        maximumTerrainModificationM + 1e-9 && dryFinal >= surface
                    (if (wetValid) 0 else 1) - (if (dryValid) 0 else 1)
                }.thenBy { cell ->
                    val surface = waterSurfaceElevationM ?: return@thenBy 0.0
                    val hydro = requireNotNull(hydrologyCorrectionByL1CellM)[parent]
                    val conditioned = terrainElevationM[cell] + hydro
                    val available = (maximumTerrainModificationM - kotlin.math.abs(hydro)).coerceAtLeast(0.0)
                    val wetCorrection = minOf((conditioned - (surface - minimumWetDepthM)).coerceAtLeast(0.0), available)
                    val dryCorrection = minOf((surface + minimumWetDepthM - conditioned).coerceAtLeast(0.0), available)
                    wetCorrection - dryCorrection
                }.thenBy { terrainElevationM[it] }.thenBy { it })
            for (cell in candidates) {
                if (remainingArea <= 1e-12) break
                val coverage = minOf(1.0, remainingArea)
                selected[cell] = coverage
                remainingArea -= coverage
            }
            check(remainingArea <= 1e-9) {
                "L1 cell $parent exceeds its $refinement x $refinement shoreline subcell capacity by $remainingArea"
            }
        }
        return selected
    }
}

/** Audits hydrological conditioning and bathymetry as one terrain modification budget. */
object RegionalLakeBathymetryAuditor {
    fun auditCell(
        originalElevationM: Double,
        conditionedElevationM: Double,
        lakeBedCandidateElevationM: Double,
        finalLakeBedElevationM: Double,
        authoritativeWaterSurfaceM: Double,
        maximumTerrainDisplacementM: Double = 100.0,
        elevationToleranceM: Double = 1e-9,
        isWetSubcell: Boolean = true
    ): RegionalLakeBathymetryCellAudit {
        val values = listOf(originalElevationM, conditionedElevationM, lakeBedCandidateElevationM,
            finalLakeBedElevationM, authoritativeWaterSurfaceM, maximumTerrainDisplacementM, elevationToleranceM)
        require(values.all { it.isFinite() } && maximumTerrainDisplacementM >= 0.0 && elevationToleranceM >= 0.0)
        val hydroCorrection = kotlin.math.abs(conditionedElevationM - originalElevationM)
        val bedCorrection = kotlin.math.abs(finalLakeBedElevationM - lakeBedCandidateElevationM)
        // Both corrections act on the same physical column, so their magnitudes consume one budget.
        val totalDisplacement = hydroCorrection + bedCorrection
        val depth = authoritativeWaterSurfaceM - finalLakeBedElevationM
        val validWaterSide = if (isWetSubcell) depth > 0.0 else depth <= 0.0
        return RegionalLakeBathymetryCellAudit(originalElevationM, conditionedElevationM,
            lakeBedCandidateElevationM, finalLakeBedElevationM, authoritativeWaterSurfaceM,
            hydroCorrection, bedCorrection, totalDisplacement, depth, isWetSubcell,
            totalDisplacement <= maximumTerrainDisplacementM + elevationToleranceM && validWaterSide)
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
        var terrainOverlapCount = 0
        var terrainSymmetricDifferenceCount = 0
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
        val firstTerrainMask = firstGeometry.terrainFloodMeasurement?.floodedCells
        val secondTerrainMask = secondGeometry.terrainFloodMeasurement?.floodedCells
        if ((firstTerrainMask == null) != (secondTerrainMask == null)) {
            issues += "MISSING_TERRAIN_THRESHOLD_BOUNDARY_MEASUREMENT"
        } else if (firstTerrainMask != null && secondTerrainMask != null && (vertical || horizontal)) {
            val a: Set<Int>
            val b: Set<Int>
            if (vertical) {
                fun edgeY(cells: Set<Int>, xCell: Int): Set<Int> = cells.asSequence()
                    .filter { it % fineWidth == xCell }.map { it / fineWidth }.toSet()
                val firstAtWest = kotlin.math.abs(firstBounds.maxX - secondBounds.minX) <= 1e-6
                a = edgeY(firstTerrainMask, if (firstAtWest) fineWidth - 1 else 0)
                b = edgeY(secondTerrainMask, if (firstAtWest) 0 else fineWidth - 1)
            } else {
                fun edgeX(cells: Set<Int>, yCell: Int): Set<Int> = cells.asSequence()
                    .filter { it / fineWidth == yCell }.map { it % fineWidth }.toSet()
                val firstAtNorth = kotlin.math.abs(firstBounds.maxY - secondBounds.minY) <= 1e-6
                a = edgeX(firstTerrainMask, if (firstAtNorth) fineHeight - 1 else 0)
                b = edgeX(secondTerrainMask, if (firstAtNorth) 0 else fineHeight - 1)
            }
            terrainOverlapCount = a.intersect(b).size
            terrainSymmetricDifferenceCount = a.union(b).size - terrainOverlapCount
            if (terrainSymmetricDifferenceCount > 0)
                issues += "INCOMPATIBLE_TERRAIN_THRESHOLD_BOUNDARY_WET_INTERVALS:$terrainSymmetricDifferenceCount"
        }
        return RegionalLakeBoundaryValidation(issues.isEmpty(), issues, overlapCount, symmetricDifferenceCount,
            terrainOverlapCount, terrainSymmetricDifferenceCount)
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
            rasterizationAreaErrorBoundM2 = rasterizationAreaErrorBoundM2(perimeterEdges * cellSizeM, cellSizeM),
            contourPolygonAreaM2 = wetCells.size * cellSizeM * cellSizeM)
    }

    /** Conservative area uncertainty for a cell-edge raster contour at the declared raster size. */
    fun rasterizationAreaErrorBoundM2(shorelineLengthM: Double, cellSizeM: Double): Double {
        require(shorelineLengthM.isFinite() && shorelineLengthM >= 0.0)
        require(cellSizeM.isFinite() && cellSizeM > 0.0)
        val halfDiagonal = cellSizeM * kotlin.math.sqrt(2.0) / 2.0
        return shorelineLengthM * (2.0 * halfDiagonal) + Math.PI * halfDiagonal * halfDiagonal
    }
}
