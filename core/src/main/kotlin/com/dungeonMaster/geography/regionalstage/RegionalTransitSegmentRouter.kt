package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

internal data class RegionalTransitSegmentResult(
    val conflict: String?,
    val transitPorts: List<RegionalPhysicalBoundaryPort>
)

private data class TransitEndpoints(val start: Int, val end: Int)
private data class TransitPathResult(val path: IntArray?, val conflict: String?, val eligible: BooleanArray? = null)

/** Resolves one canonical transit segment against local catchments and existing mandatory routes. */
internal class RegionalTransitSegmentRouter(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace,
    private val adaptiveResolver: RegionalAdaptiveTransitResolver,
    private val plan: RegionalTransitRoutingPlan
) {
    private val portRelocator = RegionalTransitPortRelocator(input, workspace)
    private val pathSearch = RegionalConflictAwarePathSearch()

    fun route(
        segment: RegionalTransitSegment,
        initialConflict: String?,
        initialTransitPorts: List<RegionalPhysicalBoundaryPort>
    ): RegionalTransitSegmentResult {
        var conflict = initialConflict
        val routeId = "${segment.parentTransferId}|${segment.fromPortId}|${segment.toPortId}"
        val start = workspace.crossingChild.getValue(segment.fromPortId)
        val end = workspace.crossingChild.getValue(segment.toPortId)
        val transitVolume = segment.annualVolumeM3PerYear
        if (start == end) {
            if (isSourceOccupiedTransitEndpoint(start, transitVolume)) {
                conflict = "Transit ports for ${segment.parentTransferId} collapse onto a source-owned L1 cell"
            }
            return RegionalTransitSegmentResult(conflict, initialTransitPorts)
        }

        val diagnostics = mutableListOf<String>()
        val endpoints = resolveEndpoints(segment, start, end, transitVolume, diagnostics)
        val transitPorts = updateTransitPorts(initialTransitPorts, segment, endpoints)
        if (workspace.typedAdaptiveConnectorRoutes.any { it.crossingId == segment.fromPortId })
            return RegionalTransitSegmentResult(conflict, transitPorts)

        val endpointFailure = endpointConflict(segment, endpoints, diagnostics)
        if (endpointFailure != null) return RegionalTransitSegmentResult(endpointFailure, transitPorts)

        val pathResult = findTransitPath(segment, routeId, endpoints)
        conflict = pathResult.conflict ?: conflict
        val path = pathResult.path ?: return RegionalTransitSegmentResult(conflict, transitPorts)
        if (containsIncompatibleSources(path, endpoints.end)) {
            conflict = "Transit path ${segment.parentTransferId} would capture an independently routed local catchment"
            return RegionalTransitSegmentResult(conflict, transitPorts)
        }
        applyTransitPath(routeId, path, endpoints, pathResult.eligible ?: error("Missing transit eligibility mask"))
        conflict = applyMandatoryEdges(path, conflict)
        return RegionalTransitSegmentResult(conflict, transitPorts)
    }

    private fun isSourceOccupiedTransitEndpoint(cell: Int, volume: Double): Boolean =
        workspace.physicalSourceParentsByChild[cell].isNotEmpty() && volume > 0.0 && workspace.localRunoff[cell] > 0.0

    private fun resolveEndpoints(
        segment: RegionalTransitSegment,
        start: Int,
        end: Int,
        transitVolume: Double,
        diagnostics: MutableList<String>
    ): TransitEndpoints {
        var routeEnd = end
        if (workspace.localRunoff[routeEnd] > 0.0 && hasSourceWithOtherDestination(routeEnd, routeEnd)) {
            routeEnd = portRelocator.relocate(
                segment.toPortId, routeEnd, routeEnd, transitVolume, entry = false, diagnostics = diagnostics
            ) ?: routeEnd
        }
        var routeStart = start
        if (workspace.localRunoff[routeStart] > 0.0 && !portRelocator.localSourcesCompatible(routeStart, routeEnd)) {
            routeStart = portRelocator.relocate(
                segment.fromPortId, routeStart, routeEnd, transitVolume, entry = true, diagnostics = diagnostics
            ) ?: routeStart
        }
        if (workspace.localRunoff[routeStart] > 0.0 && !portRelocator.localSourcesCompatible(routeStart, routeEnd)) {
            routeStart = adaptiveResolver.tryAdaptiveTransit(segment, segment.fromPortId, routeStart, routeEnd) ?: routeStart
        }
        if (workspace.localRunoff[routeStart] > 0.0 && !portRelocator.localSourcesCompatible(routeStart, routeEnd)) {
            routeStart = adaptiveResolver.tryTypedAdaptiveTransit(
                segment, segment.fromPortId, routeStart, routeEnd
            ) ?: routeStart
        }
        return TransitEndpoints(routeStart, routeEnd)
    }

    private fun hasSourceWithOtherDestination(cell: Int, target: Int): Boolean =
        workspace.physicalSourceParentsByChild[cell].any { parent ->
            workspace.expectedTerminalByAnchor[input.parentToChild[parent]] != target
        }

    private fun updateTransitPorts(
        ports: List<RegionalPhysicalBoundaryPort>,
        segment: RegionalTransitSegment,
        endpoints: TransitEndpoints
    ): List<RegionalPhysicalBoundaryPort> = ports.map { port ->
        when (port.crossingId) {
            segment.fromPortId -> port.copy(
                drainageDestinationChildCell = endpoints.end,
                routingEntryChildCell = workspace.adaptiveRoutingEntryByPort[segment.fromPortId] ?: endpoints.start,
                adaptiveConnectorPath = workspace.adaptiveConnectorPathByPort[segment.fromPortId].orEmpty()
            )
            segment.toPortId -> port.copy(
                adjacentChildCell = endpoints.end,
                drainageDestinationChildCell = endpoints.end,
                routingEntryChildCell = endpoints.end
            )
            else -> port
        }
    }

    private fun endpointConflict(
        segment: RegionalTransitSegment,
        endpoints: TransitEndpoints,
        diagnostics: List<String>
    ): String? {
        val occupiedEntry = workspace.localRunoff[endpoints.start] > 0.0 &&
            !portRelocator.localSourcesCompatible(endpoints.start, endpoints.end)
        val occupiedExit = workspace.localRunoff[endpoints.end] > 0.0 &&
            hasSourceWithOtherDestination(endpoints.end, endpoints.end)
        if (!occupiedEntry && !occupiedExit) return null
        fun report(cell: Int): String = "child=$cell runoff=${workspace.localRunoff[cell]} " +
            "parents=${workspace.physicalSourceParentsByChild[cell].sorted()} authoritativeTargets=" +
            workspace.physicalSourceParentsByChild[cell].mapNotNull { parent ->
                workspace.expectedTerminalByAnchor[input.parentToChild[parent]]
            }.distinct().sorted()
        val details = listOfNotNull(
            if (occupiedEntry) "entry ${report(endpoints.start)}" else null,
            if (occupiedExit) "exit ${report(endpoints.end)}" else null
        ).joinToString("; ")
        return "Transit path ${segment.parentTransferId} endpoints ${endpoints.start}->${endpoints.end} remain " +
            "incompatible after bounded boundary relocation: $details; candidateCorridors=" +
            diagnostics.joinToString(" | ")
    }

    private fun findTransitPath(
        segment: RegionalTransitSegment,
        routeId: String,
        endpoints: TransitEndpoints
    ): TransitPathResult {
        val destinations = transitDestinations(endpoints)
        val eligible = BooleanArray(destinations.size) { destinations[it] == endpoints.end }
        val search = ConflictAwareRegionalRouter.findPath(
            endpoints.start, endpoints.end,
            ConflictAwareRegionalRouter.PathSearchGrid(input.width, input.height, eligible, input.originalElevationM),
            ConflictAwareRegionalRouter.PathSearchConstraints(
                existingDownstream = workspace.mandatoryDownstream,
                conditioningReferenceM = input.conditioningReferenceElevationM
            )
        )
        if (search.path != null) return TransitPathResult(search.path, null, eligible)
        if (search.status == "SEARCH_BUDGET_EXHAUSTED") {
            return TransitPathResult(null,
                "Transit path ${segment.parentTransferId} search budget exhausted: ${search.message}")
        }
        val request = ConflictAwareRegionalRouter.RouteRequest(routeId, endpoints.start, endpoints.end, eligible)
        val requestsForPlan = workspace.transitRouteRequests + request
        val reroute = ConflictAwareRegionalRouter.findRoutes(
            requestsForPlan,
            ConflictAwareRegionalRouter.RouteSetSurface(input.width, input.height, input.originalElevationM),
            ConflictAwareRegionalRouter.RouteSetPolicy(
                maxReroutes = 4,
                conditioningReferenceM = input.conditioningReferenceElevationM
            )
        )
        if (reroute.status != "PASS") {
            return TransitPathResult(null,
                "Transit path ${segment.parentTransferId} has no valid corridor after " +
                    "${reroute.reroutes} bounded reroutes (${reroute.status}): ${reroute.message}")
        }
        applyReroutePlan(requestsForPlan, reroute.paths)
        val path = reroute.paths[routeId]
        if (path == null) return TransitPathResult(null,
            "Transit path ${segment.parentTransferId} disappeared during bounded rerouting")
        return TransitPathResult(path, null, eligible)
    }

    private fun transitDestinations(endpoints: TransitEndpoints): IntArray {
        val destinations = workspace.expectedTerminalByChild.copyOf()
        for (cell in destinations.indices) {
            if (workspace.localRunoff[cell] > 0.0 && !portRelocator.localSourcesCompatible(cell, endpoints.end)) {
                destinations[cell] = -1
                continue
            }
            val safeCorridorCell = (workspace.localRunoff[cell] == 0.0 ||
                portRelocator.localSourcesCompatible(cell, endpoints.end)) && workspace.imported[cell] == null &&
                (workspace.boundaryPathDestination[cell] < 0 ||
                    workspace.boundaryPathDestination[cell] == endpoints.end)
            if (safeCorridorCell) destinations[cell] = endpoints.end
        }
        destinations[endpoints.start] = endpoints.end
        destinations[endpoints.end] = endpoints.end
        workspace.mandatoryDownstream.keys.forEach { cell ->
            if (workspace.embeddedDestination(cell) != endpoints.end) destinations[cell] = -1
        }
        return destinations
    }

    private fun applyReroutePlan(
        requests: List<ConflictAwareRegionalRouter.RouteRequest>,
        paths: Map<String, IntArray>
    ) {
        workspace.mandatoryDownstream.clear()
        workspace.expectedTerminalByChild.indices.forEach { cell ->
            workspace.expectedTerminalByChild[cell] = workspace.expectedTerminalsBeforeTransit[cell]
            workspace.zoneAnchorByChild[cell] = workspace.anchorsBeforeTransit[cell]
            workspace.boundaryPathDestination[cell] = workspace.boundaryDestinationsBeforeTransit[cell]
        }
        workspace.transitRouteRequests.clear()
        workspace.transitPathCells.clear()
        paths.toSortedMap().forEach { (id, routePath) -> applyReroutedPath(id, routePath, requests) }
    }

    private fun applyReroutedPath(
        id: String,
        routePath: IntArray,
        requests: List<ConflictAwareRegionalRouter.RouteRequest>
    ) {
        val destination = routePath.last()
        if (destination in workspace.terminals) {
            workspace.expectedTerminalByChild[destination] = destination
            workspace.zoneAnchorByChild[destination] = destination
        }
        routePath.forEach { cell ->
            if (cell != destination && workspace.localRunoff[cell] == 0.0 &&
                workspace.expectedTerminalByChild[cell] != destination
            ) {
                workspace.expectedTerminalByChild[cell] = destination
                workspace.zoneAnchorByChild[cell] = destination
                workspace.boundaryPathDestination[cell] = destination
            }
        }
        routePath.asList().zipWithNext().forEach { (from, to) -> workspace.mandatoryDownstream[from] = to }
        workspace.transitPathCells += routePath.toList()
        requests.firstOrNull { it.id == id }?.let(workspace.transitRouteRequests::add)
    }

    private fun containsIncompatibleSources(path: IntArray, destination: Int): Boolean =
        path.any { cell -> workspace.localRunoff[cell] > 0.0 &&
            !portRelocator.localSourcesCompatible(cell, destination) }

    private fun applyTransitPath(
        routeId: String,
        path: IntArray,
        endpoints: TransitEndpoints,
        eligible: BooleanArray
    ) {
        workspace.expectedTerminalByChild[endpoints.end] = endpoints.end
        workspace.zoneAnchorByChild[endpoints.end] = endpoints.end
        path.forEach { cell ->
            if (cell != endpoints.end && workspace.expectedTerminalByChild[cell] != endpoints.end) {
                workspace.expectedTerminalByChild[cell] = endpoints.end
                workspace.zoneAnchorByChild[cell] = endpoints.end
                workspace.boundaryPathDestination[cell] = endpoints.end
            }
        }
        workspace.transitPathCells += path.toList()
        if (workspace.transitRouteRequests.none { it.id == routeId }) {
            workspace.transitRouteRequests += ConflictAwareRegionalRouter.RouteRequest(
                routeId, endpoints.start, endpoints.end, eligible
            )
        }
    }

    private fun applyMandatoryEdges(path: IntArray, initialConflict: String?): String? {
        var conflict = initialConflict
        path.asList().zipWithNext().forEach { (from, to) ->
            val old = workspace.mandatoryDownstream.putIfAbsent(from, to)
            if (old != null && old != to) conflict = "Independent transit ports conflict at L1 cell $from"
        }
        return conflict
    }
}
