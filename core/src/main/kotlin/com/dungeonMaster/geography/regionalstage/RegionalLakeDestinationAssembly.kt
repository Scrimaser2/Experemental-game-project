package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/**
 * Destination and spillway state prepared for routing. Mutable terminals/imports/expected
 * volumes and the five spillway attribution maps are owned by this generation call and are
 * consumed by the routing, feedback and evidence stages without copying.
 */
internal data class RegionalPreparedDestinations(
    val lakeTerminalCells: MutableSet<Int>,
    val lakeIdByTerminalChild: Map<Int, String>,
    val receiver: IntArray,
    val terminals: MutableSet<Int>,
    val expectedByTerminalM3PerYear: MutableMap<Int, Double>,
    val importedFlowM3PerYear: MutableMap<Int, Double>,
    val importedByPortM3PerYear: MutableMap<String, Double>,
    val cascadeIndexes: RegionalLakeCascadeIndexes,
    val externalLakeSpillwayInflowByLake: MutableMap<String, Double>,
    val lakeSpillwayOutflowM3PerYear: MutableMap<String, Double>,
    val lakeSpillwayOutletChildByLake: MutableMap<String, Int>,
    val lakeSpillwayOutletNodeByLake: MutableMap<String, String>,
    val cascadeOutflowByCrossing: MutableMap<String, Double>,
    val expectedTerminalByAnchor: MutableMap<Int, Int>,
    val expectedTerminalByChild: IntArray,
    val logicalDestinationByAnchor: Map<Int, RegionalRouteDestination>,
    val conditioningReferenceElevationM: DoubleArray
)

internal sealed interface RegionalLakeDestinationOutcome {
    data class Ready(val destinations: RegionalPreparedDestinations) : RegionalLakeDestinationOutcome
    data class Failed(val result: RegionalTerrainResult) : RegionalLakeDestinationOutcome
}

/**
 * Registers lake terminals, prepares boundary/spillway flows, appends parent terminals and
 * resolves authoritative destinations. The two established early unsupported outcomes are
 * returned as completed results before any routing workspace exists.
 */
internal class RegionalLakeDestinationAssembly(
    private val request: RegionalTerrainGenerationRequest,
    private val prepared: RegionalPreparedRegion
) {
    private data class BoundarySpillwayState(
        val receiver: IntArray,
        val terminals: MutableSet<Int>,
        val expectedByTerminal: MutableMap<Int, Double>,
        val imported: MutableMap<Int, Double>,
        val importedByPort: MutableMap<String, Double>,
        val cascadeIndexes: RegionalLakeCascadeIndexes,
        val externalInflowByLake: MutableMap<String, Double>,
        val outflowByLake: MutableMap<String, Double>,
        val outletChildByLake: MutableMap<String, Int>,
        val outletNodeByLake: MutableMap<String, String>,
        val cascadeOutflowByCrossing: MutableMap<String, Double>
    )

    fun assemble(): RegionalLakeDestinationOutcome {
        val lakeTerminalCells = linkedSetOf<Int>()
        val lakeTerminals = RegionalLakeTerminalPreparationStage().prepare(
            request.graph.floodedLakeByCell, request.partition.ownership, request.bounds.id,
            prepared.childOwnership::childFor, lakeTerminalCells
        )
        lakeTerminals.collisionMessage?.let { collisionMessage ->
            return RegionalLakeDestinationOutcome.Failed(unsupportedLakeGeometry(collisionMessage, lakeTerminalCells))
        }
        val flows = prepareBoundaryFlows(lakeTerminals.lakeIdByTerminalChild, lakeTerminalCells)
        return resolveDestinations(flows, lakeTerminals.lakeIdByTerminalChild, lakeTerminalCells)
    }

    private fun prepareBoundaryFlows(
        lakeIdByTerminalChild: Map<Int, String>,
        lakeTerminalCells: MutableSet<Int>
    ): BoundarySpillwayState {
        val boundary = prepared.boundary
        val childOwnership = prepared.childOwnership
        val receiver = request.graph.routingReceivers.takeIf { it.size == request.world.size * request.world.size }
            ?.toIntArray() ?: request.world.hydrology.downstream
        val boundaryFlowInputs = RegionalBoundaryFlowPreparation.prepare(
            RegionalBoundaryFlowRequest(
                request.graph, request.partition, request.bounds.id, childOwnership.parentToChild, lakeTerminalCells,
                boundary.outgoingTransfers, boundary.incomingTransfers, boundary.transitSegments,
                boundary.crossingChild, boundary.portChildByTransferId
            )
        )
        val terminals = boundaryFlowInputs.terminals
        val expectedByTerminal = boundaryFlowInputs.expectedByTerminalM3PerYear
        val imported = boundaryFlowInputs.importedFlowM3PerYear
        val importedByPort = boundaryFlowInputs.importedByPortM3PerYear
        val physicalTransferIds = request.partition.physicalTransfers.mapTo(hashSetOf()) { it.id }
        val cascadeIndexes = RegionalLakeCascadePreparation().index(request.lakeCascadeTransfers, physicalTransferIds)
        val externalInflowByLake = linkedMapOf<String, Double>()
        val outflowByLake = linkedMapOf<String, Double>()
        val outletChildByLake = linkedMapOf<String, Int>()
        val outletNodeByLake = linkedMapOf<String, String>()
        val cascadeOutflowByCrossing = linkedMapOf<String, Double>()
        val spillwayPreparation = RegionalLakeSpillwayPreparation()
        spillwayPreparation.importExternalSpillways(
            RegionalLakeExternalSpillwayInput(
                request.lakeSpillwayImports, request.partition.ownership, request.bounds.id,
                childOwnership::childFor, lakeIdByTerminalChild.values,
                imported, terminals, expectedByTerminal, externalInflowByLake, outflowByLake, outletChildByLake
            )
        )
        spillwayPreparation.attributeCascadeCrossings(
            request.lakeCascadeTransfers, request.partition, request.bounds.id, boundary.outgoingTransfers,
            cascadeOutflowByCrossing, outflowByLake, outletNodeByLake
        )
        RegionalParentTerminalPreparation.append(
            RegionalParentTerminalRequest(
                terminals, childOwnership.regionParentCells, receiver, childOwnership.parentToChild,
                request.world.fields.landMask, request.world.size, request.partition, request.bounds.id,
                boundary.outgoingTransfers
            )
        )
        return BoundarySpillwayState(
            receiver, terminals, expectedByTerminal, imported, importedByPort, cascadeIndexes,
            externalInflowByLake, outflowByLake, outletChildByLake, outletNodeByLake, cascadeOutflowByCrossing
        )
    }

    private fun resolveDestinations(
        flows: BoundarySpillwayState,
        lakeIdByTerminalChild: Map<Int, String>,
        lakeTerminalCells: MutableSet<Int>
    ): RegionalLakeDestinationOutcome {
        val boundary = prepared.boundary
        val childOwnership = prepared.childOwnership
        val expectedTerminalByAnchor = RegionalParentDestinationPreparation.prepare(
            RegionalParentDestinationRequest(
                childOwnership.zoneAnchorByChild, childOwnership.parentCellByAnchor, childOwnership.regionParentCells,
                flows.receiver, request.partition, request.bounds.id, childOwnership.parentToChild, flows.terminals,
                boundary.outgoingTransfers, boundary.portChildByTransferId, request.graph,
                request.world.fields.landMask, request.world.size
            )
        )
        val lakeRoutingDestinations = RegionalLakeRoutingDestinationIntegration().apply(
            RegionalLakeRoutingDestinationInput(
                prepared.count, flows.receiver, lakeIdByTerminalChild, request.graph.floodedLakeByCell,
                childOwnership.zoneAnchorByChild, expectedTerminalByAnchor, childOwnership.parentCellByAnchor,
                boundary.outgoingTransfers, flows.cascadeIndexes.segmentByParentTransferId,
                flows.cascadeIndexes.firstParentTransferByCascadeId, request.partition.ownership, request.bounds.id,
                boundary.portChildByTransferId
            )
        )
        val expectedTerminalByChild = lakeRoutingDestinations.expectedTerminalByChild
        if (expectedTerminalByChild.any { it < 0 }) {
            return RegionalLakeDestinationOutcome.Failed(
                destinationUnavailable(flows.terminals)
            )
        }
        val conditioningReferenceElevationM = DoubleArray(prepared.count) { cell ->
            val parent = childOwnership.parentCellByAnchor[childOwnership.zoneAnchorByChild[cell]]
            request.graph.conditionedElevationByCell.getOrNull(parent) ?: prepared.parentElevationM[cell]
        }
        return RegionalLakeDestinationOutcome.Ready(
            RegionalPreparedDestinations(
                lakeTerminalCells, lakeIdByTerminalChild, flows.receiver, flows.terminals,
                flows.expectedByTerminal, flows.imported, flows.importedByPort, flows.cascadeIndexes,
                flows.externalInflowByLake, flows.outflowByLake, flows.outletChildByLake, flows.outletNodeByLake,
                flows.cascadeOutflowByCrossing, expectedTerminalByAnchor, expectedTerminalByChild,
                lakeRoutingDestinations.logicalDestinationByAnchor, conditioningReferenceElevationM
            )
        )
    }

    private fun unsupportedLakeGeometry(collisionMessage: String, lakeTerminalCells: Set<Int>): RegionalTerrainResult {
        val failed = RegionalDrainageResult(
            "UNSATISFIED_CONSTRAINTS", IntArray(prepared.count) { -2 }, prepared.originalElevationM.copyOf(),
            DoubleArray(prepared.count), lakeTerminalCells, emptySet(), 0.0, DoubleArray(prepared.count), Double.NaN,
            collisionMessage
        )
        return earlyResult("UNSUPPORTED_LAKE_GEOMETRY", failed, 0, collisionMessage)
    }

    private fun destinationUnavailable(terminals: Set<Int>): RegionalTerrainResult {
        val message = "Authoritative L0 destination is unavailable for one or more L1 catchments"
        val failure = RegionalDrainageResult(
            "UNSATISFIED_CONSTRAINTS", IntArray(prepared.count) { -2 }, prepared.originalElevationM.copyOf(),
            DoubleArray(prepared.count), terminals, emptySet(), 0.0, DoubleArray(prepared.count), Double.NaN, message
        )
        return earlyResult("UNSATISFIED_CONSTRAINTS", failure, 0, message)
    }

    private fun earlyResult(status: String, failed: RegionalDrainageResult, mandatoryCount: Int, message: String): RegionalTerrainResult =
        RegionalTerrainResult(
            status = status,
            region = request.bounds.id,
            bounds = request.bounds,
            cellSizeM = request.cellSizeM,
            width = prepared.width,
            height = prepared.height,
            parentElevationM = prepared.parentElevationM,
            originalElevationM = prepared.originalElevationM,
            conditionedElevationM = prepared.originalElevationM.copyOf(),
            precipitationM3PerYear = prepared.sources.precipitationM3PerYear,
            lossesM3PerYear = prepared.sources.lossesM3PerYear,
            localNetRunoffM3PerYear = prepared.sources.localNetRunoffM3PerYear,
            drainage = failed,
            mandatoryConnectionCount = mandatoryCount,
            boundaryVolumeDiscrepancyM3PerYear = Double.NaN,
            graphIdentity = request.precomputedGraphIdentity ?: EffectiveHydrologyGraphIdentity.compute(request.graph),
            message = message,
            spatialFlowContract = prepared.boundary.spatialContract
        )
}
