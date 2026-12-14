package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

internal data class RegionalTransitRoutingResult(
    val conflict: String?,
    val transitPorts: List<RegionalPhysicalBoundaryPort>
)

internal data class RegionalTransitRoutingPlan(
    val incomingTransfers: List<PhysicalBoundaryTransfer>,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val transitSegments: List<RegionalTransitSegment>,
    val cascadeSegmentByParentTransferId: Map<String, Triple<RegionalLakeCascadeTransfer, Int, Int>>,
    val firstCascadeParentTransferById: Map<String, String>,
    val logicalDestinationByAnchor: Map<Int, RegionalRouteDestination>
)

/** Applies the existing ordered segment, incoming-transfer, and outgoing-transfer passes. */
internal class RegionalTransitRoutingCoordinator(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace,
    private val adaptiveTransitResolver: RegionalAdaptiveTransitResolver,
    private val routeEmbedder: RegionalRouteEmbedder,
    private val plan: RegionalTransitRoutingPlan
) {
    fun route(
        initialConflict: String?,
        initialTransitPorts: List<RegionalPhysicalBoundaryPort>
    ): RegionalTransitRoutingResult {
        var conflict = initialConflict
        var transitPorts = initialTransitPorts
        val segmentRouter = RegionalTransitSegmentRouter(input, workspace, adaptiveTransitResolver, plan)
        plan.transitSegments.sortedBy { it.parentTransferId }.forEach { segment ->
            val result = segmentRouter.route(segment, conflict, transitPorts)
            conflict = result.conflict
            transitPorts = result.transitPorts
        }
        plan.incomingTransfers.sortedBy { it.id }.forEach { transfer ->
            val port = workspace.portChildByTransferId.getValue(transfer.id)
            val receiverChild = childFor(transfer.toCell)
            val expectedTerminal = workspace.expectedTerminalByChild[receiverChild]
            val routeEnd = if (port == receiverChild && expectedTerminal >= 0 && expectedTerminal != receiverChild &&
                plan.logicalDestinationByAnchor[workspace.zoneAnchorByChild[receiverChild]] is
                    RegionalRouteDestination.LogicalLake
            ) expectedTerminal else receiverChild
            routeEmbedder.connectPath(port, routeEnd, expectedTerminal, transfer.id)
            routeEmbedder.failureMessage?.let { conflict = it }
        }
        plan.outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val cascadeSegment = plan.cascadeSegmentByParentTransferId[transfer.id]
            if (cascadeSegment != null && plan.firstCascadeParentTransferById[cascadeSegment.first.id] == transfer.id &&
                cascadeSegment.first.spillwayParentCell?.let(input.ownership::owner) == input.bounds.id
            ) return@forEach
            val sourceChild = childFor(transfer.fromCell)
            val port = workspace.portChildByTransferId.getValue(transfer.id)
            routeEmbedder.connectPath(sourceChild, port, workspace.expectedTerminalByChild[sourceChild], transfer.id)
            routeEmbedder.failureMessage?.let { conflict = it }
        }
        return RegionalTransitRoutingResult(conflict, transitPorts)
    }

    private fun childFor(parentCell: Int): Int {
        val px = parentCell % input.parentSize
        val py = parentCell / input.parentSize
        val wx = px * input.parentSpacingM
        val wy = py * input.parentSpacingM
        val x = kotlin.math.floor((wx - input.bounds.minX) / input.cellSizeM).toInt().coerceIn(0, input.width - 1)
        val y = kotlin.math.floor((wy - input.bounds.minY) / input.cellSizeM).toInt().coerceIn(0, input.height - 1)
        return y * input.width + x
    }
}
