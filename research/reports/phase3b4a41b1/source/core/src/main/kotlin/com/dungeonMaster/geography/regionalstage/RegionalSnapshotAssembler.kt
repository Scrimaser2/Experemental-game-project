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
}
