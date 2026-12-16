package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/**
 * Unpublished routing workspace, its read-only input and the embedding outcome. The workspace
 * still owns its mutable buffers; publication happens only in the drainage feedback stage.
 */
internal data class RegionalRoutingEmbedding(
    val workspace: RegionalRoutingWorkspace,
    val input: RegionalRoutingInput,
    val conflict: String?,
    val transitPorts: List<RegionalPhysicalBoundaryPort>
)

internal sealed interface RegionalRoutingEmbeddingOutcome {
    data class Ready(val embedding: RegionalRoutingEmbedding) : RegionalRoutingEmbeddingOutcome
    data class Failed(val result: RegionalTerrainResult) : RegionalRoutingEmbeddingOutcome
}

/**
 * Adopts the prepared destination/source/port state into the single-use routing workspace and
 * embeds transit, boundary and parent routes in the established order. The embedding metric is
 * recorded before the conflict classification, exactly as in the former generator body.
 */
internal class RegionalRoutingEmbeddingStage(
    private val request: RegionalTerrainGenerationRequest,
    private val prepared: RegionalPreparedRegion,
    private val destinations: RegionalPreparedDestinations
) {
    fun embed(): RegionalRoutingEmbeddingOutcome {
        val (workspace, input) = buildWorkspaceAndInput()
        val embedding = embedRoutes(workspace, input)
        return if (embedding.conflict != null) {
            RegionalRoutingEmbeddingOutcome.Failed(routingConflictResult(embedding))
        } else {
            RegionalRoutingEmbeddingOutcome.Ready(embedding)
        }
    }

    private fun buildWorkspaceAndInput(): Pair<RegionalRoutingWorkspace, RegionalRoutingInput> {
        val childOwnership = prepared.childOwnership
        val sources = prepared.sources
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(
                childOwnership.zoneAnchorByChild, destinations.expectedTerminalByChild,
                destinations.expectedTerminalByAnchor, destinations.terminals
            ),
            RegionalRoutingSourceState(
                sources.localNetRunoffM3PerYear, sources.physicalSourceParentsByChild,
                destinations.expectedByTerminalM3PerYear, destinations.importedFlowM3PerYear
            ),
            RegionalRoutingPortState(
                prepared.boundary.crossingChild, prepared.boundary.portChildByTransferId
            )
        )
        val input = RegionalRoutingInput(
            request.bounds, prepared.width, prepared.height, request.cellSizeM, request.world.size,
            prepared.parentSpacingM, childOwnership.parentToChild, childOwnership.parentCellByAnchor,
            destinations.receiver, request.partition.ownership, request.world.fields.landMask,
            prepared.originalElevationM, destinations.conditioningReferenceElevationM,
            sources.precipitationM3PerYear, sources.lossesM3PerYear, sources.physicalTermsByChildParent,
            prepared.boundary.spatialPorts, request.sharedBoundaryElevationByCrossing,
            request.config.maxConditioningM, request.config.riverThresholdM3PerYear
        ) { xM, yM ->
            HierarchyPhase3A.sampleTerrain(
                request.world, xM, yM,
                request.config.detail2KmPeakAmplitudeM, request.config.detail1KmPeakAmplitudeM
            )
        }
        return workspace to input
    }

    private fun embedRoutes(workspace: RegionalRoutingWorkspace, input: RegionalRoutingInput): RegionalRoutingEmbedding {
        val boundary = prepared.boundary
        val started = request.metrics?.let { System.nanoTime() }
        var conflict: String? = null
        val pathSearch = RegionalConflictAwarePathSearch()
        val adaptiveTransitResolver = RegionalAdaptiveTransitResolver(input, workspace)
        val routeEmbedder = RegionalRouteEmbedder(input, workspace, pathSearch, boundary.incomingTransfers)
        val transitRoutingResult = RegionalTransitRoutingCoordinator(
            input, workspace, adaptiveTransitResolver, routeEmbedder,
            RegionalTransitRoutingPlan(
                boundary.incomingTransfers, boundary.outgoingTransfers, boundary.transitSegments,
                destinations.cascadeIndexes.segmentByParentTransferId,
                destinations.cascadeIndexes.firstParentTransferByCascadeId,
                destinations.logicalDestinationByAnchor
            )
        ).route(conflict, boundary.transitPorts)
        conflict = transitRoutingResult.conflict
        val transitPorts = transitRoutingResult.transitPorts
        conflict = RegionalParentRouteEmbedder(
            RegionalParentRoutingContext(
                input, workspace, pathSearch, routeEmbedder, request.graph,
                boundary.outgoingTransfers, prepared.childOwnership.regionParentCells,
                destinations.lakeIdByTerminalChild
            )
        ).embed(conflict)
        started?.let { request.metrics?.record("adaptive_and_base_route_embedding", System.nanoTime() - it) }
        return RegionalRoutingEmbedding(workspace, input, conflict, transitPorts)
    }

    private fun routingConflictResult(embedding: RegionalRoutingEmbedding): RegionalTerrainResult {
        val conflict = embedding.conflict ?: error("Missing regional routing failure detail")
        val transitRepresentabilityFailure =
            conflict.startsWith("Transit path") || conflict.startsWith("Transit entry") ||
                conflict.startsWith("Transit exit") || conflict.startsWith("Transit ports") ||
                conflict.startsWith("Independent transit")
        val conflictStatus = when {
            conflict.contains("search budget exhausted") || embedding.workspace.searchBudgetExhausted ->
                "SEARCH_BUDGET_EXHAUSTED"
            transitRepresentabilityFailure -> "UNSUPPORTED_TOPOLOGY_EMBEDDING"
            else -> "UNSATISFIED_CONSTRAINTS"
        }
        val count = prepared.count
        val childOwnership = prepared.childOwnership
        val failed = RegionalDrainageResult(
            conflictStatus, IntArray(count) { -2 }, prepared.originalElevationM.copyOf(),
            DoubleArray(count), destinations.terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN, conflict
        )
        return RegionalTerrainResult(
            status = conflictStatus,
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
            mandatoryConnectionCount = embedding.workspace.mandatoryDownstream.size,
            boundaryVolumeDiscrepancyM3PerYear = Double.NaN,
            graphIdentity = request.precomputedGraphIdentity ?: EffectiveHydrologyGraphIdentity.compute(request.graph),
            message = conflict,
            physicalBoundaryPorts = embedding.transitPorts,
            spatialFlowContract = prepared.boundary.spatialContract,
            parentCellToChild = childOwnership.parentToChild.indices
                .filter { childOwnership.parentToChild[it] >= 0 }
                .associateWith { childOwnership.parentToChild[it] },
            expectedTerminalByChild = destinations.expectedTerminalByChild.copyOf(),
            logicalDestinationByAnchor = destinations.logicalDestinationByAnchor,
            routingAnchorByChild = childOwnership.zoneAnchorByChild.copyOf()
        )
    }
}
