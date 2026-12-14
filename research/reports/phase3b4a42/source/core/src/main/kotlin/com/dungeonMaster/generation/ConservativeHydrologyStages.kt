package com.dungeonMaster.generation

/** Basin receiver ownership prepared from the legacy D8 graph and conditioned terrain. */
internal data class ConservativeBasinRouting(
    val basinById: Map<Int, DepressionBasin>,
    val candidateBasinAt: IntArray,
    val routingReceivers: IntArray
)

internal object ConservativeBasinRoutingPreparation {
    fun prepare(basins: List<DepressionBasin>, size: Int, total: Int, legacyReceivers: IntArray): ConservativeBasinRouting {
        val basinById = basins.associateBy { it.id }
        require(basinById.size == basins.size) { "Duplicate depression basin id" }
        val candidateBasinAt = IntArray(total) { -1 }
        claimBasinCells(basins, candidateBasinAt)
        // Priority-Flood supplies an explicit conditioned surface. Route each depression cell
        // along an adjacent spanning tree to its geometric spill port. This can rise on the raw
        // DEM, but is monotone on the legacy conditioned surface; the conditioning is retained.
        // A minimum is never encoded as a direct raster edge to the distant outlet.
        val routingReceivers = legacyReceivers.copyOf()
        basins.forEach { basin -> assignBasinRouting(basin, size, total, routingReceivers) }
        return ConservativeBasinRouting(basinById, candidateBasinAt, routingReceivers)
    }

    private fun claimBasinCells(basins: List<DepressionBasin>, candidateBasinAt: IntArray) {
        basins.forEach { basin ->
            basin.cells.forEach { cell ->
                require(candidateBasinAt[cell] == -1) { "Overlapping depression ownership at cell $cell" }
                candidateBasinAt[cell] = basin.id
            }
        }
    }

    private fun assignBasinRouting(basin: DepressionBasin, size: Int, total: Int, routingReceivers: IntArray) {
        val members = basin.cells.toHashSet()
        require(basin.spillCell in members) { "Basin ${basin.id} has invalid spill cell ${basin.spillCell}" }
        require(basin.outletCell in 0 until total) { "Basin ${basin.id} has invalid outlet cell ${basin.outletCell}" }
        require(kotlin.math.abs(basin.spillCell % size - basin.outletCell % size) <= 1 &&
            kotlin.math.abs(basin.spillCell / size - basin.outletCell / size) <= 1 && basin.spillCell != basin.outletCell) {
            "Basin ${basin.id} spill port is not adjacent to its outlet"
        }
        val queue = java.util.ArrayDeque<Int>()
        val seen = HashSet<Int>()
        queue.add(basin.spillCell)
        seen.add(basin.spillCell)
        while (queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            appendReachableChildren(parent, size, members, routingReceivers, seen, queue)
        }
        require(seen.size == members.size) { "Basin ${basin.id} is not a connected depression" }
        routingReceivers[basin.spillCell] = basin.outletCell
    }

    private fun appendReachableChildren(
        parent: Int,
        size: Int,
        members: Set<Int>,
        routingReceivers: IntArray,
        seen: MutableSet<Int>,
        queue: java.util.ArrayDeque<Int>
    ) {
        val x = parent % size
        val y = parent / size
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val nx = x + dx
            val ny = y + dy
            if (nx !in 0 until size || ny !in 0 until size) continue
            enqueueBasinChild(ny * size + nx, parent, members, routingReceivers, seen, queue)
        }
    }

    private fun enqueueBasinChild(
        child: Int,
        parent: Int,
        members: Set<Int>,
        routingReceivers: IntArray,
        seen: MutableSet<Int>,
        queue: java.util.ArrayDeque<Int>
    ) {
        if (child in members && seen.add(child)) {
            routingReceivers[child] = parent
            queue.add(child)
        }
    }
}

internal object ConservativeRunoffMath {
    fun cellRunoff(fields: NoiseFields, size: Int, area: Double, cell: Int): Double {
        val y = cell / size; val x = cell % size
        val precipitationMm = fields.precipitationMmPerYear[y][x].toDouble()
        val evaporationMm = minOf(precipitationMm, fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
        val infiltrationMm = minOf(fields.infiltrationMmPerYear[y][x].toDouble(), precipitationMm - evaporationMm)
        return (precipitationMm - evaporationMm - infiltrationMm).coerceAtLeast(0.0) * area / 1000.0
    }
}

internal data class ConservativeBasinTerms(
    val termsByBasin: Map<Int, List<LakeCellTerms>>,
    val termCellsByBasin: Map<Int, Set<Int>>
)

internal object ConservativeBasinPhysicalTermPreparation {
    fun prepare(basins: List<DepressionBasin>, fields: NoiseFields, config: HydrologyConfig, size: Int): ConservativeBasinTerms {
        val area = config.cellAreaM2
        val termCellsByBasin = mutableMapOf<Int, Set<Int>>()
        val termsByBasin = basins.associate { basin ->
            val terms = basinTerms(basin, fields, config, size, area)
            termCellsByBasin[basin.id] = terms.map { it.cellId }.toSet()
            basin.id to terms
        }
        return ConservativeBasinTerms(termsByBasin, termCellsByBasin)
    }

    private fun basinTerms(
        basin: DepressionBasin,
        fields: NoiseFields,
        config: HydrologyConfig,
        size: Int,
        area: Double
    ): List<LakeCellTerms> {
        val spill = basin.spillElevationMeters.toDouble()
        val elevations = basin.cells.asSequence().map { cell ->
            fields.height[cell / size][cell % size].toDouble() * config.elevationRangeMeters
        }.filter { it < spill }.distinct().sorted().toList()
        return basin.cells.asSequence().mapNotNull { cell ->
            basinCellTerms(cell, spill, elevations, fields, config, size, area)
        }.toList()
    }

    private fun basinCellTerms(
        cell: Int,
        spill: Double,
        elevations: List<Double>,
        fields: NoiseFields,
        config: HydrologyConfig,
        size: Int,
        area: Double
    ): LakeCellTerms? {
        val y = cell / size
        val x = cell % size
        val elevation = fields.height[y][x].toDouble() * config.elevationRangeMeters
        if (elevation >= spill) return null
        val position = elevations.binarySearch(elevation)
        val nextIndex = if (position >= 0) position + 1 else -position - 1
        val next = elevations.getOrNull(nextIndex) ?: spill
        val band = (next - elevation).coerceAtLeast(1e-6)
        val precipitation = fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
        return LakeCellTerms(cell, elevation, band,
            ConservativeRunoffMath.cellRunoff(fields, size, area, cell), precipitation,
            fields.evaporationMmPerYear[y][x].toDouble() * area / 1000.0,
            config.lakeInfiltrationMmPerYear.toDouble() * area / 1000.0, area)
    }
}

internal data class ConservativeTerrestrialRouting(
    val runoffByCell: DoubleArray,
    val landCells: List<Int>,
    val initialDrainageOrder: List<Int>
)

internal object ConservativeTerrestrialRunoffRouting {
    fun prepare(fields: NoiseFields, size: Int, total: Int, area: Double, routingReceivers: IntArray): ConservativeTerrestrialRouting {
        val runoffByCell = DoubleArray(total) { cell ->
            if (fields.landMask[cell / size][cell % size]) {
                ConservativeRunoffMath.cellRunoff(fields, size, area, cell)
            } else 0.0
        }
        val landCells = (0 until total).filter { fields.landMask[it / size][it % size] }
        val routingIndegree = IntArray(total)
        landCells.forEach { cell ->
            routingReceivers[cell].takeIf { it in 0 until total && fields.landMask[it / size][it % size] }
                ?.let { routingIndegree[it]++ }
        }
        val readyCells = java.util.PriorityQueue<Int>()
        landCells.filter { routingIndegree[it] == 0 }.forEach(readyCells::add)
        val drainageOrder = mutableListOf<Int>()
        while (readyCells.isNotEmpty()) {
            val cell = readyCells.remove(); drainageOrder += cell
            val receiver = routingReceivers[cell]
            if (receiver in 0 until total && fields.landMask[receiver / size][receiver % size]) {
                routingIndegree[receiver]--
                if (routingIndegree[receiver] == 0) readyCells += receiver
            }
        }
        require(drainageOrder.size == landCells.size) { "Internal depression drainage contains a cycle" }
        return ConservativeTerrestrialRouting(runoffByCell, landCells, drainageOrder)
    }

    fun topologicalOrder(fields: NoiseFields, size: Int, total: Int, landCells: List<Int>, receivers: IntArray): List<Int> {
        val degree = IntArray(total)
        landCells.forEach { cell ->
            receivers[cell].takeIf { it in 0 until total && fields.landMask[it / size][it % size] }?.let { degree[it]++ }
        }
        val queue = java.util.PriorityQueue<Int>()
        landCells.filter { degree[it] == 0 }.forEach(queue::add)
        val result = ArrayList<Int>(landCells.size)
        while (queue.isNotEmpty()) {
            val cell = queue.remove(); result += cell
            val receiver = receivers[cell]
            if (receiver in 0 until total && fields.landMask[receiver / size][receiver % size]) {
                degree[receiver]--; if (degree[receiver] == 0) queue += receiver
            }
        }
        require(result.size == landCells.size) { "Candidate depression drainage contains a cycle" }
        return result
    }
}

internal data class ConservativeBasinCascadeTopology(
    val receiverByBasin: Map<Int, Int>,
    val order: List<Int>
)

internal object ConservativeBasinCascadeTopologyPreparation {
    fun prepare(basins: List<DepressionBasin>, candidateBasinAt: IntArray, routingReceivers: IntArray): ConservativeBasinCascadeTopology {
        val receiverByBasin = receiverByBasin(basins, candidateBasinAt, routingReceivers)
        return ConservativeBasinCascadeTopology(receiverByBasin, topologicalOrder(basins, receiverByBasin))
    }

    private fun receiverByBasin(
        basins: List<DepressionBasin>,
        candidateBasinAt: IntArray,
        routingReceivers: IntArray
    ): MutableMap<Int, Int> {
        val receiverByBasin = mutableMapOf<Int, Int>()
        basins.forEach { basin -> traceBasinOutlet(basin, candidateBasinAt, routingReceivers)?.let {
            receiverByBasin[basin.id] = it
        } }
        return receiverByBasin
    }

    private fun traceBasinOutlet(
        basin: DepressionBasin,
        candidateBasinAt: IntArray,
        routingReceivers: IntArray
    ): Int? {
        val total = routingReceivers.size
        var current = basin.outletCell
        var steps = 0
        var receiverBasinId: Int? = null
        while (current in 0 until total && steps++ < total) {
            val downstreamBasin = candidateBasinAt[current]
            if (downstreamBasin >= 0 && downstreamBasin != basin.id) { receiverBasinId = downstreamBasin; break }
            val receiver = routingReceivers[current]
            if (receiver < 0) break
            current = receiver
        }
        require(steps <= total) { "D8 cycle while resolving basin outlet ${basin.id}" }
        return receiverBasinId
    }

    private fun topologicalOrder(basins: List<DepressionBasin>, receiverByBasin: Map<Int, Int>): List<Int> {
        val indegree = basins.associate { it.id to 0 }.toMutableMap()
        receiverByBasin.values.forEach { receiver -> indegree[receiver] = indegree.getValue(receiver) + 1 }
        val ready = java.util.PriorityQueue<Int>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val order = mutableListOf<Int>()
        while (ready.isNotEmpty()) {
            val id = ready.remove(); order += id
            receiverByBasin[id]?.let { receiver ->
                indegree[receiver] = indegree.getValue(receiver) - 1
                if (indegree.getValue(receiver) == 0) ready += receiver
            }
        }
        require(order.size == basins.size) { "Depression cascade contains a cycle" }
        return order
    }
}


internal data class ConservativeBasinCascadeInput(
    val basins: List<DepressionBasin>,
    val basinRouting: ConservativeBasinRouting,
    val basinTerms: ConservativeBasinTerms,
    val terrestrialRouting: ConservativeTerrestrialRouting,
    val basinCascade: ConservativeBasinCascadeTopology,
    val fields: NoiseFields,
    val size: Int,
    val minimumLakeAreaCells: Int
)

internal data class ConservativeBasinCascadeResult(
    val solutions: Map<Int, ConservativeLakeSolution>,
    val ownership: Map<Int, Int>,
    val inputs: Map<Int, ConservativeLakeInput>,
    val nodes: List<ConservativeLakeCascadeNode>,
    val terminalDischargeM3PerYear: Double,
    val routingReceivers: IntArray
)

internal data class ConservativeLakeEquilibriumCandidate(
    val solution: ConservativeLakeSolution,
    val input: ConservativeLakeInput,
    val routingReceivers: IntArray
)

/** Solves candidate basin equilibria in topological order and publishes the established cascade contract. */
internal object ConservativeBasinCascadeSolver {
    fun solve(input: ConservativeBasinCascadeInput): ConservativeBasinCascadeResult =
        ConservativeBasinCascadeWorkspace(input).solve()
}

/** Owns per-run mutable lake equilibrium state and the bounded basin cascade lifetime. */
private class ConservativeBasinCascadeWorkspace(private val input: ConservativeBasinCascadeInput) {
    private val total = input.size * input.size
    private val inflow = input.basins.associate { it.id to 0.0 }.toMutableMap()
    private val solved = linkedMapOf<Int, ConservativeLakeSolution>()
    private val solvedInputs = mutableMapOf<Int, ConservativeLakeInput>()
    private val ownership = mutableMapOf<Int, Int>()
    private val solvedWetCells = mutableSetOf<Int>()
    private var terminalDischarge = 0.0

    fun solve(): ConservativeBasinCascadeResult {
        input.basinCascade.order.forEach(::solveBasin)
        return result()
    }

    private fun solveBasin(basinId: Int) {
        val basin = input.basinRouting.basinById.getValue(basinId)
        var terms = input.basinTerms.termsByBasin.getValue(basinId)
        val cascadeInflow = inflow.getValue(basinId)
        val solution = if (terms.isEmpty()) null else solveLake(basin, terms, cascadeInflow)
        if (solution == null) {
            val receiver = input.basinCascade.receiverByBasin[basinId]
            // Local raster runoff is routed by the shared receiver graph and is picked up by a downstream catchment sweep.
            if (receiver == null) terminalDischarge += cascadeInflow + terms.sumOf { it.dryRunoffM3PerYear }
            else inflow[receiver] = inflow.getValue(receiver) + cascadeInflow
            return
        }
        solved[basinId] = solution
        solvedWetCells += solution.floodedFractions.filterValues { it > 0.0 }.keys
        solution.floodedFractions.keys.forEach { ownership[it] = basinId }
        cascadeOverflow(basinId, solution)
    }

    private fun solveLake(basin: DepressionBasin, terms: List<LakeCellTerms>, cascadeInflow: Double): ConservativeLakeSolution? {
        val originalDryRunoff = terms.associate { it.cellId to it.dryRunoffM3PerYear }
        val candidates = findSelfConsistentCandidate(basin, terms, originalDryRunoff, cascadeInflow)
        if (candidates == null) return null
        candidates.routingReceivers.let { receivers ->
            for (cell in basin.cells) input.basinRouting.routingReceivers[cell] = receivers[cell]
        }
        solvedInputs[basin.id] = candidates.input
        return candidates.solution
    }

    private fun findSelfConsistentCandidate(
        basin: DepressionBasin,
        terms: List<LakeCellTerms>,
        originalDryRunoff: Map<Int, Double>,
        cascadeInflow: Double
    ): ConservativeLakeEquilibriumCandidate? {
        val wetSets = candidateWetSets(terms, basin.spillElevationMeters.toDouble())
        var anyEquilibrium = false
        for (wet in wetSets) {
            val candidateReceivers = rootedReceivers(basin.id, wet)
            val externalInflow = externalInflow(basin.id, wet, candidateReceivers)
            val receivingCells = receivingCells(basin.id, terms, wet, candidateReceivers)
            val candidateTerms = terms.map { term ->
                term.copy(dryRunoffM3PerYear = originalDryRunoff.getValue(term.cellId)
                    .takeIf { term.cellId in receivingCells } ?: 0.0)
            }
            val candidateInput = ConservativeLakeInput(candidateTerms, basin.spillElevationMeters.toDouble(),
                cascadeInflow + externalInflow, minimumLakeAreaCells = input.minimumLakeAreaCells)
            val solution = try {
                ConservativeLakeSolver.solve(candidateInput)
            } catch (_: LakeNotFormed) {
                continue
            }
            anyEquilibrium = true
            if (solution.floodedFractions.filterValues { it > 0.0 }.keys == wet)
                return ConservativeLakeEquilibriumCandidate(solution, candidateInput, candidateReceivers)
        }
        if (anyEquilibrium) {
            throw LakeEquilibriumFailure("No self-consistent drainage and lake equilibrium in basin ${basin.id}")
        }
        return null
    }

    private fun candidateWetSets(terms: List<LakeCellTerms>, spillElevation: Double): Set<Set<Int>> {
        val eventLevels = (terms.map { it.bottomElevationM } + spillElevation).distinct().sorted()
        val wetSets = linkedSetOf<Set<Int>>()
        eventLevels.forEachIndexed { index, level ->
            wetSets += terms.filter { it.bottomElevationM < level }.map { it.cellId }.toSet()
            val next = eventLevels.getOrNull(index + 1)
            if (next != null && next > level) {
                val middle = level + (next - level) * 0.5
                wetSets += terms.filter { it.bottomElevationM < middle }.map { it.cellId }.toSet()
            }
        }
        return wetSets
    }

    private fun rootedReceivers(basinId: Int, wet: Set<Int>): IntArray {
        val candidateReceivers = input.basinRouting.routingReceivers.copyOf()
        val queue = java.util.ArrayDeque<Int>()
        val reached = HashSet<Int>()
        wet.filter { input.basinRouting.candidateBasinAt[it] == basinId }.sorted().forEach {
            candidateReceivers[it] = -1
            queue.add(it); reached.add(it)
        }
        while (queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            appendReachableChildren(parent, basinId, candidateReceivers, reached, queue)
        }
        return candidateReceivers
    }

    private fun appendReachableChildren(
        parent: Int,
        basinId: Int,
        candidateReceivers: IntArray,
        reached: MutableSet<Int>,
        queue: java.util.ArrayDeque<Int>
    ) {
        val x = parent % input.size; val y = parent / input.size
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val nx = x + dx; val ny = y + dy
            if (nx !in 0 until input.size || ny !in 0 until input.size) continue
            val child = ny * input.size + nx
            if (input.basinRouting.candidateBasinAt[child] == basinId && reached.add(child)) {
                candidateReceivers[child] = parent
                queue.add(child)
            }
        }
    }

    private fun externalInflow(basinId: Int, wet: Set<Int>, candidateReceivers: IntArray): Double {
        val routedFlow = input.terrestrialRouting.runoffByCell.copyOf()
        input.basinTerms.termCellsByBasin.getValue(basinId).forEach { routedFlow[it] = 0.0 }
        val candidateOrder = ConservativeTerrestrialRunoffRouting.topologicalOrder(
            input.fields, input.size, total, input.terrestrialRouting.landCells, candidateReceivers
        )
        var totalExternalInflow = 0.0
        for (cell in candidateOrder) {
            val flow = routedFlow[cell]
            if (cell in solvedWetCells) continue
            if (cell in wet) { totalExternalInflow += flow; continue }
            val receiver = candidateReceivers[cell]
            if (receiver in 0 until total) routedFlow[receiver] += flow
        }
        return totalExternalInflow
    }

    private fun receivingCells(
        basinId: Int,
        terms: List<LakeCellTerms>,
        wet: Set<Int>,
        candidateReceivers: IntArray
    ): Set<Int> = terms.asSequence().map { it.cellId }.filter { source ->
        var at = source
        var steps = 0
        while (at in 0 until total && steps++ < total) {
            if (at in wet) return@filter true
            val receiver = candidateReceivers[at]
            if (receiver !in 0 until total) break
            at = receiver
        }
        if (steps > total) throw LakeEquilibriumFailure("D8 cycle while coupling basin $basinId")
        false
    }.toSet()

    private fun cascadeOverflow(basinId: Int, solution: ConservativeLakeSolution) {
        val overflow = solution.overflowM3PerYear
        if (overflow <= 0.0) return
        val receiver = input.basinCascade.receiverByBasin[basinId]
        if (receiver == null) terminalDischarge += overflow else inflow[receiver] = inflow.getValue(receiver) + overflow
    }

    private fun result(): ConservativeBasinCascadeResult {
        val nodes = solved.map { (basinId, _) ->
            val basinReceiver = input.basinCascade.receiverByBasin[basinId]
            val nextLake = generateSequence(basinReceiver) { input.basinCascade.receiverByBasin[it] }
                .firstOrNull { it in solved }.takeIf { basinReceiver == it }
            val basin = input.basinRouting.basinById.getValue(basinId)
            ConservativeLakeCascadeNode(basinId, solvedInputs.getValue(basinId), nextLake, basin.outletCell, basin.spillCell)
        }
        return ConservativeBasinCascadeResult(solved, ownership, solvedInputs, nodes, terminalDischarge,
            input.basinRouting.routingReceivers)
    }
}
