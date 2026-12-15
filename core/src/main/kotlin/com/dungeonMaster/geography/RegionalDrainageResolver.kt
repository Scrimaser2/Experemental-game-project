package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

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
    /** Resolve a complete D8 forest. Incoming transfer volumes are injected once at their declared cells. */
    fun resolve(input: RegionalDrainageResolutionInput): RegionalDrainageResult =
        RegionalDrainageResolution(input).resolve()

    /** Find a minimum-maximum, destination-preserving fill/cut surface on a fixed acyclic D8 forest. */
    internal fun boundedBreachConditioning(original: DoubleArray, downstream: IntArray, maxDeviationM: Double): DoubleArray? {
        return RegionalDrainageConditioning.boundedBreachConditioning(original, downstream, maxDeviationM)
    }
}
