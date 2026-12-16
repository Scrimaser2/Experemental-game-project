package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal object ResolutionRiverMetrics {
    private data class RiverEdgeSummary(
        val edgeCount: Int,
        val riverLength: Double,
        val axisX: Double,
        val axisY: Double,
        val riverIndegree: IntArray
    )

    private fun riverEdgeSummary(ctx: ResolutionMeasureContext): RiverEdgeSummary {
        val h = ctx.hydrology
        val size = ctx.size
        val rivers = h.riverMask
        var edgeCount = 0
        var riverLength = 0.0
        var axisX = 0.0
        var axisY = 0.0
        val riverIndegree = IntArray(size * size)
        for (i in rivers.indices) if (rivers[i]) {
            val next = h.downstream[i]
            if (next >= 0 && rivers[next]) {
                edgeCount++
                val dx = next % size - i % size
                val dy = next / size - i / size
                val edgeMeters = ResolutionResearchMath.d8EdgeLengthMeters(dx, dy, ctx.cellMeters)
                riverLength += edgeMeters / 1000.0
                val angle = atan2(dy.toDouble(), dx.toDouble())
                axisX += edgeMeters * cos(2.0 * angle)
                axisY += edgeMeters * sin(2.0 * angle)
                riverIndegree[next]++
            }
        }
        return RiverEdgeSummary(edgeCount, riverLength, axisX, axisY, riverIndegree)
    }

    internal fun riverMetrics(ctx: ResolutionMeasureContext): Map<String, Double> {
        val h = ctx.hydrology
        val fields = ctx.fields
        val size = ctx.size
        val rivers = h.riverMask
        val summary = riverEdgeSummary(ctx)
        val confluences = summary.riverIndegree.count { it > 1 }
        val sources = rivers.indices.count { i -> rivers[i] && summary.riverIndegree[i] == 0 }
        val riverEndings = h.riverPaths.count { path -> isUnexplainedEndpoint(path, ctx) }
        val streamOrder = TerrainResearch.strahlerOrders(h.downstream, rivers)
        val riverPathLengths = h.riverPaths.map { path ->
            path.asIterable().zipWithNext().sumOf { (a, b) ->
                ResolutionResearchMath.d8EdgeLengthMeters(b % size - a % size, b / size - a / size, ctx.cellMeters) / 1000.0
            }
        }
        val windowSinuosity = listOf(5_000.0, 10_000.0, 20_000.0).associateWith { window ->
            h.riverPaths.flatMap { path -> resolutionSinuosityWindows(path, size, ctx.cellMeters, window) }
                .takeIf { it.isNotEmpty() }?.average() ?: Double.NaN
        }
        return linkedMapOf(
            "river_edge_count" to summary.edgeCount.toDouble(), "unique_river_length_km" to summary.riverLength,
            "drainage_density_km_per_1000_km2" to (summary.riverLength * 1000.0 / ctx.totalAreaKm2),
            "river_source_count" to sources.toDouble(), "confluence_count" to confluences.toDouble(),
            "river_path_count" to h.riverPaths.size.toDouble(), "river_cell_count" to rivers.count { it }.toDouble(),
            "main_river_length_km" to (riverPathLengths.maxOrNull() ?: 0.0),
            "mean_river_route_length_km" to riverPathLengths.resolutionAverageOrZero(),
            "max_stream_order" to (streamOrder.maxOrNull() ?: 0).toDouble(),
            "directional_anisotropy" to (if (summary.riverLength > 0.0) hypot(summary.axisX, summary.axisY) / (summary.riverLength * 1000.0) else Double.NaN),
            "sinuosity_5km" to windowSinuosity.getValue(5_000.0), "sinuosity_10km" to windowSinuosity.getValue(10_000.0),
            "sinuosity_20km" to windowSinuosity.getValue(20_000.0),
            "unexplained_river_endings" to riverEndings.toDouble()
        )
    }

    private fun isUnexplainedEndpoint(path: IntArray, ctx: ResolutionMeasureContext): Boolean {
        if (path.isEmpty()) return false
        val h = ctx.hydrology
        val fields = ctx.fields
        val size = ctx.size
        val rivers = h.riverMask
        val last = path.last()
        val next = h.downstream[last]
        if (h.lakeIds[last] >= 0) return false
        if (!fields.landMask[last / size][last % size]) return false
        if (isBorderCell(last, size)) return false
        if (isRiverConfluence(next, rivers)) return false
        if (drainsIntoWater(next, rivers, fields, size)) return false
        return !hasModeledLakeConnection(next, h)
    }

    private fun isBorderCell(cell: Int, size: Int): Boolean =
        cell % size == 0 || cell % size == size - 1 || cell / size == 0 || cell / size == size - 1

    private fun isRiverConfluence(next: Int, rivers: BooleanArray): Boolean =
        next >= 0 && next < rivers.size && rivers[next]

    private fun drainsIntoWater(next: Int, rivers: BooleanArray, fields: NoiseFields, size: Int): Boolean =
        next >= 0 && next < rivers.size && !fields.landMask[next / size][next % size]

    private fun hasModeledLakeConnection(next: Int, h: Hydrology): Boolean =
        RiverEndpointClassification.modeledLakeEndpoint(next, h.downstream, h.lakeIds, h.lakes)
            ?.let { it != ModeledLakeEndpoint.INVALID_LAKE_CONNECTION } ?: false


}

internal object ResolutionSuitability {
    private data class SuitabilityStats(
        val playableCount: Int,
        val landCount: Int,
        val waterNearCount: Int,
        val settlementCandidates: Int,
        val components: Int,
        val largest: Int
    )

    internal fun suitabilityMetrics(ctx: ResolutionMeasureContext): Map<String, Double> {
        val h = ctx.hydrology
        val fields = ctx.fields
        val size = ctx.size
        val water = BooleanArray(size * size) { i -> h.lakeIds[i] >= 0 || h.riverMask[i] || !fields.landMask[i / size][i % size] }
        val playable = BooleanArray(size * size)
        val counts = countSuitability(ctx, water, playable)
        val connectivity = playableConnectivity(playable, size)
        val landDenominator = counts.landCount.coerceAtLeast(1)
        return linkedMapOf(
            "passable_land_fraction" to (counts.playableCount.toDouble() / landDenominator),
            "passable_component_count" to connectivity.first.toDouble(),
            "largest_passable_component_fraction" to (connectivity.second.toDouble() / counts.playableCount.coerceAtLeast(1)),
            "land_near_water_fraction_3km" to (counts.waterNearCount.toDouble() / landDenominator),
            "settlement_candidate_cells" to counts.settlementCandidates.toDouble()
        )
    }

    private data class SuitabilityCounts(val landCount: Int, val playableCount: Int, val waterNearCount: Int, val settlementCandidates: Int)

    private fun countSuitability(ctx: ResolutionMeasureContext, water: BooleanArray, playable: BooleanArray): SuitabilityCounts {
        val fields = ctx.fields
        val size = ctx.size
        val tally = SuitabilityTally()
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            if (!fields.landMask[y][x]) continue
            tally.add(y * size + x, classifyCell(ctx, water, x, y), playable)
        }
        return tally.toCounts()
    }

    private class SuitabilityTally {
        private var landCount = 0
        private var playableCount = 0
        private var waterNearCount = 0
        private var settlementCandidates = 0

        fun add(index: Int, outcome: CellOutcome, playable: BooleanArray) {
            landCount++
            playable[index] = outcome.passable
            if (outcome.passable) playableCount++
            if (outcome.nearWater) waterNearCount++
            if (outcome.passable && outcome.nearWater) settlementCandidates++
        }

        fun toCounts() = SuitabilityCounts(landCount, playableCount, waterNearCount, settlementCandidates)
    }

    private data class CellOutcome(val passable: Boolean, val nearWater: Boolean)

    private fun classifyCell(ctx: ResolutionMeasureContext, water: BooleanArray, x: Int, y: Int): CellOutcome =
        CellOutcome(
            cellMaxSlope(ctx, x, y) <= 0.12,
            isNearWater(water, ctx.size, ctx.cellMeters, x, y)
        )

    private fun cellMaxSlope(ctx: ResolutionMeasureContext, x: Int, y: Int): Double {
        val fields = ctx.fields
        val size = ctx.size
        var maxSlope = 0.0
        for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) {
            val dist = ResolutionResearchMath.d8EdgeLengthMeters(dx, dy, ctx.cellMeters)
            maxSlope = max(
                maxSlope,
                abs((fields.height[y][x] - fields.height[y + dy][x + dx]) * RESOLUTION_ELEVATION_RANGE_METERS) / dist
            )
        }
        return maxSlope
    }

    private fun isNearWater(water: BooleanArray, size: Int, cellMeters: Double, x: Int, y: Int): Boolean {
        val radius = ceil(3_000.0 / cellMeters).toInt()
        loop@ for (dy in -radius..radius) for (dx in -radius..radius) {
            val nx = x + dx
            val ny = y + dy
            if (nx in 0 until size && ny in 0 until size && dx * dx + dy * dy <= radius * radius && water[ny * size + nx]) {
                return true
            }
        }
        return false
    }

    private fun playableConnectivity(playable: BooleanArray, size: Int): Pair<Int, Int> {
        val visited = BooleanArray(size * size)
        var components = 0
        var largest = 0
        for (start in playable.indices) if (playable[start] && !visited[start]) {
            components++
            val reached = floodPlayableComponent(start, playable, visited, size)
            largest = max(largest, reached)
        }
        return components to largest
    }

    private fun floodPlayableComponent(start: Int, playable: BooleanArray, visited: BooleanArray, size: Int): Int {
        val q = IntArray(size * size)
        var head = 0
        var tail = 0
        q[tail++] = start
        visited[start] = true
        while (head < tail) {
            val i = q[head++]
            val x = i % size
            val y = i / size
            for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until size && ny in 0 until size) {
                    val j = ny * size + nx
                    if (playable[j] && !visited[j]) {
                        visited[j] = true
                        q[tail++] = j
                    }
                }
            }
        }
        return tail
    }
}
