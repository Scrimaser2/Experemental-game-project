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

    fun from(world: GeneratedWorld): GlobalHydrologyGraph {
        val h = world.hydrology; val size = world.size; val seed = world.seed.value
        val terminalMemo = IntArray(size * size) { Int.MIN_VALUE }
        fun terminal(start: Int): Int {
            if (terminalMemo[start] != Int.MIN_VALUE) return terminalMemo[start]
            val path = mutableListOf<Int>(); val seen = HashSet<Int>(); var at = start
            while (at >= 0 && at < size * size && terminalMemo[at] == Int.MIN_VALUE && seen.add(at)) {
                path += at; at = h.downstream[at]
            }
            val end = when {
                at < 0 -> path.lastOrNull() ?: start
                at >= size * size -> -1
                terminalMemo[at] == Int.MIN_VALUE -> -1 // unresolved cycle
                else -> terminalMemo[at]
            }
            path.forEach { terminalMemo[it] = end }; return end
        }
        val lakeByCell = IntArray(size * size) { -1 }
        h.lakes.forEachIndexed { li, lake -> lake.cells.forEach { lakeByCell[it] = li } }
        val lakeIds = h.lakes.mapIndexed { i, lake -> "lake:$seed:${lake.cells.minOrNull() ?: i}" }
        val segmentByCell = HashMap<Int, String>()
        h.riverPaths.forEachIndexed { i, path -> path.forEach { segmentByCell.putIfAbsent(it, "segment:$seed:$i") } }
        val nodes = linkedMapOf<String, HydrologyNode>()
        for (cell in 0 until size * size) {
            val id = "cell:$cell"; val lake = lakeByCell[cell].takeIf { it >= 0 }
            val land = world.fields.landMask[cell / size][cell % size]
            val outletKind = when { !land -> HydrologyNode.Kind.OCEAN_OUTLET; cell % size == 0 || cell % size == size - 1 || cell / size == 0 || cell / size == size - 1 -> HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET; else -> HydrologyNode.Kind.LAND }
            val t = terminal(cell)
            val terminalLake = lakeByCell.getOrNull(t)?.takeIf { it >= 0 }
            val terminalId = when {
                t >= 0 && terminalLake != null && h.lakes[terminalLake].endorheic -> "lake-node:${lakeIds[terminalLake]}"
                t >= 0 -> "cell:$t"
                else -> "unassigned:$cell"
            }
            nodes[id] = HydrologyNode(id, cell, if (lake != null) HydrologyNode.Kind.LAKE else outletKind,
                h.watershedIds[cell].takeIf { it >= 0 }, terminalId, segmentByCell[cell], lake?.let { lakeIds[it] },
                h.localRunoffM3PerYear[cell].toDouble())
        }
        val edges = mutableListOf<DirectedFlowEdge>()
        for (cell in 0 until size * size) {
            val d = h.downstream[cell]; if (d < 0) continue
            val fromLake = lakeByCell[cell]; val toLake = lakeByCell[d]
            val adjusted = fromLake >= 0 && h.lakes[fromLake].outletCell == cell || toLake >= 0 && h.cascadeTransfers.any { it.toBasinId == h.lakes[toLake].basinId }
            edges += DirectedFlowEdge("d8:$cell:$d", "cell:$cell", "cell:$d",
                if (adjusted) null else h.accumulation[cell].toDouble(), if (adjusted) "UNAVAILABLE_LAKE_CASCADE_ADJUSTMENT" else "DERIVED_D8_ACCUMULATION_FLOAT32")
        }
        for (cell in 0 until size * size) {
            val lake = lakeByCell[cell]
            if (lake >= 0 && h.lakes[lake].endorheic && h.downstream[cell] < 0) {
                edges += DirectedFlowEdge("lake-sink:${lakeIds[lake]}:$cell", "cell:$cell", "lake-node:${lakeIds[lake]}",
                    null, "UNAVAILABLE_ENDOREIC_STORAGE_TRANSFER")
            }
        }
        h.lakes.forEachIndexed { li, lake ->
            val lakeNode = "lake-node:${lakeIds[li]}"
            // Lake nodes retain model ledger fields; no raster edges are redirected, avoiding duplicate water counting.
            nodes[lakeNode] = HydrologyNode(lakeNode, null, if (lake.endorheic) HydrologyNode.Kind.ENDOREIC_SINK else HydrologyNode.Kind.LAKE,
                null, if (lake.endorheic) lakeNode else "cell:${lake.outletCell}", null, lakeIds[li], partitionAnchorCell=lake.outletCell.takeIf { it in 0 until size * size })
            if (!lake.endorheic && lake.outletCell in 0 until size * size) {
                edges += DirectedFlowEdge("lake-spill:${lakeIds[li]}", lakeNode, "cell:${lake.outletCell}",
                    lake.overflowM3PerYear, "PRODUCTION_LAKE_OVERFLOW_LEDGER")
            }
        }
        val destinations = nodes.values.filter { it.kind in setOf(HydrologyNode.Kind.OCEAN_OUTLET, HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET, HydrologyNode.Kind.ENDOREIC_SINK) }
            .associate { it.id to DrainageDestination(it.id, it.kind, it.parentCell) }
        val lakes = h.lakes.mapIndexed { li, lake -> GlobalLakeNode(lakeIds[li], lake.cells.toList(), lake.endorheic, lake.outletCell,
            lake.inflowM3PerYear, lake.precipitationM3PerYear, lake.evaporationLossM3PerYear, lake.infiltrationLossM3PerYear,
            lake.overflowM3PerYear, lake.storageChangeM3PerYear) }
        val issues = mutableListOf<GraphIssue>()
        edges.forEach { if (it.from !in nodes || it.to !in nodes) issues += GraphIssue("INVALID_REFERENCE", it.id, "${it.from} -> ${it.to}") }
        for (cell in 0 until size * size) if (h.downstream[cell] >= size * size) issues += GraphIssue("INVALID_DOWNSTREAM", cell.toString(), h.downstream[cell].toString())
        // Validate cycles across all raster cells, including non-river land and valid sinks.
        val color = ByteArray(size * size)
        fun visit(start: Int) { var cur = start; val trail = mutableListOf<Int>(); val position = HashMap<Int, Int>()
            while (cur in 0 until size * size) {
                val previous = position[cur]
                if (previous != null) { issues += GraphIssue("CYCLE", cur.toString(), "cycle length=${trail.size - previous}"); break }
                if (color[cur].toInt() != 0) break
                position[cur] = trail.size; trail += cur; color[cur] = 1; cur = h.downstream[cur]
            }
            trail.forEach { color[it] = 2 }
        }
        for (i in color.indices) if (color[i].toInt() == 0) visit(i)
        val segments = h.riverPaths.mapIndexed { i, p -> val end = p.lastOrNull() ?: -1; GlobalRiverSegment("segment:$seed:$i", p.firstOrNull() ?: -1,
            p.toList(), if (end >= 0) "cell:${terminal(end)}" else "unassigned:$i") }
        return GlobalHydrologyGraph(seed, size, nodes, edges, destinations, segments, lakes, GraphValidation(issues.isEmpty(), issues))
    }

    fun canonicalHash(graph: GlobalHydrologyGraph): String {
        val text = buildString { append(graph.seed).append('|').append(graph.size)
            graph.nodes.toSortedMap().values.forEach { append('|').append(it) }
            graph.edges.sortedBy { it.id }.forEach { append('|').append(it) }
            graph.lakes.sortedBy { it.id }.forEach { append('|').append(it) }
        }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
