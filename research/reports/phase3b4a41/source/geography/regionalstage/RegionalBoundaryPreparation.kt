package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Boundary transfer assignment prepared once for a regional generation request. */
internal data class RegionalPreparedBoundary(
    val spatialContract: RegionalSpatialFlowContract?,
    val spatialPorts: List<SpatialBoundaryPort>,
    val outgoingSpatialPorts: List<SpatialBoundaryPort>,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val incomingTransfers: List<PhysicalBoundaryTransfer>,
    /** Mutable by the later adaptive router when a constrained corridor resolves a collision. */
    val crossingChild: MutableMap<String, Int>,
    /** Mutable port terminals; uniquely owned by the active generation call. */
    val portChildByTransferId: MutableMap<String, Int>,
    val transitSegments: List<RegionalTransitSegment>,
    val transitDestinationByPort: Map<String, Int>,
    val transitPorts: List<RegionalPhysicalBoundaryPort>
) {
    fun endpointCrossing(transfer: PhysicalBoundaryTransfer, outgoing: Boolean): PhysicalBoundaryCrossing =
        (transfer.crossings.ifEmpty {
            listOf(PhysicalBoundaryCrossing(
                transfer.crossingX_M, transfer.crossingY_M, transfer.fromRegion, transfer.toRegion
            ))
        }).let { if (outgoing) it.first() else it.last() }
}

/** Resolves canonical boundary crossings, their child-cell ownership, and transit terminals. */
internal class RegionalBoundaryPreparation {
    fun prepare(
        partition: RegionalPartitionResult,
        bounds: OwnedRegionBounds,
        width: Int,
        height: Int,
        cellSizeM: Int,
        precomputedSpatialContracts: Map<RegionId, RegionalSpatialFlowContract>?
    ): RegionalPreparedBoundary {
        val outgoingTransfers = partition.physicalTransfers.filter { it.fromRegion == bounds.id }
        val incomingTransfers = partition.physicalTransfers.filter { it.toRegion == bounds.id }
        fun boundaryChild(crossingX_M: Double, crossingY_M: Double): Int {
            val cx = crossingX_M.coerceIn(bounds.minX + cellSizeM / 2.0, bounds.maxX - cellSizeM / 2.0)
            val cy = crossingY_M.coerceIn(bounds.minY + cellSizeM / 2.0, bounds.maxY - cellSizeM / 2.0)
            val x = kotlin.math.round((cx - bounds.minX) / cellSizeM - 0.5).toInt().coerceIn(0, width - 1)
            val y = kotlin.math.round((cy - bounds.minY) / cellSizeM - 0.5).toInt().coerceIn(0, height - 1)
            return y * width + x
        }

        val spatialContracts = precomputedSpatialContracts ?: SpatialTransferProjector.project(partition)
        val spatialContract = spatialContracts[bounds.id]
        val spatialPorts = spatialContract?.ports.orEmpty()
        val crossingChild = spatialPorts.associate { it.crossingId to boundaryChild(it.xM, it.yM) }.toMutableMap()
        val outgoingSpatialPorts = spatialPorts.filter { it.sourceRegion == bounds.id }
        val distinctPortCells = SpatialTransferProjector.assignDistinctBoundaryCells(
            spatialPorts, bounds, width, height, cellSizeM
        )
        distinctPortCells?.forEach { (crossingId, child) -> crossingChild[crossingId] = child }
        fun endpointCrossing(transfer: PhysicalBoundaryTransfer, outgoing: Boolean): PhysicalBoundaryCrossing =
            (transfer.crossings.ifEmpty {
                listOf(PhysicalBoundaryCrossing(
                    transfer.crossingX_M, transfer.crossingY_M, transfer.fromRegion, transfer.toRegion
                ))
            }).let { if (outgoing) it.first() else it.last() }
        val portChildByTransferId = (outgoingTransfers.map { it to true } + incomingTransfers.map { it to false })
            .associate { (transfer, outgoing) ->
                val sequence = if (outgoing) 0 else transfer.crossings.lastIndex.coerceAtLeast(0)
                val crossingId = "${transfer.id}#crossing:$sequence"
                transfer.id to (crossingChild[crossingId] ?: endpointCrossing(transfer, outgoing).let {
                    boundaryChild(it.crossingX_M, it.crossingY_M)
                })
            }.toMutableMap()
        val transitSegments = spatialContract?.transitSegments.orEmpty()
        val transitDestinationByPort = buildMap {
            transitSegments.forEach { segment ->
                put(segment.fromPortId, crossingChild.getValue(segment.toPortId))
                put(segment.toPortId, crossingChild.getValue(segment.toPortId))
            }
        }
        val transitPorts = spatialPorts.filter { it.crossingId in transitDestinationByPort }.map { port ->
            RegionalPhysicalBoundaryPort(
                port.parentTransferId, port.xM, port.yM,
                if (port.destinationRegion == bounds.id) "IN" else "OUT", port.annualVolumeM3PerYear,
                port.parentFromCell, port.parentToCell, crossingChild.getValue(port.crossingId),
                transitDestinationByPort.getValue(port.crossingId), listOf(bounds.id),
                port.crossingSequenceIndex, port.crossingId
            )
        }
        return RegionalPreparedBoundary(
            spatialContract, spatialPorts, outgoingSpatialPorts, outgoingTransfers, incomingTransfers,
            crossingChild, portChildByTransferId, transitSegments, transitDestinationByPort, transitPorts
        )
    }
}
