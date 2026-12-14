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
    ): List<EffectiveFlowEdge> = SpatialPathReconstructionContext(
        routingReceivers, floodedLakeAt, lakeIdByNodeId, spillwayByLakeId, watershedIds, size, total
    ).reconstruct(edges)
}

/** Owns the geometry inputs used to reconstruct one graph's raster paths. */
private class SpatialPathReconstructionContext(
    private val routingReceivers: IntArray,
    private val floodedLakeAt: IntArray,
    private val lakeIdByNodeId: Map<String, Int>,
    private val spillwayByLakeId: Map<Int, Pair<Int, Int>>,
    private val watershedIds: IntArray,
    private val size: Int,
    private val total: Int
) {
    fun reconstruct(edges: List<EffectiveFlowEdge>): List<EffectiveFlowEdge> = edges.map(::reconstruct)

    private fun reconstruct(edge: EffectiveFlowEdge): EffectiveFlowEdge {
        val start = edge.parentCell
        val destinationLake = lakeIdByNodeId[edge.to]
        val path = mutableListOf<Int>()
        var spatialStatus = "RECONSTRUCTED"
        if (start != null && start in 0 until total) {
            path += start
            spatialStatus = appendSpatialRoute(edge, start, destinationLake, path)
        } else spatialStatus = "UNSUPPORTED_NO_PARENT_CELL"
        if (spatialStatus == "RECONSTRUCTED") spatialStatus = validateSpatialRoute(edge, path)
        return edge.copy(
            parentRasterPath = path,
            entryCoordinate = coordinate(path.firstOrNull()), exitCoordinate = coordinate(path.lastOrNull()),
            lakeSemantics = edge.type.takeIf { it.contains("LAKE") || it == "DRY_BASIN_RUNOFF" },
            parentCatchmentId = start?.takeIf { it in 0 until total }?.let { watershedIds[it] },
            spatialStatus = spatialStatus
        )
    }

    private fun appendSpatialRoute(
        edge: EffectiveFlowEdge,
        start: Int,
        destinationLake: Int?,
        path: MutableList<Int>
    ): String = when {
        edge.type == "INTERNAL_DEPRESSION_DRAINAGE" -> appendDepressionRoute(edge, start, path)
        edge.type == "LAKE_OVERFLOW" -> appendOverflowRoute(edge, start, destinationLake, path)
        destinationLake != null && edge.type in setOf("DRY_BASIN_RUNOFF", "LAKE_INLET", "LAKE_OVERFLOW") ->
            appendLakeRoute(start, destinationLake, path)
        edge.to.startsWith("cell:") || edge.to.startsWith("ocean:") -> {
            val receiver = edge.to.substringAfter(':').toIntOrNull()
            if (receiver != null && receiver != start) path += receiver
            "RECONSTRUCTED"
        }
        else -> "RECONSTRUCTED"
    }

    private fun appendDepressionRoute(edge: EffectiveFlowEdge, start: Int, path: MutableList<Int>): String {
        val destination = edge.to.substringAfter(':').toIntOrNull() ?: -1
        var at = start
        val seen = HashSet<Int>()
        while (at in 0 until total && at != destination && seen.add(at)) {
            val next: Int = routingReceivers[at]
            if (next !in 0 until total) break
            path += next
            at = next
        }
        return if (at == destination) "RECONSTRUCTED" else "UNSUPPORTED_NO_ROUTING_PATH_TO_OUTLET"
    }

    private fun appendOverflowRoute(
        edge: EffectiveFlowEdge,
        start: Int,
        destinationLake: Int?,
        path: MutableList<Int>
    ): String {
        val sourceLakeId = lakeIdByNodeId[edge.from]
        val spill = sourceLakeId?.let { spillwayByLakeId[it]?.first } ?: -1
        val outlet = sourceLakeId?.let { spillwayByLakeId[it]?.second } ?: -1
        if (spill != start || outlet !in 0 until total) return "UNSUPPORTED_INVALID_SPILLWAY_PORT"
        path += outlet
        if (destinationLake == null || floodedLakeAt[outlet] == destinationLake) return "RECONSTRUCTED"
        return appendLakeRoute(outlet, destinationLake, path)
    }

    private fun appendLakeRoute(start: Int, destinationLake: Int, path: MutableList<Int>): String {
        var at = start
        var steps = 0
        while (at in 0 until total && floodedLakeAt[at] != destinationLake && steps++ < total) {
            val next = routingReceivers[at]
            if (next !in 0 until total) break
            path += next
            at = next
        }
        return if (floodedLakeAt[at] == destinationLake) "RECONSTRUCTED" else "UNSUPPORTED_NO_D8_PATH_TO_LAKE"
    }

    private fun validateSpatialRoute(edge: EffectiveFlowEdge, path: List<Int>): String {
        val nonAdjacent = path.zipWithNext().firstOrNull { (from, to) ->
            val dx = abs(from % size - to % size)
            val dy = abs(from / size - to / size)
            dx > 1 || dy > 1 || (dx == 0 && dy == 0)
        }
        if (nonAdjacent != null) return "UNSUPPORTED_NON_ADJACENT_PATH_STEP:${nonAdjacent.first}:${nonAdjacent.second}"
        if (edge.type == "LAKE_OVERFLOW") return "RECONSTRUCTED"
        val receiverMismatch = path.zipWithNext().firstOrNull { (from, to) -> routingReceivers[from] != to }
        return if (receiverMismatch == null) "RECONSTRUCTED"
        else "UNSUPPORTED_RECEIVER_IDENTITY_MISMATCH:${receiverMismatch.first}:${receiverMismatch.second}"
    }

    private fun coordinate(cell: Int?): RasterCoordinate? =
        cell?.takeIf { it in 0 until total }?.let { RasterCoordinate(it % size, it / size) }
}
