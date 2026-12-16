package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Authoritative scalar and raster outputs assembled without calculating new physical values. */
internal data class RegionalSnapshotCore(
    val status: String,
    val bounds: OwnedRegionBounds,
    val cellSizeM: Int,
    val width: Int,
    val height: Int,
    val parentElevationM: DoubleArray,
    val originalElevationM: DoubleArray,
    val conditionedElevationM: DoubleArray,
    val precipitationM3PerYear: DoubleArray,
    val lossesM3PerYear: DoubleArray,
    val localNetRunoffM3PerYear: DoubleArray,
    val drainage: RegionalDrainageResult,
    val mandatoryConnectionCount: Int,
    val boundaryVolumeDiscrepancyM3PerYear: Double,
    val graphIdentity: String,
    val message: String?
)

/** Boundary and source identity outputs transferred from the generation call to its immutable result. */
internal data class RegionalSnapshotFlows(
    val inheritedRiverCells: Set<Int>,
    val actualBoundaryFlowByChild: Map<Int, Double>,
    val expectedBoundaryFlowByChild: Map<Int, Double>,
    val parentCellToChild: Map<Int, Int>,
    val importedBoundaryFlowByChild: Map<Int, Double>,
    val importedBoundaryFlowByTransfer: Map<String, Double>,
    val authoritativeDestinationByAnchor: Map<Int, Int>,
    val mandatoryDownstream: Map<Int, Int>,
    val physicalSourceParentsByChild: Map<Int, Set<Int>>,
    val physicalBoundaryPorts: List<RegionalPhysicalBoundaryPort>,
    val actualBoundaryFlowByPort: Map<String, Double>,
    val expectedBoundaryFlowByPort: Map<String, Double>,
    val spatialFlowContract: RegionalSpatialFlowContract?,
    val transitPathCells: Set<Int>,
    val sharedBoundaryElevationByCrossing: Map<String, Double>
)

/** Adaptive route outputs retain their existing copy/publication semantics. */
internal data class RegionalSnapshotAdaptive(
    val routingAnchorByChild: IntArray,
    val expectedTerminalByChild: IntArray,
    val refinementPatches: List<AdaptiveRefinementPatch>,
    val flowPaths: List<AdaptiveFlowPath>,
    val typedConnectorRoutes: List<TypedAdaptiveConnectorRoute>
)

/** Logical lake graph, footprint and shoreline outputs; all are already generated or validated upstream. */
internal data class RegionalSnapshotLakes(
    val inflowByTerminalCellM3PerYear: Map<Int, Double>,
    val inflowByLakeM3PerYear: Map<String, Double>,
    val graph: RegionalLakeGraph,
    val refinedFootprints: Map<String, RegionalLakeFootprintFragment>,
    val shorelines: Map<String, RegionalLakeShorelineGeometry>,
    val logicalDestinationByAnchor: Map<Int, RegionalRouteDestination>,
    val spillwayOutflowM3PerYear: Map<String, Double>,
    val spillwayOutletChildByLake: Map<String, Int>,
    val spillwayOutletNodeByLake: Map<String, String>,
    val waterLedger: RegionalResolvedWaterLedger
)

/** Completed generation bundles consumed by final snapshot assembly. */
internal data class RegionalSnapshotAssemblyInput(
    val request: RegionalTerrainGenerationRequest,
    val prepared: RegionalPreparedRegion,
    val destinations: RegionalPreparedDestinations,
    val embedding: RegionalRoutingEmbedding,
    val feedback: RegionalDrainageFeedback,
    val evidence: RegionalFlowEvidenceBundle,
    val qualification: RegionalQualificationOutcome
)

/** Publishes generated values under the unchanged result contract; performs no physical computation. */
internal class RegionalSnapshotAssembler {
    fun assemble(
        core: RegionalSnapshotCore,
        flows: RegionalSnapshotFlows,
        adaptive: RegionalSnapshotAdaptive,
        lakes: RegionalSnapshotLakes
    ): RegionalTerrainResult = RegionalTerrainResult(
        status = core.status,
        region = core.bounds.id,
        bounds = core.bounds,
        cellSizeM = core.cellSizeM,
        width = core.width,
        height = core.height,
        parentElevationM = core.parentElevationM,
        originalElevationM = core.originalElevationM,
        conditionedElevationM = core.conditionedElevationM,
        precipitationM3PerYear = core.precipitationM3PerYear,
        lossesM3PerYear = core.lossesM3PerYear,
        localNetRunoffM3PerYear = core.localNetRunoffM3PerYear,
        drainage = core.drainage,
        mandatoryConnectionCount = core.mandatoryConnectionCount,
        boundaryVolumeDiscrepancyM3PerYear = core.boundaryVolumeDiscrepancyM3PerYear,
        graphIdentity = core.graphIdentity,
        message = core.message,
        inheritedRiverCells = flows.inheritedRiverCells,
        actualBoundaryFlowByChild = flows.actualBoundaryFlowByChild,
        expectedBoundaryFlowByChild = flows.expectedBoundaryFlowByChild,
        parentCellToChild = flows.parentCellToChild,
        importedBoundaryFlowByChild = flows.importedBoundaryFlowByChild,
        importedBoundaryFlowByTransfer = flows.importedBoundaryFlowByTransfer,
        authoritativeDestinationByAnchor = flows.authoritativeDestinationByAnchor,
        mandatoryDownstream = flows.mandatoryDownstream,
        physicalSourceParentsByChild = flows.physicalSourceParentsByChild,
        physicalBoundaryPorts = flows.physicalBoundaryPorts,
        actualBoundaryFlowByPort = flows.actualBoundaryFlowByPort,
        expectedBoundaryFlowByPort = flows.expectedBoundaryFlowByPort,
        spatialFlowContract = flows.spatialFlowContract,
        transitPathCells = flows.transitPathCells,
        routingAnchorByChild = adaptive.routingAnchorByChild,
        expectedTerminalByChild = adaptive.expectedTerminalByChild,
        adaptiveRefinementPatches = adaptive.refinementPatches,
        adaptiveFlowPaths = adaptive.flowPaths,
        typedAdaptiveConnectorRoutes = adaptive.typedConnectorRoutes,
        sharedBoundaryElevationByCrossing = flows.sharedBoundaryElevationByCrossing,
        lakeInflowByTerminalCellM3PerYear = lakes.inflowByTerminalCellM3PerYear,
        lakeInflowByLakeM3PerYear = lakes.inflowByLakeM3PerYear,
        regionalLakeGraph = lakes.graph,
        refinedLakeFootprints = lakes.refinedFootprints,
        lakeShorelines = lakes.shorelines,
        logicalDestinationByAnchor = lakes.logicalDestinationByAnchor,
        lakeSpillwayOutflowM3PerYear = lakes.spillwayOutflowM3PerYear,
        lakeSpillwayOutletChildByLake = lakes.spillwayOutletChildByLake,
        lakeSpillwayOutletNodeByLake = lakes.spillwayOutletNodeByLake,
        resolvedWaterLedger = lakes.waterLedger
    )

    /** Builds the four publication groups from completed generation bundles and delegates to [assemble]. */
    fun assembleFrom(input: RegionalSnapshotAssemblyInput): RegionalTerrainResult = assemble(
        buildCore(input), buildFlows(input), buildAdaptive(input), buildLakes(input)
    )

    private fun buildCore(input: RegionalSnapshotAssemblyInput): RegionalSnapshotCore {
        val prepared = input.prepared
        val drainage = input.feedback.drainage
        return RegionalSnapshotCore(
            input.qualification.status, input.request.bounds, input.request.cellSizeM,
            prepared.width, prepared.height, prepared.parentElevationM, prepared.originalElevationM,
            drainage.conditionedElevationM, prepared.sources.precipitationM3PerYear,
            prepared.sources.lossesM3PerYear, input.feedback.routingResult.localRunoff, drainage,
            input.feedback.routingResult.mandatoryDownstream.size,
            input.evidence.terminalDiscrepancyM3PerYear,
            input.request.precomputedGraphIdentity
                ?: EffectiveHydrologyGraphIdentity.compute(input.request.graph),
            input.qualification.message
        )
    }

    private fun buildFlows(input: RegionalSnapshotAssemblyInput): RegionalSnapshotFlows {
        val routingResult = input.feedback.routingResult
        val drainage = input.feedback.drainage
        val boundary = input.prepared.boundary
        val childOwnership = input.prepared.childOwnership
        return RegionalSnapshotFlows(
            routingResult.inheritedRiverCells,
            routingResult.expectedByTerminal.keys.associateWith { cell ->
                drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 }
            },
            routingResult.expectedByTerminal.toMap(),
            childOwnership.regionParentCells.associateWith { childOwnership.parentToChild[it] },
            routingResult.imported.toMap(),
            boundary.incomingTransfers.associate { it.id to it.annualVolumeM3 } +
                boundary.transitSegments.associate { it.fromPortId to it.annualVolumeM3PerYear } +
                input.destinations.importedByPortM3PerYear,
            routingResult.expectedTerminalByAnchor.toMap(),
            routingResult.fixedDownstream.toMap(),
            routingResult.physicalSourceParentsByChild.indices
                .filter { routingResult.physicalSourceParentsByChild[it].isNotEmpty() }
                .associateWith { routingResult.physicalSourceParentsByChild[it].toSet() },
            input.qualification.regionalPhysicalPorts,
            input.evidence.actualFlowByPort,
            input.evidence.expectedFlowByPort,
            boundary.spatialContract,
            routingResult.transitPathCells.toSet(),
            input.request.sharedBoundaryElevationByCrossing.toMap()
        )
    }

    private fun buildAdaptive(input: RegionalSnapshotAssemblyInput): RegionalSnapshotAdaptive {
        val routingResult = input.feedback.routingResult
        return RegionalSnapshotAdaptive(
            routingResult.zoneAnchorByChild.copyOf(), routingResult.expectedTerminalByChild.copyOf(),
            routingResult.adaptivePatches.toList(), routingResult.adaptiveFlowPaths.toList(),
            routingResult.typedAdaptiveConnectorRoutes.toList()
        )
    }

    private fun buildLakes(input: RegionalSnapshotAssemblyInput): RegionalSnapshotLakes = RegionalSnapshotLakes(
        input.evidence.lakeInflowByTerminalCellM3PerYear, input.evidence.lakeInflowByLakeM3PerYear,
        input.qualification.regionalLakeGraph, input.prepared.lakeGeometry.footprints,
        input.evidence.lakeShorelines, input.destinations.logicalDestinationByAnchor,
        input.destinations.lakeSpillwayOutflowM3PerYear.toMap(),
        input.destinations.lakeSpillwayOutletChildByLake.toMap(),
        input.destinations.lakeSpillwayOutletNodeByLake.toMap(),
        input.evidence.resolvedWaterLedger
    )
}
