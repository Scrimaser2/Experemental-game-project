package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import java.util.Random
import kotlin.math.abs

/** Paired statistics and compatibility projections computed over measured rows. */
internal object ResolutionStatistics {
    private val pairedMetricExclusions = setOf("cell_size_m", "cell_area_km2", "heap_delta_bytes", "allocated_bytes", "gc_count", "gc_time_ms")

    fun paired(rows: List<ResolutionResult>): List<String> {
        val out = mutableListOf<String>()
        val random = Random(24301L)
        for (mode in RESOLUTION_DETAILS) for (metric in RESOLUTION_METRICS.filterNot { it in pairedMetricExclusions }) for ((a, b) in listOf(175 to 350, 175 to 700, 350 to 700)) {
            val pairs = pairedValues(rows, mode, metric, a, b)
            if (pairs.isEmpty()) continue
            out += pairedRow(pairs, random, mode, metric, a, b)
        }
        return out
    }

    private fun pairedRow(pairs: List<Pair<Double, Double>>, random: Random, mode: TerrainDetailMode, metric: String, a: Int, b: Int): String {
        val deltas = pairs.map { it.second - it.first }
        val mean = deltas.average()
        val med = resolutionMedian(deltas)
        val boot = bootstrapMeans(deltas, random)
        val corr = resolutionCorrelation(pairs.map { it.first }, pairs.map { it.second })
        val base = pairs.map { it.first }.average()
        return "1,$mode,$metric,R$b-R$a,${pairs.size},${resolutionFmt(mean)},${resolutionFmt(med)},${resolutionFmt(boot[49])},${resolutionFmt(boot[1949])},${resolutionFmt(mean / abs(base).coerceAtLeast(1e-12))},${resolutionFmt(corr)}"
    }

    private fun bootstrapMeans(deltas: List<Double>, random: Random): DoubleArray {
        val boots = DoubleArray(2000)
        for (draw in boots.indices) {
            var sum = 0.0
            repeat(deltas.size) { sum += deltas[random.nextInt(deltas.size)] }
            boots[draw] = sum / deltas.size
        }
        boots.sort()
        return boots
    }

    private fun pairedValues(rows: List<ResolutionResult>, mode: TerrainDetailMode, metric: String, a: Int, b: Int): List<Pair<Double, Double>> {
        val bySeed = rows.filter { it.detail == mode }.associateBy { it.seed to it.size }
        return rows.map { it.seed }.distinct().mapNotNull { seed ->
            val x = bySeed[seed to a]?.metrics?.get(metric)
            val y = bySeed[seed to b]?.metrics?.get(metric)
            if (x != null && y != null && x.isFinite() && y.isFinite()) x to y else null
        }
    }

    fun interactions(rows: List<ResolutionResult>): List<String> = RESOLUTION_METRICS.mapNotNull { metric ->
        val diffs = RESOLUTION_DETAILS.map { mode ->
            val by = rows.filter { it.detail == mode }.associateBy { it.seed to it.size }
            rows.map { it.seed }.distinct().mapNotNull { seed ->
                val x = by[seed to 175]?.metrics?.get(metric)
                val y = by[seed to 350]?.metrics?.get(metric)
                if (x != null && y != null && x.isFinite() && y.isFinite()) y - x else null
            }.average()
        }
        if (diffs.any { !it.isFinite() }) null else "1,$metric,SCALE_AWARE_DETAIL-minus-FIXED_TERRAIN_SPECTRUM,${resolutionFmt(diffs[0])},${resolutionFmt(diffs[1])},${resolutionFmt(diffs[1] - diffs[0])}"
    }

    fun productionCompatibility(rows: List<ResolutionResult>): List<String> {
        val file = File("build/terrain-research/terrain-baseline-v6-final/hydrology-metrics.csv")
        if (!file.isFile) return emptyList()
        val lines = file.readLines()
        val header = lines.first().split(',')
        val h = header.withIndex().associate { it.value to it.index }
        val baseline = lines.drop(1).filter(String::isNotBlank).associate { line ->
            val c = line.split(',')
            c[h.getValue("seed")].toLong() to c
        }
        return rows.filter { it.size == 175 && it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM }.mapNotNull { r ->
            val b = baseline[r.seed] ?: return@mapNotNull null
            compatibilityRow(r, b, h)
        }
    }

    private fun compatibilityRow(r: ResolutionResult, b: List<String>, h: Map<String, Int>): String {
        fun old(k: String) = b[h.getValue(k)].toDouble()
        val checks = listOf(
            "land_cells" to "land_cells", "basin_count" to "basin_count", "lake_count" to "lake_count",
            "flowing_lakes" to "flowing_lakes", "endorheic_lakes" to "endorheic_lakes",
            "cascade_links" to "cascade_links", "river_path_count" to "river_paths", "river_cell_count" to "river_cells"
        )
        val exact = checks.all { (current, previous) -> r.metrics.getValue(current) == old(previous) }
        return "1,${r.seed},${old("land_cells")},${r.metrics.getValue("land_cells")},${old("basin_count")},${r.metrics.getValue("basin_count")},${old("lake_count")},${r.metrics.getValue("lake_count")},${old("flowing_lakes")},${r.metrics.getValue("flowing_lakes")},${old("endorheic_lakes")},${r.metrics.getValue("endorheic_lakes")},${old("cascade_links")},${r.metrics.getValue("cascade_links")},${old("land_balance_error_m3_per_year")},${r.metrics.getValue("land_conservation_error_m3_year")},${old("river_paths")},${r.metrics.getValue("river_path_count")},${old("river_cells")},${r.metrics.getValue("river_cell_count")},$exact"
    }
}
