package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.GeneratedWorld
import java.security.MessageDigest
import java.util.PriorityQueue
import kotlin.math.floor
import kotlin.math.roundToInt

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
        val parentElevation = DoubleArray(count)
        val originalElevation = DoubleArray(count)
        var index = 0
        for (y in 0 until height) for (x in 0 until width) {
            val wx = bounds.minX + (x + .5) * cellSizeM
            val wy = bounds.minY + (y + .5) * cellSizeM
            parentElevation[index] = HierarchyPhase3A.sampleParentElevation(world, wx, wy)
            originalElevation[index] = HierarchyPhase3A.sampleTerrain(
                world, wx, wy,
                config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
            )
            index++
        }
        terrainStarted?.let { metrics?.record("regional_terrain_refinement", System.nanoTime() - it) }

        val precipitation = DoubleArray(count)
        val losses = DoubleArray(count)
        val localRunoff = DoubleArray(count)
        val physicalSourceParentsByChild = Array(count) { linkedSetOf<Int>() }
        val physicalTermsByChildParent = Array(count) { linkedMapOf<Int, DoubleArray>() }
        val size = world.size
        val parentSpacing = WORLD_EXTENT_M / (size - 1)
        val parentToChild = IntArray(size * size) { -1 }
        val parentCellByAnchor = IntArray(count) { -1 }
        fun childFor(parentCell: Int): Int {
            val px = parentCell % size
            val py = parentCell / size
            val wx = px * parentSpacing
            val wy = py * parentSpacing
            val x = floor((wx - bounds.minX) / cellSizeM).toInt().coerceIn(0, width - 1)
            val y = floor((wy - bounds.minY) / cellSizeM).toInt().coerceIn(0, height - 1)
            return y * width + x
        }

        val outgoingTransfers = partition.physicalTransfers.filter { it.fromRegion == bounds.id }
        val incomingTransfers = partition.physicalTransfers.filter { it.toRegion == bounds.id }
        fun boundaryChild(crossingX_M: Double, crossingY_M: Double): Int {
            val cx = crossingX_M.coerceIn(bounds.minX + cellSizeM / 2.0, bounds.maxX - cellSizeM / 2.0)
            val cy = crossingY_M.coerceIn(bounds.minY + cellSizeM / 2.0, bounds.maxY - cellSizeM / 2.0)
            val x = kotlin.math.round((cx - bounds.minX) / cellSizeM - 0.5).toInt().coerceIn(0, width - 1)
            val y = kotlin.math.round((cy - bounds.minY) / cellSizeM - 0.5).toInt().coerceIn(0, height - 1)
            return y * width + x
        }

        val contractStarted = metrics?.let { System.nanoTime() }
        val spatialContracts = precomputedSpatialContracts ?: SpatialTransferProjector.project(partition)
        contractStarted?.let { metrics?.record("contract_projection_or_lookup", System.nanoTime() - it) }
        val spatialContract = spatialContracts[bounds.id]
        val spatialPorts = spatialContract?.ports.orEmpty()
        val crossingChild = spatialPorts.associate { it.crossingId to boundaryChild(it.xM, it.yM) }.toMutableMap()
        val outgoingSpatialPorts = spatialPorts.filter { it.sourceRegion == bounds.id }
        val distinctPortCells = SpatialTransferProjector.assignDistinctBoundaryCells(
            spatialPorts,
            bounds, width, height, cellSizeM
        )
        distinctPortCells?.forEach { (crossingId, child) -> crossingChild[crossingId] = child }
        fun endpointCrossing(transfer: PhysicalBoundaryTransfer, outgoing: Boolean): PhysicalBoundaryCrossing =
            (transfer.crossings.ifEmpty {
                listOf(
                    PhysicalBoundaryCrossing(
                        transfer.crossingX_M, transfer.crossingY_M,
                        transfer.fromRegion, transfer.toRegion
                    )
                )
            }).let { if (outgoing) it.first() else it.last() }

        val portChildByTransferId = (outgoingTransfers.map { it to true } + incomingTransfers.map { it to false })
            .associate { (transfer, outgoing) ->
                val sequence = if (outgoing) 0 else transfer.crossings.lastIndex.coerceAtLeast(0)
                val crossingId = "${transfer.id}#crossing:$sequence"
                transfer.id to (crossingChild[crossingId] ?: endpointCrossing(
                    transfer,
                    outgoing
                ).let { boundaryChild(it.crossingX_M, it.crossingY_M) })
            }.toMutableMap()
        val transitSegments = spatialContract?.transitSegments.orEmpty()
        val transitDestinationByPort = buildMap {
            transitSegments.forEach { segment ->
                put(segment.fromPortId, crossingChild.getValue(segment.toPortId))
                put(segment.toPortId, crossingChild.getValue(segment.toPortId))
            }
        }
        var regionalTransitPorts = spatialPorts.filter { it.crossingId in transitDestinationByPort }.map { port ->
            RegionalPhysicalBoundaryPort(
                port.parentTransferId, port.xM, port.yM,
                if (port.destinationRegion == bounds.id) "IN" else "OUT", port.annualVolumeM3PerYear,
                port.parentFromCell, port.parentToCell, crossingChild.getValue(port.crossingId),
                transitDestinationByPort.getValue(port.crossingId), listOf(bounds.id),
                port.crossingSequenceIndex, port.crossingId
            )
        }
        val regionParentCells = partition.ownership.byCell.indices.filter { partition.ownership.owner(it) == bounds.id }
        if (regionParentCells.isEmpty()) error("Region ${bounds.id} owns no parent cells")
        val zoneAnchorByChild = IntArray(count)
        for (y in 0 until height) for (x in 0 until width) {
            val wx = bounds.minX + (x + .5) * cellSizeM
            val wy = bounds.minY + (y + .5) * cellSizeM
            val nearest = regionParentCells.minBy { parentCell ->
                val dx = parentCell % size * parentSpacing - wx
                val dy = parentCell / size * parentSpacing - wy
                dx * dx + dy * dy
            }
            val anchor = childFor(nearest)
            zoneAnchorByChild[y * width + x] = anchor
            parentCellByAnchor[anchor] = nearest
        }
        // Child cells are source-owned by one L0 parent footprint, with an anchored continuation on its graph route.
        for (parentCell in regionParentCells) {
            val anchor = childFor(parentCell)
            zoneAnchorByChild[anchor] = anchor
            parentCellByAnchor[anchor] = parentCell
            parentToChild[parentCell] = anchor
        }
        (outgoingTransfers + incomingTransfers).forEach { transfer ->
            val port = portChildByTransferId.getValue(transfer.id)
            val parent = if (transfer.fromRegion == bounds.id) transfer.fromCell else transfer.toCell
            val anchor = childFor(parent)
            if (port == anchor || zoneAnchorByChild[port] != port) zoneAnchorByChild[port] = anchor
        }
        graph.floodedLakeByCell.toSortedMap().forEach { (parentCell, _) ->
            if (parentCell !in partition.ownership.byCell.indices || partition.ownership.owner(parentCell) != bounds.id) return@forEach
            val lakeChild = childFor(parentCell)
            zoneAnchorByChild[lakeChild] = lakeChild
            if (parentCellByAnchor[lakeChild] < 0) parentCellByAnchor[lakeChild] = parentCell
        }
        val childCellsByAnchor = zoneAnchorByChild.indices.groupBy { zoneAnchorByChild[it] }
        for (item in physicalInventory) {
            if (partition.ownership.owner(item.cell) != bounds.id) continue
            parentToChild[item.cell] = childFor(item.cell)
            val child = parentToChild[item.cell]
            val physicalTerms = PhysicalWaterTermSplitter.split(item)
            val ownedChildren = childCellsByAnchor[child].orEmpty()
            val weights =
                footprintWeights(item, child, ownedChildren, bounds, width, height, cellSizeM, parentSpacing, size)
            val allocatedTerms = PhysicalWaterTermSplitter.allocate(physicalTerms, weights)
            weights.forEach { (childCell, _) ->
                val allocated = allocatedTerms.getValue(childCell)
                precipitation[childCell] += allocated.landPrecipitationM3PerYear
                losses[childCell] += allocated.landLossesM3PerYear
                localRunoff[childCell] += allocated.landNetRunoffM3PerYear
                if (allocated.landPrecipitationM3PerYear > 0.0) physicalSourceParentsByChild[childCell] += item.cell
                val terms = physicalTermsByChildParent[childCell].getOrPut(item.cell) { DoubleArray(2) }
                terms[0] += allocated.landPrecipitationM3PerYear
                terms[1] += allocated.landLossesM3PerYear
            }
        }
        // Independent precipitation/loss allocation may leave a negative zero-scale
        // residual when the two authoritative terms are equal. Remove only that
        // floating-point cancellation; materially negative runoff remains rejected.
        localRunoff.indices.forEach { child ->
            if (localRunoff[child] < 0.0 && localRunoff[child] >= -1e-9) localRunoff[child] = 0.0
        }

        val footprintStarted = metrics?.let { System.nanoTime() }
        val refinedLakeFootprints = RegionalLakeFootprintRefiner.refine(
            physicalInventory.asSequence()
                .filter { it.lakeId != null && it.floodedFraction > 0.0 && it.physicalAreaM2 > 0.0 }
                .map { item ->
                    val x = item.cell % size * parentSpacing
                    val y = item.cell / size * parentSpacing
                    AuthoritativeLakeParentFraction(
                        item.lakeId!!, item.cell, item.floodedFraction,
                        item.physicalAreaM2, x, y, partition.ownership.owner(item.cell)
                    )
                }.toList(), bounds, width, height, cellSizeM
        )
        footprintStarted?.let { metrics?.record("lake_footprint_allocation", System.nanoTime() - it) }
        val lakeSurfaceById =
            graph.lakeEquilibria.associate { it.lakeNodeId.removePrefix("lake-node:") to it.surfaceElevationM }
        val shorelineRefinement = 4
        val shorelineCellSize = cellSizeM.toDouble() / shorelineRefinement
        val shorelineWidth = width * shorelineRefinement
        val shorelineHeight = height * shorelineRefinement
        val overlayStarted = metrics?.let { System.nanoTime() }
        // A 4× elevation overlay is only consumed by local lake refinement below. Avoid
        // allocating and sampling 65k cells for the common lake-free regional request.
        val shorelineTerrain = if (refinedLakeFootprints.isEmpty()) DoubleArray(0)
        else DoubleArray(shorelineWidth * shorelineHeight)
        for (child in shorelineTerrain.indices) {
            val x = child % shorelineWidth;
            val y = child / shorelineWidth
            val wx = bounds.minX + (x + .5) * shorelineCellSize
            val wy = bounds.minY + (y + .5) * shorelineCellSize
            shorelineTerrain[child] = HierarchyPhase3A.sampleTerrain(
                world, wx, wy,
                config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
            )
        }
        overlayStarted?.let { metrics?.record("lake_overlay_generation", System.nanoTime() - it) }
        val terminals = linkedSetOf<Int>()
        val lakeIdByTerminalChild = linkedMapOf<Int, String>()
        graph.floodedLakeByCell.toSortedMap().forEach { (parentCell, lakeNodeId) ->
            if (parentCell !in partition.ownership.byCell.indices || partition.ownership.owner(parentCell) != bounds.id) return@forEach
            val child = childFor(parentCell)
            val lakeId = lakeNodeId.removePrefix("lake-node:")
            val previous = lakeIdByTerminalChild.putIfAbsent(child, lakeId)
            if (previous != null && previous != lakeId) {
                val failed = RegionalDrainageResult(
                    "UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                    DoubleArray(count), terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN,
                    "Distinct logical lakes $previous and $lakeId map to one coarse child cell $child"
                )
                return RegionalTerrainResult(
                    "UNSUPPORTED_LAKE_GEOMETRY", bounds.id, bounds, cellSizeM, width, height,
                    parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                    failed, 0, Double.NaN, precomputedGraphIdentity ?: graphIdentity(graph), failed.message, spatialFlowContract = spatialContract
                )
            }
        }
        terminals += lakeIdByTerminalChild.keys
        val expectedByTerminal = linkedMapOf<Int, Double>()
        outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + transfer.annualVolumeM3
        }
        // Transit ports are spatial nodes. Their inherited flow is injected at the incoming
        // crossing and discharged at the next crossing; the ownership edge itself is not re-added.
        transitSegments.forEach { segment ->
            val exit = crossingChild[segment.toPortId] ?: error("Missing transit exit ${segment.toPortId}")
            terminals += exit
            expectedByTerminal[exit] = (expectedByTerminal[exit] ?: 0.0) + segment.annualVolumeM3PerYear
        }
        // Existing effective terminal graph nodes are valid outlets for world/ocean edges with no region crossing.
        graph.edges.filter { edge ->
            edge.type in setOf("OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") && edge.parentCell != null &&
                edge.parentCell in parentToChild.indices && partition.ownership.owner(edge.parentCell) == bounds.id && edge.annualVolumeM3 > 0.0
        }.forEach { edge ->
            val child = childFor(edge.parentCell!!)
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + edge.annualVolumeM3
        }
        val imported = linkedMapOf<Int, Double>()
        val importedByPort = linkedMapOf<String, Double>()
        val physicalTransferIds = partition.physicalTransfers.mapTo(hashSetOf()) { it.id }
        val cascadeSegmentByParentTransferId = buildMap<String, Triple<RegionalLakeCascadeTransfer, Int, Int>> {
            lakeCascadeTransfers.forEach { cascade ->
                val path = cascade.parentRasterPath
                val crossingIndices = path.zipWithNext().mapIndexedNotNull { index, (from, to) ->
                    "raster:$from:$to".takeIf { it in physicalTransferIds }?.let { index }
                }
                val finalCrossingIndex = crossingIndices.lastOrNull() ?: return@forEach
                crossingIndices.forEach { index ->
                    val id = "raster:${path[index]}:${path[index + 1]}"
                    require(put(id, Triple(cascade, index, finalCrossingIndex)) == null) {
                        "Multiple authoritative lake cascades claim physical transfer $id"
                    }
                }
            }
        }
        val firstCascadeParentTransferById = lakeCascadeTransfers.mapNotNull { cascade ->
            cascade.parentRasterPath.zipWithNext().firstOrNull { (from, to) ->
                "raster:$from:$to" in physicalTransferIds
            }?.let { (from, to) -> cascade.id to "raster:$from:$to" }
        }.toMap()
        val externalLakeSpillwayInflowByLake = linkedMapOf<String, Double>()
        val lakeSpillwayOutflowM3PerYear = linkedMapOf<String, Double>()
        val lakeSpillwayOutletChildByLake = linkedMapOf<String, Int>()
        val lakeSpillwayOutletNodeByLake = linkedMapOf<String, String>()
        val cascadeOutflowByCrossing = linkedMapOf<String, Double>()
        incomingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
            imported[child] = (imported[child] ?: 0.0) + transfer.annualVolumeM3
            val sequence = transfer.crossings.lastIndex.coerceAtLeast(0)
            importedByPort["${transfer.id}#crossing:$sequence"] = transfer.annualVolumeM3
        }
        transitSegments.forEach { segment ->
            val entry = crossingChild[segment.fromPortId] ?: error("Missing transit entry ${segment.fromPortId}")
            imported[entry] = (imported[entry] ?: 0.0) + segment.annualVolumeM3PerYear
            importedByPort[segment.fromPortId] = segment.annualVolumeM3PerYear
        }
        lakeSpillwayImports.sortedBy { it.lakeId }.forEach { spillway ->
            require(spillway.outletParentCell in partition.ownership.byCell.indices &&
                partition.ownership.owner(spillway.outletParentCell) == bounds.id) {
                "Lake ${spillway.lakeId} spillway outlet ${spillway.outletParentCell} is not owned by ${bounds.id}"
            }
            if (spillway.lakeId in lakeIdByTerminalChild.values) return@forEach
            val child = childFor(spillway.outletParentCell)
            imported[child] = (imported[child] ?: 0.0) + spillway.annualVolumeM3PerYear
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + spillway.annualVolumeM3PerYear
            externalLakeSpillwayInflowByLake[spillway.lakeId] = spillway.annualVolumeM3PerYear
            lakeSpillwayOutflowM3PerYear[spillway.lakeId] = spillway.annualVolumeM3PerYear
            lakeSpillwayOutletChildByLake[spillway.lakeId] = child
        }
        lakeCascadeTransfers.filter { transfer ->
            transfer.spillwayParentCell != null && transfer.outletParentCell != null &&
                transfer.parentRasterPath.size >= 2 &&
                transfer.spillwayParentCell in partition.ownership.byCell.indices &&
                transfer.parentRasterPath.all { it in partition.ownership.byCell.indices } &&
                transfer.parentRasterPath.zipWithNext().any { (from, to) ->
                    partition.ownership.owner(from) == bounds.id && partition.ownership.owner(from) != partition.ownership.owner(to)
                }
        }.sortedBy { it.id }.forEach { transfer ->
            val outgoingTransferById = outgoingTransfers.associateBy { it.id }
            val routeCrossings = transfer.parentRasterPath.zipWithNext().mapNotNull { (from, to) ->
                val id = "raster:$from:$to"
                outgoingTransferById[id]?.let { crossing -> id to crossing }
            }
            routeCrossings.forEach { (id, crossing) ->
                require(crossing.annualVolumeM3 + 1.0 >= transfer.annualVolumeM3PerYear) {
                    "Lake cascade ${transfer.id} exceeds physical crossing $id: " +
                        "${transfer.annualVolumeM3PerYear} vs ${crossing.annualVolumeM3} m³/year"
                }
                val portId = "${crossing.id}#crossing:0"
                cascadeOutflowByCrossing[portId] = transfer.annualVolumeM3PerYear
                val sourceRegion = transfer.spillwayParentCell?.let(partition.ownership::owner)
                if (sourceRegion == bounds.id && transfer.fromLakeId !in lakeSpillwayOutletNodeByLake) {
                    lakeSpillwayOutflowM3PerYear[transfer.fromLakeId] = transfer.annualVolumeM3PerYear
                    lakeSpillwayOutletNodeByLake[transfer.fromLakeId] = "port:$portId"
                }
            }
        }

        val receiver =
            graph.routingReceivers.takeIf { it.size == size * size }?.toIntArray() ?: world.hydrology.downstream
        for (parentCell in regionParentCells) {
            val child = childFor(parentCell)
            val next = receiver[parentCell]
            if ((!world.fields.landMask[parentCell / size][parentCell % size] || next !in receiver.indices ||
                    partition.ownership.owner(next) != bounds.id || !world.fields.landMask[next / size][next % size]) &&
                outgoingTransfers.none { it.fromCell == parentCell }
            ) terminals += child
        }
        val expectedTerminalByAnchor = linkedMapOf<Int, Int>()
        for (anchor in zoneAnchorByChild.distinct()) {
            val parentStart = parentCellByAnchor[anchor]
            if (parentStart !in receiver.indices) continue
            if (graph.floodedLakeByCell.containsKey(parentStart)) {
                expectedTerminalByAnchor[anchor] = childFor(parentStart)
                continue
            }
            var parent = parentStart
            val seen = hashSetOf<Int>()
            while (parent in receiver.indices && seen.add(parent)) {
                val next = receiver[parent]
                val lakeDestination = graph.floodedLakeByCell[next]?.removePrefix("lake-node:")
                if (lakeDestination != null && partition.ownership.owner(next) == bounds.id) {
                    expectedTerminalByAnchor[anchor] = childFor(next)
                    break
                }
                if (!world.fields.landMask[parent / size][parent % size] || next !in receiver.indices ||
                    partition.ownership.owner(next) != bounds.id || !world.fields.landMask[next / size][next % size]
                ) {
                    val exit = outgoingTransfers.firstOrNull { it.fromCell == parent }
                    val destination = exit?.let { portChildByTransferId[it.id] }
                        ?: parentToChild[parent].takeIf { it >= 0 && it in terminals }
                    if (destination != null) expectedTerminalByAnchor[anchor] = destination
                    break
                }
                parent = next
            }
        }
        lakeIdByTerminalChild.keys.forEach { lakeCell -> expectedTerminalByAnchor[lakeCell] = lakeCell }
        val expectedTerminalByChild =
            IntArray(count) { child -> expectedTerminalByAnchor[zoneAnchorByChild[child]] ?: -1 }
        outgoingTransfers.forEach { transfer ->
            val segment = cascadeSegmentByParentTransferId[transfer.id] ?: return@forEach
            val cascade = segment.first
            if (firstCascadeParentTransferById[cascade.id] == transfer.id &&
                cascade.spillwayParentCell?.let(partition.ownership::owner) == bounds.id) {
                val portChild = portChildByTransferId.getValue(transfer.id)
                expectedTerminalByChild[portChild] = portChild
                expectedTerminalByAnchor[portChild] = portChild
                zoneAnchorByChild[portChild] = portChild
                parentCellByAnchor[portChild] = transfer.fromCell
            }
        }
        val logicalDestinationByAnchor = zoneAnchorByChild.distinct().mapNotNull { anchor ->
            val parentStart = parentCellByAnchor[anchor]
            if (parentStart !in receiver.indices) return@mapNotNull null
            val terminalChild = expectedTerminalByAnchor[anchor] ?: return@mapNotNull null
            val destination = ParentRouteLakeDestinationResolver.resolve(
                parentStart, receiver,
                graph.floodedLakeByCell
            )?.let(RegionalRouteDestination::LogicalLake)
                ?: lakeIdByTerminalChild[terminalChild]?.let(RegionalRouteDestination::LogicalLake)
                ?: RegionalRouteDestination.LandCell(terminalChild)
            anchor to destination
        }.toMap()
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

        // Embed parent routes only through child cells with the same final parent destination.
        val mandatory = linkedMapOf<Int, Int>()
        val inheritedRiverCells = linkedSetOf<Int>()
        val boundaryPathDestination = IntArray(count) { -1 }
        val transitRouteRequests = mutableListOf<ConflictAwareRegionalRouter.RouteRequest>()
        val transitPathCells = linkedSetOf<Int>()
        val adaptivePatches = mutableListOf<AdaptiveRefinementPatch>()
        val adaptiveFlowPaths = mutableListOf<AdaptiveFlowPath>()
        val typedAdaptiveConnectorRoutes = mutableListOf<TypedAdaptiveConnectorRoute>()
        val adaptiveRoutingEntryByPort = mutableMapOf<String, Int>()
        val adaptiveConnectorPathByPort = mutableMapOf<String, List<RefinedCellId>>()
        val expectedBeforeTransit = expectedTerminalByChild.copyOf()
        val anchorsBeforeTransit = zoneAnchorByChild.copyOf()
        val boundaryDestinationsBeforeTransit = boundaryPathDestination.copyOf()
        val adaptiveRoutingStarted = metrics?.let { System.nanoTime() }
        var conflict: String? = null
        var searchBudgetExhausted = false
        var lastPathSearchDiagnostic = "NOT_RUN"
        fun findConflictAwarePath(
            start: Int, end: Int, destination: Int, destinations: IntArray,
            fixedEdges: Map<Int, Int> = mandatory
        ): IntArray? {
            if (start !in 0 until count || end !in 0 until count || destinations[start] != destination || destinations[end] != destination)
                return null
            val allowed =
                BooleanArray(count) { cell -> destinations[cell] == destination && (cell !in terminals || cell == end) }
            allowed[start] = true; allowed[end] = true
            val result = ConflictAwareRegionalRouter.findPath(
                start, end, width, height, allowed, originalElevation,
                fixedEdges, conditioningReferenceElevationM
            )
            if (result.status == "SEARCH_BUDGET_EXHAUSTED") searchBudgetExhausted = true
            lastPathSearchDiagnostic =
                "${result.status}:expanded=${result.expandedNodes}:allowed=${allowed.count { it }}:" +
                    "fixed=${fixedEdges.size}:${result.message.orEmpty()}"
            return result.path
        }

        fun tryAdaptiveTransit(segment: RegionalTransitSegment, portId: String, startCell: Int, endCell: Int): Int? {
            if (startCell !in 0 until count || endCell !in 0 until count) return null
            val sourceTerms = physicalTermsByChildParent[startCell].filterValues { it[0] - it[1] > 0.0 }.toSortedMap()
            if (sourceTerms.isEmpty()) return null
            val sourceTargets = sourceTerms.keys.mapNotNull { parent ->
                expectedTerminalByAnchor[parentToChild[parent]]
            }.distinct()
            if (sourceTargets.size != 1) return null
            val localTarget = sourceTargets.single()
            val port = spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
            val sourceVolume = sourceTerms.values.sumOf { (it[0] - it[1]).coerceAtLeast(0.0) }
            if (kotlin.math.abs(sourceVolume - localRunoff[startCell]) > 1.0) return null
            fun neighbors(cell: Int, target: Int): List<Int> = (0 until count).filter { candidate ->
                candidate != cell && kotlin.math.abs(candidate % width - cell % width) <= 1 &&
                    kotlin.math.abs(candidate / width - cell / width) <= 1 &&
                    expectedTerminalByChild[candidate] == target &&
                    (candidate !in terminals || candidate == target) &&
                    (localRunoff[candidate] == 0.0 || physicalSourceParentsByChild[candidate].all { parent ->
                        expectedTerminalByAnchor[parentToChild[parent]] == target
                    })
            }.sortedWith(
                compareBy<Int>(
                    { kotlin.math.abs(it % width - cell % width) + kotlin.math.abs(it / width - cell / width) },
                    { it })
            )

            fun coarsePath(start: Int, target: Int): IntArray? =
                findConflictAwarePath(start, target, target, expectedTerminalByChild)

            val localExits = neighbors(startCell, localTarget).mapNotNull { candidate ->
                coarsePath(candidate, localTarget)?.let { candidate to it }
            }
            val transitExits = neighbors(startCell, endCell).mapNotNull { candidate ->
                coarsePath(candidate, endCell)?.let { candidate to it }
            }
            if (localExits.isEmpty() || transitExits.isEmpty()) return null
            val sideDirection = { candidate: Int, side: Int ->
                val dx = candidate % width - startCell % width
                val dy = candidate / width - startCell / width
                val sx = if (dx > 0) side - 1 else if (dx < 0) 0 else side / 2
                val sy = if (dy > 0) side - 1 else if (dy < 0) 0 else side / 2
                sy * side + sx
            }
            for (level in 1..2) {
                val side = 1 shl level
                val sources = sourceTerms.map { (parent, terms) ->
                    val wx = (parent % size) * parentSpacing
                    val wy = (parent / size) * parentSpacing
                    val patchOriginX = bounds.minX + (startCell % width) * cellSizeM
                    val patchOriginY = bounds.minY + (startCell / width) * cellSizeM
                    val sx = floor((wx - patchOriginX) / (cellSizeM / side)).toInt().coerceIn(0, side - 1)
                    val sy = floor((wy - patchOriginY) / (cellSizeM / side)).toInt().coerceIn(0, side - 1)
                    RefinedPhysicalSource(
                        parent, terms[0], terms[1], (terms[0] - terms[1]).coerceAtLeast(0.0),
                        "local:$localTarget", sy * side + sx
                    )
                }
                val patchOriginX = bounds.minX + (startCell % width) * cellSizeM
                val patchOriginY = bounds.minY + (startCell / width) * cellSizeM
                val crossingSubcell = (0 until side * side).minBy { sub ->
                    val x = patchOriginX + (sub % side + .5) * cellSizeM / side
                    val y = patchOriginY + (sub / side + .5) * cellSizeM / side
                    val dx = x - port.xM;
                    val dy = y - port.yM; dx * dx + dy * dy
                }
                for ((localExit, localCoarsePath) in localExits) for ((transitExit, transitCoarsePath) in transitExits) {
                    if (localExit == transitExit) continue
                    val localOutlet = "local:$localTarget"
                    val transitOutlet = "transit:${segment.parentTransferId}:$portId"
                    val localFineExit = sideDirection(localExit, side)
                    val transitFineExit = sideDirection(transitExit, side)
                    if (localFineExit == transitFineExit) continue
                    val patchBase = runCatching {
                        AdaptiveRegionalRefinement.refine(
                            startCell,
                            startCell % width,
                            startCell / width,
                            cellSizeM.toDouble(),
                            originalElevation[startCell],
                            precipitation[startCell],
                            losses[startCell],
                            sources,
                            level,
                            listOf(
                                TypedPhysicalConnector(
                                    portId,
                                    RefinedCellId(startCell, level, crossingSubcell), port.xM, port.yM,
                                    segment.annualVolumeM3PerYear, "imported-port", transitOutlet
                                )
                            ),
                            patchOriginX,
                            patchOriginY
                        )
                    }.getOrNull() ?: continue
                    val patch = patchBase.copy(nodes = patchBase.nodes.map { node ->
                        node.copy(
                            elevationM =
                                HierarchyPhase3A.sampleTerrain(
                                    world, node.xM, node.yM,
                                    config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                                )
                        )
                    })
                    val outletNodes = mapOf(
                        localOutlet to RefinedCellId(startCell, level, localFineExit),
                        transitOutlet to RefinedCellId(startCell, level, transitFineExit)
                    )
                    val rawFlows =
                        runCatching { AdaptiveRegionalRefinement.route(patch, outletNodes) }.getOrNull() ?: continue
                    val flows = rawFlows.map { flow ->
                        if (flow.importedTransit) flow.copy(
                            coarseTransitionChildCell = transitExit,
                            coarseContinuationChildCells = transitCoarsePath.toList()
                        )
                        else flow.copy(
                            coarseTransitionChildCell = localExit,
                            coarseContinuationChildCells = localCoarsePath.toList()
                        )
                    }
                    val transitFlow = flows.singleOrNull { it.flowId == "port:$portId" } ?: continue
                    val localFlowPaths = flows.filterNot { it.importedTransit }
                    if (localFlowPaths.any { flow ->
                            flow.path.toSet().intersect(transitFlow.path.toSet()).isNotEmpty()
                        }) continue
                    val conditionedPatch = AdaptiveRegionalRefinement.conditionRoutes(
                        patch, flows,
                        mapOf(localExit to originalElevation[localExit], transitExit to originalElevation[transitExit]),
                        config.maxConditioningM
                    ) ?: continue

                    fun transitionValid(fineId: RefinedCellId, coarseCell: Int): Boolean {
                        val fine = patch.nodes.single { it.id == fineId }
                        val coarse = AdaptiveRegionalRefinement.coarseNode(
                            coarseCell,
                            bounds.minX + (coarseCell % width + .5) * cellSizeM,
                            bounds.minY + (coarseCell / width + .5) * cellSizeM,
                            cellSizeM.toDouble(), originalElevation[coarseCell]
                        )
                        return AdaptiveRegionalRefinement.adjacent(fine, coarse)
                    }
                    if (!transitionValid(RefinedCellId(startCell, level, localFineExit), localExit) ||
                        !transitionValid(RefinedCellId(startCell, level, transitFineExit), transitExit)
                    ) continue
                    // Replace this coarse footprint's local source injection with its fine-cell
                    // routes, then hand the conserved volume back to the coarse graph once.
                    localRunoff[startCell] = (localRunoff[startCell] - sourceVolume).coerceAtLeast(0.0)
                    localRunoff[localExit] += sourceVolume
                    sourceTerms.keys.forEach { parent ->
                        physicalSourceParentsByChild[startCell].remove(parent)
                        physicalSourceParentsByChild[localExit] += parent
                    }
                    val remainingImported = (imported[startCell] ?: 0.0) - segment.annualVolumeM3PerYear
                    if (remainingImported <= 1e-9) imported.remove(startCell) else imported[startCell] =
                        remainingImported
                    imported[transitExit] = (imported[transitExit] ?: 0.0) + segment.annualVolumeM3PerYear
                    adaptivePatches += conditionedPatch
                    adaptiveFlowPaths += flows
                    adaptiveRoutingEntryByPort[portId] = transitExit
                    adaptiveConnectorPathByPort[portId] = transitFlow.path
                    mandatory.putAll(
                        localExits.first { it.first == localExit }.second.asList().zipWithNext()
                            .associate { it.first to it.second })
                    return transitExit
                }
            }
            return null
        }

        fun tryTypedAdaptiveTransit(
            segment: RegionalTransitSegment,
            portId: String,
            startCell: Int,
            endCell: Int
        ): Int? {
            val xMin = bounds.minX;
            val yMin = bounds.minY
            val fineSize = cellSizeM / 4.0
            val fineWidth = width * 4;
            val fineHeight = height * 4
            val startPort = spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
            if (startPort.xM !in bounds.minX..bounds.maxX || startPort.yM !in bounds.minY..bounds.maxY) return null
            val fineElevation = DoubleArray(fineWidth * fineHeight)
            val allowed = BooleanArray(fineElevation.size)
            val targetX = bounds.minX + (endCell % width + .5) * cellSizeM
            val targetY = bounds.minY + (endCell / width + .5) * cellSizeM
            fun distanceToDirectCorridor(x: Double, y: Double): Double {
                val ax = startPort.xM;
                val ay = startPort.yM;
                val bx = targetX;
                val by = targetY
                val dx = bx - ax;
                val dy = by - ay
                val denom = dx * dx + dy * dy
                val t = if (denom == 0.0) 0.0 else (((x - ax) * dx + (y - ay) * dy) / denom).coerceIn(0.0, 1.0)
                return kotlin.math.hypot(x - (ax + t * dx), y - (ay + t * dy)) / cellSizeM
            }
            for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
                val id = fy * fineWidth + fx
                val coarse = (fy / 4) * width + fx / 4
                val wx = xMin + (fx + .5) * fineSize
                val wy = yMin + (fy + .5) * fineSize
                if (distanceToDirectCorridor(wx, wy) > 4.0) continue
                fineElevation[id] = HierarchyPhase3A.sampleTerrain(
                    world, wx, wy,
                    config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                )
                val anchor = zoneAnchorByChild[coarse]
                val parent = parentCellByAnchor[anchor]
                allowed[id] = parent in receiver.indices && world.fields.landMask[parent / size][parent % size]
            }
            fun fineIndex(x: Double, y: Double): Int {
                val fx = kotlin.math.round((x - bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
                val fy = kotlin.math.round((y - bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
                return fy * fineWidth + fx
            }

            val startFine = fineIndex(startPort.xM, startPort.yM)
            val targetFine = fineIndex(targetX, targetY)
            val protectedSources =
                physicalSourceParentsByChild.indices.flatMap { physicalSourceParentsByChild[it] }.distinct()
            val protectedFine = protectedSources.mapTo(hashSetOf()) { parent ->
                fineIndex((parent % size) * parentSpacing, (parent / size) * parentSpacing)
            }
            if (startFine in protectedFine && startFine != targetFine) return null
            protectedFine.filter { it != startFine && it != targetFine }.forEach { allowed[it] = false }
            allowed[startFine] = true; allowed[targetFine] = true

            // Preserve source ownership by keeping the transit connector off the actual
            // authoritative child-cell transitions used by local runoff sources.
            val incompatibleCoarseEdges = linkedSetOf<Pair<Int, Int>>()
            protectedSources.forEach { sourceParent ->
                var parent = sourceParent
                val seen = hashSetOf<Int>()
                while (parent in receiver.indices && seen.add(parent)) {
                    val next = receiver[parent]
                    if (next !in receiver.indices || partition.ownership.owner(next) != bounds.id) break
                    val from = parentToChild[parent];
                    val to = parentToChild[next]
                    if (from >= 0 && to >= 0 && from != to) incompatibleCoarseEdges += from to to
                    parent = next
                }
            }
            val blockedFineEdges = linkedSetOf<Pair<Int, Int>>()
            for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
                val from = fy * fineWidth + fx
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = fx + dx;
                    val ny = fy + dy
                    if (nx !in 0 until fineWidth || ny !in 0 until fineHeight) continue
                    val to = ny * fineWidth + nx
                    val fromCoarse = (fy / 4) * width + fx / 4
                    val toCoarse = (ny / 4) * width + nx / 4
                    if (fromCoarse != toCoarse && (fromCoarse to toCoarse) in incompatibleCoarseEdges) {
                        blockedFineEdges += from to to
                        blockedFineEdges += to to from
                    }
                }
            }
            val route = AdaptiveRegionalRefinement.routeTypedConnector(
                portId, startPort.xM, startPort.yM,
                bounds, width, height, cellSizeM, endCell, conditioningReferenceElevationM[endCell],
                segment.annualVolumeM3PerYear, fineElevation, allowed, blockedFineEdges,
                config.maxConditioningM, HierarchyPhase3A.sampleTerrain(
                    world, startPort.xM, startPort.yM,
                    config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                ),
                sharedCrossingElevationM = sharedBoundaryElevationByCrossing[portId]
            ) ?: return null
            val remaining = (imported[startCell] ?: 0.0) - segment.annualVolumeM3PerYear
            if (remaining <= 1e-9) imported.remove(startCell) else imported[startCell] = remaining
            imported[endCell] = (imported[endCell] ?: 0.0) + segment.annualVolumeM3PerYear
            typedAdaptiveConnectorRoutes += route
            adaptiveRoutingEntryByPort[portId] = endCell
            adaptiveConnectorPathByPort[portId] = route.vertices.map { it.id }
            transitPathCells += route.vertices.map { it.id.coarseCell }
            return endCell
        }

        fun connectPath(start: Int, end: Int, destination: Int, label: String) {
            if (start == end) return
            if (expectedTerminalByChild[end] != destination ||
                (expectedTerminalByChild[start] != destination &&
                    (zoneAnchorByChild[start] == start || physicalSourceParentsByChild[start].isNotEmpty()))
            ) {
                conflict = "Boundary connector $label crosses authoritative destination zones"
                return
            }
            val direct = childLine(start, end, width)
            var path = if (direct.all { expectedTerminalByChild[it] == destination } && direct.asList().zipWithNext()
                    .all { (from, to) ->
                        mandatory[from] == null || mandatory[from] == to
                    }) direct else findConflictAwarePath(start, end, destination, expectedTerminalByChild)
            if (path == null) {
                val relaxedDestinations = expectedTerminalByChild.copyOf()
                for (cell in relaxedDestinations.indices) {
                    val canHostTransit =
                        cell != zoneAnchorByChild[cell] && physicalSourceParentsByChild[cell].isEmpty() &&
                            localRunoff[cell] == 0.0 && imported[cell] == null &&
                            (boundaryPathDestination[cell] < 0 || boundaryPathDestination[cell] == destination)
                    if (canHostTransit) relaxedDestinations[cell] = destination
                }
                if (expectedTerminalByChild[start] != destination && start != zoneAnchorByChild[start] &&
                    physicalSourceParentsByChild[start].isEmpty() && localRunoff[start] == 0.0
                ) relaxedDestinations[start] = destination
                path = findConflictAwarePath(start, end, destination, relaxedDestinations)
                if (path != null) {
                    val routeAnchor = listOf(start, end).map { zoneAnchorByChild[it] }
                        .firstOrNull { expectedTerminalByAnchor[it] == destination }
                    if (routeAnchor == null) {
                        conflict = "No source-owned anchor for boundary connector $label"
                        return
                    }
                    path.forEach { cell ->
                        if (cell != zoneAnchorByChild[cell] && physicalSourceParentsByChild[cell].isEmpty() &&
                            localRunoff[cell] == 0.0 && imported[cell] == null &&
                            (boundaryPathDestination[cell] < 0 || boundaryPathDestination[cell] == destination)
                        ) {
                            zoneAnchorByChild[cell] = routeAnchor
                            expectedTerminalByChild[cell] = destination
                            boundaryPathDestination[cell] = destination
                        }
                    }
                }
            }
            if (path == null) {
                val transfer = incomingTransfers.firstOrNull { it.id == label }
                if (transfer != null && zoneAnchorByChild[start] == end &&
                    expectedTerminalByChild[start] == destination && expectedTerminalByChild[end] == destination
                ) {
                    val portId = "${transfer.id}#crossing:${transfer.crossings.lastIndex.coerceAtLeast(0)}"
                    val port = spatialPorts.firstOrNull { it.crossingId == portId }
                    if (port != null) {
                        val fineSize = cellSizeM / 4.0
                        val fineWidth = width * 4
                        val fineHeight = height * 4
                        val fineElevation = DoubleArray(fineWidth * fineHeight)
                        val allowed = BooleanArray(fineElevation.size)
                        val targetX = bounds.minX + (end % width + .5) * cellSizeM
                        val targetY = bounds.minY + (end / width + .5) * cellSizeM
                        val dx = targetX - port.xM
                        val dy = targetY - port.yM
                        val length2 = dx * dx + dy * dy
                        for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
                            val fine = fy * fineWidth + fx
                            val coarse = (fy / 4) * width + fx / 4
                            val x = bounds.minX + (fx + .5) * fineSize
                            val y = bounds.minY + (fy + .5) * fineSize
                            val t = if (length2 == 0.0) 0.0 else
                                (((x - port.xM) * dx + (y - port.yM) * dy) / length2).coerceIn(0.0, 1.0)
                            if (kotlin.math.hypot(x - (port.xM + t * dx), y - (port.yM + t * dy)) > cellSizeM * 4.0) continue
                            val anchor = zoneAnchorByChild[coarse]
                            val parent = parentCellByAnchor[anchor]
                            if (parent !in receiver.indices || !world.fields.landMask[parent / size][parent % size]) continue
                            fineElevation[fine] = HierarchyPhase3A.sampleTerrain(
                                world, x, y, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                            )
                            allowed[fine] = true
                        }
                        fun fineIndex(x: Double, y: Double): Int {
                            val fx = kotlin.math.round((x - bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
                            val fy = kotlin.math.round((y - bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
                            return fy * fineWidth + fx
                        }
                        val startFine = fineIndex(port.xM, port.yM)
                        val targetFine = fineIndex(targetX, targetY)
                        allowed[startFine] = true
                        allowed[targetFine] = true
                        val protectedSources = physicalSourceParentsByChild.flatMap { it }.distinct()
                        val protectedFine = protectedSources.mapTo(hashSetOf()) { parent ->
                            fineIndex((parent % size) * parentSpacing, (parent / size) * parentSpacing)
                        }
                        protectedFine.filter { it != startFine && it != targetFine }.forEach { allowed[it] = false }
                        val incompatibleCoarseEdges = linkedSetOf<Pair<Int, Int>>()
                        protectedSources.forEach { sourceParent ->
                            var parent = sourceParent
                            val seen = hashSetOf<Int>()
                            while (parent in receiver.indices && seen.add(parent)) {
                                val next = receiver[parent]
                                if (next !in receiver.indices || partition.ownership.owner(next) != bounds.id) break
                                val from = parentToChild[parent]
                                val to = parentToChild[next]
                                if (from >= 0 && to >= 0 && from != to) incompatibleCoarseEdges += from to to
                                parent = next
                            }
                        }
                        val blockedFineEdges = linkedSetOf<Pair<Int, Int>>()
                        for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
                            val from = fy * fineWidth + fx
                            for (ay in -1..1) for (ax in -1..1) {
                                if (ax == 0 && ay == 0) continue
                                val nx = fx + ax
                                val ny = fy + ay
                                if (nx !in 0 until fineWidth || ny !in 0 until fineHeight) continue
                                val to = ny * fineWidth + nx
                                val fromCoarse = (fy / 4) * width + fx / 4
                                val toCoarse = (ny / 4) * width + nx / 4
                                if (fromCoarse != toCoarse && (fromCoarse to toCoarse) in incompatibleCoarseEdges) {
                                    blockedFineEdges += from to to
                                    blockedFineEdges += to to from
                                }
                            }
                        }
                        val remaining = (imported[start] ?: 0.0) - transfer.annualVolumeM3
                        if (remaining > 1e-9) return
                        val route = AdaptiveRegionalRefinement.routeTypedConnector(
                            portId, port.xM, port.yM, bounds, width, height, cellSizeM, end,
                            maxOf(conditioningReferenceElevationM[end], originalElevation[end]) + 5.0,
                            transfer.annualVolumeM3,
                            fineElevation, allowed, blockedFineEdges, config.maxConditioningM,
                            HierarchyPhase3A.sampleTerrain(
                                world, port.xM, port.yM,
                                config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                            ), sharedCrossingElevationM = sharedBoundaryElevationByCrossing[portId]
                        )
                        if (route != null) {
                            imported.remove(start)
                            imported[end] = (imported[end] ?: 0.0) + transfer.annualVolumeM3
                            terminals += start
                            expectedTerminalByChild[start] = start
                            zoneAnchorByChild[start] = start
                            expectedTerminalByAnchor[start] = start
                            typedAdaptiveConnectorRoutes += route
                            adaptiveRoutingEntryByPort[portId] = end
                            adaptiveConnectorPathByPort[portId] = route.vertices.map { it.id }
                            transitPathCells += route.vertices.map { it.id.coarseCell }
                            return
                        }
                    }
                }
                conflict = "No destination-preserving path for boundary port $label"
                return
            }
            for ((from, to) in path.asList().zipWithNext()) {
                val existing = mandatory.putIfAbsent(from, to)
                if (existing != null && existing != to && expectedTerminalByChild[existing] != destination)
                    conflict = "Boundary port $label conflicts at L1 cell $from"
            }
        }
        transitSegments.sortedBy { it.parentTransferId }.forEach { segment ->
            val routeId = "${segment.parentTransferId}|${segment.fromPortId}|${segment.toPortId}"
            val start = crossingChild.getValue(segment.fromPortId)
            val end = crossingChild.getValue(segment.toPortId)
            val transitVolume = segment.annualVolumeM3PerYear
            if (start == end) {
                // The typed crossing identities remain distinct even when both map to one L1 cell.
                val occupiedByIndependentSource = physicalSourceParentsByChild[start].isNotEmpty() &&
                    transitVolume > 0.0 && localRunoff[start] > 0.0
                if (occupiedByIndependentSource) conflict =
                    "Transit ports for ${segment.parentTransferId} collapse onto a source-owned L1 cell"
            } else {
                fun localSourcesCompatible(cell: Int, target: Int = end): Boolean =
                    physicalSourceParentsByChild[cell].isNotEmpty() &&
                        physicalSourceParentsByChild[cell].all { parent ->
                            val anchor = parentToChild[parent]
                            expectedTerminalByAnchor[anchor] == target
                        }

                val relocationDiagnostics = mutableListOf<String>()
                fun relocateTransitPort(portId: String, oldCell: Int, target: Int, entry: Boolean): Int? {
                    val port = spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
                    val excluded = (0 until count).filterTo(hashSetOf()) { cell ->
                        val sourceConflict = localRunoff[cell] > 0.0 && if (entry)
                            !localSourcesCompatible(cell, target)
                        else physicalSourceParentsByChild[cell].any { parent -> expectedTerminalByAnchor[parentToChild[parent]] != cell }
                        val claimedElsewhere = crossingChild.any { (id, assigned) -> id != portId && assigned == cell }
                        val occupiedByOtherFlow =
                            (imported[cell] ?: 0.0) > 0.0 || (cell in terminals && cell != oldCell)
                        sourceConflict || claimedElsewhere || occupiedByOtherFlow
                    }
                    val available = SpatialTransferProjector.boundaryCellCandidates(
                        port, bounds, width, height, cellSizeM,
                        excluded, maximumDistanceInCells = 4.0
                    )
                    val outsideX = when {
                        port.xM < bounds.minX -> bounds.minX - port.xM; port.xM > bounds.maxX -> port.xM - bounds.maxX; else -> 0.0
                    }
                    val outsideY = when {
                        port.yM < bounds.minY -> bounds.minY - port.yM; port.yM > bounds.maxY -> port.yM - bounds.maxY; else -> 0.0
                    }
                    val outsideDistance = kotlin.math.hypot(outsideX, outsideY)
                    val geometricCandidates = SpatialTransferProjector.boundaryCellCandidates(
                        port, bounds, width, height,
                        cellSizeM, maximumDistanceInCells = 4.0
                    )
                    val blockedCandidates = geometricCandidates.filter { it in excluded }.joinToString(";") { cell ->
                        val reasons = mutableListOf<String>()
                        if (localRunoff[cell] > 0.0) reasons += "localRunoff=${localRunoff[cell]}->${
                            physicalSourceParentsByChild[cell].mapNotNull { expectedTerminalByAnchor[parentToChild[it]] }
                                .distinct().sorted()
                        }"
                        if (crossingChild.any { (id, assigned) -> id != portId && assigned == cell }) reasons += "claimedByOtherCrossing"
                        if ((imported[cell] ?: 0.0) > 0.0) reasons += "existingImportedFlow=${imported[cell]}"
                        if (cell in terminals && cell != oldCell) reasons += "existingTerminal"
                        "$cell:${reasons.joinToString("+")}"
                    }
                    relocationDiagnostics += "$portId@(${port.xM},${port.yM}):regionBounds=(${bounds.minX},${bounds.minY},${bounds.maxX},${bounds.maxY})," +
                        "distanceOutsideBounds=${outsideDistance}m,geometricCellsWithin_${cellSizeM * 4.0}m=${
                            geometricCandidates.joinToString(
                                ";"
                            )
                        }," +
                        "eligible=${available.joinToString(";")},blocked=$blockedCandidates"
                    val candidate = SpatialTransferProjector.assignDistinctBoundaryCells(
                        listOf(port), bounds,
                        width, height, cellSizeM, excluded, maximumDistanceInCells = 4.0
                    )?.get(portId) ?: return null
                    if (candidate == oldCell) return null
                    if (entry) {
                        val rest = (imported[oldCell] ?: 0.0) - transitVolume
                        if (rest <= 1e-9) imported.remove(oldCell) else imported[oldCell] = rest
                        imported[candidate] = (imported[candidate] ?: 0.0) + transitVolume
                    } else {
                        val rest = (expectedByTerminal[oldCell] ?: 0.0) - transitVolume
                        if (rest <= 1e-9) expectedByTerminal.remove(oldCell) else expectedByTerminal[oldCell] = rest
                        if (oldCell !in expectedByTerminal) terminals.remove(oldCell)
                        terminals += candidate
                        expectedByTerminal[candidate] = (expectedByTerminal[candidate] ?: 0.0) + transitVolume
                    }
                    crossingChild[portId] = candidate
                    return candidate
                }

                var routeEnd = end
                if (localRunoff[routeEnd] > 0.0 && physicalSourceParentsByChild[routeEnd].any { parent ->
                        expectedTerminalByAnchor[parentToChild[parent]] != routeEnd
                    }) routeEnd = relocateTransitPort(segment.toPortId, routeEnd, routeEnd, entry = false) ?: routeEnd
                var routeStart = start
                if (localRunoff[routeStart] > 0.0 && !localSourcesCompatible(routeStart, routeEnd))
                    routeStart =
                        relocateTransitPort(segment.fromPortId, routeStart, routeEnd, entry = true) ?: routeStart
                if (localRunoff[routeStart] > 0.0 && !localSourcesCompatible(routeStart, routeEnd))
                    routeStart = tryAdaptiveTransit(segment, segment.fromPortId, routeStart, routeEnd) ?: routeStart
                if (localRunoff[routeStart] > 0.0 && !localSourcesCompatible(routeStart, routeEnd))
                    routeStart =
                        tryTypedAdaptiveTransit(segment, segment.fromPortId, routeStart, routeEnd) ?: routeStart
                regionalTransitPorts = regionalTransitPorts.map { port ->
                    if (port.crossingId == segment.fromPortId) port.copy(
                        drainageDestinationChildCell = routeEnd,
                        routingEntryChildCell = adaptiveRoutingEntryByPort[segment.fromPortId] ?: routeStart,
                        adaptiveConnectorPath = adaptiveConnectorPathByPort[segment.fromPortId].orEmpty()
                    )
                    else if (port.crossingId == segment.toPortId) port.copy(
                        adjacentChildCell = routeEnd, drainageDestinationChildCell = routeEnd,
                        routingEntryChildCell = routeEnd
                    )
                    else port
                }
                if (typedAdaptiveConnectorRoutes.any { it.crossingId == segment.fromPortId }) return@forEach
                fun routeSourceCompatible(cell: Int): Boolean = localSourcesCompatible(cell, routeEnd)
                val occupiedEntry = localRunoff[routeStart] > 0.0 && !routeSourceCompatible(routeStart)
                val occupiedExit = localRunoff[routeEnd] > 0.0 && physicalSourceParentsByChild[routeEnd].any { parent ->
                    expectedTerminalByAnchor[parentToChild[parent]] != routeEnd
                }
                if (occupiedEntry) {
                    val sources = physicalSourceParentsByChild[routeStart].sorted()
                    val destinations =
                        sources.mapNotNull { parent -> expectedTerminalByAnchor[parentToChild[parent]] }.distinct()
                            .sorted()
                    conflict =
                        "Transit entry ${segment.fromPortId} at child $routeStart overlaps local source parents $sources " +
                            "with authoritative destinations $destinations (local runoff ${localRunoff[routeStart]} m³/year)"
                }
                if (occupiedExit) {
                    val sources = physicalSourceParentsByChild[routeEnd].sorted()
                    val destinations =
                        sources.mapNotNull { parent -> expectedTerminalByAnchor[parentToChild[parent]] }.distinct()
                            .sorted()
                    conflict =
                        "Transit exit ${segment.toPortId} at child $routeEnd overlaps local source parents $sources " +
                            "with authoritative destinations $destinations (local runoff ${localRunoff[routeEnd]} m³/year)"
                }
                if (occupiedEntry || occupiedExit) {
                    fun endpointReport(cell: Int) = "child=$cell runoff=${localRunoff[cell]} " +
                        "parents=${physicalSourceParentsByChild[cell].sorted()} authoritativeTargets=" +
                        physicalSourceParentsByChild[cell].mapNotNull { expectedTerminalByAnchor[parentToChild[it]] }
                            .distinct().sorted()
                    conflict =
                        "Transit path ${segment.parentTransferId} endpoints $routeStart->$routeEnd remain incompatible after " +
                            "bounded boundary relocation: ${
                                listOfNotNull(
                                    if (occupiedEntry) "entry ${endpointReport(routeStart)}" else null,
                                    if (occupiedExit) "exit ${endpointReport(routeEnd)}" else null
                                ).joinToString("; ")
                            }; " +
                            "candidateCorridors=${relocationDiagnostics.joinToString(" | ")}"
                } else {
                    val transitDestinations = expectedTerminalByChild.copyOf()
                    for (cell in transitDestinations.indices) {
                        if (localRunoff[cell] > 0.0 && !routeSourceCompatible(cell)) {
                            transitDestinations[cell] = -1
                            continue
                        }
                        val safeCorridorCell = (localRunoff[cell] == 0.0 || routeSourceCompatible(cell)) &&
                            imported[cell] == null && (boundaryPathDestination[cell] < 0 || boundaryPathDestination[cell] == routeEnd)
                        if (safeCorridorCell) transitDestinations[cell] = routeEnd
                    }
                    transitDestinations[routeStart] = routeEnd
                    transitDestinations[routeEnd] = routeEnd
                    fun embeddedDestination(startCell: Int): Int? {
                        var at = startCell
                        val seen = hashSetOf<Int>()
                        while (at in mandatory && seen.add(at)) at = mandatory.getValue(at)
                        return at.takeIf { it in terminals }
                    }
                    mandatory.keys.forEach { cell ->
                        if (embeddedDestination(cell) != routeEnd) transitDestinations[cell] = -1
                    }
                    val eligible = BooleanArray(count) { transitDestinations[it] == routeEnd }
                    val search = ConflictAwareRegionalRouter.findPath(
                        routeStart, routeEnd, width, height, eligible,
                        originalElevation, mandatory, conditioningReferenceElevationM
                    )
                    var path = search.path
                    if (path == null) {
                        if (search.status == "SEARCH_BUDGET_EXHAUSTED") {
                            conflict =
                                "Transit path ${segment.parentTransferId} search budget exhausted: ${search.message}"
                            return@forEach
                        }
                        val request = ConflictAwareRegionalRouter.RouteRequest(routeId, routeStart, routeEnd, eligible)
                        val requestsForPlan = transitRouteRequests + request
                        val plan = ConflictAwareRegionalRouter.findRoutes(
                            requestsForPlan,
                            width, height, originalElevation, maxReroutes = 4,
                            conditioningReferenceM = conditioningReferenceElevationM
                        )
                        if (plan.status != "PASS") {
                            conflict = "Transit path ${segment.parentTransferId} has no valid corridor after " +
                                "${plan.reroutes} bounded reroutes (${plan.status}): ${plan.message}"
                            return@forEach
                        }
                        mandatory.clear()
                        expectedTerminalByChild.indices.forEach { cell ->
                            expectedTerminalByChild[cell] = expectedBeforeTransit[cell]
                            zoneAnchorByChild[cell] = anchorsBeforeTransit[cell]
                            boundaryPathDestination[cell] = boundaryDestinationsBeforeTransit[cell]
                        }
                        transitRouteRequests.clear()
                        transitPathCells.clear()
                        plan.paths.toSortedMap().forEach { (id, routePath) ->
                            val routedRequest = requestsForPlan.firstOrNull { it.id == id }
                            val destination = routePath.last()
                            if (destination in terminals) {
                                expectedTerminalByChild[destination] = destination
                                zoneAnchorByChild[destination] = destination
                            }
                            routePath.forEach { cell ->
                                if (cell != destination && localRunoff[cell] == 0.0 && expectedTerminalByChild[cell] != destination) {
                                    expectedTerminalByChild[cell] = destination
                                    zoneAnchorByChild[cell] = destination
                                    boundaryPathDestination[cell] = destination
                                }
                            }
                            routePath.asList().zipWithNext().forEach { (from, to) -> mandatory[from] = to }
                            transitPathCells += routePath.toList()
                            if (routedRequest != null) transitRouteRequests += routedRequest
                        }
                        path = plan.paths[routeId]
                        if (path == null) {
                            conflict = "Transit path ${segment.parentTransferId} disappeared during bounded rerouting"
                            return@forEach
                        }
                    }
                    val incompatibleSourceCells =
                        path.filter { cell -> localRunoff[cell] > 0.0 && !routeSourceCompatible(cell) }
                    if (incompatibleSourceCells.isNotEmpty()) {
                        conflict =
                            "Transit path ${segment.parentTransferId} would capture an independently routed local catchment"
                        return@forEach
                    }
                    expectedTerminalByChild[routeEnd] = routeEnd
                    zoneAnchorByChild[routeEnd] = routeEnd
                    path.forEach { cell ->
                        if (cell != routeEnd && expectedTerminalByChild[cell] != routeEnd) {
                            expectedTerminalByChild[cell] = routeEnd
                            zoneAnchorByChild[cell] = routeEnd
                            boundaryPathDestination[cell] = routeEnd
                        }
                    }
                    path.asList().zipWithNext().forEach { (from, to) ->
                        val old = mandatory.putIfAbsent(from, to)
                        if (old != null && old != to) conflict = "Independent transit ports conflict at L1 cell $from"
                    }
                    transitPathCells += path.toList()
                    if (transitRouteRequests.none { it.id == routeId })
                        transitRouteRequests += ConflictAwareRegionalRouter.RouteRequest(
                            routeId,
                            routeStart,
                            routeEnd,
                            eligible
                        )
                }
            }
        }
        incomingTransfers.sortedBy { it.id }.forEach { transfer ->
            val port = portChildByTransferId.getValue(transfer.id)
            val receiverChild = childFor(transfer.toCell)
            val expectedTerminal = expectedTerminalByChild[receiverChild]
            val routeEnd = if (port == receiverChild && expectedTerminal >= 0 && expectedTerminal != receiverChild &&
                logicalDestinationByAnchor[zoneAnchorByChild[receiverChild]] is RegionalRouteDestination.LogicalLake)
                expectedTerminal else receiverChild
            connectPath(port, routeEnd, expectedTerminal, transfer.id)
        }
        outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val cascadeSegment = cascadeSegmentByParentTransferId[transfer.id]
            if (cascadeSegment != null && firstCascadeParentTransferById[cascadeSegment.first.id] == transfer.id &&
                cascadeSegment.first.spillwayParentCell?.let(partition.ownership::owner) == bounds.id) return@forEach
            val sourceChild = childFor(transfer.fromCell)
            val port = portChildByTransferId.getValue(transfer.id)
            connectPath(sourceChild, port, expectedTerminalByChild[sourceChild], transfer.id)
        }
        val effectiveFlowByParent = graph.edges.asSequence().filter { it.parentCell != null }
            .groupBy { it.parentCell!! }.mapValues { (_, edges) -> edges.maxOfOrNull { it.annualVolumeM3 } ?: 0.0 }
        for (parentCell in regionParentCells) {
            val fromChild = childFor(parentCell)
            fun markTerminal() {
                if (outgoingTransfers.none { it.fromCell == parentCell }) terminals += fromChild
            }
            if (!world.fields.landMask[parentCell / size][parentCell % size]) {
                markTerminal()
                continue
            }
            // Standing-water interiors collapse to one logical lake node; their parent D8
            // receivers are not terrestrial L1 edges.
            if (graph.floodedLakeByCell.containsKey(parentCell)) continue
            val nextParent = receiver[parentCell]
            if (nextParent !in receiver.indices) {
                markTerminal()
                continue
            }
            if (graph.floodedLakeByCell.containsKey(nextParent)) {
                if (partition.ownership.owner(nextParent) != bounds.id) {
                    markTerminal()
                    continue
                }
                val lakeChild = childFor(nextParent)
                if (fromChild != lakeChild) {
                    if (expectedTerminalByChild[fromChild] != lakeChild || expectedTerminalByChild[lakeChild] != lakeChild) {
                        conflict =
                            "Parent route $parentCell->$nextParent does not terminate at its authoritative lake child"
                        continue
                    }
                    connectPath(fromChild, lakeChild, lakeChild, "lake-inflow:$parentCell:$nextParent")
                }
                continue
            }
            if (partition.ownership.owner(nextParent) != bounds.id || !world.fields.landMask[nextParent / size][nextParent % size]) {
                markTerminal()
                continue
            }
            val toChild = childFor(nextParent)
            if (fromChild != toChild) {
                val destination = expectedTerminalByChild[fromChild]
                if (destination != expectedTerminalByChild[toChild]) {
                    conflict = "Parent edge $parentCell->$nextParent changes authoritative terminal destination"
                    continue
                }
                val direct = childLine(fromChild, toChild, width)
                val path =
                    if (direct.all { expectedTerminalByChild[it] == destination } && direct.asList().zipWithNext()
                            .all { (from, to) ->
                                mandatory[from] == null || mandatory[from] == to
                            }) direct else findConflictAwarePath(
                        fromChild,
                        toChild,
                        destination,
                        expectedTerminalByChild
                    )
                // A parent D8 edge into a large logical lake catchment can have no legal
                // intermediate L1 corridor because neighboring source-owned areas form a
                // terminal barrier. Preserve its authoritative destination by routing this
                // edge directly to the already resolved lake child; the shared logical lake
                // remains the terminal, and no physical source is reassigned.
                val resolvedPath = path ?: if (destination in lakeIdByTerminalChild) {
                    findConflictAwarePath(fromChild, destination, destination, expectedTerminalByChild)
                } else null
                if (resolvedPath == null) {
                    conflict = "No destination-preserving child path for parent edge $parentCell->$nextParent"
                    continue
                }
                for (pair in resolvedPath.asList().zipWithNext()) {
                    val previous = mandatory.putIfAbsent(pair.first, pair.second)
                    if (previous != null && previous != pair.second && expectedTerminalByChild[previous] != destination)
                        conflict = "Incompatible mandatory corridor at L1 cell ${pair.first}"
                    if ((effectiveFlowByParent[parentCell] ?: 0.0) >= config.riverThresholdM3PerYear) {
                        inheritedRiverCells += pair.first
                        inheritedRiverCells += pair.second
                    }
                }
            }
        }
        // A child anchor can represent several consecutive L0 cells that collapse to
        // the same L1 index. Ensure the collapsed anchor still has a receiver.
        for (anchor in zoneAnchorByChild.distinct()) {
            if (anchor in terminals || mandatory.containsKey(anchor)) continue
            var parent = parentCellByAnchor[anchor]
            if (parent !in receiver.indices) continue
            val seen = hashSetOf<Int>()
            var targetChild: Int? = null
            var targetTransfer: PhysicalBoundaryTransfer? = null
            while (parent in receiver.indices && seen.add(parent)) {
                val next = receiver[parent]
                if (!world.fields.landMask[parent / size][parent % size] || next !in receiver.indices ||
                    partition.ownership.owner(next) != bounds.id || !world.fields.landMask[next / size][next % size]
                ) {
                    val transfer = outgoingTransfers.firstOrNull { it.fromCell == parent }
                    targetTransfer = transfer
                    targetChild = transfer?.let { portChildByTransferId[it.id] }
                        ?: parentToChild[parent].takeIf { it in terminals }
                    break
                }
                // A logical lake is the route destination. Do not require an L1 D8 path
                // between two flooded parent cells that happen to map to different children.
                val lakeAtNext = graph.floodedLakeByCell[next]?.removePrefix("lake-node:")
                if (lakeAtNext != null) {
                    targetChild = expectedTerminalByAnchor[anchor] ?: childFor(next)
                    break
                }
                val nextChild = childFor(next)
                if (nextChild != anchor) {
                    targetChild = nextChild; break
                }
                parent = next
            }
            var target = targetChild ?: continue
            val destination = expectedTerminalByChild[anchor]
            val line = childLine(anchor, target, width)
            var path = if (line.all { expectedTerminalByChild[it] == destination } && line.asList().zipWithNext()
                    .all { (from, to) ->
                        mandatory[from] == null || mandatory[from] == to
                    }) line else findConflictAwarePath(anchor, target, destination, expectedTerminalByChild)
            if (path == null) {
                val relaxed = expectedTerminalByChild.copyOf()
                for (cell in relaxed.indices) {
                    if (cell !in terminals && physicalSourceParentsByChild[cell].isEmpty() &&
                        localRunoff[cell] == 0.0 && imported[cell] == null
                    )
                        relaxed[cell] = destination
                }
                val protectedMandatory = mandatory.filter { (cell, _) ->
                    cell in terminals || physicalSourceParentsByChild[cell].isNotEmpty() ||
                        localRunoff[cell] != 0.0 || imported[cell] != null || cell == target
                }
                path = findConflictAwarePath(anchor, target, destination, relaxed, protectedMandatory)
                if (path == null && targetTransfer != null) {
                    val transfer = targetTransfer!!
                    val portId = "${transfer.id}#crossing:0"
                    val port = spatialPorts.firstOrNull { it.crossingId == portId }
                    val oldVolume = expectedByTerminal[target]
                    if (port != null && portChildByTransferId[transfer.id] == target &&
                        oldVolume != null && kotlin.math.abs(oldVolume - transfer.annualVolumeM3) <= 1.0 &&
                        localRunoff[target] == 0.0 && imported[target] == null &&
                        portChildByTransferId.none { (id, cell) -> id != transfer.id && cell == target }
                    ) {
                        val excluded = (0 until count).filterTo(hashSetOf()) { cell ->
                            val sourceConflict = localRunoff[cell] > 0.0 &&
                                physicalSourceParentsByChild[cell].any { sourceParent ->
                                    expectedTerminalByAnchor[parentToChild[sourceParent]] != target
                                }
                            val claimedElsewhere = crossingChild.any { (crossing, assigned) ->
                                crossing != portId && assigned == cell
                            }
                            sourceConflict || claimedElsewhere || imported[cell] != null ||
                                (cell in terminals && cell != target)
                        }
                        val candidates = SpatialTransferProjector.boundaryCellCandidates(
                            port, bounds, width, height, cellSizeM, excluded, maximumDistanceInCells = 4.0
                        ).filter { it != target }
                        for (candidate in candidates) {
                            val candidateDestinations = relaxed.copyOf()
                            candidateDestinations[candidate] = destination
                            val fixedForRelocation = protectedMandatory.filterKeys { it != target }
                            val candidatePath = findConflictAwarePath(
                                anchor, candidate, destination, candidateDestinations, fixedForRelocation
                            ) ?: continue
                            // Move only the physical crossing endpoint; preserve its authoritative
                            // volume and retarget exactly the parent catchments already assigned to it.
                            terminals.remove(target)
                            expectedByTerminal.remove(target)
                            terminals += candidate
                            expectedByTerminal[candidate] = transfer.annualVolumeM3
                            crossingChild[portId] = candidate
                            portChildByTransferId[transfer.id] = candidate
                            expectedTerminalByAnchor.keys.toList().forEach { routedAnchor ->
                                if (expectedTerminalByAnchor[routedAnchor] == target)
                                    expectedTerminalByAnchor[routedAnchor] = candidate
                            }
                            expectedTerminalByChild.indices.forEach { cell ->
                                if (expectedTerminalByChild[cell] == target) expectedTerminalByChild[cell] = candidate
                                if (boundaryPathDestination[cell] == target) boundaryPathDestination[cell] = candidate
                            }
                            zoneAnchorByChild[candidate] = candidate
                            expectedTerminalByChild[candidate] = candidate
                            expectedTerminalByAnchor[candidate] = candidate
                            val retiredPortCell = (0 until count).filter { cell ->
                                cell != target && kotlin.math.abs(cell % width - target % width) <= 1 &&
                                    kotlin.math.abs(cell / width - target / width) <= 1 &&
                                    expectedTerminalByChild[cell] >= 0 && expectedTerminalByChild[cell] != candidate
                            }.sortedWith(compareBy<Int>({
                                kotlin.math.abs(it % width - target % width) + kotlin.math.abs(it / width - target / width)
                            }, { it })).firstOrNull()
                            if (retiredPortCell != null && physicalSourceParentsByChild[target].isEmpty() &&
                                localRunoff[target] == 0.0 && imported[target] == null
                            ) {
                                expectedTerminalByChild[target] = expectedTerminalByChild[retiredPortCell]
                                zoneAnchorByChild[target] = zoneAnchorByChild[retiredPortCell]
                                boundaryPathDestination[target] = boundaryPathDestination[retiredPortCell]
                                mandatory.remove(target)
                            }
                            path = candidatePath
                            target = candidate
                            break
                        }
                    }
                    val resolvedTransfer = targetTransfer
                    if (resolvedTransfer != null &&
                        (conflict == "No destination-preserving path for boundary port ${resolvedTransfer.id}" ||
                            conflict == "Boundary connector ${resolvedTransfer.id} crosses authoritative destination zones"))
                        conflict = null
                }
                if (path == null) {
                    val logicalLakeId = lakeIdByTerminalChild[target]
                    val alternateEntries = logicalLakeId?.let { lakeId ->
                        lakeIdByTerminalChild.filterValues { it == lakeId }.keys.filter { it != target }.sorted()
                    }.orEmpty()
                    for (entry in alternateEntries) {
                        val lakeEntryDestinations = relaxed.copyOf()
                        lakeEntryDestinations[entry] = destination
                        val candidatePath = findConflictAwarePath(
                            anchor, entry, destination,
                            lakeEntryDestinations, protectedMandatory
                        )
                        if (candidatePath != null) {
                            target = entry
                            path = candidatePath
                            break
                        }
                    }
                }
                if (path != null) {
                    path.asList().zipWithNext().forEach { (from, to) ->
                        if (physicalSourceParentsByChild[from].isEmpty() && localRunoff[from] == 0.0 &&
                            imported[from] == null && from !in terminals
                        ) mandatory.remove(from)
                    }
                    path.forEach { cell ->
                        if (physicalSourceParentsByChild[cell].isEmpty() &&
                            localRunoff[cell] == 0.0 && imported[cell] == null
                        ) {
                            zoneAnchorByChild[cell] = anchor
                            expectedTerminalByChild[cell] = destination
                            boundaryPathDestination[cell] = destination
                        }
                    }
                }
            }
            if (path == null) {
                val chain = mutableListOf<String>()
                var traceParent = parentCellByAnchor[anchor]
                val traceSeen = hashSetOf<Int>()
                while (traceParent in receiver.indices && traceSeen.add(traceParent) && chain.size < 128) {
                    val traceChild = childFor(traceParent)
                    chain += "$traceParent->$traceChild(term=${expectedTerminalByChild[traceChild]},lake=${graph.floodedLakeByCell[traceParent] ?: "-"})"
                    val next = receiver[traceParent]
                    if (next in receiver.indices && graph.floodedLakeByCell.containsKey(next)) {
                        chain += "lake-entry=$traceParent->$next(node=${graph.floodedLakeByCell[next]},owner=${partition.ownership.owner(next)},child=${childFor(next)})"
                    }
                    if (next !in receiver.indices || partition.ownership.owner(next) != bounds.id ||
                        graph.floodedLakeByCell.containsKey(next)
                    ) break
                    traceParent = next
                }
                val blocked = childLine(anchor, target, width).filter { child ->
                    expectedTerminalByChild[child] != destination || child in terminals || mandatory[child] != null
                }.joinToString(";") { child ->
                    "$child(term=${expectedTerminalByChild[child]},terminal=${child in terminals},next=${mandatory[child] ?: -1})"
                }

                fun neighborReport(cell: Int): String {
                    val x = cell % width;
                    val y = cell / width
                    return buildList {
                        for (dy in -1..1) for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = x + dx;
                            val ny = y + dy
                            if (nx !in 0 until width || ny !in 0 until height) continue
                            val n = ny * width + nx
                            add("$n(term=${expectedTerminalByChild[n]},terminal=${n in terminals},next=${mandatory[n] ?: -1},runoff=${localRunoff[n]},sources=${physicalSourceParentsByChild[n].size},lake=${lakeIdByTerminalChild[n] ?: "-"})")
                        }
                    }.joinToString(";")
                }
                conflict = "Collapsed L0 receiver chain from anchor $anchor has no destination-preserving L1 path; " +
                    "parentStart=${parentCellByAnchor[anchor]},target=$target,destination=$destination," +
                    "parentChain=${chain.joinToString(";")},blockedDirectLine=$blocked," +
                    "anchorNeighbors=${neighborReport(anchor)},targetNeighbors=${neighborReport(target)},pathSearch=$lastPathSearchDiagnostic"
                continue
            }
            path.asList().zipWithNext().forEach { (from, to) -> mandatory.putIfAbsent(from, to) }
        }
        adaptiveRoutingStarted?.let { metrics?.record("adaptive_and_base_route_embedding", System.nanoTime() - it) }
        if (conflict != null) {
            val finalConflict = conflict ?: error("Missing regional routing failure detail")
            val transitRepresentabilityFailure =
                finalConflict.startsWith("Transit path") || finalConflict.startsWith("Transit entry") ||
                    finalConflict.startsWith("Transit exit") || finalConflict.startsWith("Transit ports") || finalConflict.startsWith("Independent transit")
            val conflictStatus = when {
                finalConflict.contains("search budget exhausted") || searchBudgetExhausted -> "SEARCH_BUDGET_EXHAUSTED"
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
        val actualLakeSpillImports = linkedMapOf<Int, Double>()
        val spillwayLakeTerminalCells = linkedSetOf<Int>()
        if (resolvedDrainage.status == "PASS") {
            lakeIdByTerminalChild.values.distinct().sorted().forEach { lakeId ->
                val overflow = graph.edges.singleOrNull { it.from == "lake-node:$lakeId" && it.type == "LAKE_OVERFLOW" }
                    ?: return@forEach
                val outletParent = overflow.to.takeIf {
                    it.startsWith("cell:") || it.startsWith("ocean:") || it.startsWith("boundary:")
                }?.substringAfter(':')?.toIntOrNull() ?: return@forEach
                if (outletParent !in partition.ownership.byCell.indices || partition.ownership.owner(outletParent) != bounds.id)
                    return@forEach
                val outletChild = parentToChild[outletParent]
                if (outletChild !in 0 until count) return@forEach
                val lakeCells = lakeIdByTerminalChild.filterValues { it == lakeId }.keys
                spillwayLakeTerminalCells += lakeCells
                val routedInflow = lakeCells.sumOf { resolvedDrainage.accumulationM3PerYear.getOrElse(it) { 0.0 } }
                val localLakeTerms = physicalInventory.asSequence()
                    .filter { it.lakeId == lakeId && partition.ownership.owner(it.cell) == bounds.id }
                    .map(PhysicalWaterTermSplitter::split)
                    .fold(0.0) { total, terms -> total + terms.lakeNetContributionM3PerYear }
                val accountingIn = partition.lakeTransfers.asSequence()
                    .filter { it.lakeId == lakeId && it.toRegion == bounds.id }
                    .sumOf { it.annualVolumeM3 }
                val actualOutflow = routedInflow + localLakeTerms + accountingIn
                if (!actualOutflow.isFinite() || actualOutflow < -1e-6 ||
                    kotlin.math.abs(actualOutflow - overflow.annualVolumeM3) > 1.0) {
                    conflict = "Measured lake $lakeId spillway balance $actualOutflow m³/year does not match " +
                        "authoritative overflow ${overflow.annualVolumeM3} m³/year " +
                        "(routedInflow=$routedInflow,localLakeNet=$localLakeTerms,accountingIn=$accountingIn)"
                    return@forEach
                }
                val destination = expectedTerminalByChild[outletChild]
                val incompatibleSources = physicalSourceParentsByChild[outletChild].filter { parent ->
                    expectedTerminalByAnchor[parentToChild[parent]] != destination
                }
                if (incompatibleSources.isNotEmpty()) {
                    conflict = "Lake $lakeId spillway outlet child $outletChild overlaps independently routed sources " +
                        "${incompatibleSources.sorted()} with destination $destination"
                    return@forEach
                }
                if (actualOutflow > 1e-9) {
                    imported[outletChild] = (imported[outletChild] ?: 0.0) + actualOutflow
                    actualLakeSpillImports[outletChild] = (actualLakeSpillImports[outletChild] ?: 0.0) + actualOutflow
                }
                lakeSpillwayOutflowM3PerYear[lakeId] = actualOutflow.coerceAtLeast(0.0)
                lakeSpillwayOutletChildByLake[lakeId] = outletChild
            }
            if (actualLakeSpillImports.isNotEmpty() && conflict == null) {
                resolvedDrainage = RegionalDrainageResolver.resolve(
                    width, height, originalElevation, localRunoff, terminals,
                    fixed, imported, config.riverThresholdM3PerYear, 1.0, config.maxConditioningM,
                    zoneAnchorByChild, expectedTerminalByChild
                )
            }
        }
        var adaptiveLocalSourceRouteDiagnostic: String? = null
        fun resolvedTerminal(start: Int): Int {
            var at = start
            val seen = hashSetOf<Int>()
            while (at in resolvedDrainage.downstream.indices && seen.add(at)) {
                val next = resolvedDrainage.downstream[at]
                if (next < 0) return at
                at = next
            }
            return -1
        }
        // If a weighted local source enters the transit-only coarse branch, route that source
        // through its own 4x corridor to the authoritative outlet and inject its volume once.
        // Transit water remains at the typed connector's separate terminal.
        if (resolvedDrainage.downstream.all { it >= -1 } && typedAdaptiveConnectorRoutes.isNotEmpty()) {
            var localRouteAttempt = 0
            while (localRouteAttempt++ < 16) {
                val sourceCell = physicalSourceParentsByChild.indices.asSequence()
                    .filter { localRunoff[it] > 1.0 && physicalSourceParentsByChild[it].isNotEmpty() }
                    .sorted().firstOrNull { cell -> resolvedTerminal(cell) != expectedTerminalByChild[cell] }
                    ?: break
                val observedTerminal = resolvedTerminal(sourceCell)
                val selectedParents = physicalSourceParentsByChild[sourceCell].filter { parent ->
                    val destination = expectedTerminalByAnchor[parentToChild[parent]] ?: -1
                    destination >= 0 && destination != observedTerminal
                }.sorted()
                if (selectedParents.isEmpty()) break
                val target = expectedTerminalByAnchor[parentToChild[selectedParents.first()]] ?: break
                val parents = selectedParents.filter { expectedTerminalByAnchor[parentToChild[it]] == target }
                val contributions = parents.mapNotNull { parent ->
                    physicalTermsByChildParent[sourceCell][parent]?.let { parent to it }
                }.filter { (_, terms) -> terms[0] - terms[1] > 0.0 }
                val volume = contributions.sumOf { (_, terms) -> (terms[0] - terms[1]).coerceAtLeast(0.0) }
                if (volume <= 1.0 || target !in terminals || volume > localRunoff[sourceCell] + 1.0) break

                val fineWidth = width * 4;
                val fineHeight = height * 4;
                val fineSize = cellSizeM / 4.0
                val fineElevation = DoubleArray(fineWidth * fineHeight)
                val allowed = BooleanArray(fineElevation.size)
                val startX = bounds.minX + (sourceCell % width + .5) * cellSizeM
                val startY = bounds.minY + (sourceCell / width + .5) * cellSizeM
                val targetX = bounds.minX + (target % width + .5) * cellSizeM
                val targetY = bounds.minY + (target / width + .5) * cellSizeM
                fun corridorDistance(x: Double, y: Double): Double {
                    val dx = targetX - startX;
                    val dy = targetY - startY
                    val length2 = dx * dx + dy * dy
                    val t = if (length2 == 0.0) 0.0 else (((x - startX) * dx + (y - startY) * dy) / length2).coerceIn(
                        0.0,
                        1.0
                    )
                    return kotlin.math.hypot(x - (startX + t * dx), y - (startY + t * dy)) / cellSizeM
                }
                for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
                    val fine = fy * fineWidth + fx
                    val coarse = (fy / 4) * width + fx / 4
                    val x = bounds.minX + (fx + .5) * fineSize
                    val y = bounds.minY + (fy + .5) * fineSize
                    if (corridorDistance(x, y) > 4.0) continue
                    val anchorParent = parentCellByAnchor[zoneAnchorByChild[coarse]]
                    if (anchorParent !in 0 until size * size || !world.fields.landMask[anchorParent / size][anchorParent % size]) continue
                    fineElevation[fine] = HierarchyPhase3A.sampleTerrain(
                        world, x, y,
                        config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                    )
                    allowed[fine] = true
                }
                fun fineIndex(x: Double, y: Double): Int {
                    val fx = kotlin.math.round((x - bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
                    val fy = kotlin.math.round((y - bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
                    return fy * fineWidth + fx
                }

                val startFine = fineIndex(startX, startY);
                val targetFine = fineIndex(targetX, targetY)
                allowed[startFine] = true; allowed[targetFine] = true
                val sourceId = "local-source:$sourceCell:$target:${parents.joinToString("+")}"
                val route = AdaptiveRegionalRefinement.routeTypedConnector(
                    crossingId = sourceId, crossingX_M = startX, crossingY_M = startY,
                    bounds = bounds, width = width, height = height, cellSizeM = cellSizeM,
                    terminalChildCell = target, terminalElevationM = conditioningReferenceElevationM[target],
                    volumeM3PerYear = volume, fineElevationM = fineElevation, allowedFineCells = allowed,
                    maxConditioningM = config.maxConditioningM,
                    crossingOriginalElevationM = HierarchyPhase3A.sampleTerrain(
                        world, startX, startY,
                        config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
                    )
                )
                if (route == null) {
                    adaptiveLocalSourceRouteDiagnostic =
                        "No bounded fine route for local source child=$sourceCell outlet=$target parents=${parents.joinToString()}; actualCoarseOutlet=$observedTerminal"
                    break
                }
                val endPointIsInTarget = route.vertices.lastOrNull()?.let { vertex ->
                    vertex.xM >= bounds.minX + (target % width) * cellSizeM &&
                        vertex.xM <= bounds.minX + (target % width + 1) * cellSizeM &&
                        vertex.yM >= bounds.minY + (target / width) * cellSizeM &&
                        vertex.yM <= bounds.minY + (target / width + 1) * cellSizeM
                } ?: false
                if (!endPointIsInTarget) {
                    adaptiveLocalSourceRouteDiagnostic =
                        "Fine route for local source child=$sourceCell does not transition into outlet child=$target"
                    break
                }
                localRunoff[sourceCell] = (localRunoff[sourceCell] - volume).coerceAtLeast(0.0)
                localRunoff[target] += volume
                parents.forEach { parent ->
                    physicalSourceParentsByChild[sourceCell].remove(parent)
                    physicalSourceParentsByChild[target].add(parent)
                }
                val remainingSourceVolume = physicalSourceParentsByChild[sourceCell].sumOf { parent ->
                    (physicalTermsByChildParent[sourceCell][parent]?.let { it[0] - it[1] } ?: 0.0).coerceAtLeast(0.0)
                }
                if (localRunoff[sourceCell] <= 1.0 && remainingSourceVolume <= 1.0) {
                    expectedTerminalByChild[sourceCell] = observedTerminal
                    zoneAnchorByChild[sourceCell] = observedTerminal
                }
                typedAdaptiveConnectorRoutes += route
                resolvedDrainage = RegionalDrainageResolver.resolve(
                    width, height, originalElevation, localRunoff, terminals,
                    fixed, imported, config.riverThresholdM3PerYear, 1.0, config.maxConditioningM,
                    zoneAnchorByChild, expectedTerminalByChild
                )
                if (resolvedDrainage.status != "PASS") break
            }
        }
        if (resolvedDrainage.downstream.all { it >= -1 }) {
            val resolvedTerminals = IntArray(count) { resolvedTerminal(it) }
            val activeSourceCells = physicalSourceParentsByChild.indices
                .filterTo(linkedSetOf()) { physicalSourceParentsByChild[it].isNotEmpty() }
            val protectedCells = (terminals + expectedByTerminal.keys + crossingChild.values + imported.keys).toSet()
            val reconciled = AdaptiveRegionalRefinement.reconcileDryCellDestinations(
                expectedTerminalByChild, resolvedTerminals, localRunoff, imported,
                resolvedDrainage.accumulationM3PerYear, activeSourceCells, protectedCells
            )
            reconciled.copyInto(expectedTerminalByChild)
            val (alignedTerminals, alignedAnchors) = AdaptiveRegionalRefinement.alignTypedTransitTerminals(
                expectedTerminalByChild, zoneAnchorByChild, localRunoff, imported, activeSourceCells,
                typedAdaptiveConnectorRoutes
            )
            alignedTerminals.copyInto(expectedTerminalByChild)
            alignedAnchors.copyInto(zoneAnchorByChild)
        }
        val sharedProfileElevation = resolvedDrainage.conditionedElevationM.copyOf()
        spatialPorts.filter { it.destinationRegion == bounds.id }.sortedBy { it.crossingId }.forEach { port ->
            val shared = sharedBoundaryElevationByCrossing[port.crossingId] ?: return@forEach
            if (typedAdaptiveConnectorRoutes.any { it.crossingId == port.crossingId }) return@forEach
            var at = adaptiveRoutingEntryByPort[port.crossingId] ?: crossingChild[port.crossingId] ?: return@forEach
            if (at !in sharedProfileElevation.indices) return@forEach
            sharedProfileElevation[at] = minOf(sharedProfileElevation[at], shared - .01)
            val seen = hashSetOf<Int>()
            while (at in resolvedDrainage.downstream.indices && seen.add(at)) {
                val next = resolvedDrainage.downstream[at]
                if (next !in sharedProfileElevation.indices) break
                sharedProfileElevation[next] = minOf(sharedProfileElevation[next], sharedProfileElevation[at] - .01)
                at = next
            }
        }
        val actualMaximumConditioning = maxOf(
            resolvedDrainage.maximumConditioningM,
            sharedProfileElevation.indices.maxOfOrNull { cell ->
                kotlin.math.abs(sharedProfileElevation[cell] - originalElevation[cell])
            } ?: 0.0)
        val drainage = resolvedDrainage.copy(
            conditionedElevationM = sharedProfileElevation,
            maximumConditioningM = actualMaximumConditioning,
            status = if (actualMaximumConditioning > config.maxConditioningM + 1e-9) "UNSATISFIED_CONSTRAINTS" else resolvedDrainage.status,
            message = if (actualMaximumConditioning > config.maxConditioningM + 1e-9)
                "Shared-boundary conditioning exceeds ${config.maxConditioningM} m" else resolvedDrainage.message
        )
        val hydrologyCorrectionByL1CellM = DoubleArray(count) { cell ->
            drainage.conditionedElevationM[cell] - originalElevation[cell]
        }
        val shorelineStarted = metrics?.let { System.nanoTime() }
        val lakeShorelines = refinedLakeFootprints.keys.sorted().associateWith { lakeId ->
            val surface = lakeSurfaceById.getValue(lakeId)
            val footprint = refinedLakeFootprints.getValue(lakeId)
            val footprintCells = footprint.floodedCoverageByL1Cell.keys
            val parentAtChild = IntArray(shorelineTerrain.size) { -1 }
            for (child in shorelineTerrain.indices) {
                val x = child % shorelineWidth
                val y = child / shorelineWidth
                val l1Cell = (y / shorelineRefinement) * width + x / shorelineRefinement
                if (l1Cell in footprintCells) parentAtChild[child] = l1Cell
            }
            val candidateCells = shorelineTerrain.indices.filter { parentAtChild[it] >= 0 }
            val wetSubcellCoverage = RegionalLakeWetSubcellSelector.selectDeepInterior(
                shorelineTerrain, width, height, shorelineRefinement,
                footprint.floodedCoverageByL1Cell, surface, hydrologyCorrectionByL1CellM,
                config.maxConditioningM
            )
            val wet = wetSubcellCoverage.keys
            val contour = RegionalLakeShorelineRasterizer.rasterize(
                lakeId, surface, wet, bounds, shorelineWidth,
                shorelineHeight, shorelineCellSize, wetSubcellCoverage
            )
            val submergedBed = RegionalLakeShorelineRasterizer.reconcileSubmergedBed(
                surface, wet.associateWith { shorelineTerrain[it] })
            val bedCorrections = wet.associateWith { child ->
                (shorelineTerrain[child] - submergedBed.getValue(child)).coerceAtLeast(0.0)
            }
            val maximumBedCorrection = bedCorrections.values.maxOrNull() ?: 0.0
            val terrainFloodMeasurement = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
                shorelineTerrain, wet, shorelineWidth, shorelineHeight, shorelineCellSize, surface,
                authoritativeFootprintSubcells = candidateCells.toSet()
            )
            contour.copy(
                candidateSubcellCount = candidateCells.size,
                minimumCandidateTerrainM = candidateCells.minOfOrNull { shorelineTerrain[it] },
                maximumCandidateTerrainM = candidateCells.maxOfOrNull { shorelineTerrain[it] },
                maximumWetTerrainM = submergedBed.values.maxOrNull(),
                submergedBedElevationM = submergedBed,
                bedCorrectionBySubcellM = bedCorrections,
                maximumBedCorrectionM = maximumBedCorrection,
                terrainFloodMeasurement = terrainFloodMeasurement,
                rasterizationAreaErrorBoundM2 = contour.rasterizationAreaErrorBoundM2)
        }
        shorelineStarted?.let { metrics?.record("shoreline_geometry_and_bathymetry", System.nanoTime() - it) }
        val flowMeasured = drainage.regionalResidualM3PerYear.isFinite() && drainage.downstream.all { it >= -1 }
        // Land inflow cells feeding a logical lake that immediately spills through a
        // reconstructed cascade are lake-node inputs, not separate regional discharges.
        val cascadeLakeIds = lakeCascadeTransfers.asSequence()
            .filter { it.fromLakeId in lakeSpillwayOutletNodeByLake }
            .map { it.fromLakeId }.toSet()
        val cascadeLakeInflowCells = lakeIdByTerminalChild.filterValues { it in cascadeLakeIds }.keys
        val additionalCascadeOutflowByCrossing = outgoingSpatialPorts.mapNotNull { port ->
            val cascade = cascadeOutflowByCrossing[port.crossingId] ?: return@mapNotNull null
            val measured = drainage.accumulationM3PerYear.getOrElse(crossingChild.getValue(port.crossingId)) { 0.0 }
            if (kotlin.math.abs(measured - port.annualVolumeM3PerYear) <= 1.0) null
            else port.crossingId to cascade
        }.toMap()
        val additionalCascadeOutflowByChild = additionalCascadeOutflowByCrossing.entries.groupBy(
            { (portId, _) -> crossingChild[portId] ?: error("Missing cascade crossing child $portId") },
            { it.value }
        ).mapValues { (_, volumes) -> volumes.sum() }
        fun measuredPortOutflow(port: SpatialBoundaryPort): Double {
            val ordinary = drainage.accumulationM3PerYear.getOrElse(crossingChild.getValue(port.crossingId)) { 0.0 }
            val cascadeSegment = cascadeSegmentByParentTransferId[port.parentTransferId]
            val sourceLakeOutflowAtLakeTerminal = cascadeSegment?.let { (cascade, pathIndex, _) ->
                pathIndex == 0 && firstCascadeParentTransferById[cascade.id] == port.parentTransferId &&
                    lakeIdByTerminalChild[crossingChild.getValue(port.crossingId)] == cascade.fromLakeId
            } == true
            // The first raster step out of a lake can share its L1 terminal cell with
            // terrestrial shoreline inflows. Those D8 inflows enter the logical lake and
            // are already part of the source-reconstructed cascade volume; they are not an
            // additional physical outflow across the spillway.
            return LakeCascadePortFlowResolver.measuredOutflow(
                ordinary,
                if (sourceLakeOutflowAtLakeTerminal) cascadeSegment!!.first.annualVolumeM3PerYear
                else additionalCascadeOutflowByCrossing[port.crossingId] ?: 0.0,
                sourceLakeOutflowAtLakeTerminal
            )
        }
        val discrepancy = if (flowMeasured) expectedByTerminal.entries.sumOf { (cell, expected) ->
            val portsAtCell = outgoingSpatialPorts.filter { crossingChild[it.crossingId] == cell }
            val actual = if (portsAtCell.isEmpty()) {
                drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 } + (additionalCascadeOutflowByChild[cell] ?: 0.0)
            } else portsAtCell.sumOf(::measuredPortOutflow)
            kotlin.math.abs(actual - expected)
        } else Double.NaN
        val terminalDiscrepancyDetail = if (flowMeasured) expectedByTerminal.entries.mapNotNull { (cell, expected) ->
            val portsAtCell = outgoingSpatialPorts.filter { crossingChild[it.crossingId] == cell }
            val actual = if (portsAtCell.isEmpty()) {
                drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 } + (additionalCascadeOutflowByChild[cell] ?: 0.0)
            } else portsAtCell.sumOf(::measuredPortOutflow)
            val difference = kotlin.math.abs(actual - expected)
            if (difference > 1.0) "cell:$cell expected=$expected actual=$actual discrepancy=$difference" else null
        }.take(5).joinToString("|") else ""
        val lakeAccountingIn = partition.lakeTransfers.filter { it.toRegion == bounds.id }.sumOf { it.annualVolumeM3 }
        val lakeAccountingOut = partition.lakeTransfers.filter { it.fromRegion == bounds.id }.sumOf { it.annualVolumeM3 }
        val lakeNetPhysicalInput = physicalInventory.asSequence()
            .filter { it.lakeId != null && partition.ownership.owner(it.cell) == bounds.id }
            .map(PhysicalWaterTermSplitter::split)
            .sumOf { it.lakeNetContributionM3PerYear }
        // Lake terms stay out of the land/D8 balance unless this region actually routes the
        // measured logical-lake spillway into its land graph. In that case lake P-loss and
        // accounting imports are the source terms for that routed spillway flow.
        val routedLakeNodeInput = if (actualLakeSpillImports.isNotEmpty() || additionalCascadeOutflowByCrossing.isNotEmpty())
            lakeNetPhysicalInput + lakeAccountingIn else 0.0
        val totalIncoming = imported.values.sum() - actualLakeSpillImports.values.sum() + localRunoff.sum() + routedLakeNodeInput
        val totalOut = terminals.filter { it !in spillwayLakeTerminalCells && it !in cascadeLakeInflowCells }
            .sumOf { drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } } +
            additionalCascadeOutflowByCrossing.values.sum()
        val residual = if (flowMeasured) totalIncoming - totalOut else Double.NaN
        // Lake precipitation is physically attributed to the same parent cell, but enters
        // the global graph at the logical lake node. Compare only terrestrial cell sources
        // against the terrestrial runoff routed through this regional D8 graph.
        val graphSourcesByCell = graph.sources.filter { it.physicalCellId != null && it.nodeId.startsWith("cell:") }
            .filter { partition.ownership.owner(it.physicalCellId!!) == bounds.id }
            .groupBy { it.physicalCellId!! }.mapValues { (_, terms) -> terms.sumOf { it.annualVolumeM3 } }
        val graphLossesByCell = graph.losses.filter { it.nodeId.startsWith("cell:") }
            .mapNotNull { loss -> loss.nodeId.substringAfter(':').toIntOrNull()?.let { it to loss.annualVolumeM3 } }
            .filter { (cell, _) -> partition.ownership.owner(cell) == bounds.id }
            .groupBy({ it.first }, { it.second }).mapValues { (_, terms) -> terms.sum() }
        val sourceDiscrepancy =
            physicalInventory.asSequence().filter { partition.ownership.owner(it.cell) == bounds.id }
                .sumOf { item ->
                    val expected = (graphSourcesByCell[item.cell] ?: 0.0) - (graphLossesByCell[item.cell] ?: 0.0)
                    val terms = PhysicalWaterTermSplitter.split(item)
                    kotlin.math.abs(terms.landNetRunoffM3PerYear - expected)
                }
        val destinationDiagnostic = if (drainage.status == "PASS") null else {
            fun terminal(start: Int): Int? {
                if (start !in drainage.downstream.indices || drainage.downstream.any { it < -1 }) return null
                var at = start;
                var steps = 0
                while (at in drainage.downstream.indices && steps++ <= count) {
                    val next = drainage.downstream[at]
                    if (next == -1) return at
                    if (next < 0) return null
                    at = next
                }
                return null
            }

            val mismatch = (0 until count).firstOrNull { cell ->
                terminal(cell) != expectedTerminalByChild[cell]
            }
            mismatch?.let { cell ->
                val expectedTerminal = expectedTerminalByChild[cell]
                val actualTerminal = terminal(cell)
                fun trace(start: Int): List<Int> {
                    val path = mutableListOf<Int>()
                    val seen = hashSetOf<Int>()
                    var at = start
                    while (at in drainage.downstream.indices && seen.add(at) && path.size <= drainage.downstream.size) {
                        path += at
                        val next = drainage.downstream[at]
                        if (next < 0) break
                        at = next
                    }
                    return path
                }

                val expectedParents = physicalInventory.filter { item ->
                    partition.ownership.owner(item.cell) == bounds.id && item.precipitationM3PerYear > item.lossesM3PerYear &&
                        expectedTerminalByAnchor[parentToChild[item.cell]] == expectedTerminal
                }.map { it.cell }.toSet()
                val parentRoutes = expectedParents.sorted().joinToString(";") { parent ->
                    val anchor = parentToChild[parent]
                    "$parent@$anchor=>${expectedTerminalByAnchor[anchor]}/actual:${terminal(anchor)}"
                }
                val observedPath = trace(cell).joinToString(";") { child ->
                    val next = drainage.downstream[child]
                    "$child>${if (next < 0) "TERM" else next}${if (mandatory[child] == next) "!" else ""}"
                }
                val actualParents = physicalInventory.filter { item ->
                    partition.ownership.owner(item.cell) == bounds.id && item.precipitationM3PerYear > item.lossesM3PerYear &&
                        actualTerminal != null && terminal(parentToChild[item.cell]) == actualTerminal
                }.map { it.cell }.toSet()
                var at = cell
                var incompatible: String? = null
                val seen = hashSetOf<Int>()
                while (at in drainage.downstream.indices && seen.add(at)) {
                    val to = drainage.downstream[at]
                    if (to < 0) break
                    if (expectedTerminalByChild[at] != expectedTerminalByChild[to]) {
                        incompatible = "$at->$to"; break
                    }
                    at = to
                }
                "Destination mismatch child=$cell expectedTerminal=$expectedTerminal actualTerminal=$actualTerminal " +
                    "localRunoff=${localRunoff.getOrElse(cell) { Double.NaN }} importedFlow=${imported[cell] ?: 0.0} " +
                    "zoneAnchor=${zoneAnchorByChild.getOrElse(cell) { -1 }} physicalSources=${
                        physicalSourceParentsByChild.getOrElse(
                            cell
                        ) { emptySet() }.sorted()
                    } " +
                    "expectedParentSources=${expectedParents.sorted()} actualParentSources=${actualParents.sorted()} " +
                    "sourceRoutes=[$parentRoutes] actualPath=[$observedPath] " +
                "childParents=${parentToChild.indices.filter { parentToChild[it] == cell }.take(12).map { parent ->
                    "$parent(land=${world.fields.landMask[parent / size][parent % size]},lake=${graph.floodedLakeByCell[parent]},receiver=${receiver[parent]})"
                }} lakeTerminal=${lakeIdByTerminalChild[cell]} zoneAnchor=${zoneAnchorByChild[cell]} " +
                "portsAtChild=${spatialPorts.filter { portChildByTransferId[it.parentTransferId] == cell }.map { port -> "${port.crossingId}:${if (port.sourceRegion == bounds.id) "OUT" else "IN"}:${port.parentFromCell}->${port.parentToCell}" }} " +
                "incomingAtChild=${incomingTransfers.filter { portChildByTransferId[it.id] == cell }.map { "${it.id}:${it.fromCell}->${it.toCell}" }} " +
                "outgoingAtChild=${outgoingTransfers.filter { portChildByTransferId[it.id] == cell }.map { "${it.id}:${it.fromCell}->${it.toCell}" }} terminal=${cell in terminals} " +
                    "unexpectedParentSources=${(actualParents - expectedParents).sorted()} " +
                    "missingParentSources=${(expectedParents - actualParents).sorted()} firstIncompatibleChildEdge=${incompatible ?: "NONE"}"
            }
        }
        val actualByPort = buildMap {
            if (drainage.status == "PASS") outgoingSpatialPorts.forEach { port ->
                put(port.crossingId, measuredPortOutflow(port))
            }
            importedByPort.forEach { (portId, volume) -> put(portId, volume) }
        }
        val waterAccountingStarted = metrics?.let { System.nanoTime() }
        val landPrecipitationBudget = precipitation.sum()
        val landLossBudget = losses.sum()
        val lakeTerms = physicalInventory.asSequence()
            .filter { it.lakeId != null && partition.ownership.owner(it.cell) == bounds.id }
            .map(PhysicalWaterTermSplitter::split).toList()
        val lakePrecipitationBudget = lakeTerms.sumOf { it.lakePrecipitationM3PerYear }
        val lakeLossBudget = lakeTerms.sumOf { it.lakeLossesM3PerYear }
        val transitCrossingIds = regionalTransitPorts.mapTo(hashSetOf()) { it.crossingId }
        val physicalBoundaryInflow = spatialPorts.asSequence()
            .filter { it.destinationRegion == bounds.id && it.crossingId !in transitCrossingIds }
            .sumOf { it.annualVolumeM3PerYear }
        val transitInflow = transitSegments.sumOf { it.annualVolumeM3PerYear }
        val physicalBoundaryOutflow = outgoingSpatialPorts.asSequence()
            .filter { it.crossingId !in transitCrossingIds }
            .sumOf { port -> actualByPort[port.crossingId] ?: 0.0 }
        val transitOutflow = regionalTransitPorts.filter { it.direction == "OUT" }
            .sumOf { drainage.accumulationM3PerYear.getOrElse(it.drainageDestinationChildCell) { 0.0 } }
        val terminalDischarge = (totalOut - physicalBoundaryOutflow - transitOutflow).coerceAtLeast(0.0)
        val resolvedWaterLedger = RegionalResolvedWaterLedger(
            bounds.id, landPrecipitationBudget, lakePrecipitationBudget, landLossBudget, lakeLossBudget,
            physicalBoundaryInflow, transitInflow, externalLakeSpillwayInflowByLake.values.sum(), lakeAccountingIn,
            physicalBoundaryOutflow, transitOutflow,
            lakeAccountingOut, terminalDischarge,
            landPrecipitationBudget + physicalBoundaryInflow + transitInflow +
                externalLakeSpillwayInflowByLake.values.sum() + routedLakeNodeInput -
                landLossBudget - physicalBoundaryOutflow - transitOutflow - terminalDischarge
        )
        waterAccountingStarted?.let { metrics?.record("water_accounting", System.nanoTime() - it) }
        val expectedByPort = buildMap {
            outgoingSpatialPorts.forEach { put(it.crossingId, it.annualVolumeM3PerYear) }
            importedByPort.forEach { (portId, volume) -> put(portId, volume) }
        }
        val portDiscrepancy = if (drainage.status == "PASS")
            (expectedByPort.entries.mapNotNull { (id, expected) -> actualByPort[id]?.let { kotlin.math.abs(it - expected) } }
                .maxOrNull() ?: 0.0)
        else Double.NaN
        val portDiscrepancyDetail = if (drainage.status == "PASS") expectedByPort.entries.mapNotNull { (id, expected) ->
            val actual = actualByPort[id] ?: return@mapNotNull "$id expected=$expected actual=MISSING"
            val difference = kotlin.math.abs(actual - expected)
            if (difference > 1.0) "$id expected=$expected actual=$actual discrepancy=$difference" else null
        }.take(5).joinToString("|") else ""
        val connectorElevationValid = typedAdaptiveConnectorRoutes.all { route ->
            val shared = sharedBoundaryElevationByCrossing[route.crossingId]
            (shared == null || kotlin.math.abs(shared - route.crossingConditionedElevationM) <= 1e-9) &&
                route.vertices.all { kotlin.math.abs(it.conditionedElevationM - it.originalElevationM) <= config.maxConditioningM + 1e-9 } &&
                route.vertices.zipWithNext()
                    .all { (a, b) -> a.conditionedElevationM >= b.conditionedElevationM + .009 } &&
                route.vertices.firstOrNull()
                    ?.let { first -> shared == null || first.conditionedElevationM <= shared - .009 } == true &&
                route.vertices.lastOrNull()?.let { last ->
                    last.conditionedElevationM >= drainage.conditionedElevationM.getOrElse(route.terminalChildCell) { Double.POSITIVE_INFINITY } + .009
                } == true
        }
        val lakeInflowByTerminalCell = lakeIdByTerminalChild.keys.sorted().associateWith { cell ->
            drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 }
        }
        val lakeInflowByLake = lakeIdByTerminalChild.entries.groupBy({ it.value }, { it.key })
            .mapValues { (_, cells) -> cells.sumOf { lakeInflowByTerminalCell[it] ?: 0.0 } }
        val bathymetryAuditedLakeShorelines = lakeShorelines.mapValues { (_, shoreline) ->
            val fineWidth = width * 4
            val lakeId = shoreline.lakeId
            val footprintParents = refinedLakeFootprints.getValue(lakeId).floodedCoverageByL1Cell.keys
            val footprintSubcells = buildSet {
                footprintParents.forEach { l1Cell ->
                    val coarseX = l1Cell % width
                    val coarseY = l1Cell / width
                    for (sy in 0 until 4) for (sx in 0 until 4) {
                        add((coarseY * 4 + sy) * fineWidth + coarseX * 4 + sx)
                    }
                }
            }
            val wetSubcells = shoreline.bedCorrectionBySubcellM.keys
            val audits = linkedMapOf<Int, RegionalLakeBathymetryCellAudit>()
            shoreline.bedCorrectionBySubcellM.toSortedMap().forEach { (fineCell, bedCorrection) ->
                val x = fineCell % fineWidth
                val y = fineCell / fineWidth
                val l1Cell = (y / 4) * width + x / 4
                val finalBed = shoreline.submergedBedElevationM.getValue(fineCell)
                val sampledBed = finalBed + bedCorrection
                val hydroDelta = drainage.conditionedElevationM[l1Cell] - originalElevation[l1Cell]
                val availableBedBudget = (config.maxConditioningM - kotlin.math.abs(hydroDelta)).coerceAtLeast(0.0)
                val conditionedBed = sampledBed + hydroDelta
                val requiredBedCorrection = (conditionedBed - (shoreline.waterSurfaceElevationM - .01)).coerceAtLeast(0.0)
                val boundedFinalBed = conditionedBed - minOf(requiredBedCorrection, availableBedBudget)
                audits[fineCell] = RegionalLakeBathymetryAuditor.auditCell(
                    originalElevationM = sampledBed,
                    conditionedElevationM = conditionedBed,
                    lakeBedCandidateElevationM = conditionedBed,
                    finalLakeBedElevationM = boundedFinalBed,
                    authoritativeWaterSurfaceM = shoreline.waterSurfaceElevationM,
                    maximumTerrainDisplacementM = config.maxConditioningM
                )
            }
            val dryTerrainCorrections = linkedMapOf<Int, Double>()
            (footprintSubcells - wetSubcells).sorted().forEach { fineCell ->
                val candidate = shorelineTerrain[fineCell]
                val x = fineCell % fineWidth
                val y = fineCell / fineWidth
                val l1Cell = (y / 4) * width + x / 4
                val hydroDelta = drainage.conditionedElevationM[l1Cell] - originalElevation[l1Cell]
                val conditionedCandidate = candidate + hydroDelta
                if (conditionedCandidate > shoreline.waterSurfaceElevationM && kotlin.math.abs(hydroDelta) <= 1e-12) return@forEach
                val availableTerrainBudget = (config.maxConditioningM - kotlin.math.abs(hydroDelta)).coerceAtLeast(0.0)
                val requiredRaise = (shoreline.waterSurfaceElevationM + .01 - conditionedCandidate).coerceAtLeast(0.0)
                val finalDryTerrain = conditionedCandidate + minOf(requiredRaise, availableTerrainBudget)
                val audit = RegionalLakeBathymetryAuditor.auditCell(
                    originalElevationM = candidate,
                    conditionedElevationM = conditionedCandidate,
                    lakeBedCandidateElevationM = conditionedCandidate,
                    finalLakeBedElevationM = finalDryTerrain,
                    authoritativeWaterSurfaceM = shoreline.waterSurfaceElevationM,
                    maximumTerrainDisplacementM = config.maxConditioningM,
                    isWetSubcell = false
                )
                audits[fineCell] = audit
                dryTerrainCorrections[fineCell] = audit.finalLakeBedElevationM - conditionedCandidate
            }
            val finalBeds = wetSubcells.sorted().associateWith { fineCell ->
                audits.getValue(fineCell).finalLakeBedElevationM
            }
            val finalCorrections = wetSubcells.sorted().associateWith { fineCell ->
                audits.getValue(fineCell).additionalBedCorrectionM
            }
            val reconciledTerrain = shorelineTerrain.copyOf()
            for (fineCell in reconciledTerrain.indices) {
                val x = fineCell % fineWidth
                val y = fineCell / fineWidth
                val l1Cell = (y / 4) * width + x / 4
                reconciledTerrain[fineCell] += drainage.conditionedElevationM[l1Cell] - originalElevation[l1Cell]
            }
            audits.forEach { (fineCell, audit) -> reconciledTerrain[fineCell] = audit.finalLakeBedElevationM }
            val reconciledTerrainFlood = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
                reconciledTerrain, wetSubcells, shorelineWidth, shorelineHeight, shorelineCellSize,
                shoreline.waterSurfaceElevationM, authoritativeFootprintSubcells = footprintSubcells
            )
            shoreline.copy(
                submergedBedElevationM = finalBeds,
                bedCorrectionBySubcellM = finalCorrections,
                maximumBedCorrectionM = finalCorrections.values.maxOrNull() ?: 0.0,
                maximumWetTerrainM = finalBeds.values.maxOrNull(),
                bathymetryAuditBySubcell = audits,
                terrainReconciliationCorrectionBySubcellM = dryTerrainCorrections,
                terrainFloodMeasurement = reconciledTerrainFlood
            )
        }
        val physicalPortGraphEdges = buildList {
            spatialPorts.sortedBy { it.crossingId }.forEach { port ->
                val portNode = "port:${port.crossingId}"
                if (port.sourceRegion == bounds.id) {
                    val volume = (actualByPort[port.crossingId] ?: 0.0) -
                        (cascadeOutflowByCrossing[port.crossingId] ?: 0.0)
                    if (volume > 1e-9) add(RegionalLakeGraphEdge(
                        "physical-port-out:${port.crossingId}",
                        "cell:${crossingChild.getValue(port.crossingId)}", portNode,
                        RegionalLakeEdgeKind.PHYSICAL_PORT, volume))
                }
                if (port.destinationRegion == bounds.id) {
                    val volume = importedByPort[port.crossingId] ?: port.annualVolumeM3PerYear
                    if (volume > 1e-9) {
                        val entry = adaptiveRoutingEntryByPort[port.crossingId]
                            ?: portChildByTransferId[port.parentTransferId]
                            ?: crossingChild.getValue(port.crossingId)
                        val destinationNode = "cell:$entry"
                        add(RegionalLakeGraphEdge("physical-port-in:${port.crossingId}", portNode, destinationNode,
                            RegionalLakeEdgeKind.PHYSICAL_PORT, volume))
                    }
                }
            }
        }
        val validationStarted = metrics?.let { System.nanoTime() }
        val regionalLakeGraph = buildRegionalLakeGraph(drainage, lakeIdByTerminalChild, lakeInflowByTerminalCell,
            lakeSpillwayOutflowM3PerYear, lakeSpillwayOutletChildByLake, lakeCascadeTransfers,
            lakeSpillwayOutletNodeByLake, physicalPortGraphEdges)
        val lakeGraphValidation = RegionalLakeGraphValidator.validate(regionalLakeGraph,
            lakeSpillwayOutletChildByLake.mapValues { (_, child) -> "cell:$child" } + lakeSpillwayOutletNodeByLake)
        val fractionalFootprintsValid = refinedLakeFootprints.values.all { it.geometryValid }
        val shorelineFailure = refinedLakeFootprints.entries.firstNotNullOfOrNull { (lakeId, footprint) ->
            val shoreline = bathymetryAuditedLakeShorelines[lakeId]
                ?: return@firstNotNullOfOrNull "lake $lakeId has no generated shoreline fragment"
            val areaDiscrepancy = kotlin.math.abs(shoreline.floodedAreaM2 - footprint.authoritativeFloodedAreaM2)
            val terrainMeasurement = shoreline.terrainFloodMeasurement
                ?: return@firstNotNullOfOrNull "lake $lakeId has no independent terrain-threshold flood measurement"
            val terrainAreaDiscrepancy = kotlin.math.abs(terrainMeasurement.floodedAreaM2 - footprint.authoritativeFloodedAreaM2)
            val terrainAreaErrorBound = RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
                terrainMeasurement.shorelineLengthM, cellSizeM.toDouble() / 4.0
            )
            val surface = lakeSurfaceById[lakeId]
            when {
                surface == null || kotlin.math.abs(shoreline.waterSurfaceElevationM - surface) > 1e-9 ->
                    "lake $lakeId shoreline does not use its authoritative water surface"
                shoreline.maximumWetTerrainM?.let { it > surface + 1e-9 } == true ->
                    "lake $lakeId wet terrain exceeds its authoritative water surface by ${shoreline.maximumWetTerrainM!! - surface} m"
                shoreline.candidateSubcellCount <= 0 || shoreline.wetL1Cells.isEmpty() ||
                    shoreline.connectedComponents <= 0 || shoreline.shorelineLengthM <= 0.0 || shoreline.shorelineSegments.isEmpty() ->
                    "lake $lakeId shoreline footprint or contour is empty"
                shoreline.shorelineSegments.any { segment ->
                    !segment.x1M.isFinite() || !segment.y1M.isFinite() || !segment.x2M.isFinite() || !segment.y2M.isFinite() ||
                        segment.x1M !in bounds.minX..bounds.maxX || segment.x2M !in bounds.minX..bounds.maxX ||
                        segment.y1M !in bounds.minY..bounds.maxY || segment.y2M !in bounds.minY..bounds.maxY
                } -> "lake $lakeId shoreline segment lies outside its regional bounds"
                areaDiscrepancy > shoreline.rasterizationAreaErrorBoundM2 + 1e-9 ->
                    "lake $lakeId shoreline area discrepancy $areaDiscrepancy m² exceeds the fixed ${shoreline.rasterizationAreaErrorBoundM2} m² rasterization bound"
                terrainAreaDiscrepancy > terrainAreaErrorBound + 1e-9 ->
                    "lake $lakeId independent terrain-threshold flooded area discrepancy $terrainAreaDiscrepancy m² exceeds geometric bound $terrainAreaErrorBound m²"
                shoreline.bathymetryAuditBySubcell.values.any { !it.withinTerrainBudget } -> {
                    val invalid = shoreline.bathymetryAuditBySubcell.values.filterNot { it.withinTerrainBudget }
                    val invalidWet = invalid.count { it.isWetSubcell }
                    val invalidDry = invalid.size - invalidWet
                    "lake $lakeId has $invalidWet wet / $invalidDry dry subcells over the combined ${config.maxConditioningM} m terrain budget or on the wrong side of the water surface; " +
                        "maximum displacement=${invalid.maxOfOrNull { it.totalEffectiveDisplacementM } ?: 0.0} m"
                }
                else -> null
            }
        }
        val shorelineQualified = shorelineFailure == null
        val accepted = conflict == null && drainage.status == "PASS" && discrepancy <= 1.0 && portDiscrepancy <= 1.0 &&
            kotlin.math.abs(residual) <= 1.0 && sourceDiscrepancy <= 1.0 && duplicateOutputCell == null && connectorElevationValid &&
            kotlin.math.abs(resolvedWaterLedger.residualM3PerYear) <= 1.0 && lakeGraphValidation.valid && fractionalFootprintsValid && shorelineQualified
        val status = when {
            accepted -> "PASS"
            conflict != null -> "UNSATISFIED_CONSTRAINTS"
            drainage.status != "PASS" -> drainage.status
            !fractionalFootprintsValid -> "UNSATISFIED_LAKE_FOOTPRINT"
            !shorelineQualified -> "UNSUPPORTED_LAKE_SHORELINE"
            duplicateOutputCell != null -> "UNSUPPORTED_PHYSICAL_PORTS"
            else -> "UNSATISFIED_CONSTRAINTS"
        }
        val message = if (status == "PASS") null else listOfNotNull(
            conflict,
            drainage.message,
            destinationDiagnostic,
            lakeGraphValidation.issues.takeIf { it.isNotEmpty() }?.joinToString("; "),
            if (!fractionalFootprintsValid) "Fractional flooded-area footprint exceeds the declared area contract" else null,
            shorelineFailure?.let { "Shoreline validation failed: $it" },
            duplicateOutputCell?.let { "Distinct outgoing ports ${it.crossingIds} share L1 terminal cell ${it.rasterCell}" },
            if (!connectorElevationValid) "Adaptive connector elevation profile is invalid or exceeds its shared boundary constraint" else null,
            "Boundary discrepancy=$discrepancy m³/year",
            terminalDiscrepancyDetail.takeIf { it.isNotEmpty() }?.let { "Boundary details=[$it]" },
            "Port discrepancy=$portDiscrepancy m³/year",
            portDiscrepancyDetail.takeIf { it.isNotEmpty() }?.let { "Port details=[$it]" },
            "Regional residual=$residual m³/year (landRunoff=${localRunoff.sum()},externalImports=${imported.values.sum() - actualLakeSpillImports.values.sum()},lakeNet=$lakeNetPhysicalInput,lakeAccountingIn=$lakeAccountingIn,lakeAccountingOut=$lakeAccountingOut,terminalOut=$totalOut,lakeTerminalAccumulation=${spillwayLakeTerminalCells.sumOf { drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } }},internalSpillwayFlow=${actualLakeSpillImports.values.sum()})",
            "Physical source budget discrepancy=$sourceDiscrepancy m³/year"
        )
            .joinToString("; ")
        validationStarted?.let { metrics?.record("runtime_validation", System.nanoTime() - it) }
        return RegionalTerrainResult(
            status,
            bounds.id,
            bounds,
            cellSizeM,
            width,
            height,
            parentElevation,
            originalElevation,
            drainage.conditionedElevationM,
            precipitation,
            losses,
            localRunoff,
            drainage,
            mandatory.size,
            discrepancy,
            precomputedGraphIdentity ?: graphIdentity(graph),
            message,
            inheritedRiverCells,
            buildMap {
                expectedByTerminal.keys.forEach { cell ->
                    put(
                        cell,
                        drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 })
                }
            },
            buildMap {
                expectedByTerminal.forEach { (cell, flow) -> put(cell, flow) }
            },
            regionParentCells.associateWith { parentToChild[it] },
            imported.toMap(),
            (incomingTransfers.associate { it.id to it.annualVolumeM3 } +
                transitSegments.associate { it.fromPortId to it.annualVolumeM3PerYear } + importedByPort),
            expectedTerminalByAnchor.toMap(),
            fixed.toMap(),
            physicalSourceParentsByChild.indices.filter { physicalSourceParentsByChild[it].isNotEmpty() }
                .associateWith { physicalSourceParentsByChild[it].toSet() },
            (outgoingTransfers.map { it to "OUT" } + incomingTransfers.map { it to "IN" }).map { (transfer, direction) ->
                val port = portChildByTransferId.getValue(transfer.id)
                val crossing = endpointCrossing(transfer, direction == "OUT")
                RegionalPhysicalBoundaryPort(
                    transfer.id, crossing.crossingX_M, crossing.crossingY_M, direction,
                    transfer.annualVolumeM3, transfer.fromCell, transfer.toCell, port,
                    if (direction == "OUT") port else expectedTerminalByChild[port], transfer.intermediateRegions,
                    if (direction == "OUT") 0 else transfer.crossings.lastIndex.coerceAtLeast(0),
                    "${transfer.id}#crossing:${
                        if (direction == "OUT") 0 else transfer.crossings.lastIndex.coerceAtLeast(
                            0
                        )
                    }"
                ).let { physicalPort ->
                    physicalPort.copy(
                        routingEntryChildCell = adaptiveRoutingEntryByPort[physicalPort.crossingId]
                            ?: physicalPort.adjacentChildCell,
                        adaptiveConnectorPath = adaptiveConnectorPathByPort[physicalPort.crossingId].orEmpty()
                    )
                }
            } + regionalTransitPorts,
            actualByPort,
            expectedByPort,
            spatialContract,
            transitPathCells = transitPathCells.toSet(),
            routingAnchorByChild = zoneAnchorByChild.copyOf(),
            expectedTerminalByChild = expectedTerminalByChild.copyOf(),
            adaptiveRefinementPatches = adaptivePatches.toList(),
            adaptiveFlowPaths = adaptiveFlowPaths.toList(),
            typedAdaptiveConnectorRoutes = typedAdaptiveConnectorRoutes.toList(),
            sharedBoundaryElevationByCrossing = sharedBoundaryElevationByCrossing.toMap(),
            lakeInflowByTerminalCellM3PerYear = lakeInflowByTerminalCell,
            lakeInflowByLakeM3PerYear = lakeInflowByLake,
            regionalLakeGraph = regionalLakeGraph,
            refinedLakeFootprints = refinedLakeFootprints,
            lakeShorelines = bathymetryAuditedLakeShorelines,
            logicalDestinationByAnchor = logicalDestinationByAnchor,
            lakeSpillwayOutflowM3PerYear = lakeSpillwayOutflowM3PerYear.toMap(),
            lakeSpillwayOutletChildByLake = lakeSpillwayOutletChildByLake.toMap(),
            lakeSpillwayOutletNodeByLake = lakeSpillwayOutletNodeByLake.toMap(),
            resolvedWaterLedger = resolvedWaterLedger)
    }

    private fun buildRegionalLakeGraph(
        drainage: RegionalDrainageResult,
        lakeIdByTerminalChild: Map<Int, String>,
        lakeInflowByTerminalCell: Map<Int, Double>,
        spillwayOutflowByLake: Map<String, Double>,
        spillwayOutletChildByLake: Map<String, Int>,
        lakeCascadeTransfers: List<RegionalLakeCascadeTransfer> = emptyList(),
        spillwayOutletNodeByLake: Map<String, String> = emptyMap(),
        physicalPortEdges: List<RegionalLakeGraphEdge> = emptyList()
    ): RegionalLakeGraph {
        val cellCount = drainage.downstream.size
        val nodes = (0 until cellCount).map { "cell:$it" }.toMutableSet()
        lakeIdByTerminalChild.values.forEach { nodes += "lake-node:$it" }
        spillwayOutflowByLake.keys.forEach { nodes += "lake-node:$it" }
        spillwayOutletNodeByLake.values.forEach { nodes += it }
        physicalPortEdges.forEach { edge ->
            nodes += edge.fromNode
            nodes += edge.toNode
        }
        lakeCascadeTransfers.filter { edge -> edge.fromLakeId !in spillwayOutletNodeByLake }.forEach { edge ->
            nodes += "lake-node:${edge.fromLakeId}"
            nodes += "lake-node:${edge.toLakeId}"
        }
        val edges = mutableListOf<RegionalLakeGraphEdge>()
        for (from in 0 until cellCount) {
            val to = drainage.downstream[from]
            if (to >= 0) edges += RegionalLakeGraphEdge(
                "land:$from:$to", "cell:$from", "cell:$to",
                RegionalLakeEdgeKind.LAND_DRAINAGE, drainage.accumulationM3PerYear.getOrElse(from) { 0.0 })
        }
        lakeIdByTerminalChild.toSortedMap().forEach { (child, lakeId) ->
            edges += RegionalLakeGraphEdge(
                "shoreline:$lakeId:$child", "cell:$child", "lake-node:$lakeId",
                RegionalLakeEdgeKind.SHORELINE_INFLOW, lakeInflowByTerminalCell[child] ?: 0.0
            )
        }
        spillwayOutflowByLake.toSortedMap().forEach { (lakeId, volume) ->
            val outletNode = spillwayOutletNodeByLake[lakeId]
                ?: spillwayOutletChildByLake[lakeId]?.let { "cell:$it" }
                ?: return@forEach
            edges += RegionalLakeGraphEdge("spillway:$lakeId:$outletNode", "lake-node:$lakeId", outletNode,
                RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, volume)
        }
        lakeCascadeTransfers.filter { edge -> edge.fromLakeId !in spillwayOutletNodeByLake }.sortedBy { it.id }.forEach { edge ->
            edges += RegionalLakeGraphEdge(edge.id, "lake-node:${edge.fromLakeId}", "lake-node:${edge.toLakeId}",
                RegionalLakeEdgeKind.LAKE_CASCADE, edge.annualVolumeM3PerYear)
        }
        edges += physicalPortEdges
        return RegionalLakeGraph(nodes, edges)
    }

    private fun childLine(start: Int, end: Int, width: Int): IntArray {
        var x = start % width;
        var y = start / width
        val x1 = end % width;
        val y1 = end / width
        val dx = kotlin.math.abs(x1 - x);
        val sx = if (x < x1) 1 else -1
        val dy = -kotlin.math.abs(y1 - y);
        val sy = if (y < y1) 1 else -1
        var error = dx + dy
        val path = mutableListOf(start)
        while (x != x1 || y != y1) {
            val twice = 2 * error
            if (twice >= dy) {
                error += dy; x += sx
            }
            if (twice <= dx) {
                error += dx; y += sy
            }
            path += y * width + x
        }
        return path.toIntArray()
    }

    private data class PathCell(val cell: Int, val cost: Double, val estimate: Double) : Comparable<PathCell> {
        override fun compareTo(other: PathCell): Int = compareValuesBy(this, other, PathCell::estimate, PathCell::cell)
    }

    /** Deterministic terrain-aware D8 path that cannot cross a different L0 destination zone. */
    internal fun constrainedPath(
        start: Int, end: Int, width: Int, height: Int, destination: Int,
        destinationByChild: IntArray, elevation: DoubleArray, terminals: Set<Int>
    ): IntArray? {
        if (destinationByChild[start] != destination || destinationByChild[end] != destination) return null
        val best = DoubleArray(width * height) { Double.POSITIVE_INFINITY }
        val previous = IntArray(width * height) { -1 }
        val open = PriorityQueue<PathCell>()
        fun heuristic(cell: Int): Double =
            maxOf(kotlin.math.abs(cell % width - end % width), kotlin.math.abs(cell / width - end / width)).toDouble()
        best[start] = 0.0
        open += PathCell(start, 0.0, heuristic(start))
        while (open.isNotEmpty()) {
            val current = open.remove()
            if (current.cost != best[current.cell]) continue
            if (current.cell == end) break
            val x = current.cell % width;
            val y = current.cell / width
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx;
                val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                val next = ny * width + nx
                if (destinationByChild[next] != destination || (next in terminals && next != end)) continue
                val uphill = (elevation[next] - elevation[current.cell]).coerceAtLeast(0.0)
                val terrainPenalty = uphill * 0.05 + kotlin.math.abs(elevation[next] - elevation[current.cell]) * 0.001
                val candidate = current.cost + (if (dx != 0 && dy != 0) kotlin.math.sqrt(2.0) else 1.0) + terrainPenalty
                if (candidate + 1e-12 < best[next]) {
                    best[next] = candidate
                    previous[next] = current.cell
                    open += PathCell(next, candidate, candidate + heuristic(next))
                }
            }
        }
        if (!best[end].isFinite()) return null
        val path = mutableListOf<Int>()
        var at = end
        while (at >= 0) {
            path += at
            if (at == start) break
            at = previous[at]
        }
        if (path.last() != start) return null
        return path.asReversed().toIntArray()
    }

    /** Conservative overlap of a nominal parent physical footprint with child-cell rectangles. */
    private fun footprintWeights(
        item: PhysicalCellInventory, fallbackChild: Int, allowedChildren: List<Int>, bounds: OwnedRegionBounds,
        width: Int, height: Int, childSizeM: Int, parentSpacingM: Double, parentSize: Int
    ): List<Pair<Int, Double>> {
        val side = kotlin.math.sqrt(item.physicalAreaM2).takeIf { it.isFinite() && it > 0.0 } ?: parentSpacingM
        val centerX = item.cell % parentSize * parentSpacingM
        val centerY = item.cell / parentSize * parentSpacingM
        val minX = maxOf(bounds.minX, centerX - side / 2.0)
        val maxX = minOf(bounds.maxX, centerX + side / 2.0)
        val minY = maxOf(bounds.minY, centerY - side / 2.0)
        val maxY = minOf(bounds.maxY, centerY + side / 2.0)
        if (maxX <= minX || maxY <= minY) return listOf(fallbackChild to 1.0)
        val startX = floor((minX - bounds.minX) / childSizeM).toInt().coerceIn(0, width - 1)
        val endX = floor(((maxX - bounds.minX - 1e-9) / childSizeM)).toInt().coerceIn(0, width - 1)
        val startY = floor((minY - bounds.minY) / childSizeM).toInt().coerceIn(0, height - 1)
        val endY = floor(((maxY - bounds.minY - 1e-9) / childSizeM)).toInt().coerceIn(0, height - 1)
        val overlaps = mutableListOf<Pair<Int, Double>>()
        for (y in startY..endY) for (x in startX..endX) {
            val overlapX = (minOf(maxX, bounds.minX + (x + 1) * childSizeM) - maxOf(
                minX,
                bounds.minX + x * childSizeM
            )).coerceAtLeast(0.0)
            val overlapY = (minOf(maxY, bounds.minY + (y + 1) * childSizeM) - maxOf(
                minY,
                bounds.minY + y * childSizeM
            )).coerceAtLeast(0.0)
            val area = overlapX * overlapY
            val child = y * width + x
            if (area > 0.0 && child in allowedChildren) overlaps += child to area
        }
        val total = overlaps.sumOf { it.second }
        if (total <= 0.0) {
            if (allowedChildren.isEmpty()) return listOf(fallbackChild to 1.0)
            val equalWeight = 1.0 / allowedChildren.size
            return allowedChildren.map { it to equalWeight }
        }
        return overlaps.map { it.first to (it.second / total) }
    }

    internal fun graphIdentity(graph: EffectiveHydrologyGraphV1): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val record = StringBuilder(256)
        fun emit(write: StringBuilder.() -> Unit) {
            record.setLength(0)
            record.write()
            digest.update(record.toString().toByteArray(Charsets.UTF_8))
        }
        graph.nodes.sortedBy { it.id }.forEach { node ->
            emit { append("N|").append(node.id).append('|').append(node.kind).append('\n') }
        }
        graph.edges.sortedBy { it.id }.forEach { edge ->
            emit {
                append("E|").append(edge.id).append('|').append(edge.from).append('|')
                    .append(edge.to).append('|').append(java.lang.Double.toHexString(edge.annualVolumeM3)).append('|')
                    .append(edge.type).append('\n')
            }
        }
        graph.sources.sortedBy { it.id }.forEach { source ->
            emit { append("S|").append(source.id).append('|').append(java.lang.Double.toHexString(source.annualVolumeM3)).append('\n') }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
