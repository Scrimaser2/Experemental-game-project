package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Read-only dependencies shared by the two parent-route embedding passes. */
internal data class RegionalParentRoutingContext(
    val input: RegionalRoutingInput,
    val workspace: RegionalRoutingWorkspace,
    val pathSearch: RegionalConflictAwarePathSearch,
    val routeEmbedder: RegionalRouteEmbedder,
    val graph: EffectiveHydrologyGraphV1,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val regionParentCells: List<Int>,
    val lakeIdByTerminalChild: Map<Int, String>
)

/** Applies parent D8 routes first, then repairs anchors that collapsed onto one child cell. */
internal class RegionalParentRouteEmbedder(private val context: RegionalParentRoutingContext) {
    fun embed(initialConflict: String?): String? {
        val d8Conflict = RegionalParentD8RouteEmbedder(context).embed(initialConflict)
        return RegionalCollapsedAnchorEmbedder(context).embed(d8Conflict)
    }
}

private class RegionalParentD8RouteEmbedder(private val context: RegionalParentRoutingContext) {
    private val input = context.input
    private val workspace = context.workspace
    private val routeEmbedder = context.routeEmbedder
    private val graph = context.graph

    fun embed(initialConflict: String?): String? {
        var conflict = initialConflict
        val effectiveFlowByParent = graph.edges.asSequence().filter { it.parentCell != null }
            .groupBy { it.parentCell!! }.mapValues { (_, edges) -> edges.maxOfOrNull { it.annualVolumeM3 } ?: 0.0 }
        context.regionParentCells.forEach { parentCell ->
            conflict = embedParentCell(parentCell, effectiveFlowByParent, conflict)
        }
        return conflict
    }

    private fun embedParentCell(
        parentCell: Int,
        effectiveFlowByParent: Map<Int, Double>,
        conflict: String?
    ): String? {
        val fromChild = childFor(parentCell)
        val size = input.parentSize
        if (!input.landMask[parentCell / size][parentCell % size]) return markTerminal(parentCell, fromChild, conflict)
        if (graph.floodedLakeByCell.containsKey(parentCell)) return conflict
        val nextParent = input.parentReceiver[parentCell]
        if (nextParent !in input.parentReceiver.indices) return markTerminal(parentCell, fromChild, conflict)
        if (graph.floodedLakeByCell.containsKey(nextParent)) return embedLakeInflow(parentCell, nextParent, fromChild, conflict)
        if (input.ownership.owner(nextParent) != input.bounds.id ||
            !input.landMask[nextParent / size][nextParent % size]
        ) return markTerminal(parentCell, fromChild, conflict)
        return embedLandEdge(parentCell, nextParent, fromChild, effectiveFlowByParent, conflict)
    }

    private fun markTerminal(parentCell: Int, child: Int, conflict: String?): String? {
        if (context.outgoingTransfers.none { it.fromCell == parentCell }) workspace.terminals += child
        return conflict
    }

    private fun embedLakeInflow(
        parentCell: Int,
        nextParent: Int,
        fromChild: Int,
        conflict: String?
    ): String? {
        if (input.ownership.owner(nextParent) != input.bounds.id) return markTerminal(parentCell, fromChild, conflict)
        val lakeChild = childFor(nextParent)
        if (fromChild == lakeChild) return conflict
        if (workspace.expectedTerminalByChild[fromChild] != lakeChild ||
            workspace.expectedTerminalByChild[lakeChild] != lakeChild
        ) return "Parent route $parentCell->$nextParent does not terminate at its authoritative lake child"
        routeEmbedder.connectPath(fromChild, lakeChild, lakeChild, "lake-inflow:$parentCell:$nextParent")
        return routeEmbedder.failureMessage ?: conflict
    }

    private fun embedLandEdge(
        parentCell: Int,
        nextParent: Int,
        fromChild: Int,
        effectiveFlowByParent: Map<Int, Double>,
        conflict: String?
    ): String? {
        val toChild = childFor(nextParent)
        if (fromChild == toChild) return conflict
        val destination = workspace.expectedTerminalByChild[fromChild]
        if (destination != workspace.expectedTerminalByChild[toChild])
            return "Parent edge $parentCell->$nextParent changes authoritative terminal destination"
        val path = destinationPreservingPath(fromChild, toChild, destination) ?:
            return "No destination-preserving child path for parent edge $parentCell->$nextParent"
        return applyParentPath(path, destination, effectiveFlowByParent[parentCell] ?: 0.0, conflict)
    }

    private fun destinationPreservingPath(start: Int, end: Int, destination: Int): IntArray? {
        val direct = RegionalRouteLineBuilder.childLine(start, end, input.width)
        if (isCompatible(direct, destination)) return direct
        val path = pathSearch(start, end, destination, workspace.expectedTerminalByChild)
        return path ?: if (destination in context.lakeIdByTerminalChild) {
            pathSearch(start, destination, destination, workspace.expectedTerminalByChild)
        } else null
    }

    private fun isCompatible(path: IntArray, destination: Int): Boolean =
        path.all { workspace.expectedTerminalByChild[it] == destination } &&
            path.asList().zipWithNext().all { (from, to) ->
                workspace.mandatoryDownstream[from] == null || workspace.mandatoryDownstream[from] == to
            }

    private fun pathSearch(start: Int, end: Int, destination: Int, destinations: IntArray): IntArray? =
        context.pathSearch.findPath(start, end, destination, destinations, input, workspace)

    private fun applyParentPath(path: IntArray, destination: Int, flow: Double, conflict: String?): String? {
        var result = conflict
        path.asList().zipWithNext().forEach { (from, to) ->
            val previous = workspace.mandatoryDownstream.putIfAbsent(from, to)
            if (previous != null && previous != to && workspace.expectedTerminalByChild[previous] != destination)
                result = "Incompatible mandatory corridor at L1 cell $from"
            if (flow >= input.riverThresholdM3PerYear) {
                workspace.inheritedRiverCells += from
                workspace.inheritedRiverCells += to
            }
        }
        return result
    }

    private fun childFor(parentCell: Int): Int {
        val x0 = (parentCell % input.parentSize) * input.parentSpacingM
        val y0 = (parentCell / input.parentSize) * input.parentSpacingM
        val x = kotlin.math.floor((x0 - input.bounds.minX) / input.cellSizeM).toInt().coerceIn(0, input.width - 1)
        val y = kotlin.math.floor((y0 - input.bounds.minY) / input.cellSizeM).toInt().coerceIn(0, input.height - 1)
        return y * input.width + x
    }
}
