package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Constructs the regional land/lake/port graph from already resolved physical outcomes. */
internal class RegionalLakeGraphAssembly {
    fun assemble(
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
        lakeCascadeTransfers.filter { edge -> edge.fromLakeId !in spillwayOutletNodeByLake }
            .sortedBy { it.id }.forEach { edge ->
                edges += RegionalLakeGraphEdge(edge.id, "lake-node:${edge.fromLakeId}", "lake-node:${edge.toLakeId}",
                    RegionalLakeEdgeKind.LAKE_CASCADE, edge.annualVolumeM3PerYear)
            }
        edges += physicalPortEdges
        return RegionalLakeGraph(nodes, edges)
    }
}
