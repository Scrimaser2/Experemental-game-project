package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import kotlin.math.floor
import kotlin.math.sqrt

data class AuthoritativeLakeParentFraction(
    val lakeId: String,
    val parentCell: Int,
    val floodedFraction: Double,
    val physicalAreaM2: Double,
    val centerX_M: Double,
    val centerY_M: Double,
    val ownerRegion: RegionId
)

data class RegionalLakeFootprintFragment(
    val lakeId: String,
    val floodedCoverageByL1Cell: Map<Int, Double>,
    val authoritativeParentFractions: Map<Int, Double>,
    val physicalParentCells: Set<Int>,
    val parentCellOwnership: Map<Int, RegionId>,
    val authoritativeFloodedAreaM2: Double,
    val refinedFloodedAreaM2: Double,
    val absoluteAreaDiscrepancyM2: Double,
    val relativeAreaDiscrepancy: Double,
    val connectedComponents: Int,
    val fractionalShorelineCellCount: Int,
    val regionBoundaryIntersectionCount: Int,
    val geometryValid: Boolean
)

/** Deterministic conservative mapping of parent flooded fractions onto the fixed regional L1 grid. */
object RegionalLakeFootprintRefiner {
    fun refine(
        parentFractions: List<AuthoritativeLakeParentFraction>,
        bounds: OwnedRegionBounds,
        width: Int,
        height: Int,
        cellSizeM: Int
    ): Map<String, RegionalLakeFootprintFragment> {
        require(width > 0 && height > 0 && cellSizeM > 0)
        require(kotlin.math.abs(bounds.maxX - bounds.minX - width * cellSizeM) <= 1e-6)
        require(kotlin.math.abs(bounds.maxY - bounds.minY - height * cellSizeM) <= 1e-6)
        val grouped = intersectingParentsByLake(parentFractions, bounds)
        return grouped.mapNotNull { (lakeId, cells) ->
            val accumulator = LakeCoverageAccumulator(width, height, cellSizeM, bounds)
            val duplicateParents = cells.groupingBy { it.parentCell }.eachCount().filterValues { it > 1 }.keys
            require(duplicateParents.isEmpty()) { "Duplicate parent footprints for $lakeId: ${duplicateParents.sorted()}" }
            cells.sortedBy { it.parentCell }.forEach { parent -> accumulator.addParent(parent, lakeId) }
            val fragment = accumulator.summarize(lakeId)
            if (fragment == null) null else lakeId to fragment
        }.toMap()
    }

    /** Validates one parent entry; called by both the intersection filter and accumulation. */
    private fun validateParentFraction(parent: AuthoritativeLakeParentFraction, expectedLakeId: String? = null) {
        if (expectedLakeId == null) {
            require(parent.floodedFraction.isFinite() && parent.floodedFraction in 0.0..1.0)
        } else {
            require(parent.lakeId == expectedLakeId && parent.floodedFraction.isFinite() && parent.floodedFraction in 0.0..1.0)
        }
        require(parent.physicalAreaM2.isFinite() && parent.physicalAreaM2 > 0.0)
        require(parent.centerX_M.isFinite() && parent.centerY_M.isFinite())
    }

    private fun intersectsRegion(parent: AuthoritativeLakeParentFraction, bounds: OwnedRegionBounds): Boolean {
        if (parent.floodedFraction == 0.0) return false
        val side = sqrt(parent.physicalAreaM2)
        return parent.centerX_M + side / 2.0 > bounds.minX && parent.centerX_M - side / 2.0 < bounds.maxX &&
            parent.centerY_M + side / 2.0 > bounds.minY && parent.centerY_M - side / 2.0 < bounds.maxY
    }

    // Keep only positive-area parent squares that physically intersect this region.
    // Otherwise mapValues emits empty "ghost" fragments for every lake in the
    // global inventory, even when that lake is nowhere near these bounds.
    private fun intersectingParentsByLake(
        parentFractions: List<AuthoritativeLakeParentFraction>,
        bounds: OwnedRegionBounds
    ): Map<String, List<AuthoritativeLakeParentFraction>> = parentFractions.filter { parent ->
        validateParentFraction(parent)
        intersectsRegion(parent, bounds)
    }.groupBy { it.lakeId }.toSortedMap()

    private data class ClippedSquare(val minX: Double, val maxX: Double, val minY: Double, val maxY: Double)

    /**
     * Single-use accumulation workspace for one lake: clipped parent areas,
     * per-L1-cell coverage, and the published parent ownership/fraction maps.
     * Parents are added in parent-cell order, so the floating-point coverage
     * sums follow the established order.
     */
    private class LakeCoverageAccumulator(
        private val width: Int,
        private val height: Int,
        private val cellSizeM: Int,
        private val bounds: OwnedRegionBounds
    ) {
        private val coverageArea = DoubleArray(width * height)
        private var authoritativeArea = 0.0
        private val physicalParents = linkedSetOf<Int>()
        private val parentOwners = linkedMapOf<Int, RegionId>()
        private val parentFractions = linkedMapOf<Int, Double>()

        fun addParent(parent: AuthoritativeLakeParentFraction, lakeId: String) {
            validateParentFraction(parent, lakeId)
            if (parent.floodedFraction == 0.0) return
            val square = clippedSquare(parent) ?: return
            physicalParents += parent.parentCell
            parentOwners[parent.parentCell] = parent.ownerRegion
            parentFractions[parent.parentCell] = parent.floodedFraction
            authoritativeArea += (square.maxX - square.minX) * (square.maxY - square.minY) * parent.floodedFraction
            val startX = floor((square.minX - bounds.minX) / cellSizeM).toInt().coerceIn(0, width - 1)
            val endX = floor((square.maxX - bounds.minX - 1e-10) / cellSizeM).toInt().coerceIn(0, width - 1)
            val startY = floor((square.minY - bounds.minY) / cellSizeM).toInt().coerceIn(0, height - 1)
            val endY = floor((square.maxY - bounds.minY - 1e-10) / cellSizeM).toInt().coerceIn(0, height - 1)
            for (y in startY..endY) for (x in startX..endX) {
                val overlapX = (minOf(square.maxX, bounds.minX + (x + 1) * cellSizeM) - maxOf(square.minX, bounds.minX + x * cellSizeM)).coerceAtLeast(0.0)
                val overlapY = (minOf(square.maxY, bounds.minY + (y + 1) * cellSizeM) - maxOf(square.minY, bounds.minY + y * cellSizeM)).coerceAtLeast(0.0)
                coverageArea[y * width + x] += overlapX * overlapY * parent.floodedFraction
            }
        }

        private fun clippedSquare(parent: AuthoritativeLakeParentFraction): ClippedSquare? {
            val side = sqrt(parent.physicalAreaM2)
            val minX = maxOf(bounds.minX, parent.centerX_M - side / 2.0)
            val maxX = minOf(bounds.maxX, parent.centerX_M + side / 2.0)
            val minY = maxOf(bounds.minY, parent.centerY_M - side / 2.0)
            val maxY = minOf(bounds.maxY, parent.centerY_M + side / 2.0)
            if (maxX <= minX || maxY <= minY) return null
            return ClippedSquare(minX, maxX, minY, maxY)
        }

        fun summarize(lakeId: String): RegionalLakeFootprintFragment? {
            val cellArea = cellSizeM.toDouble() * cellSizeM
            val coverage = coverageArea.indices.filter { coverageArea[it] > 0.0 }
                .associateWith { coverageArea[it] / cellArea }
            val refinedArea = coverage.values.sum() * cellArea
            val discrepancy = kotlin.math.abs(authoritativeArea - refinedArea)
            val relative = discrepancy / authoritativeArea.coerceAtLeast(1.0)
            val wetCells = coverage.keys
            val components = countComponents(wetCells, width, height)
            val fractional = coverage.values.count { it > 1e-12 && it < 1.0 - 1e-12 }
            val boundaryIntersections = coverage.keys.count { cell ->
                cell % width == 0 || cell % width == width - 1 || cell / width == 0 || cell / width == height - 1
            }
            val coverageValid = coverage.values.all { it.isFinite() && it > 0.0 && it <= 1.0 + 1e-9 }
            if (coverage.isEmpty()) return null
            return RegionalLakeFootprintFragment(lakeId, coverage, parentFractions, physicalParents, parentOwners,
                authoritativeArea, refinedArea, discrepancy, relative,
                components, fractional, boundaryIntersections, coverageValid && relative <= 1e-9)
        }
    }
}

private fun countComponents(cells: Set<Int>, width: Int, height: Int): Int {
    val remaining = cells.toMutableSet()
    var components = 0
    while (remaining.isNotEmpty()) {
        components++
        val queue = ArrayDeque<Int>()
        val start = remaining.first()
        remaining.remove(start)
        queue += start
        while (queue.isNotEmpty()) {
            val cell = queue.removeFirst()
            val x = cell % width; val y = cell / width
            val neighbors = listOfNotNull(
                (x - 1).takeIf { it >= 0 }?.let { y * width + it },
                (x + 1).takeIf { it < width }?.let { y * width + it },
                (y - 1).takeIf { it >= 0 }?.let { it * width + x },
                (y + 1).takeIf { it < height }?.let { it * width + x }
            )
            neighbors.filter { remaining.remove(it) }.forEach(queue::addLast)
        }
    }
    return components
}
