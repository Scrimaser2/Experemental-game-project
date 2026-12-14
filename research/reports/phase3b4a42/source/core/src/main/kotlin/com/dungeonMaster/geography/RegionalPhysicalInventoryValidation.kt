package com.dungeonMaster.geography

import kotlin.math.abs

/** Independently reconciles physical inventory ownership, quantities and graph sources/losses. */
internal object RegionalPhysicalInventoryValidation {
    fun validate(
        graph: EffectiveHydrologyGraphV1,
        physicalInventory: List<PhysicalCellInventory>,
        count: Int
    ) {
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
    }
}
