package com.dungeonMaster.generation

import java.util.PriorityQueue

/** Upstream-before-downstream order for a directed basin graph. */
internal object CascadeTopology {
    fun topologicalOrder(spillElevationMeters: FloatArray, receiverById: IntArray): IntArray {
        require(spillElevationMeters.size == receiverById.size)
        val indegree = IntArray(receiverById.size)
        receiverById.forEachIndexed { from, to ->
            require(to == -1 || to in receiverById.indices) { "Invalid basin receiver $to for basin $from" }
            if (to >= 0) indegree[to]++
        }
        val ready = PriorityQueue<Int>(compareByDescending<Int> { spillElevationMeters[it] }.thenBy { it })
        indegree.indices.filterTo(ready) { indegree[it] == 0 }
        val result = IntArray(receiverById.size)
        var count = 0
        while (ready.isNotEmpty()) {
            val from = ready.remove()
            result[count++] = from
            val to = receiverById[from]
            if (to >= 0 && --indegree[to] == 0) ready += to
        }
        check(count == result.size) { "Cycle in basin transfer graph" }
        return result
    }
}

internal data class CascadeAdjustmentTransfer(
    val fromBasinId: Int,
    val toBasinId: Int,
    val adjustmentM3PerYear: Double,
    val appliedM3PerYear: Double
) {
    val conservationErrorM3PerYear get() = adjustmentM3PerYear - appliedM3PerYear
}

/** Carries lake-flow corrections through downstream basins, including basins that stayed dry. */
internal class CascadeFlowRouter(spillElevationMeters: FloatArray, private val receiverById: IntArray) {
    private val pendingAdjustments = DoubleArray(receiverById.size)
    val topologicalOrder: IntArray = CascadeTopology.topologicalOrder(spillElevationMeters, receiverById)

    fun takeIncomingAdjustment(basinId: Int): Double {
        val value = pendingAdjustments[basinId]
        pendingAdjustments[basinId] = 0.0
        return value
    }

    fun forward(fromBasinId: Int, adjustmentM3PerYear: Double): CascadeAdjustmentTransfer? {
        val toBasinId = receiverById[fromBasinId]
        if (toBasinId < 0 || adjustmentM3PerYear == 0.0) return null
        pendingAdjustments[toBasinId] += adjustmentM3PerYear
        return CascadeAdjustmentTransfer(fromBasinId, toBasinId, adjustmentM3PerYear, adjustmentM3PerYear)
    }
}
