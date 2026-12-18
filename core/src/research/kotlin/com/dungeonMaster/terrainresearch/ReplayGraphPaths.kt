package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalLakeEdgeKind
import com.dungeonMaster.geography.RegionalLakeGraph
import com.dungeonMaster.geography.RegionalTerrainResult

internal fun canonicalLakeCascadeIdentity(
    edgeId: String,
    downstreamLakeId: String?,
    graphEdgeIdCount: Int,
    destinationNodeExists: Boolean
): String? = downstreamLakeId?.takeIf {
    edgeId.isNotBlank() && graphEdgeIdCount == 1 && destinationNodeExists
}?.let { edgeId }

/** Reachability queries over authoritative regional lake graphs. */
internal object ReplayGraphPaths {
    fun graphHasPath(graph: RegionalLakeGraph, startNode: String, targetNode: String): Boolean {
        if (startNode == targetNode) return true
        val outgoing = graph.edges.groupBy { it.fromNode }
        val seen = hashSetOf(startNode)
        val queue = ArrayDeque<String>()
        queue += startNode
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            for (edge in outgoing[node].orEmpty()) {
                if (edge.toNode == targetNode) return true
                if (seen.add(edge.toNode)) queue += edge.toNode
            }
        }
        return false
    }

    fun graphHasPathAcrossRegions(
        results: Collection<RegionalTerrainResult>,
        startNode: String,
        targetNode: String
    ): Boolean {
        if (startNode == targetNode) return true
        val outgoing = results.flatMap { result ->
            result.regionalLakeGraph?.edges.orEmpty()
                .filter { it.kind != RegionalLakeEdgeKind.LAKE_CASCADE }
                .map { edge ->
                    fun qualify(node: String) = if (node.startsWith("cell:")) "${result.region}:$node" else node
                    qualify(edge.fromNode) to qualify(edge.toNode)
                }
        }.groupBy({ it.first }, { it.second })
        val seen = hashSetOf(startNode)
        val queue = ArrayDeque<String>()
        queue += startNode
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            for (next in outgoing[node].orEmpty()) {
                if (next == targetNode) return true
                if (seen.add(next)) queue += next
            }
        }
        return false
    }
}
