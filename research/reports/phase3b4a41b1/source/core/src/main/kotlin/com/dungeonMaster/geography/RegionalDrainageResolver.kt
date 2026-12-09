package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max

/** Immutable result of routing all active L1 cells to explicit regional outlets. */
data class RegionalDrainageResult(
    val status: String,
    val downstream: IntArray,
    val conditionedElevationM: DoubleArray,
    val accumulationM3PerYear: DoubleArray,
    val terminalCells: Set<Int>,
    val riverCells: Set<Int>,
    val maximumConditioningM: Double,
    val nodeResidualM3PerYear: DoubleArray,
    val regionalResidualM3PerYear: Double,
    val message: String? = null,
    val conditioningMode: String = "FILL_ONLY",
    val fillMaximumConditioningM: Double = Double.NaN,
    val breachMaximumConditioningM: Double = Double.NaN
)

/** Research-only priority-flood drainage for every active child cell.
 * Mandatory receiver edges are accepted as parent-graph constraints and are never rewritten.
 */
object RegionalDrainageResolver {
    private data class FloodCell(val cell: Int, val elevation: Double) : Comparable<FloodCell> {
        override fun compareTo(other: FloodCell): Int = compareValuesBy(this, other, FloodCell::elevation, FloodCell::cell)
    }

    /** Resolve a complete D8 forest. Incoming transfer volumes are injected once at their declared cells. */
    fun resolve(
        width: Int,
        height: Int,
        elevationM: DoubleArray,
        localNetRunoffM3PerYear: DoubleArray,
        terminalCells: Set<Int>,
        mandatoryDownstream: Map<Int, Int> = emptyMap(),
        importedFlowM3PerYear: Map<Int, Double> = emptyMap(),
        riverThresholdM3PerYear: Double = 0.0,
        toleranceM3PerYear: Double = 1.0,
        maxConditioningM: Double = 100.0,
        routingAnchorByCell: IntArray? = null,
        expectedTerminalByCell: IntArray? = null
    ): RegionalDrainageResult {
        val count = width * height
        require(width > 0 && height > 0 && elevationM.size == count && localNetRunoffM3PerYear.size == count)
        require(elevationM.all { it.isFinite() } && localNetRunoffM3PerYear.all { it.isFinite() && it >= 0.0 }) {
            val invalid = localNetRunoffM3PerYear.indexOfFirst { !it.isFinite() || it < 0.0 }
            "Invalid local physical runoff at child $invalid: ${localNetRunoffM3PerYear.getOrNull(invalid)}"
        }
        require(riverThresholdM3PerYear >= 0.0 && toleranceM3PerYear >= 0.0 && maxConditioningM >= 0.0)
        if (routingAnchorByCell != null && (routingAnchorByCell.size != count ||
                routingAnchorByCell.indices.any { routingAnchorByCell[it] !in 0 until count || routingAnchorByCell[routingAnchorByCell[it]] != routingAnchorByCell[it] }))
            return failure(count, elevationM, "Invalid parent catchment anchor map")
        if (expectedTerminalByCell != null && (expectedTerminalByCell.size != count ||
                expectedTerminalByCell.any { it !in 0 until count }))
            return failure(count, elevationM, "Invalid authoritative destination map")
        if (terminalCells.isEmpty() || terminalCells.any { it !in 0 until count }) return failure(count, elevationM, "Missing or invalid terminal outlet")
        if (importedFlowM3PerYear.any { (cell, flow) -> cell !in 0 until count || !flow.isFinite() || flow < 0.0 })
            return failure(count, elevationM, "Invalid imported boundary flow")

        val downstream = IntArray(count) { -2 }
        terminalCells.forEach { downstream[it] = -1 }
        for ((from, to) in mandatoryDownstream) {
            if (from !in 0 until count || to !in 0 until count || from == to || !adjacent(from, to, width))
                return failure(count, elevationM, "Invalid mandatory edge $from->$to")
            if (from in terminalCells) return failure(count, elevationM, "Terminal cell $from cannot have a mandatory receiver")
            downstream[from] = to
        }
        val unresolvedMandatoryReceivers = mandatoryDownstream.values.filter { it !in mandatoryDownstream && it !in terminalCells }
        if (unresolvedMandatoryReceivers.isNotEmpty()) return failure(count, elevationM,
            "Mandatory topology ends before a declared outlet at ${unresolvedMandatoryReceivers.first()}")
        if (hasCycle(downstream)) return failure(count, elevationM, "Mandatory parent topology contains a cycle")

        var conditioned = elevationM.copyOf()
        // Respect fixed receiver edges on the declared surface. Conditioning raises upstream cells only.
        val mandatoryOrder = topologicalOrder(downstream) ?: return failure(count, elevationM, "Mandatory parent topology contains a cycle")
        for (index in mandatoryOrder.indices.reversed()) {
            val from = mandatoryOrder[index]; val to = downstream[from]
            if (to >= 0 && from in mandatoryDownstream) {
                conditioned[from] = max(conditioned[from], conditioned[to] + 0.01)
            }
        }

        val visited = BooleanArray(count)
        val queue = PriorityQueue<FloodCell>()
        terminalCells.sorted().forEach { visited[it] = true; queue += FloodCell(it, conditioned[it]) }
        routingAnchorByCell?.indices?.filter { routingAnchorByCell[it] == it }?.forEach { anchor ->
            if (!visited[anchor]) { visited[anchor] = true; queue += FloodCell(anchor, conditioned[anchor]) }
        }
        // Seed every fixed parent edge; the remaining terrain drains into this authoritative forest.
        if (routingAnchorByCell == null) {
            mandatoryDownstream.entries.sortedBy { it.key }.forEach { (from, _) ->
                if (!visited[from]) { visited[from] = true; queue += FloodCell(from, conditioned[from]) }
            }
        }
        while (queue.isNotEmpty()) {
            val current = queue.remove().cell
            val x = current % width; val y = current / width
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx; val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                val next = ny * width + nx
                if (visited[next]) continue
                if (routingAnchorByCell != null && routingAnchorByCell[next] != routingAnchorByCell[current] &&
                    (expectedTerminalByCell == null || expectedTerminalByCell[next] != expectedTerminalByCell[current])) continue
                visited[next] = true
                if (downstream[next] == -2) {
                    downstream[next] = current
                    // Priority-Flood fills only enough to create a non-uphill route to the visited frontier.
                    conditioned[next] = max(conditioned[next], conditioned[current] + 0.01)
                }
                queue += FloodCell(next, conditioned[next])
            }
        }
        if (visited.any { !it } || downstream.any { it == -2 }) {
            val unvisited = visited.indices.filter { !visited[it] }.take(8)
            val unresolved = downstream.indices.filter { downstream[it] == -2 }.take(8)
            return failure(count, conditioned,
                "Some active cells cannot reach an outlet; unvisited=$unvisited unresolved=$unresolved")
        }
        if (routingAnchorByCell != null) {
            fun terminalOf(start: Int): Int? {
                var at = start
                var steps = 0
                while (at in downstream.indices && steps++ <= count) {
                    val next = downstream[at]
                    if (next == -1) return at
                    if (next < 0) return null
                    at = next
                }
                return null
            }
            val anchorTerminal = HashMap<Int, Int?>()
            for (anchor in routingAnchorByCell.distinct()) {
                anchorTerminal[anchor] = terminalOf(anchor)
            }
            for (cell in downstream.indices) {
                val expected = anchorTerminal[routingAnchorByCell[cell]]
                val actual = terminalOf(cell)
                if (expected == null || actual != expected) return failureWithTopology(count, conditioned, downstream,
                    "Child source $cell (anchor ${routingAnchorByCell[cell]}) drains to $actual; expected $expected")
            }
            if (expectedTerminalByCell != null) for (cell in downstream.indices) {
                val actual = terminalOf(cell)
                val expected = expectedTerminalByCell[cell]
                if (actual != expected) return failureWithTopology(count, conditioned, downstream,
                    "Child source $cell drains to terminal $actual; authoritative parent destination is $expected")
            }
        }
        val fillMaximum = maxRaise(elevationM, conditioned)
        val breachCandidate = boundedBreachConditioning(elevationM, downstream, maxConditioningM)
        val breachMaximum = breachCandidate?.let { maxAbsoluteDelta(elevationM, it) } ?: Double.NaN
        var conditioningMode = "FILL_ONLY"
        if (breachCandidate != null && breachMaximum + 1e-9 < fillMaximum) {
            conditioned = breachCandidate
            conditioningMode = "BOUNDED_MIXED_BREACH"
        }
        val maximumConditioning = maxAbsoluteDelta(elevationM, conditioned)
        if (maximumConditioning > maxConditioningM) return RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", downstream,
            conditioned, DoubleArray(count), terminalCells, emptySet(), maximumConditioning, DoubleArray(count), Double.NaN,
            "Fill conditioning $fillMaximum m exceeds limit; bounded breach ${breachMaximum.takeIf { it.isFinite() } ?: "NOT_FEASIBLE_WITHIN_${maxConditioningM}m"} m; " +
                "selected conditioning $maximumConditioning m exceeds limit $maxConditioningM m",
            conditioningMode, fillMaximum, breachMaximum)
        if (hasCycle(downstream)) return failure(count, conditioned, "Resolved drainage contains a cycle")

        val order = topologicalOrder(downstream) ?: return failure(count, conditioned, "Topological accumulation failed")

        val accumulation = DoubleArray(count) { localNetRunoffM3PerYear[it] + (importedFlowM3PerYear[it] ?: 0.0) }
        val incoming = DoubleArray(count)
        val residual = DoubleArray(count)
        for (cell in order) {
            val to = downstream[cell]
            if (to >= 0) {
                accumulation[to] += accumulation[cell]
                incoming[to] += accumulation[cell]
            }
        }
        for (cell in 0 until count) {
            residual[cell] = incoming[cell] + localNetRunoffM3PerYear[cell] + (importedFlowM3PerYear[cell] ?: 0.0) - accumulation[cell]
            if (abs(residual[cell]) > toleranceM3PerYear) return RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", downstream, conditioned,
                accumulation, terminalCells, emptySet(), maxRaise(elevationM, conditioned), residual, Double.NaN,
                "Node balance failed at $cell: ${residual[cell]} m³/year")
        }
        val totalSources = localNetRunoffM3PerYear.sum() + importedFlowM3PerYear.values.sum()
        val outletFlow = terminalCells.sumOf { accumulation[it] }
        val regionalResidual = totalSources - outletFlow
        val maxConditioning = maximumConditioning
        val rivers = accumulation.indices.filterTo(sortedSetOf()) { accumulation[it] >= riverThresholdM3PerYear && accumulation[it] > 0.0 }
        if (abs(regionalResidual) > toleranceM3PerYear) return RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", downstream,
            conditioned, accumulation, terminalCells, rivers, maxConditioning, residual, regionalResidual,
            "Regional water balance residual $regionalResidual m³/year")
        return RegionalDrainageResult("PASS", downstream, conditioned, accumulation, terminalCells, rivers,
            maxConditioning, residual, regionalResidual, conditioningMode = conditioningMode,
            fillMaximumConditioningM = fillMaximum, breachMaximumConditioningM = breachMaximum)
    }

    private fun failure(size: Int, elevation: DoubleArray, reason: String) = RegionalDrainageResult(
        "UNSATISFIED_CONSTRAINTS", IntArray(size) { -2 }, elevation.copyOf(), DoubleArray(size), emptySet(), emptySet(),
        0.0, DoubleArray(size), Double.NaN, reason)

    private fun failureWithTopology(size: Int, elevation: DoubleArray, downstream: IntArray, reason: String) = RegionalDrainageResult(
        "UNSATISFIED_CONSTRAINTS", downstream.copyOf(), elevation.copyOf(), DoubleArray(size), emptySet(), emptySet(),
        0.0, DoubleArray(size), Double.NaN, reason)

    private fun adjacent(a: Int, b: Int, width: Int): Boolean {
        val dx = abs(a % width - b % width); val dy = abs(a / width - b / width)
        return dx <= 1 && dy <= 1 && (dx != 0 || dy != 0)
    }

    private fun topologicalOrder(downstream: IntArray): IntArray? {
        val indegree = IntArray(downstream.size)
        downstream.forEach { to -> if (to >= 0) indegree[to]++ }
        val ready = PriorityQueue<Int>(); indegree.indices.filter { indegree[it] == 0 }.forEach(ready::add)
        val order = IntArray(downstream.size); var count = 0
        while (ready.isNotEmpty()) {
            val from = ready.remove(); order[count++] = from
            val to = downstream[from]
            if (to >= 0 && --indegree[to] == 0) ready += to
        }
        return if (count == downstream.size) order else null
    }

    private fun hasCycle(downstream: IntArray): Boolean {
        val state = ByteArray(downstream.size)
        for (start in downstream.indices) {
            var at = start
            while (at >= 0 && at < downstream.size && state[at].toInt() == 0) {
                state[at] = 1
                at = downstream[at]
            }
            if (at >= 0 && at < downstream.size && state[at].toInt() == 1) return true
            at = start
            while (at >= 0 && at < downstream.size && state[at].toInt() == 1) {
                state[at] = 2
                at = downstream[at]
            }
        }
        return false
    }

    private fun maxRaise(original: DoubleArray, conditioned: DoubleArray): Double =
        original.indices.maxOfOrNull { conditioned[it] - original[it] } ?: 0.0

    private fun maxAbsoluteDelta(original: DoubleArray, conditioned: DoubleArray): Double =
        original.indices.maxOfOrNull { abs(conditioned[it] - original[it]) } ?: 0.0

    /** Find a minimum-maximum, destination-preserving fill/cut surface on a fixed acyclic D8 forest. */
    internal fun boundedBreachConditioning(original: DoubleArray, downstream: IntArray, maxDeviationM: Double): DoubleArray? {
        if (original.size != downstream.size || !maxDeviationM.isFinite() || maxDeviationM < 0.0 || hasCycle(downstream)) return null
        val order = topologicalOrder(downstream) ?: return null
        val parents = Array(original.size) { mutableListOf<Int>() }
        downstream.forEachIndexed { from, to -> if (to >= 0) parents[to] += from }
        val epsilon = 0.01
        fun feasible(limit: Double): DoubleArray? {
            val levels = original.copyOf()
            val forwardUpper = DoubleArray(original.size)
            for (cell in order) {
                val lower = original[cell] - limit
                var upper = original[cell] + limit
                parents[cell].forEach { parent -> upper = minOf(upper, levels[parent] - epsilon) }
                if (upper + 1e-9 < lower) return null
                levels[cell] = upper // the greatest feasible level leaves the most room for downstream cells
                forwardUpper[cell] = upper
            }
            for (cell in order.reversed()) {
                val to = downstream[cell]
                val required = if (to >= 0) levels[to] + epsilon else Double.NEGATIVE_INFINITY
                val lower = maxOf(original[cell] - limit, required)
                val upper = minOf(original[cell] + limit, forwardUpper[cell])
                if (lower > upper) return null
                levels[cell] = original[cell].coerceIn(lower, upper)
            }
            if (downstream.indices.any { from -> downstream[from] >= 0 && levels[from] + 1e-8 < levels[downstream[from]] + epsilon }) return null
            return levels
        }
        if (feasible(maxDeviationM) == null) return null
        var low = 0.0
        var high = maxDeviationM
        repeat(48) {
            val middle = (low + high) * 0.5
            if (feasible(middle) == null) low = middle else high = middle
        }
        return feasible(high)
    }
}
