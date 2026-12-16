package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import com.dungeonMaster.terrain.*
import kotlin.math.abs
import kotlin.math.hypot

/** Windowed river sinuosity rows for raw and smoothed geometry. */
internal object TerrainResearchSinuosity {

    internal data class SinuosityRequest(
        val out: MutableList<String>,
        val seed: Long,
        val river: Int,
        val path: IntArray,
        val points: List<Pair<Double, Double>>,
        val mode: String,
        val f: NoiseFields,
        val h: Hydrology
    )

    private data class InterpolatorRequest(
        val points: List<Pair<Double, Double>>,
        val path: IntArray,
        val cumulative: DoubleArray,
        val f: NoiseFields,
        val h: Hydrology
    )

    private class SinuosityInterpolator(request: InterpolatorRequest) {
        private val points = request.points
        private val path = request.path
        private val cumulative = request.cumulative
        private val f = request.f
        private val h = request.h

        fun segmentAt(distance: Double): Pair<Int, Double> {
            val i = (1 until cumulative.size).firstOrNull { cumulative[it] >= distance } ?: cumulative.lastIndex
            val span = cumulative[i] - cumulative[i - 1]
            return (i - 1) to if (span == 0.0) 0.0 else ((distance - cumulative[i - 1]) / span).coerceIn(0.0, 1.0)
        }

        fun pointAt(distance: Double): Pair<Double, Double> {
            val (segment, t) = segmentAt(distance)
            return (points[segment].first + (points[segment + 1].first - points[segment].first) * t) to
                (points[segment].second + (points[segment + 1].second - points[segment].second) * t)
        }

        fun heightAt(distance: Double): Double {
            val (segment, t) = segmentAt(distance)
            val subdivisions = (points.size - 1) / (path.size - 1)
            val edge = TerrainResearchGeometry.geometryEdgeIndex(segment, points.size, path.size)
            val edgeT = (segment % subdivisions + t) / subdivisions
            val from = path[edge.coerceIn(0, path.lastIndex - 1)]
            val to = path[(edge + 1).coerceIn(1, path.lastIndex)]
            val z0 = f.height[from / TerrainResearchCommon.SIZE][from % TerrainResearchCommon.SIZE] *
                h.elevationRangeMeters
            val z1 = f.height[to / TerrainResearchCommon.SIZE][to % TerrainResearchCommon.SIZE] *
                h.elevationRangeMeters
            return z0 + (z1 - z0) * edgeT
        }
    }

    fun addSinuosityWindows(request: SinuosityRequest) {
        if (request.points.size < 2) return
        val cumulative = cumulativeDistances(request.points)
        val total = cumulative.last()
        if (total <= 0) return
        val interpolator = SinuosityInterpolator(
            InterpolatorRequest(request.points, request.path, cumulative, request.f, request.h)
        )
        for (window in listOf(5000.0, 10000.0, 20000.0)) {
            if (total + 1e-6 < window) continue
            val starts = windowStarts(total, window)
            for (start in starts) {
                appendWindowRow(request, cumulative, interpolator, window, start)
            }
        }
    }

    private fun cumulativeDistances(points: List<Pair<Double, Double>>): DoubleArray {
        val cumulative = DoubleArray(points.size)
        for (i in 1 until points.size) {
            val dx = (points[i].first - points[i - 1].first) * TerrainResearchCommon.CELL_METERS
            val dy = (points[i].second - points[i - 1].second) * TerrainResearchCommon.CELL_METERS
            cumulative[i] = cumulative[i - 1] + hypot(dx, dy)
        }
        return cumulative
    }

    private fun windowStarts(total: Double, window: Double): List<Double> =
        generateSequence(0.0) { v -> if (v + window * 0.5 <= total - window + 1e-6) v + window * 0.5 else null }.toList()
            .ifEmpty { listOf(0.0) }

    private data class WindowRowRequest(
        val window: Double,
        val start: Double,
        val chord: Double,
        val variation: Double,
        val meanFlow: Double,
        val directedSlope: Double
    )

    private fun appendWindowRow(
        request: SinuosityRequest,
        cumulative: DoubleArray,
        interpolator: SinuosityInterpolator,
        window: Double,
        start: Double
    ) {
        val a = interpolator.pointAt(start)
        val b = interpolator.pointAt(start + window)
        val chord = hypot(
            (b.first - a.first) * TerrainResearchCommon.CELL_METERS,
            (b.second - a.second) * TerrainResearchCommon.CELL_METERS
        )
        if (chord < 1e-3) return
        val end = start + window
        val startHeight = interpolator.heightAt(start)
        val endHeight = interpolator.heightAt(end)
        val cuts = (listOf(start) + cumulative.filter { it > start + 1e-8 && it < end - 1e-8 } + listOf(end)).sorted()
        val variation = cuts.zipWithNext().sumOf { (x, y) -> abs(interpolator.heightAt(y) - interpolator.heightAt(x)) }
        val flowSegments = (0 until request.points.lastIndex).map { segment ->
            val edge = TerrainResearchGeometry.geometryEdgeIndex(segment, request.points.size, request.path.size)
            Triple(cumulative[segment], cumulative[segment + 1], request.h.accumulation[request.path[edge]].toDouble())
        }
        val meanFlow = TerrainResearchGeometry.lengthWeightedMean(flowSegments, start, end) ?: return
        val directedSlope = (startHeight - endHeight) / window
        val row = WindowRowRequest(window, start, chord, variation, meanFlow, directedSlope)
        request.out += windowRowString(request, row)
    }

    private fun windowRowString(request: SinuosityRequest, row: WindowRowRequest): String = listOf(
        TerrainResearchCommon.RESULT_SCHEMA,
        request.seed,
        request.river,
        request.mode,
        row.window,
        row.window,
        row.chord,
        row.window / row.chord,
        row.directedSlope,
        row.variation / row.window,
        row.meanFlow
    ).joinToString(",")
}
