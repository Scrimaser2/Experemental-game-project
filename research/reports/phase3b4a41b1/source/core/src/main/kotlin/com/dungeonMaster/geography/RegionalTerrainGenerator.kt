package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.geography.regionalstage.*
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
        val elevationField = RegionalElevationFieldBuilder().build(
            world, bounds, cellSizeM, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
        )
        val parentElevation = elevationField.parentElevationM
        val originalElevation = elevationField.originalElevationM
        terrainStarted?.let { metrics?.record("regional_terrain_refinement", System.nanoTime() - it) }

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
        val repairResult = RegionalDrainageRepairCoordinator(routingInput, routingWorkspace)
            .repair(resolvedDrainage, fixed)
        resolvedDrainage = repairResult.drainage
        // Lake-dependent routing and bounded repair are complete. Transfer route-owned state
        // before diagnostics and snapshot publication; the workspace drops its mutable aliases.
        val routingResult = routingWorkspace.publish(fixed, repairResult.diagnostic)
        val sharedProfileElevation = resolvedDrainage.conditionedElevationM.copyOf()
        spatialPorts.filter { it.destinationRegion == bounds.id }.sortedBy { it.crossingId }.forEach { port ->
            val shared = sharedBoundaryElevationByCrossing[port.crossingId] ?: return@forEach
            if (routingResult.typedAdaptiveConnectorRoutes.any { it.crossingId == port.crossingId }) return@forEach
            var at = routingResult.adaptiveRoutingEntryByPort[port.crossingId] ?: routingResult.crossingChild[port.crossingId] ?: return@forEach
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
            val measured = drainage.accumulationM3PerYear.getOrElse(routingResult.crossingChild.getValue(port.crossingId)) { 0.0 }
            if (kotlin.math.abs(measured - port.annualVolumeM3PerYear) <= 1.0) null
            else port.crossingId to cascade
        }.toMap()
        val additionalCascadeOutflowByChild = additionalCascadeOutflowByCrossing.entries.groupBy(
            { (portId, _) -> routingResult.crossingChild[portId] ?: error("Missing cascade crossing child $portId") },
            { it.value }
        ).mapValues { (_, volumes) -> volumes.sum() }
        fun measuredPortOutflow(port: SpatialBoundaryPort): Double {
            val ordinary = drainage.accumulationM3PerYear.getOrElse(routingResult.crossingChild.getValue(port.crossingId)) { 0.0 }
            val cascadeSegment = cascadeSegmentByParentTransferId[port.parentTransferId]
            val sourceLakeOutflowAtLakeTerminal = cascadeSegment?.let { (cascade, pathIndex, _) ->
                pathIndex == 0 && firstCascadeParentTransferById[cascade.id] == port.parentTransferId &&
                    lakeIdByTerminalChild[routingResult.crossingChild.getValue(port.crossingId)] == cascade.fromLakeId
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
        val discrepancy = if (flowMeasured) routingResult.expectedByTerminal.entries.sumOf { (cell, expected) ->
            val portsAtCell = outgoingSpatialPorts.filter { routingResult.crossingChild[it.crossingId] == cell }
            val actual = if (portsAtCell.isEmpty()) {
                drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 } + (additionalCascadeOutflowByChild[cell] ?: 0.0)
            } else portsAtCell.sumOf(::measuredPortOutflow)
            kotlin.math.abs(actual - expected)
        } else Double.NaN
        val terminalDiscrepancyDetail = if (flowMeasured) routingResult.expectedByTerminal.entries.mapNotNull { (cell, expected) ->
            val portsAtCell = outgoingSpatialPorts.filter { routingResult.crossingChild[it.crossingId] == cell }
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
        val totalIncoming = routingResult.imported.values.sum() - actualLakeSpillImports.values.sum() + routingResult.localRunoff.sum() + routedLakeNodeInput
        val totalOut = routingResult.terminals.filter { it !in spillwayLakeTerminalCells && it !in cascadeLakeInflowCells }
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
                terminal(cell) != routingResult.expectedTerminalByChild[cell]
            }
            mismatch?.let { cell ->
                val expectedTerminal = routingResult.expectedTerminalByChild[cell]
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
                        routingResult.expectedTerminalByAnchor[parentToChild[item.cell]] == expectedTerminal
                }.map { it.cell }.toSet()
                val parentRoutes = expectedParents.sorted().joinToString(";") { parent ->
                    val anchor = parentToChild[parent]
                    "$parent@$anchor=>${routingResult.expectedTerminalByAnchor[anchor]}/actual:${terminal(anchor)}"
                }
                val observedPath = trace(cell).joinToString(";") { child ->
                    val next = drainage.downstream[child]
                    "$child>${if (next < 0) "TERM" else next}${if (routingResult.mandatoryDownstream[child] == next) "!" else ""}"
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
                    if (routingResult.expectedTerminalByChild[at] != routingResult.expectedTerminalByChild[to]) {
                        incompatible = "$at->$to"; break
                    }
                    at = to
                }
                "Destination mismatch child=$cell expectedTerminal=$expectedTerminal actualTerminal=$actualTerminal " +
                    "localRunoff=${routingResult.localRunoff.getOrElse(cell) { Double.NaN }} importedFlow=${routingResult.imported[cell] ?: 0.0} " +
                    "zoneAnchor=${routingResult.zoneAnchorByChild.getOrElse(cell) { -1 }} physicalSources=${
                        routingResult.physicalSourceParentsByChild.getOrElse(
                            cell
                        ) { emptySet() }.sorted()
                    } " +
                    "expectedParentSources=${expectedParents.sorted()} actualParentSources=${actualParents.sorted()} " +
                    "sourceRoutes=[$parentRoutes] actualPath=[$observedPath] " +
                "childParents=${parentToChild.indices.filter { parentToChild[it] == cell }.take(12).map { parent ->
                    "$parent(land=${world.fields.landMask[parent / size][parent % size]},lake=${graph.floodedLakeByCell[parent]},receiver=${receiver[parent]})"
                }} lakeTerminal=${lakeIdByTerminalChild[cell]} zoneAnchor=${routingResult.zoneAnchorByChild[cell]} " +
                "portsAtChild=${spatialPorts.filter { routingResult.portChildByTransferId[it.parentTransferId] == cell }.map { port -> "${port.crossingId}:${if (port.sourceRegion == bounds.id) "OUT" else "IN"}:${port.parentFromCell}->${port.parentToCell}" }} " +
                "incomingAtChild=${incomingTransfers.filter { routingResult.portChildByTransferId[it.id] == cell }.map { "${it.id}:${it.fromCell}->${it.toCell}" }} " +
                "outgoingAtChild=${outgoingTransfers.filter { routingResult.portChildByTransferId[it.id] == cell }.map { "${it.id}:${it.fromCell}->${it.toCell}" }} terminal=${cell in routingResult.terminals} " +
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
        val connectorElevationValid = routingResult.typedAdaptiveConnectorRoutes.all { route ->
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
                        "cell:${routingResult.crossingChild.getValue(port.crossingId)}", portNode,
                        RegionalLakeEdgeKind.PHYSICAL_PORT, volume))
                }
                if (port.destinationRegion == bounds.id) {
                    val volume = importedByPort[port.crossingId] ?: port.annualVolumeM3PerYear
                    if (volume > 1e-9) {
                        val entry = routingResult.adaptiveRoutingEntryByPort[port.crossingId]
                            ?: routingResult.portChildByTransferId[port.parentTransferId]
                            ?: routingResult.crossingChild.getValue(port.crossingId)
                        val destinationNode = "cell:$entry"
                        add(RegionalLakeGraphEdge("physical-port-in:${port.crossingId}", portNode, destinationNode,
                            RegionalLakeEdgeKind.PHYSICAL_PORT, volume))
                    }
                }
            }
        }
        val validationStarted = metrics?.let { System.nanoTime() }
        val regionalLakeGraph = RegionalLakeGraphAssembly().assemble(drainage, lakeIdByTerminalChild, lakeInflowByTerminalCell,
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
            "Regional residual=$residual m³/year (landRunoff=${routingResult.localRunoff.sum()},externalImports=${routingResult.imported.values.sum() - actualLakeSpillImports.values.sum()},lakeNet=$lakeNetPhysicalInput,lakeAccountingIn=$lakeAccountingIn,lakeAccountingOut=$lakeAccountingOut,terminalOut=$totalOut,lakeTerminalAccumulation=${spillwayLakeTerminalCells.sumOf { drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } }},internalSpillwayFlow=${actualLakeSpillImports.values.sum()})",
            "Physical source budget discrepancy=$sourceDiscrepancy m³/year"
        )
            .joinToString("; ")
        validationStarted?.let { metrics?.record("runtime_validation", System.nanoTime() - it) }
        val regionalPhysicalPorts = (outgoingTransfers.map { it to "OUT" } + incomingTransfers.map { it to "IN" })
            .map { (transfer, direction) ->
                val port = routingResult.portChildByTransferId.getValue(transfer.id)
                val crossing = boundary.endpointCrossing(transfer, direction == "OUT")
                val physicalPort = RegionalPhysicalBoundaryPort(
                    transfer.id, crossing.crossingX_M, crossing.crossingY_M, direction,
                    transfer.annualVolumeM3, transfer.fromCell, transfer.toCell, port,
                    if (direction == "OUT") port else routingResult.expectedTerminalByChild[port], transfer.intermediateRegions,
                    if (direction == "OUT") 0 else transfer.crossings.lastIndex.coerceAtLeast(0),
                    "${transfer.id}#crossing:${if (direction == "OUT") 0 else transfer.crossings.lastIndex.coerceAtLeast(0)}"
                )
                physicalPort.copy(
                    routingEntryChildCell = routingResult.adaptiveRoutingEntryByPort[physicalPort.crossingId]
                        ?: physicalPort.adjacentChildCell,
                    adaptiveConnectorPath = routingResult.adaptiveConnectorPathByPort[physicalPort.crossingId].orEmpty()
                )
            } + regionalTransitPorts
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
