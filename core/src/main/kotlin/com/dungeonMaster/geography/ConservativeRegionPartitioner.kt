package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.ConservativeHydrologyResultV1
import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.HydrologyConfig
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.abs
import java.util.Collections

/** Stable grid identity used by regional accounting and future L1 generation. */
data class RegionId(val x: Int, val y: Int) : Comparable<RegionId> {
    override fun compareTo(other: RegionId): Int = compareValuesBy(this, other, RegionId::y, RegionId::x)
    override fun toString(): String = "$x,$y"
}

/** Parent raster ownership is half-open except for the closed world edge. */
data class OwnedRegionBounds(val id: RegionId, val minX: Double, val minY: Double, val maxX: Double, val maxY: Double)

data class PhysicalCellInventory(
    val cell: Int,
    val precipitationM3PerYear: Double,
    val lossesM3PerYear: Double,
    val lakeId: String? = null,
    val lakePrecipitationM3PerYear: Double = 0.0,
    val lakeLossesM3PerYear: Double = 0.0,
    val physicalAreaM2: Double = 0.0,
    val dryFraction: Double = 1.0,
    val floodedFraction: Double = 0.0,
    val dryEvaporationM3PerYear: Double = 0.0,
    val dryInfiltrationM3PerYear: Double = 0.0,
    val lakeEvaporationM3PerYear: Double = 0.0,
    val lakeInfiltrationM3PerYear: Double = 0.0,
    val lakeVolumeM3: Double = 0.0,
    val expectedPrecipitationM3PerYear: Double = precipitationM3PerYear
)

data class RegionOwnership(val rasterSize: Int, val byCell: List<RegionId>, val bounds: List<OwnedRegionBounds>) {
    fun owner(cell: Int): RegionId = byCell[cell]
}

/** One physical directed raster boundary. The ID names the canonical raster edge. */
data class PhysicalBoundaryCrossing(
    val crossingX_M: Double,
    val crossingY_M: Double,
    val fromRegion: RegionId,
    val toRegion: RegionId
)

data class PhysicalBoundaryTransfer(
    val id: String, val fromCell: Int, val toCell: Int,
    val fromRegion: RegionId, val toRegion: RegionId, val annualVolumeM3: Double,
    val crossingX_M: Double, val crossingY_M: Double,
    /** Regions traversed geometrically between endpoint ownership regions. */
    val intermediateRegions: List<RegionId> = emptyList(),
    val crossings: List<PhysicalBoundaryCrossing> = emptyList()
)

/** Accounting bridge across regions occupied by one global lake; never a river or routing port. */
data class LakeAccountingTransfer(
    val id: String, val lakeId: String, val fromRegion: RegionId,
    val toRegion: RegionId, val annualVolumeM3: Double
)

data class RegionalWaterLedger(
    val region: RegionId, val localPrecipitationM3: Double, val boundaryInflowM3: Double,
    val lakeAccountingInM3: Double, val localLossesM3: Double, val boundaryOutflowM3: Double,
    val lakeAccountingOutM3: Double, val terminalDischargeM3: Double, val residualM3: Double
)

data class RegionalCellPhysicalTerms(
    val parentCell: Int,
    val precipitationM3PerYear: Double,
    val lossesM3PerYear: Double,
    val netRunoffM3PerYear: Double,
    val floodedFraction: Double,
    val lakeId: String?,
    val landPrecipitationM3PerYear: Double = precipitationM3PerYear,
    val landLossesM3PerYear: Double = lossesM3PerYear,
    val lakePrecipitationM3PerYear: Double = 0.0,
    val lakeLossesM3PerYear: Double = 0.0
)

/** Physical terms split by ownership so lake water is never silently folded into land runoff. */
data class SplitPhysicalWaterTerms(
    val landPrecipitationM3PerYear: Double,
    val landLossesM3PerYear: Double,
    val lakePrecipitationM3PerYear: Double,
    val lakeLossesM3PerYear: Double
) {
    val landNetRunoffM3PerYear: Double get() = landPrecipitationM3PerYear - landLossesM3PerYear
    val lakeNetContributionM3PerYear: Double get() = lakePrecipitationM3PerYear - lakeLossesM3PerYear
    val netPhysicalContributionM3PerYear: Double get() = landNetRunoffM3PerYear + lakeNetContributionM3PerYear
}

object PhysicalWaterTermSplitter {
    fun split(item: PhysicalCellInventory): SplitPhysicalWaterTerms {
        require(item.precipitationM3PerYear.isFinite() && item.precipitationM3PerYear >= 0.0)
        require(item.lossesM3PerYear.isFinite() && item.lossesM3PerYear >= 0.0)
        require(item.lakePrecipitationM3PerYear.isFinite() && item.lakePrecipitationM3PerYear >= 0.0)
        require(item.lakeLossesM3PerYear.isFinite() && item.lakeLossesM3PerYear >= 0.0)
        require(item.lakePrecipitationM3PerYear <= item.precipitationM3PerYear + 1e-8)
        require(item.lakeLossesM3PerYear <= item.lossesM3PerYear + 1e-8)
        return SplitPhysicalWaterTerms(
            (item.precipitationM3PerYear - item.lakePrecipitationM3PerYear).coerceAtLeast(0.0),
            (item.lossesM3PerYear - item.lakeLossesM3PerYear).coerceAtLeast(0.0),
            item.lakePrecipitationM3PerYear,
            item.lakeLossesM3PerYear
        )
    }

    /** Allocates each of the four physical terms independently; the final child receives only
     * floating point remainder so each reconstructed total equals its authoritative source. */
    fun allocate(terms: SplitPhysicalWaterTerms, weights: List<Pair<Int, Double>>): Map<Int, SplitPhysicalWaterTerms> {
        require(weights.isNotEmpty() && weights.map { it.first }.distinct().size == weights.size)
        require(weights.all { it.second.isFinite() && it.second >= 0.0 })
        require(kotlin.math.abs(weights.sumOf { it.second } - 1.0) <= 1e-9)
        val ordered = weights.sortedBy { it.first }
        val totals = doubleArrayOf(terms.landPrecipitationM3PerYear, terms.landLossesM3PerYear,
            terms.lakePrecipitationM3PerYear, terms.lakeLossesM3PerYear)
        val allocated = Array(ordered.size) { DoubleArray(4) }
        for (termIndex in totals.indices) {
            var assigned = 0.0
            for (i in ordered.indices) {
                val amount = if (i == ordered.lastIndex) totals[termIndex] - assigned else totals[termIndex] * ordered[i].second
                allocated[i][termIndex] = amount
                assigned += amount
            }
        }
        return ordered.indices.associate { i ->
            ordered[i].first to SplitPhysicalWaterTerms(allocated[i][0], allocated[i][1], allocated[i][2], allocated[i][3])
        }
    }
}

/** Maps a parent route to its first authoritative flooded lake cell, without inferring a new outlet. */
object ParentRouteLakeDestinationResolver {
    fun resolve(startCell: Int, downstream: IntArray, floodedLakeByCell: Map<Int, String>): String? {
        return resolveAll(downstream, floodedLakeByCell)[startCell]
    }

    fun resolveAll(downstream: IntArray, floodedLakeByCell: Map<Int, String>): List<String?> {
        val destinations = arrayOfNulls<String>(downstream.size)
        val resolved = BooleanArray(downstream.size)
        for (start in downstream.indices) {
            if (resolved[start]) continue
            val path = mutableListOf<Int>()
            val visited = HashSet<Int>()
            var cell = start
            var destination: String? = null
            while (cell in downstream.indices) {
                val flooded = floodedLakeByCell[cell]
                if (flooded != null) { destination = flooded.removePrefix("lake-node:"); break }
                if (resolved[cell]) { destination = destinations[cell]; break }
                if (!visited.add(cell)) break
                path += cell
                cell = downstream[cell]
            }
            path.forEach { destinations[it] = destination; resolved[it] = true }
        }
        return destinations.toList()
    }
}

/** Immutable regional view of one authoritative logical lake. Fragments never own a water level. */
data class RegionalLakeContract(
    val lakeId: String,
    val authoritativeSurfaceElevationM: Double,
    val parentCellFloodedFractions: Map<Int, Double>,
    val physicalParentCells: Set<Int>,
    /** Parent cells in the basin's accounting ownership, including dry catchment cells. */
    val accountingParentCells: Set<Int>,
    /** Locally owned parent routes whose first physical lake destination is this logical lake. */
    val parentCellsRoutingToLake: Set<Int>,
    val parentCellOwnership: Map<Int, RegionId>,
    val lakePrecipitationM3PerYear: Double,
    val lakeLossesM3PerYear: Double,
    val accountingResidualM3PerYear: Double,
    val importedLakeInflows: List<LakeAccountingTransfer>,
    val lakeAccountingTransfers: List<LakeAccountingTransfer>,
    val physicalInflowCrossings: List<PhysicalBoundaryTransfer>,
    val physicalOutflowCrossings: List<PhysicalBoundaryTransfer>,
    val incomingLakeEdges: List<EffectiveFlowEdge>,
    val outgoingLakeEdges: List<EffectiveFlowEdge>,
    val spillwayParentCells: Pair<Int, Int>?,
    val spillwayDestinationParentCell: Int?,
    val terminal: Boolean,
    val upstreamLakeIds: Set<String>,
    val downstreamLakeIds: Set<String>
) {
    init {
        require(lakeId.isNotBlank())
        require(authoritativeSurfaceElevationM.isFinite())
        require(parentCellFloodedFractions.values.all { it.isFinite() && it in 0.0..1.0 })
        require(lakePrecipitationM3PerYear.isFinite() && lakePrecipitationM3PerYear >= 0.0)
        require(lakeLossesM3PerYear.isFinite() && lakeLossesM3PerYear >= 0.0)
        require(accountingResidualM3PerYear.isFinite())
        require(physicalParentCells.containsAll(parentCellFloodedFractions.keys))
        require(parentCellsRoutingToLake.all { it >= 0 })
        require(parentCellOwnership.keys == physicalParentCells)
        require(incomingLakeEdges.all { it.to == "lake-node:$lakeId" })
        require(outgoingLakeEdges.all { it.from == "lake-node:$lakeId" })
        require(importedLakeInflows.all { it.lakeId == lakeId })
        require(lakeAccountingTransfers.all { it.lakeId == lakeId })
        require(lakeAccountingTransfers.map { it.id }.distinct().size == lakeAccountingTransfers.size) {
            "Duplicate lake accounting transfer IDs for $lakeId"
        }
        require(physicalInflowCrossings.map { it.id }.distinct().size == physicalInflowCrossings.size) {
            "Duplicate physical lake inflow crossing IDs for $lakeId"
        }
        require(physicalOutflowCrossings.map { it.id }.distinct().size == physicalOutflowCrossings.size) {
            "Duplicate physical lake outflow crossing IDs for $lakeId"
        }
        val accountingIds = lakeAccountingTransfers.mapTo(hashSetOf()) { it.id }
        require((physicalInflowCrossings.asSequence() + physicalOutflowCrossings.asSequence())
            .none { it.id in accountingIds }) {
            "A lake transfer cannot be both a physical crossing and an accounting transfer for $lakeId"
        }
        require(physicalInflowCrossings.all { it.toCell in physicalParentCells })
        require(physicalOutflowCrossings.all { it.fromCell in physicalParentCells })
    }
}

data class RegionalLakeFragmentValidation(val valid: Boolean, val issues: List<String>)

/** Reconciles regional views of the same logical lake without summing its repeated global graph edges. */
object RegionalLakeFragmentValidator {
    fun validate(fragments: List<RegionalLakeContract>, elevationToleranceM: Double = 1e-9): RegionalLakeFragmentValidation {
        require(elevationToleranceM >= 0.0 && elevationToleranceM.isFinite())
        val issues = mutableListOf<String>()
        fragments.groupBy { it.lakeId }.toSortedMap().forEach { (lakeId, rows) ->
            val reference = rows.first()
            rows.drop(1).forEach { row ->
                if (kotlin.math.abs(row.authoritativeSurfaceElevationM - reference.authoritativeSurfaceElevationM) > elevationToleranceM)
                    issues += "INCONSISTENT_LAKE_SURFACE:$lakeId:${reference.authoritativeSurfaceElevationM}:${row.authoritativeSurfaceElevationM}"
                if (row.spillwayParentCells != reference.spillwayParentCells ||
                    row.spillwayDestinationParentCell != reference.spillwayDestinationParentCell)
                    issues += "INCONSISTENT_AUTHORITATIVE_SPILLWAY:$lakeId"
                if (row.terminal != reference.terminal) issues += "INCONSISTENT_TERMINAL_STATE:$lakeId"
            }
            rows.flatMap { row -> row.physicalParentCells.map { it to row } }.groupBy { it.first }
                .filterValues { it.size > 1 }.forEach { (cell, _) -> issues += "DUPLICATED_LAKE_PHYSICAL_OWNERSHIP:$lakeId:$cell" }
            rows.flatMap { it.parentCellFloodedFractions.keys }.groupingBy { it }.eachCount()
                .filterValues { it > 1 }.forEach { (cell, count) -> issues += "DUPLICATED_FLOODED_FRACTION:$lakeId:$cell:$count" }
            rows.flatMap { it.parentCellsRoutingToLake }.groupingBy { it }.eachCount()
                .filterValues { it > 1 }.forEach { (cell, count) -> issues += "DUPLICATED_LAKE_ROUTE_SOURCE:$lakeId:$cell:$count" }
        }
        return RegionalLakeFragmentValidation(issues.isEmpty(), issues)
    }
}

data class RegionalHydrologyContract(
    val region: RegionId,
    val physicalBoundaryConstraints: List<PhysicalBoundaryTransfer>,
    val mandatoryRiverConnections: List<PhysicalBoundaryTransfer>,
    val localPhysicalSourceBudgetM3: Double,
    val lakeMembership: Set<String>,
    val authoritativeLakeSurfaceElevationM: Map<String, Double>,
    val accountingOnlyTransfers: List<LakeAccountingTransfer>,
    val seed: Long = 0L,
    val generatorVersion: String = "",
    val authoritativeGraphIdentity: String = "",
    val parentCellIds: List<Int> = emptyList(),
    val parentOwnership: Map<Int, RegionId> = emptyMap(),
    val originalParentElevationsM: Map<Int, Double> = emptyMap(),
    val conditionedParentElevationsM: Map<Int, Double> = emptyMap(),
    val internalEffectiveDrainageTopology: Map<Int, Int> = emptyMap(),
    val parentDrainageDestinations: Map<Int, Int> = emptyMap(),
    val physicalTermsByParentCell: List<RegionalCellPhysicalTerms> = emptyList(),
    val spillwayGeometry: Map<String, Pair<Int, Int>> = emptyMap(),
    val localNetRunoffBudgetM3PerYear: Double = 0.0,
    /** Regional physical fragments referencing global logical lake contracts. */
    val regionalLakes: Map<String, RegionalLakeContract> = emptyMap(),
    /** First authoritative logical lake reached by each owned parent route, when any. */
    val authoritativeLakeDestinationByParentCell: Map<Int, String> = emptyMap(),
    /** Fractional coverage on the unchanged local 250 m L1 grid, keyed by global lake ID. */
    val refinedLakeFootprints: Map<String, RegionalLakeFootprintFragment> = emptyMap()
)

data class RegionalPartitionResult(
    val seed: Long,
    val ownership: RegionOwnership,
    val physicalTransfers: List<PhysicalBoundaryTransfer>,
    val lakeTransfers: List<LakeAccountingTransfer>,
    val ledgers: List<RegionalWaterLedger>,
    val lakeRegionResidualsM3: Map<Pair<String, RegionId>, Double>,
    val partitionMillis: Double,
    val canonicalHash: String,
    val mandatoryRiverTransferIds: Set<String> = emptySet()
) {
    fun contract(
        region: RegionId,
        graph: EffectiveHydrologyGraphV1,
        originalParentElevationM: DoubleArray = doubleArrayOf(),
        conditionedParentElevationM: DoubleArray = graph.conditionedElevationByCell.toDoubleArray(),
        physicalInventory: List<PhysicalCellInventory> = emptyList(),
        riverThresholdM3PerYear: Double = 18_000_000.0
    ): RegionalHydrologyContract = RegionalPartitionContractMaterializer.materialize(
        this, region, graph, originalParentElevationM, conditionedParentElevationM,
        physicalInventory, riverThresholdM3PerYear
    )
}

/** Partitions one already-resolved conservative graph; it never invokes a global hydrology solver. */
object ConservativeRegionPartitioner {
    internal fun physicalInventory(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1, config: HydrologyConfig): List<PhysicalCellInventory> {
        return ConservativePhysicalInventoryBuilder.build(world, resolved, config)
    }

    /** Rechecks each transfer against independently reconstructed cell ownership and raster adjacency. */
    fun validatePhysicalTransfers(ownership: RegionOwnership, transfers: List<PhysicalBoundaryTransfer>): GraphValidation {
        val issues = mutableListOf<GraphIssue>()
        issues += duplicateTransferIssues(transfers)
        transfers.forEach { transfer -> issues += transferIssues(transfer, ownership) }
        return GraphValidation(issues.isEmpty(), issues)
    }

    private fun duplicateTransferIssues(transfers: List<PhysicalBoundaryTransfer>): List<GraphIssue> =
        transfers.groupBy { it.id }.filterValues { it.size != 1 }.map { (id, values) ->
            GraphIssue("DUPLICATE_PHYSICAL_TRANSFER", id, "occurrences=${values.size}")
        }

    private fun transferIssues(transfer: PhysicalBoundaryTransfer, ownership: RegionOwnership): List<GraphIssue> {
        val issues = mutableListOf<GraphIssue>()
        val fromValid = transfer.fromCell in ownership.byCell.indices && ownership.owner(transfer.fromCell) == transfer.fromRegion
        val toValid = transfer.toCell in ownership.byCell.indices && ownership.owner(transfer.toCell) == transfer.toRegion
        if (!fromValid || !toValid) issues += GraphIssue("TRANSFER_OWNERSHIP", transfer.id, "declared ${transfer.fromRegion}->${transfer.toRegion}")
        if (transfer.fromRegion == transfer.toRegion) issues += GraphIssue("TRANSFER_NOT_CROSSING", transfer.id, transfer.fromRegion.toString())
        if (transfer.id != "raster:${transfer.fromCell}:${transfer.toCell}") issues += GraphIssue("TRANSFER_IDENTITY", transfer.id, "cells=${transfer.fromCell}->${transfer.toCell}")
        if (transfer.fromCell !in ownership.byCell.indices || transfer.toCell !in ownership.byCell.indices) {
            issues += GraphIssue("TRANSFER_CELL_RANGE", transfer.id, "cells=${transfer.fromCell}->${transfer.toCell}")
        } else {
            val size = ownership.rasterSize
            val dx = abs(transfer.fromCell % size - transfer.toCell % size)
            val dy = abs(transfer.fromCell / size - transfer.toCell / size)
            if (dx > 1 || dy > 1 || (dx == 0 && dy == 0)) issues += GraphIssue("TRANSFER_NON_ADJACENT", transfer.id, "cells=${transfer.fromCell}->${transfer.toCell}")
        }
        if (!transfer.annualVolumeM3.isFinite() || transfer.annualVolumeM3 <= 0.0) issues += GraphIssue("TRANSFER_VOLUME", transfer.id, "${transfer.annualVolumeM3}")
        return issues
    }

    /** Rebuilds crossings from spatial graph paths and compares each direction and volume independently. */
    fun validatePhysicalTransfers(
        graph: EffectiveHydrologyGraphV1, ownership: RegionOwnership, transfers: List<PhysicalBoundaryTransfer>
    ): GraphValidation {
        val issues = validatePhysicalTransfers(ownership, transfers).issues.toMutableList()
        val size = ownership.rasterSize
        val expected = mutableMapOf<Pair<Int, Int>, MutableList<Pair<String, Double>>>()
        graph.edges.filter { it.annualVolumeM3 > 0.0 }.forEach { edge ->
            require(edge.spatialStatus == "RECONSTRUCTED") { "Unsupported spatial path ${edge.id}: ${edge.spatialStatus}" }
            val ocean = edge.to.startsWith("ocean:"); val boundary = edge.to.startsWith("boundary:")
            var pathEdges = edge.parentRasterPath.zipWithNext()
            if (ocean && pathEdges.isNotEmpty()) pathEdges = pathEdges.dropLast(1)
            if (boundary) pathEdges = emptyList()
            pathEdges.forEach { (from, to) ->
                val dx = abs(from % size - to % size); val dy = abs(from / size - to / size)
                require(from != to && dx <= 1 && dy <= 1) { "Non-adjacent graph path ${edge.id}: $from->$to" }
                if (ownership.owner(from) != ownership.owner(to)) expected.getOrPut(from to to) { mutableListOf() }.add(edge.id to edge.annualVolumeM3)
            }
        }
        val expectedVolumes = expected.mapValues { (_, entries) -> entries.sortedBy { it.first }.sumOf { it.second } }
        val actualByCells = transfers.associateBy { it.fromCell to it.toCell }
        (expectedVolumes.keys - actualByCells.keys).forEach { (from, to) ->
            issues += GraphIssue("MISSING_PHYSICAL_TRANSFER", "raster:$from:$to", "graph contains a region crossing without a transfer")
        }
        (actualByCells.keys - expectedVolumes.keys).forEach { (from, to) ->
            issues += GraphIssue("UNSUPPORTED_PHYSICAL_TRANSFER", "raster:$from:$to", "transfer has no graph path contribution")
        }
        expectedVolumes.forEach { (cells, volume) ->
            val transfer = actualByCells[cells] ?: return@forEach
            val tolerance = max(1e-3, 1e-9 * max(abs(volume), abs(transfer.annualVolumeM3)))
            if (abs(volume - transfer.annualVolumeM3) > tolerance) issues += GraphIssue(
                "TRANSFER_VOLUME_MISMATCH", transfer.id, "independent graph=$volume transfer=${transfer.annualVolumeM3} tolerance=$tolerance"
            )
        }
        return GraphValidation(issues.isEmpty(), issues)
    }

    fun partition(
        graph: EffectiveHydrologyGraphV1,
        physicalInventory: List<PhysicalCellInventory>,
        regionSizeM: Double,
        worldExtentM: Double = 350_000.0,
        parentSpacingM: Double? = null,
        seed: Long = 0L,
        regionEnumeration: List<RegionId>? = null,
        mandatoryRiverCellEdges: Set<Pair<Int, Int>> = emptySet()
    ): RegionalPartitionResult {
        val started = System.nanoTime()
        require(regionSizeM > 0 && worldExtentM > 0)
        val size = graph.routingReceivers.takeIf { it.isNotEmpty() }?.let { kotlin.math.sqrt(it.size.toDouble()).toInt() }
            ?: inferRasterSize(graph)
        val spacing = parentSpacingM ?: worldExtentM / (size - 1)
        require(spacing > 0.0)
        val count = size * size
        RegionalPhysicalInventoryValidation.validate(graph, physicalInventory, count)
        val ownershipPlan = RegionalOwnershipPreparation.prepare(size, spacing, worldExtentM, regionSizeM, regionEnumeration)
        val regionIds = ownershipPlan.regionIds
        val ownership = ownershipPlan.ownership
        val inventoryTotals = aggregatePhysicalInventory(physicalInventory, regionIds, ownership)
        val precip = inventoryTotals.precipitation
        val losses = inventoryTotals.losses
        val lakeNet = inventoryTotals.lakeNet
        val graphMeasurements = RegionalGraphPathMeasurement.measure(
            graph, ownership, regionIds, lakeNet, size, count
        )
        val terminal = graphMeasurements.terminalDischargeM3ByRegion
        val transfers = RegionalPhysicalBoundaryTransferReconstruction.reconstruct(
            graph, ownership, graphMeasurements.contributions, size, spacing, regionSizeM, worldExtentM
        )
        val inFlow = regionIds.associateWith { 0.0 }.toMutableMap(); val outFlow = regionIds.associateWith { 0.0 }.toMutableMap()
        transfers.forEach { t ->
            outFlow[t.fromRegion] = outFlow.getValue(t.fromRegion) + t.annualVolumeM3
            inFlow[t.toRegion] = inFlow.getValue(t.toRegion) + t.annualVolumeM3
        }
        val lakeResiduals = graphMeasurements.lakeNetByRegion
            .toSortedMap(compareBy<Pair<String, RegionId>>({ it.first }, { it.second })).toMap()
        val lakeTransfers = RegionalLakeAccountingAllocation.allocate(lakeResiduals, regionIds)
        val lakeIn = regionIds.associateWith { 0.0 }.toMutableMap(); val lakeOut = regionIds.associateWith { 0.0 }.toMutableMap()
        lakeTransfers.forEach { lakeOut[it.fromRegion] = lakeOut.getValue(it.fromRegion) + it.annualVolumeM3; lakeIn[it.toRegion] = lakeIn.getValue(it.toRegion) + it.annualVolumeM3 }
        val ledgers = RegionalWaterLedgerAssembly.assemble(regionIds, precip, inFlow, lakeIn, losses, outFlow, lakeOut, terminal)
        val hash = RegionalPartitionIdentity.compute(
            ownership, physicalInventory, graph, transfers, lakeTransfers, lakeResiduals, ledgers,
            mandatoryRiverCellEdges
        )
        val riverTransferIds = transfers.filter { (it.fromCell to it.toCell) in mandatoryRiverCellEdges }.map { it.id }.toSet()
        val immutableOwnership = RegionOwnership(size, Collections.unmodifiableList(ArrayList(ownership.byCell)),
            Collections.unmodifiableList(ArrayList(ownership.bounds)))
        return RegionalPartitionResult(seed, immutableOwnership,
            Collections.unmodifiableList(ArrayList(transfers)),
            Collections.unmodifiableList(ArrayList(lakeTransfers.sortedBy { it.id })),
            Collections.unmodifiableList(ArrayList(ledgers.sortedBy { it.region })),
            Collections.unmodifiableMap(LinkedHashMap(lakeResiduals)), (System.nanoTime() - started) / 1e6, hash,
            Collections.unmodifiableSet(LinkedHashSet(riverTransferIds)))
    }

    private data class RegionalInventoryTotals(
        val precipitation: MutableMap<RegionId, Double>,
        val losses: MutableMap<RegionId, Double>,
        val lakeNet: MutableMap<Pair<String, RegionId>, Double>
    )

    private fun aggregatePhysicalInventory(
        physicalInventory: List<PhysicalCellInventory>,
        regionIds: List<RegionId>,
        ownership: RegionOwnership
    ): RegionalInventoryTotals {
        val precipitation = regionIds.associateWith { 0.0 }.toMutableMap()
        val losses = regionIds.associateWith { 0.0 }.toMutableMap()
        val lakeNet = mutableMapOf<Pair<String, RegionId>, Double>()
        physicalInventory.sortedBy { it.cell }.forEach { item ->
            val region = ownership.owner(item.cell)
            precipitation[region] = precipitation.getValue(region) + item.precipitationM3PerYear
            losses[region] = losses.getValue(region) + item.lossesM3PerYear
            item.lakeId?.let { lake ->
                lakeNet[lake to region] = (lakeNet[lake to region] ?: 0.0) +
                    item.lakePrecipitationM3PerYear - item.lakeLossesM3PerYear
            }
        }
        return RegionalInventoryTotals(precipitation, losses, lakeNet)
    }

    private fun inferRasterSize(graph: EffectiveHydrologyGraphV1): Int {
        val cells = (graph.edges.flatMap { it.parentRasterPath } + graph.sources.mapNotNull { it.physicalCellId }).maxOrNull() ?: 0
        return ceil(kotlin.math.sqrt((cells + 1).toDouble())).toInt()
    }

    internal data class BoundaryGeometry(
        val x: Double, val y: Double, val intermediateRegions: List<RegionId>,
        val crossings: List<PhysicalBoundaryCrossing>
    )

    /** Returns a canonical first crossing and separately records any intervening region transit. */
    internal fun canonicalCrossing(
        from: Int, to: Int, size: Int, spacing: Double, regionSizeM: Double, worldExtentM: Double,
        fromRegion: RegionId, toRegion: RegionId
    ): BoundaryGeometry = CanonicalBoundaryCrossingGeometry.compute(
        from, to, size, spacing, regionSizeM, worldExtentM, fromRegion, toRegion
    )

}
