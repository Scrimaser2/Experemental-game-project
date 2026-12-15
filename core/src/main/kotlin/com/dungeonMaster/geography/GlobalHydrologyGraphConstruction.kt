package com.dungeonMaster.geography

import com.dungeonMaster.generation.GeneratedWorld

/**
 * Memoized raster terminal resolution over the D8 downstream tree.
 * Unresolved cycles memoize to -1; the sentinel value is distinguished
 * from every valid cell index, and path compression writes the same end
 * value to every cell on the walked path. One instance per graph build.
 */
internal class RasterTerminalMemo(
    private val downstream: IntArray,
    private val cellCount: Int
) {
    private val memo = IntArray(cellCount) { Int.MIN_VALUE }

    fun terminal(start: Int): Int {
        if (memo[start] != Int.MIN_VALUE) return memo[start]
        val path = mutableListOf<Int>(); val seen = HashSet<Int>(); var at = start
        while (at >= 0 && at < cellCount && memo[at] == Int.MIN_VALUE && seen.add(at)) {
            path += at; at = downstream[at]
        }
        val end = when {
            at < 0 -> path.lastOrNull() ?: start
            at >= cellCount -> -1
            memo[at] == Int.MIN_VALUE -> -1 // unresolved cycle
            else -> memo[at]
        }
        path.forEach { memo[it] = end }; return end
    }
}

/**
 * Builds the historical (legacy-flow) global hydrology graph from a
 * generated world: cell nodes in raster order, D8 edges, endorheic sink
 * edges, lake ledger nodes and spill edges appended after the cell nodes,
 * then independent reference/cycle validation and river segments.
 * Single-use construction workspace owned by one `from` call.
 */
internal class GlobalHydrologyGraphConstructor(private val world: GeneratedWorld) {
    private val h = world.hydrology
    private val size = world.size
    private val seed = world.seed.value
    private val terminalMemo = RasterTerminalMemo(h.downstream, size * size)
    private val lakeByCell = IntArray(size * size) { -1 }
    private val lakeIds: List<String>
    private val segmentByCell = HashMap<Int, String>()
    private val nodes = linkedMapOf<String, HydrologyNode>()
    private val edges = mutableListOf<DirectedFlowEdge>()

    init {
        h.lakes.forEachIndexed { li, lake -> lake.cells.forEach { lakeByCell[it] = li } }
        lakeIds = h.lakes.mapIndexed { i, lake -> "lake:$seed:${lake.cells.minOrNull() ?: i}" }
        h.riverPaths.forEachIndexed { i, path -> path.forEach { segmentByCell.putIfAbsent(it, "segment:$seed:$i") } }
    }

    fun build(): GlobalHydrologyGraph {
        buildCellNodes()
        buildD8Edges()
        buildEndorheicSinkEdges()
        appendLakeNodes()
        val destinations = nodes.values.filter { it.kind in setOf(HydrologyNode.Kind.OCEAN_OUTLET, HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET, HydrologyNode.Kind.ENDOREIC_SINK) }
            .associate { it.id to DrainageDestination(it.id, it.kind, it.parentCell) }
        val lakes = h.lakes.mapIndexed { li, lake -> GlobalLakeNode(lakeIds[li], lake.cells.toList(), lake.endorheic, lake.outletCell,
            lake.inflowM3PerYear, lake.precipitationM3PerYear, lake.evaporationLossM3PerYear, lake.infiltrationLossM3PerYear,
            lake.overflowM3PerYear, lake.storageChangeM3PerYear) }
        val issues = validateReferencesAndCycles()
        val segments = h.riverPaths.mapIndexed { i, p -> val end = p.lastOrNull() ?: -1; GlobalRiverSegment("segment:$seed:$i", p.firstOrNull() ?: -1,
            p.toList(), if (end >= 0) "cell:${terminalMemo.terminal(end)}" else "unassigned:$i") }
        return GlobalHydrologyGraph(seed, size, nodes, edges, destinations, segments, lakes, GraphValidation(issues.isEmpty(), issues))
    }

    private fun buildCellNodes() {
        for (cell in 0 until size * size) {
            val id = "cell:$cell"; val lake = lakeByCell[cell].takeIf { it >= 0 }
            val land = world.fields.landMask[cell / size][cell % size]
            val outletKind = when { !land -> HydrologyNode.Kind.OCEAN_OUTLET; cell % size == 0 || cell % size == size - 1 || cell / size == 0 || cell / size == size - 1 -> HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET; else -> HydrologyNode.Kind.LAND }
            val t = terminalMemo.terminal(cell)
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
    }

    private fun buildD8Edges() {
        for (cell in 0 until size * size) {
            val d = h.downstream[cell]; if (d < 0) continue
            val fromLake = lakeByCell[cell]; val toLake = lakeByCell[d]
            val adjusted = fromLake >= 0 && h.lakes[fromLake].outletCell == cell || toLake >= 0 && h.cascadeTransfers.any { it.toBasinId == h.lakes[toLake].basinId }
            edges += DirectedFlowEdge("d8:$cell:$d", "cell:$cell", "cell:$d",
                if (adjusted) null else h.accumulation[cell].toDouble(), if (adjusted) "UNAVAILABLE_LAKE_CASCADE_ADJUSTMENT" else "DERIVED_D8_ACCUMULATION_FLOAT32")
        }
    }

    private fun buildEndorheicSinkEdges() {
        for (cell in 0 until size * size) {
            val lake = lakeByCell[cell]
            if (lake >= 0 && h.lakes[lake].endorheic && h.downstream[cell] < 0) {
                edges += DirectedFlowEdge("lake-sink:${lakeIds[lake]}:$cell", "cell:$cell", "lake-node:${lakeIds[lake]}",
                    null, "UNAVAILABLE_ENDOREIC_STORAGE_TRANSFER")
            }
        }
    }

    private fun appendLakeNodes() {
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
    }

    private fun validateReferencesAndCycles(): MutableList<GraphIssue> {
        val issues = mutableListOf<GraphIssue>()
        edges.forEach { if (it.from !in nodes || it.to !in nodes) issues += GraphIssue("INVALID_REFERENCE", it.id, "${it.from} -> ${it.to}") }
        for (cell in 0 until size * size) if (h.downstream[cell] >= size * size) issues += GraphIssue("INVALID_DOWNSTREAM", cell.toString(), h.downstream[cell].toString())
        // Validate cycles across all raster cells, including non-river land and valid sinks.
        val color = ByteArray(size * size)
        for (i in color.indices) if (color[i].toInt() == 0) visitCycle(start = i, color = color, issues = issues)
        return issues
    }

    private fun visitCycle(start: Int, color: ByteArray, issues: MutableList<GraphIssue>) {
        var cur = start; val trail = mutableListOf<Int>(); val position = HashMap<Int, Int>()
        while (cur in 0 until size * size) {
            val previous = position[cur]
            if (previous != null) { issues += GraphIssue("CYCLE", cur.toString(), "cycle length=${trail.size - previous}"); break }
            if (color[cur].toInt() != 0) break
            position[cur] = trail.size; trail += cur; color[cur] = 1; cur = h.downstream[cur]
        }
        trail.forEach { color[it] = 2 }
    }
}
