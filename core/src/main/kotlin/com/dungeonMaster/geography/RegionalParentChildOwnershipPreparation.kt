package com.dungeonMaster.geography

import kotlin.math.floor

/** Prepared source and anchor ownership across one parent region and its child raster. */
internal data class RegionalParentChildOwnership(
    val bounds: OwnedRegionBounds,
    val cellSizeM: Int,
    val width: Int,
    val height: Int,
    val parentSpacingM: Double,
    val parentRasterSize: Int,
    val parentToChild: IntArray,
    val parentCellByAnchor: IntArray,
    val zoneAnchorByChild: IntArray,
    val regionParentCells: List<Int>,
    val childCellsByAnchor: Map<Int, List<Int>>
) {
    fun childFor(parentCell: Int): Int {
        val px = parentCell % parentRasterSize
        val py = parentCell / parentRasterSize
        val wx = px * parentSpacingM
        val wy = py * parentSpacingM
        val x = floor((wx - bounds.minX) / cellSizeM).toInt().coerceIn(0, width - 1)
        val y = floor((wy - bounds.minY) / cellSizeM).toInt().coerceIn(0, height - 1)
        return y * width + x
    }
}

/** Assigns physical parent sources, route anchors and crossing/lake child ownership. */
internal object RegionalParentChildOwnershipPreparation {
    fun prepare(
        partition: RegionalPartitionResult,
        graph: EffectiveHydrologyGraphV1,
        bounds: OwnedRegionBounds,
        width: Int,
        height: Int,
        cellSizeM: Int,
        parentSpacingM: Double,
        outgoingTransfers: List<PhysicalBoundaryTransfer>,
        incomingTransfers: List<PhysicalBoundaryTransfer>,
        portChildByTransferId: Map<String, Int>
    ): RegionalParentChildOwnership {
        val size = partition.ownership.rasterSize
        val count = width * height
        val parentToChild = IntArray(size * size) { -1 }
        val parentCellByAnchor = IntArray(count) { -1 }
        fun childFor(parentCell: Int): Int {
            val px = parentCell % size
            val py = parentCell / size
            val wx = px * parentSpacingM
            val wy = py * parentSpacingM
            val x = floor((wx - bounds.minX) / cellSizeM).toInt().coerceIn(0, width - 1)
            val y = floor((wy - bounds.minY) / cellSizeM).toInt().coerceIn(0, height - 1)
            return y * width + x
        }
        val regionParentCells = partition.ownership.byCell.indices.filter { partition.ownership.owner(it) == bounds.id }
        if (regionParentCells.isEmpty()) error("Region ${bounds.id} owns no parent cells")
        val zoneAnchorByChild = IntArray(count)
        for (y in 0 until height) for (x in 0 until width) {
            val wx = bounds.minX + (x + .5) * cellSizeM
            val wy = bounds.minY + (y + .5) * cellSizeM
            val nearest = regionParentCells.minBy { parentCell ->
                val dx = parentCell % size * parentSpacingM - wx
                val dy = parentCell / size * parentSpacingM - wy
                dx * dx + dy * dy
            }
            val anchor = childFor(nearest)
            zoneAnchorByChild[y * width + x] = anchor
            parentCellByAnchor[anchor] = nearest
        }
        // Child cells are source-owned by one L0 parent footprint, with an anchored continuation on its graph route.
        for (parentCell in regionParentCells) {
            val anchor = childFor(parentCell)
            zoneAnchorByChild[anchor] = anchor
            parentCellByAnchor[anchor] = parentCell
            parentToChild[parentCell] = anchor
        }
        (outgoingTransfers + incomingTransfers).forEach { transfer ->
            val port = portChildByTransferId.getValue(transfer.id)
            val parent = if (transfer.fromRegion == bounds.id) transfer.fromCell else transfer.toCell
            val anchor = childFor(parent)
            if (port == anchor || zoneAnchorByChild[port] != port) zoneAnchorByChild[port] = anchor
        }
        graph.floodedLakeByCell.toSortedMap().forEach { (parentCell, _) ->
            if (parentCell !in partition.ownership.byCell.indices || partition.ownership.owner(parentCell) != bounds.id) return@forEach
            val lakeChild = childFor(parentCell)
            zoneAnchorByChild[lakeChild] = lakeChild
            if (parentCellByAnchor[lakeChild] < 0) parentCellByAnchor[lakeChild] = parentCell
        }
        val childCellsByAnchor = zoneAnchorByChild.indices.groupBy { zoneAnchorByChild[it] }
        return RegionalParentChildOwnership(bounds, cellSizeM, width, height, parentSpacingM, size,
            parentToChild, parentCellByAnchor, zoneAnchorByChild, regionParentCells, childCellsByAnchor)
    }
}
