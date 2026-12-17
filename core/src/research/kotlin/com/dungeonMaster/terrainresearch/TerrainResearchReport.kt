package com.dungeonMaster.terrainresearch

import java.io.File
import java.util.Locale
import kotlin.math.abs

/** Paired bootstrap summary, summary.json and report.md rendering for the terrain baseline collector. */
internal object TerrainResearchReport {

    fun requireReportSchema(manifest: String) {
        val schema = Regex("\\\"resultSchemaVersion\\\":(\\d+)").find(manifest)?.groupValues?.get(1)?.toInt()
            ?: error("resultSchemaVersion missing in manifest")
        require(schema == TerrainResearchCommon.RESULT_SCHEMA) {
            "Cannot interpret result schema $schema with report schema ${TerrainResearchCommon.RESULT_SCHEMA}"
        }
    }

    fun pairedDiagnosticFields(csvLine: String): Map<String, String> {
        val header = TerrainResearchCommon.PAIRED_HEADER.split(',')
        val cells = TerrainResearchCommon.parseCsv(csvLine)
        require(cells.size == header.size) { "Paired CSV schema mismatch: expected ${header.size} fields, found ${cells.size}" }
        return header.zip(cells).toMap()
    }

    private class ReportData(val out: File) {
        val generatorHash: String = Regex("\\\"generatorConfigHash\\\":\\\"([^\\\"]+)\\\"")
            .find(File(out, "manifest.json").readText())?.groupValues?.get(1) ?: "unavailable"
        val metricsRows = data("terrain-metrics.csv")
        val hydro = data("hydrology-metrics.csv")
        val distributions = data("terrain-distributions.csv")
        val height: List<List<String>>
        val slope: List<List<String>>
        val lakes: List<List<String>>
        val directional: List<List<String>>
        val bootstrap: List<List<String>>
        val performance: List<List<String>>

        init {
            val distByMetric = distributions.groupBy { it[2] }
            height = distByMetric["height"].orEmpty()
            slope = distByMetric["slope"].orEmpty()
            lakes = data("lakes.csv")
            directional = data("directional-metrics.csv")
            bootstrap = data("raw-smoothed-bootstrap.csv")
            performance = data("performance.csv")
        }

        private fun data(name: String): List<List<String>> =
            File(out, name).readLines().drop(1).filter { it.isNotBlank() }.map { TerrainResearchCommon.parseCsv(it) }
    }

    fun nums(rows: List<List<String>>, index: Int): List<Double> =
        rows.mapNotNull { it.getOrNull(index)?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } }

    private fun stats(name: String, v: List<Double>): String =
        if (v.isEmpty()) "| $name | 0 | n/a | n/a | n/a | n/a |"
        else "| $name | ${v.size} | ${v.average().fmt()} | ${TerrainResearchCommon.q(v.sorted(), .5).fmt()} | ${v.minOrNull()!!.fmt()} | ${v.maxOrNull()!!.fmt()} |"

    private fun Double.fmt(): String = String.format(Locale.ROOT, "%.6f", this)

    private fun baseMetrics(d: ReportData): List<Pair<String, List<Double>>> {
        val depressionData = d.out.let { File(it, "depressions.csv").readLines().drop(1).filter { s -> s.isNotBlank() }.map { s -> TerrainResearchCommon.parseCsv(s) } }
        return listOf(
            "Height mean (normalized)" to nums(d.metricsRows, 4),
            "Height standard deviation" to nums(d.metricsRows, 6),
            "Land fraction" to nums(d.metricsRows, 7),
            "Mean land slope (m/m)" to nums(d.metricsRows, 8),
            "Median land slope (m/m)" to nums(d.metricsRows, 9),
            "Land fraction with slope < 0.01 m/m" to nums(d.slope, 11),
            "Land fraction with slope ≥ 0.05 m/m" to nums(d.slope, 12),
            "Eastward height autocorrelation (lag 1)" to nums(d.metricsRows, 11),
            "Geometric depressions / seed" to d.hydro.map { it[1] }.distinct()
                .map { seed -> depressionData.count { it[1] == seed }.toDouble() },
            "Potential basins / seed" to nums(d.hydro, 3),
            "Filled lakes / seed" to nums(d.hydro, 4),
            "Flowing lakes / seed" to nums(d.hydro, 5),
            "Endorheic lakes / seed" to nums(d.hydro, 6),
            "River paths / seed" to nums(d.hydro, 9),
            "River cells / seed" to nums(d.hydro, 10)
        )
    }

    private fun heightQuantiles(d: ReportData): List<Pair<String, List<Double>>> = listOf(
        "height q05" to nums(d.height, 4),
        "height q25" to nums(d.height, 5),
        "height median" to nums(d.height, 6),
        "height q75" to nums(d.height, 7),
        "height q95" to nums(d.height, 8),
        "slope q05 (m/m)" to nums(d.slope, 4),
        "slope q25 (m/m)" to nums(d.slope, 5),
        "slope median (m/m)" to nums(d.slope, 6),
        "slope q75 (m/m)" to nums(d.slope, 7),
        "slope q95 (m/m)" to nums(d.slope, 8)
    )

    private fun lakeSummary(d: ReportData): List<Pair<String, List<Double>>> = listOf(
        "Lake area (km²)" to nums(d.lakes, 5),
        "Lake volume (m³)" to nums(d.lakes, 6),
        "Lake mean depth (m)" to nums(d.lakes, 7),
        "Lake maximum depth (m)" to nums(d.lakes, 8)
    )

    private fun waterBalance(d: ReportData): String {
        val lakeErrors = nums(d.lakes, 17)
        val equilibrium = nums(d.lakes, 16)
        val landErrors = nums(d.hydro, 8).map { abs(it) }
        val cascadeData = File(d.out, "cascade-transfers.csv").readLines().drop(1).filter { it.isNotBlank() }
            .map { TerrainResearchCommon.parseCsv(it) }
        val cascadeErrors = nums(cascadeData, 7).map { abs(it) }
        return "Land conservation error: mean |error| ${landErrors.average().fmt()} m³/year, maximum ${landErrors.maxOrNull()?.fmt() ?: "n/a"}; lake local equilibrium residual max |value| ${equilibrium.maxOfOrNull { abs(it) }?.fmt() ?: "n/a"} m³/year; lake conservation error max |value| ${lakeErrors.maxOfOrNull { abs(it) }?.fmt() ?: "n/a"} m³/year; cascade-transfer error max |value| ${cascadeErrors.maxOrNull()?.fmt() ?: "n/a"} m³/year."
    }

    private fun directionalSummary(d: ReportData): String {
        val anisotropy = d.directional.groupBy { it[2] + "|" + it[3] }.mapValues { (_, rs) ->
            rs.groupBy { it[1] }.values.mapNotNull { it.firstOrNull()?.getOrNull(6)?.toDoubleOrNull() }
        }
        return anisotropy.entries.joinToString("\n") { (key, v) ->
            "| ${key.replace("|", " / ")} | ${v.size} | ${v.average().fmt()} |"
        }
    }

    private fun topDirections(d: ReportData): String =
        d.directional.filter { it[2] == "D8" && it[3] == "cell_count" && it[4] != "undefined_ocean_or_outlet" }
            .groupBy { it[4] }
            .mapValues { (_, rs) -> nums(rs, 5).average() }.entries.sortedByDescending { it.value }.take(3)
            .joinToString(", ") { "${it.key} ${it.value.fmt()} cells" }

    private fun effectTable(d: ReportData): String = d.bootstrap.joinToString("\n") { r ->
        "| ${r[1]} | ${r[2]} | ${r[3].toDouble().fmt()} | ${r[4].toDouble().fmt()} | [${r[5].toDouble().fmt()}, ${r[6].toDouble().fmt()}] | ${r[8].ifBlank { "n/a" }} | ${r[9].ifBlank { "none" }} | ${r[10].ifBlank { "n/a" }} |"
    }

    private fun stageTable(perfGroups: Map<String, List<List<String>>>): String =
        perfGroups.entries.sortedBy { it.key }.joinToString("\n") { (stage, rs) ->
            val med = nums(rs, 4).map { it / 1e6 }
            val p95 = nums(rs, 5).map { it / 1e6 }
            "| $stage | ${rs.size} | ${TerrainResearchCommon.q(med.sorted(), .5).fmt()} | ${TerrainResearchCommon.q(p95.sorted(), .5).fmt()} | ${med.minOrNull()!!.fmt()}–${med.maxOrNull()!!.fmt()} |"
        }

    private fun timeSummary(perfGroups: Map<String, List<List<String>>>): String {
        val generation = perfGroups["generation_total"].orEmpty()
        val times = nums(generation, 4).map { it / 1e6 }
        val heap = nums(generation, 11)
        return "${times.size} seeds, one warmup and five measured runs each; median of per-seed medians ${TerrainResearchCommon.q(times.sorted(), .5).fmt()} ms; range ${times.minOrNull()!!.fmt()}–${times.maxOrNull()!!.fmt()} ms. Median sampled heap ${TerrainResearchCommon.q(heap.sorted(), .5).fmt()} bytes."
    }

    private fun endpoints(d: ReportData): String {
        val endpointGroups = File(d.out, "river-segments.csv").readLines().drop(1).filter { it.isNotBlank() }
            .map { TerrainResearchCommon.parseCsv(it) }
            .filter { it.getOrNull(15) != "channel" }.groupingBy { it[15] }.eachCount().toSortedMap()
        return endpointGroups.entries.joinToString(", ") { "${it.key}: ${it.value}" }.ifBlank { "no terminal segments exported" }
    }

    fun report(id: String, hash: String, seeds: List<Long>, out: File): String {
        val d = ReportData(out)
        val metrics = baseMetrics(d).joinToString("\n") { (name, v) -> stats(name, v) }
        val heightQs = heightQuantiles(d)
        val lakeStats = lakeSummary(d).joinToString("\n") { (name, v) -> stats(name, v) }
        val perfGroups = d.performance.groupBy { it[2] }
        return reportOpening(id, hash, seeds, d, metrics, heightQs, lakeStats) +
            reportMiddleSections(d, perfGroups) +
            reportMethodsSection()
    }

    private fun reportOpening(id: String, hash: String, seeds: List<Long>, d: ReportData, metrics: String, heightQs: List<Pair<String, List<Double>>>, lakeStats: String): String =
        """# Terrain Research: $id

Config hash: `$hash`
Generator config hash: `${d.generatorHash}`
Result schema: ${TerrainResearchCommon.RESULT_SCHEMA}
Seeds: ${seeds.size}; control seed 24301 ${if (24301L in seeds) "is included" else "is not included in this experiment"}. The ordered seed list is in `seeds.csv`.

## Summary

| Metric | Valid | Mean | Median | Min | Max |
|---|---:|---:|---:|---:|---:|
""" + metrics + """

## Height and slope quantiles

| Metric | Valid seeds | Mean per-seed quantile |
|---|---:|---:|
""" + heightQs.joinToString("\n") { (name, v) -> "| $name | ${v.size} | ${v.average().fmt()} |" } + """

## Lake distributions

| Metric | Valid lakes | Mean | Median | Min | Max |
|---|---:|---:|---:|---:|---:|
""" + lakeStats + """

## Water balance checks

""" + waterBalance(d) + """

Global water balance is not calculated as one scalar: the model mixes land runoff with lake-local precipitation and uses internal lake transfers. The CSVs keep those terms separate to avoid counting a cascade as external water input.
"""

    private fun reportMiddleSections(d: ReportData, perfGroups: Map<String, List<List<String>>>): String =
        """
## Directional bias

| Network / weighting | Seeds | Mean axial anisotropy |
|---|---:|---:|
|---|---:|---:|
""" + directionalSummary(d) + """

Most frequent D8 cell directions: ${topDirections(d)}. Accumulated-runoff-weighted counts deliberately count the same accumulated runoff again at downstream cells.

## RAW vs smoothed

| Metric | Paired seeds | Mean delta (smoothed − raw) | Median delta | Paired bootstrap 95% CI | Pair correlation | Min practical effect | Threshold reached |
|---|---:|---:|---:|---:|---:|---:|---:|
""" + effectTable(d) + """

## Performance

""" + timeSummary(perfGroups) + """

| Stage | Seeds | Median per-seed median (ms) | Median per-seed P95 (ms) | Median range (ms) |
|---|---:|---:|---:|---:|
""" + stageTable(perfGroups) + """
River terminal segment classifications: ${endpoints(d)}.
"""

    private fun reportMethodsSection(): String =
        """
## Methods and limits

- Height metrics use normalized source height in [0,1]. Land area is land-cell count × 4 km²; the map contains 122,500 km².
- Slope is the forward-difference physical gradient magnitude (m/m), using 3.5 km elevation range and 2 km cell spacing.
- Lag-1 autocorrelation uses east-neighbor height samples centered on the measured mean. Slope is a land-cell gradient in m/m; distributions and flat/steep fractions are in `terrain-distributions.csv`.
- `depressions.csv` records geometric filled depressions, `potential-basins.csv` the production basin candidates, and `lakes.csv` the filled production lakes. Geometric spill level is the maximum Priority-Flood filled level over each component; its volume is the terrain volume to that level. Catchment area is only reported for production basins.
- `river-geometry.csv` stores raw D8 and production-smoothed segments. `river-sinuosity.csv` reports descriptive, unpaired 5/10/20 km windows within each path; paths shorter than a window have no observation. Each row reports window-local directed slope, total elevation variation, sinuosity ratio, and length-weighted accumulated runoff (m³/year).
- Direction angles use screen coordinates: 0° east, 90° south, clockwise. `strahler_order` uses the river-mask D8 subgraph and source-to-outlet topological traversal. `self_intersections` count strict interior crossings between non-adjacent segments within each route; confluences between routes are not counted.
- Schema 5 defines `raw-smoothed-paired.csv` as whole-route paired sinuosity, path-based length and anisotropy, self-intersections, route count, and endpoint count. `raw-smoothed-bootstrap.csv` resamples matched seed-paired deltas using 2,000 draws and a fixed internal seed. Shared downstream edges are repeated for every source route, so these are not unique-network totals. Axis anisotropy is the length-weighted axial resultant, not a test of geographic realism.
- `performance.csv` has one warmup and five measured runs per seed and stage. P95 with five repetitions equals the slowest observation. Heap is a process-wide snapshot after sampling, not per-stage allocation; JVM allocation volume is not measured.
- The collector also emits directional histograms, D8 undefined outlet/ocean counts, cascade-transfer errors, raw/smoothed self-intersections and path endpoint counts (the same production paths feed both geometry modes). PSD analysis and a separate numerical measure of visible raster gaps remain out of scope; raster gaps are not claimed to be measured.

## Phase 2 recommendations

1. Add radial PSD and two-axis/diagonal autocorrelation to assess spatial structure independently of octave labels.
2. Define a whole-world water balance using explicit external boundary discharge and lake cascade accounting; retain current land, lake-equilibrium, lake-conservation, and transfer residuals as separate terms.
3. Measure rendered river continuity and junction preservation on raster masks at production resolution, then compare those counts with the vector centerlines.
4. Use the same fixed seeds and practical-effect thresholds for future noise or routing variants; compare them with these per-seed baseline rows before considering production changes.

See the CSV exports, `summary.json`, and `diagnostics/seed-24301/`.
"""

}
