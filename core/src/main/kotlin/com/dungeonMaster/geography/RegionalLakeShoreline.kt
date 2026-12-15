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
        val search = ConnectedFloodSearch(terrainElevationM, width, height, waterSurfaceM)
        val validSeeds = search.seed(seedCells)
        val wet = search.run()
        val floodedOutsideFootprint = authoritativeFootprintSubcells?.let { footprint ->
            wet.filter { it !in footprint }
        }.orEmpty()
        val minimumUniformRaiseToDryLeakM = floodedOutsideFootprint.maxOfOrNull { cell ->
            (waterSurfaceM - terrainElevationM[cell]).coerceAtLeast(0.0)
        }?.plus(1e-9) ?: 0.0
        return RegionalLakeTerrainFloodMeasurement(
            wet,
            wet.size * cellSizeM * cellSizeM,
            search.perimeterEdges * cellSizeM,
            validSeeds,
            floodedOutsideFootprint.size,
            boundaryCellCount(wet, width, height),
            minimumUniformRaiseToDryLeakM
        )
    }

    private fun boundaryCellCount(wet: Set<Int>, width: Int, height: Int): Int = wet.count { cell ->
        val x = cell % width
        val y = cell / width
        x == 0 || x == width - 1 || y == 0 || y == height - 1
    }
}

/**
 * Single-use BFS workspace over terrain below a water surface. Owns the
 * visited mask, the preallocated queue and the perimeter edge counter for
 * one measureConnectedFlood call; publishes only the discovered wet set
 * (BFS order) and the perimeter count.
 */
private class ConnectedFloodSearch(
    private val terrainElevationM: DoubleArray,
    private val width: Int,
    private val height: Int,
    private val waterSurfaceM: Double
) {
    private val visited = BooleanArray(terrainElevationM.size)
    private val queue = IntArray(terrainElevationM.size)
    private var head = 0
    private var tail = 0
    var perimeterEdges = 0
        private set

    fun seed(seedCells: Set<Int>): Int {
        var validSeeds = 0
        seedCells.sorted().forEach { seed ->
            if (!visited[seed] && terrainElevationM[seed] <= waterSurfaceM) {
                visited[seed] = true
                queue[tail++] = seed
                validSeeds++
            }
        }
        return validSeeds
    }

    fun run(): java.util.LinkedHashSet<Int> {
        val wet = linkedSetOf<Int>()
        while (head < tail) {
            val cell = queue[head++]
            wet += cell
            val x = cell % width
            val y = cell / width
            // Neighbor order is north, east, south, west; it determines BFS
            // discovery order and therefore the published wet set order.
            visitNeighbor(if (y > 0) cell - width else -1)
            visitNeighbor(if (x + 1 < width) cell + 1 else -1)
            visitNeighbor(if (y + 1 < height) cell + width else -1)
            visitNeighbor(if (x > 0) cell - 1 else -1)
        }
        return wet
    }

    private fun visitNeighbor(neighbor: Int) {
        if (neighbor < 0 || terrainElevationM[neighbor] > waterSurfaceM) perimeterEdges++
        else if (!visited[neighbor]) {
            visited[neighbor] = true
            queue[tail++] = neighbor
        }
    }
}

/** Fine terrain grid one deep-interior selection runs on. */
data class DeepInteriorGrid(
    val terrainElevationM: DoubleArray,
    val width: Int,
    val height: Int,
    val refinement: Int
)

/** Terrain-modification budget and authoritative surface inputs; water surface and hydrology correction are paired. */
data class DeepInteriorConditioning(
    val waterSurfaceElevationM: Double? = null,
    val hydrologyCorrectionByL1CellM: DoubleArray? = null,
    val maximumTerrainModificationM: Double = 100.0,
    val minimumWetDepthM: Double = 0.01
)

/** Deterministically chooses the required wet area in the interior of each authoritative support. */
object RegionalLakeWetSubcellSelector {
    fun selectDeepInterior(
        grid: DeepInteriorGrid,
        floodedCoverageByL1Cell: Map<Int, Double>,
        conditioning: DeepInteriorConditioning = DeepInteriorConditioning()
    ): Map<Int, Double> = DeepInteriorSelection(grid, conditioning).select(floodedCoverageByL1Cell)
}

/**
 * Single-use selection workspace for one lake: owns the support mask, the
 * border-distance field and the selected coverage map. Candidate ordering
 * follows the established comparator chain exactly (distance descending,
 * then the two budget keys, terrain, cell index).
 */
private class DeepInteriorSelection(
    private val grid: DeepInteriorGrid,
    private val conditioning: DeepInteriorConditioning
) {
    private val terrainElevationM get() = grid.terrainElevationM
    private val width get() = grid.width
    private val height get() = grid.height
    private val refinement get() = grid.refinement
    private val fineWidth get() = width * refinement
    private val fineHeight get() = height * refinement
    private val selected = linkedMapOf<Int, Double>()

    fun select(floodedCoverageByL1Cell: Map<Int, Double>): Map<Int, Double> {
        require(grid.width > 0 && grid.height > 0 && grid.refinement > 0)
        require(terrainElevationM.size == fineWidth * fineHeight && terrainElevationM.all { it.isFinite() })
        require(floodedCoverageByL1Cell.keys.all { it in 0 until width * height })
        require(floodedCoverageByL1Cell.values.all { it.isFinite() && it in 0.0..1.0 })
        require(conditioning.maximumTerrainModificationM.isFinite() && conditioning.maximumTerrainModificationM >= 0.0)
        require(conditioning.minimumWetDepthM.isFinite() && conditioning.minimumWetDepthM > 0.0)
        require((conditioning.waterSurfaceElevationM == null) == (conditioning.hydrologyCorrectionByL1CellM == null))
        require(conditioning.hydrologyCorrectionByL1CellM == null ||
            (conditioning.hydrologyCorrectionByL1CellM.size == width * height && conditioning.hydrologyCorrectionByL1CellM.all { it.isFinite() }))
        require(conditioning.waterSurfaceElevationM == null || conditioning.waterSurfaceElevationM.isFinite())
        val support = authoritativeSupport(floodedCoverageByL1Cell)
        val distance = supportDistanceTransform(support)
        floodedCoverageByL1Cell.toSortedMap().forEach { (parent, fraction) ->
            allocateParent(parent, fraction, distance)
        }
        return selected
    }

    private fun authoritativeSupport(floodedCoverageByL1Cell: Map<Int, Double>): Set<Int> = buildSet {
        floodedCoverageByL1Cell.keys.sorted().forEach { parent ->
            val px = parent % width
            val py = parent / width
            for (sy in 0 until refinement) for (sx in 0 until refinement)
                add((py * refinement + sy) * fineWidth + px * refinement + sx)
        }
    }

    /** Manhattan distance from each support subcell to the support border (0 = border). */
    private fun supportDistanceTransform(support: Set<Int>): IntArray {
        val distance = IntArray(terrainElevationM.size) { Int.MAX_VALUE }
        val queue = IntArray(support.size)
        var head = 0
        var tail = 0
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
        return distance
    }

    // Neighbor order: north, east, south, west. -1 marks an off-grid direction.
    private fun neighbors(cell: Int): IntArray {
        val x = cell % fineWidth
        val y = cell / fineWidth
        return intArrayOf(
            if (y > 0) cell - fineWidth else -1,
            if (x + 1 < fineWidth) cell + 1 else -1,
            if (y + 1 < fineHeight) cell + fineWidth else -1,
            if (x > 0) cell - 1 else -1
        )
    }

    private fun allocateParent(parent: Int, fraction: Double, distance: IntArray) {
        var remainingArea = fraction * refinement * refinement
        val px = parent % width
        val py = parent / width
        val candidates = buildList {
            for (sy in 0 until refinement) for (sx in 0 until refinement)
                add((py * refinement + sy) * fineWidth + px * refinement + sx)
        }.sortedWith(compareByDescending<Int> { distance[it] }
            .thenBy { wetDryValidityScore(it, parent) }
            .thenBy { correctionPreference(it, parent) }
            .thenBy { terrainElevationM[it] }.thenBy { it })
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

    /** First ordering key: wet/dry feasibility score (higher is preferred after the distance key). */
    private fun wetDryValidityScore(cell: Int, parent: Int): Int {
        val surface = conditioning.waterSurfaceElevationM ?: return 0
        val hydro = requireNotNull(conditioning.hydrologyCorrectionByL1CellM)[parent]
        val maximum = conditioning.maximumTerrainModificationM
        val minimumDepth = conditioning.minimumWetDepthM
        val conditioned = terrainElevationM[cell] + hydro
        val available = (maximum - kotlin.math.abs(hydro)).coerceAtLeast(0.0)
        val wetCorrection = (conditioned - (surface - minimumDepth)).coerceAtLeast(0.0)
        val wetFinal = conditioned - minOf(wetCorrection, available)
        val wetValid = kotlin.math.abs(hydro) + minOf(wetCorrection, available) <= maximum + 1e-9 && wetFinal < surface
        val dryCorrection = (surface + minimumDepth - conditioned).coerceAtLeast(0.0)
        val dryFinal = conditioned + minOf(dryCorrection, available)
        val dryValid = kotlin.math.abs(hydro) + minOf(dryCorrection, available) <= maximum + 1e-9 && dryFinal >= surface
        return (if (wetValid) 0 else 1) - (if (dryValid) 0 else 1)
    }

    /** Second ordering key: net wet-minus-dry correction preference within the remaining budget. */
    private fun correctionPreference(cell: Int, parent: Int): Double {
        val surface = conditioning.waterSurfaceElevationM ?: return 0.0
        val hydro = requireNotNull(conditioning.hydrologyCorrectionByL1CellM)[parent]
        val conditioned = terrainElevationM[cell] + hydro
        val available = (conditioning.maximumTerrainModificationM - kotlin.math.abs(hydro)).coerceAtLeast(0.0)
        val minimumDepth = conditioning.minimumWetDepthM
        val wetCorrection = minOf((conditioned - (surface - minimumDepth)).coerceAtLeast(0.0), available)
        val dryCorrection = minOf((surface + minimumDepth - conditioned).coerceAtLeast(0.0), available)
        return wetCorrection - dryCorrection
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

/** One side of a shared regional edge: bounds plus the shoreline geometry computed for it. */
data class BoundarySide(val bounds: OwnedRegionBounds, val geometry: RegionalLakeShorelineGeometry)

/** Common validation grid: raster size, cell size, surface tolerance and refinement factor. */
data class SharedEdgeGrid(
    val width: Int,
    val height: Int,
    val cellSizeM: Double,
    val surfaceToleranceM: Double = 1e-9,
    val refinement: Int = 1
)

/** Checks authoritative lake identity, surface and wet-cell continuity at a shared regional edge. */
object RegionalLakeBoundaryValidator {
    private data class EdgeOrientation(val vertical: Boolean, val horizontal: Boolean)

    fun validate(first: BoundarySide, second: BoundarySide, grid: SharedEdgeGrid): RegionalLakeBoundaryValidation {
        require(grid.width > 0 && grid.height > 0 && grid.cellSizeM > 0.0 && grid.surfaceToleranceM >= 0.0 && grid.refinement > 0)
        val fineWidth = grid.width * grid.refinement
        val fineHeight = grid.height * grid.refinement
        val issues = mutableListOf<String>()
        issues += sharedGridIssues(first, second, grid, fineWidth, fineHeight)
        val orientation = edgeOrientation(first.bounds, second.bounds)
        var overlapCount = 0
        var symmetricDifferenceCount = 0
        var geometricOverlapLength = 0.0
        var geometricSymmetricDifferenceLength = 0.0
        var terrainOverlapCount = 0
        var terrainSymmetricDifferenceCount = 0
        if (!orientation.vertical && !orientation.horizontal) {
            issues += "REGIONS_DO_NOT_SHARE_CANONICAL_EDGE"
        } else {
            val wetCounts = wetCellCounts(first, second, orientation, fineWidth, fineHeight)
            overlapCount = wetCounts.first
            symmetricDifferenceCount = wetCounts.second
            val geometric = geometricBoundaryLengths(first, second, orientation)
            geometricOverlapLength = geometric.first
            geometricSymmetricDifferenceLength = geometric.second
            if (geometricSymmetricDifferenceLength > 1e-6)
                issues += "INCOMPATIBLE_GEOMETRIC_BOUNDARY_WET_INTERVALS_M:${geometricSymmetricDifferenceLength}"
        }
        // The missing-measurement diagnostic applies even when no canonical edge is shared.
        val terrainCounts = terrainThresholdCounts(first, second, orientation, fineWidth, fineHeight)
        if (terrainCounts.issue != null) issues += terrainCounts.issue
        terrainOverlapCount = terrainCounts.overlap
        terrainSymmetricDifferenceCount = terrainCounts.symmetricDifference
        return RegionalLakeBoundaryValidation(issues.isEmpty(), issues, overlapCount, symmetricDifferenceCount,
            terrainOverlapCount, terrainSymmetricDifferenceCount, geometricOverlapLength, geometricSymmetricDifferenceLength)
    }

    private fun sharedGridIssues(
        first: BoundarySide, second: BoundarySide, grid: SharedEdgeGrid, fineWidth: Int, fineHeight: Int
    ): List<String> {
        val issues = mutableListOf<String>()
        val firstBounds = first.bounds
        val secondBounds = second.bounds
        if (kotlin.math.abs(firstBounds.maxX - firstBounds.minX - grid.width * grid.cellSizeM) > 1e-6 ||
            kotlin.math.abs(firstBounds.maxY - firstBounds.minY - grid.height * grid.cellSizeM) > 1e-6 ||
            kotlin.math.abs(secondBounds.maxX - secondBounds.minX - grid.width * grid.cellSizeM) > 1e-6 ||
            kotlin.math.abs(secondBounds.maxY - secondBounds.minY - grid.height * grid.cellSizeM) > 1e-6)
            issues += "INCOMPATIBLE_SHARED_GRID_DIMENSIONS"
        if (first.geometry.wetL1Cells.any { it !in 0 until fineWidth * fineHeight } ||
            second.geometry.wetL1Cells.any { it !in 0 until fineWidth * fineHeight })
            issues += "WET_CELL_OUTSIDE_CANONICAL_SHARED_GRID"
        if (first.geometry.lakeId != second.geometry.lakeId)
            issues += "INCOMPATIBLE_LAKE_ID:${first.geometry.lakeId}:${second.geometry.lakeId}"
        if (kotlin.math.abs(first.geometry.waterSurfaceElevationM - second.geometry.waterSurfaceElevationM) > grid.surfaceToleranceM)
            issues += "INCONSISTENT_LAKE_SURFACE:${first.geometry.waterSurfaceElevationM}:${second.geometry.waterSurfaceElevationM}"
        return issues
    }

    /** Vertical (east-west shared edge) wins over horizontal when both comparisons hold. */
    private fun edgeOrientation(first: OwnedRegionBounds, second: OwnedRegionBounds): EdgeOrientation {
        val vertical = when {
            kotlin.math.abs(first.maxX - second.minX) <= 1e-6 &&
                kotlin.math.abs(first.minY - second.minY) <= 1e-6 &&
                kotlin.math.abs(first.maxY - second.maxY) <= 1e-6 -> true
            kotlin.math.abs(second.maxX - first.minX) <= 1e-6 &&
                kotlin.math.abs(first.minY - second.minY) <= 1e-6 &&
                kotlin.math.abs(first.maxY - second.maxY) <= 1e-6 -> true
            else -> false
        }
        val horizontal = when {
            kotlin.math.abs(first.maxY - second.minY) <= 1e-6 &&
                kotlin.math.abs(first.minX - second.minX) <= 1e-6 &&
                kotlin.math.abs(first.maxX - second.maxX) <= 1e-6 -> true
            kotlin.math.abs(second.maxY - first.minY) <= 1e-6 &&
                kotlin.math.abs(first.minX - second.minX) <= 1e-6 &&
                kotlin.math.abs(first.maxX - second.maxX) <= 1e-6 -> true
            else -> false
        }
        return EdgeOrientation(vertical, horizontal)
    }

    /** Returns (overlap count, symmetric difference count) of wet cells along the shared edge. */
    private fun wetCellCounts(first: BoundarySide, second: BoundarySide, orientation: EdgeOrientation,
                              fineWidth: Int, fineHeight: Int): Pair<Int, Int> {
        val a: Set<Int>
        val b: Set<Int>
        if (orientation.vertical) {
            fun boundaryY(geometry: RegionalLakeShorelineGeometry, xCell: Int): Set<Int> =
                geometry.wetL1Cells.asSequence().filter { it % fineWidth == xCell }.map { it / fineWidth }.toSet()
            val firstAtWest = kotlin.math.abs(first.bounds.maxX - second.bounds.minX) <= 1e-6
            a = boundaryY(first.geometry, if (firstAtWest) fineWidth - 1 else 0)
            b = boundaryY(second.geometry, if (firstAtWest) 0 else fineWidth - 1)
        } else {
            fun boundaryX(geometry: RegionalLakeShorelineGeometry, yCell: Int): Set<Int> =
                geometry.wetL1Cells.asSequence().filter { it / fineWidth == yCell }.map { it % fineWidth }.toSet()
            val firstAtNorth = kotlin.math.abs(first.bounds.maxY - second.bounds.minY) <= 1e-6
            a = boundaryX(first.geometry, if (firstAtNorth) fineHeight - 1 else 0)
            b = boundaryX(second.geometry, if (firstAtNorth) 0 else fineHeight - 1)
        }
        val overlap = a.intersect(b).size
        return overlap to (a.union(b).size - overlap)
    }

    /** Returns (overlap length, symmetric difference length) of polygon edges on the shared coordinate. */
    private fun geometricBoundaryLengths(first: BoundarySide, second: BoundarySide, orientation: EdgeOrientation): Pair<Double, Double> {
        val sharedCoordinate = when {
            orientation.vertical -> if (kotlin.math.abs(first.bounds.maxX - second.bounds.minX) <= 1e-6)
                first.bounds.maxX else first.bounds.minX
            else -> if (kotlin.math.abs(first.bounds.maxY - second.bounds.minY) <= 1e-6)
                first.bounds.maxY else first.bounds.minY
        }
        val firstIntervals = edgeIntervals(first.geometry, sharedCoordinate, orientation.vertical)
        val secondIntervals = edgeIntervals(second.geometry, sharedCoordinate, orientation.vertical)
        val overlap = firstIntervals.sumOf { a ->
            secondIntervals.sumOf { b -> (minOf(a.second, b.second) - maxOf(a.first, b.first)).coerceAtLeast(0.0) }
        }
        val firstLength = firstIntervals.sumOf { it.second - it.first }
        val secondLength = secondIntervals.sumOf { it.second - it.first }
        return overlap to (firstLength + secondLength - 2.0 * overlap).coerceAtLeast(0.0)
    }

    private fun edgeIntervals(geometry: RegionalLakeShorelineGeometry, coordinate: Double, vertical: Boolean): List<Pair<Double, Double>> {
        val intervals = geometry.fractionalCellPolygons.values.flatMap { polygon ->
            polygonEdgeIntervals(polygon, coordinate, vertical)
        }.filter { it.second - it.first > 1e-9 }.sortedBy { it.first }
        return mergeIntervals(intervals)
    }

    private fun polygonEdgeIntervals(polygon: List<RegionalShorelinePoint>, coordinate: Double,
                                     vertical: Boolean): List<Pair<Double, Double>> = polygon.indices.mapNotNull { i ->
        edgeInterval(polygon[i], polygon[(i + 1) % polygon.size], coordinate, vertical)
    }

    private fun edgeInterval(a: RegionalShorelinePoint, b: RegionalShorelinePoint,
                             coordinate: Double, vertical: Boolean): Pair<Double, Double>? {
        val onEdge = if (vertical) kotlin.math.abs(a.xM - coordinate) <= 1e-6 &&
            kotlin.math.abs(b.xM - coordinate) <= 1e-6
        else kotlin.math.abs(a.yM - coordinate) <= 1e-6 && kotlin.math.abs(b.yM - coordinate) <= 1e-6
        if (!onEdge) return null
        val first = if (vertical) a.yM else a.xM
        val second = if (vertical) b.yM else b.xM
        return minOf(first, second) to maxOf(first, second)
    }

    private fun mergeIntervals(intervals: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val merged = mutableListOf<Pair<Double, Double>>()
        intervals.forEach { interval ->
            val last = merged.lastOrNull()
            if (last != null && interval.first <= last.second + 1e-6)
                merged[merged.lastIndex] = last.first to maxOf(last.second, interval.second)
            else merged += interval
        }
        return merged
    }

    private data class TerrainThresholdCounts(val overlap: Int, val symmetricDifference: Int, val issue: String?)

    private fun terrainThresholdCounts(first: BoundarySide, second: BoundarySide, orientation: EdgeOrientation,
                                      fineWidth: Int, fineHeight: Int): TerrainThresholdCounts {
        val firstTerrainMask = first.geometry.terrainFloodMeasurement?.floodedCells
        val secondTerrainMask = second.geometry.terrainFloodMeasurement?.floodedCells
        if ((firstTerrainMask == null) != (secondTerrainMask == null))
            return TerrainThresholdCounts(0, 0, "MISSING_TERRAIN_THRESHOLD_BOUNDARY_MEASUREMENT")
        if (firstTerrainMask == null || secondTerrainMask == null || (!orientation.vertical && !orientation.horizontal))
            return TerrainThresholdCounts(0, 0, null)
        val (a, b) = terrainEdgeSets(first, second, orientation, firstTerrainMask, secondTerrainMask, fineWidth, fineHeight)
        val overlap = a.intersect(b).size
        val symmetricDifference = a.union(b).size - overlap
        return TerrainThresholdCounts(overlap, symmetricDifference,
            if (symmetricDifference > 0) "INCOMPATIBLE_TERRAIN_THRESHOLD_BOUNDARY_WET_INTERVALS:$symmetricDifference" else null)
    }

    /** Edge-adjacent terrain-threshold cell sets for both sides, in the shared-edge coordinate system. */
    private fun terrainEdgeSets(first: BoundarySide, second: BoundarySide, orientation: EdgeOrientation,
                                firstMask: Set<Int>, secondMask: Set<Int>,
                                fineWidth: Int, fineHeight: Int): Pair<Set<Int>, Set<Int>> {
        if (orientation.vertical) {
            fun edgeY(cells: Set<Int>, xCell: Int): Set<Int> = cells.asSequence()
                .filter { it % fineWidth == xCell }.map { it / fineWidth }.toSet()
            val firstAtWest = kotlin.math.abs(first.bounds.maxX - second.bounds.minX) <= 1e-6
            return edgeY(firstMask, if (firstAtWest) fineWidth - 1 else 0) to
                edgeY(secondMask, if (firstAtWest) 0 else fineWidth - 1)
        }
        fun edgeX(cells: Set<Int>, yCell: Int): Set<Int> = cells.asSequence()
            .filter { it / fineWidth == yCell }.map { it % fineWidth }.toSet()
        val firstAtNorth = kotlin.math.abs(first.bounds.maxY - second.bounds.minY) <= 1e-6
        return edgeX(firstMask, if (firstAtNorth) fineHeight - 1 else 0) to
            edgeX(secondMask, if (firstAtNorth) 0 else fineHeight - 1)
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
        val workspace = ShorelineRasterization(wetCells, bounds, width, height, cellSizeM)
        workspace.rasterizeCells(wetSubcellCoverage)
        val segments = workspace.unionBoundarySegments()
        val components = workspace.touchingComponentCount()
        val floodedArea = wetCells.sumOf { wetSubcellCoverage[it] ?: 1.0 } * cellSizeM * cellSizeM
        val shorelineLength = segments.sumOf { kotlin.math.hypot(it.x2M - it.x1M, it.y2M - it.y1M) }
        return RegionalLakeShorelineGeometry(lakeId, surfaceElevationM, wetCells.toSortedSet(),
            wetSubcellCoverage.toSortedMap(), segments, floodedArea, shorelineLength,
            components, workspace.boundaryIntersections,
            rasterizationAreaErrorBoundM2 = rasterizationAreaErrorBoundM2(shorelineLength, cellSizeM),
            fractionalCellPolygons = workspace.polygons.toSortedMap())
    }

    /** Conservative area uncertainty for a cell-edge raster contour at the declared raster size. */
    fun rasterizationAreaErrorBoundM2(shorelineLengthM: Double, cellSizeM: Double): Double {
        require(shorelineLengthM.isFinite() && shorelineLengthM >= 0.0)
        require(cellSizeM.isFinite() && cellSizeM > 0.0)
        val halfDiagonal = cellSizeM * kotlin.math.sqrt(2.0) / 2.0
        return shorelineLengthM * (2.0 * halfDiagonal) + Math.PI * halfDiagonal * halfDiagonal
    }
}

private data class ShoreRect(val x0: Double, val y0: Double, val x1: Double, val y1: Double)
private data class ShoreEdge(val start: Double, val end: Double, val direction: Int)

/**
 * Single-use rasterization workspace for one lake: owns the clipped cell
 * rectangles, their exported polygons and the boundary-intersection count.
 * Edge grouping is keyed by exact double bits (horizontal, fixed coordinate)
 * so coincident edges cancel only when bit-identical.
 */
private class ShorelineRasterization(
    private val wetCells: Set<Int>,
    private val bounds: OwnedRegionBounds,
    private val width: Int,
    private val height: Int,
    private val cellSizeM: Double
) {
    private val rectangles = linkedMapOf<Int, ShoreRect>()
    val polygons = linkedMapOf<Int, List<RegionalShorelinePoint>>()
    var boundaryIntersections = 0
        private set

    private fun wet(x: Int, y: Int) = x in 0 until width && y in 0 until height && y * width + x in wetCells

    fun rasterizeCells(wetSubcellCoverage: Map<Int, Double>) {
        wetCells.sorted().forEach { cell ->
            val rect = clippedRect(cell, wetSubcellCoverage[cell] ?: 1.0)
            rectangles[cell] = rect
            polygons[cell] = listOf(
                RegionalShorelinePoint(rect.x0, rect.y0), RegionalShorelinePoint(rect.x1, rect.y0),
                RegionalShorelinePoint(rect.x1, rect.y1), RegionalShorelinePoint(rect.x0, rect.y1)
            )
            val x = cell % width
            val y = cell / width
            // Every rasterized cell is in wetCells by construction, so the
            // historical membership re-checks reduce to this edge test.
            if (x == 0 || x == width - 1 || y == 0 || y == height - 1) boundaryIntersections++
        }
    }

    private fun clippedRect(cell: Int, coverage: Double): ShoreRect {
        val x = cell % width; val y = cell / width
        val base = ShoreRect(bounds.minX + x * cellSizeM, bounds.minY + y * cellSizeM,
            bounds.minX + (x + 1) * cellSizeM, bounds.minY + (y + 1) * cellSizeM)
        val horizontalNeighbors = (if (wet(x - 1, y)) 1 else 0) + (if (wet(x + 1, y)) 1 else 0)
        val verticalNeighbors = (if (wet(x, y - 1)) 1 else 0) + (if (wet(x, y + 1)) 1 else 0)
        return when {
            coverage >= 1.0 -> base
            horizontalNeighbors >= verticalNeighbors -> horizontalStrip(x, y, base, coverage)
            else -> verticalStrip(x, y, base, coverage)
        }
    }

    private fun horizontalStrip(x: Int, y: Int, base: ShoreRect, coverage: Double): ShoreRect {
        val stripHeight = cellSizeM * coverage
        val startAtTop = wet(x, y + 1) && !wet(x, y - 1)
        return if (startAtTop) ShoreRect(base.x0, base.y1 - stripHeight, base.x1, base.y1)
        else ShoreRect(base.x0, base.y0, base.x1, base.y0 + stripHeight)
    }

    private fun verticalStrip(x: Int, y: Int, base: ShoreRect, coverage: Double): ShoreRect {
        val stripWidth = cellSizeM * coverage
        val startAtRight = wet(x + 1, y) && !wet(x - 1, y)
        return if (startAtRight) ShoreRect(base.x1 - stripWidth, base.y0, base.x1, base.y1)
        else ShoreRect(base.x0, base.y0, base.x0 + stripWidth, base.y1)
    }

    // Build the polygon union boundary: split collinear edges at every endpoint and cancel
    // coincident oppositely directed intervals shared by adjacent clipped polygons.
    fun unionBoundarySegments(): List<RegionalShorelineSegment> {
        val edgeGroups = linkedMapOf<Pair<Boolean, Long>, MutableList<ShoreEdge>>()
        rectangles.values.forEach { r ->
            addEdge(edgeGroups, true, r.y0, r.x0, r.x1)
            addEdge(edgeGroups, false, r.x1, r.y0, r.y1)
            addEdge(edgeGroups, true, r.y1, r.x1, r.x0)
            addEdge(edgeGroups, false, r.x0, r.y1, r.y0)
        }
        val segments = mutableListOf<RegionalShorelineSegment>()
        edgeGroups.forEach { (key, edges) -> segments += groupSegments(key.first, key.second, edges) }
        return segments
    }

    private fun addEdge(edgeGroups: MutableMap<Pair<Boolean, Long>, MutableList<ShoreEdge>>,
                        horizontal: Boolean, fixed: Double, a: Double, b: Double) {
        if (a == b) return
        val direction = if (b > a) 1 else -1
        edgeGroups.getOrPut(horizontal to fixed.toBits()) { mutableListOf() } +=
            ShoreEdge(minOf(a, b), maxOf(a, b), direction)
    }

    private fun groupSegments(horizontal: Boolean, fixedBits: Long, edges: List<ShoreEdge>): List<RegionalShorelineSegment> {
        val fixed = java.lang.Double.longBitsToDouble(fixedBits)
        val breaks = edges.flatMap { listOf(it.start, it.end) }.distinct().sorted()
        val segments = mutableListOf<RegionalShorelineSegment>()
        breaks.zipWithNext().forEach { (a, b) ->
            segmentForInterval(horizontal, fixed, edges, a, b)?.let { segments += it }
        }
        return segments
    }

    private fun segmentForInterval(horizontal: Boolean, fixed: Double, edges: List<ShoreEdge>,
                                   a: Double, b: Double): RegionalShorelineSegment? {
        if (b <= a) return null
        val direction = edges.filter { it.start <= a && it.end >= b }.sumOf { it.direction }
        if (direction == 0) return null
        val from = if (direction > 0) a else b
        val to = if (direction > 0) b else a
        return if (horizontal) RegionalShorelineSegment(from, fixed, to, fixed)
        else RegionalShorelineSegment(fixed, from, fixed, to)
    }

    fun touchingComponentCount(): Int {
        val remaining = wetCells.toMutableSet()
        var components = 0
        while (remaining.isNotEmpty()) {
            components++
            val queue = ArrayDeque<Int>()
            queue += remaining.first().also(remaining::remove)
            while (queue.isNotEmpty()) {
                val c = queue.removeFirst()
                touchingNeighbors(c).forEach { n -> if (removeIfTouching(c, n, remaining)) queue.addLast(n) }
            }
        }
        return components
    }

    private fun touchingNeighbors(c: Int): List<Int> {
        val x = c % width; val y = c / width
        return listOfNotNull((x - 1).takeIf { it >= 0 }?.let { y * width + it },
            (x + 1).takeIf { it < width }?.let { y * width + it },
            (y - 1).takeIf { it >= 0 }?.let { it * width + x },
            (y + 1).takeIf { it < height }?.let { it * width + x })
    }

    private fun removeIfTouching(c: Int, n: Int, remaining: MutableSet<Int>): Boolean {
        if (n !in remaining) return false
        val a = rectangles.getValue(c); val b = rectangles.getValue(n)
        val touching = when {
            n == c - 1 || n == c + 1 ->
                (a.y1.coerceAtMost(b.y1) - a.y0.coerceAtLeast(b.y0)) > 1e-9
            else -> (a.x1.coerceAtMost(b.x1) - a.x0.coerceAtLeast(b.x0)) > 1e-9
        }
        return touching && remaining.remove(n)
    }
}
