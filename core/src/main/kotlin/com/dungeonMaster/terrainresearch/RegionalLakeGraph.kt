package com.dungeonMaster.terrainresearch

/** Typed edges keep shoreline entry and spillway flow distinct from ordinary D8 drainage. */
enum class RegionalLakeEdgeKind { LAND_DRAINAGE, SHORELINE_INFLOW, SPILLWAY_OUTFLOW, LAKE_CASCADE, PHYSICAL_PORT }

data class RegionalLakeGraphEdge(
    val id: String,
    val fromNode: String,
    val toNode: String,
    val kind: RegionalLakeEdgeKind,
    val annualVolumeM3PerYear: Double
)

data class RegionalLakeGraph(
    val nodes: Set<String>,
    val edges: List<RegionalLakeGraphEdge>
)

data class RegionalLakeGraphValidation(val valid: Boolean, val issues: List<String>)

/** Graph checks for the stitched graph after standing-water interiors collapse to logical lake nodes. */
object RegionalLakeGraphValidator {
    fun validate(
        graph: RegionalLakeGraph,
        authoritativeOutletByLake: Map<String, String?> = emptyMap(),
        authoritativeLakeByInflowSource: Map<String, String> = emptyMap()
    ): RegionalLakeGraphValidation {
        val issues = mutableListOf<String>()
        graph.edges.groupBy { it.id }.filterValues { it.size != 1 }.forEach { (id, edges) ->
            issues += "DUPLICATE_EDGE:$id:${edges.size}"
        }
        graph.edges.forEach { edge ->
            if (edge.fromNode !in graph.nodes) issues += "MISSING_SOURCE_NODE:${edge.id}:${edge.fromNode}"
            if (edge.toNode !in graph.nodes) issues += "MISSING_DESTINATION_NODE:${edge.id}:${edge.toNode}"
            if (!edge.annualVolumeM3PerYear.isFinite() || edge.annualVolumeM3PerYear < 0.0)
                issues += "INVALID_EDGE_VOLUME:${edge.id}:${edge.annualVolumeM3PerYear}"
            if (edge.fromNode == edge.toNode) issues += "SELF_EDGE:${edge.id}:${edge.fromNode}"
            if (edge.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW && !edge.toNode.startsWith("lake-node:"))
                issues += "INVALID_LAKE_INFLOW_DESTINATION:${edge.id}:${edge.toNode}"
            if (edge.kind == RegionalLakeEdgeKind.SPILLWAY_OUTFLOW && !edge.fromNode.startsWith("lake-node:"))
                issues += "INVALID_SPILLWAY_SOURCE:${edge.id}:${edge.fromNode}"
            if (edge.kind == RegionalLakeEdgeKind.LAKE_CASCADE &&
                (!edge.fromNode.startsWith("lake-node:") || !edge.toNode.startsWith("lake-node:")))
                issues += "INVALID_LAKE_CASCADE:${edge.id}:${edge.fromNode}->${edge.toNode}"
        }
        authoritativeOutletByLake.toSortedMap().forEach { (lakeId, destination) ->
            val lakeNode = "lake-node:$lakeId"
            val outletEdges = graph.edges.filter { it.fromNode == lakeNode &&
                it.kind in setOf(RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, RegionalLakeEdgeKind.LAKE_CASCADE) }
            if (destination == null && outletEdges.isNotEmpty())
                issues += "UNAUTHORIZED_SECONDARY_SPILLWAY:$lakeId:${outletEdges.map { it.id }.sorted()}"
            if (destination != null && outletEdges.count { it.toNode == destination } != 1)
                issues += "AUTHORITATIVE_OUTLET_MISMATCH:$lakeId:expected=$destination:actual=${outletEdges.map { it.toNode }.sorted()}"
            if (outletEdges.size > 1) issues += "MULTIPLE_LAKE_OUTLETS:$lakeId:${outletEdges.map { it.id }.sorted()}"
        }
        authoritativeLakeByInflowSource.toSortedMap().forEach { (source, lakeId) ->
            val expectedLakeNode = "lake-node:$lakeId"
            if (graph.edges.none { it.fromNode == source && it.toNode == expectedLakeNode &&
                    it.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW })
                issues += "RIVER_BYPASSES_AUTHORITATIVE_LAKE:$source:$lakeId"
        }
        val outgoing = graph.edges.groupBy { it.fromNode }
        val indegree = graph.nodes.associateWith { 0 }.toMutableMap()
        graph.edges.filter { it.fromNode in indegree && it.toNode in indegree }.forEach { edge ->
            indegree[edge.toNode] = indegree.getValue(edge.toNode) + 1
        }
        val ready = java.util.PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        var visited = 0
        while (ready.isNotEmpty()) {
            val node = ready.remove(); visited++
            outgoing[node].orEmpty().forEach { edge ->
                if (edge.toNode !in indegree) return@forEach
                indegree[edge.toNode] = indegree.getValue(edge.toNode) - 1
                if (indegree.getValue(edge.toNode) == 0) ready += edge.toNode
            }
        }
        if (visited != graph.nodes.size) issues += "EFFECTIVE_DRAINAGE_CYCLE:${graph.nodes.filter { indegree[it]!! > 0 }.sorted()}"
        return RegionalLakeGraphValidation(issues.isEmpty(), issues)
    }
}
