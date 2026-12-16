package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/**
 * Published drainage/routing state after the interleaved feedback sequence. The routing result
 * has transferred ownership from the workspace; this stage no longer retains workspace aliases.
 */
internal data class RegionalDrainageFeedback(
    val drainage: RegionalDrainageResult,
    val routingResult: RegionalRoutingResult,
    val conflict: String?,
    val actualLakeSpillImports: Map<Int, Double>,
    val spillwayLakeTerminalCells: Set<Int>,
    val duplicateOutputCell: SpatialPortCellConflict?
)

/**
 * Applies the locked feedback order: fixed-downstream preparation and duplicate-port
 * qualification, typed-transit terminal alignment, base drainage (with its metric recorded
 * immediately after the solve), measured spillway feedback, bounded repair, workspace
 * publication and shared-boundary conditioning.
 */
internal class RegionalDrainageFeedbackStage(
    private val request: RegionalTerrainGenerationRequest,
    private val prepared: RegionalPreparedRegion,
    private val destinations: RegionalPreparedDestinations,
    private val embedding: RegionalRoutingEmbedding
) {
    private data class FixedDownstreamState(
        val fixedDownstream: Map<Int, Int>,
        val duplicateOutputCell: SpatialPortCellConflict?
    )

    fun apply(): RegionalDrainageFeedback {
        val fixedState = prepareFixedDownstream()
        alignTransitTerminals()
        val baseDrainage = resolveBaseDrainage(fixedState.fixedDownstream)
        val feedback = applySpillwayFeedback(fixedState.fixedDownstream, baseDrainage)
        val (drainage, routingResult) = repairPublishAndCondition(fixedState.fixedDownstream, feedback.drainage)
        return RegionalDrainageFeedback(
            drainage, routingResult, feedback.conflict,
            feedback.actualSpillwayImportsByChild, feedback.spillwayLakeTerminalCells,
            fixedState.duplicateOutputCell
        )
    }

    private fun prepareFixedDownstream(): FixedDownstreamState {
        // Boundary outflow cells remain terminal even if a high-flow parent edge is a river trunk.
        val fixed = embedding.workspace.mandatoryDownstream.filterKeys { it !in destinations.terminals }
        val duplicateOutputCell = SpatialTransferProjector.validateDistinctOutgoingPortCells(
            prepared.boundary.outgoingSpatialPorts.map { it to prepared.boundary.crossingChild.getValue(it.crossingId) }
        ).firstOrNull()
        return FixedDownstreamState(fixed, duplicateOutputCell)
    }

    private fun alignTransitTerminals() {
        val childOwnership = prepared.childOwnership
        val sources = prepared.sources
        val (alignedTransitTerminals, alignedTransitAnchors) = AdaptiveRegionalRefinement.alignTypedTransitTerminals(
            destinations.expectedTerminalByChild, childOwnership.zoneAnchorByChild, sources.localNetRunoffM3PerYear,
            destinations.importedFlowM3PerYear,
            sources.physicalSourceParentsByChild.indices.filterTo(linkedSetOf()) { sources.physicalSourceParentsByChild[it].isNotEmpty() },
            embedding.workspace.typedAdaptiveConnectorRoutes
        )
        alignedTransitTerminals.copyInto(destinations.expectedTerminalByChild)
        alignedTransitAnchors.copyInto(childOwnership.zoneAnchorByChild)
    }

    private fun resolveBaseDrainage(fixedDownstream: Map<Int, Int>): RegionalDrainageResult {
        val drainageStarted = request.metrics?.let { System.nanoTime() }
        val resolved = RegionalDrainageResolver.resolve(
            RegionalDrainageResolutionInput(
                RegionalDrainageTerrainInput(prepared.width, prepared.height, prepared.originalElevationM),
                RegionalDrainageFlowSources(
                    prepared.sources.localNetRunoffM3PerYear, destinations.importedFlowM3PerYear
                ),
                RegionalDrainageConstraints(
                    destinations.terminals, fixedDownstream, request.config.riverThresholdM3PerYear, 1.0,
                    request.config.maxConditioningM, prepared.childOwnership.zoneAnchorByChild,
                    destinations.expectedTerminalByChild
                )
            )
        )
        drainageStarted?.let { request.metrics?.record("base_drainage_and_conditioning", System.nanoTime() - it) }
        return resolved
    }

    private fun applySpillwayFeedback(
        fixedDownstream: Map<Int, Int>, baseDrainage: RegionalDrainageResult
    ): RegionalLakeSpillwayFeedbackResult = RegionalLakeSpillwayFeedback().apply(
        RegionalLakeSpillwayFeedbackInput(
            request.graph, request.partition, request.bounds.id, prepared.childOwnership.parentToChild,
            request.physicalInventory, destinations.lakeIdByTerminalChild,
            destinations.expectedTerminalByChild, destinations.expectedTerminalByAnchor,
            prepared.sources.physicalSourceParentsByChild,
            destinations.terminals, fixedDownstream, destinations.importedFlowM3PerYear,
            prepared.childOwnership.zoneAnchorByChild, prepared.width, prepared.height,
            prepared.originalElevationM, prepared.sources.localNetRunoffM3PerYear, request.config,
            baseDrainage, embedding.conflict, destinations.lakeSpillwayOutflowM3PerYear,
            destinations.lakeSpillwayOutletChildByLake
        )
    )

    private fun repairPublishAndCondition(
        fixedDownstream: Map<Int, Int>, feedbackDrainage: RegionalDrainageResult
    ): Pair<RegionalDrainageResult, RegionalRoutingResult> {
        val repairResult = RegionalDrainageRepairCoordinator(embedding.input, embedding.workspace)
            .repair(feedbackDrainage, fixedDownstream)
        // Lake-dependent routing and bounded repair are complete. Transfer route-owned state
        // before diagnostics and snapshot publication; the workspace drops its mutable aliases.
        val routingResult = embedding.workspace.publish(fixedDownstream, repairResult.diagnostic)
        val drainage = RegionalSharedBoundaryConditioning.apply(
            repairResult.drainage, prepared.boundary.spatialPorts, request.sharedBoundaryElevationByCrossing,
            routingResult, prepared.originalElevationM, request.bounds.id, request.config.maxConditioningM
        )
        return drainage to routingResult
    }
}
