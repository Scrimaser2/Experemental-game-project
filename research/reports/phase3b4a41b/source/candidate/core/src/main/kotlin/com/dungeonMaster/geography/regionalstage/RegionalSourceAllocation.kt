package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

import kotlin.math.floor

/**
 * Owns the newly allocated regional source buffers. The caller retains them for the duration
 * of generation and publishes only the immutable maps/sets copied into the final result.
 */
internal data class RegionalAllocatedSources(
    val precipitationM3PerYear: DoubleArray,
    val lossesM3PerYear: DoubleArray,
    val localNetRunoffM3PerYear: DoubleArray,
    val physicalSourceParentsByChild: Array<LinkedHashSet<Int>>,
    val physicalTermsByChildParent: Array<LinkedHashMap<Int, DoubleArray>>
)

/** Fixed mapping parameters shared by one region allocation; dimensions and spacing are immutable. */
internal data class RegionalSourceGrid(
    val bounds: OwnedRegionBounds,
    val width: Int,
    val height: Int,
    val childSizeM: Int,
    val parentSpacingM: Double,
    val parentSize: Int
)

/** Explicit request contract for physical source allocation. The child mapping array is call-owned. */
internal data class RegionalSourceAllocationInput(
    val count: Int,
    val physicalInventory: List<PhysicalCellInventory>,
    val ownership: RegionOwnership,
    val region: RegionId,
    val parentToChild: IntArray,
    val childCellsByAnchor: Map<Int, List<Int>>,
    val grid: RegionalSourceGrid
)

/** Allocates the authoritative parent-cell land terms over the owned L1 child footprints. */
internal class RegionalSourceAllocation {
    fun allocate(input: RegionalSourceAllocationInput): RegionalAllocatedSources {
        val grid = input.grid
        val precipitation = DoubleArray(input.count)
        val losses = DoubleArray(input.count)
        val localRunoff = DoubleArray(input.count)
        val physicalSourceParentsByChild = Array(input.count) { linkedSetOf<Int>() }
        val physicalTermsByChildParent = Array(input.count) { linkedMapOf<Int, DoubleArray>() }
        for (item in input.physicalInventory) {
            if (input.ownership.owner(item.cell) != input.region) continue
            input.parentToChild[item.cell] = childFor(item.cell, grid)
            val child = input.parentToChild[item.cell]
            val physicalTerms = PhysicalWaterTermSplitter.split(item)
            val ownedChildren = input.childCellsByAnchor[child].orEmpty()
            val weights = footprintWeights(
                item, child, ownedChildren, grid
            )
            val allocatedTerms = PhysicalWaterTermSplitter.allocate(physicalTerms, weights)
            weights.forEach { (childCell, _) ->
                val allocated = allocatedTerms.getValue(childCell)
                precipitation[childCell] += allocated.landPrecipitationM3PerYear
                losses[childCell] += allocated.landLossesM3PerYear
                localRunoff[childCell] += allocated.landNetRunoffM3PerYear
                if (allocated.landPrecipitationM3PerYear > 0.0) physicalSourceParentsByChild[childCell] += item.cell
                val terms = physicalTermsByChildParent[childCell].getOrPut(item.cell) { DoubleArray(2) }
                terms[0] += allocated.landPrecipitationM3PerYear
                terms[1] += allocated.landLossesM3PerYear
            }
        }
        // Preserve the generator's historical cancellation rule: only erase tiny negative
        // floating point cancellation; materially negative runoff remains visible.
        localRunoff.indices.forEach { child ->
            if (localRunoff[child] < 0.0 && localRunoff[child] >= -1e-9) localRunoff[child] = 0.0
        }
        return RegionalAllocatedSources(precipitation, losses, localRunoff, physicalSourceParentsByChild, physicalTermsByChildParent)
    }

    private fun childFor(
        parentCell: Int, grid: RegionalSourceGrid
    ): Int {
        val px = parentCell % grid.parentSize
        val py = parentCell / grid.parentSize
        val wx = px * grid.parentSpacingM
        val wy = py * grid.parentSpacingM
        val x = floor((wx - grid.bounds.minX) / grid.childSizeM).toInt().coerceIn(0, grid.width - 1)
        val y = floor((wy - grid.bounds.minY) / grid.childSizeM).toInt().coerceIn(0, grid.height - 1)
        return y * grid.width + x
    }

    private fun footprintWeights(
        item: PhysicalCellInventory, fallbackChild: Int, ownedChildren: List<Int>, grid: RegionalSourceGrid
    ): List<Pair<Int, Double>> {
        val bounds = grid.bounds
        val width = grid.width
        val height = grid.height
        val childSizeM = grid.childSizeM
        val side = kotlin.math.sqrt(item.physicalAreaM2).takeIf { it.isFinite() && it > 0.0 } ?: grid.parentSpacingM
        val centerX = item.cell % grid.parentSize * grid.parentSpacingM
        val centerY = item.cell / grid.parentSize * grid.parentSpacingM
        val minX = maxOf(bounds.minX, centerX - side / 2.0)
        val maxX = minOf(bounds.maxX, centerX + side / 2.0)
        val minY = maxOf(bounds.minY, centerY - side / 2.0)
        val maxY = minOf(bounds.maxY, centerY + side / 2.0)
        if (maxX <= minX || maxY <= minY) return listOf(fallbackChild to 1.0)
        val startX = floor((minX - bounds.minX) / childSizeM).toInt().coerceIn(0, width - 1)
        val endX = floor((maxX - bounds.minX - 1e-9) / childSizeM).toInt().coerceIn(0, width - 1)
        val startY = floor((minY - bounds.minY) / childSizeM).toInt().coerceIn(0, height - 1)
        val endY = floor((maxY - bounds.minY - 1e-9) / childSizeM).toInt().coerceIn(0, height - 1)
        val allowed = ownedChildren.toHashSet()
        val overlaps = mutableListOf<Pair<Int, Double>>()
        for (y in startY..endY) for (x in startX..endX) {
            val child = y * width + x
            if (child !in allowed) continue
            val overlapX = (minOf(maxX, bounds.minX + (x + 1) * childSizeM) - maxOf(minX, bounds.minX + x * childSizeM)).coerceAtLeast(0.0)
            val overlapY = (minOf(maxY, bounds.minY + (y + 1) * childSizeM) - maxOf(minY, bounds.minY + y * childSizeM)).coerceAtLeast(0.0)
            val overlap = overlapX * overlapY
            if (overlap > 0.0) overlaps += child to overlap
        }
        val total = overlaps.sumOf { it.second }
        if (total <= 0.0) {
            if (ownedChildren.isEmpty()) return listOf(fallbackChild to 1.0)
            val equalWeight = 1.0 / ownedChildren.size
            return ownedChildren.map { it to equalWeight }
        }
        return overlaps.map { it.first to (it.second / total) }
    }
}
