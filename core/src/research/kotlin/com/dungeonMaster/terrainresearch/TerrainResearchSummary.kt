package com.dungeonMaster.terrainresearch

import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** Paired bootstrap summary and summary.json statistics for the terrain baseline collector. */
internal object TerrainResearchSummary {

    fun writePairedSummary(file: File, rows: List<String>, thresholds: Map<String, Double>) {
        val names = listOf(
            "raw_length_m",
            "smoothed_length_m",
            "raw_axis_anisotropy",
            "smoothed_axis_anisotropy",
            "raw_route_sinuosity",
            "smoothed_route_sinuosity"
        )
        val parsed = rows.map { it.split(',') }
        val out = mutableListOf("schema_version,metric,pairs,mean_delta_smoothed_minus_raw,median_delta,bootstrap_95_ci_low,bootstrap_95_ci_high,relative_effect,paired_correlation,minimum_practical_effect,exceeds_minimum_practical_effect")
        names.filter { it.startsWith("raw_") }.forEach { name ->
            pairedSummaryRow(name, names, parsed, thresholds)?.let { out += it }
        }
        TerrainResearchCommon.writeTable(file, out.first(), out.drop(1))
    }

    private fun pairedSummaryRow(
        name: String,
        names: List<String>,
        parsed: List<List<String>>,
        thresholds: Map<String, Double>
    ): String? {
        val a = names.indexOf(name)
        val b = a + 1
        val pairs = parsed.mapNotNull { r ->
            val x = r.getOrNull(a + 2)?.toDoubleOrNull()
            val y = r.getOrNull(b + 2)?.toDoubleOrNull()
            if (x == null || y == null || !x.isFinite() || !y.isFinite()) null else x to y
        }
        val deltas = pairs.map { it.second - it.first }
        if (deltas.isEmpty()) return null
        val rand = Random(0x5EEDL + a)
        val boots = DoubleArray(2000) {
            var total = 0.0
            repeat(deltas.size) { total += deltas[rand.nextInt(deltas.size)] }
            total / deltas.size
        }.sortedArray()
        val sorted = deltas.sorted()
        val mean = deltas.average()
        val base = parsed.mapNotNull { it.getOrNull(a + 2)?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } }.average()
        val relative = if (base == 0.0 || !base.isFinite()) "" else mean / base
        val mx = pairs.map { it.first }.average()
        val my = pairs.map { it.second }.average()
        val cov = pairs.sumOf { (it.first - mx) * (it.second - my) }
        val vx = pairs.sumOf { (it.first - mx).pow(2) }
        val vy = pairs.sumOf { (it.second - my).pow(2) }
        val corr = if (pairs.size < 2 || vx * vy == 0.0) "" else cov / sqrt(vx * vy)
        val metric = name.removePrefix("raw_")
        val threshold = thresholds[metric]
        val practical = threshold?.let { abs(mean) >= it }?.toString() ?: ""
        return "${TerrainResearchCommon.RESULT_SCHEMA},$metric,${deltas.size},$mean,${TerrainResearchCommon.q(sorted, .5)},${boots[(.025 * boots.size).toInt()]},${boots[(.975 * boots.size).toInt()]},$relative,$corr,${threshold ?: ""},$practical"
    }

    fun writeStat(file: File, r: List<TerrainResearchMeasurement.Row>) {
        val values = listOf(
            "height_mean_norm" to r.map { it.heightMean },
            "height_std_norm" to r.map { it.heightStd },
            "land_fraction" to r.map { it.landFraction },
            "slope_mean_m_per_m" to r.map { it.slopeMean },
            "slope_median_m_per_m" to r.map { it.slopeMedian },
            "slope_max_m_per_m" to r.map { it.slopeMax },
            "height_autocorrelation_east_lag1" to r.map { it.autocorr1 },
            "basins" to r.map { it.basins.toDouble() },
            "lakes" to r.map { it.lakes.toDouble() },
            "flowing_lakes" to r.map { it.flowing.toDouble() },
            "endorheic_lakes" to r.map { it.endorheic.toDouble() },
            "cascade_links" to r.map { it.cascade.toDouble() },
            "land_conservation_error_m3_per_year" to r.map { it.landError },
            "river_paths" to r.map { it.rivers.toDouble() },
            "river_cells" to r.map { it.riverCells.toDouble() },
            "generation_single_pass_ms" to r.map { it.totalNanos / 1e6 }
        )
        file.writeText(
            "{\n  \"schemaVersion\":${TerrainResearchCommon.RESULT_SCHEMA},\n  \"seedCount\":${r.size},\n  \"metrics\":{\n" + values.joinToString(",\n") { (name, v) ->
                metricJson(name, v)
            } + "\n  }\n}\n"
        )
    }

    private fun metricJson(name: String, v: List<Double>): String {
        val sorted = v.sorted()
        val m = v.average()
        return "    \"$name\":{\"valid\":${v.size},\"missing\":0,\"mean\":$m,\"median\":${TerrainResearchCommon.q(sorted, .5)},\"q05\":${TerrainResearchCommon.q(sorted, .05)},\"q25\":${TerrainResearchCommon.q(sorted, .25)},\"q75\":${TerrainResearchCommon.q(sorted, .75)},\"q95\":${TerrainResearchCommon.q(sorted, .95)},\"min\":${sorted.first()},\"max\":${sorted.last()},\"stdDev\":${sqrt(v.sumOf { (it - m).pow(2) } / v.size)}}"
    }

}
