package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.GeneratedWorld
import java.security.MessageDigest

/** Research adapter for the production single-receiver D8 graph. Cell identity is its row-major
 * parent index; terminal identity is always the resolved terminal node identity, never an index
 * ordering heuristic. Flux availability is explicit because lake cascade adjustments can change
 * effective discharge without changing the raster D8 edge. */
data class HydrologyNode(
    val id: String, val parentCell: Int?, val kind: Kind, val catchmentId: Int?,
    val terminalReceiverId: String?, val riverSegmentId: String?, val globalLakeId: String?,
    val localRunoffM3PerYear: Double = 0.0, val partitionAnchorCell: Int? = parentCell
) { enum class Kind { LAND, OCEAN_OUTLET, WORLD_BOUNDARY_OUTLET, LAKE, ENDOREIC_SINK } }
data class DirectedFlowEdge(val id: String, val from: String, val to: String, val fluxM3PerYear: Double?, val fluxStatus: String)
data class DrainageDestination(val id: String, val kind: HydrologyNode.Kind, val parentCell: Int?)
data class GlobalRiverSegment(val id: String, val sourceCell: Int, val cells: List<Int>, val terminalReceiverId: String)
data class GlobalLakeNode(val id: String, val cells: List<Int>, val endorheic: Boolean, val outletCell: Int,
                          val inflowM3PerYear: Double, val precipitationM3PerYear: Double,
                          val evaporationM3PerYear: Double, val infiltrationM3PerYear: Double,
                          val overflowM3PerYear: Double, val storageChangeM3PerYear: Double)
data class HydrologicalFlux(val edgeId: String, val m3PerYear: Double?, val status: String)
data class GraphIssue(val code: String, val subject: String, val detail: String)
data class GraphValidation(val valid: Boolean, val issues: List<GraphIssue>)
data class GlobalHydrologyGraph(val seed: Long, val size: Int, val nodes: Map<String, HydrologyNode>,
    val edges: List<DirectedFlowEdge>, val destinations: Map<String, DrainageDestination>,
    val riverSegments: List<GlobalRiverSegment>, val lakes: List<GlobalLakeNode>, val validation: GraphValidation)

data class RegionPartition(val id: String, val ownedParentCells: Set<Int>, val internalEdges: List<DirectedFlowEdge>,
    val incomingEdges: List<DirectedFlowEdge>, val outgoingEdges: List<DirectedFlowEdge>,
    val internalSources: List<String>, val internalTerminalReceivers: List<String>, val lakeIds: Set<String>,
    val catchmentIds: Set<Int>, val boundaryTransferIds: Set<String>)

object RegionGraphPartitioner {
    /** Canonical half-open physical ownership; the final row/column own the closed world remainder. */
    fun owner(x: Double, y: Double, worldExtent: Double, regionSize: Double): Pair<Int, Int> {
        require(x in 0.0..worldExtent && y in 0.0..worldExtent && regionSize > 0.0)
        val nx = kotlin.math.ceil(worldExtent / regionSize).toInt()
        val ix = if (x == worldExtent) nx - 1 else kotlin.math.floor(x / regionSize).toInt()
        val iy = if (y == worldExtent) nx - 1 else kotlin.math.floor(y / regionSize).toInt()
        return ix to iy
    }

    fun partitions(graph: GlobalHydrologyGraph, regionSizeM: Double, worldExtentM: Double = 350_000.0,
                   parentSpacingM: Double = worldExtentM / (graph.size - 1)): List<RegionPartition> {
        require(regionSizeM > 0 && worldExtentM > 0 && parentSpacingM > 0)
        val ownerByNode = graph.nodes.values.mapNotNull { n -> n.partitionAnchorCell?.let { cell ->
            val p = owner((cell % graph.size) * parentSpacingM, (cell / graph.size) * parentSpacingM, worldExtentM, regionSizeM)
            n.id to "${p.first},${p.second}"
        } }.toMap()
        val groups = ownerByNode.entries.groupBy({ it.value }, { it.key })
        val internalByRegion = groups.keys.associateWith { mutableListOf<DirectedFlowEdge>() }
        val incomingByRegion = groups.keys.associateWith { mutableListOf<DirectedFlowEdge>() }
        val outgoingByRegion = groups.keys.associateWith { mutableListOf<DirectedFlowEdge>() }
        for (edge in graph.edges) {
            val from = ownerByNode[edge.from]; val to = ownerByNode[edge.to]
            if (from != null && from == to) internalByRegion.getValue(from).add(edge)
            else {
                if (from != null) outgoingByRegion.getValue(from).add(edge)
                if (to != null) incomingByRegion.getValue(to).add(edge)
            }
        }
        return groups.toSortedMap().map { (regionId, ids) ->
            val owned = ids.mapNotNull { graph.nodes[it]?.parentCell }.toSet()
            val internal = internalByRegion.getValue(regionId).sortedBy { it.id }
            val incoming = incomingByRegion.getValue(regionId).sortedBy { it.id }
            val outgoing = outgoingByRegion.getValue(regionId).sortedBy { it.id }
            val transfers = (incoming + outgoing).map { edge -> edge.id }
            val lakeIds = ids.mapNotNull { graph.nodes[it]?.globalLakeId }.toMutableSet()
            graph.lakes.filter { lake -> lake.cells.any { it in owned } }.forEach { lakeIds += it.id }
            RegionPartition(regionId, owned, internal, incoming, outgoing,
                ids.filter { graph.nodes[it]?.localRunoffM3PerYear?.let { q -> q > 0 } == true }.sorted(),
                ids.filter { id -> graph.destinations.values.any { it.id == id } }.sorted(),
                lakeIds,
                ids.mapNotNull { graph.nodes[it]?.catchmentId }.toSet(), transfers.toSet())
        }
    }

    fun validateOwnership(graph: GlobalHydrologyGraph, partitions: List<RegionPartition>): GraphValidation {
        val issues = mutableListOf<GraphIssue>(); val cells = graph.nodes.values.mapNotNull { it.parentCell }
        val counts = partitions.flatMap { it.ownedParentCells }.groupingBy { it }.eachCount()
        cells.distinct().filter { counts[it] != 1 }.forEach { issues += GraphIssue("OWNERSHIP_COUNT", it.toString(), "count=${counts[it] ?: 0}") }
        val edgeRefs = graph.edges.map { it.id }.toSet()
        val boundaryOccurrences = partitions.flatMap { p -> (p.incomingEdges + p.outgoingEdges).map { p.id to it.id } }
        boundaryOccurrences.groupBy { it.second }.filterValues { it.size > 2 }.forEach { (id, v) -> issues += GraphIssue("DUPLICATE_TRANSFER", id, "occurrences=${v.size}") }
        boundaryOccurrences.filter { it.second !in edgeRefs }.forEach { issues += GraphIssue("UNKNOWN_TRANSFER", it.second, "edge absent from graph") }
        return GraphValidation(issues.isEmpty(), issues)
    }

    fun validateGraph(graph: GlobalHydrologyGraph): GraphValidation {
        val issues = graph.validation.issues.toMutableList()
        val expectedCells = (0 until graph.size * graph.size).toSet()
        val actualCells = graph.nodes.values.mapNotNull { it.parentCell }.toSet()
        (expectedCells - actualCells).forEach { issues += GraphIssue("MISSING_PARENT_CELL", it.toString(), "no graph node") }
        (actualCells - expectedCells).forEach { issues += GraphIssue("INVALID_PARENT_CELL", it.toString(), "outside ${graph.size}x${graph.size}") }
        val adjacency = graph.nodes.keys.associateWith { mutableListOf<String>() }
        graph.edges.forEach { edge ->
            if (edge.from !in graph.nodes || edge.to !in graph.nodes) issues += GraphIssue("INVALID_REFERENCE", edge.id, "${edge.from} -> ${edge.to}")
            else adjacency.getValue(edge.from).add(edge.to)
        }
        val state = HashMap<String, Int>()
        fun visit(node: String, trail: MutableList<String>) {
            when (state[node]) {
                1 -> { issues += GraphIssue("CYCLE", node, trail.joinToString(" -> ")); return }
                2 -> return
            }
            state[node] = 1; trail += node
            adjacency[node].orEmpty().forEach { if (state[it] != 2) visit(it, trail) }
            trail.removeAt(trail.lastIndex); state[node] = 2
        }
        graph.nodes.keys.forEach { if (state[it] == null) visit(it, mutableListOf()) }
        return GraphValidation(issues.isEmpty(), issues.distinct())
    }
}

internal object GlobalHydrologyGraphAdapter {
    internal fun resolveTerminal(downstream: IntArray, start: Int): Int? {
        if (start !in downstream.indices) return null
        val seen = HashSet<Int>(); var at = start
        while (true) {
            if (at !in downstream.indices || !seen.add(at)) return null
            val next = downstream[at]
            if (next == -1) return at
            if (next !in downstream.indices) return null
            at = next
        }
    }

    fun from(world: GeneratedWorld): GlobalHydrologyGraph =
        GlobalHydrologyGraphConstructor(world).build()

    fun canonicalHash(graph: GlobalHydrologyGraph): String {
        val text = buildString { append(graph.seed).append('|').append(graph.size)
            graph.nodes.toSortedMap().values.forEach { append('|').append(it) }
            graph.edges.sortedBy { it.id }.forEach { append('|').append(it) }
            graph.lakes.sortedBy { it.id }.forEach { append('|').append(it) }
        }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
