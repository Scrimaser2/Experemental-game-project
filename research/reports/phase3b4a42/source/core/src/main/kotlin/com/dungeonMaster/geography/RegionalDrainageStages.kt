package com.dungeonMaster.geography

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max

/** Deterministic forest traversal shared by mandatory-edge checks and final accumulation. */
internal object RegionalDrainageTopology {
    fun topologicalOrder(downstream: IntArray): IntArray? {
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

    fun hasCycle(downstream: IntArray): Boolean {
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
}

/** Terrain conditioning policy for an already constrained and acyclic drainage forest. */
internal object RegionalDrainageConditioning {
    fun maxRaise(original: DoubleArray, conditioned: DoubleArray): Double =
        original.indices.maxOfOrNull { conditioned[it] - original[it] } ?: 0.0

    fun maxAbsoluteDelta(original: DoubleArray, conditioned: DoubleArray): Double =
        original.indices.maxOfOrNull { abs(conditioned[it] - original[it]) } ?: 0.0

    /** Find a minimum-maximum, destination-preserving fill/cut surface on a fixed acyclic D8 forest. */
    fun boundedBreachConditioning(original: DoubleArray, downstream: IntArray, maxDeviationM: Double): DoubleArray? {
        if (original.size != downstream.size || !maxDeviationM.isFinite() || maxDeviationM < 0.0 ||
            RegionalDrainageTopology.hasCycle(downstream)) return null
        val order = RegionalDrainageTopology.topologicalOrder(downstream) ?: return null
        val parents = Array(original.size) { mutableListOf<Int>() }
        downstream.forEachIndexed { from, to -> if (to >= 0) parents[to] += from }
        return RegionalBreachSurfaceSearch(original, downstream, maxDeviationM, order, parents).minimumDeviationSurface()
    }
}

/** Searches the bounded surface limit while preserving the original topological passes. */
private class RegionalBreachSurfaceSearch(
    private val original: DoubleArray,
    private val downstream: IntArray,
    private val maxDeviationM: Double,
    private val order: IntArray,
    private val parents: Array<MutableList<Int>>
) {
    private val epsilon = 0.01

    fun minimumDeviationSurface(): DoubleArray? {
        if (feasible(maxDeviationM) == null) return null
        var low = 0.0
        var high = maxDeviationM
        repeat(48) {
            val middle = (low + high) * 0.5
            if (feasible(middle) == null) low = middle else high = middle
        }
        return feasible(high)
    }

    private fun feasible(limit: Double): DoubleArray? {
        val levels = original.copyOf()
        val forwardUpper = forwardUpperSurface(limit, levels) ?: return null
        if (!lowerSurface(limit, levels, forwardUpper)) return null
        if (hasInvalidDownstreamSlope(levels)) return null
        return levels
    }

    private fun forwardUpperSurface(limit: Double, levels: DoubleArray): DoubleArray? {
        val forwardUpper = DoubleArray(original.size)
        for (cell in order) {
            val lower = original[cell] - limit
            var upper = original[cell] + limit
            parents[cell].forEach { parent -> upper = minOf(upper, levels[parent] - epsilon) }
            if (upper + 1e-9 < lower) return null
            levels[cell] = upper // the greatest feasible level leaves the most room for downstream cells
            forwardUpper[cell] = upper
        }
        return forwardUpper
    }

    private fun lowerSurface(limit: Double, levels: DoubleArray, forwardUpper: DoubleArray): Boolean {
        for (cell in order.reversed()) {
            val to = downstream[cell]
            val required = if (to >= 0) levels[to] + epsilon else Double.NEGATIVE_INFINITY
            val lower = maxOf(original[cell] - limit, required)
            val upper = minOf(original[cell] + limit, forwardUpper[cell])
            if (lower > upper) return false
            levels[cell] = original[cell].coerceIn(lower, upper)
        }
        return true
    }

    private fun hasInvalidDownstreamSlope(levels: DoubleArray): Boolean =
        downstream.indices.any { from ->
            downstream[from] >= 0 && levels[from] + 1e-8 < levels[downstream[from]] + epsilon
        }
}

internal data class RegionalDrainageAccumulation(
    val accumulationM3PerYear: DoubleArray,
    val incomingM3PerYear: DoubleArray
)

/** Accumulates physical local and imported sources in the established topological order. */
internal object RegionalDrainageFlowAccumulation {
    fun calculate(
        downstream: IntArray,
        order: IntArray,
        localNetRunoffM3PerYear: DoubleArray,
        importedFlowM3PerYear: Map<Int, Double>
    ): RegionalDrainageAccumulation {
        val accumulation = DoubleArray(downstream.size) {
            localNetRunoffM3PerYear[it] + (importedFlowM3PerYear[it] ?: 0.0)
        }
        val incoming = DoubleArray(downstream.size)
        for (cell in order) {
            val to = downstream[cell]
            if (to >= 0) {
                accumulation[to] += accumulation[cell]
                incoming[to] += accumulation[cell]
            }
        }
        return RegionalDrainageAccumulation(accumulation, incoming)
    }
}
