package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import java.util.Locale
import java.util.Random
import kotlin.math.roundToInt

internal object Phase2FReport {
    fun writeManifestAndReport(out: File, selected: List<Long>, seeds: List<Long>, detailModes: List<TerrainDetailMode>, sourceSeeds: File, phase2FCollectors: Phase2FCollectors) {
        writeArtifacts(out, phase2FCollectors)
        writePerformanceSummary(out, phase2FCollectors.timings)
        writeReportFrom(out)
        writeManifest(out, selected, seeds, detailModes, sourceSeeds)
        qualifyDecision(out)
    }

    private fun writeArtifacts(out: File, c: Phase2FCollectors) {
        val biomeCols = Biome.values().joinToString(",") { "biome_area_delta_${it.name}_m2" }
        write(out, "terrain-spatial-stability.csv", "seed,detail_mode,resolution_a,resolution_b,land_iou,land_cell_agreement,elevation_mae_m,elevation_rmse_m,biome_agreement,components_a,components_b,largest_land_component_a_cells,largest_land_component_b_cells,island_components_le_12km2_a,island_components_le_12km2_b,island_area_le_12km2_a_cells,island_area_le_12km2_b_cells,elevation_a_p5_m,elevation_a_p50_m,elevation_a_p95_m,elevation_b_p5_m,elevation_b_p50_m,elevation_b_p95_m,slope_a_p50,slope_a_p95,slope_b_p50,slope_b_p95,coastline_median_displacement_m,coastline_p95_displacement_m,$biomeCols", c.terrain)
        write(out, "lake-correspondence.csv", "seed,detail_mode,resolution_a,resolution_b,event,lake_a,lake_b,overlap_iou,centroid_displacement_m,surface_elevation_delta_m,physical_area_delta_m2,volume_delta_m3,spillway_displacement_m,endorheic_stable,volume_a_m3,volume_b_m3,lake_area_class_a,lake_area_class_b", c.lakes)
        write(out, "catchment-correspondence.csv", "seed,detail_mode,resolution_a,resolution_b,event,catchment_a,catchment_b,overlap_iou,physical_area_a_m2,physical_area_b_m2,area_class_a,area_class_b", c.catchments)
        write(out, "river-spatial-stability.csv", "seed,detail_mode,resolution_a,resolution_b,river_cells_a,river_cells_b,overlap_within_1km,overlap_within_2km,overlap_within_4km,symmetric_median_displacement_m,symmetric_p95_displacement_m,paths_a,paths_b", c.rivers)
        write(out, "traversal-comparison.csv", "seed,detail_mode,resolution_a,resolution_b,profile,start_x_m,start_y_m,goal_x_m,goal_y_m,reachable_a,reachable_b,path_length_a_m,path_length_b_m,path_cost_a_m,path_cost_b_m,route_deviation_median_m,route_deviation_p95_m,river_crossings_a,river_crossings_b", c.traversal)
        write(out, "crossing-candidates.csv", "seed,detail_mode,resolution,profile,x_m,y_m", c.crossingCandidates)
        write(out, "settlement-suitability.csv", "seed,detail_mode,resolution_a,resolution_b,max_slope_deg,max_local_relief_m,max_freshwater_distance_m,candidates_a,candidates_b,candidate_iou,candidate_area_a_m2,candidate_area_b_m2", c.settlement)
    }

    private fun writePerformanceSummary(out: File, timings: List<String>) {
        val perfSummaries = timings.map { it.split(',') }.groupBy { it[1] to it[2] }.map { (key, rows) ->
            fun q(col: Int, p: Double): Long { val values = rows.map { it[col].toLong() }.sorted(); return values[((values.size - 1) * p).roundToInt()] }
            "${key.first},${key.second},${rows.size},${q(3, .5)},${q(3, .95)},${q(4, .5)},${q(4, .95)},${q(5, .5)},${q(5, .95)}"
        }
        write(out, "performance-summary.csv", "detail_mode,resolution,seed_count,median_pipeline_nanos,p95_seed_pipeline_nanos,median_thread_allocated_bytes,p95_thread_allocated_bytes,median_heap_delta_bytes,p95_heap_delta_bytes", perfSummaries)
        write(out, "performance-raw.csv", "seed,detail_mode,resolution,pipeline_nanos,thread_allocated_bytes,used_heap_delta_bytes", timings)
    }

    internal fun writeReportFrom(out: File) {
        val file = File(out, "terrain-spatial-stability.csv")
        require(file.isFile) { "Missing $file" }
        val lines = file.readLines().filter(String::isNotBlank)
        require(lines.size > 1) { "No paired measurements in $file" }
        val header = lines.first().split(',').withIndex().associate { it.value to it.index }
        val records = lines.drop(1).map { it.split(',') }
        val output = mutableListOf<String>()
        val rng = Random(24301L)
        for (mode in records.map { it[header.getValue("detail_mode")] }.distinct()) for (pair in listOf("R175-R350", "R350-R700")) for (metric in PAIRED_METRICS) {
            val differences = pairedDifferences(records, header, mode, pair, metric)
            if (differences.isEmpty()) continue
            output += bootstrapRow(mode, pair, metric, differences, rng)
        }
        write(out, "paired-comparisons.csv", "schema_version,detail_mode,comparison,metric,paired_seeds,mean,median,p5,p95,bootstrap_95_ci_low,bootstrap_95_ci_high,predeclared_threshold,seeds_meeting_threshold,seeds_outside_threshold,ci_gate_pass", output)
        println("Wrote ${output.size} paired bootstrap summaries to ${File(out,"paired-comparisons.csv")}")
    }

    private fun pairedDifferences(records: List<List<String>>, header: Map<String, Int>, mode: String, pair: String, metric: String): List<Double> {
        val (ra, rb) = pair.split('-')
        return records.filter { it[header.getValue("detail_mode")] == mode && it[header.getValue("resolution_a")] == ra && it[header.getValue("resolution_b")] == rb }
            .mapNotNull { it.getOrNull(PAIRED_METRIC_INDEX.getValue(metric))?.toDoubleOrNull() }.filter(Double::isFinite)
    }

    private fun writeManifest(out: File, selected: List<Long>, seeds: List<Long>, detailModes: List<TerrainDetailMode>, sourceSeeds: File) {
        File(out, "manifest.json").writeText("""{
  "schemaVersion": 1,
  "experiment": "terrain-research-phase-2f-spatial-qualification",
  "status": "PARTIAL_QUALIFICATION",
  "seedFile": "${sourceSeeds.path}",
  "seeds": [${selected.joinToString(",")}],
  "plannedSeedCount": ${seeds.size},
  "completedSeedCount": ${selected.size},
  "completedConfigurations": ${selected.size*6},
  "representativeMapCases": "control seed 24301 only; run --diagnostics-from after the full paired export for typical/unfavorable/favorable cases",
  "resolutions": [175,350,700],
  "worldExtentMeters": [$PHASE2F_EXTENT,$PHASE2F_EXTENT],
  "commonComparisonGrid": [$PHASE2F_COMMON,$PHASE2F_COMMON],
  "coordinateConvention": "legacy raster samples at index/(size-1)*extent; comparisons use physical common-grid cell centers",
  "modes": ["FIXED_TERRAIN_SPECTRUM","SCALE_AWARE_DETAIL"],
  "generator": "production Value Noise, D8, Priority-Flood, lakes, rivers, biomes; no parameter changes",
  "jvm": "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}",
  "maxHeapBytes": ${Runtime.getRuntime().maxMemory()},
  "experimentConfigHash": "${Phase2FHash.experimentConfigHash(selected)}",
  "decision": "CONDITIONAL",
  "productionResolution": 175,
  "bootstrap": {"resamples": 2000, "seed": 24301, "metrics": ["land_iou", "elevation_mae_m", "elevation_rmse_m", "biome_agreement"]},
  "predeclaredThresholds": {"land_iou_min": 0.98, "elevation_mae_m_max": 25, "elevation_rmse_m_max": 50, "biome_agreement_min": 0.90, "coast_median_displacement_m_max": 2000, "coast_p95_displacement_m_max": 5000, "river_overlap_4km_min": 0.80, "settlement_candidate_iou_min": 0.75, "generation_time_ratio_max": 2.0},
  "limitations": ["Common-grid cell width is 1 km; coast and river distances use an 8-neighbour chamfer approximation. Traversal uses a 5 km research grid and one paired physical origin-destination per seed.", "Catchment terminal outlet identity, drainage destination consistency, basin-boundary displacement, discharge-weighted river stability, and short-segment-filter sensitivity are not yet measured.", "Diagnostic maps cover control seed 24301 (or the first requested seed in a pilot), not selected typical/favorable/unfavorable cases. Performance stage-level timings are not separated. Paired bootstrap applies only to land IoU, elevation MAE/RMSE, and biome agreement."],
  "sourceSha256": "${Phase2FHash.sourceHash()}"
}""")
        File(out, "qualification-phase-2f-report.md").writeText("""# Terrain Research — Phase 2F

Status: **CONDITIONAL — ${selected.size} of ${seeds.size} paired seeds analyzed**.

Predeclared per-metric R2-vs-R1 gates (no composite score): land-mask IoU ≥ 0.98; elevation MAE ≤ 25 m and RMSE ≤ 50 m; biome agreement ≥ 0.90; median coastline displacement ≤ 2 km and P95 ≤ 5 km; river overlap within 4 km ≥ 0.80; settlement-candidate IoU ≥ 0.75; and generation-time ratio R2/R1 ≤ 2.0. These thresholds are recorded before the full paired run. Bootstrap gates use the per-seed CI as well as the listed distribution; no aggregate quality score is calculated.

This run computes common-coordinate land-mask IoU, elevation error and percentiles, slope percentiles, biome agreement/area deltas, land components, coastline displacement, area-projected many-to-many lake/catchment overlaps, river overlap tolerances and displacement, terrain traversal, route crossing candidates, threshold-sensitive settlement candidates, plus generation timing observations for ${selected.size} paired seeds and both terrain-detail modes. One untimed fixed-spectrum R1 JVM warm-up was excluded. Performance P95 is across paired-seed observations, not repeated per-seed latency. Terrain paired comparisons use 2,000 bootstrap resamples with seed 24301. Production defaults are unchanged (R1 = 175²).

Traversal profiles on the 5 km research grid are: foot (slope weight 2, 35° max, 5 km river-entry penalty), pack (weight 5, 25° max, 12 km penalty), and strenuous (weight 0.8, 45° max, 2 km penalty). Route cost is physical edge length multiplied by slope/biome factors plus river-entry penalty; ocean/lakes and over-threshold edges are blocked. Settlement candidates report a threshold grid of 5°/10° slope, 100/250 m 5×5-cell local relief, and 3/5 km freshwater distance; a 13-of-25 contiguous-land neighborhood rule is applied. These are descriptive research profiles, not gameplay rules.

Decision: **CONDITIONAL**. Remaining gaps are map cases beyond control seed 24301, catchment outlet identity/boundary shifts, discharge-weighted river results, sensitivity to the existing short-segment export filter, and stage-level performance latency. River/coast distance is approximate at 1 km sampling; traversal is 5 km and tests one paired origin-destination per seed. Production remains R1.
""")
        File(out, "progress.txt").delete()
    }

    private fun write(dir: File, name: String, header: String, rows: List<String>) = File(dir, name).writeText(header + "\n" + rows.joinToString("\n") + if (rows.isEmpty()) "" else "\n")

    private class CsvTable(val rows: List<List<String>>, val index: Map<String, Int>)

    private class QualificationStats(val coastMedian: Double, val coastP95: Double, val rr: List<Double>, val sr: List<Double>, val timeRatio: Double)

    private class QualificationData(
        val dir: File,
        val base: List<List<String>>,
        val terrain: CsvTable,
        val paired: CsvTable,
        val stats: QualificationStats
    ) {
        val ti get() = terrain.index
        val pRows get() = paired.rows
        val pi get() = paired.index
        val coastMedian get() = stats.coastMedian
        val coastP95 get() = stats.coastP95
        val rr get() = stats.rr
        val sr get() = stats.sr
        val timeRatio get() = stats.timeRatio
    }

    internal fun qualifyDecision(dir: File) {
        val data = loadQualification(dir) ?: return
        val gates = evaluateGates(data)
        val decision = if (gates.all { it.second }) "CONDITIONAL" else "KEEP_R1"
        val plannedCount = updateManifest(dir, decision)
        updateReport(dir, data, gates, decision, plannedCount)
        println("Phase 2F decision: $decision; failed gates: ${gates.count { !it.second }}/${gates.size}")
    }

    private fun loadQualification(dir: File): QualificationData? {
        val terrain = readCsv(File(dir, "terrain-spatial-stability.csv"))
        val rows = terrain.first
        val ti = terrain.second
        val base = rows.filter { it[ti.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[ti.getValue("resolution_a")] == "R175" && it[ti.getValue("resolution_b")] == "R350" }
        if (base.isEmpty()) return null
        val paired = readCsv(File(dir, "paired-comparisons.csv"))
        val pRows = paired.first
        val pi = paired.second
        val coastMedian = csvMedian(metricValues(base, ti, "coastline_median_displacement_m"))
        val coastP95 = csvMedian(metricValues(base, ti, "coastline_p95_displacement_m"))
        val river = readCsv(File(dir, "river-spatial-stability.csv"))
        val rr = river.first.filter { it[river.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[river.second.getValue("resolution_a")] == "R175" && it[river.second.getValue("resolution_b")] == "R350" }.map { it[river.second.getValue("overlap_within_4km")].toDouble() }.sorted()
        val settlement = readCsv(File(dir, "settlement-suitability.csv"))
        val sr = settlement.first.filter { it[settlement.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[settlement.second.getValue("resolution_a")] == "R175" && it[settlement.second.getValue("resolution_b")] == "R350" && it[settlement.second.getValue("max_slope_deg")] == "5.0" && it[settlement.second.getValue("max_local_relief_m")] == "100.0" && it[settlement.second.getValue("max_freshwater_distance_m")] == "3000.0" }.map { it[settlement.second.getValue("candidate_iou")].toDouble() }.sorted()
        val perf = readCsv(File(dir, "performance-summary.csv"))
        val pr = perf.first.filter { it[perf.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" }.associate { it[perf.second.getValue("resolution")].toInt() to it[perf.second.getValue("median_pipeline_nanos")].toDouble() }
        val timeRatio = pr[350]!! / pr[175]!!
        return QualificationData(dir, base, CsvTable(rows, ti), CsvTable(pRows, pi), QualificationStats(coastMedian, coastP95, rr, sr, timeRatio))
    }

    private fun metricValues(source: List<List<String>>, idx: Map<String, Int>, metric: String) =
        source.mapNotNull { it.getOrNull(idx.getValue(metric))?.toDoubleOrNull()?.takeIf(Double::isFinite) }.sorted()

    private fun csvMedian(v: List<Double>) = if (v.size % 2 == 0) (v[v.size / 2 - 1] + v[v.size / 2]) / 2 else v[v.size / 2]

    private fun ciPass(data: QualificationData, metric: String) = data.pRows.firstOrNull {
        it[data.pi.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[data.pi.getValue("comparison")] == "R175-R350" && it[data.pi.getValue("metric")] == metric
    }?.get(data.pi.getValue("ci_gate_pass")) == "true"

    private fun evaluateGates(data: QualificationData): List<Pair<String, Boolean>> = listOf(
        "land IoU 95% CI lower >= 0.98" to ciPass(data, "land_iou"),
        "elevation MAE 95% CI upper <= 25 m" to ciPass(data, "elevation_mae_m"),
        "elevation RMSE 95% CI upper <= 50 m" to ciPass(data, "elevation_rmse_m"),
        "biome agreement 95% CI lower >= 0.90" to ciPass(data, "biome_agreement"),
        "median coastline displacement <= 2 km" to (data.coastMedian <= 2000.0),
        "median seed P95 coastline displacement <= 5 km" to (data.coastP95 <= 5000.0),
        "median river overlap within 4 km >= 0.80" to (csvMedian(data.rr) >= .80),
        "median settlement candidate IoU >= 0.75" to (csvMedian(data.sr) >= .75),
        "median pipeline time ratio R2/R1 <= 2.0" to (data.timeRatio <= 2.0)
    )

    private fun updateManifest(dir: File, decision: String): Int {
        val manifestFile = File(dir, "manifest.json")
        var plannedCount = 200
        if (!manifestFile.isFile) return plannedCount
        var s = manifestFile.readText().replace("\"decision\": \"CONDITIONAL\"", "\"decision\": \"$decision\"")
        plannedCount = Regex("\"plannedSeedCount\": (\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val complete = Regex("\"completedSeedCount\": (\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        s = s.replace("\"status\": \"PARTIAL_QUALIFICATION\"", "\"status\": \"${if (complete >= plannedCount && plannedCount == 200) "FULL_PAIRED_DATASET_EVALUATED" else "PILOT_EVALUATED"}\"")
        s = s.replace(Regex("\"sourceSha256\": \"[0-9a-f]+\""), "\"sourceSha256\": \"${Phase2FHash.sourceHash()}\"")
        manifestFile.writeText(s)
        return plannedCount
    }

    private fun updateReport(dir: File, data: QualificationData, gates: List<Pair<String, Boolean>>, decision: String, plannedCount: Int) {
        val report = File(dir, "qualification-phase-2f-report.md")
        if (!report.isFile) return
        var s = report.readText()
        s = s.replace(Regex("Status: \\*\\*CONDITIONAL.*\\*\\*."), "Status: **$decision — $plannedCount paired seeds evaluated**.").replace("Decision: **CONDITIONAL**.", "Decision: **$decision**.")
        val section = decisionSection(data, gates)
        s = s.substringBefore("\n## Predeclared decision gates").trimEnd() + section
        report.writeText(s)
    }

    private fun decisionSection(data: QualificationData, gates: List<Pair<String, Boolean>>): String = buildString {
        append("\n\n## Paired spatial results and decision gates\n\n")
        append("Fixed-spectrum R2/R1: ${metricSummary(data, "land_iou")}; ${metricSummary(data, "elevation_mae_m")}; ${metricSummary(data, "elevation_rmse_m")}; ${metricSummary(data, "biome_agreement")}.\n\n")
        append(String.format(Locale.US, "Coast median %.0f m, median seed P95 %.0f m; river overlap within 4 km median %.3f; settlement-candidate IoU median %.3f; pipeline time ratio %.2f×.", data.coastMedian, data.coastP95, csvMedian(data.rr), csvMedian(data.sr), data.timeRatio))
        append("\n\nWorst-case seeds: ")
        append(worstCaseLine(data))
        append("\n\n")
        gates.forEach { (label, pass) -> append("- ${if (pass) "PASS" else "FAIL"}: $label\n") }
        append("\nDecision follows the independent predeclared gates; no aggregate quality score is used.\n")
    }

    private fun metricSummary(data: QualificationData, metric: String): String {
        val r = data.pRows.first { it[data.pi.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[data.pi.getValue("comparison")] == "R175-R350" && it[data.pi.getValue("metric")] == metric }
        return String.format(Locale.US, "%s mean %.3f, median %.3f, P5/P95 %.3f/%.3f, 95%% CI %.3f–%.3f", metric, r[data.pi.getValue("mean")].toDouble(), r[data.pi.getValue("median")].toDouble(), r[data.pi.getValue("p5")].toDouble(), r[data.pi.getValue("p95")].toDouble(), r[data.pi.getValue("bootstrap_95_ci_low")].toDouble(), r[data.pi.getValue("bootstrap_95_ci_high")].toDouble())
    }

    private fun worstCaseLine(data: QualificationData): String {
        val worstLand = data.base.minBy { it[data.ti.getValue("land_iou")].toDouble() }
        val worstElevation = data.base.maxBy { it[data.ti.getValue("elevation_mae_m")].toDouble() }
        val river = readCsv(File(data.dir, "river-spatial-stability.csv"))
        val worstRiver = river.first.filter { it[river.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[river.second.getValue("resolution_a")] == "R175" && it[river.second.getValue("resolution_b")] == "R350" }.minBy { it[river.second.getValue("overlap_within_4km")].toDouble() }
        val settlement = readCsv(File(data.dir, "settlement-suitability.csv"))
        val worstSettlement = settlement.first.filter { it[settlement.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM" && it[settlement.second.getValue("resolution_a")] == "R175" && it[settlement.second.getValue("resolution_b")] == "R350" && it[settlement.second.getValue("max_slope_deg")] == "5.0" && it[settlement.second.getValue("max_local_relief_m")] == "100.0" && it[settlement.second.getValue("max_freshwater_distance_m")] == "3000.0" }.minBy { it[settlement.second.getValue("candidate_iou")].toDouble() }
        return "land IoU ${worstLand[data.ti.getValue("seed")]} (${worstLand[data.ti.getValue("land_iou")]}); elevation MAE ${worstElevation[data.ti.getValue("seed")]} (${worstElevation[data.ti.getValue("elevation_mae_m")]} m); river overlap ${worstRiver[river.second.getValue("seed")]} (${worstRiver[river.second.getValue("overlap_within_4km")]}); settlement-candidate IoU ${worstSettlement[settlement.second.getValue("seed")]} (${worstSettlement[settlement.second.getValue("candidate_iou")]})."
    }

    private fun readCsv(file: File): Pair<List<List<String>>, Map<String, Int>> {
        val lines = file.readLines().filter(String::isNotBlank)
        val h = lines.first().split(',').withIndex().associate { it.value to it.index }
        return lines.drop(1).map { it.split(',') } to h
    }

    private fun bootstrapRow(mode: String, pair: String, metric: String, differences: List<Double>, rng: Random): String {
        fun quantile(values: List<Double>, p: Double) = values.sorted().let { it[((it.size - 1) * p).roundToInt()] }
        val boot = List(2000) { (0 until differences.size).sumOf { differences[rng.nextInt(differences.size)] } / differences.size }
        val mean = differences.average()
        val median = quantile(differences, .5)
        val threshold = when (metric) { "land_iou" -> .98; "elevation_mae_m" -> 25.0; "elevation_rmse_m" -> 50.0; else -> .90 }
        val meets = differences.count { if (metric == "elevation_mae_m" || metric == "elevation_rmse_m") it <= threshold else it >= threshold }
        val ciLow = quantile(boot, .025)
        val ciHigh = quantile(boot, .975)
        val ciPass = if (metric == "elevation_mae_m" || metric == "elevation_rmse_m") ciHigh <= threshold else ciLow >= threshold
        return "1,$mode,$pair,$metric,${differences.size},$mean,$median,${quantile(differences,.05)},${quantile(differences,.95)},$ciLow,$ciHigh,$threshold,$meets,${differences.size-meets},$ciPass"
    }

    private val PAIRED_METRICS = listOf("land_iou", "elevation_mae_m", "elevation_rmse_m", "biome_agreement")
    private val PAIRED_METRIC_INDEX = mapOf("land_iou" to 4, "elevation_mae_m" to 6, "elevation_rmse_m" to 7, "biome_agreement" to 8)
}
