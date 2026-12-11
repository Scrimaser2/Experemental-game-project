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
    fun prepare(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1): ConservativeEffectiveHydrologyTopology {
        val h = world.hydrology
        val size = world.size
        val total = size * size
        val routingReceivers = resolved.routingReceivers.takeIf { it.size == total } ?: h.downstream
        val lakeAt = IntArray(total) { -1 }
        resolved.lakeOwnerByCell.forEach { (cell, lakeId) ->
            require(cell in 0 until total) { "Conservative lake contains invalid cell $cell" }
            require(lakeId in resolved.lakes) { "Missing solved lake $lakeId for cell $cell" }
            require(lakeAt[cell] == -1) { "Overlapping conservative lake ownership at cell $cell" }
            lakeAt[cell] = lakeId
        }
        val lakeNode = resolved.lakes.keys.associateWith { "lake-node:$it" }
        val nodes = mutableListOf<EffectiveHydrologyNode>()
        val edges = mutableListOf<EffectiveFlowEdge>()
        val sources = mutableListOf<HydrologicalSource>()
        val losses = mutableListOf<HydrologicalLoss>()
        val lakeEquilibria = mutableListOf<LakeEquilibriumRecord>()
        val terminals = mutableSetOf<String>()
        val fractionByCell = DoubleArray(total)
        val floodedLakeAt = IntArray(total) { -1 }
        val cellNodeExists = BooleanArray(total)
        val lakeIdByNodeId = lakeNode.entries.associate { (lakeId, nodeId) -> nodeId to lakeId }
        val cascadeById = resolved.cascadeNodes.associateBy { it.id }
        resolved.lakes.forEach { (lakeId, solution) ->
            val nodeId = lakeNode.getValue(lakeId)
            nodes += EffectiveHydrologyNode(nodeId, if (solution.spills) "LAKE" else "ENDORHEIC_LAKE")
            val spillway = cascadeById.getValue(lakeId).input.spillwayElevationM
            lakeEquilibria += LakeEquilibriumRecord(nodeId, solution.surfaceElevationM, spillway, solution.overflowM3PerYear, solution.spills)
            solution.floodedFractions.forEach { (cell, fraction) ->
                fractionByCell[cell] = fraction
                if (fraction > 0.0) floodedLakeAt[cell] = lakeId
            }
            val input = resolved.lakeInputs.getValue(lakeId)
            input.cells.forEach { term ->
                val fraction = solution.floodedFractions.getValue(term.cellId)
                val source = term.precipitationM3PerYear * fraction
                sources += HydrologicalSource("lake-precipitation:$lakeId:${term.cellId}", nodeId, source, "LAKE_PRECIPITATION", term.cellId)
            }
            if (solution.evaporationM3PerYear > 0.0) losses += HydrologicalLoss("lake-evaporation:$lakeId", nodeId, solution.evaporationM3PerYear, "LAKE_EVAPORATION")
            if (solution.infiltrationM3PerYear > 0.0) losses += HydrologicalLoss("lake-infiltration:$lakeId", nodeId, solution.infiltrationM3PerYear, "LAKE_INFILTRATION")
        }
        for (cell in 0 until total) {
            val x = cell % size; val y = cell / size
            if (!world.fields.landMask[y][x]) continue
            val basin = lakeAt[cell]
            val lakeFraction = if (basin >= 0) fractionByCell[cell] else 0.0
            val dryFraction = 1.0 - lakeFraction
            if (dryFraction <= 1e-12) continue
            val nodeId = "cell:$cell"
            nodes += EffectiveHydrologyNode(nodeId, "RASTER_DRAINAGE")
            cellNodeExists[cell] = true
            val precipitationMm = world.fields.precipitationMmPerYear[y][x].toDouble()
            val evaporationMm = minOf(precipitationMm, world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
            val infiltrationMm = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), precipitationMm - evaporationMm)
            val precipitation = precipitationMm * h.cellSizeMeters.toDouble().let { it * it } / 1000.0
            sources += HydrologicalSource("land-precipitation:$cell", nodeId, precipitation * dryFraction, "LAND_PRECIPITATION", cell)
            val evaporation = evaporationMm * h.cellSizeMeters.toDouble().let { it * it } / 1000.0 * dryFraction
            val infiltration = infiltrationMm * h.cellSizeMeters.toDouble().let { it * it } / 1000.0 * dryFraction
            if (evaporation > 0.0) losses += HydrologicalLoss("land-evaporation:$cell", nodeId, evaporation, "LAND_EVAPORATION")
            if (infiltration > 0.0) losses += HydrologicalLoss("land-infiltration:$cell", nodeId, infiltration, "LAND_INFILTRATION")
            val receiver = routingReceivers[cell]
            require(receiver >= -1 && (receiver < total || receiver == -1)) { "Invalid downstream receiver $receiver at cell $cell" }
            val target: String
            val type: String
            if (basin >= 0 && lakeFraction > 0.0) {
                target = lakeNode.getValue(basin)
                type = "DRY_BASIN_RUNOFF"
            } else if (receiver in 0 until total && floodedLakeAt[receiver] >= 0) {
                target = lakeNode.getValue(floodedLakeAt[receiver])
                type = if (basin >= 0) "DRY_BASIN_RUNOFF" else "LAKE_INLET"
            } else if (basin >= 0 && receiver in 0 until total && lakeAt[receiver] == basin) {
                target = "cell:$receiver"
                type = "DRY_BASIN_RUNOFF"
            } else if (receiver in 0 until total && world.fields.landMask[receiver / size][receiver % size]) {
                target = "cell:$receiver"
                val dx = kotlin.math.abs(cell % size - receiver % size)
                val dy = kotlin.math.abs(cell / size - receiver / size)
                val compressedDepressionOutlet = (dx > 1 || dy > 1) &&
                    h.basins.any { it.outletCell == receiver && cell in it.cells }
                type = if (compressedDepressionOutlet) "INTERNAL_DEPRESSION_DRAINAGE" else "RASTER_D8"
            } else if (receiver in 0 until total) {
                target = "ocean:$receiver"
                nodes += EffectiveHydrologyNode(target, "OCEAN_OUTLET")
                terminals += target
                type = "OCEAN_DISCHARGE"
            } else {
                require(x == 0 || y == 0 || x == size - 1 || y == size - 1) { "Interior land cell $cell has no downstream receiver" }
                target = "boundary:$cell"
                nodes += EffectiveHydrologyNode(target, "WORLD_BOUNDARY_OUTLET")
                terminals += target
                type = "WORLD_BOUNDARY_DISCHARGE"
            }
            edges += EffectiveFlowEdge("$type:$cell:$receiver", nodeId, target, 0.0, type, cell, "Conservative source ownership and D8 routing")
        }
        for (lake in resolved.cascadeNodes) {
            val solution = resolved.lakes.getValue(lake.id)
            if (!solution.spills) continue
            val outlet = lake.outletCell
            val to = when {
                lake.downstreamLakeId != null -> lakeNode.getValue(lake.downstreamLakeId)
                outlet in 0 until total && lakeAt[outlet] >= 0 -> lakeNode.getValue(lakeAt[outlet])
                outlet in 0 until total && !world.fields.landMask[outlet / size][outlet % size] -> "ocean:$outlet"
                outlet in 0 until total && cellNodeExists[outlet] -> "cell:$outlet"
                outlet in 0 until total && (outlet % size == 0 || outlet / size == 0 || outlet % size == size - 1 || outlet / size == size - 1) -> "boundary:$outlet"
                else -> error("Invalid conservative lake outlet $outlet for lake ${lake.id}")
            }
            if (to.startsWith("ocean:")) { nodes += EffectiveHydrologyNode(to, "OCEAN_OUTLET"); terminals += to }
            if (to.startsWith("boundary:")) { nodes += EffectiveHydrologyNode(to, "WORLD_BOUNDARY_OUTLET"); terminals += to }
            val spillPort = lake.spillCell.takeIf { it in 0 until total } ?: lake.input.cells
                .map { it.cellId }.firstOrNull { cell ->
                    kotlin.math.abs(cell % size - outlet % size) <= 1 &&
                        kotlin.math.abs(cell / size - outlet / size) <= 1 && cell != outlet
                } ?: -1
            require(spillPort in 0 until total && outlet in 0 until total &&
                kotlin.math.abs(spillPort % size - outlet % size) <= 1 &&
                kotlin.math.abs(spillPort / size - outlet / size) <= 1 && spillPort != outlet) {
                "Invalid physical spillway ${lake.id}: $spillPort -> $outlet"
            }
            edges += EffectiveFlowEdge("lake-overflow:${lake.id}", lakeNode.getValue(lake.id), to, 0.0, "LAKE_OVERFLOW", spillPort, "Lake spill port $spillPort -> adjacent outlet $outlet at ${lake.input.spillwayElevationM} m")
        }
        return ConservativeEffectiveHydrologyTopology(nodes, edges, sources, losses, lakeEquilibria, terminals,
            routingReceivers, lakeNode, lakeIdByNodeId, cascadeById, floodedLakeAt)
    }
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
    fun prepare(world: GeneratedWorld): LegacyEffectiveHydrologyTopology {
        val h = world.hydrology
        val size = world.size
        val total = size * size
        val lakeAt = IntArray(total) { -1 }
        h.lakes.forEachIndexed { lakeIndex, lake ->
            lake.cells.forEach { cell ->
                require(cell in 0 until total) { "Lake $lakeIndex contains invalid cell $cell" }
                require(lakeAt[cell] < 0) { "Overlapping flooded-cell ownership at $cell" }
                lakeAt[cell] = lakeIndex
            }
        }
        val lakeNodeIds = h.lakes.mapIndexed { index, lake -> "lake:${lake.cells.minOrNull() ?: index}" }
        val nodes = mutableListOf<EffectiveHydrologyNode>()
        val edges = mutableListOf<EffectiveFlowEdge>()
        val sources = mutableListOf<HydrologicalSource>()
        val losses = mutableListOf<HydrologicalLoss>()
        val lakeEquilibria = mutableListOf<LakeEquilibriumRecord>()
        val terminals = mutableSetOf<String>()
        for (cell in 0 until total) {
            val x = cell % size
            val y = cell / size
            if (!world.fields.landMask[y][x] || lakeAt[cell] >= 0) continue
            val from = "cell:$cell"
            nodes += EffectiveHydrologyNode(from, "RASTER_DRAINAGE")
            val precipitation = world.fields.precipitationMmPerYear[y][x].toDouble() * h.cellSizeMeters.toDouble().let { it * it } / 1000.0
            val evaporation = h.landEvaporationM3PerYear[cell].toDouble()
            val infiltration = h.landInfiltrationM3PerYear[cell].toDouble()
            sources += HydrologicalSource("land-precipitation:$cell", from, precipitation, "LAND_PRECIPITATION", cell)
            if (evaporation > 0.0) losses += HydrologicalLoss("land-evaporation:$cell", from, evaporation, "LAND_EVAPORATION")
            if (infiltration > 0.0) losses += HydrologicalLoss("land-infiltration:$cell", from, infiltration, "LAND_INFILTRATION")
            val receiver = h.downstream[cell]
            require(receiver >= -1) { "Invalid downstream sentinel $receiver at cell $cell" }
            require(receiver < total || receiver == -1) { "Downstream receiver $receiver is outside raster at cell $cell" }
            require(receiver >= 0 || x == 0 || y == 0 || x == size - 1 || y == size - 1) {
                "Interior land cell $cell has no downstream receiver"
            }
            val to: String
            val type: String
            if (receiver in 0 until total && lakeAt[receiver] >= 0) {
                to = "lake-node:${lakeNodeIds[lakeAt[receiver]]}"
                type = "LAKE_INLET"
            } else if (receiver in 0 until total && world.fields.landMask[receiver / size][receiver % size]) {
                to = "cell:$receiver"
                type = "RASTER_D8"
            } else if (receiver in 0 until total && !world.fields.landMask[receiver / size][receiver % size]) {
                to = "ocean:$receiver"
                nodes += EffectiveHydrologyNode(to, "OCEAN_OUTLET")
                terminals += to
                type = "OCEAN_DISCHARGE"
            } else if (receiver < 0 && (x == 0 || y == 0 || x == size - 1 || y == size - 1)) {
                to = "boundary:$cell"
                nodes += EffectiveHydrologyNode(to, "WORLD_BOUNDARY_OUTLET")
                terminals += to
                type = "WORLD_BOUNDARY_DISCHARGE"
            } else {
                continue
            }
            edges += EffectiveFlowEdge("$type:$cell:$receiver", from, to, 0.0, type, cell, "D8 topology; volume recomputed from physical sources")
        }
        h.lakes.forEachIndexed { index, lake ->
            val id = "lake-node:${lakeNodeIds[index]}"
            nodes += EffectiveHydrologyNode(id, if (lake.endorheic) "ENDORHEIC_LAKE" else "LAKE")
            lakeEquilibria += LakeEquilibriumRecord(id, lake.surfaceElevationMeters.toDouble(), h.basins[lake.basinId].spillElevationMeters.toDouble(), lake.overflowM3PerYear, !lake.endorheic)
            lake.cells.forEach { cell ->
                val precipitation = world.fields.precipitationMmPerYear[cell / size][cell % size].toDouble() * h.cellSizeMeters.toDouble().let { it * it } / 1000.0
                sources += HydrologicalSource("lake-precipitation:${lakeNodeIds[index]}:$cell", id, precipitation, "LAKE_PRECIPITATION", cell)
            }
            if (lake.evaporationLossM3PerYear > 0.0) losses += HydrologicalLoss("lake-evaporation:${lakeNodeIds[index]}", id, lake.evaporationLossM3PerYear, "LAKE_EVAPORATION")
            if (lake.infiltrationLossM3PerYear > 0.0) losses += HydrologicalLoss("lake-infiltration:${lakeNodeIds[index]}", id, lake.infiltrationLossM3PerYear, "LAKE_INFILTRATION")
            if (!lake.endorheic) {
                val outlet = lake.outletCell
                require(outlet >= -1) { "Invalid lake outlet sentinel $outlet" }
                val to = when {
                    outlet == -1 -> "boundary:lake:${lakeNodeIds[index]}"
                    outlet !in 0 until total -> error("Invalid lake outlet reference $outlet")
                    lakeAt[outlet] >= 0 -> "lake-node:${lakeNodeIds[lakeAt[outlet]]}"
                    !world.fields.landMask[outlet / size][outlet % size] -> "ocean:$outlet"
                    else -> "cell:$outlet"
                }
                if (to.startsWith("ocean:")) {
                    nodes += EffectiveHydrologyNode(to, "OCEAN_OUTLET")
                    terminals += to
                }
                if (to.startsWith("boundary:")) {
                    nodes += EffectiveHydrologyNode(to, "WORLD_BOUNDARY_OUTLET")
                    terminals += to
                }
                edges += EffectiveFlowEdge("lake-overflow:${lakeNodeIds[index]}", id, to, 0.0, "LAKE_OVERFLOW", outlet.takeIf { it in 0 until total }, "legacy lake geometry; overflow recomputed from effective inflow")
            }
        }
        return LegacyEffectiveHydrologyTopology(nodes, edges, sources, losses, lakeEquilibria, terminals, lakeAt, lakeNodeIds)
    }
}
