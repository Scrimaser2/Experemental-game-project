package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Embeds boundary connector paths and applies their existing bounded typed fallback. */
internal class RegionalRouteEmbedder(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace,
    private val pathSearch: RegionalConflictAwarePathSearch,
    private val incomingTransfers: List<PhysicalBoundaryTransfer>
) {
    private val typedIncomingConnector = RegionalIncomingPortConnector(input, workspace, incomingTransfers)

    var failureMessage: String? = null
        private set

    fun connectPath(start: Int, end: Int, destination: Int, label: String) {
        failureMessage = null
        if (start == end) return
        if (!preservesAuthoritativeDestination(start, end, destination)) {
            failureMessage = "Boundary connector $label crosses authoritative destination zones"
            return
        }
        val path = selectCoarsePath(start, end, destination, label)
        if (path == null) {
            when (typedIncomingConnector.tryConnect(start, end, destination, label)) {
                RegionalIncomingConnectorResult.APPLIED, RegionalIncomingConnectorResult.DEFERRED -> return
                RegionalIncomingConnectorResult.FAILED -> failureMessage = "No destination-preserving path for boundary port $label"
            }
            return
        }
        applyCoarsePath(path, destination, label)
    }

    private fun preservesAuthoritativeDestination(start: Int, end: Int, destination: Int): Boolean =
        workspace.expectedTerminalByChild[end] == destination &&
            (workspace.expectedTerminalByChild[start] == destination ||
                (workspace.zoneAnchorByChild[start] != start &&
                    workspace.physicalSourceParentsByChild[start].isEmpty()))

    private fun selectCoarsePath(start: Int, end: Int, destination: Int, label: String): IntArray? {
        val direct = RegionalRouteLineBuilder.childLine(start, end, input.width)
        if (isCompatible(direct, destination)) return direct
        val path = findConflictAwarePath(start, end, destination, workspace.expectedTerminalByChild)
        if (path != null) return path
        return findRelaxedDestinationPath(start, end, destination, label)
    }

    private fun isCompatible(path: IntArray, destination: Int): Boolean =
        path.all { workspace.expectedTerminalByChild[it] == destination } &&
            path.asList().zipWithNext().all { (from, to) ->
                workspace.mandatoryDownstream[from] == null || workspace.mandatoryDownstream[from] == to
            }

    private fun findConflictAwarePath(
        start: Int,
        end: Int,
        destination: Int,
        destinations: IntArray
    ): IntArray? = pathSearch.findPath(start, end, destination, destinations, input, workspace)

    private fun findRelaxedDestinationPath(start: Int, end: Int, destination: Int, label: String): IntArray? {
        val relaxedDestinations = relaxedDestinations(start, destination)
        val path = findConflictAwarePath(start, end, destination, relaxedDestinations) ?: return null
        val routeAnchor = routeAnchor(start, end, destination)
        if (routeAnchor == null) {
            failureMessage = "No source-owned anchor for boundary connector $label"
            return null
        }
        assignRelaxedRoute(path, routeAnchor, destination)
        return path
    }

    private fun relaxedDestinations(start: Int, destination: Int): IntArray {
        val relaxed = workspace.expectedTerminalByChild.copyOf()
        for (cell in relaxed.indices) {
            if (canHostTransit(cell, destination)) relaxed[cell] = destination
        }
        if (canRelaxStart(start, destination)) relaxed[start] = destination
        return relaxed
    }

    private fun canHostTransit(cell: Int, destination: Int): Boolean =
        cell != workspace.zoneAnchorByChild[cell] && workspace.physicalSourceParentsByChild[cell].isEmpty() &&
            workspace.localRunoff[cell] == 0.0 && workspace.imported[cell] == null &&
            (workspace.boundaryPathDestination[cell] < 0 || workspace.boundaryPathDestination[cell] == destination)

    private fun canRelaxStart(start: Int, destination: Int): Boolean =
        workspace.expectedTerminalByChild[start] != destination && start != workspace.zoneAnchorByChild[start] &&
            workspace.physicalSourceParentsByChild[start].isEmpty() && workspace.localRunoff[start] == 0.0

    private fun routeAnchor(start: Int, end: Int, destination: Int): Int? =
        listOf(start, end).asSequence().map { workspace.zoneAnchorByChild[it] }
            .firstOrNull { workspace.expectedTerminalByAnchor[it] == destination }

    private fun assignRelaxedRoute(path: IntArray, routeAnchor: Int, destination: Int) {
        path.forEach { cell ->
            if (canAssignRelaxedCell(cell, destination)) {
                workspace.zoneAnchorByChild[cell] = routeAnchor
                workspace.expectedTerminalByChild[cell] = destination
                workspace.boundaryPathDestination[cell] = destination
            }
        }
    }

    private fun canAssignRelaxedCell(cell: Int, destination: Int): Boolean =
        cell != workspace.zoneAnchorByChild[cell] && workspace.physicalSourceParentsByChild[cell].isEmpty() &&
            workspace.localRunoff[cell] == 0.0 && workspace.imported[cell] == null &&
            (workspace.boundaryPathDestination[cell] < 0 || workspace.boundaryPathDestination[cell] == destination)

    private fun applyCoarsePath(path: IntArray, destination: Int, label: String) {
        for ((from, to) in path.asList().zipWithNext()) {
            val existing = workspace.mandatoryDownstream.putIfAbsent(from, to)
            if (existing != null && existing != to && workspace.expectedTerminalByChild[existing] != destination)
                failureMessage = "Boundary port $label conflicts at L1 cell $from"
        }
    }
}
