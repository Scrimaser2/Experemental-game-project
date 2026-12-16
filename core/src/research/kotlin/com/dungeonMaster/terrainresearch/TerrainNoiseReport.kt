package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** Markdown report rendering and baseline-v6 compatibility verification for the noise experiment. */
internal object TerrainNoiseReport {
    fun performanceReport(rows: List<NoiseRow>, variants: List<TerrainNoiseConfig>, stageKeys: List<String>): String {
        return buildString {
            append("| Variant | Stage | Median ms | P95 ms |\n|---|---|---:|---:|\n")
            for (v in variants) {
                val vr = rows.filter { it.variant == v }
                val series = listOf(
                    "noise" to vr.map { it.noiseMs }, "hydrology" to vr.map { it.hydrologyMs },
                    "biomes" to vr.map { it.biomeMs }, "total" to vr.map { it.totalMs }
                ) + stageKeys.map { k -> k to vr.mapNotNull { it.stageTimesMs[k] } }
                for ((name, data) in series) if (data.isNotEmpty()) {
                    val sorted = data.sorted()
                    append("| $v | $name | ${NoiseIo.fmt(noiseMedian(data))} | ${NoiseIo.fmt(sorted[(ceil(sorted.size * 0.95).toInt() - 1).coerceAtLeast(0)])} |\n")
                }
            }
            append("\nProcess heap after the five measured repeats: median ${NoiseIo.fmt(noiseMedian(rows.map { it.processHeapMb }))} MB; P95 ${NoiseIo.fmt(rows.map { it.processHeapMb }.sorted()[(ceil(rows.size * 0.95).toInt() - 1).coerceAtLeast(0)])} MB. Heap is process-wide, sampled and not allocated bytes. P95 is across per-seed medians, not a claim about within-seed latency distribution.\n")
        }
    }

    fun writeReports(
        out: File,
        run: NoiseRun,
        options: TerrainNoiseOptions,
        hash: String,
        summary: String,
        performanceReport: String,
        baselineCompatibility: String
    ) {
        val rendered = report(run.rows, run.failures.size, options.seeds.size, options.mode, hash, summary, performanceReport, baselineCompatibility)
        NoiseIo.write(out, "noise-benchmark-report.md", rendered)
        NoiseIo.write(out, "noise-phase-2b-report.md", rendered)
    }

    fun writeBaselineCompatibility(out: File, rows: List<NoiseRow>): String {
        val baseline = File("build/terrain-research/terrain-baseline-v6-final/terrain-metrics.csv")
        if (!baseline.isFile) {
            NoiseIo.write(out, "noise-baseline-compatibility.csv", "schema_version,seed,field,baseline_v6,value_delta,status\n")
            return "Baseline v6 CSV was unavailable at runtime; compatibility was not verified."
        }
        val data = baseline.readLines()
        val header = data.first().split(',')
        val ix = header.withIndex().associate { it.value to it.index }
        val old = data.drop(1).filter { it.isNotBlank() }.associate { line -> val c = line.split(','); c[ix.getValue("seed")] to c }
        val fields = listOf<Pair<String, (NoiseRow) -> Double>>(
            "land_fraction" to { r: NoiseRow -> r.landFraction },
            "basins" to { r: NoiseRow -> r.basins.toDouble() },
            "lakes" to { r: NoiseRow -> r.lakes.toDouble() },
            "river_paths" to { r: NoiseRow -> r.riverPaths.toDouble() },
            "river_cells" to { r: NoiseRow -> r.riverCells.toDouble() },
            "land_conservation_error_m3_per_year" to { r: NoiseRow -> r.landError }
        )
        val lines = mutableListOf("schema_version,seed,field,baseline_v6,value_delta,status")
        var mismatches = 0
        var compared = 0
        val maxDelta = fields.associate { it.first to 0.0 }.toMutableMap()
        for (r in rows.filter { it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }) {
            val c = old[r.seed.toString()] ?: continue
            val rowResult = compareBaselineRow(r, c, ix, fields, lines, maxDelta)
            mismatches += rowResult.mismatches
            compared += rowResult.compared
        }
        NoiseIo.write(out, "noise-baseline-compatibility.csv", lines.joinToString("\n"))
        return "Compared $compared baseline-A measurements against result-schema-5 v6 data; mismatches $mismatches. Maximum absolute deltas: ${maxDelta.entries.joinToString { "${it.key}=${NoiseIo.fmt(it.value)}" }}. Land fraction tolerance was 1e-7 for representation rounding; conservation tolerance was 1e-6 m³/year."
    }

    private data class BaselineRowResult(val mismatches: Int, val compared: Int)

    private fun compareBaselineRow(
        r: NoiseRow,
        c: List<String>,
        ix: Map<String, Int>,
        fields: List<Pair<String, (NoiseRow) -> Double>>,
        lines: MutableList<String>,
        maxDelta: MutableMap<String, Double>
    ): BaselineRowResult {
        var mismatches = 0
        var compared = 0
        for ((field, value) in fields) {
            val delta = value(r) - c[ix.getValue(field)].toDouble()
            val tolerance = if (field == "land_fraction") 1e-7 else if (field == "land_conservation_error_m3_per_year") 1e-6 else 0.0
            val pass = abs(delta) <= tolerance
            if (!pass) mismatches++
            compared++
            maxDelta[field] = max(maxDelta.getValue(field), abs(delta))
            lines += "$NOISE_SCHEMA,${r.seed},$field,${c[ix.getValue(field)]},${NoiseIo.fmt(delta)},${if (pass) "PASS" else "MISMATCH"}"
        }
        return BaselineRowResult(mismatches, compared)
    }

    private fun report(
        r: List<NoiseRow>,
        f: Int,
        n: Int,
        m: TerrainClimateMode,
        h: String,
        summary: String,
        performance: String,
        compatibility: String
    ): String {
        val pairedTable = pairedTable(summary)
        return """# Terrain Noise Benchmark

Schema 1; configHash `$h`; climate mode `$m`; requested evaluation seeds $n; completed rows ${r.size}; failed configurations $f. Calibration seed set and coefficients are recorded separately in `calibration-seeds.csv` and `calibration-coefficients.csv`.

## Method

A is production Value Noise; B is OpenSimplex2 using the same two production frequencies and weights; C and D compare Value Noise and OpenSimplex2 with the Phase 2A five octave fBm profile; E and F apply RMS coefficients fit on the independent calibration seed set. G adds the separate masked ridged field after A–F. The RMS is calculated from the unclamped experimental noise contribution over land and targets A's RMS. Continental generation, land mask, warp amount, climate policy and D8 hydrology are held fixed. Controlled climate uses the same production climate fields across variants.

## Direct measurements

Per-seed measurements and paired bootstrap intervals are in the CSV files. The spectrum export reports one-cell X/Y/diagonal spatial autocorrelation, not a full radial PSD. The PNG diagnostics use common fixed scales and baseline-selected seed samples. The summary reports paired means, medians, 2,000-resample 95% bootstrap intervals, relative effect and paired correlation.

## Paired results

$pairedTable

No practical-effect thresholds were pre-registered for this phase; confidence intervals and relative effects describe measured changes but do not establish practical value.

## Baseline compatibility

$compatibility

## Performance

One warmup and five repeated `NoiseFields`, `HydrologyResolver`, and `BiomeResolver` pipeline measurements were made per variant and seed. Total is the median of direct end-to-end wall-clock samples, not a sum of stage medians. P95 below is the 95th percentile across seed-level medians. Hydrology stages come from the existing resolver's stage timer.

$performance

## Interpretation and limitations

No single quality score is computed. Land mask is held fixed, so coastlines are not compared. Means, slopes, basin counts, lakes, river cells and runtime are proxies, not proof of geographic realism or RPG suitability. Climate is controlled only. Heap is process-wide and sampled rather than allocated bytes. This runner's current schema does not yet export full lake volume/depth and unique river-edge distributions. A failed row is not a zero. No production algorithm is promoted by this report.

## Recommendation

No conclusion is made until the paired results in this run are inspected against predeclared RPG constraints. A–F isolate the requested factors; G is a distinct terrain-model experiment. Production remains on A during research.
"""
    }

    private fun pairedTable(summary: String): String = buildString {
        append("| Metric | Comparison | Pairs | Mean delta | Median delta | 95% paired bootstrap CI | Relative effect | Pair correlation |\n|---|---|---:|---:|---:|---:|---:|---:|\n")
        for (line in summary.lineSequence().drop(1).filter { it.isNotBlank() }) {
            val c = line.split(',')
            if (c.size >= 10) append("| ${c[1]} | ${c[2]} | ${c[3]} | ${c[4]} | ${c[5]} | [${c[6]}, ${c[7]}] | ${c[8]} | ${c[9]} |\n")
        }
    }
}
