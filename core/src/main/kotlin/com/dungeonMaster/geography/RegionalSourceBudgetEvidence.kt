package com.dungeonMaster.geography

/** Independently compares physical terrestrial inventory to cell-owned graph sources and losses. */
internal object RegionalSourceBudgetEvidence {
    fun measure(
        graph: EffectiveHydrologyGraphV1,
        partition: RegionalPartitionResult,
        physicalInventory: List<PhysicalCellInventory>,
        region: RegionId
    ): Double {
        // Lake precipitation is physically attributed to the same parent cell, but enters
        // the global graph at the logical lake node. Compare only terrestrial cell sources
        // against the terrestrial runoff routed through this regional D8 graph.
        val graphSourcesByCell = graph.sources.filter { it.physicalCellId != null && it.nodeId.startsWith("cell:") }
            .filter { partition.ownership.owner(it.physicalCellId!!) == region }
            .groupBy { it.physicalCellId!! }.mapValues { (_, terms) -> terms.sumOf { it.annualVolumeM3 } }
        val graphLossesByCell = graph.losses.filter { it.nodeId.startsWith("cell:") }
            .mapNotNull { loss -> loss.nodeId.substringAfter(':').toIntOrNull()?.let { it to loss.annualVolumeM3 } }
            .filter { (cell, _) -> partition.ownership.owner(cell) == region }
            .groupBy({ it.first }, { it.second }).mapValues { (_, terms) -> terms.sum() }
        return physicalInventory.asSequence().filter { partition.ownership.owner(it.cell) == region }
            .sumOf { item ->
                val expected = (graphSourcesByCell[item.cell] ?: 0.0) - (graphLossesByCell[item.cell] ?: 0.0)
                val terms = PhysicalWaterTermSplitter.split(item)
                kotlin.math.abs(terms.landNetRunoffM3PerYear - expected)
            }
    }
}
