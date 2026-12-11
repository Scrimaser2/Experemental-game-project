package com.dungeonMaster.geography

import com.dungeonMaster.geography.regionalstage.RegionalPreparedBoundary
import com.dungeonMaster.geography.regionalstage.RegionalRoutingResult

/** Publishes final physical transfer ports from the selected, repaired routing state. */
internal object RegionalPhysicalPortPublication {
    fun publish(
        outgoingTransfers: List<PhysicalBoundaryTransfer>,
        incomingTransfers: List<PhysicalBoundaryTransfer>,
        boundary: RegionalPreparedBoundary,
        routingResult: RegionalRoutingResult,
        transitPorts: List<RegionalPhysicalBoundaryPort>
    ): List<RegionalPhysicalBoundaryPort> =
        (outgoingTransfers.map { it to "OUT" } + incomingTransfers.map { it to "IN" })
            .map { (transfer, direction) ->
                val port = routingResult.portChildByTransferId.getValue(transfer.id)
                val crossing = boundary.endpointCrossing(transfer, direction == "OUT")
                val physicalPort = RegionalPhysicalBoundaryPort(
                    transfer.id, crossing.crossingX_M, crossing.crossingY_M, direction,
                    transfer.annualVolumeM3, transfer.fromCell, transfer.toCell, port,
                    if (direction == "OUT") port else routingResult.expectedTerminalByChild[port], transfer.intermediateRegions,
                    if (direction == "OUT") 0 else transfer.crossings.lastIndex.coerceAtLeast(0),
                    "${transfer.id}#crossing:${if (direction == "OUT") 0 else transfer.crossings.lastIndex.coerceAtLeast(0)}"
                )
                physicalPort.copy(
                    routingEntryChildCell = routingResult.adaptiveRoutingEntryByPort[physicalPort.crossingId]
                        ?: physicalPort.adjacentChildCell,
                    adaptiveConnectorPath = routingResult.adaptiveConnectorPathByPort[physicalPort.crossingId].orEmpty()
                )
            } + transitPorts
}
