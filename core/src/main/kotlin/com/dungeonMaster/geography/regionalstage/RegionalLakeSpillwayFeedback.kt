package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Explicit routing inputs consumed when measured lake overflow feeds the regional D8 graph. */
internal data class RegionalLakeSpillwayFeedbackInput(
    val graph: EffectiveHydrologyGraphV1,
    val partition: RegionalPartitionResult,
    val region: RegionId,
    val parentToChild: IntArray,
    val physicalInventory: List<PhysicalCellInventory>,
    val lakeIdByTerminalChild: Map<Int, String>,
    val expectedTerminalByChild: IntArray,
    val expectedTerminalByAnchor: Map<Int, Int>,
    val physicalSourceParentsByChild: Array<out Set<Int>>,
    val terminals: Set<Int>,
    val fixedDownstream: Map<Int, Int>,
    val importedByChild: MutableMap<Int, Double>,
    val zoneAnchorByChild: IntArray,
    val width: Int,
    val height: Int,
    val originalElevationM: DoubleArray,
    val localRunoffM3PerYear: DoubleArray,
    val config: RegionalTerrainConfig,
    val initialDrainage: RegionalDrainageResult,
    val initialConflict: String?,
    val outflowByLake: MutableMap<String, Double>,
    val outletChildByLake: MutableMap<String, Int>
)

/** Result of the intentionally interleaved measured-overflow feedback step. */
internal data class RegionalLakeSpillwayFeedbackResult(
    val drainage: RegionalDrainageResult,
    val conflict: String?,
    val actualSpillwayImportsByChild: Map<Int, Double>,
    val spillwayLakeTerminalCells: Set<Int>
)

private data class RegionalLakeSpillwayFeedbackState(
    var drainage: RegionalDrainageResult,
    var conflict: String?,
    val actualSpillwayImportsByChild: MutableMap<Int, Double> = linkedMapOf(),
    val spillwayLakeTerminalCells: MutableSet<Int> = linkedSetOf()
)

internal fun interface RegionalLakeFeedbackDrainageResolver {
    fun resolve(input: RegionalLakeSpillwayFeedbackInput): RegionalDrainageResult
}

internal object ProductionRegionalLakeFeedbackDrainageResolver : RegionalLakeFeedbackDrainageResolver {
    override fun resolve(input: RegionalLakeSpillwayFeedbackInput): RegionalDrainageResult =
        RegionalDrainageResolver.resolve(
            RegionalDrainageResolutionInput(
                RegionalDrainageTerrainInput(input.width, input.height, input.originalElevationM),
                RegionalDrainageFlowSources(input.localRunoffM3PerYear, input.importedByChild),
                RegionalDrainageConstraints(input.terminals, input.fixedDownstream,
                    input.config.riverThresholdM3PerYear, 1.0, input.config.maxConditioningM,
                    input.zoneAnchorByChild, input.expectedTerminalByChild)
            )
        )
}

/** Measures overflow after base drainage, mutates imported source ownership, then conditionally resolves drainage again. */
internal class RegionalLakeSpillwayFeedback(
    private val drainageResolver: RegionalLakeFeedbackDrainageResolver = ProductionRegionalLakeFeedbackDrainageResolver
) {
    fun apply(input: RegionalLakeSpillwayFeedbackInput): RegionalLakeSpillwayFeedbackResult {
        val state = RegionalLakeSpillwayFeedbackState(input.initialDrainage, input.initialConflict)
        if (state.drainage.status == "PASS") {
            input.lakeIdByTerminalChild.values.distinct().sorted().forEach { lakeId ->
                applyLakeOverflow(input, lakeId, state)
            }
            if (state.actualSpillwayImportsByChild.isNotEmpty() && state.conflict == null) {
                state.drainage = resolveWithMeasuredImports(input)
            }
        }
        return RegionalLakeSpillwayFeedbackResult(
            state.drainage, state.conflict, state.actualSpillwayImportsByChild, state.spillwayLakeTerminalCells
        )
    }

    private fun applyLakeOverflow(
        input: RegionalLakeSpillwayFeedbackInput,
        lakeId: String,
        state: RegionalLakeSpillwayFeedbackState
    ) {
        val overflow = lakeOverflow(input, lakeId) ?: return
        val outletChild = localOutletChild(input, overflow) ?: return

        val lakeCells = input.lakeIdByTerminalChild.filterValues { it == lakeId }.keys
        state.spillwayLakeTerminalCells += lakeCells
        val routedInflow = lakeCells.sumOf { state.drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } }
        val localLakeTerms = localLakeTerms(input, lakeId)
        val accountingIn = input.partition.lakeTransfers.asSequence()
            .filter { it.lakeId == lakeId && it.toRegion == input.region }
            .sumOf { it.annualVolumeM3 }
        val actualOutflow = routedInflow + localLakeTerms + accountingIn
        val conflict = outflowConflict(lakeId, actualOutflow, overflow.annualVolumeM3, routedInflow, localLakeTerms, accountingIn)
        if (conflict != null) {
            state.conflict = conflict
            return
        }
        val destination = input.expectedTerminalByChild[outletChild]
        val incompatibleSources = input.physicalSourceParentsByChild[outletChild].filter { parent ->
            input.expectedTerminalByAnchor[input.parentToChild[parent]] != destination
        }
        if (incompatibleSources.isNotEmpty()) {
            state.conflict = "Lake $lakeId spillway outlet child $outletChild overlaps independently routed sources " +
                "${incompatibleSources.sorted()} with destination $destination"
            return
        }
        if (actualOutflow > 1e-9) {
            input.importedByChild[outletChild] = (input.importedByChild[outletChild] ?: 0.0) + actualOutflow
            state.actualSpillwayImportsByChild[outletChild] =
                (state.actualSpillwayImportsByChild[outletChild] ?: 0.0) + actualOutflow
        }
        input.outflowByLake[lakeId] = actualOutflow.coerceAtLeast(0.0)
        input.outletChildByLake[lakeId] = outletChild
    }

    private fun lakeOverflow(input: RegionalLakeSpillwayFeedbackInput, lakeId: String) =
        input.graph.edges.singleOrNull { it.from == "lake-node:$lakeId" && it.type == "LAKE_OVERFLOW" }

    private fun localOutletChild(
        input: RegionalLakeSpillwayFeedbackInput,
        overflow: EffectiveFlowEdge
    ): Int? {
        val outletParent = overflow.to.takeIf {
            it.startsWith("cell:") || it.startsWith("ocean:") || it.startsWith("boundary:")
        }?.substringAfter(':')?.toIntOrNull() ?: return null
        if (outletParent !in input.partition.ownership.byCell.indices ||
            input.partition.ownership.owner(outletParent) != input.region) return null
        val child = input.parentToChild[outletParent]
        return child.takeIf { it in 0 until input.width * input.height }
    }

    private fun localLakeTerms(input: RegionalLakeSpillwayFeedbackInput, lakeId: String): Double =
        input.physicalInventory.asSequence()
            .filter { it.lakeId == lakeId && input.partition.ownership.owner(it.cell) == input.region }
            .map(PhysicalWaterTermSplitter::split)
            .fold(0.0) { total, terms -> total + terms.lakeNetContributionM3PerYear }

    private fun outflowConflict(
        lakeId: String,
        actualOutflow: Double,
        authoritativeOutflow: Double,
        routedInflow: Double,
        localLakeTerms: Double,
        accountingIn: Double
    ): String? = if (!actualOutflow.isFinite() || actualOutflow < -1e-6 ||
        kotlin.math.abs(actualOutflow - authoritativeOutflow) > 1.0
    ) {
        "Measured lake $lakeId spillway balance $actualOutflow m³/year does not match " +
            "authoritative overflow $authoritativeOutflow m³/year " +
            "(routedInflow=$routedInflow,localLakeNet=$localLakeTerms,accountingIn=$accountingIn)"
    } else null

    private fun resolveWithMeasuredImports(input: RegionalLakeSpillwayFeedbackInput): RegionalDrainageResult =
        drainageResolver.resolve(input)
}
