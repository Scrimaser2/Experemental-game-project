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
        basins.forEach { basin -> basin.cells.forEach { cell ->
            require(candidateBasinAt[cell] == -1) { "Overlapping depression ownership at cell $cell" }
            candidateBasinAt[cell] = basin.id
        } }
        // Priority-Flood supplies an explicit conditioned surface. Route each depression cell
        // along an adjacent spanning tree to its geometric spill port. This can rise on the raw
        // DEM, but is monotone on the legacy conditioned surface; the conditioning is retained.
        // A minimum is never encoded as a direct raster edge to the distant outlet.
        val routingReceivers = legacyReceivers.copyOf()
        for (basin in basins) {
            val members = basin.cells.toHashSet()
            require(basin.spillCell in members) { "Basin ${basin.id} has invalid spill cell ${basin.spillCell}" }
            require(basin.outletCell in 0 until total) { "Basin ${basin.id} has invalid outlet cell ${basin.outletCell}" }
            require(kotlin.math.abs(basin.spillCell % size - basin.outletCell % size) <= 1 &&
                kotlin.math.abs(basin.spillCell / size - basin.outletCell / size) <= 1 && basin.spillCell != basin.outletCell) {
                "Basin ${basin.id} spill port is not adjacent to its outlet"
            }
            val queue = java.util.ArrayDeque<Int>()
            val seen = HashSet<Int>()
            queue.add(basin.spillCell); seen.add(basin.spillCell)
            while (queue.isNotEmpty()) {
                val parent = queue.removeFirst()
                val x = parent % size; val y = parent / size
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx; val ny = y + dy
                    if (nx !in 0 until size || ny !in 0 until size) continue
                    val child = ny * size + nx
                    if (child in members && seen.add(child)) { routingReceivers[child] = parent; queue.add(child) }
                }
            }
            require(seen.size == members.size) { "Basin ${basin.id} is not a connected depression" }
            routingReceivers[basin.spillCell] = basin.outletCell
        }
        return ConservativeBasinRouting(basinById, candidateBasinAt, routingReceivers)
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
            val spill = basin.spillElevationMeters.toDouble()
            val elevations = basin.cells.asSequence().map { cell ->
                fields.height[cell / size][cell % size].toDouble() * config.elevationRangeMeters
            }.filter { it < spill }.distinct().sorted().toList()
            val terms = basin.cells.asSequence().mapNotNull { cell ->
                val y = cell / size; val x = cell % size
                val elevation = fields.height[y][x].toDouble() * config.elevationRangeMeters
                if (elevation >= spill) return@mapNotNull null
                val position = elevations.binarySearch(elevation)
                val nextIndex = if (position >= 0) position + 1 else -position - 1
                val next = elevations.getOrNull(nextIndex) ?: spill
                val band = (next - elevation).coerceAtLeast(1e-6)
                val precipitation = fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
                LakeCellTerms(cell, elevation, band,
                    ConservativeRunoffMath.cellRunoff(fields, size, area, cell), precipitation,
                    fields.evaporationMmPerYear[y][x].toDouble() * area / 1000.0,
                    config.lakeInfiltrationMmPerYear.toDouble() * area / 1000.0, area)
            }.toList()
            termCellsByBasin[basin.id] = terms.map { it.cellId }.toSet()
            basin.id to terms
        }
        return ConservativeBasinTerms(termsByBasin, termCellsByBasin)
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
        val total = routingReceivers.size
        val receiverByBasin = mutableMapOf<Int, Int>()
        basins.forEach { basin ->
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
            if (receiverBasinId != null) receiverByBasin[basin.id] = receiverBasinId
        }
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
        return ConservativeBasinCascadeTopology(receiverByBasin, order)
    }
}


internal data class ConservativeBasinCascadeResult(
    val solutions: Map<Int, ConservativeLakeSolution>,
    val ownership: Map<Int, Int>,
    val inputs: Map<Int, ConservativeLakeInput>,
    val nodes: List<ConservativeLakeCascadeNode>,
    val terminalDischargeM3PerYear: Double,
    val routingReceivers: IntArray
)

/** Solves candidate basin equilibria in topological order and publishes the established cascade contract. */
internal object ConservativeBasinCascadeSolver {
    fun solve(
        basins: List<DepressionBasin>,
        basinById: Map<Int, DepressionBasin>,
        candidateBasinAt: IntArray,
        routingReceivers: IntArray,
        termsByBasin: Map<Int, List<LakeCellTerms>>,
        termCellsByBasin: Map<Int, Set<Int>>,
        runoffByCell: DoubleArray,
        landCells: List<Int>,
        receiverByBasin: Map<Int, Int>,
        order: List<Int>,
        fields: NoiseFields,
        size: Int,
        total: Int,
        minimumLakeAreaCells: Int
    ): ConservativeBasinCascadeResult {
        val inflow = basins.associate { it.id to 0.0 }.toMutableMap()
        val solved = linkedMapOf<Int, ConservativeLakeSolution>()
        val solvedInputs = mutableMapOf<Int, ConservativeLakeInput>()
        val ownership = mutableMapOf<Int, Int>()
        val solvedWetCells = mutableSetOf<Int>()
        var terminalDischarge = 0.0
        for (basinId in order) {
            val basin = basinById.getValue(basinId)
            var terms = termsByBasin.getValue(basinId)
            val cascadeInflow = inflow.getValue(basinId)
            val solution = if (terms.isEmpty()) null else {
                val originalDryRunoff = terms.associate { it.cellId to it.dryRunoffM3PerYear }
                var finalSolution: ConservativeLakeSolution? = null
                var finalInput: ConservativeLakeInput? = null
                var finalReceivers: IntArray? = null
                val eventLevels = (terms.map { it.bottomElevationM } + basin.spillElevationMeters.toDouble()).distinct().sorted()
                val wetSets = linkedSetOf<Set<Int>>()
                eventLevels.forEachIndexed { index, level ->
                    wetSets += terms.filter { it.bottomElevationM < level }.map { it.cellId }.toSet()
                    val next = eventLevels.getOrNull(index + 1)
                    if (next != null && next > level) {
                        val middle = level + (next - level) * 0.5
                        wetSets += terms.filter { it.bottomElevationM < middle }.map { it.cellId }.toSet()
                    }
                }
                var anyEquilibrium = false
                for (wet in wetSets) {
                    // Flooded raster cells are physical sinks. Re-root the conditioned basin
                    // tree at this candidate wet set while testing its equilibrium.
                    val candidateReceivers = routingReceivers.copyOf()
                    val queue = java.util.ArrayDeque<Int>()
                    val reached = HashSet<Int>()
                    wet.filter { candidateBasinAt[it] == basinId }.sorted().forEach {
                        candidateReceivers[it] = -1
                        queue.add(it); reached.add(it)
                    }
                    while (queue.isNotEmpty()) {
                        val parent = queue.removeFirst()
                        val x = parent % size; val y = parent / size
                        for (dy in -1..1) for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = x + dx; val ny = y + dy
                            if (nx !in 0 until size || ny !in 0 until size) continue
                            val child = ny * size + nx
                            if (candidateBasinAt[child] == basinId && reached.add(child)) {
                                candidateReceivers[child] = parent; queue.add(child)
                            }
                        }
                    }
                    var externalInflow = 0.0
                    val currentTermCells = termCellsByBasin.getValue(basinId)
                    val routedFlow = runoffByCell.copyOf()
                    currentTermCells.forEach { routedFlow[it] = 0.0 }
                    val candidateOrder = ConservativeTerrestrialRunoffRouting.topologicalOrder(
                        fields, size, total, landCells, candidateReceivers
                    )
                    for (cell in candidateOrder) {
                        val flow = routedFlow[cell]
                        if (cell in solvedWetCells) continue
                        if (cell in wet) { externalInflow += flow; continue }
                        val receiver = candidateReceivers[cell]
                        if (receiver in 0 until total) routedFlow[receiver] += flow
                    }
                    val receivingCells = terms.asSequence().map { it.cellId }.filter { source ->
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
                    val candidateTerms = terms.map { term -> term.copy(dryRunoffM3PerYear = originalDryRunoff.getValue(term.cellId)
                        .takeIf { term.cellId in receivingCells } ?: 0.0) }
                    val input = ConservativeLakeInput(candidateTerms, basin.spillElevationMeters.toDouble(), cascadeInflow + externalInflow,
                        minimumLakeAreaCells = minimumLakeAreaCells)
                    val candidate = try { ConservativeLakeSolver.solve(input) }
                    catch (_: LakeNotFormed) { continue }
                    anyEquilibrium = true
                    val actualWet = candidate.floodedFractions.filterValues { it > 0.0 }.keys
                    if (actualWet == wet) {
                        finalSolution = candidate; finalInput = input; finalReceivers = candidateReceivers
                        break
                    }
                }
                if (finalSolution == null) {
                    if (anyEquilibrium) throw LakeEquilibriumFailure("No self-consistent drainage and lake equilibrium in basin $basinId")
                    terms = terms.map { it.copy(dryRunoffM3PerYear = originalDryRunoff.getValue(it.cellId)) }
                    null
                } else {
                    finalReceivers?.let { receivers ->
                        for (cell in basin.cells) routingReceivers[cell] = receivers[cell]
                    }
                    solvedInputs[basinId] = finalInput!!
                    finalSolution
                }
            }
            if (solution == null) {
                val receiver = receiverByBasin[basinId]
                // Local raster runoff is routed by the shared receiver graph and will be picked up
                // by a downstream lake's external catchment sweep. Only lake overflow is cascaded here.
                if (receiver == null) terminalDischarge += cascadeInflow + terms.sumOf { it.dryRunoffM3PerYear }
                else inflow[receiver] = inflow.getValue(receiver) + cascadeInflow
                continue
            }
            solved[basinId] = solution
            solvedWetCells += solution.floodedFractions.filterValues { it > 0.0 }.keys
            solution.floodedFractions.keys.forEach { ownership[it] = basinId }
            val overflow = solution.overflowM3PerYear
            if (overflow > 0.0) {
                val receiver = receiverByBasin[basinId]
                if (receiver == null) terminalDischarge += overflow else inflow[receiver] = inflow.getValue(receiver) + overflow
            }
        }
        val nodes = solved.map { (basinId, _) ->
            val basinReceiver = receiverByBasin[basinId]
            val nextLake = generateSequence(basinReceiver) { receiverByBasin[it] }
                .firstOrNull { it in solved }.takeIf { basinReceiver == it }
            ConservativeLakeCascadeNode(basinId, solvedInputs.getValue(basinId), nextLake,
                basinById.getValue(basinId).outletCell, basinById.getValue(basinId).spillCell)
        }
        return ConservativeBasinCascadeResult(solved, ownership, solvedInputs, nodes, terminalDischarge, routingReceivers)
    }
}
