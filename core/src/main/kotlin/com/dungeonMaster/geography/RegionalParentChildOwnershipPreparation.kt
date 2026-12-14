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
    fun prepare(input: RegionalParentChildOwnershipInput): RegionalParentChildOwnership =
        RegionalParentChildOwnershipBuilder(input).prepare()
}

internal data class RegionalParentChildOwnershipInput(
    val partition: RegionalPartitionResult,
    val graph: EffectiveHydrologyGraphV1,
    val bounds: OwnedRegionBounds,
    val width: Int,
    val height: Int,
    val cellSizeM: Int,
    val parentSpacingM: Double,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val incomingTransfers: List<PhysicalBoundaryTransfer>,
    val portChildByTransferId: Map<String, Int>
)

/** Owns source and anchor assignment buffers for a single region child raster. */
private class RegionalParentChildOwnershipBuilder(private val input: RegionalParentChildOwnershipInput) {
    private val size = input.partition.ownership.rasterSize
    private val count = input.width * input.height
    private val parentToChild = IntArray(size * size) { -1 }
    private val parentCellByAnchor = IntArray(count) { -1 }
    private val zoneAnchorByChild = IntArray(count)
    private val regionParentCells = input.partition.ownership.byCell.indices.filter {
        input.partition.ownership.owner(it) == input.bounds.id
    }

    fun prepare(): RegionalParentChildOwnership {
        if (regionParentCells.isEmpty()) error("Region ${input.bounds.id} owns no parent cells")
        assignNearestAnchors()
        assignParentAnchors()
        assignTransferAnchors()
        assignLakeAnchors()
        val childCellsByAnchor = zoneAnchorByChild.indices.groupBy { zoneAnchorByChild[it] }
        return RegionalParentChildOwnership(input.bounds, input.cellSizeM, input.width, input.height,
            input.parentSpacingM, size, parentToChild, parentCellByAnchor, zoneAnchorByChild,
            regionParentCells, childCellsByAnchor)
    }

    private fun childFor(parentCell: Int): Int {
        val px = parentCell % size
        val py = parentCell / size
        val wx = px * input.parentSpacingM
        val wy = py * input.parentSpacingM
        val x = floor((wx - input.bounds.minX) / input.cellSizeM).toInt().coerceIn(0, input.width - 1)
        val y = floor((wy - input.bounds.minY) / input.cellSizeM).toInt().coerceIn(0, input.height - 1)
        return y * input.width + x
    }

    private fun assignNearestAnchors() {
        for (y in 0 until input.height) for (x in 0 until input.width) {
            val wx = input.bounds.minX + (x + .5) * input.cellSizeM
            val wy = input.bounds.minY + (y + .5) * input.cellSizeM
            val nearest = regionParentCells.minBy { parentCell ->
                val dx = parentCell % size * input.parentSpacingM - wx
                val dy = parentCell / size * input.parentSpacingM - wy
                dx * dx + dy * dy
            }
            val anchor = childFor(nearest)
            zoneAnchorByChild[y * input.width + x] = anchor
            parentCellByAnchor[anchor] = nearest
        }
    }

    private fun assignParentAnchors() {
        // Child cells are source-owned by one L0 parent footprint, with an anchored continuation on its graph route.
        for (parentCell in regionParentCells) {
            val anchor = childFor(parentCell)
            zoneAnchorByChild[anchor] = anchor
            parentCellByAnchor[anchor] = parentCell
            parentToChild[parentCell] = anchor
        }
    }

    private fun assignTransferAnchors() {
        (input.outgoingTransfers + input.incomingTransfers).forEach { transfer ->
            val port = input.portChildByTransferId.getValue(transfer.id)
            val parent = if (transfer.fromRegion == input.bounds.id) transfer.fromCell else transfer.toCell
            val anchor = childFor(parent)
            if (port == anchor || zoneAnchorByChild[port] != port) zoneAnchorByChild[port] = anchor
        }
    }

    private fun assignLakeAnchors() {
        input.graph.floodedLakeByCell.toSortedMap().forEach { (parentCell, _) ->
            if (parentCell !in input.partition.ownership.byCell.indices ||
                input.partition.ownership.owner(parentCell) != input.bounds.id) return@forEach
            val lakeChild = childFor(parentCell)
            zoneAnchorByChild[lakeChild] = lakeChild
            if (parentCellByAnchor[lakeChild] < 0) parentCellByAnchor[lakeChild] = parentCell
        }
    }
}
