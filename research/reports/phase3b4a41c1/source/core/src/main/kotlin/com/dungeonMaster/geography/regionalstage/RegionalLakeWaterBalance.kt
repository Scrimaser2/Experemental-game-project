package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Lake accounting terms added around the land/D8 balance without reclassifying lake nodes as runoff. */
internal data class RegionalLakeWaterBalanceEvidence(
    val accountingInM3PerYear: Double,
    val accountingOutM3PerYear: Double,
    val physicalNetInputM3PerYear: Double,
    val routedLakeNodeInputM3PerYear: Double,
    val totalIncomingM3PerYear: Double,
    val totalOutflowM3PerYear: Double,
    val residualM3PerYear: Double
)

internal data class RegionalLakeWaterBalanceInput(
    val routing: RegionalRoutingResult,
    val region: RegionId,
    val partition: RegionalPartitionResult,
    val physicalInventory: List<PhysicalCellInventory>,
    val actualSpillwayImportsByChild: Map<Int, Double>,
    val additionalCascadeOutflowByCrossing: Map<String, Double>,
    val drainage: RegionalDrainageResult,
    val spillwayLakeTerminalCells: Set<Int>,
    val cascadeLakeInflowCells: Set<Int>,
    val flowMeasured: Boolean
)

internal class RegionalLakeWaterBalance {
    fun evaluate(input: RegionalLakeWaterBalanceInput): RegionalLakeWaterBalanceEvidence {
        val lakeAccountingIn = input.partition.lakeTransfers.filter { it.toRegion == input.region }.sumOf { it.annualVolumeM3 }
        val lakeAccountingOut = input.partition.lakeTransfers.filter { it.fromRegion == input.region }.sumOf { it.annualVolumeM3 }
        val lakeNetPhysicalInput = input.physicalInventory.asSequence()
            .filter { it.lakeId != null && input.partition.ownership.owner(it.cell) == input.region }
            .map(PhysicalWaterTermSplitter::split)
            .sumOf { it.lakeNetContributionM3PerYear }
        // Lake terms stay out of the land/D8 balance unless this region actually routes the
        // measured logical-lake spillway into its land graph.
        val routedLakeNodeInput = if (input.actualSpillwayImportsByChild.isNotEmpty() || input.additionalCascadeOutflowByCrossing.isNotEmpty())
            lakeNetPhysicalInput + lakeAccountingIn else 0.0
        val totalIncoming = input.routing.imported.values.sum() - input.actualSpillwayImportsByChild.values.sum() +
            input.routing.localRunoff.sum() + routedLakeNodeInput
        val totalOut = input.routing.terminals.filter { it !in input.spillwayLakeTerminalCells && it !in input.cascadeLakeInflowCells }
            .sumOf { input.drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } } +
            input.additionalCascadeOutflowByCrossing.values.sum()
        val residual = if (input.flowMeasured) totalIncoming - totalOut else Double.NaN
        return RegionalLakeWaterBalanceEvidence(
            lakeAccountingIn, lakeAccountingOut, lakeNetPhysicalInput, routedLakeNodeInput,
            totalIncoming, totalOut, residual
        )
    }
}
