package com.dungeonMaster.geography

/**
 * Detaches one published regional result for retained-instance consumers.
 * Every copied collection below preserves the historical publication
 * semantics exactly: plain mutable lists/maps returned by [RegionalTerrainSnapshot.copyResult]
 * stay plain, while snapshot accessors keep their separate unmodifiable views.
 * Fields not named in the copy call (status, identity, ledger) remain shared.
 */
internal object RegionalTerrainResultDetacher {
    fun detach(value: RegionalTerrainResult): RegionalTerrainResult = value.copy(
        parentElevationM = value.parentElevationM.copyOf(),
        originalElevationM = value.originalElevationM.copyOf(),
        conditionedElevationM = value.conditionedElevationM.copyOf(),
        precipitationM3PerYear = value.precipitationM3PerYear.copyOf(),
        lossesM3PerYear = value.lossesM3PerYear.copyOf(),
        localNetRunoffM3PerYear = value.localNetRunoffM3PerYear.copyOf(),
        drainage = copyDrainage(value.drainage),
        inheritedRiverCells = value.inheritedRiverCells.toSet(),
        actualBoundaryFlowByChild = value.actualBoundaryFlowByChild.toMap(),
        expectedBoundaryFlowByChild = value.expectedBoundaryFlowByChild.toMap(),
        parentCellToChild = value.parentCellToChild.toMap(),
        importedBoundaryFlowByChild = value.importedBoundaryFlowByChild.toMap(),
        importedBoundaryFlowByTransfer = value.importedBoundaryFlowByTransfer.toMap(),
        authoritativeDestinationByAnchor = value.authoritativeDestinationByAnchor.toMap(),
        mandatoryDownstream = value.mandatoryDownstream.toMap(),
        physicalSourceParentsByChild = value.physicalSourceParentsByChild.mapValues { it.value.toSet() },
        physicalBoundaryPorts = copyPhysicalPorts(value.physicalBoundaryPorts),
        actualBoundaryFlowByPort = value.actualBoundaryFlowByPort.toMap(),
        expectedBoundaryFlowByPort = value.expectedBoundaryFlowByPort.toMap(),
        transitPathCells = value.transitPathCells.toSet(),
        routingAnchorByChild = value.routingAnchorByChild?.copyOf(),
        expectedTerminalByChild = value.expectedTerminalByChild?.copyOf(),
        spatialFlowContract = copySpatialContract(value.spatialFlowContract),
        adaptiveRefinementPatches = copyAdaptivePatches(value.adaptiveRefinementPatches),
        adaptiveFlowPaths = value.adaptiveFlowPaths.map { it.copy(
            path = it.path.toList(), coarseContinuationChildCells = it.coarseContinuationChildCells.toList()
        ) },
        typedAdaptiveConnectorRoutes = value.typedAdaptiveConnectorRoutes.map { it.copy(vertices = it.vertices.toList()) },
        sharedBoundaryElevationByCrossing = value.sharedBoundaryElevationByCrossing.toMap(),
        lakeInflowByTerminalCellM3PerYear = value.lakeInflowByTerminalCellM3PerYear.toMap(),
        lakeInflowByLakeM3PerYear = value.lakeInflowByLakeM3PerYear.toMap(),
        regionalLakeGraph = value.regionalLakeGraph?.copy(
            nodes = value.regionalLakeGraph.nodes.toSet(), edges = value.regionalLakeGraph.edges.toList()
        ),
        refinedLakeFootprints = copyLakeFootprints(value.refinedLakeFootprints),
        lakeShorelines = copyShorelines(value.lakeShorelines),
        logicalDestinationByAnchor = value.logicalDestinationByAnchor.toMap(),
        lakeSpillwayOutflowM3PerYear = value.lakeSpillwayOutflowM3PerYear.toMap(),
        lakeSpillwayOutletChildByLake = value.lakeSpillwayOutletChildByLake.toMap(),
        lakeSpillwayOutletNodeByLake = value.lakeSpillwayOutletNodeByLake.toMap()
    )

    private fun copyDrainage(drainage: RegionalDrainageResult): RegionalDrainageResult = drainage.copy(
        downstream = drainage.downstream.copyOf(),
        conditionedElevationM = drainage.conditionedElevationM.copyOf(),
        accumulationM3PerYear = drainage.accumulationM3PerYear.copyOf(),
        terminalCells = drainage.terminalCells.toSet(),
        riverCells = drainage.riverCells.toSet(),
        nodeResidualM3PerYear = drainage.nodeResidualM3PerYear.copyOf()
    )

    private fun copyPhysicalPorts(ports: List<RegionalPhysicalBoundaryPort>): List<RegionalPhysicalBoundaryPort> =
        ports.map { it.copy(
            intermediateRegions = it.intermediateRegions.toList(),
            adaptiveConnectorPath = it.adaptiveConnectorPath.toList()
        ) }

    private fun copySpatialContract(contract: RegionalSpatialFlowContract?): RegionalSpatialFlowContract? =
        contract?.copy(
            ports = contract.ports.toList(),
            transitSegments = contract.transitSegments.toList(),
            ownershipTransfers = contract.ownershipTransfers.map { it.detachedCopy() }
        )

    private fun PhysicalBoundaryTransfer.detachedCopy(): PhysicalBoundaryTransfer = copy(
        intermediateRegions = intermediateRegions.toList(), crossings = crossings.toList()
    )

    private fun copyAdaptivePatches(patches: List<AdaptiveRefinementPatch>): List<AdaptiveRefinementPatch> =
        patches.map { patch -> patch.copy(
            nodes = patch.nodes.map { node -> node.copy(sourceContributions = node.sourceContributions.toList()) },
            connectors = patch.connectors.toList()
        ) }

    private fun copyLakeFootprints(
        footprints: Map<String, RegionalLakeFootprintFragment>
    ): Map<String, RegionalLakeFootprintFragment> = footprints.mapValues { (_, fragment) -> fragment.copy(
        floodedCoverageByL1Cell = fragment.floodedCoverageByL1Cell.toMap(),
        authoritativeParentFractions = fragment.authoritativeParentFractions.toMap(),
        physicalParentCells = fragment.physicalParentCells.toSet(),
        parentCellOwnership = fragment.parentCellOwnership.toMap()
    ) }

    private fun copyShorelines(
        shorelines: Map<String, RegionalLakeShorelineGeometry>
    ): Map<String, RegionalLakeShorelineGeometry> = shorelines.mapValues { (_, shoreline) -> shoreline.copy(
        wetL1Cells = shoreline.wetL1Cells.toSet(),
        wetSubcellCoverage = shoreline.wetSubcellCoverage.toMap(),
        shorelineSegments = shoreline.shorelineSegments.toList(),
        submergedBedElevationM = shoreline.submergedBedElevationM.toMap(),
        bedCorrectionBySubcellM = shoreline.bedCorrectionBySubcellM.toMap(),
        bathymetryAuditBySubcell = shoreline.bathymetryAuditBySubcell.toMap(),
        terrainReconciliationCorrectionBySubcellM = shoreline.terrainReconciliationCorrectionBySubcellM.toMap(),
        terrainFloodMeasurement = shoreline.terrainFloodMeasurement?.copy(
            floodedCells = shoreline.terrainFloodMeasurement.floodedCells.toSet()
        ),
        fractionalCellPolygons = shoreline.fractionalCellPolygons.mapValues { it.value.toList() }
    ) }
}
