package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.geography.regionalstage.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.GeneratedWorld
import kotlin.math.floor

data class RegionalTerrainConfig(
    val detail2KmPeakAmplitudeM: Double = 12.0,
    val detail1KmPeakAmplitudeM: Double = 4.0,
    val maxConditioningM: Double = 100.0,
    val riverThresholdM3PerYear: Double = 18_000_000.0
) {
    init {
        require(detail2KmPeakAmplitudeM >= 0.0 && detail1KmPeakAmplitudeM >= 0.0)
        require(maxConditioningM >= 0.0 && riverThresholdM3PerYear >= 0.0)
    }
}

/** Source-reconstructed logical lake outflow routed into its authoritative outlet-owner region. */
data class RegionalLakeSpillwayImport(
    val lakeId: String,
    val spillwayEdgeId: String,
    val outletParentCell: Int,
    val downstreamNode: String,
    val annualVolumeM3PerYear: Double
) {
    init {
        require(lakeId.isNotBlank() && spillwayEdgeId.isNotBlank() && downstreamNode.isNotBlank())
        require(outletParentCell >= 0 && annualVolumeM3PerYear.isFinite() && annualVolumeM3PerYear >= 0.0)
    }
}

/** Reconstructed authoritative transfer between two logical lakes; never injected into land runoff. */
data class RegionalLakeCascadeTransfer(
    val id: String,
    val fromLakeId: String,
    val toLakeId: String,
    val annualVolumeM3PerYear: Double,
    val spillwayParentCell: Int? = null,
    val outletParentCell: Int? = null,
    val parentRasterPath: List<Int> = emptyList()
) {
    init {
        require(id.isNotBlank() && fromLakeId.isNotBlank() && toLakeId.isNotBlank() && fromLakeId != toLakeId)
        require(annualVolumeM3PerYear.isFinite() && annualVolumeM3PerYear >= 0.0)
        require((spillwayParentCell == null) == (outletParentCell == null))
        require(parentRasterPath.isEmpty() || (parentRasterPath.size >= 2 &&
            parentRasterPath.first() == spillwayParentCell && parentRasterPath[1] == outletParentCell))
    }
}

data class RegionalPhysicalBoundaryPort(
    val transferId: String,
    val crossingX_M: Double,
    val crossingY_M: Double,
    val direction: String,
    val annualVolumeM3PerYear: Double,
    val fromCell: Int,
    val toCell: Int,
    val adjacentChildCell: Int,
    val drainageDestinationChildCell: Int,
    val intermediateRegions: List<RegionId>,
    val crossingSequenceIndex: Int = 0,
    val crossingId: String = transferId,
    val routingEntryChildCell: Int = adjacentChildCell,
    val adaptiveConnectorPath: List<RefinedCellId> = emptyList()
)

/** Physical regional D8 balance; lake-node and accounting-only terms are parallel diagnostics. */
data class RegionalResolvedWaterLedger(
    val region: RegionId,
    val landPrecipitationM3PerYear: Double,
    val lakePrecipitationM3PerYear: Double,
    val landLossesM3PerYear: Double,
    val lakeLossesM3PerYear: Double,
    val physicalBoundaryInflowM3PerYear: Double,
    val transitInflowM3PerYear: Double,
    val lakeSpillwayInflowM3PerYear: Double,
    val lakeAccountingInflowM3PerYear: Double,
    val physicalBoundaryOutflowM3PerYear: Double,
    val transitOutflowM3PerYear: Double,
    val lakeAccountingOutflowM3PerYear: Double,
    val terminalDischargeM3PerYear: Double,
    val residualM3PerYear: Double
)

/** One generated, research-only L1 region and its separately retained physical inventory. */
data class RegionalTerrainResult(
    val status: String,
    val region: RegionId,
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
    val message: String? = null,
    val inheritedRiverCells: Set<Int> = emptySet(),
    val actualBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val expectedBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val parentCellToChild: Map<Int, Int> = emptyMap(),
    val importedBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val importedBoundaryFlowByTransfer: Map<String, Double> = emptyMap(),
    val authoritativeDestinationByAnchor: Map<Int, Int> = emptyMap(),
    val mandatoryDownstream: Map<Int, Int> = emptyMap(),
    val physicalSourceParentsByChild: Map<Int, Set<Int>> = emptyMap(),
    val physicalBoundaryPorts: List<RegionalPhysicalBoundaryPort> = emptyList(),
    val actualBoundaryFlowByPort: Map<String, Double> = emptyMap(),
    val expectedBoundaryFlowByPort: Map<String, Double> = emptyMap(),
    val spatialFlowContract: RegionalSpatialFlowContract? = null,
    val transitPathCells: Set<Int> = emptySet(),
    val routingAnchorByChild: IntArray? = null,
    val expectedTerminalByChild: IntArray? = null,
    val adaptiveRefinementPatches: List<AdaptiveRefinementPatch> = emptyList(),
    val adaptiveFlowPaths: List<AdaptiveFlowPath> = emptyList(),
    val typedAdaptiveConnectorRoutes: List<TypedAdaptiveConnectorRoute> = emptyList(),
    val sharedBoundaryElevationByCrossing: Map<String, Double> = emptyMap(),
    val lakeInflowByTerminalCellM3PerYear: Map<Int, Double> = emptyMap(),
    val lakeInflowByLakeM3PerYear: Map<String, Double> = emptyMap(),
    val regionalLakeGraph: RegionalLakeGraph? = null,
    val refinedLakeFootprints: Map<String, RegionalLakeFootprintFragment> = emptyMap(),
    val lakeShorelines: Map<String, RegionalLakeShorelineGeometry> = emptyMap(),
    val logicalDestinationByAnchor: Map<Int, RegionalRouteDestination> = emptyMap(),
    val lakeSpillwayOutflowM3PerYear: Map<String, Double> = emptyMap(),
    val lakeSpillwayOutletChildByLake: Map<String, Int> = emptyMap(),
    val lakeSpillwayOutletNodeByLake: Map<String, String> = emptyMap(),
    val resolvedWaterLedger: RegionalResolvedWaterLedger? = null
)

/** Builds 250 m L1 terrain and conservative land-water inputs from one authoritative L0 solution. */
object RegionalTerrainGenerator {
    private const val WORLD_EXTENT_M = 350_000.0

    /** Parent endpoint cells are assigned once by canonical ownership; each source then lands on one child cell. */
    internal fun generate(
        world: GeneratedWorld,
        bounds: OwnedRegionBounds,
        regionSizeM: Double,
        cellSizeM: Int,
        graph: EffectiveHydrologyGraphV1,
        partition: RegionalPartitionResult,
        physicalInventory: List<PhysicalCellInventory>,
        config: RegionalTerrainConfig = RegionalTerrainConfig(),
        sharedBoundaryElevationByCrossing: Map<String, Double> = emptyMap(),
        lakeSpillwayImports: List<RegionalLakeSpillwayImport> = emptyList(),
        lakeCascadeTransfers: List<RegionalLakeCascadeTransfer> = emptyList(),
        precomputedSpatialContracts: Map<RegionId, RegionalSpatialFlowContract>? = null,
        precomputedGraphIdentity: String? = null,
        metrics: RegionalGenerationMetrics? = null
    ): RegionalTerrainResult {
        require(cellSizeM == 250 || cellSizeM == 125)
        require(regionSizeM > 0.0 && bounds.maxX > bounds.minX && bounds.maxY > bounds.minY)
        val width = floor((bounds.maxX - bounds.minX) / cellSizeM).toInt()
        val height = floor((bounds.maxY - bounds.minY) / cellSizeM).toInt()
        require(width > 1 && height > 1)
        val count = width * height
        val terrainStarted = metrics?.let { System.nanoTime() }
        val elevationField = RegionalElevationFieldBuilder().build(
            world, bounds, cellSizeM, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
        )
        val parentElevation = elevationField.parentElevationM
        val originalElevation = elevationField.originalElevationM
        terrainStarted?.let { metrics?.record("regional_terrain_refinement", System.nanoTime() - it) }

        val size = world.size
        val parentSpacing = WORLD_EXTENT_M / (size - 1)
        val contractStarted = metrics?.let { System.nanoTime() }
        val boundary = RegionalBoundaryPreparation().prepare(
            partition, bounds, width, height, cellSizeM, precomputedSpatialContracts
        )
        contractStarted?.let { metrics?.record("contract_projection_or_lookup", System.nanoTime() - it) }
        val spatialContract = boundary.spatialContract
        val spatialPorts = boundary.spatialPorts
        val outgoingSpatialPorts = boundary.outgoingSpatialPorts
        val outgoingTransfers = boundary.outgoingTransfers
        val incomingTransfers = boundary.incomingTransfers
        val crossingChild = boundary.crossingChild
        val portChildByTransferId = boundary.portChildByTransferId
        val transitSegments = boundary.transitSegments
        val transitDestinationByPort = boundary.transitDestinationByPort
        var regionalTransitPorts = boundary.transitPorts
        val childOwnership = RegionalParentChildOwnershipPreparation.prepare(
            RegionalParentChildOwnershipInput(
                partition, graph, bounds, width, height, cellSizeM, parentSpacing,
                outgoingTransfers, incomingTransfers, portChildByTransferId
            )
        )
        val parentToChild = childOwnership.parentToChild
        val parentCellByAnchor = childOwnership.parentCellByAnchor
        val zoneAnchorByChild = childOwnership.zoneAnchorByChild
        val regionParentCells = childOwnership.regionParentCells
        val childCellsByAnchor = childOwnership.childCellsByAnchor
        fun childFor(parentCell: Int): Int = childOwnership.childFor(parentCell)
        val sources = RegionalSourceAllocation().allocate(
            RegionalSourceAllocationInput(
                count, physicalInventory, partition.ownership, bounds.id, parentToChild, childCellsByAnchor,
                RegionalSourceGrid(bounds, width, height, cellSizeM, parentSpacing, size)
            )
        )
        val precipitation = sources.precipitationM3PerYear
        val losses = sources.lossesM3PerYear
        val localRunoff = sources.localNetRunoffM3PerYear
        val physicalSourceParentsByChild = sources.physicalSourceParentsByChild
        val physicalTermsByChildParent = sources.physicalTermsByChildParent

        val preparedLakeGeometry = RegionalLakeGeometryPreparation().prepare(
            RegionalLakeGeometryPreparationInput(
                world, bounds, width, height, cellSizeM, parentSpacing,
                physicalInventory, graph, partition, config
            ),
            metrics
        )
        val refinedLakeFootprints = preparedLakeGeometry.footprints
        val lakeSurfaceById = preparedLakeGeometry.surfaceElevationByLake
        val shorelineRefinement = preparedLakeGeometry.refinement
        val shorelineCellSize = preparedLakeGeometry.fineCellSizeM
        val shorelineWidth = preparedLakeGeometry.fineWidth
        val shorelineHeight = preparedLakeGeometry.fineHeight
        val shorelineTerrain = preparedLakeGeometry.sampledTerrainM
        val lakeTerminalCells = linkedSetOf<Int>()
        val lakeTerminals = RegionalLakeTerminalPreparationStage().prepare(
            graph.floodedLakeByCell, partition.ownership, bounds.id, ::childFor, lakeTerminalCells
        )
        val lakeIdByTerminalChild = lakeTerminals.lakeIdByTerminalChild
        lakeTerminals.collisionMessage?.let { collisionMessage ->
            val failed = RegionalDrainageResult(
                "UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                DoubleArray(count), lakeTerminalCells, emptySet(), 0.0, DoubleArray(count), Double.NaN,
                collisionMessage
            )
            return RegionalTerrainResult(
                "UNSUPPORTED_LAKE_GEOMETRY", bounds.id, bounds, cellSizeM, width, height,
                parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                failed, 0, Double.NaN, precomputedGraphIdentity ?: graphIdentity(graph), failed.message, spatialFlowContract = spatialContract
            )
        }
        val receiver = graph.routingReceivers.takeIf { it.size == size * size }?.toIntArray() ?: world.hydrology.downstream
        val boundaryFlowInputs = RegionalBoundaryFlowPreparation.prepare(
            RegionalBoundaryFlowRequest(
                graph, partition, bounds.id, parentToChild, lakeTerminalCells, outgoingTransfers,
                incomingTransfers, transitSegments, crossingChild, portChildByTransferId
            )
        )
        val terminals = boundaryFlowInputs.terminals
        val expectedByTerminal = boundaryFlowInputs.expectedByTerminalM3PerYear
        val imported = boundaryFlowInputs.importedFlowM3PerYear
        val importedByPort = boundaryFlowInputs.importedByPortM3PerYear
        val physicalTransferIds = partition.physicalTransfers.mapTo(hashSetOf()) { it.id }
        val cascadeIndexes = RegionalLakeCascadePreparation().index(lakeCascadeTransfers, physicalTransferIds)
        val cascadeSegmentByParentTransferId = cascadeIndexes.segmentByParentTransferId
        val firstCascadeParentTransferById = cascadeIndexes.firstParentTransferByCascadeId
        val externalLakeSpillwayInflowByLake = linkedMapOf<String, Double>()
        val lakeSpillwayOutflowM3PerYear = linkedMapOf<String, Double>()
        val lakeSpillwayOutletChildByLake = linkedMapOf<String, Int>()
        val lakeSpillwayOutletNodeByLake = linkedMapOf<String, String>()
        val cascadeOutflowByCrossing = linkedMapOf<String, Double>()
        val spillwayPreparation = RegionalLakeSpillwayPreparation()
        spillwayPreparation.importExternalSpillways(
            RegionalLakeExternalSpillwayInput(
                lakeSpillwayImports, partition.ownership, bounds.id, ::childFor, lakeIdByTerminalChild.values,
                imported, terminals, expectedByTerminal, externalLakeSpillwayInflowByLake,
                lakeSpillwayOutflowM3PerYear, lakeSpillwayOutletChildByLake
            )
        )
        spillwayPreparation.attributeCascadeCrossings(
            lakeCascadeTransfers, partition, bounds.id, outgoingTransfers, cascadeOutflowByCrossing,
            lakeSpillwayOutflowM3PerYear, lakeSpillwayOutletNodeByLake
        )
        RegionalParentTerminalPreparation.append(
            RegionalParentTerminalRequest(
                terminals, regionParentCells, receiver, parentToChild, world.fields.landMask,
                size, partition, bounds.id, outgoingTransfers
            )
        )

        val expectedTerminalByAnchor = RegionalParentDestinationPreparation.prepare(
            RegionalParentDestinationRequest(
                zoneAnchorByChild, parentCellByAnchor, regionParentCells, receiver, partition, bounds.id,
                parentToChild, terminals, outgoingTransfers, portChildByTransferId, graph, world.fields.landMask, size
            )
        )
        val lakeRoutingDestinations = RegionalLakeRoutingDestinationIntegration().apply(
            RegionalLakeRoutingDestinationInput(
                count, receiver, lakeIdByTerminalChild, graph.floodedLakeByCell,
                zoneAnchorByChild, expectedTerminalByAnchor, parentCellByAnchor,
                outgoingTransfers, cascadeSegmentByParentTransferId, firstCascadeParentTransferById,
                partition.ownership, bounds.id, portChildByTransferId
            )
        )
        val expectedTerminalByChild = lakeRoutingDestinations.expectedTerminalByChild
        val logicalDestinationByAnchor = lakeRoutingDestinations.logicalDestinationByAnchor
        if (expectedTerminalByChild.any { it < 0 }) {
            val message = "Authoritative L0 destination is unavailable for one or more L1 catchments"
            val failure = RegionalDrainageResult(
                "UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                DoubleArray(count), terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN, message
            )
            return RegionalTerrainResult(
                "UNSATISFIED_CONSTRAINTS", bounds.id, bounds, cellSizeM, width, height,
                parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                failure, 0, Double.NaN, precomputedGraphIdentity ?: graphIdentity(graph), message, spatialFlowContract = spatialContract
            )
        }
        val conditioningReferenceElevationM = DoubleArray(count) { cell ->
            val parent = parentCellByAnchor[zoneAnchorByChild[cell]]
            graph.conditionedElevationByCell.getOrNull(parent) ?: parentElevation[cell]
        }

        // The routing workspace adopts the route-coupled state once destination ownership is fixed.
        val routingWorkspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(zoneAnchorByChild, expectedTerminalByChild, expectedTerminalByAnchor, terminals),
            RegionalRoutingSourceState(localRunoff, physicalSourceParentsByChild, expectedByTerminal, imported),
            RegionalRoutingPortState(crossingChild, portChildByTransferId)
        )
        val routingInput = RegionalRoutingInput(
            bounds, width, height, cellSizeM, size, parentSpacing, parentToChild, parentCellByAnchor,
            receiver, partition.ownership, world.fields.landMask, originalElevation,
            conditioningReferenceElevationM, precipitation, losses, physicalTermsByChildParent,
            spatialPorts, sharedBoundaryElevationByCrossing, config.maxConditioningM,
            config.riverThresholdM3PerYear
        ) { xM, yM ->
            HierarchyPhase3A.sampleTerrain(
                world, xM, yM, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
            )
        }
        val mandatory = routingWorkspace.mandatoryDownstream
        val inheritedRiverCells = routingWorkspace.inheritedRiverCells
        val boundaryPathDestination = routingWorkspace.boundaryPathDestination
        val transitRouteRequests = routingWorkspace.transitRouteRequests
        val transitPathCells = routingWorkspace.transitPathCells
        val adaptivePatches = routingWorkspace.adaptivePatches
        val adaptiveFlowPaths = routingWorkspace.adaptiveFlowPaths
        val typedAdaptiveConnectorRoutes = routingWorkspace.typedAdaptiveConnectorRoutes
        val adaptiveRoutingEntryByPort = routingWorkspace.adaptiveRoutingEntryByPort
        val adaptiveConnectorPathByPort = routingWorkspace.adaptiveConnectorPathByPort
        val adaptiveRoutingStarted = metrics?.let { System.nanoTime() }
        var conflict: String? = null
        val regionalPathSearch = RegionalConflictAwarePathSearch()
        val adaptiveTransitResolver = RegionalAdaptiveTransitResolver(
            routingInput, routingWorkspace
        )
        val routeEmbedder = RegionalRouteEmbedder(
            routingInput, routingWorkspace, regionalPathSearch, incomingTransfers
        )
        val transitRoutingResult = RegionalTransitRoutingCoordinator(
            routingInput, routingWorkspace, adaptiveTransitResolver, routeEmbedder,
            RegionalTransitRoutingPlan(
                incomingTransfers, outgoingTransfers, transitSegments, cascadeSegmentByParentTransferId,
                firstCascadeParentTransferById, logicalDestinationByAnchor
            )
        ).route(conflict, regionalTransitPorts)
        conflict = transitRoutingResult.conflict
        regionalTransitPorts = transitRoutingResult.transitPorts
        conflict = RegionalParentRouteEmbedder(
            RegionalParentRoutingContext(
                routingInput, routingWorkspace, regionalPathSearch, routeEmbedder, graph,
                outgoingTransfers, regionParentCells, lakeIdByTerminalChild
            )
        ).embed(conflict)
        adaptiveRoutingStarted?.let { metrics?.record("adaptive_and_base_route_embedding", System.nanoTime() - it) }
        if (conflict != null) {
            val finalConflict = conflict ?: error("Missing regional routing failure detail")
            val transitRepresentabilityFailure =
                finalConflict.startsWith("Transit path") || finalConflict.startsWith("Transit entry") ||
                    finalConflict.startsWith("Transit exit") || finalConflict.startsWith("Transit ports") || finalConflict.startsWith("Independent transit")
            val conflictStatus = when {
                finalConflict.contains("search budget exhausted") || routingWorkspace.searchBudgetExhausted -> "SEARCH_BUDGET_EXHAUSTED"
                transitRepresentabilityFailure -> "UNSUPPORTED_TOPOLOGY_EMBEDDING"
                else -> "UNSATISFIED_CONSTRAINTS"
            }
            val failure = RegionalDrainageResult(
                conflictStatus, IntArray(count) { -2 }, originalElevation.copyOf(),
                DoubleArray(count), terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN, finalConflict
            )
            return RegionalTerrainResult(
                conflictStatus, bounds.id, bounds, cellSizeM, width, height,
                parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                failure, mandatory.size, Double.NaN, precomputedGraphIdentity ?: graphIdentity(graph), finalConflict,
                physicalBoundaryPorts = regionalTransitPorts, spatialFlowContract = spatialContract,
                parentCellToChild = parentToChild.indices.filter { parentToChild[it] >= 0 }
                    .associateWith { parentToChild[it] },
                expectedTerminalByChild = expectedTerminalByChild.copyOf(),
                logicalDestinationByAnchor = logicalDestinationByAnchor,
                routingAnchorByChild = zoneAnchorByChild.copyOf()
            )
        }
        // Boundary outflow cells remain terminal even if a high-flow parent edge is represented as a river trunk.
        val fixed = mandatory.filterKeys { it !in terminals }
        val duplicateOutputCell = SpatialTransferProjector.validateDistinctOutgoingPortCells(
            outgoingSpatialPorts.map { it to crossingChild.getValue(it.crossingId) }).firstOrNull()
        val (alignedTransitTerminals, alignedTransitAnchors) = AdaptiveRegionalRefinement.alignTypedTransitTerminals(
            expectedTerminalByChild, zoneAnchorByChild, localRunoff, imported,
            physicalSourceParentsByChild.indices.filterTo(linkedSetOf()) { physicalSourceParentsByChild[it].isNotEmpty() },
            typedAdaptiveConnectorRoutes
        )
        alignedTransitTerminals.copyInto(expectedTerminalByChild)
        alignedTransitAnchors.copyInto(zoneAnchorByChild)
        val drainageStarted = metrics?.let { System.nanoTime() }
        var resolvedDrainage = RegionalDrainageResolver.resolve(
            width, height, originalElevation, localRunoff, terminals,
            fixed, imported, config.riverThresholdM3PerYear, 1.0, config.maxConditioningM,
            zoneAnchorByChild, expectedTerminalByChild
        )
        drainageStarted?.let { metrics?.record("base_drainage_and_conditioning", System.nanoTime() - it) }
        val spillwayFeedback = RegionalLakeSpillwayFeedback().apply(
            RegionalLakeSpillwayFeedbackInput(
                graph, partition, bounds.id, parentToChild, physicalInventory, lakeIdByTerminalChild,
                expectedTerminalByChild, expectedTerminalByAnchor, physicalSourceParentsByChild,
                terminals, fixed, imported, zoneAnchorByChild, width, height, originalElevation,
                localRunoff, config, resolvedDrainage, conflict, lakeSpillwayOutflowM3PerYear,
                lakeSpillwayOutletChildByLake
            )
        )
        resolvedDrainage = spillwayFeedback.drainage
        conflict = spillwayFeedback.conflict
        val actualLakeSpillImports = spillwayFeedback.actualSpillwayImportsByChild
        val spillwayLakeTerminalCells = spillwayFeedback.spillwayLakeTerminalCells
        val repairResult = RegionalDrainageRepairCoordinator(routingInput, routingWorkspace)
            .repair(resolvedDrainage, fixed)
        resolvedDrainage = repairResult.drainage
        // Lake-dependent routing and bounded repair are complete. Transfer route-owned state
        // before diagnostics and snapshot publication; the workspace drops its mutable aliases.
        val routingResult = routingWorkspace.publish(fixed, repairResult.diagnostic)
        val drainage = RegionalSharedBoundaryConditioning.apply(
            resolvedDrainage, spatialPorts, sharedBoundaryElevationByCrossing, routingResult,
            originalElevation, bounds.id, config.maxConditioningM
        )
        val hydrologyCorrectionByL1CellM = DoubleArray(count) { cell ->
            drainage.conditionedElevationM[cell] - originalElevation[cell]
        }
        val lakeShorelines = RegionalLakeShorelineConstruction().construct(
            RegionalLakeShorelineConstructionInput(
                refinedLakeFootprints, lakeSurfaceById, bounds, width, height, shorelineRefinement,
                shorelineWidth, shorelineHeight, shorelineCellSize, shorelineTerrain,
                hydrologyCorrectionByL1CellM, config.maxConditioningM
            ),
            metrics
        )
        val flowEvidence = RegionalLakeFlowEvidenceBuilder().measure(
            RegionalLakeFlowMeasurementInput(
                drainage, routingResult, outgoingSpatialPorts, importedByPort, lakeCascadeTransfers,
                cascadeSegmentByParentTransferId, firstCascadeParentTransferById,
                lakeSpillwayOutletNodeByLake, lakeIdByTerminalChild, cascadeOutflowByCrossing
            )
        )
        val flowMeasured = flowEvidence.flowMeasured
        val cascadeLakeInflowCells = flowEvidence.cascadeLakeInflowCells
        val additionalCascadeOutflowByCrossing = flowEvidence.additionalCascadeOutflowByCrossing
        val discrepancy = flowEvidence.terminalDiscrepancyM3PerYear
        val terminalDiscrepancyDetail = flowEvidence.terminalDiscrepancyDetail
        val lakeWaterBalance = RegionalLakeWaterBalance().evaluate(
            RegionalLakeWaterBalanceInput(
                routingResult, bounds.id, partition, physicalInventory, actualLakeSpillImports,
                additionalCascadeOutflowByCrossing, drainage, spillwayLakeTerminalCells,
                cascadeLakeInflowCells, flowMeasured
            )
        )
        val lakeAccountingIn = lakeWaterBalance.accountingInM3PerYear
        val lakeAccountingOut = lakeWaterBalance.accountingOutM3PerYear
        val lakeNetPhysicalInput = lakeWaterBalance.physicalNetInputM3PerYear
        val routedLakeNodeInput = lakeWaterBalance.routedLakeNodeInputM3PerYear
        val totalOut = lakeWaterBalance.totalOutflowM3PerYear
        val residual = lakeWaterBalance.residualM3PerYear
        val sourceDiscrepancy = RegionalSourceBudgetEvidence.measure(
            graph, partition, physicalInventory, bounds.id
        )
        val destinationDiagnostic = RegionalDestinationMismatchDiagnostics.describe(
            RegionalDestinationMismatchInput(
                drainage, routingResult, count, physicalInventory, partition.ownership, parentToChild,
                graph, world, size, receiver, lakeIdByTerminalChild, spatialPorts, incomingTransfers,
                outgoingTransfers, bounds.id
            )
        )
        val actualByPort = flowEvidence.actualByPort
        val waterAccountingStarted = metrics?.let { System.nanoTime() }
        val resolvedWaterLedger = RegionalWaterAccounting().evaluate(
            RegionalWaterAccountingInput(
                region = bounds.id,
                precipitationM3PerYear = precipitation,
                lossesM3PerYear = losses,
                physicalInventory = physicalInventory,
                ownership = partition.ownership,
                spatialPorts = spatialPorts,
                outgoingSpatialPorts = outgoingSpatialPorts,
                transitPorts = regionalTransitPorts,
                transitSegments = transitSegments,
                actualFlowByPort = actualByPort,
                drainage = drainage,
                totalOutflowM3PerYear = totalOut,
                lakeAccountingInM3PerYear = lakeAccountingIn,
                lakeAccountingOutM3PerYear = lakeAccountingOut,
                externalLakeSpillwayInflowM3PerYear = externalLakeSpillwayInflowByLake.values.sum(),
                routedLakeNodeInputM3PerYear = routedLakeNodeInput
            )
        )
        waterAccountingStarted?.let { metrics?.record("water_accounting", System.nanoTime() - it) }
        val expectedByPort = flowEvidence.expectedByPort
        val portDiscrepancy = flowEvidence.portDiscrepancyM3PerYear
        val portDiscrepancyDetail = flowEvidence.portDiscrepancyDetail
        val connectorElevationValid = RegionalConnectorElevationQualification.isValid(
            routingResult.typedAdaptiveConnectorRoutes, sharedBoundaryElevationByCrossing,
            drainage, config.maxConditioningM
        )
        val lakeInflows = RegionalLakeFlowEvidenceBuilder().attributeLakeInflows(
            lakeIdByTerminalChild, drainage.accumulationM3PerYear
        )
        val lakeInflowByTerminalCell = lakeInflows.byTerminalCellM3PerYear
        val lakeInflowByLake = lakeInflows.byLakeM3PerYear
        val bathymetryAuditedLakeShorelines = RegionalLakeBathymetryReconciliation().reconcile(
            RegionalLakeBathymetryInput(
                lakeShorelines, refinedLakeFootprints, width, shorelineHeight, shorelineCellSize,
                originalElevation, drainage.conditionedElevationM, shorelineTerrain, config.maxConditioningM
            )
        )
        val validationStarted = metrics?.let { System.nanoTime() }
        val lakeGraphEvidence = RegionalLakeGraphIntegration().assemble(
            RegionalLakeGraphIntegrationInput(
                drainage, routingResult, bounds.id, spatialPorts, importedByPort, actualByPort,
                cascadeOutflowByCrossing, lakeIdByTerminalChild, lakeInflowByTerminalCell,
                lakeSpillwayOutflowM3PerYear, lakeSpillwayOutletChildByLake, lakeCascadeTransfers,
                lakeSpillwayOutletNodeByLake
            )
        )
        val regionalLakeGraph = lakeGraphEvidence.graph
        val lakeGraphValidation = lakeGraphEvidence.validation
        val shorelineQualification = RegionalLakeShorelineQualificationEvidence().evaluate(
            refinedLakeFootprints, bathymetryAuditedLakeShorelines, lakeSurfaceById,
            bounds, cellSizeM, config.maxConditioningM
        )
        val fractionalFootprintsValid = shorelineQualification.fractionalFootprintsValid
        val shorelineFailure = shorelineQualification.failure
        val shorelineQualified = shorelineQualification.shorelineQualified
        val qualification = RegionalQualification().evaluate(
            RegionalQualificationEvidence(
                routingConflict = conflict != null,
                drainageStatus = drainage.status,
                boundaryDiscrepancyM3PerYear = discrepancy,
                portDiscrepancyM3PerYear = portDiscrepancy,
                waterResidualM3PerYear = residual,
                sourceDiscrepancyM3PerYear = sourceDiscrepancy,
                hasDuplicateOutputCell = duplicateOutputCell != null,
                adaptiveConnectorElevationValid = connectorElevationValid,
                ledgerResidualM3PerYear = resolvedWaterLedger.residualM3PerYear,
                lakeGraphValid = lakeGraphValidation.valid,
                fractionalFootprintsValid = fractionalFootprintsValid,
                shorelineQualified = shorelineQualified
            )
        )
        val accepted = qualification.accepted
        val status = qualification.status
        val message = if (status == "PASS") null else RegionalFailureMessageAssembly.assemble(
            RegionalFailureMessageInput(
                status, conflict, drainage.message, destinationDiagnostic, lakeGraphValidation.issues,
                fractionalFootprintsValid, shorelineFailure, duplicateOutputCell?.crossingIds,
                duplicateOutputCell?.rasterCell, connectorElevationValid, discrepancy,
                terminalDiscrepancyDetail, portDiscrepancy, portDiscrepancyDetail, residual,
                routingResult.localRunoff.sum(), routingResult.imported.values.sum() - actualLakeSpillImports.values.sum(),
                lakeNetPhysicalInput, lakeAccountingIn, lakeAccountingOut, totalOut,
                spillwayLakeTerminalCells.sumOf { drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } },
                actualLakeSpillImports.values.sum(), sourceDiscrepancy
            )
        )
        validationStarted?.let { metrics?.record("runtime_validation", System.nanoTime() - it) }
        val regionalPhysicalPorts = RegionalPhysicalPortPublication.publish(
            outgoingTransfers, incomingTransfers, boundary, routingResult, regionalTransitPorts
        )
        return RegionalSnapshotAssembler().assemble(
            core = RegionalSnapshotCore(
                status, bounds, cellSizeM, width, height, parentElevation, originalElevation,
                drainage.conditionedElevationM, precipitation, losses, routingResult.localRunoff, drainage,
                routingResult.mandatoryDownstream.size, discrepancy,
                precomputedGraphIdentity ?: graphIdentity(graph), message
            ),
            flows = RegionalSnapshotFlows(
                routingResult.inheritedRiverCells,
                routingResult.expectedByTerminal.keys.associateWith { cell ->
                    drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 }
                },
                routingResult.expectedByTerminal.toMap(),
                regionParentCells.associateWith { parentToChild[it] },
                routingResult.imported.toMap(),
                incomingTransfers.associate { it.id to it.annualVolumeM3 } +
                    transitSegments.associate { it.fromPortId to it.annualVolumeM3PerYear } + importedByPort,
                routingResult.expectedTerminalByAnchor.toMap(),
                routingResult.fixedDownstream.toMap(),
                routingResult.physicalSourceParentsByChild.indices
                    .filter { routingResult.physicalSourceParentsByChild[it].isNotEmpty() }
                    .associateWith { routingResult.physicalSourceParentsByChild[it].toSet() },
                regionalPhysicalPorts,
                actualByPort,
                expectedByPort,
                spatialContract,
                routingResult.transitPathCells.toSet(),
                sharedBoundaryElevationByCrossing.toMap()
            ),
            adaptive = RegionalSnapshotAdaptive(
                routingResult.zoneAnchorByChild.copyOf(), routingResult.expectedTerminalByChild.copyOf(),
                routingResult.adaptivePatches.toList(), routingResult.adaptiveFlowPaths.toList(),
                routingResult.typedAdaptiveConnectorRoutes.toList()
            ),
            lakes = RegionalSnapshotLakes(
                lakeInflowByTerminalCell, lakeInflowByLake, regionalLakeGraph, refinedLakeFootprints,
                bathymetryAuditedLakeShorelines, logicalDestinationByAnchor,
                lakeSpillwayOutflowM3PerYear.toMap(), lakeSpillwayOutletChildByLake.toMap(),
                lakeSpillwayOutletNodeByLake.toMap(), resolvedWaterLedger
            )
        )
    }

    /** Deterministic terrain-aware D8 path that cannot cross a different L0 destination zone. */
    internal fun constrainedPath(
        start: Int, end: Int, width: Int, height: Int, destination: Int,
        destinationByChild: IntArray, elevation: DoubleArray, terminals: Set<Int>
    ): IntArray? = RegionalConstrainedPathSearch.search(
        start, end, width, height, destination, destinationByChild, elevation, terminals
    )

    internal fun graphIdentity(graph: EffectiveHydrologyGraphV1): String = EffectiveHydrologyGraphIdentity.compute(graph)
}
