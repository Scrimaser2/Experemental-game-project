package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.ConservativeHydrologyResultV1
import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.HydrologyConfig
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.abs
import java.security.MessageDigest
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
    ): RegionalHydrologyContract {
        val ledger = ledgers.single { it.region == region }
        val transfers = physicalTransfers.filter { it.fromRegion == region || it.toRegion == region }
        val effectiveRiverTransferIds = transfers.filter { transfer ->
            graph.edges.any { edge -> edge.annualVolumeM3 >= riverThresholdM3PerYear &&
                edge.type in setOf("RASTER_D8", "INTERNAL_DEPRESSION_DRAINAGE", "OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") &&
                edge.parentRasterPath.zipWithNext().any { it.first == transfer.fromCell && it.second == transfer.toCell }
            }
        }.map { it.id }.toSet()
        val parentCells = ownership.byCell.indices.filter { ownership.owner(it) == region }
        val lakeDestinationByCell = ParentRouteLakeDestinationResolver.resolveAll(graph.routingReceivers.toIntArray(), graph.floodedLakeByCell)
        val bounds = ownership.bounds.single { it.id == region }
        val parentSpacing = 350_000.0 / (ownership.rasterSize - 1)
        val footprintInputs = physicalInventory.asSequence().filter { item ->
            item.lakeId != null && item.floodedFraction > 0.0 && item.physicalAreaM2 > 0.0
        }.mapNotNull { item ->
            val side = kotlin.math.sqrt(item.physicalAreaM2)
            val x = item.cell % ownership.rasterSize * parentSpacing
            val y = item.cell / ownership.rasterSize * parentSpacing
            if (x + side / 2.0 <= bounds.minX || x - side / 2.0 >= bounds.maxX ||
                y + side / 2.0 <= bounds.minY || y - side / 2.0 >= bounds.maxY) null
            else AuthoritativeLakeParentFraction(item.lakeId!!, item.cell, item.floodedFraction,
                item.physicalAreaM2, x, y, ownership.owner(item.cell))
        }.toList()
        val footprintWidth = kotlin.math.floor((bounds.maxX - bounds.minX) / 250.0).toInt()
        val footprintHeight = kotlin.math.floor((bounds.maxY - bounds.minY) / 250.0).toInt()
        val refinedLakeFootprints = if (footprintWidth <= 0 || footprintHeight <= 0) emptyMap() else
            RegionalLakeFootprintRefiner.refine(footprintInputs, bounds, footprintWidth, footprintHeight, 250)
        val lakeIds = parentCells.asSequence().mapNotNull { cell ->
            (graph.floodedLakeByCell[cell] ?: graph.lakeOwnershipByCell[cell])?.removePrefix("lake-node:")
                ?: lakeDestinationByCell.getOrNull(cell)
        }.toSet() + refinedLakeFootprints.keys
        val levels = graph.lakeEquilibria.filter { it.lakeNodeId.removePrefix("lake-node:") in lakeIds }
            .associate { it.lakeNodeId.removePrefix("lake-node:") to it.surfaceElevationM }
        val parentCellSet = parentCells.toHashSet()
        val internalTopology = graph.routingReceivers.indices.asSequence().filter { it in parentCellSet && graph.routingReceivers[it] in parentCellSet }
            .associateWith { graph.routingReceivers[it] }
        val destinations = graph.routingReceivers.indices.asSequence().filter { it in parentCellSet }
            .associateWith { graph.routingReceivers[it] }
        val terms = physicalInventory.filter { ownership.owner(it.cell) == region }.map { item ->
            val split = PhysicalWaterTermSplitter.split(item)
            RegionalCellPhysicalTerms(item.cell, item.precipitationM3PerYear, item.lossesM3PerYear,
                split.landNetRunoffM3PerYear, item.floodedFraction, item.lakeId,
                split.landPrecipitationM3PerYear, split.landLossesM3PerYear,
                split.lakePrecipitationM3PerYear, split.lakeLossesM3PerYear)
        }
        val lakeContracts = lakeIds.sorted().associateWith { lakeId ->
            val nodeId = "lake-node:$lakeId"
            val equilibrium = graph.lakeEquilibria.single { it.lakeNodeId == nodeId }
            val physicalItems = physicalInventory.filter { ownership.owner(it.cell) == region && it.lakeId == lakeId }
            val refinedFragment = refinedLakeFootprints[lakeId]
            val routeParents = parentCells.filter { lakeDestinationByCell.getOrNull(it) == lakeId }.toSet()
            val lakeEdges = graph.edges.filter { it.from == nodeId || it.to == nodeId }
            val outgoing = lakeEdges.filter { it.from == nodeId }
            val incoming = lakeEdges.filter { it.to == nodeId }
            val spill = graph.spillwayByLakeNode[nodeId]
            val lakeCellIds = refinedFragment?.physicalParentCells.orEmpty()
            val physicalCrossings = transfers.filter { transfer ->
                transfer.fromCell in lakeCellIds || transfer.toCell in lakeCellIds
            }
            val lakeAccounting = lakeTransfers.filter { it.lakeId == lakeId && (it.fromRegion == region || it.toRegion == region) }
            val imports = lakeAccounting.filter { it.toRegion == region }
            val relatedLakeIds = graph.lakeEquilibria.map { it.lakeNodeId }.toSet()
            val upstream = incoming.mapNotNull { edge -> edge.from.takeIf { it in relatedLakeIds }?.removePrefix("lake-node:") }.toSet()
            val downstream = outgoing.mapNotNull { edge -> edge.to.takeIf { it in relatedLakeIds }?.removePrefix("lake-node:") }.toSet()
            RegionalLakeContract(lakeId, equilibrium.surfaceElevationM,
                refinedFragment?.authoritativeParentFractions.orEmpty(),
                refinedFragment?.physicalParentCells.orEmpty(), physicalItems.map { it.cell }.toSet(), routeParents,
                refinedFragment?.parentCellOwnership.orEmpty(),
                physicalItems.sumOf { it.lakePrecipitationM3PerYear },
                physicalItems.sumOf { it.lakeLossesM3PerYear }, lakeRegionResidualsM3[lakeId to region] ?: 0.0,
                imports, lakeAccounting,
                physicalCrossings.filter { it.toCell in lakeCellIds },
                physicalCrossings.filter { it.fromCell in lakeCellIds }, incoming, outgoing, spill,
                spill?.second,
                nodeId in graph.terminals, upstream, downstream)
        }
        val lakeDestinations = parentCells.mapNotNull { cell ->
            lakeDestinationByCell.getOrNull(cell)?.let { cell to it }
        }.toMap()
        fun selected(values: DoubleArray): Map<Int, Double> = if (values.size == ownership.byCell.size)
            parentCells.associateWith { values[it] } else emptyMap()
        return RegionalHydrologyContract(region,
            Collections.unmodifiableList(ArrayList(transfers)),
            Collections.unmodifiableList(ArrayList(transfers.filter { it.id in effectiveRiverTransferIds })),
            ledger.localPrecipitationM3, Collections.unmodifiableSet(LinkedHashSet(lakeIds)),
            Collections.unmodifiableMap(LinkedHashMap(levels)),
            Collections.unmodifiableList(ArrayList(lakeTransfers.filter { it.fromRegion == region || it.toRegion == region })),
            seed, "l0-conservative-v1", RegionalTerrainGenerator.graphIdentity(graph),
            Collections.unmodifiableList(ArrayList(parentCells)),
            Collections.unmodifiableMap(parentCells.associateWith { region }),
            Collections.unmodifiableMap(LinkedHashMap(selected(originalParentElevationM))),
            Collections.unmodifiableMap(LinkedHashMap(selected(conditionedParentElevationM))),
            Collections.unmodifiableMap(LinkedHashMap(internalTopology)),
            Collections.unmodifiableMap(LinkedHashMap(destinations)),
            Collections.unmodifiableList(ArrayList(terms)),
            Collections.unmodifiableMap(graph.spillwayByLakeNode.filterKeys { it.removePrefix("lake-node:") in lakeIds }),
            terms.sumOf { it.netRunoffM3PerYear },
            Collections.unmodifiableMap(LinkedHashMap(lakeContracts)),
            Collections.unmodifiableMap(LinkedHashMap(lakeDestinations)),
            Collections.unmodifiableMap(LinkedHashMap(refinedLakeFootprints)))
    }
}

/** Partitions one already-resolved conservative graph; it never invokes a global hydrology solver. */
object ConservativeRegionPartitioner {
    private data class Contribution(val from: Int, val to: Int, val edgeId: String, val volume: Double)

    internal fun physicalInventory(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1, config: HydrologyConfig): List<PhysicalCellInventory> {
        val size = world.size
        val area = config.cellAreaM2
        val lakeAt = resolved.lakeOwnerByCell
        val fractions = HashMap<Int, Double>()
        val termsByLake = resolved.lakeInputs.mapValues { (_, input) -> input.cells.associateBy { it.cellId } }
        resolved.lakes.forEach { (lake, solution) -> solution.floodedFractions.forEach { (cell, fraction) -> fractions[cell] = fraction } }
        return (0 until size * size).mapNotNull { cell ->
            val x = cell % size; val y = cell / size
            if (!world.fields.landMask[y][x]) return@mapNotNull null
            val precipitation = world.fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
            val evaporationMm = minOf(world.fields.precipitationMmPerYear[y][x].toDouble(), world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
            val infiltrationMm = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), world.fields.precipitationMmPerYear[y][x].toDouble() - evaporationMm)
            val lake = lakeAt[cell]
            val fraction = fractions[cell] ?: 0.0
            val dry = 1.0 - fraction
            val dryEvaporation = evaporationMm * area / 1000.0 * dry
            val dryInfiltration = infiltrationMm * area / 1000.0 * dry
            val lakeTerms = lake?.let { termsByLake.getValue(it)[cell] }
            val lakeP = if (lakeTerms != null) lakeTerms.precipitationM3PerYear * fraction else 0.0
            val lakeEvaporation = if (lakeTerms != null) lakeTerms.evaporationM3PerYear * fraction else 0.0
            val lakeInfiltration = if (lakeTerms != null) lakeTerms.infiltrationM3PerYear * fraction else 0.0
            val volume = if (lakeTerms != null) com.dungeonMaster.generation.ConservativeLakeSolver.cellVolumeM3(
                lakeTerms, resolved.lakes.getValue(lake!!).surfaceElevationM
            ) else 0.0
            val expected = world.fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
            PhysicalCellInventory(cell, precipitation * dry + lakeP, dryEvaporation + dryInfiltration + lakeEvaporation + lakeInfiltration,
                lake?.toString(), lakeP, lakeEvaporation + lakeInfiltration, area, dry, fraction,
                dryEvaporation, dryInfiltration, lakeEvaporation, lakeInfiltration, volume, expected)
        }
    }

    /** Rechecks each transfer against independently reconstructed cell ownership and raster adjacency. */
    fun validatePhysicalTransfers(ownership: RegionOwnership, transfers: List<PhysicalBoundaryTransfer>): GraphValidation {
        val issues = mutableListOf<GraphIssue>()
        transfers.groupBy { it.id }.filterValues { it.size != 1 }.forEach { (id, values) ->
            issues += GraphIssue("DUPLICATE_PHYSICAL_TRANSFER", id, "occurrences=${values.size}")
        }
        transfers.forEach { transfer ->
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
        }
        return GraphValidation(issues.isEmpty(), issues)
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
        require(physicalInventory.map { it.cell }.distinct().size == physicalInventory.size) { "Duplicate physical inventory cell" }
        val byCell = physicalInventory.associateBy { it.cell }
        require(byCell.keys.all { it in 0 until count }) { "Physical inventory cell outside raster" }
        val supportedLakes = graph.lakeEquilibria.map { it.lakeNodeId.removePrefix("lake-node:") }.toSet()
        physicalInventory.forEach { item ->
            if (item.lakeId != null) require(item.lakeId in supportedLakes &&
                (graph.lakeOwnershipByCell.isEmpty() || graph.lakeOwnershipByCell[item.cell] == "lake-node:${item.lakeId}")) {
                "Invalid lake attribution at cell ${item.cell}: ${item.lakeId}"
            }
            require(item.precipitationM3PerYear.isFinite() && item.precipitationM3PerYear >= 0.0 &&
                item.lossesM3PerYear.isFinite() && item.lossesM3PerYear >= 0.0 &&
                item.lakePrecipitationM3PerYear.isFinite() && item.lakePrecipitationM3PerYear >= 0.0 &&
                item.lakeLossesM3PerYear.isFinite() && item.lakeLossesM3PerYear >= 0.0) { "Invalid physical inventory amount at cell ${item.cell}" }
        }
        val sourceDelta = physicalInventory.sumOf { it.precipitationM3PerYear } - graph.sources.sumOf { it.annualVolumeM3 }
        require(abs(sourceDelta) <= 1.0) { "Physical inventory precipitation differs from graph sources by $sourceDelta m3/year" }
        val sourcesByCell = graph.sources.groupBy { requireNotNull(it.physicalCellId) { "Physical source ${it.id} has no parent cell" } }
        require(sourcesByCell.keys == byCell.keys) { "Physical source cells and inventory cells differ" }
        physicalInventory.forEach { item ->
            val graphPrecipitation = sourcesByCell[item.cell].orEmpty().sumOf { it.annualVolumeM3 }
            require(abs(graphPrecipitation - item.precipitationM3PerYear) <= 1.0) {
                "Physical source ownership mismatch at cell ${item.cell}: inventory=${item.precipitationM3PerYear}, graph=$graphPrecipitation"
            }
        }
        val lossDelta = physicalInventory.sumOf { it.lossesM3PerYear } - graph.losses.sumOf { it.annualVolumeM3 }
        require(abs(lossDelta) <= 1.0) { "Physical inventory losses differ from graph losses by $lossDelta m3/year" }
        val dryLossesByCell = graph.losses.filter { it.nodeId.startsWith("cell:") }
            .groupBy { it.nodeId.removePrefix("cell:").toInt() }.mapValues { (_, terms) -> terms.sumOf { it.annualVolumeM3 } }
        physicalInventory.forEach { item ->
            val expectedDryLosses = item.dryEvaporationM3PerYear + item.dryInfiltrationM3PerYear
            val graphDryLosses = dryLossesByCell[item.cell] ?: 0.0
            require(abs(expectedDryLosses - graphDryLosses) <= 1.0) {
                "Physical loss ownership mismatch at cell ${item.cell}: inventory=$expectedDryLosses, graph=$graphDryLosses"
            }
        }
        val inventoryLakeLosses = physicalInventory.sumOf { it.lakeLossesM3PerYear }
        val graphLakeLosses = graph.losses.filter { it.nodeId.startsWith("lake-node:") }.sumOf { it.annualVolumeM3 }
        require(abs(inventoryLakeLosses - graphLakeLosses) <= 1.0) {
            "Distributed lake losses differ from lake graph losses by ${inventoryLakeLosses - graphLakeLosses} m3/year"
        }
        val nx = ceil(worldExtentM / regionSizeM).toInt()
        val owners = (0 until count).map { cell ->
            val x = (cell % size) * spacing; val y = (cell / size) * spacing
            RegionId(if (x == worldExtentM) nx - 1 else floor(x / regionSizeM).toInt(), if (y == worldExtentM) nx - 1 else floor(y / regionSizeM).toInt())
        }
        val canonicalRegionIds = owners.distinct().sorted()
        val regionIds = regionEnumeration ?: canonicalRegionIds
        require(regionIds.toSet() == canonicalRegionIds.toSet() && regionIds.size == canonicalRegionIds.size) {
            "Region enumeration must contain each owned region exactly once"
        }
        val bounds = regionIds.map { id -> OwnedRegionBounds(id, id.x * regionSizeM, id.y * regionSizeM,
            minOf((id.x + 1) * regionSizeM, worldExtentM), minOf((id.y + 1) * regionSizeM, worldExtentM)) }
        val ownership = RegionOwnership(size, owners, bounds)
        val precip = regionIds.associateWith { 0.0 }.toMutableMap()
        val losses = regionIds.associateWith { 0.0 }.toMutableMap()
        val lakeNet = mutableMapOf<Pair<String, RegionId>, Double>()
        physicalInventory.sortedBy { it.cell }.forEach { item ->
            val region = ownership.owner(item.cell)
            precip[region] = precip.getValue(region) + item.precipitationM3PerYear
            losses[region] = losses.getValue(region) + item.lossesM3PerYear
            item.lakeId?.let { lake -> lakeNet[lake to region] = (lakeNet[lake to region] ?: 0.0) + item.lakePrecipitationM3PerYear - item.lakeLossesM3PerYear }
        }
        val inFlow = regionIds.associateWith { 0.0 }.toMutableMap(); val outFlow = regionIds.associateWith { 0.0 }.toMutableMap()
        val terminal = regionIds.associateWith { 0.0 }.toMutableMap()
        val contributions = mutableListOf<Contribution>()
        graph.edges.filter { it.annualVolumeM3 > 0.0 }.sortedBy { it.id }.forEach { edge ->
            require(edge.spatialStatus == "RECONSTRUCTED") { "Unsupported spatial path ${edge.id}: ${edge.spatialStatus}" }
            val path = edge.parentRasterPath
            if (edge.to.startsWith("lake-node:") && path.isNotEmpty()) {
                val lake = edge.to.removePrefix("lake-node:")
                val key = lake to ownership.owner(path.last())
                lakeNet[key] = (lakeNet[key] ?: 0.0) + edge.annualVolumeM3
            }
            if (edge.from.startsWith("lake-node:") && edge.type == "LAKE_OVERFLOW" && path.isNotEmpty()) {
                val key = edge.from.removePrefix("lake-node:") to ownership.owner(path.first())
                lakeNet[key] = (lakeNet[key] ?: 0.0) - edge.annualVolumeM3
            }
            val ocean = edge.to.startsWith("ocean:"); val boundary = edge.to.startsWith("boundary:")
            if (ocean || boundary) {
                val cell = if (ocean) path.getOrNull(path.lastIndex - 1) ?: path.lastOrNull() else path.lastOrNull()
                if (cell != null) terminal[ownership.owner(cell)] = terminal.getValue(ownership.owner(cell)) + edge.annualVolumeM3
            }
            var steps = path.zipWithNext()
            if (ocean && steps.isNotEmpty()) steps = steps.dropLast(1)
            if (boundary) steps = emptyList()
            steps.forEach { (from, to) ->
                require(from in 0 until count && to in 0 until count) { "Spatial path cell outside raster on ${edge.id}" }
                val dx = abs(from % size - to % size); val dy = abs(from / size - to / size)
                require(from != to && dx <= 1 && dy <= 1) { "Non-adjacent physical segment on ${edge.id}: $from->$to" }
                contributions += Contribution(from, to, edge.id, edge.annualVolumeM3)
            }
        }
        val edgeVolumes = contributions.groupBy { it.from to it.to }.mapValues { (_, values) ->
            values.sortedBy { it.edgeId }.fold(0.0) { sum, c -> sum + c.volume }
        }
        val transfers = edgeVolumes.entries.mapNotNull { (edge, volume) ->
            val fromRegion = ownership.owner(edge.first); val toRegion = ownership.owner(edge.second)
            if (fromRegion == toRegion) null else {
                val crossing = canonicalCrossing(edge.first, edge.second, size, spacing, regionSizeM, worldExtentM, fromRegion, toRegion)
                PhysicalBoundaryTransfer("raster:${edge.first}:${edge.second}", edge.first, edge.second,
                    fromRegion, toRegion, volume, crossing.x, crossing.y, crossing.intermediateRegions, crossing.crossings)
            }
        }.sortedBy { it.id }
        val transferValidation = validatePhysicalTransfers(graph, ownership, transfers)
        require(transferValidation.valid) { transferValidation.issues.joinToString { "${it.code}:${it.subject}:${it.detail}" } }
        transfers.forEach { t ->
            outFlow[t.fromRegion] = outFlow.getValue(t.fromRegion) + t.annualVolumeM3
            inFlow[t.toRegion] = inFlow.getValue(t.toRegion) + t.annualVolumeM3
        }
        val lakeResiduals = lakeNet.toSortedMap(compareBy<Pair<String, RegionId>>({ it.first }, { it.second })).toMap()
        val lakeTransfers = mutableListOf<LakeAccountingTransfer>()
        lakeResiduals.keys.map { it.first }.distinct().sorted().forEach { lake ->
            val net = regionIds.associateWith { lakeResiduals[lake to it] ?: 0.0 }
            require(abs(net.values.sum()) <= 1.0) { "Global lake accounting does not balance for lake $lake: ${net.values.sum()}" }
            val involved = lakeResiduals.keys.filter { it.first == lake }.map { it.second }.distinct()
                .sortedWith(compareBy<RegionId>({ it.x }, { it.y }))
            if (involved.size <= 1) return@forEach
            val parent = linkedMapOf(involved.first() to null as RegionId?)
            val queue = ArrayDeque<RegionId>(); queue.add(involved.first()); val treeOrder = mutableListOf<RegionId>()
            while (queue.isNotEmpty()) {
                val at = queue.removeFirst()
                treeOrder += at
                val neighbors = involved.filter { it !in parent && max(abs(it.x-at.x), abs(it.y-at.y)) == 1 }
                    .sortedWith(compareBy<RegionId>({ it.x }, { it.y }))
                neighbors.forEach { parent[it] = at; queue.add(it) }
            }
            require(parent.size == involved.size) { "Lake $lake attribution spans disconnected regions" }
            val subtree = net.toMutableMap()
            treeOrder.drop(1).asReversed().forEach { child ->
                val amount = subtree.getValue(child); val par = parent.getValue(child)!!
                if (abs(amount) > 1e-9) {
                    val src = if (amount > 0) child else par; val dst = if (amount > 0) par else child
                    // The Python oracle canonicalizes the textual region identities lexicographically.
                    val ends = listOf(src.toString(), dst.toString()).sorted()
                    lakeTransfers += LakeAccountingTransfer("lake-internal:$lake:${ends[0]}:${ends[1]}", lake, src, dst, abs(amount))
                }
                subtree[par] = subtree.getValue(par) + amount
            }
        }
        val lakeIn = regionIds.associateWith { 0.0 }.toMutableMap(); val lakeOut = regionIds.associateWith { 0.0 }.toMutableMap()
        lakeTransfers.forEach { lakeOut[it.fromRegion] = lakeOut.getValue(it.fromRegion) + it.annualVolumeM3; lakeIn[it.toRegion] = lakeIn.getValue(it.toRegion) + it.annualVolumeM3 }
        val ledgers = regionIds.map { region ->
            val residual = precip.getValue(region) + inFlow.getValue(region) + lakeIn.getValue(region) - losses.getValue(region) - outFlow.getValue(region) - lakeOut.getValue(region) - terminal.getValue(region)
            require(abs(residual) <= 1.0) { "Regional residual exceeds 1 m3/year for $region: $residual" }
            RegionalWaterLedger(region, precip.getValue(region), inFlow.getValue(region), lakeIn.getValue(region), losses.getValue(region), outFlow.getValue(region), lakeOut.getValue(region), terminal.getValue(region), residual)
        }
        val hashPayload = buildString {
            ownership.byCell.forEachIndexed { cell, region -> append("owner:$cell:$region\n") }
            physicalInventory.asSequence().filter { it.lakeId != null }.sortedBy { it.cell }
                .forEach { append("lake-owner:${it.cell}:${it.lakeId}\n") }
            graph.floodedLakeByCell.toSortedMap().forEach { (cell, lake) -> append("lake-member:$cell:$lake\n") }
            transfers.forEach { append("${it.id}|${it.fromRegion}|${it.toRegion}|${java.lang.Double.toHexString(it.annualVolumeM3)}\n") }
            lakeTransfers.sortedBy { it.id }.forEach { append("${it.id}|${it.fromRegion}|${it.toRegion}|${java.lang.Double.toHexString(it.annualVolumeM3)}\n") }
            lakeResiduals.toSortedMap(compareBy<Pair<String, RegionId>>({ it.first }, { it.second })).forEach { (key, amount) ->
                append("lake-attribution:${key.first}:${key.second}:${java.lang.Double.toHexString(amount)}\n")
            }
            graph.lakeEquilibria.sortedBy { it.lakeNodeId }.forEach {
                append("lake-surface:${it.lakeNodeId}:${java.lang.Double.toHexString(it.surfaceElevationM)}\n")
            }
            riverTransferIdsForHash(transfers, mandatoryRiverCellEdges).forEach { append("mandatory-river:$it\n") }
            ledgers.sortedBy { it.region }.forEach { append("${it.region}|${java.lang.Double.toHexString(it.localPrecipitationM3)}|${java.lang.Double.toHexString(it.boundaryInflowM3)}|${java.lang.Double.toHexString(it.lakeAccountingInM3)}|${java.lang.Double.toHexString(it.localLossesM3)}|${java.lang.Double.toHexString(it.boundaryOutflowM3)}|${java.lang.Double.toHexString(it.lakeAccountingOutM3)}|${java.lang.Double.toHexString(it.terminalDischargeM3)}\n") }
        }
        val hash = MessageDigest.getInstance("SHA-256").digest(hashPayload.toByteArray()).joinToString("") { "%02x".format(it) }
        val riverTransferIds = transfers.filter { (it.fromCell to it.toCell) in mandatoryRiverCellEdges }.map { it.id }.toSet()
        val immutableOwnership = RegionOwnership(size, Collections.unmodifiableList(ArrayList(owners)),
            Collections.unmodifiableList(ArrayList(bounds)))
        return RegionalPartitionResult(seed, immutableOwnership,
            Collections.unmodifiableList(ArrayList(transfers)),
            Collections.unmodifiableList(ArrayList(lakeTransfers.sortedBy { it.id })),
            Collections.unmodifiableList(ArrayList(ledgers.sortedBy { it.region })),
            Collections.unmodifiableMap(LinkedHashMap(lakeResiduals)), (System.nanoTime() - started) / 1e6, hash,
            Collections.unmodifiableSet(LinkedHashSet(riverTransferIds)))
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
    ): BoundaryGeometry {
        val x0 = (from % size) * spacing; val y0 = (from / size) * spacing
        val x1 = (to % size) * spacing; val y1 = (to / size) * spacing
        val events = mutableListOf<Double>()
        if (x1 != x0) for (k in 1..ceil(worldExtentM / regionSizeM).toInt()) {
            val t = (k * regionSizeM - x0) / (x1 - x0)
            if (t > 1e-10 && t <= 1.0 + 1e-10) events += t.coerceAtMost(1.0)
        }
        if (y1 != y0) for (k in 1..ceil(worldExtentM / regionSizeM).toInt()) {
            val t = (k * regionSizeM - y0) / (y1 - y0)
            if (t > 1e-10 && t <= 1.0 + 1e-10) events += t.coerceAtMost(1.0)
        }
        val ordered = events.sorted().fold(mutableListOf<Double>()) { acc, t ->
            if (acc.isEmpty() || kotlin.math.abs(acc.last() - t) > 1e-9) acc += t
            acc
        }
        fun regionAt(t: Double): RegionId {
            val x = (x0 + t * (x1 - x0)).coerceIn(0.0, worldExtentM)
            val y = (y0 + t * (y1 - y0)).coerceIn(0.0, worldExtentM)
            val maxRegion = ceil(worldExtentM / regionSizeM).toInt() - 1
            val rx = if (x >= worldExtentM - 1e-9) maxRegion else kotlin.math.floor(x / regionSizeM).toInt()
            val ry = if (y >= worldExtentM - 1e-9) maxRegion else kotlin.math.floor(y / regionSizeM).toInt()
            return RegionId(rx, ry)
        }
        val crossings = ordered.mapIndexedNotNull { index, t ->
            val before = if (index == 0) fromRegion else regionAt((ordered[index - 1] + t) / 2.0)
            val after = if (t >= 1.0 - 1e-9) toRegion
                else regionAt((t + ordered.getOrElse(index + 1) { 1.0 }) / 2.0)
            if (before == after) null else PhysicalBoundaryCrossing(
                (x0 + t * (x1 - x0)).coerceIn(0.0, worldExtentM),
                (y0 + t * (y1 - y0)).coerceIn(0.0, worldExtentM), before, after)
        }
        val first = crossings.firstOrNull()
            ?: error("No physical boundary intersection for raster transfer $from->$to ($fromRegion->$toRegion)")
        val intermediate = crossings.map { it.toRegion }.filter { it != fromRegion && it != toRegion }.distinct()
        return BoundaryGeometry(first.crossingX_M, first.crossingY_M, intermediate, crossings)
    }

    private fun riverTransferIdsForHash(
        transfers: List<PhysicalBoundaryTransfer>, riverCellEdges: Set<Pair<Int, Int>>
    ): List<String> = transfers.asSequence().filter { (it.fromCell to it.toCell) in riverCellEdges }
        .map { it.id }.sorted().toList()
}
