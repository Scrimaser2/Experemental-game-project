package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

internal data class RegionalLakeRoutingDestinationIntegrationResult(
    val expectedTerminalByChild: IntArray,
    val logicalDestinationByAnchor: Map<Int, RegionalRouteDestination>
)

internal data class RegionalLakeRoutingDestinationInput(
    val childCount: Int,
    val receiver: IntArray,
    val lakeIdByTerminalChild: Map<Int, String>,
    val floodedLakeByParentCell: Map<Int, String>,
    val zoneAnchorByChild: IntArray,
    val expectedTerminalByAnchor: MutableMap<Int, Int>,
    val parentCellByAnchor: IntArray,
    val outgoingTransfers: List<PhysicalBoundaryTransfer>,
    val cascadeSegmentByParentTransferId: Map<String, Triple<RegionalLakeCascadeTransfer, Int, Int>>,
    val firstCascadeParentTransferById: Map<String, String>,
    val ownership: RegionOwnership,
    val region: RegionId,
    val portChildByTransferId: Map<String, Int>
)

/** Applies lake terminal identity and first-cascade routing destination overrides before workspace ownership is fixed. */
internal class RegionalLakeRoutingDestinationIntegration {
    fun apply(input: RegionalLakeRoutingDestinationInput): RegionalLakeRoutingDestinationIntegrationResult {
        input.lakeIdByTerminalChild.keys.forEach { lakeCell -> input.expectedTerminalByAnchor[lakeCell] = lakeCell }
        val expectedTerminalByChild =
            IntArray(input.childCount) { child -> input.expectedTerminalByAnchor[input.zoneAnchorByChild[child]] ?: -1 }
        input.outgoingTransfers.forEach { transfer ->
            val segment = input.cascadeSegmentByParentTransferId[transfer.id] ?: return@forEach
            val cascade = segment.first
            if (input.firstCascadeParentTransferById[cascade.id] == transfer.id &&
                cascade.spillwayParentCell?.let(input.ownership::owner) == input.region) {
                val portChild = input.portChildByTransferId.getValue(transfer.id)
                expectedTerminalByChild[portChild] = portChild
                input.expectedTerminalByAnchor[portChild] = portChild
                input.zoneAnchorByChild[portChild] = portChild
                input.parentCellByAnchor[portChild] = transfer.fromCell
            }
        }
        val logicalDestinationByAnchor = input.zoneAnchorByChild.distinct().mapNotNull { anchor ->
            val parentStart = input.parentCellByAnchor[anchor]
            if (parentStart !in input.receiver.indices) return@mapNotNull null
            val terminalChild = input.expectedTerminalByAnchor[anchor] ?: return@mapNotNull null
            val destination = ParentRouteLakeDestinationResolver.resolve(
                parentStart, input.receiver, input.floodedLakeByParentCell
            )?.let(RegionalRouteDestination::LogicalLake)
                ?: input.lakeIdByTerminalChild[terminalChild]?.let(RegionalRouteDestination::LogicalLake)
                ?: RegionalRouteDestination.LandCell(terminalChild)
            anchor to destination
        }.toMap()
        return RegionalLakeRoutingDestinationIntegrationResult(expectedTerminalByChild, logicalDestinationByAnchor)
    }
}
