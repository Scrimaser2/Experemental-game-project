package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

/** One canonical world-coordinate shoreline segment on the L1 raster cell boundary. */
data class RegionalShorelineSegment(val x1M: Double, val y1M: Double, val x2M: Double, val y2M: Double)
data class RegionalShorelinePoint(val xM: Double, val yM: Double)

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
    /** Exact clipped subcell polygons used to derive the exported shoreline contour. */
    val fractionalCellPolygons: Map<Int, List<RegionalShorelinePoint>> = emptyMap()
) {
    /** Area of the exported polygons, computed from their coordinates rather than coverage weights. */
    val contourPolygonAreaM2: Double
        get() = fractionalCellPolygons.values.sumOf { polygonArea(it) }

    val fractionalAreaMatchesContour: Boolean
        get() = kotlin.math.abs(contourPolygonAreaM2 - floodedAreaM2) <=
            maxOf(1e-6, kotlin.math.abs(floodedAreaM2) * 1e-12)

    private fun polygonArea(points: List<RegionalShorelinePoint>): Double {
        if (points.size < 3) return 0.0
        // Translate before applying the shoelace sum. World coordinates can be millions of
        // metres while individual subcells are only tens of metres wide; multiplying the
        // unshifted coordinates loses enough low bits to fail the unchanged area tolerance.
        val origin = points.first()
        return kotlin.math.abs(points.indices.sumOf { i ->
            val a = points[i]
            val b = points[(i + 1) % points.size]
            (a.xM - origin.xM) * (b.yM - origin.yM) -
                (b.xM - origin.xM) * (a.yM - origin.yM)
        }) / 2.0
    }
}

data class RegionalLakeBoundaryValidation(
    val valid: Boolean,
    val issues: List<String>,
    val sharedEdgeWetCellOverlapCount: Int = 0,
    val sharedEdgeWetCellSymmetricDifferenceCount: Int = 0,
    val terrainThresholdEdgeOverlapCount: Int = 0,
    val terrainThresholdEdgeSymmetricDifferenceCount: Int = 0,
    val sharedEdgeWetOverlapLengthM: Double = 0.0,
    val sharedEdgeWetSymmetricDifferenceLengthM: Double = 0.0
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
        var geometricOverlapLength = 0.0
        var geometricSymmetricDifferenceLength = 0.0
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
        if (vertical || horizontal) {
            fun edgeIntervals(geometry: RegionalLakeShorelineGeometry, coordinate: Double): List<Pair<Double, Double>> {
                val intervals = geometry.fractionalCellPolygons.values.flatMap { polygon ->
                    polygon.indices.mapNotNull { i ->
                        val a = polygon[i]
                        val b = polygon[(i + 1) % polygon.size]
                        val onEdge = if (vertical) kotlin.math.abs(a.xM - coordinate) <= 1e-6 &&
                            kotlin.math.abs(b.xM - coordinate) <= 1e-6
                        else kotlin.math.abs(a.yM - coordinate) <= 1e-6 && kotlin.math.abs(b.yM - coordinate) <= 1e-6
                        if (!onEdge) null else {
                            val first = if (vertical) a.yM else a.xM
                            val second = if (vertical) b.yM else b.xM
                            minOf(first, second) to maxOf(first, second)
                        }
                    }
                }.filter { it.second - it.first > 1e-9 }.sortedBy { it.first }
                val merged = mutableListOf<Pair<Double, Double>>()
                intervals.forEach { interval ->
                    val last = merged.lastOrNull()
                    if (last != null && interval.first <= last.second + 1e-6)
                        merged[merged.lastIndex] = last.first to maxOf(last.second, interval.second)
                    else merged += interval
                }
                return merged
            }
            val sharedCoordinate = when {
                vertical -> if (kotlin.math.abs(firstBounds.maxX - secondBounds.minX) <= 1e-6)
                    firstBounds.maxX else firstBounds.minX
                else -> if (kotlin.math.abs(firstBounds.maxY - secondBounds.minY) <= 1e-6)
                    firstBounds.maxY else firstBounds.minY
            }
            val firstIntervals = edgeIntervals(firstGeometry, sharedCoordinate)
            val secondIntervals = edgeIntervals(secondGeometry, sharedCoordinate)
            geometricOverlapLength = firstIntervals.sumOf { a ->
                secondIntervals.sumOf { b -> (minOf(a.second, b.second) - maxOf(a.first, b.first)).coerceAtLeast(0.0) }
            }
            val firstLength = firstIntervals.sumOf { it.second - it.first }
            val secondLength = secondIntervals.sumOf { it.second - it.first }
            geometricSymmetricDifferenceLength = (firstLength + secondLength - 2.0 * geometricOverlapLength).coerceAtLeast(0.0)
            if (geometricSymmetricDifferenceLength > 1e-6)
                issues += "INCOMPATIBLE_GEOMETRIC_BOUNDARY_WET_INTERVALS_M:${geometricSymmetricDifferenceLength}"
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
            terrainOverlapCount, terrainSymmetricDifferenceCount, geometricOverlapLength, geometricSymmetricDifferenceLength)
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
        data class Rect(val x0: Double, val y0: Double, val x1: Double, val y1: Double)
        val rectangles = linkedMapOf<Int, Rect>()
        val polygons = linkedMapOf<Int, List<RegionalShorelinePoint>>()
        var boundaryIntersections = 0
        fun wet(x: Int, y: Int) = x in 0 until width && y in 0 until height && y * width + x in wetCells
        wetCells.sorted().forEach { cell ->
            val x = cell % width; val y = cell / width
            val x0 = bounds.minX + x * cellSizeM
            val x1 = bounds.minX + (x + 1) * cellSizeM
            val y0 = bounds.minY + y * cellSizeM
            val y1 = bounds.minY + (y + 1) * cellSizeM
            val coverage = wetSubcellCoverage[cell] ?: 1.0
            val horizontalNeighbors = (if (wet(x - 1, y)) 1 else 0) + (if (wet(x + 1, y)) 1 else 0)
            val verticalNeighbors = (if (wet(x, y - 1)) 1 else 0) + (if (wet(x, y + 1)) 1 else 0)
            val rect = when {
                coverage >= 1.0 -> Rect(x0, y0, x1, y1)
                horizontalNeighbors >= verticalNeighbors -> {
                    val stripHeight = cellSizeM * coverage
                    val startAtTop = wet(x, y + 1) && !wet(x, y - 1)
                    if (startAtTop) Rect(x0, y1 - stripHeight, x1, y1)
                    else Rect(x0, y0, x1, y0 + stripHeight)
                }
                else -> {
                    val stripWidth = cellSizeM * coverage
                    val startAtRight = wet(x + 1, y) && !wet(x - 1, y)
                    if (startAtRight) Rect(x1 - stripWidth, y0, x1, y1)
                    else Rect(x0, y0, x0 + stripWidth, y1)
                }
            }
            rectangles[cell] = rect
            polygons[cell] = listOf(
                RegionalShorelinePoint(rect.x0, rect.y0), RegionalShorelinePoint(rect.x1, rect.y0),
                RegionalShorelinePoint(rect.x1, rect.y1), RegionalShorelinePoint(rect.x0, rect.y1)
            )
            if ((x == 0 && wetCells.contains(cell)) || (x == width - 1 && wetCells.contains(cell)) ||
                (y == 0 && wetCells.contains(cell)) || (y == height - 1 && wetCells.contains(cell))) boundaryIntersections++
        }

        // Build the polygon union boundary: split collinear edges at every endpoint and cancel
        // coincident oppositely directed intervals shared by adjacent clipped polygons.
        data class Edge(val start: Double, val end: Double, val direction: Int)
        val edgeGroups = linkedMapOf<Pair<Boolean, Long>, MutableList<Edge>>()
        fun addEdge(horizontal: Boolean, fixed: Double, a: Double, b: Double) {
            if (a == b) return
            val direction = if (b > a) 1 else -1
            edgeGroups.getOrPut(horizontal to fixed.toBits()) { mutableListOf() } +=
                Edge(minOf(a, b), maxOf(a, b), direction)
        }
        rectangles.values.forEach { r ->
            addEdge(true, r.y0, r.x0, r.x1)
            addEdge(false, r.x1, r.y0, r.y1)
            addEdge(true, r.y1, r.x1, r.x0)
            addEdge(false, r.x0, r.y1, r.y0)
        }
        val segments = mutableListOf<RegionalShorelineSegment>()
        edgeGroups.forEach { (key, edges) ->
            val (horizontal, fixedBits) = key
            val fixed = java.lang.Double.longBitsToDouble(fixedBits)
            val breaks = edges.flatMap { listOf(it.start, it.end) }.distinct().sorted()
            breaks.zipWithNext().forEach { (a, b) ->
                if (b <= a) return@forEach
                val direction = edges.filter { it.start <= a && it.end >= b }.sumOf { it.direction }
                if (direction == 0) return@forEach
                val from = if (direction > 0) a else b
                val to = if (direction > 0) b else a
                segments += if (horizontal) RegionalShorelineSegment(from, fixed, to, fixed)
                    else RegionalShorelineSegment(fixed, from, fixed, to)
            }
        }

        val remaining = wetCells.toMutableSet()
        var components = 0
        while (remaining.isNotEmpty()) {
            components++
            val queue = ArrayDeque<Int>()
            queue += remaining.first().also(remaining::remove)
            while (queue.isNotEmpty()) {
                val c = queue.removeFirst(); val x = c % width; val y = c / width
                val neighbors = listOfNotNull((x - 1).takeIf { it >= 0 }?.let { y * width + it },
                    (x + 1).takeIf { it < width }?.let { y * width + it },
                    (y - 1).takeIf { it >= 0 }?.let { it * width + x },
                    (y + 1).takeIf { it < height }?.let { it * width + x })
                neighbors.forEach { n ->
                    if (n !in remaining) return@forEach
                    val a = rectangles.getValue(c); val b = rectangles.getValue(n)
                    val touching = when {
                        n == c - 1 || n == c + 1 ->
                            (a.y1.coerceAtMost(b.y1) - a.y0.coerceAtLeast(b.y0)) > 1e-9
                        else -> (a.x1.coerceAtMost(b.x1) - a.x0.coerceAtLeast(b.x0)) > 1e-9
                    }
                    if (touching && remaining.remove(n)) queue.addLast(n)
                }
            }
        }
        val floodedArea = wetCells.sumOf { wetSubcellCoverage[it] ?: 1.0 } * cellSizeM * cellSizeM
        val shorelineLength = segments.sumOf { kotlin.math.hypot(it.x2M - it.x1M, it.y2M - it.y1M) }
        return RegionalLakeShorelineGeometry(lakeId, surfaceElevationM, wetCells.toSortedSet(),
            wetSubcellCoverage.toSortedMap(), segments, floodedArea, shorelineLength,
            components, boundaryIntersections,
            rasterizationAreaErrorBoundM2 = rasterizationAreaErrorBoundM2(shorelineLength, cellSizeM),
            fractionalCellPolygons = polygons.toSortedMap())
    }

    /** Conservative area uncertainty for a cell-edge raster contour at the declared raster size. */
    fun rasterizationAreaErrorBoundM2(shorelineLengthM: Double, cellSizeM: Double): Double {
        require(shorelineLengthM.isFinite() && shorelineLengthM >= 0.0)
        require(cellSizeM.isFinite() && cellSizeM > 0.0)
        val halfDiagonal = cellSizeM * kotlin.math.sqrt(2.0) / 2.0
        return shorelineLengthM * (2.0 * halfDiagonal) + Math.PI * halfDiagonal * halfDiagonal
    }
}
