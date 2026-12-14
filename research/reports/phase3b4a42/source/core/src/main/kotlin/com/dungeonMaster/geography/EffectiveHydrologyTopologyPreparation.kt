package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

internal data class ConservativeEffectiveHydrologyTopology(
    val nodes: MutableList<EffectiveHydrologyNode>,
    val edges: MutableList<EffectiveFlowEdge>,
    val sources: MutableList<HydrologicalSource>,
    val losses: MutableList<HydrologicalLoss>,
    val lakeEquilibria: MutableList<LakeEquilibriumRecord>,
    val terminals: MutableSet<String>,
    val routingReceivers: IntArray,
    val lakeNodeById: Map<Int, String>,
    val lakeIdByNodeId: Map<String, Int>,
    val cascadeById: Map<Int, ConservativeLakeCascadeNode>,
    val floodedLakeAt: IntArray
)

/** Constructs conservative graph identities and physical records before numerical propagation. */
internal object ConservativeEffectiveHydrologyTopologyPreparation {
    fun prepare(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1): ConservativeEffectiveHydrologyTopology =
        ConservativeEffectiveHydrologyTopologyBuilder(world, resolved).build()
}

/** Owns graph-construction buffers for one immutable world and conservative hydrology result. */
private class ConservativeEffectiveHydrologyTopologyBuilder(
    private val world: GeneratedWorld,
    private val resolved: ConservativeHydrologyResultV1
) {
    private val h = world.hydrology
    private val size = world.size
    private val total = size * size
    private val routingReceivers = resolved.routingReceivers.takeIf { it.size == total } ?: h.downstream
    private val lakeAt = lakeOwnership()
    private val lakeNode = resolved.lakes.keys.associateWith { "lake-node:$it" }
    private val lakeIdByNodeId = lakeNode.entries.associate { (lakeId, nodeId) -> nodeId to lakeId }
    private val cascadeById = resolved.cascadeNodes.associateBy { it.id }
    private val nodes = mutableListOf<EffectiveHydrologyNode>()
    private val edges = mutableListOf<EffectiveFlowEdge>()
    private val sources = mutableListOf<HydrologicalSource>()
    private val losses = mutableListOf<HydrologicalLoss>()
    private val lakeEquilibria = mutableListOf<LakeEquilibriumRecord>()
    private val terminals = mutableSetOf<String>()
    private val fractionByCell = DoubleArray(total)
    private val floodedLakeAt = IntArray(total) { -1 }
    private val cellNodeExists = BooleanArray(total)

    fun build(): ConservativeEffectiveHydrologyTopology {
        addLakeRecords()
        addRasterDrainage()
        addLakeOverflowEdges()
        return result()
    }

    private fun lakeOwnership(): IntArray {
        val ownership = IntArray(total) { -1 }
        resolved.lakeOwnerByCell.forEach { (cell, lakeId) ->
            require(cell in 0 until total) { "Conservative lake contains invalid cell $cell" }
            require(lakeId in resolved.lakes) { "Missing solved lake $lakeId for cell $cell" }
            require(ownership[cell] == -1) { "Overlapping conservative lake ownership at cell $cell" }
            ownership[cell] = lakeId
        }
        return ownership
    }

    private fun addLakeRecords() {
        resolved.lakes.forEach { (lakeId, solution) ->
            val nodeId = lakeNode.getValue(lakeId)
            nodes += EffectiveHydrologyNode(nodeId, if (solution.spills) "LAKE" else "ENDORHEIC_LAKE")
            val spillway = cascadeById.getValue(lakeId).input.spillwayElevationM
            lakeEquilibria += LakeEquilibriumRecord(nodeId, solution.surfaceElevationM, spillway,
                solution.overflowM3PerYear, solution.spills)
            solution.floodedFractions.forEach { (cell, fraction) ->
                fractionByCell[cell] = fraction
                if (fraction > 0.0) floodedLakeAt[cell] = lakeId
            }
            val input = resolved.lakeInputs.getValue(lakeId)
            input.cells.forEach { term ->
                val fraction = solution.floodedFractions.getValue(term.cellId)
                val source = term.precipitationM3PerYear * fraction
                sources += HydrologicalSource("lake-precipitation:$lakeId:${term.cellId}", nodeId, source,
                    "LAKE_PRECIPITATION", term.cellId)
            }
            if (solution.evaporationM3PerYear > 0.0) losses += HydrologicalLoss("lake-evaporation:$lakeId", nodeId,
                solution.evaporationM3PerYear, "LAKE_EVAPORATION")
            if (solution.infiltrationM3PerYear > 0.0) losses += HydrologicalLoss("lake-infiltration:$lakeId", nodeId,
                solution.infiltrationM3PerYear, "LAKE_INFILTRATION")
        }
    }

    private fun addRasterDrainage() {
        for (cell in 0 until total) {
            val x = cell % size
            val y = cell / size
            if (!world.fields.landMask[y][x]) continue
            val basin = lakeAt[cell]
            val lakeFraction = if (basin >= 0) fractionByCell[cell] else 0.0
            val dryFraction = 1.0 - lakeFraction
            if (dryFraction <= 1e-12) continue
            appendRasterCell(cell, basin, lakeFraction, dryFraction, x, y)
        }
    }

    private fun appendRasterCell(cell: Int, basin: Int, lakeFraction: Double, dryFraction: Double, x: Int, y: Int) {
        val nodeId = "cell:$cell"
        nodes += EffectiveHydrologyNode(nodeId, "RASTER_DRAINAGE")
        cellNodeExists[cell] = true
        val precipitationMm = world.fields.precipitationMmPerYear[y][x].toDouble()
        val evaporationMm = minOf(precipitationMm, world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
        val infiltrationMm = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), precipitationMm - evaporationMm)
        val precipitation = precipitationMm * h.cellSizeMeters.toDouble().let { it * it } / 1000.0
        sources += HydrologicalSource("land-precipitation:$cell", nodeId, precipitation * dryFraction,
            "LAND_PRECIPITATION", cell)
        val evaporation = evaporationMm * h.cellSizeMeters.toDouble().let { it * it } / 1000.0 * dryFraction
        val infiltration = infiltrationMm * h.cellSizeMeters.toDouble().let { it * it } / 1000.0 * dryFraction
        if (evaporation > 0.0) losses += HydrologicalLoss("land-evaporation:$cell", nodeId, evaporation, "LAND_EVAPORATION")
        if (infiltration > 0.0) losses += HydrologicalLoss("land-infiltration:$cell", nodeId, infiltration, "LAND_INFILTRATION")
        val receiver = routingReceivers[cell]
        require(receiver >= -1 && (receiver < total || receiver == -1)) { "Invalid downstream receiver $receiver at cell $cell" }
        appendRasterEdge(cell, receiver, basin, lakeFraction, nodeId, x, y)
    }

    private fun appendRasterEdge(
        cell: Int,
        receiver: Int,
        basin: Int,
        lakeFraction: Double,
        nodeId: String,
        x: Int,
        y: Int
    ) {
        val (target, type) = rasterDestination(cell, receiver, basin, lakeFraction, x, y)
        edges += EffectiveFlowEdge("$type:$cell:$receiver", nodeId, target, 0.0, type, cell,
            "Conservative source ownership and D8 routing")
    }

    private fun rasterDestination(cell: Int, receiver: Int, basin: Int, lakeFraction: Double, x: Int, y: Int): Pair<String, String> {
        val basinDestination = basinOrLakeDestination(receiver, basin, lakeFraction)
        if (basinDestination != null) return basinDestination
        if (receiver in 0 until total) {
            return if (world.fields.landMask[receiver / size][receiver % size]) landDestination(cell, receiver)
            else oceanDestination(receiver)
        }
        return boundaryDestination(cell, x, y)
    }

    private fun basinOrLakeDestination(receiver: Int, basin: Int, lakeFraction: Double): Pair<String, String>? = when {
        basin >= 0 && lakeFraction > 0.0 -> lakeNode.getValue(basin) to "DRY_BASIN_RUNOFF"
        receiver in 0 until total && floodedLakeAt[receiver] >= 0 -> lakeNode.getValue(floodedLakeAt[receiver]) to
            if (basin >= 0) "DRY_BASIN_RUNOFF" else "LAKE_INLET"
        basin >= 0 && receiver in 0 until total && lakeAt[receiver] == basin -> "cell:$receiver" to "DRY_BASIN_RUNOFF"
        else -> null
    }

    private fun landDestination(cell: Int, receiver: Int): Pair<String, String> {
        val dx = kotlin.math.abs(cell % size - receiver % size)
        val dy = kotlin.math.abs(cell / size - receiver / size)
        val compressedOutlet = (dx > 1 || dy > 1) && h.basins.any { it.outletCell == receiver && cell in it.cells }
        return "cell:$receiver" to if (compressedOutlet) "INTERNAL_DEPRESSION_DRAINAGE" else "RASTER_D8"
    }

    private fun oceanDestination(receiver: Int): Pair<String, String> {
        val destination = "ocean:$receiver"
        nodes += EffectiveHydrologyNode(destination, "OCEAN_OUTLET")
        terminals += destination
        return destination to "OCEAN_DISCHARGE"
    }

    private fun boundaryDestination(cell: Int, x: Int, y: Int): Pair<String, String> {
        require(x == 0 || y == 0 || x == size - 1 || y == size - 1) {
            "Interior land cell $cell has no downstream receiver"
        }
        val destination = "boundary:$cell"
        nodes += EffectiveHydrologyNode(destination, "WORLD_BOUNDARY_OUTLET")
        terminals += destination
        return destination to "WORLD_BOUNDARY_DISCHARGE"
    }

    private fun addLakeOverflowEdges() {
        for (lake in resolved.cascadeNodes) {
            if (!resolved.lakes.getValue(lake.id).spills) continue
            appendLakeOverflowEdge(lake)
        }
    }

    private fun appendLakeOverflowEdge(lake: ConservativeLakeCascadeNode) {
        val outlet = lake.outletCell
        val destination = lakeDestination(lake, outlet)
        addOutletNode(destination)
        val spillPort = spillPort(lake, outlet)
        require(spillPort in 0 until total && outlet in 0 until total &&
            kotlin.math.abs(spillPort % size - outlet % size) <= 1 &&
            kotlin.math.abs(spillPort / size - outlet / size) <= 1 && spillPort != outlet) {
            "Invalid physical spillway ${lake.id}: $spillPort -> $outlet"
        }
        edges += EffectiveFlowEdge("lake-overflow:${lake.id}", lakeNode.getValue(lake.id), destination, 0.0,
            "LAKE_OVERFLOW", spillPort,
            "Lake spill port $spillPort -> adjacent outlet $outlet at ${lake.input.spillwayElevationM} m")
    }

    private fun lakeDestination(lake: ConservativeLakeCascadeNode, outlet: Int): String = when {
        lake.downstreamLakeId != null -> lakeNode.getValue(lake.downstreamLakeId)
        outlet in 0 until total && lakeAt[outlet] >= 0 -> lakeNode.getValue(lakeAt[outlet])
        outlet in 0 until total && !world.fields.landMask[outlet / size][outlet % size] -> "ocean:$outlet"
        outlet in 0 until total && cellNodeExists[outlet] -> "cell:$outlet"
        outlet in 0 until total && isBoundary(outlet) -> "boundary:$outlet"
        else -> error("Invalid conservative lake outlet $outlet for lake ${lake.id}")
    }

    private fun isBoundary(cell: Int): Boolean = cell % size == 0 || cell / size == 0 ||
        cell % size == size - 1 || cell / size == size - 1

    private fun addOutletNode(destination: String) {
        if (destination.startsWith("ocean:")) {
            nodes += EffectiveHydrologyNode(destination, "OCEAN_OUTLET")
            terminals += destination
        }
        if (destination.startsWith("boundary:")) {
            nodes += EffectiveHydrologyNode(destination, "WORLD_BOUNDARY_OUTLET")
            terminals += destination
        }
    }

    private fun spillPort(lake: ConservativeLakeCascadeNode, outlet: Int): Int =
        lake.spillCell.takeIf { it in 0 until total } ?: lake.input.cells.map { it.cellId }.firstOrNull { cell ->
            kotlin.math.abs(cell % size - outlet % size) <= 1 &&
                kotlin.math.abs(cell / size - outlet / size) <= 1 && cell != outlet
        } ?: -1

    private fun result(): ConservativeEffectiveHydrologyTopology = ConservativeEffectiveHydrologyTopology(
        nodes, edges, sources, losses, lakeEquilibria, terminals, routingReceivers, lakeNode, lakeIdByNodeId,
        cascadeById, floodedLakeAt
    )
}


internal data class LegacyEffectiveHydrologyTopology(
    val nodes: MutableList<EffectiveHydrologyNode>,
    val edges: MutableList<EffectiveFlowEdge>,
    val sources: MutableList<HydrologicalSource>,
    val losses: MutableList<HydrologicalLoss>,
    val lakeEquilibria: MutableList<LakeEquilibriumRecord>,
    val terminals: MutableSet<String>,
    val lakeAt: IntArray,
    val lakeNodeIds: List<String>
)

/** Constructs legacy graph identities and physical records while retaining legacy lake policy. */
internal object LegacyEffectiveHydrologyTopologyPreparation {
    fun prepare(world: GeneratedWorld): LegacyEffectiveHydrologyTopology = LegacyEffectiveHydrologyTopologyBuilder(world).build()
}

/** Owns legacy topology buffers while retaining legacy lake geometry and flow ownership. */
private class LegacyEffectiveHydrologyTopologyBuilder(private val world: GeneratedWorld) {
    private val h = world.hydrology
    private val size = world.size
    private val total = size * size
    private val lakeAt = lakeOwnership()
    private val lakeNodeIds = h.lakes.mapIndexed { index, lake -> "lake:${lake.cells.minOrNull() ?: index}" }
    private val nodes = mutableListOf<EffectiveHydrologyNode>()
    private val edges = mutableListOf<EffectiveFlowEdge>()
    private val sources = mutableListOf<HydrologicalSource>()
    private val losses = mutableListOf<HydrologicalLoss>()
    private val lakeEquilibria = mutableListOf<LakeEquilibriumRecord>()
    private val terminals = mutableSetOf<String>()

    fun build(): LegacyEffectiveHydrologyTopology {
        addLandTopology()
        addLakeTopology()
        return LegacyEffectiveHydrologyTopology(nodes, edges, sources, losses, lakeEquilibria, terminals,
            lakeAt, lakeNodeIds)
    }

    private fun lakeOwnership(): IntArray {
        val ownership = IntArray(total) { -1 }
        h.lakes.forEachIndexed { lakeIndex, lake ->
            lake.cells.forEach { cell ->
                require(cell in 0 until total) { "Lake $lakeIndex contains invalid cell $cell" }
                require(ownership[cell] < 0) { "Overlapping flooded-cell ownership at $cell" }
                ownership[cell] = lakeIndex
            }
        }
        return ownership
    }

    private fun addLandTopology() {
        for (cell in 0 until total) {
            val x = cell % size
            val y = cell / size
            if (!world.fields.landMask[y][x] || lakeAt[cell] >= 0) continue
            appendLandRecord(cell, x, y)
        }
    }

    private fun appendLandRecord(cell: Int, x: Int, y: Int) {
        val from = "cell:$cell"
        nodes += EffectiveHydrologyNode(from, "RASTER_DRAINAGE")
        val precipitation = world.fields.precipitationMmPerYear[y][x].toDouble() *
            h.cellSizeMeters.toDouble().let { it * it } / 1000.0
        val evaporation = h.landEvaporationM3PerYear[cell].toDouble()
        val infiltration = h.landInfiltrationM3PerYear[cell].toDouble()
        sources += HydrologicalSource("land-precipitation:$cell", from, precipitation, "LAND_PRECIPITATION", cell)
        if (evaporation > 0.0) losses += HydrologicalLoss("land-evaporation:$cell", from, evaporation, "LAND_EVAPORATION")
        if (infiltration > 0.0) losses += HydrologicalLoss("land-infiltration:$cell", from, infiltration, "LAND_INFILTRATION")
        val receiver = h.downstream[cell]
        require(receiver >= -1) { "Invalid downstream sentinel $receiver at cell $cell" }
        require(receiver < total || receiver == -1) { "Downstream receiver $receiver is outside raster at cell $cell" }
        require(receiver >= 0 || isBoundary(x, y)) { "Interior land cell $cell has no downstream receiver" }
        appendLandEdge(cell, from, receiver, x, y)
    }

    private fun appendLandEdge(cell: Int, from: String, receiver: Int, x: Int, y: Int) {
        val destination = landDestination(cell, receiver, x, y) ?: return
        val (to, type) = destination
        edges += EffectiveFlowEdge("$type:$cell:$receiver", from, to, 0.0, type, cell,
            "D8 topology; volume recomputed from physical sources")
    }

    private fun landDestination(cell: Int, receiver: Int, x: Int, y: Int): Pair<String, String>? = when {
        receiver in 0 until total && lakeAt[receiver] >= 0 ->
            "lake-node:${lakeNodeIds[lakeAt[receiver]]}" to "LAKE_INLET"
        receiver in 0 until total && world.fields.landMask[receiver / size][receiver % size] ->
            "cell:$receiver" to "RASTER_D8"
        receiver in 0 until total && !world.fields.landMask[receiver / size][receiver % size] ->
            oceanDestination(receiver)
        receiver < 0 && isBoundary(x, y) -> boundaryDestination(cell)
        else -> null
    }

    private fun oceanDestination(receiver: Int): Pair<String, String> {
        val destination = "ocean:$receiver"
        nodes += EffectiveHydrologyNode(destination, "OCEAN_OUTLET")
        terminals += destination
        return destination to "OCEAN_DISCHARGE"
    }

    private fun boundaryDestination(cell: Int): Pair<String, String> {
        val destination = "boundary:$cell"
        nodes += EffectiveHydrologyNode(destination, "WORLD_BOUNDARY_OUTLET")
        terminals += destination
        return destination to "WORLD_BOUNDARY_DISCHARGE"
    }

    private fun isBoundary(x: Int, y: Int): Boolean = x == 0 || y == 0 || x == size - 1 || y == size - 1

    private fun addLakeTopology() {
        h.lakes.forEachIndexed { index, lake -> appendLakeRecord(index, lake) }
    }

    private fun appendLakeRecord(index: Int, lake: Lake) {
        val id = "lake-node:${lakeNodeIds[index]}"
        nodes += EffectiveHydrologyNode(id, if (lake.endorheic) "ENDORHEIC_LAKE" else "LAKE")
        val spillway = h.basins[lake.basinId].spillElevationMeters.toDouble()
        lakeEquilibria += LakeEquilibriumRecord(id, lake.surfaceElevationMeters.toDouble(), spillway,
            lake.overflowM3PerYear, !lake.endorheic)
        appendLakeSources(index, lake, id)
        if (lake.evaporationLossM3PerYear > 0.0) losses += HydrologicalLoss(
            "lake-evaporation:${lakeNodeIds[index]}", id, lake.evaporationLossM3PerYear, "LAKE_EVAPORATION")
        if (lake.infiltrationLossM3PerYear > 0.0) losses += HydrologicalLoss(
            "lake-infiltration:${lakeNodeIds[index]}", id, lake.infiltrationLossM3PerYear, "LAKE_INFILTRATION")
        if (!lake.endorheic) appendLakeOverflow(index, lake, id)
    }

    private fun appendLakeSources(index: Int, lake: Lake, id: String) {
        lake.cells.forEach { cell ->
            val precipitation = world.fields.precipitationMmPerYear[cell / size][cell % size].toDouble() *
                h.cellSizeMeters.toDouble().let { it * it } / 1000.0
            sources += HydrologicalSource("lake-precipitation:${lakeNodeIds[index]}:$cell", id,
                precipitation, "LAKE_PRECIPITATION", cell)
        }
    }

    private fun appendLakeOverflow(index: Int, lake: Lake, id: String) {
        val outlet = lake.outletCell
        require(outlet >= -1) { "Invalid lake outlet sentinel $outlet" }
        val destination = lakeDestination(index, lake, outlet)
        addTerminalNode(destination)
        edges += EffectiveFlowEdge("lake-overflow:${lakeNodeIds[index]}", id, destination, 0.0,
            "LAKE_OVERFLOW", outlet.takeIf { it in 0 until total },
            "legacy lake geometry; overflow recomputed from effective inflow")
    }

    private fun lakeDestination(index: Int, lake: Lake, outlet: Int): String = when {
        outlet == -1 -> "boundary:lake:${lakeNodeIds[index]}"
        outlet !in 0 until total -> error("Invalid lake outlet reference $outlet")
        lakeAt[outlet] >= 0 -> "lake-node:${lakeNodeIds[lakeAt[outlet]]}"
        !world.fields.landMask[outlet / size][outlet % size] -> "ocean:$outlet"
        else -> "cell:$outlet"
    }

    private fun addTerminalNode(destination: String) {
        if (destination.startsWith("ocean:")) {
            nodes += EffectiveHydrologyNode(destination, "OCEAN_OUTLET")
            terminals += destination
        }
        if (destination.startsWith("boundary:")) {
            nodes += EffectiveHydrologyNode(destination, "WORLD_BOUNDARY_OUTLET")
            terminals += destination
        }
    }
}
