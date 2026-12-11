package com.dungeonMaster.geography

import kotlin.math.abs

/** Reconstructs auditable raster paths after conservative graph flow has been assigned. */
internal object ConservativeSpatialPathReconstruction {
    fun reconstruct(
        edges: List<EffectiveFlowEdge>,
        routingReceivers: IntArray,
        floodedLakeAt: IntArray,
        lakeIdByNodeId: Map<String, Int>,
        spillwayByLakeId: Map<Int, Pair<Int, Int>>,
        watershedIds: IntArray,
        size: Int,
        total: Int
    ): List<EffectiveFlowEdge> = edges.map { edge ->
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
                val spill = sourceLakeId?.let { spillwayByLakeId[it]?.first } ?: -1
                val outlet = sourceLakeId?.let { spillwayByLakeId[it]?.second } ?: -1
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
                val dx = abs(from % size - to % size)
                val dy = abs(from / size - to / size)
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
            parentRasterPath = path,
            entryCoordinate = coordinate(path.firstOrNull()), exitCoordinate = coordinate(path.lastOrNull()),
            lakeSemantics = edge.type.takeIf { it.contains("LAKE") || it == "DRY_BASIN_RUNOFF" },
            parentCatchmentId = start?.takeIf { it in 0 until total }?.let { watershedIds[it] },
            spatialStatus = spatialStatus
        )
    }
}
