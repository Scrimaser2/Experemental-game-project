package com.dungeonMaster.geography

import com.dungeonMaster.spatial.*

/** Read-only facade over the cached result. Mutable arrays and nested collections are detached on access. */
class RegionalTerrainSnapshot internal constructor(private val value: RegionalTerrainResult) {
    private val elevationArrayCopyCount = java.util.concurrent.atomic.AtomicInteger()
    internal val elevationArrayCopiesForVerification: Int get() = elevationArrayCopyCount.get()
    val region: RegionId get() = value.region
    val status: String get() = value.status
    val qualificationScope: String get() = "regional-generation; independent lake closure not implied"
    val regionalMeasurementsComplete: Boolean get() = value.status == "PASS" && value.resolvedWaterLedger != null
    val bounds: OwnedRegionBounds get() = value.bounds
    val cellSizeM: Int get() = value.cellSizeM
    val width: Int get() = value.width
    val height: Int get() = value.height
    val graphIdentity: String get() = value.graphIdentity
    val message: String? get() = value.message
    val lakeIds: Set<String> get() = value.refinedLakeFootprints.keys.toSet()
    val unsupportedComponents: List<String>
        get() = if (regionalMeasurementsComplete) emptyList() else listOf(value.status, value.message ?: "regional measurements incomplete")

    fun originalElevationM(): DoubleArray { elevationArrayCopyCount.incrementAndGet(); return value.originalElevationM.copyOf() }
    fun conditionedElevationM(): DoubleArray { elevationArrayCopyCount.incrementAndGet(); return value.conditionedElevationM.copyOf() }
    /** Safe scalar reads avoid copying an entire regional raster for point queries. */
    fun originalAt(index: Int): Double = value.originalElevationM[index]
    fun conditionedAt(index: Int): Double = value.conditionedElevationM[index]
    fun precipitationM3PerYear(): DoubleArray = value.precipitationM3PerYear.copyOf()
    fun localNetRunoffM3PerYear(): DoubleArray = value.localNetRunoffM3PerYear.copyOf()
    fun downstream(): IntArray = value.drainage.downstream.copyOf()

    /** Narrow detached views avoid copying raster layers when spatial consumers only need detail geometry. */
    fun adaptiveRefinementPatches(): List<AdaptiveRefinementPatch> = java.util.Collections.unmodifiableList(
        value.adaptiveRefinementPatches.map { patch -> patch.copy(
            nodes = java.util.Collections.unmodifiableList(patch.nodes.map { node -> node.copy(
                sourceContributions = java.util.Collections.unmodifiableList(node.sourceContributions.toList())
            ) }),
            connectors = java.util.Collections.unmodifiableList(patch.connectors.toList())
        ) }
    )
    fun typedAdaptiveConnectorRoutes(): List<TypedAdaptiveConnectorRoute> = java.util.Collections.unmodifiableList(
        value.typedAdaptiveConnectorRoutes.map { it.copy(vertices = java.util.Collections.unmodifiableList(it.vertices.toList())) }
    )
    fun physicalBoundaryPorts(): List<RegionalPhysicalBoundaryPort> = java.util.Collections.unmodifiableList(
        value.physicalBoundaryPorts.map { port -> port.copy(
            intermediateRegions = java.util.Collections.unmodifiableList(port.intermediateRegions.toList()),
            adaptiveConnectorPath = java.util.Collections.unmodifiableList(port.adaptiveConnectorPath.toList())
        ) }
    )
    fun spatialBoundaryPorts(): List<SpatialBoundaryPort> = java.util.Collections.unmodifiableList(
        value.spatialFlowContract?.ports.orEmpty().map { it.copy() }
    )
    fun lakeFootprintCellIndices(): Map<String, Set<Int>> = java.util.Collections.unmodifiableMap(
        value.refinedLakeFootprints.mapValues { (_, fragment) -> java.util.Collections.unmodifiableSet(fragment.floodedCoverageByL1Cell.keys.toSet()) }
    )

    /** Returns a detached result with copied arrays and nested collections. */
    fun copyResult(): RegionalTerrainResult = value.copy(
        parentElevationM = value.parentElevationM.copyOf(),
        originalElevationM = value.originalElevationM.copyOf(),
        conditionedElevationM = value.conditionedElevationM.copyOf(),
        precipitationM3PerYear = value.precipitationM3PerYear.copyOf(),
        lossesM3PerYear = value.lossesM3PerYear.copyOf(),
        localNetRunoffM3PerYear = value.localNetRunoffM3PerYear.copyOf(),
        drainage = value.drainage.copy(
            downstream = value.drainage.downstream.copyOf(),
            conditionedElevationM = value.drainage.conditionedElevationM.copyOf(),
            accumulationM3PerYear = value.drainage.accumulationM3PerYear.copyOf(),
            terminalCells = value.drainage.terminalCells.toSet(),
            riverCells = value.drainage.riverCells.toSet(),
            nodeResidualM3PerYear = value.drainage.nodeResidualM3PerYear.copyOf()
        ),
        inheritedRiverCells = value.inheritedRiverCells.toSet(),
        actualBoundaryFlowByChild = value.actualBoundaryFlowByChild.toMap(),
        expectedBoundaryFlowByChild = value.expectedBoundaryFlowByChild.toMap(),
        parentCellToChild = value.parentCellToChild.toMap(),
        importedBoundaryFlowByChild = value.importedBoundaryFlowByChild.toMap(),
        importedBoundaryFlowByTransfer = value.importedBoundaryFlowByTransfer.toMap(),
        authoritativeDestinationByAnchor = value.authoritativeDestinationByAnchor.toMap(),
        mandatoryDownstream = value.mandatoryDownstream.toMap(),
        physicalSourceParentsByChild = value.physicalSourceParentsByChild.mapValues { it.value.toSet() },
        physicalBoundaryPorts = value.physicalBoundaryPorts.map { it.copy(
            intermediateRegions = it.intermediateRegions.toList(),
            adaptiveConnectorPath = it.adaptiveConnectorPath.toList()
        ) },
        actualBoundaryFlowByPort = value.actualBoundaryFlowByPort.toMap(),
        expectedBoundaryFlowByPort = value.expectedBoundaryFlowByPort.toMap(),
        transitPathCells = value.transitPathCells.toSet(),
        routingAnchorByChild = value.routingAnchorByChild?.copyOf(),
        expectedTerminalByChild = value.expectedTerminalByChild?.copyOf(),
        spatialFlowContract = value.spatialFlowContract?.copy(
            ports = value.spatialFlowContract.ports.toList(),
            transitSegments = value.spatialFlowContract.transitSegments.toList(),
            ownershipTransfers = value.spatialFlowContract.ownershipTransfers.map { it.detachedCopy() }
        ),
        adaptiveRefinementPatches = value.adaptiveRefinementPatches.map { patch -> patch.copy(
            nodes = patch.nodes.map { node -> node.copy(sourceContributions = node.sourceContributions.toList()) },
            connectors = patch.connectors.toList()
        ) },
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
        refinedLakeFootprints = value.refinedLakeFootprints.mapValues { (_, fragment) -> fragment.copy(
            floodedCoverageByL1Cell = fragment.floodedCoverageByL1Cell.toMap(),
            authoritativeParentFractions = fragment.authoritativeParentFractions.toMap(),
            physicalParentCells = fragment.physicalParentCells.toSet(),
            parentCellOwnership = fragment.parentCellOwnership.toMap()
        ) },
        lakeShorelines = value.lakeShorelines.mapValues { (_, shoreline) -> shoreline.copy(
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
        ) },
        logicalDestinationByAnchor = value.logicalDestinationByAnchor.toMap(),
        lakeSpillwayOutflowM3PerYear = value.lakeSpillwayOutflowM3PerYear.toMap(),
        lakeSpillwayOutletChildByLake = value.lakeSpillwayOutletChildByLake.toMap(),
        lakeSpillwayOutletNodeByLake = value.lakeSpillwayOutletNodeByLake.toMap()
    )

    private fun PhysicalBoundaryTransfer.detachedCopy(): PhysicalBoundaryTransfer = copy(
        intermediateRegions = intermediateRegions.toList(), crossings = crossings.toList()
    )
}
