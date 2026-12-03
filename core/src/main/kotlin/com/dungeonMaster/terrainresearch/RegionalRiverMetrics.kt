package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import kotlin.math.sqrt

/** Connectivity and geometry metrics derived from the resolved physical drainage graph. */
data class RegionalRiverMetrics(
    val thresholdM3PerYear: Double,
    val riverCells: Int,
    val riverEdges: Int,
    val physicalRiverLengthM: Double,
    val connectedComponents: Int,
    val confluences: Int,
    val newTributaryComponents: Int,
    val newTributaryCells: Int,
    val newTributaryLengthM: Double,
    val newTributaryCellIds: Set<Int>
)

object RegionalRiverMetricsResolver {
    fun resolve(
        width: Int,
        height: Int,
        cellSizeM: Double,
        downstream: IntArray,
        accumulationM3PerYear: DoubleArray,
        inheritedRiverCells: Set<Int>,
        thresholdM3PerYear: Double
    ): RegionalRiverMetrics {
        require(width > 0 && height > 0 && downstream.size == width * height && accumulationM3PerYear.size == downstream.size)
        require(cellSizeM > 0.0 && thresholdM3PerYear >= 0.0)
        require(accumulationM3PerYear.all { it.isFinite() && it >= 0.0 })
        require(inheritedRiverCells.all { it in downstream.indices })

        val river = BooleanArray(downstream.size) { accumulationM3PerYear[it] > 0.0 && accumulationM3PerYear[it] >= thresholdM3PerYear }
        val adjacency = Array(downstream.size) { mutableListOf<Int>() }
        val indegree = IntArray(downstream.size)
        val riverEdges = mutableListOf<Pair<Int, Int>>()
        var totalLength = 0.0
        for (from in downstream.indices) {
            val to = downstream[from]
            require(to == -1 || to in downstream.indices) { "Invalid downstream reference $from->$to" }
            if (to >= 0) {
                val dx = kotlin.math.abs(from % width - to % width)
                val dy = kotlin.math.abs(from / width - to / width)
                require(dx <= 1 && dy <= 1 && dx + dy > 0) { "Non-D8 river edge $from->$to" }
            }
            if (river[from] && to >= 0 && river[to]) {
                riverEdges += from to to
                adjacency[from] += to
                adjacency[to] += from
                indegree[to]++
                val dx = kotlin.math.abs(from % width - to % width)
                val dy = kotlin.math.abs(from / width - to / width)
                totalLength += cellSizeM * if (dx != 0 && dy != 0) sqrt(2.0) else 1.0
            }
        }
        val components = componentCount(river, adjacency)
        var newComponentCount = 0
        var newCellCount = 0
        var newLength = 0.0
        val newTributaryCellIds = linkedSetOf<Int>()
        val seenNew = BooleanArray(downstream.size)
        for (start in downstream.indices) {
            if (!river[start] || start in inheritedRiverCells || seenNew[start]) continue
            val queue = ArrayDeque<Int>()
            val component = linkedSetOf<Int>()
            queue.add(start); seenNew[start] = true
            while (queue.isNotEmpty()) {
                val cell = queue.removeFirst(); component += cell
                adjacency[cell].forEach { next ->
                    if (river[next] && next !in inheritedRiverCells && !seenNew[next]) {
                        seenNew[next] = true; queue.add(next)
                    }
                }
            }
            val touchesInherited = component.any { cell -> adjacency[cell].any { it in inheritedRiverCells && river[it] } }
            val componentLength = riverEdges.asSequence()
                .filter { (a, b) -> a in component || b in component }
                .sumOf { (a, b) ->
                    val dx = kotlin.math.abs(a % width - b % width)
                    val dy = kotlin.math.abs(a / width - b / width)
                    cellSizeM * if (dx != 0 && dy != 0) sqrt(2.0) else 1.0
                }
            // A lone high-flow terminal has no river edge and cannot be a tributary.
            if (touchesInherited && componentLength > 0.0) {
                newComponentCount++
                newCellCount += component.size
                newLength += componentLength
                newTributaryCellIds += component
            }
        }
        return RegionalRiverMetrics(thresholdM3PerYear, river.count { it }, riverEdges.size, totalLength,
            components, indegree.count { it >= 2 }, newComponentCount, newCellCount, newLength, newTributaryCellIds)
    }

    private fun componentCount(river: BooleanArray, adjacency: Array<MutableList<Int>>): Int {
        val seen = BooleanArray(river.size)
        var components = 0
        for (start in river.indices) {
            if (!river[start] || seen[start]) continue
            components++
            val queue = ArrayDeque<Int>()
            seen[start] = true; queue.add(start)
            while (queue.isNotEmpty()) {
                adjacency[queue.removeFirst()].forEach { next ->
                    if (river[next] && !seen[next]) { seen[next] = true; queue.add(next) }
                }
            }
        }
        return components
    }
}
