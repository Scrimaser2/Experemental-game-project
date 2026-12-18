package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.PhysicalCellInventory
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeCascadeTransfer
import com.dungeonMaster.geography.RegionalLakeSpillwayImport
import com.dungeonMaster.geography.RegionalPartitionResult
import com.dungeonMaster.generation.GeneratedWorld

/**
 * Per-transfer lake graph scope.
 *
 * Discovers which logical lakes touch the transfer, which regions own their physical fragments,
 * which spillway path is reachable, and which regions are required to measure the closure
 * independently. The discovery order (`minOrNull`, sorted sets) is part of the deterministic
 * contract.
 */
internal class ReplayLakeGraphScope(
    private val graph: EffectiveHydrologyGraphV1,
    private val partition: RegionalPartitionResult,
    private val inventory: List<PhysicalCellInventory>,
    private val world: GeneratedWorld,
    val originalRegions: Set<RegionId>,
    private val lakeDestinationByParentCell: List<String?>,
    private val seed: Long,
    private val transferId: String
) {
    val lakeIdsTouchingTransfer: Set<String> = selectLakeIdsTouchingTransfer()
    val parentSpacing: Double = 350_000.0 / (world.size - 1)
    val physicalLakeInventoryById: Map<String, List<PhysicalCellInventory>> = inventory.asSequence()
        .filter { it.lakeId != null && it.floodedFraction > 0.0 && it.physicalAreaM2 > 0.0 }
        .groupBy { it.lakeId!! }
    val lakeFragmentRegionsById: MutableMap<String, Set<RegionId>> =
        lakeIdsTouchingTransfer.associateWith(::physicalFragmentRegions).toMutableMap()
    var lakeNeighborhoodRegions: Set<RegionId> = lakeFragmentRegionsById.values.flatten().toSet()
    val outletRegions = linkedSetOf<RegionId>()
    val visitedLakeIds = linkedSetOf<String>()
    val spillwayPathLakeIds: MutableSet<String>
    val spillwayReconstructionRows = mutableListOf<String>()
    val reconstructedLakeOutflows: List<Any>
    val measuredSpillwayImports: List<RegionalLakeSpillwayImport>
    val measuredLakeCascades: List<RegionalLakeCascadeTransfer>
    val spillwayImportsByRegion: Map<RegionId, List<RegionalLakeSpillwayImport>>
    val lakePathRegions: Set<RegionId>
    val lakeCatchmentSourceCells: Set<Int>
    val lakeCatchmentRegions: MutableSet<RegionId>
    val lakeIncomingPathRegions: Set<RegionId>
    val independentLakeRequiredRegions: Set<RegionId>
    val supportRegions: Set<RegionId>
    val normalOrder: List<RegionId>
    val reverseOrder: List<RegionId>
    val randomizedOrder: List<RegionId>

    init {
        collectUpstreamClosure()
        spillwayPathLakeIds = visitedLakeIds.toMutableSet()
        collectDownstreamSpillwayPath()
        // Upstream lakes discovered through cascades are part of the same measurement
        // closure, including their physical fragments. Their fragment-owner regions must
        // be generated before the balance code can call the closure complete.
        visitedLakeIds.filterNot { it in lakeFragmentRegionsById }.forEach { lakeId ->
            lakeFragmentRegionsById[lakeId] = physicalFragmentRegions(lakeId)
        }
        lakeNeighborhoodRegions = lakeFragmentRegionsById.values.flatten().toSet()
        reconstructedLakeOutflows = spillwayPathLakeIds.sorted().mapNotNull(::reconstructLakeOutflow)
        measuredSpillwayImports = reconstructedLakeOutflows.filterIsInstance<RegionalLakeSpillwayImport>()
        measuredLakeCascades = reconstructedLakeOutflows.filterIsInstance<RegionalLakeCascadeTransfer>()
        spillwayImportsByRegion = measuredSpillwayImports.groupBy { partition.ownership.owner(it.outletParentCell) }
        // The independent balance scope also includes downstream lakes reached from an
        // observed lake. Register their physical fragments explicitly; route traces alone
        // do not prove that the downstream lake's physical owner regions were generated.
        spillwayPathLakeIds.sorted().forEach { lakeId ->
            lakeFragmentRegionsById.putIfAbsent(lakeId, physicalFragmentRegions(lakeId))
        }
        lakeNeighborhoodRegions = lakeFragmentRegionsById.values.flatten().toSet()
        lakePathRegions = collectLakePathRegions()
        lakeCatchmentSourceCells = collectLakeCatchmentSourceCells()
        lakeCatchmentRegions = lakeCatchmentSourceCells.mapTo(linkedSetOf(), partition.ownership::owner)
        lakeIncomingPathRegions = collectLakeIncomingPathRegions()
        independentLakeRequiredRegions = (spillwayPathLakeIds + lakeIdsTouchingTransfer)
            .flatMapTo(linkedSetOf(), ::independentlyRequiredLakeRegions)
        supportRegions = originalRegions + lakeNeighborhoodRegions + outletRegions + lakePathRegions +
            lakeCatchmentRegions + lakeIncomingPathRegions + independentLakeRequiredRegions
        normalOrder = supportRegions.sorted()
        reverseOrder = normalOrder.reversed()
        randomizedOrder = normalOrder.sortedBy { (it.x.toLong() * 73856093L) xor (it.y.toLong() * 19349663L) }
    }

    private fun selectLakeIdsTouchingTransfer(): Set<String> = (
        partition.lakeRegionResidualsM3.keys.filter { it.second in originalRegions }.map { it.first } +
            inventory.filter { it.lakeId != null && partition.ownership.owner(it.cell) in originalRegions }
                .mapNotNull { it.lakeId } +
            lakeDestinationByParentCell.indices.asSequence()
                .filter { partition.ownership.owner(it) in originalRegions }
                .mapNotNull { lakeDestinationByParentCell[it] }.toList()
        ).toSortedSet()

    private fun physicalFragmentRegions(lakeId: String): Set<RegionId> = partition.ownership.bounds
        .filter { regionBounds ->
            physicalLakeInventoryById[lakeId].orEmpty().any { item ->
                val x = item.cell % world.size
                val y = item.cell / world.size
                val halfSide = kotlin.math.sqrt(item.physicalAreaM2) / 2.0
                val centerX = x * parentSpacing
                val centerY = y * parentSpacing
                centerX + halfSide > regionBounds.minX && centerX - halfSide < regionBounds.maxX &&
                    centerY + halfSide > regionBounds.minY && centerY - halfSide < regionBounds.maxY
            }
        }.mapTo(linkedSetOf()) { it.id }

    private fun collectUpstreamClosure() {
        val pendingLakeIds = lakeIdsTouchingTransfer.toMutableSet()
        while (pendingLakeIds.isNotEmpty()) {
            val lakeId = pendingLakeIds.minOrNull()!!
            pendingLakeIds.remove(lakeId)
            if (!visitedLakeIds.add(lakeId)) continue
            graph.edges.filter { it.to == "lake-node:$lakeId" }.forEach { edge ->
                if (edge.from.startsWith("lake-node:")) {
                    pendingLakeIds += edge.from.removePrefix("lake-node:")
                }
            }
            graph.edges.filter { it.from == "lake-node:$lakeId" }.forEach { edge ->
                enqueueOutletNeighbors(edge, pendingLakeIds)
            }
        }
    }

    private fun enqueueOutletNeighbors(edge: com.dungeonMaster.geography.EffectiveFlowEdge, pendingLakeIds: MutableSet<String>) {
        when {
            edge.to.startsWith("lake-node:") -> pendingLakeIds += edge.to.removePrefix("lake-node:")
            edge.to.startsWith("cell:") || edge.to.startsWith("ocean:") || edge.to.startsWith("boundary:") ->
                edge.to.substringAfter(':').toIntOrNull()?.let { cell ->
                    if (cell in partition.ownership.byCell.indices) outletRegions += partition.ownership.owner(cell)
                }
        }
    }

    private fun collectDownstreamSpillwayPath() {
        val pendingDownstreamLakeIds = visitedLakeIds.toMutableSet()
        while (pendingDownstreamLakeIds.isNotEmpty()) {
            val lakeId = pendingDownstreamLakeIds.minOrNull()!!
            pendingDownstreamLakeIds.remove(lakeId)
            graph.edges.asSequence()
                .filter { it.from == "lake-node:$lakeId" && it.to.startsWith("lake-node:") }
                .map { it.to.removePrefix("lake-node:") }
                .forEach { downstream ->
                    if (spillwayPathLakeIds.add(downstream)) pendingDownstreamLakeIds += downstream
                }
        }
    }

    private fun reconstructLakeOutflow(lakeId: String): Any? {
        val overflow = graph.edges.singleOrNull { it.from == "lake-node:$lakeId" && it.type == "LAKE_OVERFLOW" }
            ?: return null
        val lakeNode = "lake-node:$lakeId"
        // This is an authoritative graph sum, not a regional routing measurement.
        val authoritativeInflow = graph.edges.filter { it.to == lakeNode }.sumOf { it.annualVolumeM3 }
        val lakePrecipitation = graph.sources.filter { it.nodeId == lakeNode }.sumOf { it.annualVolumeM3 }
        val lakeLosses = graph.losses.filter { it.nodeId == lakeNode }.sumOf { it.annualVolumeM3 }
        val reconstructed = authoritativeInflow + lakePrecipitation - lakeLosses
        val residual = reconstructed - overflow.annualVolumeM3
        val outletCell = overflow.to.takeIf {
            it.startsWith("cell:") || it.startsWith("ocean:") || it.startsWith("boundary:")
        }?.substringAfter(':')?.toIntOrNull()
        val owner = outletCell?.takeIf { it in partition.ownership.byCell.indices }
            ?.let(partition.ownership::owner)?.toString() ?: "LOGICAL_LAKE_NODE"
        val status = reconstructionStatus(reconstructed, residual, overflow.to, outletCell)
        spillwayReconstructionRows += listOf(
            seed, transferId, lakeId, overflow.id, overflow.to,
            outletCell ?: "", owner,
            authoritativeInflow, lakePrecipitation, lakeLosses, reconstructed, overflow.annualVolumeM3,
            residual, status
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (reconstructed < 0.0 || kotlin.math.abs(residual) > 1.0) return null
        return when {
            overflow.to.startsWith("lake-node:") -> RegionalLakeCascadeTransfer(
                overflow.id, lakeId, overflow.to.removePrefix("lake-node:"), reconstructed,
                overflow.parentRasterPath.firstOrNull(), overflow.parentRasterPath.getOrNull(1),
                overflow.parentRasterPath
            )
            outletCell != null && outletCell in partition.ownership.byCell.indices -> {
                outletRegions += partition.ownership.owner(outletCell)
                RegionalLakeSpillwayImport(lakeId, overflow.id, outletCell, overflow.to, reconstructed)
            }
            else -> null
        }
    }

    private fun reconstructionStatus(reconstructed: Double, residual: Double, to: String, outletCell: Int?): String = when {
        reconstructed < 0.0 || kotlin.math.abs(residual) > 1.0 -> "FAIL_AUTHORITATIVE_GRAPH_BALANCE"
        to.startsWith("lake-node:") -> "AUTHORITATIVE_CASCADE_CONSISTENCY_UNQUALIFIED"
        outletCell != null && outletCell in partition.ownership.byCell.indices ->
            "AUTHORITATIVE_SPATIAL_OUTLET_CONSISTENCY_UNQUALIFIED"
        else -> "UNSUPPORTED_OUTLET_NODE_UNQUALIFIED"
    }

    private fun collectLakePathRegions(): Set<RegionId> = graph.edges.asSequence()
        .filter { it.from.startsWith("lake-node:") && it.from.removePrefix("lake-node:") in spillwayPathLakeIds }
        .flatMap { it.parentRasterPath.asSequence() }
        .filter { it in partition.ownership.byCell.indices }
        .map(partition.ownership::owner)
        .toSet()

    private fun collectLakeCatchmentSourceCells(): Set<Int> = graph.sources.asSequence().filter { source ->
        source.physicalCellId?.let { cell ->
            cell in lakeDestinationByParentCell.indices && lakeDestinationByParentCell[cell] in spillwayPathLakeIds &&
                graph.floodedLakeByCell[cell] == null
        } == true
    }.mapNotNull { it.physicalCellId }.toSet()

    private fun collectLakeIncomingPathRegions(): Set<RegionId> = graph.edges.asSequence()
        .filter { it.to.startsWith("lake-node:") && it.to.removePrefix("lake-node:") in spillwayPathLakeIds }
        .flatMap { (it.parentRasterPath + listOfNotNull(it.parentCell)).asSequence() }
        .filter { it in partition.ownership.byCell.indices }
        .map(partition.ownership::owner)
        .toSet()

    private fun independentlyRequiredLakeRegions(lakeId: String): Set<RegionId> {
        val nodeId = "lake-node:$lakeId"
        val sourceRegions = graph.sources.asSequence().filter { source ->
            source.annualVolumeM3 > 0.0 && source.nodeId.startsWith("cell:") &&
                source.physicalCellId?.let { cell ->
                    cell in lakeDestinationByParentCell.indices && lakeDestinationByParentCell[cell] == lakeId &&
                        graph.floodedLakeByCell[cell] == null
                } == true
        }.mapNotNull { it.physicalCellId }.map(partition.ownership::owner).toSet()
        val routeRegions = graph.edges.asSequence().filter { it.from == nodeId || it.to == nodeId }
            .flatMap { (it.parentRasterPath + listOfNotNull(it.parentCell)).asSequence() }
            .filter { it in partition.ownership.byCell.indices }
            .map(partition.ownership::owner).toSet()
        return sourceRegions + routeRegions + lakeFragmentRegionsById[lakeId].orEmpty()
    }
}
