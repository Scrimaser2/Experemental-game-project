package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.io.File

private data class PairedSummary(val terrain: String, val metric: String, val n: Int, val mean: Double, val median: Double, val ciLow: Double, val ciHigh: Double, val relative: Double, val correlation: Double)

/** Paired statistics and performance summaries for the TerrainFlowResearch experiment. */
internal object TerrainFlowResearchStatistics {
    private const val SCHEMA = 1
    private val terrainNames = listOf("VALUE_PRODUCTION", "SIMPLEX_PRODUCTION_CALIBRATED")

    fun writePairedStatistics(out: File, seeds: List<Long>): String {
        val rows = File(out, "metrics.csv").readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
        val byKey = rows.associateBy { "${it[1]}|${it[2]}|${it[3]}" }
        val paired = ArrayList<String>()
        val summaries = ArrayList<PairedSummary>()
        val columns = listOf("accum_p95_m3_year" to 7, "accum_p99_m3_year" to 8, "accum_max_m3_year" to 9, "axis_preference" to 10, "split_cell_fraction" to 11, "direction_ms" to 16, "accumulation_ms" to 17)
        for (terrain in terrainNames) for ((metric, column) in columns) {
            val deltas = ArrayList<Double>()
            val d8values = ArrayList<Double>()
            val dinfValues = ArrayList<Double>()
            for (seed in seeds) {
                val a = byKey["$seed|$terrain|D8"] ?: error("Missing D8 pair: seed=$seed terrain=$terrain")
                val b = byKey["$seed|$terrain|DINF"] ?: error("Missing DINF pair: seed=$seed terrain=$terrain")
                val av = a[column].toDouble(); val bv = b[column].toDouble(); val delta = bv - av
                val relative = if (av != 0.0) TerrainFlowResearchSupport.fmt(delta / kotlin.math.abs(av)) else ""
                paired += "$SCHEMA,$seed,$terrain,$metric,${TerrainFlowResearchSupport.fmt(av)},${TerrainFlowResearchSupport.fmt(bv)},${TerrainFlowResearchSupport.fmt(delta)},$relative"
                deltas += delta; d8values += av; dinfValues += bv
            }
            val boot = bootstrapMean(deltas, 2000, 24301L + column)
            summaries += PairedSummary(terrain, metric, deltas.size, deltas.average(), TerrainFlowResearchSupport.medianDouble(deltas), boot.first, boot.second,
                if (d8values.average() != 0.0) deltas.average() / kotlin.math.abs(d8values.average()) else Double.NaN,
                correlation(d8values, dinfValues))
        }
        File(out, "paired-comparisons.csv").writeText("schema_version,seed,terrain,metric,d8,dinf,delta_dinf_minus_d8,relative_delta\n" + paired.joinToString("\n"))
        File(out, "statistical-results.csv").writeText("schema_version,terrain,metric,n,mean_delta,median_delta,bootstrap95_low,bootstrap95_high,relative_mean_effect,paired_correlation\n" +
            summaries.joinToString("\n") { "$SCHEMA,${it.terrain},${it.metric},${it.n},${TerrainFlowResearchSupport.fmt(it.mean)},${TerrainFlowResearchSupport.fmt(it.median)},${TerrainFlowResearchSupport.fmt(it.ciLow)},${TerrainFlowResearchSupport.fmt(it.ciHigh)},${TerrainFlowResearchSupport.fmtFinite(it.relative)},${TerrainFlowResearchSupport.fmtFinite(it.correlation)}" })
        val interactions = summaries.groupBy { it.metric }.map { (metric, group) ->
            val a = group.first { it.terrain == terrainNames[0] }.mean
            val e = group.first { it.terrain == terrainNames[1] }.mean
            "$metric: A=${TerrainFlowResearchSupport.fmt(a)}, E=${TerrainFlowResearchSupport.fmt(e)}, Routing×Terrain (E−A)=${TerrainFlowResearchSupport.fmt(e - a)}"
        }
        return summaries.joinToString("\n") { "${it.terrain} / ${it.metric}: n=${it.n}, mean Δ=${TerrainFlowResearchSupport.fmt(it.mean)}, median Δ=${TerrainFlowResearchSupport.fmt(it.median)}, paired bootstrap 95% CI [${TerrainFlowResearchSupport.fmt(it.ciLow)}, ${TerrainFlowResearchSupport.fmt(it.ciHigh)}], relative mean effect=${TerrainFlowResearchSupport.fmtFinite(it.relative).ifBlank { "n/a" }}, paired r=${TerrainFlowResearchSupport.fmtFinite(it.correlation).ifBlank { "n/a" }}" } +
            "\n\nRouting × Terrain interaction (difference of mean paired deltas):\n" + interactions.joinToString("\n")
    }

    private fun bootstrapMean(values: List<Double>, iterations: Int, seed: Long): Pair<Double, Double> {
        val random = java.util.Random(seed); val means = DoubleArray(iterations)
        repeat(iterations) { b -> var total = 0.0; repeat(values.size) { total += values[random.nextInt(values.size)] }; means[b] = total / values.size }
        means.sort()
        return means[(iterations * .025).toInt()] to means[(iterations * .975).toInt()]
    }

    fun writePerformanceSummary(out: File): String {
        val rows = File(out, "metrics.csv").readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
        File(out, "performance.csv").writeText("schema_version,seed,terrain,routing,direction_ms,accumulation_ms,flow_total_ms,d8_baseline_hydrology_ms,used_heap_mb\n" +
            rows.joinToString("\n") { r -> listOf(r[0], r[1], r[2], r[3], r[16], r[17], r[18], r[19], r[20]).joinToString(",") })
        val result = ArrayList<String>()
        for (terrain in terrainNames) for (routing in listOf("D8", "DINF")) {
            val group = rows.filter { it[2] == terrain && it[3] == routing }
            for ((metric, col) in listOf("direction_ms" to 16, "accumulation_ms" to 17, "flow_total_ms" to 18, "d8_baseline_hydrology_ms" to 19, "used_heap_mb" to 20)) {
                val values = group.mapNotNull { it[col].takeIf(String::isNotBlank)?.toDoubleOrNull() }.sorted()
                if (values.isEmpty()) continue
                result += "$SCHEMA,$terrain,$routing,$metric,${values.size},${TerrainFlowResearchSupport.fmt(values[values.size / 2])},${TerrainFlowResearchSupport.fmt(values[((values.size - 1) * .95).toInt()])},${TerrainFlowResearchSupport.fmt(values.first())},${TerrainFlowResearchSupport.fmt(values.last())}"
            }
        }
        File(out, "performance-summary.csv").writeText("schema_version,terrain,routing,metric,seed_count,median,p95,min,max\n" + result.joinToString("\n"))
        return result.joinToString("\n") { it.removePrefix("$SCHEMA,").replace(',', ' ') }
    }

    private fun correlation(a: List<Double>, b: List<Double>): Double {
        val ma = a.average(); val mb = b.average()
        val numerator = a.indices.sumOf { (a[it] - ma) * (b[it] - mb) }
        val da = a.sumOf { (it - ma) * (it - ma) }; val db = b.sumOf { (it - mb) * (it - mb) }
        return if (da == 0.0 || db == 0.0) Double.NaN else numerator / kotlin.math.sqrt(da * db)
    }
}
