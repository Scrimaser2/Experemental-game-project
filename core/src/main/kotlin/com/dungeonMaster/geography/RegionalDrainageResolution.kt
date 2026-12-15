package com.dungeonMaster.geography

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max

/** Raster geometry and elevation authority for one regional drainage solve (borrowed arrays, never mutated). */
data class RegionalDrainageTerrainInput(
    val width: Int,
    val height: Int,
    val elevationM: DoubleArray
)

/** Local runoff plus optional imported flow injected once at declared cells. */
data class RegionalDrainageFlowSources(
    val localNetRunoffM3PerYear: DoubleArray,
    val importedFlowM3PerYear: Map<Int, Double> = emptyMap()
)

/** Terminal/mandatory constraints, river threshold, tolerance and conditioning budget, with optional routing anchors. */
data class RegionalDrainageConstraints(
    val terminalCells: Set<Int>,
    val mandatoryDownstream: Map<Int, Int> = emptyMap(),
    val riverThresholdM3PerYear: Double = 0.0,
    val toleranceM3PerYear: Double = 1.0,
    val maxConditioningM: Double = 100.0,
    val routingAnchorByCell: IntArray? = null,
    val expectedTerminalByCell: IntArray? = null
)

/** Complete input contract for [RegionalDrainageResolver.resolve]. */
data class RegionalDrainageResolutionInput(
    val terrain: RegionalDrainageTerrainInput,
    val sources: RegionalDrainageFlowSources,
    val constraints: RegionalDrainageConstraints
)

/** Owns one regional drainage solve and publishes failure state at the established stage boundary. */
internal class RegionalDrainageResolution(private val input: RegionalDrainageResolutionInput) {
    private val width = input.terrain.width
    private val height = input.terrain.height
    private val elevationM = input.terrain.elevationM
    private val localRunoff = input.sources.localNetRunoffM3PerYear
    private val importedFlow = input.sources.importedFlowM3PerYear
    private val constraints = input.constraints
    private val count = width * height

    fun resolve(): RegionalDrainageResult {
        validatePhysicalInput()
        validateConfiguration()
        validateOptionalInputs()?.let { return it }
        val downstream = mandatoryDownstream()
        validateMandatoryEdges(downstream)?.let { return it }
        val conditioned = conditionMandatoryEdges(downstream)
            ?: return failure(count, elevationM, "Mandatory parent topology contains a cycle")
        val flooded = priorityFlood(downstream, conditioned)
        flooded.failure?.let { return it }
        validateAuthoritativeDestinations(flooded.downstream)?.let { return it }
        val selected = selectConditioning(flooded.downstream, flooded.conditioned)
        selected.failure?.let { return it }
        return accumulate(flooded.downstream, selected)
    }

    private fun validatePhysicalInput() {
        require(width > 0 && height > 0 && elevationM.size == count && localRunoff.size == count)
        require(elevationM.all { it.isFinite() } && localRunoff.all { it.isFinite() && it >= 0.0 }) {
            val invalid = localRunoff.indexOfFirst { !it.isFinite() || it < 0.0 }
            "Invalid local physical runoff at child $invalid: ${localRunoff.getOrNull(invalid)}"
        }
    }

    private fun validateConfiguration() {
        require(constraints.riverThresholdM3PerYear >= 0.0 && constraints.toleranceM3PerYear >= 0.0 &&
            constraints.maxConditioningM >= 0.0)
    }

    private fun validateOptionalInputs(): RegionalDrainageResult? {
        val anchors = constraints.routingAnchorByCell
        if (anchors != null && (anchors.size != count || anchors.indices.any {
                anchors[it] !in 0 until count || anchors[anchors[it]] != anchors[it]
            })) return failure(count, elevationM, "Invalid parent catchment anchor map")
        val expected = constraints.expectedTerminalByCell
        if (expected != null && (expected.size != count || expected.any { it !in 0 until count }))
            return failure(count, elevationM, "Invalid authoritative destination map")
        if (constraints.terminalCells.isEmpty() || constraints.terminalCells.any { it !in 0 until count })
            return failure(count, elevationM, "Missing or invalid terminal outlet")
        if (importedFlow.any { (cell, flow) -> cell !in 0 until count || !flow.isFinite() || flow < 0.0 })
            return failure(count, elevationM, "Invalid imported boundary flow")
        return null
    }

    private fun mandatoryDownstream(): IntArray = IntArray(count) { -2 }.also { downstream ->
        constraints.terminalCells.forEach { downstream[it] = -1 }
    }

    private fun validateMandatoryEdges(downstream: IntArray): RegionalDrainageResult? {
        for ((from, to) in constraints.mandatoryDownstream) {
            if (from !in 0 until count || to !in 0 until count || from == to || !adjacent(from, to))
                return failure(count, elevationM, "Invalid mandatory edge $from->$to")
            if (from in constraints.terminalCells)
                return failure(count, elevationM, "Terminal cell $from cannot have a mandatory receiver")
            downstream[from] = to
        }
        val unresolved = constraints.mandatoryDownstream.values.filter {
            it !in constraints.mandatoryDownstream && it !in constraints.terminalCells
        }
        if (unresolved.isNotEmpty()) return failure(count, elevationM,
            "Mandatory topology ends before a declared outlet at ${unresolved.first()}")
        if (RegionalDrainageTopology.hasCycle(downstream))
            return failure(count, elevationM, "Mandatory parent topology contains a cycle")
        return null
    }

    private fun conditionMandatoryEdges(downstream: IntArray): DoubleArray? {
        val conditioned = elevationM.copyOf()
        val order = RegionalDrainageTopology.topologicalOrder(downstream) ?: return null
        for (index in order.indices.reversed()) {
            val from = order[index]
            val to = downstream[from]
            if (to >= 0 && from in constraints.mandatoryDownstream)
                conditioned[from] = max(conditioned[from], conditioned[to] + 0.01)
        }
        return conditioned
    }

    private fun priorityFlood(downstream: IntArray, initialConditioned: DoubleArray): FloodResult {
        val conditioned = initialConditioned
        val visited = BooleanArray(count)
        val queue = PriorityQueue<FloodCell>()
        constraints.terminalCells.sorted().forEach { visited[it] = true; queue += FloodCell(it, conditioned[it]) }
        val anchors = constraints.routingAnchorByCell
        anchors?.indices?.filter { anchors[it] == it }?.forEach { anchor ->
            if (!visited[anchor]) { visited[anchor] = true; queue += FloodCell(anchor, conditioned[anchor]) }
        }
        if (anchors == null) {
            constraints.mandatoryDownstream.entries.sortedBy { it.key }.forEach { (from, _) ->
                if (!visited[from]) { visited[from] = true; queue += FloodCell(from, conditioned[from]) }
            }
        }
        while (queue.isNotEmpty()) {
            val current = queue.remove().cell
            visitFloodNeighbors(current, visited, downstream, conditioned, queue)
        }
        if (visited.any { !it } || downstream.any { it == -2 }) {
            val unvisited = visited.indices.filter { !visited[it] }.take(8)
            val unresolved = downstream.indices.filter { downstream[it] == -2 }.take(8)
            return FloodResult(downstream, conditioned, failure(count, conditioned,
                "Some active cells cannot reach an outlet; unvisited=$unvisited unresolved=$unresolved"))
        }
        return FloodResult(downstream, conditioned)
    }

    private fun visitFloodNeighbors(
        current: Int,
        visited: BooleanArray,
        downstream: IntArray,
        conditioned: DoubleArray,
        queue: PriorityQueue<FloodCell>
    ) {
        val x = current % width
        val y = current / width
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val nx = x + dx
            val ny = y + dy
            if (nx !in 0 until width || ny !in 0 until height) continue
            val next = ny * width + nx
            visitFloodNeighbor(current, next, visited, downstream, conditioned, queue)
        }
    }

    private fun visitFloodNeighbor(
        current: Int,
        next: Int,
        visited: BooleanArray,
        downstream: IntArray,
        conditioned: DoubleArray,
        queue: PriorityQueue<FloodCell>
    ) {
        if (visited[next] || !sameDestinationZone(next, current)) return
        visited[next] = true
        if (downstream[next] == -2) {
            downstream[next] = current
            // Priority-Flood fills only enough to create a non-uphill route to the visited frontier.
            conditioned[next] = max(conditioned[next], conditioned[current] + 0.01)
        }
        queue += FloodCell(next, conditioned[next])
    }

    private fun sameDestinationZone(next: Int, current: Int): Boolean {
        val anchors = constraints.routingAnchorByCell ?: return true
        val expected = constraints.expectedTerminalByCell
        return anchors[next] == anchors[current] ||
            (expected != null && expected[next] == expected[current])
    }

    private fun validateAuthoritativeDestinations(downstream: IntArray): RegionalDrainageResult? {
        val anchors = constraints.routingAnchorByCell ?: return null
        fun terminalOf(start: Int): Int? = terminalOf(start, downstream)
        val anchorTerminal = HashMap<Int, Int?>()
        for (anchor in anchors.distinct()) anchorTerminal[anchor] = terminalOf(anchor)
        for (cell in downstream.indices) {
            val expected = anchorTerminal[anchors[cell]]
            val actual = terminalOf(cell)
            if (expected == null || actual != expected) return failureWithTopology(count, elevationM, downstream,
                "Child source $cell (anchor ${anchors[cell]}) drains to $actual; expected $expected")
        }
        val expectedByCell = constraints.expectedTerminalByCell ?: return null
        for (cell in downstream.indices) {
            val actual = terminalOf(cell)
            val expected = expectedByCell[cell]
            if (actual != expected) return failureWithTopology(count, elevationM, downstream,
                "Child source $cell drains to terminal $actual; authoritative parent destination is $expected")
        }
        return null
    }

    private fun terminalOf(start: Int, downstream: IntArray): Int? {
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

    private fun selectConditioning(downstream: IntArray, filledElevation: DoubleArray): ConditioningResult {
        var conditioned = filledElevation
        val fillMaximum = RegionalDrainageConditioning.maxRaise(elevationM, conditioned)
        val breachCandidate = RegionalDrainageConditioning.boundedBreachConditioning(
            elevationM, downstream, constraints.maxConditioningM
        )
        val breachMaximum = breachCandidate?.let {
            RegionalDrainageConditioning.maxAbsoluteDelta(elevationM, it)
        } ?: Double.NaN
        var conditioningMode = "FILL_ONLY"
        if (breachCandidate != null && breachMaximum + 1e-9 < fillMaximum) {
            conditioned = breachCandidate
            conditioningMode = "BOUNDED_MIXED_BREACH"
        }
        val maximumConditioning = RegionalDrainageConditioning.maxAbsoluteDelta(elevationM, conditioned)
        if (maximumConditioning > constraints.maxConditioningM) {
            val breachDescription = breachMaximum.takeIf { it.isFinite() } ?: "NOT_FEASIBLE_WITHIN_${constraints.maxConditioningM}m"
            return ConditioningResult(conditioned, conditioningMode, fillMaximum, breachMaximum, maximumConditioning,
                RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", downstream, conditioned, DoubleArray(count),
                    constraints.terminalCells, emptySet(), maximumConditioning, DoubleArray(count), Double.NaN,
                    "Fill conditioning $fillMaximum m exceeds limit; bounded breach $breachDescription m; " +
                        "selected conditioning $maximumConditioning m exceeds limit ${constraints.maxConditioningM} m",
                    conditioningMode, fillMaximum, breachMaximum))
        }
        if (RegionalDrainageTopology.hasCycle(downstream)) {
            return ConditioningResult(conditioned, conditioningMode, fillMaximum, breachMaximum, maximumConditioning,
                failure(count, conditioned, "Resolved drainage contains a cycle"))
        }
        return ConditioningResult(conditioned, conditioningMode, fillMaximum, breachMaximum, maximumConditioning)
    }

    private fun accumulate(downstream: IntArray, selected: ConditioningResult): RegionalDrainageResult {
        val order = RegionalDrainageTopology.topologicalOrder(downstream)
            ?: return failure(count, selected.conditioned, "Topological accumulation failed")
        val flow = RegionalDrainageFlowAccumulation.calculate(downstream, order, localRunoff, importedFlow)
        val accumulation = flow.accumulationM3PerYear
        val residual = DoubleArray(count)
        for (cell in 0 until count) {
            residual[cell] = flow.incomingM3PerYear[cell] + localRunoff[cell] +
                (importedFlow[cell] ?: 0.0) - accumulation[cell]
            if (abs(residual[cell]) > constraints.toleranceM3PerYear)
                return RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", downstream, selected.conditioned,
                    accumulation, constraints.terminalCells, emptySet(),
                    RegionalDrainageConditioning.maxRaise(elevationM, selected.conditioned), residual, Double.NaN,
                    "Node balance failed at $cell: ${residual[cell]} m³/year")
        }
        val totalSources = localRunoff.sum() + importedFlow.values.sum()
        val outletFlow = constraints.terminalCells.sumOf { accumulation[it] }
        val regionalResidual = totalSources - outletFlow
        val rivers = accumulation.indices.filterTo(sortedSetOf()) {
            accumulation[it] >= constraints.riverThresholdM3PerYear && accumulation[it] > 0.0
        }
        if (abs(regionalResidual) > constraints.toleranceM3PerYear)
            return RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", downstream, selected.conditioned,
                accumulation, constraints.terminalCells, rivers, selected.maximumConditioning,
                residual, regionalResidual, "Regional water balance residual $regionalResidual m³/year")
        return RegionalDrainageResult("PASS", downstream, selected.conditioned, accumulation,
            constraints.terminalCells, rivers, selected.maximumConditioning, residual, regionalResidual,
            conditioningMode = selected.mode, fillMaximumConditioningM = selected.fillMaximum,
            breachMaximumConditioningM = selected.breachMaximum)
    }

    private fun adjacent(a: Int, b: Int): Boolean {
        val dx = abs(a % width - b % width)
        val dy = abs(a / width - b / width)
        return dx <= 1 && dy <= 1 && (dx != 0 || dy != 0)
    }

    private fun failure(size: Int, elevation: DoubleArray, reason: String) = RegionalDrainageResult(
        "UNSATISFIED_CONSTRAINTS", IntArray(size) { -2 }, elevation.copyOf(), DoubleArray(size), emptySet(), emptySet(),
        0.0, DoubleArray(size), Double.NaN, reason)

    private fun failureWithTopology(size: Int, elevation: DoubleArray, downstream: IntArray, reason: String) = RegionalDrainageResult(
        "UNSATISFIED_CONSTRAINTS", downstream.copyOf(), elevation.copyOf(), DoubleArray(size), emptySet(), emptySet(),
        0.0, DoubleArray(size), Double.NaN, reason)

    private data class FloodCell(val cell: Int, val elevation: Double) : Comparable<FloodCell> {
        override fun compareTo(other: FloodCell): Int = compareValuesBy(this, other, FloodCell::elevation, FloodCell::cell)
    }

    private data class FloodResult(
        val downstream: IntArray,
        val conditioned: DoubleArray,
        val failure: RegionalDrainageResult? = null
    )

    private data class ConditioningResult(
        val conditioned: DoubleArray,
        val mode: String,
        val fillMaximum: Double,
        val breachMaximum: Double,
        val maximumConditioning: Double,
        val failure: RegionalDrainageResult? = null
    )
}
