package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.abs

internal data class TopologyEndpointResult(
    val traceRows: List<String>,
    val inventoryRow: String,
    val diagnostic: TopologyDiagnostic?
)

/** Follows one unresolved terminal path through the D8 graph, recording trace and endpoint evidence. */
internal class TopologyEndpointWalk(
    private val context: TopologyReplayContext,
    private val pathId: Int,
    private val path: IntArray
) {
    private val h = context.h
    private val fields = context.fields
    private val traceRows = mutableListOf<String>()
    private val visited = HashSet<Int>()
    private val traceCells = ArrayList<Int>()
    private var at = path.last()
    private var reason = "outlet"
    private var step = 0
    private var branch = "inlet"
    private var cycle = false
    private var invalidRef = false
    private var endpointLakeClass: String? = null
    private var d8DistanceMeters = 0.0
    private var lakeTransitLinks = 0

    fun run(): TopologyEndpointResult {
        val endpoint = path.last()
        while (true) {
            if (at !in h.downstream.indices) { reason = "invalid_downstream_reference"; invalidRef = true; break }
            if (!visited.add(at)) { reason = "routing_cycle"; cycle = true; break }
            traceCells += at
            val next = h.downstream[at]
            val x = at % context.n
            val y = at / context.n
            traceRows += traceRow(next, x, y)
            if (h.lakeIds[at] >= 0 && handleLake()) continue
            if (!advance(x, y)) break
        }
        return TopologyEndpointResult(traceRows, inventoryRow(endpoint), buildDiagnostic(endpoint))
    }

    private fun traceRow(next: Int, x: Int, y: Int): String {
        val nn = if (next in h.downstream.indices) next else -1
        return listOf(
            context.seed, context.n, context.detail, pathId, branch, step, at, x, y,
            fields.height[y][x] * h.elevationRangeMeters, h.filledHeight[at] * h.elevationRangeMeters,
            h.accumulation[at], next, if (nn >= 0) nn % context.n else "", if (nn >= 0) nn / context.n else "", 1.0,
            fields.landMask[y][x], h.riverMask[at], h.lakeIds[at], h.depressionIds[at], h.watershedIds[at],
            h.basins.firstOrNull { it.spillCell == at }?.id ?: ""
        ).joinToString(",")
    }

    private fun handleLake(): Boolean {
        val lake = h.lakes.firstOrNull { it.id == h.lakeIds[at] }
        when {
            lake == null -> {
                reason = "lake_membership_without_model"
                endpointLakeClass = endpointLakeClass ?: "lake_connectivity_defect"
                return false
            }
            lake.endorheic -> {
                reason = "endorheic_basin_sink"
                endpointLakeClass = endpointLakeClass ?: "explicitly_modeled_endorheic_basin"
                return false
            }
            lake.overflowM3PerYear <= 0.0 || lake.outletCell !in h.downstream.indices -> {
                reason = "lake_spillway_connectivity_defect"
                endpointLakeClass = endpointLakeClass ?: "lake_spillway_connectivity_defect"
                return false
            }
            h.lakeIds[lake.outletCell] == lake.id -> {
                reason = "spillway_outlet_inside_source_lake"
                endpointLakeClass = endpointLakeClass ?: "lake_spillway_connectivity_defect"
                return false
            }
            else -> {
                reason = "spilling_lake_inlet"
                endpointLakeClass = "lake_inlet"
                branch = "spillway"
                at = lake.outletCell
                lakeTransitLinks++
                step++
                return true
            }
        }
    }

    private fun advance(x: Int, y: Int): Boolean {
        val next = h.downstream[at]
        val n = context.n
        if (x == 0 || y == 0 || x == n - 1 || y == n - 1) { reason = "world_boundary"; return false }
        if (!fields.landMask[y][x]) { reason = "ocean"; return false }
        if (next == -1) { reason = "missing_downstream_routing"; return false }
        if (next !in h.downstream.indices) { reason = "invalid_downstream_reference"; invalidRef = true; return false }
        updateD8Distance(next, x)
        if (h.filledHeight[next] >= h.filledHeight[at]) reason = "flat_routing_discontinuity"
        at = next
        step++
        return true
    }

    private fun updateD8Distance(next: Int, x: Int) {
        val n = context.n
        val dx = next % n - x
        val dy = next / n - at / n
        if (abs(dx) <= 1 && abs(dy) <= 1) {
            d8DistanceMeters += h.cellSizeMeters * if (dx != 0 && dy != 0) 1.4142135623730951 else 1.0
        }
    }

    private fun inventoryRow(endpoint: Int): String {
        val n = context.n
        val endX = endpoint % n
        val endY = endpoint / n
        val dn = h.downstream[endpoint]
        val endpointLakeId = if (dn in h.downstream.indices) h.lakeIds[dn] else -1
        val endpointLake = h.lakes.firstOrNull { it.id == endpointLakeId }
        val clazz = resolveClass()
        return listOf(
            context.seed, n, context.detail, pathId, path.size, endpoint, endX, endY,
            fields.height[endY][endX] * h.elevationRangeMeters,
            h.filledHeight[endpoint] * h.elevationRangeMeters, h.accumulation[endpoint], h.riverMask[endpoint], dn,
            if (dn in h.downstream.indices) dn % n else "", if (dn in h.downstream.indices) dn / n else "",
            dn in h.downstream.indices && fields.landMask[dn / n][dn % n],
            dn in h.riverMask.indices && h.riverMask[dn], endpointLakeId,
            endpointLake?.endorheic ?: "", endpointLake?.overflowM3PerYear ?: "", endpointLake?.outletCell ?: "",
            clazz, reason, visited.size, at, cycle, invalidRef, d8DistanceMeters, lakeTransitLinks
        ).joinToString(",")
    }

    private fun resolveClass(): String = endpointLakeClass ?: when {
        reason == "routing_cycle" -> "routing_cycle"
        reason == "invalid_downstream_reference" -> "invalid_downstream_reference"
        reason.startsWith("lake_") || reason.startsWith("spillway_") -> "lake_connectivity_defect"
        reason == "ocean" -> "ocean_outlet"
        reason == "world_boundary" -> "valid_world_boundary_outlet"
        reason == "missing_downstream_routing" -> "missing_downstream_routing"
        else -> "extraction_or_segmentation_discontinuity"
    }

    private fun buildDiagnostic(endpoint: Int): TopologyDiagnostic =
        TopologyDiagnostic(path, endpoint, traceCells.toIntArray(), resolveClass())
}
