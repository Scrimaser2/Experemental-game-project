package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

private data class ParentAnchorTarget(val child: Int, val transfer: PhysicalBoundaryTransfer?)
private data class AnchorRoute(val target: Int, val path: IntArray)
private data class AnchorRouteResolution(val route: AnchorRoute?, val conflict: String?)

/** Restores a receiver for L0 route anchors that collapsed onto an L1 child cell. */
internal class RegionalCollapsedAnchorEmbedder(
    private val context: RegionalParentRoutingContext
) {
    private val input = context.input
    private val workspace = context.workspace
    private val graph = context.graph
    private val pathSearch = context.pathSearch
    private val lakeIdByTerminalChild = context.lakeIdByTerminalChild
    private val incomingTransfers = context.outgoingTransfers

    fun embed(initialConflict: String?): String? {
        var conflict = initialConflict
        workspace.zoneAnchorByChild.distinct().forEach { anchor ->
            conflict = embedAnchor(anchor, conflict)
        }
        return conflict
    }

    private fun embedAnchor(anchor: Int, conflict: String?): String? {
        if (anchor in workspace.terminals || workspace.mandatoryDownstream.containsKey(anchor)) return conflict
        val target = resolveTarget(anchor) ?: return conflict
        val destination = workspace.expectedTerminalByChild[anchor]
        val resolution = resolveRoute(anchor, target, destination, conflict)
        val route = resolution.route ?: return failureDiagnostic(anchor, target.child, destination)
        route.path.asList().zipWithNext().forEach { (from, to) ->
            workspace.mandatoryDownstream.putIfAbsent(from, to)
        }
        return resolution.conflict
    }

    private fun resolveTarget(anchor: Int): ParentAnchorTarget? {
        var parent = input.parentCellByAnchor[anchor]
        if (parent !in input.parentReceiver.indices) return null
        val seen = hashSetOf<Int>()
        var targetChild: Int? = null
        var targetTransfer: PhysicalBoundaryTransfer? = null
        while (parent in input.parentReceiver.indices && seen.add(parent)) {
            val next = input.parentReceiver[parent]
            if (isRegionExit(parent, next)) {
                targetTransfer = context.outgoingTransfers.firstOrNull { it.fromCell == parent }
                targetChild = targetTransfer?.let { workspace.portChildByTransferId[it.id] }
                    ?: input.parentToChild[parent].takeIf { it in workspace.terminals }
                break
            }
            if (graph.floodedLakeByCell[next]?.removePrefix("lake-node:") != null) {
                targetChild = workspace.expectedTerminalByAnchor[anchor] ?: childFor(next)
                break
            }
            val nextChild = childFor(next)
            if (nextChild != anchor) {
                targetChild = nextChild
                break
            }
            parent = next
        }
        return targetChild?.let { ParentAnchorTarget(it, targetTransfer) }
    }

    private fun isRegionExit(parent: Int, next: Int): Boolean =
        !input.landMask[parent / input.parentSize][parent % input.parentSize] ||
            next !in input.parentReceiver.indices || input.ownership.owner(next) != input.bounds.id ||
            !input.landMask[next / input.parentSize][next % input.parentSize]

    private fun resolveRoute(
        anchor: Int,
        target: ParentAnchorTarget,
        destination: Int,
        initialConflict: String?
    ): AnchorRouteResolution {
        var conflict = initialConflict
        var route = directOrSearchPath(anchor, target.child, destination)
        if (route == null) {
            val relaxed = relaxedDestinations(destination)
            val protected = protectedMandatory(target.child)
            val path = pathSearch(anchor, target.child, destination, relaxed)
            if (path != null) route = AnchorRoute(target.child, path)
            if (route == null && target.transfer != null) {
                route = relocateBoundaryPort(anchor, target.child, destination, target.transfer, relaxed, protected)
                conflict = clearResolvedBoundaryConflict(target.transfer, conflict)
            }
            if (route == null) route = alternateLakeEntry(anchor, target.child, destination, relaxed, protected)
            if (route != null) prepareAnchorPath(anchor, route, destination)
        }
        return AnchorRouteResolution(route, conflict)
    }

    private fun directOrSearchPath(anchor: Int, target: Int, destination: Int): AnchorRoute? {
        val line = RegionalRouteLineBuilder.childLine(anchor, target, input.width)
        val compatible = line.all { workspace.expectedTerminalByChild[it] == destination } &&
            line.asList().zipWithNext().all { (from, to) ->
                workspace.mandatoryDownstream[from] == null || workspace.mandatoryDownstream[from] == to
            }
        val path = if (compatible) line else pathSearch(anchor, target, destination, workspace.expectedTerminalByChild)
        return path?.let { AnchorRoute(target, it) }
    }

    private fun relaxedDestinations(destination: Int): IntArray {
        val relaxed = workspace.expectedTerminalByChild.copyOf()
        for (cell in relaxed.indices) {
            if (cell !in workspace.terminals && workspace.physicalSourceParentsByChild[cell].isEmpty() &&
                workspace.localRunoff[cell] == 0.0 && workspace.imported[cell] == null
            ) relaxed[cell] = destination
        }
        return relaxed
    }

    private fun protectedMandatory(target: Int): Map<Int, Int> =
        workspace.mandatoryDownstream.filter { (cell, _) ->
            cell in workspace.terminals || workspace.physicalSourceParentsByChild[cell].isNotEmpty() ||
                workspace.localRunoff[cell] != 0.0 || workspace.imported[cell] != null || cell == target
        }

    private fun relocateBoundaryPort(
        anchor: Int,
        target: Int,
        destination: Int,
        transfer: PhysicalBoundaryTransfer,
        relaxed: IntArray,
        protected: Map<Int, Int>
    ): AnchorRoute? {
        val portId = "${transfer.id}#crossing:0"
        val port = input.spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
        if (!canRelocateTerminal(transfer, target)) return null
        val excluded = excludedRelocationCells(portId, transfer, target)
        val candidates = SpatialTransferProjector.boundaryCellCandidates(
            port, input.bounds, input.width, input.height, input.cellSizeM, excluded,
            maximumDistanceInCells = 4.0
        ).filter { it != target }
        for (candidate in candidates) {
            val candidateDestinations = relaxed.copyOf()
            candidateDestinations[candidate] = destination
            val fixedForRelocation = protected.filterKeys { it != target }
            val candidatePath = pathSearch(anchor, candidate, destination, candidateDestinations, fixedForRelocation)
                ?: continue
            workspace.relocateParentTerminal(
                target, candidate, portId, transfer.id, transfer.annualVolumeM3, input.width
            )
            return AnchorRoute(candidate, candidatePath)
        }
        return null
    }

    private fun canRelocateTerminal(transfer: PhysicalBoundaryTransfer, target: Int): Boolean {
        val oldVolume = workspace.expectedByTerminal[target] ?: return false
        return workspace.portChildByTransferId[transfer.id] == target &&
            kotlin.math.abs(oldVolume - transfer.annualVolumeM3) <= 1.0 &&
            workspace.localRunoff[target] == 0.0 && workspace.imported[target] == null &&
            workspace.portChildByTransferId.none { (id, cell) -> id != transfer.id && cell == target }
    }

    private fun excludedRelocationCells(
        portId: String,
        transfer: PhysicalBoundaryTransfer,
        target: Int
    ): Set<Int> = (0 until workspace.expectedTerminalByChild.size).filterTo(hashSetOf()) { cell ->
        val sourceConflict = workspace.localRunoff[cell] > 0.0 &&
            workspace.physicalSourceParentsByChild[cell].any { sourceParent ->
                workspace.expectedTerminalByAnchor[input.parentToChild[sourceParent]] != target
            }
        val claimedElsewhere = workspace.crossingChild.any { (crossing, assigned) ->
            crossing != portId && assigned == cell
        }
        sourceConflict || claimedElsewhere || workspace.imported[cell] != null ||
            (cell in workspace.terminals && cell != target)
    }

    private fun clearResolvedBoundaryConflict(
        transfer: PhysicalBoundaryTransfer,
        conflict: String?
    ): String? = if (conflict == "No destination-preserving path for boundary port ${transfer.id}" ||
        conflict == "Boundary connector ${transfer.id} crosses authoritative destination zones"
    ) null else conflict

    private fun alternateLakeEntry(
        anchor: Int,
        target: Int,
        destination: Int,
        relaxed: IntArray,
        protected: Map<Int, Int>
    ): AnchorRoute? {
        val lakeId = lakeIdByTerminalChild[target] ?: return null
        val alternateEntries = lakeIdByTerminalChild.filterValues { it == lakeId }.keys
            .filter { it != target }.sorted()
        for (entry in alternateEntries) {
            val destinations = relaxed.copyOf()
            destinations[entry] = destination
            val candidatePath = pathSearch(anchor, entry, destination, destinations, protected)
            if (candidatePath != null) return AnchorRoute(entry, candidatePath)
        }
        return null
    }

    private fun prepareAnchorPath(anchor: Int, route: AnchorRoute, destination: Int) {
        route.path.asList().zipWithNext().forEach { (from, _) ->
            if (workspace.physicalSourceParentsByChild[from].isEmpty() && workspace.localRunoff[from] == 0.0 &&
                workspace.imported[from] == null && from !in workspace.terminals
            ) workspace.mandatoryDownstream.remove(from)
        }
        route.path.forEach { cell ->
            if (workspace.physicalSourceParentsByChild[cell].isEmpty() &&
                workspace.localRunoff[cell] == 0.0 && workspace.imported[cell] == null
            ) {
                workspace.zoneAnchorByChild[cell] = anchor
                workspace.expectedTerminalByChild[cell] = destination
                workspace.boundaryPathDestination[cell] = destination
            }
        }
    }

    private fun pathSearch(
        start: Int,
        end: Int,
        destination: Int,
        destinations: IntArray,
        fixedEdges: Map<Int, Int> = workspace.mandatoryDownstream
    ): IntArray? = context.pathSearch.findPath(start, end, destination, destinations, input, workspace, fixedEdges)

    private fun failureDiagnostic(anchor: Int, target: Int, destination: Int): String {
        val chain = parentChain(anchor)
        val blocked = RegionalRouteLineBuilder.childLine(anchor, target, input.width).filter { child ->
            workspace.expectedTerminalByChild[child] != destination || child in workspace.terminals ||
                workspace.mandatoryDownstream[child] != null
        }.joinToString(";") { child ->
            "$child(term=${workspace.expectedTerminalByChild[child]},terminal=${child in workspace.terminals}," +
                "next=${workspace.mandatoryDownstream[child] ?: -1})"
        }
        return "Collapsed L0 receiver chain from anchor $anchor has no destination-preserving L1 path; " +
            "parentStart=${input.parentCellByAnchor[anchor]},target=$target,destination=$destination," +
            "parentChain=$chain,blockedDirectLine=$blocked," +
            "anchorNeighbors=${neighborReport(anchor)},targetNeighbors=${neighborReport(target)}," +
            "pathSearch=${workspace.lastPathSearchDiagnostic}"
    }

    private fun parentChain(anchor: Int): String {
        val chain = mutableListOf<String>()
        var parent = input.parentCellByAnchor[anchor]
        val seen = hashSetOf<Int>()
        while (parent in input.parentReceiver.indices && seen.add(parent) && chain.size < 128) {
            val child = childFor(parent)
            chain += "$parent->$child(term=${workspace.expectedTerminalByChild[child]},lake=${graph.floodedLakeByCell[parent] ?: "-"})"
            val next = input.parentReceiver[parent]
            if (next in input.parentReceiver.indices && graph.floodedLakeByCell.containsKey(next)) {
                chain += "lake-entry=$parent->$next(node=${graph.floodedLakeByCell[next]}," +
                    "owner=${input.ownership.owner(next)},child=${childFor(next)})"
            }
            if (next !in input.parentReceiver.indices || input.ownership.owner(next) != input.bounds.id ||
                graph.floodedLakeByCell.containsKey(next)
            ) break
            parent = next
        }
        return chain.joinToString(";")
    }

    private fun neighborReport(cell: Int): String {
        val x = cell % input.width
        val y = cell / input.width
        return buildList {
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until input.width || ny !in 0 until input.height) continue
                val neighbor = ny * input.width + nx
                add("$neighbor(term=${workspace.expectedTerminalByChild[neighbor]}," +
                    "terminal=${neighbor in workspace.terminals},next=${workspace.mandatoryDownstream[neighbor] ?: -1}," +
                    "runoff=${workspace.localRunoff[neighbor]},sources=${workspace.physicalSourceParentsByChild[neighbor].size}," +
                    "lake=${lakeIdByTerminalChild[neighbor] ?: "-"})")
            }
        }.joinToString(";")
    }

    private fun childFor(parentCell: Int): Int {
        val x0 = (parentCell % input.parentSize) * input.parentSpacingM
        val y0 = (parentCell / input.parentSize) * input.parentSpacingM
        val x = kotlin.math.floor((x0 - input.bounds.minX) / input.cellSizeM).toInt().coerceIn(0, input.width - 1)
        val y = kotlin.math.floor((y0 - input.bounds.minY) / input.cellSizeM).toInt().coerceIn(0, input.height - 1)
        return y * input.width + x
    }
}
