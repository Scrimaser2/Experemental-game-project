package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** D8 and geometry direction histograms for the terrain baseline collector. */
internal object TerrainResearchDirections {

    private class D8Counts(val cell: DoubleArray, val flow: DoubleArray, val undefined: Int)

    private fun d8Counts(h: Hydrology): D8Counts {
        val cell = DoubleArray(8)
        val flow = DoubleArray(8)
        var undefined = 0
        for (i in h.downstream.indices) {
            val next = h.downstream[i]
            if (next < 0) {
                undefined++
                continue
            }
            val dx = next % h.gridSize - i % h.gridSize
            val dy = next / h.gridSize - i / h.gridSize
            val k = TerrainResearchGeometry.directionIndex(dx, dy)
            cell[k]++
            flow[k] += h.accumulation[i].toDouble()
        }
        return D8Counts(cell, flow, undefined)
    }

    private fun anisotropy(v: DoubleArray): Double {
        val sum = v.sum()
        if (sum == 0.0) return 0.0
        var c = 0.0
        var s = 0.0
        for (i in 0..7) {
            val a = Math.toRadians(i * 45.0)
            c += v[i] * cos(2 * a)
            s += v[i] * sin(2 * a)
        }
        return hypot(c, s) / sum
    }

    fun directionRows(seed: Long, h: Hydrology): List<String> {
        val rows = mutableListOf<String>()
        val counts = d8Counts(h)
        appendD8Rows(rows, seed, counts)
        for (mode in listOf("RAW_D8_GEOMETRY", "CURRENT_SMOOTHED_GEOMETRY")) {
            for (weighting in listOf("unweighted", "length_weighted", "accumulated_runoff_weighted")) {
                appendGeometryRows(rows, seed, h, mode, weighting)
            }
        }
        return rows
    }

    private fun appendD8Rows(rows: MutableList<String>, seed: Long, counts: D8Counts) {
        val schema = TerrainResearchCommon.RESULT_SCHEMA
        for (weight in listOf("cell_count" to counts.cell, "accumulated_runoff_weighted" to counts.flow)) {
            for (i in 0..7) {
                rows += "$schema,$seed,D8,${weight.first},${TerrainResearchCommon.DIRECTIONS[i]},${weight.second[i]},${anisotropy(weight.second)}"
            }
        }
        rows += "$schema,$seed,D8,cell_count,undefined_ocean_or_outlet,${counts.undefined},0.0"
    }

    private fun geometryValues(h: Hydrology, mode: String, weighting: String): DoubleArray {
        val values = DoubleArray(8)
        h.riverPaths.forEach { path ->
            val pts = geometryPoints(path, h, mode)
            accumulateGeometryPath(values, path, pts, h, weighting)
        }
        return values
    }

    private fun geometryPoints(path: IntArray, h: Hydrology, mode: String): List<Pair<Double, Double>> =
        if (mode == "RAW_D8_GEOMETRY") path.map { (it % h.gridSize + .5) to (it / h.gridSize + .5) }
        else RiverGeometryResolver.smooth(path, h, tilePixels = 1, stepsPerSegment = 8).map { it.x.toDouble() to it.y.toDouble() }

    private fun accumulateGeometryPath(values: DoubleArray, path: IntArray, pts: List<Pair<Double, Double>>, h: Hydrology, weighting: String) {
        for (i in 0 until pts.lastIndex) {
            val dx = pts[i + 1].first - pts[i].first
            val dy = pts[i + 1].second - pts[i].second
            val len = hypot(dx, dy)
            val edge = TerrainResearchGeometry.geometryEdgeIndex(i, pts.size, path.size)
            val w = when (weighting) {
                "length_weighted" -> len
                "accumulated_runoff_weighted" -> len * h.accumulation[path[edge]].toDouble()
                else -> 1.0
            }
            values[TerrainResearchGeometry.directionIndex(dx, dy, continuous = true)] += w
        }
    }

    private fun appendGeometryRows(rows: MutableList<String>, seed: Long, h: Hydrology, mode: String, weighting: String) {
        val values = geometryValues(h, mode, weighting)
        val schema = TerrainResearchCommon.RESULT_SCHEMA
        val anis = anisotropy(values)
        for (i in values.indices) {
            rows += "$schema,$seed,$mode,$weighting,${TerrainResearchCommon.DIRECTIONS[i]},${values[i]},$anis"
        }
    }

    /** Raw vs smoothed paired whole-route metrics for one seed (moved verbatim from the original runner). */
    fun pairedRiverMetrics(seed: Long, h: Hydrology, f: NoiseFields): String {
        val summaries = linkedMapOf("RAW_D8_GEOMETRY" to PairSummary(), "CURRENT_SMOOTHED_GEOMETRY" to PairSummary())
        val routeSinuosity = mutableMapOf<String, MutableList<Double>>()
        val endpoints = mutableSetOf<Int>()
        h.riverPaths.forEach { path ->
            if (path.isNotEmpty()) {
                endpoints += path.first()
                endpoints += path.last()
            }
        }
        h.riverPaths.forEach { path ->
            for (mode in summaries.keys) {
                accumulatePairPath(summaries.getValue(mode), path, h, mode, routeSinuosity)
            }
        }
        return pairedRow(seed, h, summaries, routeSinuosity, endpoints)
    }

    private class PairSummary {
        var length: Double = 0.0
        var c: Double = 0.0
        var s: Double = 0.0
        var weight: Double = 0.0
        var crossings: Int = 0
    }

    private fun pairPoints(path: IntArray, h: Hydrology, mode: String): List<Pair<Double, Double>> =
        if (mode == "RAW_D8_GEOMETRY") path.map { (it % h.gridSize + .5) to (it / h.gridSize + .5) }
        else RiverGeometryResolver.smooth(path, h, tilePixels = 1, stepsPerSegment = 8).map { it.x.toDouble() to it.y.toDouble() }

    private fun accumulatePairPath(
        sum: PairSummary,
        path: IntArray,
        h: Hydrology,
        mode: String,
        routeSinuosity: MutableMap<String, MutableList<Double>>
    ) {
        val points = pairPoints(path, h, mode)
        for (i in 0 until points.lastIndex) {
            val dx = points[i + 1].first - points[i].first
            val dy = points[i + 1].second - points[i].second
            val len = hypot(dx, dy) * TerrainResearchCommon.CELL_METERS
            if (len < 1e-7) continue
            val angle = Math.toRadians(TerrainResearchGeometry.screenAngleDegrees(dx, dy) * 2)
            sum.length += len
            sum.c += len * cos(angle)
            sum.s += len * sin(angle)
            sum.weight += len
        }
        sum.crossings += TerrainResearchGeometry.countSelfIntersections(points)
        if (points.size >= 2) {
            TerrainResearchGeometry.routeSinuosity(points)?.let { routeSinuosity.getOrPut(mode) { mutableListOf() } += it }
        }
    }

    private fun pairedAnisotropy(s: PairSummary): Double = if (s.weight == 0.0) 0.0 else hypot(s.c, s.s) / s.weight

    private fun pairedRow(
        seed: Long,
        h: Hydrology,
        summaries: Map<String, PairSummary>,
        routeSinuosity: Map<String, List<Double>>,
        endpoints: Set<Int>
    ): String {
        fun sm(mode: String): Any = routeSinuosity[mode]?.average()?.takeIf { it.isFinite() } ?: ""
        return listOf(
            TerrainResearchCommon.RESULT_SCHEMA,
            seed,
            summaries.getValue("RAW_D8_GEOMETRY").length,
            summaries.getValue("CURRENT_SMOOTHED_GEOMETRY").length,
            pairedAnisotropy(summaries.getValue("RAW_D8_GEOMETRY")),
            pairedAnisotropy(summaries.getValue("CURRENT_SMOOTHED_GEOMETRY")),
            sm("RAW_D8_GEOMETRY"),
            sm("CURRENT_SMOOTHED_GEOMETRY"),
            summaries.getValue("RAW_D8_GEOMETRY").crossings,
            summaries.getValue("CURRENT_SMOOTHED_GEOMETRY").crossings,
            h.riverPaths.size,
            endpoints.size
        ).joinToString(",")
    }
}
