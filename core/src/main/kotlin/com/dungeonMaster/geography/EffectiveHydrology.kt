package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.ConservativeHydrologyResultV1

/** Versioned accounting graph for conservative hydrology experiments. Fluxes are annual m³. */
data class EffectiveHydrologyGraphV1(
    val nodes: List<EffectiveHydrologyNode>,
    val edges: List<EffectiveFlowEdge>,
    val sources: List<HydrologicalSource>,
    val losses: List<HydrologicalLoss>,
    val terminals: Set<String>,
    val lakeEquilibria: List<LakeEquilibriumRecord> = emptyList(),
    /** Per-cell receiver state shared with the conservative solver, including internal basin routes. */
    val routingReceivers: List<Int> = emptyList(),
    /** Physical flooded-cell ownership used to validate a lake transfer's actual destination. */
    val floodedLakeByCell: Map<Int, String> = emptyMap(),
    /** Priority-Flood surface declared by the conservative router. */
    val conditionedElevationByCell: List<Double> = emptyList(),
    /** Authoritative geometric spillway transition for each logical lake node. */
    val spillwayByLakeNode: Map<String, Pair<Int, Int>> = emptyMap(),
    /** Candidate parent-basin ownership, including dry cells, used for accounting attribution. */
    val lakeOwnershipByCell: Map<Int, String> = emptyMap()
)

data class EffectiveHydrologyNode(val id: String, val kind: String, val storageChangeM3PerYear: Double = 0.0)
data class RasterCoordinate(val x: Int, val y: Int)
data class EffectiveFlowEdge(
    val id: String,
    val from: String,
    val to: String,
    val annualVolumeM3: Double,
    val type: String,
    val parentCell: Int? = null,
    val provenance: String,
    /** Trace metadata for a compressed logical transfer; never an additional active flow. */
    val parentRasterPath: List<Int> = emptyList(),
    val entryCoordinate: RasterCoordinate? = null,
    val exitCoordinate: RasterCoordinate? = null,
    val lakeSemantics: String? = null,
    val parentCatchmentId: Int? = null,
    val spatialStatus: String = "UNRECONSTRUCTED"
)
data class HydrologicalSource(val id: String, val nodeId: String, val annualVolumeM3: Double, val type: String, val physicalCellId: Int? = null)
data class HydrologicalLoss(val id: String, val nodeId: String, val annualVolumeM3: Double, val type: String)
data class EffectiveWaterBalance(val nodeId: String, val incomingM3: Double, val sourcesM3: Double,
    val outgoingM3: Double, val lossesM3: Double, val storageChangeM3: Double, val residualM3: Double)
data class EffectiveHydrologyAudit(val valid: Boolean, val issues: List<String>, val balances: List<EffectiveWaterBalance>)
data class SpatialPathAudit(
    val valid: Boolean,
    val issues: List<String>,
    val unsupportedEdgeIds: List<String>,
    val uphillOriginalTransitions: Int = 0,
    val uphillConditionedTransitions: Int = 0,
    val maximumPositiveOriginalDelta: Double = 0.0,
    val maximumPositiveConditionedDelta: Double = 0.0,
    val conditionedToleranceViolations: Int = 0
)
data class LakeEquilibriumRecord(
    val lakeNodeId: String,
    val surfaceElevationM: Double,
    val spillwayElevationM: Double,
    val overflowM3PerYear: Double,
    val spills: Boolean
)

/** Builds a conservative candidate graph from legacy topology and geometry, preserving the legacy result. */
internal object EffectiveHydrologyGraphBuilder {
    /** Builds edges and physical source ownership from the newly solved lake fractions and cascade. */
    fun fromConservative(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1): EffectiveHydrologyGraphV1 {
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
        val uniqueNodes = nodes.distinctBy { it.id }
        val nodeById = uniqueNodes.associateBy { it.id }
        val incomingEdges = edges.groupBy { it.to }
        val outgoingEdges = edges.groupBy { it.from }
        val indegree = uniqueNodes.associate { it.id to incomingEdges[it.id].orEmpty().size }.toMutableMap()
        val ready = java.util.PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val order = mutableListOf<String>()
        while (ready.isNotEmpty()) {
            val id = ready.remove(); order += id
            outgoingEdges[id].orEmpty().forEach { edge ->
                require(edge.to in indegree) { "Missing destination node ${edge.to}" }
                indegree[edge.to] = indegree.getValue(edge.to) - 1
                if (indegree.getValue(edge.to) == 0) ready += edge.to
            }
        }
        require(order.size == uniqueNodes.size) { "Conservative effective graph contains a cycle" }
        val inFlow = uniqueNodes.associate { it.id to 0.0 }.toMutableMap()
        val sourceTotals = sources.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val lossTotals = losses.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val volumes = mutableMapOf<String, Double>()
        order.forEach { id ->
            val node = nodeById.getValue(id)
            val available = inFlow.getValue(id) + (sourceTotals[id] ?: 0.0)
            val out = if (node.kind == "LAKE") resolved.lakes.getValue(lakeIdByNodeId.getValue(id)).overflowM3PerYear
                else if (node.kind.endsWith("OUTLET")) 0.0 else (available - (lossTotals[id] ?: 0.0)).coerceAtLeast(0.0)
            outgoingEdges[id].orEmpty().forEach { edge ->
                val amount = if (edge.type == "LAKE_OVERFLOW") out else (available - (lossTotals[id] ?: 0.0)).coerceAtLeast(0.0)
                require(amount.isFinite() && amount >= 0.0) { "Invalid computed flow on ${edge.id}" }
                volumes[edge.id] = amount
                inFlow[edge.to] = inFlow.getValue(edge.to) + amount
            }
        }
        require(volumes.size == edges.size) { "Unresolved conservative effective edges" }
        val spatialEdges = edges.map { edge ->
            val start = edge.parentCell
            val destinationLake = lakeIdByNodeId[edge.to]
            val path = mutableListOf<Int>()
            var spatialStatus = "RECONSTRUCTED"
            if (start != null && start in 0 until total) {
                path += start
                if (edge.type == "INTERNAL_DEPRESSION_DRAINAGE") {
                    val destination = edge.to.substringAfter(':').toIntOrNull() ?: -1
                    var at: Int = start
                    val seen = HashSet<Int>()
                    while (at in 0 until total && at != destination && seen.add(at)) {
                        val next = routingReceivers[at] ?: -1
                        if (next !in 0 until total) break
                        path += next
                        at = next
                    }
                    if (at != destination) spatialStatus = "UNSUPPORTED_NO_ROUTING_PATH_TO_OUTLET"
                } else if (edge.type == "LAKE_OVERFLOW") {
                    val sourceLakeId = lakeIdByNodeId[edge.from]
                    val spill = sourceLakeId?.let { cascadeById[it]?.spillCell } ?: -1
                    val outlet = sourceLakeId?.let { cascadeById[it]?.outletCell } ?: -1
                    if (spill != start || outlet !in 0 until total) {
                        spatialStatus = "UNSUPPORTED_INVALID_SPILLWAY_PORT"
                    } else {
                        path += outlet
                        if (destinationLake != null && floodedLakeAt[outlet] != destinationLake) {
                            var at = outlet
                            var steps = 0
                            while (at in 0 until total && floodedLakeAt[at] != destinationLake && steps++ < total) {
                                val next = routingReceivers[at]
                                if (next !in 0 until total) break
                                path += next
                                at = next
                            }
                            if (floodedLakeAt[at] != destinationLake) spatialStatus = "UNSUPPORTED_NO_D8_PATH_TO_LAKE"
                        }
                    }
                } else if (destinationLake != null && edge.type in setOf("DRY_BASIN_RUNOFF", "LAKE_INLET", "LAKE_OVERFLOW")) {
                    var at: Int = start
                    var steps = 0
                    while (floodedLakeAt[at] != destinationLake && steps++ < total) {
                        val next = routingReceivers[at]
                        if (next !in 0 until total) break
                        path += next
                        at = next
                    }
                    if (floodedLakeAt[at] != destinationLake) spatialStatus = "UNSUPPORTED_NO_D8_PATH_TO_LAKE"
                } else if (edge.to.startsWith("cell:") || edge.to.startsWith("ocean:")) {
                    val receiver = edge.to.substringAfter(':').toIntOrNull()
                    if (receiver != null && receiver != start) path += receiver
                }
            } else spatialStatus = "UNSUPPORTED_NO_PARENT_CELL"
            if (spatialStatus == "RECONSTRUCTED") {
                val nonAdjacent = path.zipWithNext().firstOrNull { (from, to) ->
                    val dx = kotlin.math.abs(from % size - to % size)
                    val dy = kotlin.math.abs(from / size - to / size)
                    dx > 1 || dy > 1 || (dx == 0 && dy == 0)
                }
                if (nonAdjacent != null) spatialStatus = "UNSUPPORTED_NON_ADJACENT_PATH_STEP:${nonAdjacent.first}:${nonAdjacent.second}"
                else {
                    val receiverMismatch = if (edge.type == "LAKE_OVERFLOW") null else
                        path.zipWithNext().firstOrNull { (from, to) -> routingReceivers[from] != to }
                    if (receiverMismatch != null) spatialStatus = "UNSUPPORTED_RECEIVER_IDENTITY_MISMATCH:${receiverMismatch.first}:${receiverMismatch.second}"
                }
            }
            fun coordinate(cell: Int?) = cell?.takeIf { it in 0 until total }?.let { RasterCoordinate(it % size, it / size) }
            edge.copy(
                annualVolumeM3 = volumes.getValue(edge.id), parentRasterPath = path,
                entryCoordinate = coordinate(path.firstOrNull()), exitCoordinate = coordinate(path.lastOrNull()),
                lakeSemantics = edge.type.takeIf { it.contains("LAKE") || it == "DRY_BASIN_RUNOFF" },
                parentCatchmentId = start?.takeIf { it in 0 until total }?.let { h.watershedIds[it] },
                spatialStatus = spatialStatus
            )
        }
        val floodedLakeByCell = buildMap<Int, String> {
            for (cell in floodedLakeAt.indices) {
                val lakeId = floodedLakeAt[cell]
                if (lakeId >= 0) put(cell, lakeNode.getValue(lakeId))
            }
        }
        return EffectiveHydrologyGraphV1(uniqueNodes, spatialEdges, sources, losses, terminals,
            lakeEquilibria, routingReceivers.toList(), floodedLakeByCell,
            resolved.conditionedSurface.map { it.toDouble() },
            resolved.cascadeNodes.associate { lakeNode.getValue(it.id) to (it.spillCell to it.outletCell) },
            resolved.lakeOwnerByCell.mapValues { (_, lakeId) -> lakeNode.getValue(lakeId) })
    }

    fun fromLegacy(world: GeneratedWorld): EffectiveHydrologyGraphV1 {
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
        val incomingEdges = edges.groupBy { it.to }
        val outgoingEdges = edges.groupBy { it.from }
        val nodeById = nodes.associateBy { it.id }
        val indegree = nodes.associate { it.id to incomingEdges[it.id].orEmpty().size }.toMutableMap()
        val ready = java.util.PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val order = mutableListOf<String>()
        while (ready.isNotEmpty()) {
            val id = ready.remove()
            order += id
            outgoingEdges[id].orEmpty().forEach { edge ->
                indegree[edge.to] = indegree.getValue(edge.to) - 1
                if (indegree.getValue(edge.to) == 0) ready.add(edge.to)
            }
        }
        require(order.size == nodes.distinctBy { it.id }.size) { "Effective hydrology cascade contains a cycle" }
        val inFlow = nodes.associate { it.id to 0.0 }.toMutableMap()
        val sourceByNode = sources.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val lossesByNode = losses.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val volumes = mutableMapOf<String, Double>()
        for (id in order) {
            val kind = nodeById.getValue(id).kind
            val available = inFlow.getValue(id) + (sourceByNode[id] ?: 0.0)
            val routed = if (kind == "LAKE") (available - (lossesByNode[id] ?: 0.0)).coerceAtLeast(0.0) else available - (lossesByNode[id] ?: 0.0)
            val out = if (kind == "ENDORHEIC_LAKE" || kind.endsWith("OUTLET") || kind == "UNSUPPORTED_TERMINAL") 0.0 else routed
            outgoingEdges[id].orEmpty().forEach { edge ->
                val volume = if (edge.type == "LAKE_OVERFLOW" && kind == "LAKE") out else if (edge.type == "LAKE_OVERFLOW") 0.0 else out
                volumes[edge.id] = volume
                inFlow[edge.to] = inFlow.getValue(edge.to) + volume
            }
        }
        require(volumes.size == edges.size) { "Effective graph has unresolved edge volumes" }
        val populatedEdges = edges.map { edge -> edge.copy(annualVolumeM3 = volumes.getValue(edge.id)) }
        val floodedLakeByCell = buildMap<Int, String> {
            for (cell in lakeAt.indices) {
                val lakeIndex = lakeAt[cell]
                if (lakeIndex >= 0) put(cell, "lake-node:${lakeNodeIds[lakeIndex]}")
            }
        }
        val lakeOwnershipByCell = lakeAt.indices.filter { lakeAt[it] >= 0 }.associate { cell -> cell to "lake-node:${lakeNodeIds[lakeAt[cell]]}" }
        return EffectiveHydrologyGraphV1(nodes.distinctBy { it.id }, populatedEdges, sources, losses, terminals,
            lakeEquilibria, floodedLakeByCell = floodedLakeByCell, lakeOwnershipByCell = lakeOwnershipByCell)
    }
}

/** Independently derives node and global residuals from graph records, never solver residual fields. */
object EffectiveHydrologyValidator {
    /** HydrologyResolver's declared flat-conditioning increment, in normalized elevation units. */
    // Includes one Float ULP at typical normalized elevation values above FLAT_EPSILON.
    const val FLAT_ROUTING_TOLERANCE = 1.1e-5
    /** Verifies trace metadata against parent D8. Logical edge volumes remain the active accounting representation. */
    internal fun validateSpatialPaths(graph: EffectiveHydrologyGraphV1, world: GeneratedWorld): SpatialPathAudit {
        val issues = mutableListOf<String>()
        val unsupported = mutableListOf<String>()
        val size = world.size
        val total = size * size
        var uphillOriginal = 0
        var uphillConditioned = 0
        var maxOriginalRise = 0.0
        var maxConditionedRise = 0.0
        var conditionedToleranceViolations = 0
        val lakeNodes = graph.lakeEquilibria.map { it.lakeNodeId }.toSet()
        graph.edges.forEach { edge ->
            if (edge.spatialStatus != "RECONSTRUCTED") {
                unsupported += edge.id
                issues += "UNSUPPORTED_SPATIAL_PATH:${edge.id}:${edge.spatialStatus}"
            }
            if (edge.parentRasterPath.isEmpty()) {
                if (edge.annualVolumeM3 > 0.0) {
                    unsupported += edge.id
                    issues += "POSITIVE_FLOW_WITHOUT_SPATIAL_PATH:${edge.id}:${edge.type}:${edge.annualVolumeM3}"
                }
                return@forEach
            }
            if (edge.type == "LAKE_OVERFLOW" && edge.parentRasterPath.size < 2) {
                unsupported += edge.id
                issues += "LAKE_OVERFLOW_SPILLWAY_PATH_INCOMPLETE:${edge.id}:${edge.parentRasterPath.size}"
            }
            val sourceCell = edge.from.removePrefix("cell:").toIntOrNull()
                ?: edge.parentCell
            if (sourceCell == null || edge.parentRasterPath.firstOrNull() != sourceCell ||
                (edge.from.startsWith("cell:") && edge.parentCell != sourceCell))
                issues += "SPATIAL_SOURCE_ENDPOINT_MISMATCH:${edge.id}:${edge.parentCell}:${edge.parentRasterPath.firstOrNull()}"
            edge.parentRasterPath.forEach { cell ->
                if (cell !in 0 until total) issues += "SPATIAL_PATH_CELL_OUT_OF_RANGE:${edge.id}:$cell"
            }
            edge.parentRasterPath.zipWithNext().forEachIndexed { transitionIndex, (from, to) ->
                val receivers = graph.routingReceivers.takeIf { it.size == total } ?: world.hydrology.downstream.asList()
                val dx = kotlin.math.abs(from % size - to % size)
                val dy = kotlin.math.abs(from / size - to / size)
                if (dx > 1 || dy > 1 || (dx == 0 && dy == 0))
                    issues += "SPATIAL_NON_ADJACENT_D8:${edge.id}:$from:$to"
                val declaredSpillwayStep = edge.type == "LAKE_OVERFLOW" && transitionIndex == 0 &&
                    graph.spillwayByLakeNode[edge.from] == (from to to)
                if (from in 0 until total && receivers[from] != to && !declaredSpillwayStep)
                    issues += "SPATIAL_PATH_NOT_D8:${edge.id}:$from:$to"
                if (from in 0 until total && to in 0 until total) {
                    val originalDelta = world.fields.height[to / size][to % size].toDouble() -
                        world.fields.height[from / size][from % size].toDouble()
                    if (originalDelta > 1e-8) {
                        uphillOriginal++
                        maxOriginalRise = maxOf(maxOriginalRise, originalDelta)
                    }
                    val surface = graph.conditionedElevationByCell.takeIf { it.size == total }
                    if (surface != null) {
                        val delta = surface[to] - surface[from]
                        if (delta > 1e-8) {
                            uphillConditioned++
                            maxConditionedRise = maxOf(maxConditionedRise, delta)
                        }
                        if (delta > FLAT_ROUTING_TOLERANCE) {
                            conditionedToleranceViolations++
                            issues += "UPHILL_CONDITIONED_TRANSITION:${edge.id}:$from:$to:$delta"
                        }
                    }
                }
            }
            if (edge.type == "LAKE_OVERFLOW") {
                val transition = graph.spillwayByLakeNode[edge.from]
                val first = edge.parentRasterPath.take(2)
                if (transition == null || first != listOf(transition.first, transition.second) || edge.parentCell != transition.first)
                    issues += "SPILLWAY_SOURCE_OR_TRANSITION_MISMATCH:${edge.id}:${first.joinToString(":")}"
                if (transition != null) {
                    val (spill, outlet) = transition
                    val dx = kotlin.math.abs(spill % size - outlet % size)
                    val dy = kotlin.math.abs(spill / size - outlet / size)
                    if (dx > 1 || dy > 1 || (dx == 0 && dy == 0)) issues += "SPILLWAY_NOT_ADJACENT:${edge.id}:$spill:$outlet"
                    val lake = graph.lakeEquilibria.firstOrNull { it.lakeNodeId == edge.from }
                    if (lake == null || kotlin.math.abs(lake.surfaceElevationM - lake.spillwayElevationM) > 1e-8)
                        issues += "SPILLWAY_EQUILIBRIUM_THRESHOLD_MISMATCH:${edge.id}"
                    val lakeId = edge.from.substringAfterLast(':').toIntOrNull()
                    val basin = lakeId?.let { id -> world.hydrology.basins.firstOrNull { it.id == id } }
                    if (basin == null || basin.spillCell != spill || basin.outletCell != outlet ||
                        kotlin.math.abs(basin.spillElevationMeters.toDouble() - (lake?.spillwayElevationM ?: Double.NaN)) > 1e-6)
                        issues += "SPILLWAY_DOES_NOT_MATCH_SOURCE_BASIN:${edge.id}:$spill:$outlet"
                }
            }
            val expected = when {
                edge.to.startsWith("cell:") -> edge.to.substringAfter(':').toIntOrNull()
                edge.to.startsWith("ocean:") -> edge.to.substringAfter(':').toIntOrNull()
                edge.to.startsWith("boundary:") -> edge.to.substringAfter(':').toIntOrNull()
                else -> null
            }
            if (expected != null) {
                if (edge.parentRasterPath.lastOrNull() != expected)
                    issues += "SPATIAL_DESTINATION_ENDPOINT_MISMATCH:${edge.id}:${edge.parentRasterPath.lastOrNull()}:$expected"
                if (edge.to.startsWith("ocean:") && expected in 0 until total && world.fields.landMask[expected / size][expected % size])
                    issues += "OCEAN_ENDPOINT_IS_LAND:${edge.id}:$expected"
                if (edge.to.startsWith("boundary:")) {
                    val x = expected % size; val y = expected / size
                    if (x != 0 && y != 0 && x != size - 1 && y != size - 1)
                        issues += "WORLD_BOUNDARY_ENDPOINT_IS_INTERIOR:${edge.id}:$expected"
                    val source = edge.parentRasterPath.firstOrNull()
                    val receivers = graph.routingReceivers.takeIf { it.size == total } ?: world.hydrology.downstream.asList()
                    if (source == null || source !in 0 until total || receivers[source] != -1)
                        issues += "WORLD_BOUNDARY_ENDPOINT_HAS_RASTER_RECEIVER:${edge.id}:$source"
                }
            }
            if (edge.entryCoordinate != edge.parentRasterPath.firstOrNull()?.let { RasterCoordinate(it % size, it / size) })
                issues += "SPATIAL_ENTRY_COORDINATE_MISMATCH:${edge.id}"
            if (edge.exitCoordinate != edge.parentRasterPath.lastOrNull()?.let { RasterCoordinate(it % size, it / size) })
                issues += "SPATIAL_EXIT_COORDINATE_MISMATCH:${edge.id}"
            if (edge.to in lakeNodes && edge.lakeSemantics == null)
                issues += "MISSING_LAKE_TRANSFER_SEMANTICS:${edge.id}"
            if (edge.to in lakeNodes) {
                val actualLake = edge.parentRasterPath.lastOrNull()?.let { graph.floodedLakeByCell[it] }
                if (actualLake != edge.to)
                    issues += "SPATIAL_PATH_WRONG_LAKE_DESTINATION:${edge.id}:${actualLake ?: "NONE"}:${edge.to}"
            }
        }
        return SpatialPathAudit(issues.isEmpty(), issues.distinct(), unsupported.distinct(),
            uphillOriginal, uphillConditioned, maxOriginalRise, maxConditionedRise, conditionedToleranceViolations)
    }

    fun validate(graph: EffectiveHydrologyGraphV1, absoluteToleranceM3: Double = 1.0): EffectiveHydrologyAudit {
        require(absoluteToleranceM3 >= 0.0 && absoluteToleranceM3.isFinite())
        val issues = mutableListOf<String>()
        val nodes = graph.nodes.associateBy { it.id }
        if (nodes.size != graph.nodes.size) issues += "DUPLICATE_NODE_ID"
        val edgeIds = graph.edges.map { it.id }
        if (edgeIds.toSet().size != edgeIds.size) issues += "DUPLICATE_EDGE_ID"
        val sourceIds = graph.sources.map { it.id }
        if (sourceIds.toSet().size != sourceIds.size) issues += "DUPLICATE_SOURCE_ID"
        val lossIds = graph.losses.map { it.id }
        if (lossIds.toSet().size != lossIds.size) issues += "DUPLICATE_LOSS_ID"
        fun quantity(id: String, nodeId: String, value: Double, category: String) {
            if (nodeId !in nodes) issues += "INVALID_${category}_NODE:$id:$nodeId"
            if (!value.isFinite() || value < 0.0) issues += "INVALID_${category}_VOLUME:$id"
        }
        graph.edges.forEach { e ->
            quantity(e.id, e.from, e.annualVolumeM3, "EDGE_FROM")
            if (e.to !in nodes) issues += "INVALID_EDGE_TO:${e.id}:${e.to}"
            if (e.provenance.isBlank() || e.type.isBlank()) issues += "MISSING_EDGE_PROVENANCE:${e.id}"
        }
        graph.sources.forEach { quantity(it.id, it.nodeId, it.annualVolumeM3, "SOURCE") }
        graph.losses.forEach { quantity(it.id, it.nodeId, it.annualVolumeM3, "LOSS") }
        graph.nodes.forEach { n -> if (!n.storageChangeM3PerYear.isFinite()) issues += "INVALID_STORAGE_CHANGE:${n.id}" }
        if (graph.terminals.any { it !in nodes }) issues += "INVALID_TERMINAL_REFERENCE"
        graph.nodes.forEach { n ->
            if (n.storageChangeM3PerYear != 0.0) issues += "UNSUPPORTED_STORAGE_CHANGE:${n.id}"
            if (n.id in graph.terminals && n.kind !in setOf("OCEAN_OUTLET", "WORLD_BOUNDARY_OUTLET")) issues += "INVALID_TERMINAL_KIND:${n.id}:${n.kind}"
        }
        val equilibriumLakeIds = graph.lakeEquilibria.map { it.lakeNodeId }
        if (equilibriumLakeIds.toSet().size != equilibriumLakeIds.size) issues += "DUPLICATE_LAKE_EQUILIBRIUM_RECORD"
        val lakeNodeIds = graph.nodes.filter { it.kind == "LAKE" || it.kind == "ENDORHEIC_LAKE" }.map { it.id }.toSet()
        (lakeNodeIds - equilibriumLakeIds.toSet()).forEach { issues += "MISSING_LAKE_EQUILIBRIUM:$it" }
        (equilibriumLakeIds.toSet() - lakeNodeIds).forEach { issues += "INVALID_LAKE_EQUILIBRIUM_NODE:$it" }
        graph.lakeEquilibria.forEach { lake ->
            if (!lake.surfaceElevationM.isFinite() || !lake.spillwayElevationM.isFinite() ||
                !lake.overflowM3PerYear.isFinite() || lake.overflowM3PerYear < 0.0) {
                issues += "INVALID_LAKE_EQUILIBRIUM:${lake.lakeNodeId}"
            }
            if (lake.surfaceElevationM > lake.spillwayElevationM + 1e-8) issues += "LAKE_ABOVE_SPILLWAY:${lake.lakeNodeId}"
            if (lake.spills && kotlin.math.abs(lake.surfaceElevationM - lake.spillwayElevationM) > 1e-8) issues += "SPILLING_LAKE_BELOW_SPILLWAY:${lake.lakeNodeId}"
            if (!lake.spills && lake.overflowM3PerYear > absoluteToleranceM3) issues += "NONSPILLING_LAKE_HAS_OVERFLOW:${lake.lakeNodeId}"
            val edgeOverflow = graph.edges.filter { it.from == lake.lakeNodeId && it.type == "LAKE_OVERFLOW" }.sumOf { it.annualVolumeM3 }
            if (kotlin.math.abs(edgeOverflow - lake.overflowM3PerYear) > absoluteToleranceM3) issues += "LAKE_OVERFLOW_EDGE_MISMATCH:${lake.lakeNodeId}"
        }
        val incoming = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        val outgoing = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        graph.edges.filter { it.from in nodes && it.to in nodes && it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 }
            .forEach { e -> outgoing[e.from] = outgoing.getValue(e.from) + e.annualVolumeM3; incoming[e.to] = incoming.getValue(e.to) + e.annualVolumeM3 }
        val sourceTotals = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        graph.sources.filter { it.nodeId in nodes && it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 }
            .forEach { sourceTotals[it.nodeId] = sourceTotals.getValue(it.nodeId) + it.annualVolumeM3 }
        val lossTotals = graph.nodes.associate { it.id to 0.0 }.toMutableMap()
        graph.losses.filter { it.nodeId in nodes && it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 }
            .forEach { lossTotals[it.nodeId] = lossTotals.getValue(it.nodeId) + it.annualVolumeM3 }
        val balances = graph.nodes.map { n ->
            val terminalDischarge = if (n.id in graph.terminals) incoming.getValue(n.id) else 0.0
            val residual = incoming.getValue(n.id) + sourceTotals.getValue(n.id) - outgoing.getValue(n.id) - lossTotals.getValue(n.id) - n.storageChangeM3PerYear - terminalDischarge
            if (!residual.isFinite() || kotlin.math.abs(residual) > absoluteToleranceM3) issues += "NODE_BALANCE:${n.id}:$residual"
            if (kotlin.math.abs(residual) <= absoluteToleranceM3 && outgoing.getValue(n.id) == 0.0 &&
                lossTotals.getValue(n.id) == 0.0 && n.storageChangeM3PerYear == 0.0 && n.id !in graph.terminals &&
                incoming.getValue(n.id) + sourceTotals.getValue(n.id) > absoluteToleranceM3) issues += "UNEXPLAINED_TERMINAL:${n.id}"
            EffectiveWaterBalance(n.id, incoming.getValue(n.id), sourceTotals.getValue(n.id), outgoing.getValue(n.id), lossTotals.getValue(n.id), n.storageChangeM3PerYear, residual)
        }
        val adjacency = graph.nodes.associate { it.id to mutableListOf<String>() }
        val indegree = graph.nodes.associate { it.id to 0 }.toMutableMap()
        graph.edges.filter { it.from in nodes && it.to in nodes }.forEach { edge ->
            adjacency.getValue(edge.from).add(edge.to)
            indegree[edge.to] = indegree.getValue(edge.to) + 1
        }
        graph.terminals.forEach { terminal ->
            if (graph.edges.any { it.from == terminal }) issues += "TERMINAL_HAS_OUTGOING_FLOW:$terminal"
        }
        val ready = java.util.PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        var visited = 0
        while (ready.isNotEmpty()) {
            val id = ready.remove()
            visited++
            adjacency.getValue(id).forEach { receiver ->
                indegree[receiver] = indegree.getValue(receiver) - 1
                if (indegree.getValue(receiver) == 0) ready.add(receiver)
            }
        }
        if (visited != nodes.size) issues += "CYCLE:${nodes.size - visited} nodes remain in cyclic graph"
        val worldResidual = graph.sources.sumOf { it.annualVolumeM3 } - graph.edges.filter { it.to in graph.terminals }.sumOf { it.annualVolumeM3 } -
            graph.losses.sumOf { it.annualVolumeM3 } - graph.nodes.sumOf { it.storageChangeM3PerYear }
        if (!worldResidual.isFinite() || kotlin.math.abs(worldResidual) > absoluteToleranceM3) issues += "WORLD_BALANCE:$worldResidual"
        return EffectiveHydrologyAudit(issues.isEmpty(), issues.distinct(), balances)
    }

    /** Checks emitted source ownership against precipitation independently derived from terrain and climate fields. */
    internal fun validateAgainstWorld(graph: EffectiveHydrologyGraphV1, world: GeneratedWorld, absoluteToleranceM3: Double = 1.0): EffectiveHydrologyAudit {
        val base = validate(graph, absoluteToleranceM3)
        val expected = mutableMapOf<Int, Double>()
        val area = world.hydrology.cellSizeMeters.toDouble().let { it * it }
        for (cell in 0 until world.size * world.size) {
            val y = cell / world.size
            val x = cell % world.size
            if (world.fields.landMask[y][x]) expected[cell] = world.fields.precipitationMmPerYear[y][x].toDouble() * area / 1000.0
        }
        val actual = mutableMapOf<Int, Double>()
        val issues = base.issues.toMutableList()
        graph.sources.forEach { source ->
            val cell = source.physicalCellId
            if (cell == null) issues += "SOURCE_MISSING_PHYSICAL_OWNER:${source.id}"
            else actual[cell] = actual.getOrDefault(cell, 0.0) + source.annualVolumeM3
        }
        val duplicateOwnershipRecords = graph.sources.mapNotNull { source -> source.physicalCellId?.let { it to source.type } }
            .groupingBy { it }.eachCount().filterValues { it > 1 }
        duplicateOwnershipRecords.keys.forEach { (cell, type) -> issues += "DUPLICATE_PHYSICAL_SOURCE_OWNER:$cell:$type" }
        expected.keys.filter { it !in actual }.forEach { issues += "OMITTED_PHYSICAL_SOURCE:$it" }
        actual.keys.filter { it !in expected }.forEach { issues += "UNEXPECTED_PHYSICAL_SOURCE:$it" }
        expected.forEach { (cell, amount) ->
            val emitted = actual[cell] ?: 0.0
            if (kotlin.math.abs(amount - emitted) > absoluteToleranceM3) issues += "PHYSICAL_SOURCE_MISMATCH:$cell:$amount:$emitted"
        }
        return EffectiveHydrologyAudit(issues.isEmpty(), issues.distinct(), base.balances)
    }
}
