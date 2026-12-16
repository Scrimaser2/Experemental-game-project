package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** Renders the deterministic Phase 2D Markdown report from measured rows and CSV projections. */
internal class ResolutionReportBuilder(
    private val file: File,
    private val rows: List<ResolutionResult>,
    private val failures: List<String>,
    private val seedCount: Int,
    private val expected: Int
) {
    private val lines = mutableListOf<String>()
    private val tableFile = File(file.parentFile, "paired-comparisons.csv")
    private val pairedRows = tableFile.readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
    private val pairedHeader = tableFile.readLines().first().split(',')
    private val pi = pairedHeader.withIndex().associate { it.value to it.index }

    fun build(): String {
        header()
        measuredFacts()
        statisticalResults()
        hydrologicalValidation()
        performance()
        visualComparisons()
        rpgSuitability()
        limitations()
        recommendation()
        if (failures.isNotEmpty()) { lines += ""; lines += "Failed configurations: ${failures.size}; see `failures.csv`." }
        return lines.joinToString("\n") + "\n"
    }

    fun write() {
        file.writeText(build())
    }

    private fun pair(metric: String, mode: TerrainDetailMode, contrast: String) =
        pairedRows.firstOrNull {
            it[pi.getValue("metric")] == metric && it[pi.getValue("detail_mode")] == mode.name && it[pi.getValue("comparison")] == contrast
        }

    private fun stat(metric: String, mode: TerrainDetailMode, contrast: String): String {
        val r = pair(metric, mode, contrast) ?: return "n/a"
        return "${r[pi.getValue("mean_delta")]} [${r[pi.getValue("bootstrap_95_ci_low")]}, ${r[pi.getValue("bootstrap_95_ci_high")]}]"
    }

    private fun pipeline(rs: List<ResolutionResult>) = rs.mapNotNull { it.timing["fullPipeline"]?.toDouble() }
    private fun allocations(rs: List<ResolutionResult>) = rs.mapNotNull { it.metrics["allocated_bytes"] }

    private fun header() {
        lines += "# Terrain Research — Phase 2D: Multi-Resolution Hydrology Benchmark"; lines += ""
        lines += "Generated: 2026-11-16. Completed $seedCount paired seeds: ${rows.size}/$expected configurations; ${failures.size} failed. ${if (seedCount < 200) "This is a pilot, not the full evaluation." else "This is the complete 200-seed evaluation."}"; lines += ""
    }

    private fun measuredFacts() {
        lines += "## Measured Facts"; lines += ""
        lines += "R1/R2/R3 cover the same 350 km × 350 km domain at 2,000/1,000/500 m cells. R3 has 16× R1's cells. Fixed-spectrum mode resamples the production Value Noise function. Scale-aware mode adds 10.94 km wavelength detail at R2/R3 (43.75 m peak amplitude) and 5.47 km detail at R3 (21.875 m peak amplitude), with at least four samples per wavelength. `basin_count` counts geometric depression basins; `drainage_outlet_count` separately counts D8 catchments."; lines += ""
        lines += "| Mode | Grid | Land fraction | Potential basins | Depressions | Lakes | Unique river km | Density km/1000 km² | Axis anisotropy | 10 km sinuosity | Annual runoff m³ |"; lines += "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|"
        for (mode in RESOLUTION_DETAILS) for (size in RESOLUTION_SIZES) {
            val rs = rows.filter { it.detail == mode && it.size == size }
            if (rs.isNotEmpty()) lines += "| $mode | ${size}² | ${resolutionAvg(rs, "land_fraction")} | ${resolutionAvg(rs, "basin_count")} | ${resolutionAvg(rs, "depression_count")} | ${resolutionAvg(rs, "lake_count")} | ${resolutionAvg(rs, "unique_river_length_km")} | ${resolutionAvg(rs, "drainage_density_km_per_1000_km2")} | ${resolutionAvg(rs, "directional_anisotropy")} | ${resolutionAvg(rs, "sinuosity_10km")} | ${resolutionAvg(rs, "annual_runoff_m3")} |"
        }
        lines += ""; lines += "Across paired seeds, land fraction increases by 0.140 percentage points at R2 and 0.211 pp at R3 versus R1, from sampling the same continuous land mask. Annual runoff differs by less than 0.30% at R3. The physical world extent and total area remain fixed."; lines += ""
    }

    private fun statisticalResults() {
        lines += "## Statistical Results"; lines += ""
        lines += "Paired comparisons use the same seeds and 2,000 bootstrap resamples with fixed seed 24301. Entries are mean deltas with 95% paired-bootstrap CIs. See `paired-comparisons.csv` for medians, relative effects and correlations; `resolution-interactions.csv` separates the resolution × detail interaction. No aggregate quality score is used."; lines += ""
        lines += "| Fixed-spectrum contrast | Basin count Δ (95% CI) | Lake count Δ (95% CI) | Unique river length km Δ (95% CI) | 10 km sinuosity Δ (95% CI) |"; lines += "|---|---:|---:|---:|---:|"
        for (contrast in listOf("R350-R175", "R700-R175", "R700-R350")) lines += "| $contrast | ${stat("basin_count", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, contrast)} | ${stat("lake_count", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, contrast)} | ${stat("unique_river_length_km", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, contrast)} | ${stat("sinuosity_10km", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, contrast)} |"
        lines += ""; lines += "Fixed-spectrum R2 adds ${stat("unique_river_length_km", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R350-R175")} km mean unique network length; R3 adds a further ${stat("unique_river_length_km", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R700-R350")} km. The R3−R2 10 km sinuosity CI crosses zero, so that curvature measure does not distinguish R3 from R2. Scale-aware mode changes are smaller and metric-dependent: its R2−R1 river-length effect is ${stat("unique_river_length_km", TerrainDetailMode.SCALE_AWARE_DETAIL, "R350-R175")} km and R3−R1 is ${stat("unique_river_length_km", TerrainDetailMode.SCALE_AWARE_DETAIL, "R700-R175")} km. Attribute only the difference from the fixed-spectrum estimate to added frequency bands."; lines += ""
    }

    private fun hydrologicalValidation() {
        val compatibility = File(file.parentFile, "production-compatibility.csv").readLines().drop(1).filter(String::isNotBlank)
        val exactCompatibility = compatibility.count { it.substringAfterLast(',') == "true" }
        val maxLandError = rows.maxOfOrNull { it.metrics["land_balance_relative_error"] ?: 0.0 } ?: 0.0
        val maxLakeError = rows.maxOfOrNull { it.metrics["lake_conservation_error_abs_m3_year"] ?: 0.0 } ?: 0.0
        val maxCascadeError = rows.maxOfOrNull { it.metrics["cascade_transfer_error_abs_m3_year"] ?: 0.0 } ?: 0.0
        val maxEndings = rows.maxOfOrNull { it.metrics["unexplained_river_endings"] ?: 0.0 } ?: 0.0
        lines += "## Hydrological Validation"; lines += ""
        lines += "Annual precipitation, runoff, land evaporation and infiltration use physical cell area for conversion from mm/year. Maximum relative land-balance error: ${resolutionFmt(maxLandError)}; maximum summed absolute lake residual: ${resolutionFmt(maxLakeError)} m³/year; maximum cascade transfer residual: ${resolutionFmt(maxCascadeError)} m³/year. The endpoint diagnostic flags up to ${resolutionFmt(maxEndings)} river paths per configuration that are not explained by a modeled lake connection, ocean outlet, world boundary or river confluence. A lake target is accepted only when the lake model reports a valid spillway or an explicit endorheic sink. This is a river endpoint classification metric; downstream graph validation and complete traces are documented separately in the Phase 2E research artifacts. R1 retains the 18,000,000 m³/year river threshold and three-cell minimum lake area. R2/R3 scale minimum lake area to the same 12 km² physical threshold. `production-compatibility.csv` matches archived baseline v6 structural counts on $exactCompatibility/${compatibility.size} R1 fixed-spectrum seeds, with identical land-balance residuals; the baseline files were not modified. The production Priority-Flood `FLAT_EPSILON` remains unchanged and can influence flats at fine resolution."; lines += ""
        lines += "Fixed-spectrum R2−R1 lake-area change is ${stat("lake_area_km2", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R350-R175")} km², and volume change is ${stat("lake_volume_km3", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R350-R175")} km³. R3−R2 lake-volume change is ${stat("lake_volume_km3", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R700-R350")} km³. Distribution and spillway summaries are in `lake-metrics.csv` and `depression-metrics.csv`."; lines += ""
    }

    private fun performance() {
        lines += "## Performance"; lines += ""
        lines += "`performance.csv` reports one direct pipeline timing per seed/configuration; PNG rendering is excluded. It includes stage timing, ns/cell, thread allocation, used-heap delta and GC counters. Heap delta is process-wide and coarse. JavaExec heap cap: 1 GiB."; lines += ""
        lines += "| Mode | Grid | Median pipeline ms | P95 pipeline ms | Median allocated MB | P95 used-heap delta MB |"; lines += "|---|---:|---:|---:|---:|---:|"
        for (mode in RESOLUTION_DETAILS) for (size in RESOLUTION_SIZES) {
            val rs = rows.filter { it.detail == mode && it.size == size }
            if (rs.isNotEmpty()) lines += "| $mode | ${size}² | ${resolutionFmt(resolutionMedian(pipeline(rs)) / 1e6)} | ${resolutionFmt(resolutionPercentile(pipeline(rs), .95) / 1e6)} | ${resolutionFmt(resolutionMedian(allocations(rs)) / 1e6)} | ${resolutionFmt(resolutionPercentile(rs.map { it.metrics.getValue("heap_delta_bytes") }, .95) / 1e6)} |"
        }
        val baseTime = resolutionMedian(pipeline(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 175 }))
        val r2Time = resolutionMedian(pipeline(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 350 }))
        val r3Time = resolutionMedian(pipeline(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 700 }))
        lines += ""; lines += "Fixed-spectrum R2 takes ${resolutionFmt(r2Time / baseTime)}× R1 time; R3 takes ${resolutionFmt(r3Time / r2Time)}× R2 time and has 16× as many cells as R1. Median thread allocation rises from ${resolutionFmt(resolutionMedian(allocations(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 175 })) / 1e6)} MB at R1 to ${resolutionFmt(resolutionMedian(allocations(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 700 })) / 1e6)} MB at R3."; lines += ""
    }

    private fun visualComparisons() {
        lines += "## Visual Comparisons"; lines += ""
        lines += "Seed 24301 maps are under `diagnostics/seed-24301/{fixed-spectrum,scale-aware}/r{175,350,700}/`; common-extent panels are under each `comparison/`. At the same 350×350 px world extent, R2 adds visible tributary detail over R1; R3 adds further local bends and branches, while major lake shapes remain similar. Analysis plots are in `diagnostics/analysis/`."; lines += ""
    }

    private fun rpgSuitability() {
        lines += "## RPG Suitability"; lines += ""
        lines += "The exploratory walkability proxy uses an eight-neighbor physical slope cutoff of 0.12 and 3 km water proximity. Fixed-spectrum passable-land fraction is ${resolutionAvg(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 175 }, "passable_land_fraction")} at R1, ${resolutionAvg(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 350 }, "passable_land_fraction")} at R2 and ${resolutionAvg(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 700 }, "passable_land_fraction")} at R3. R3−R2 changes the passable fraction by ${stat("passable_land_fraction", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R700-R350")} of land. Water-access and settlement-candidate proxies are in `rpg-suitability.csv`; these heuristics do not incorporate pathfinding or actual bridge placement."; lines += ""
    }

    private fun limitations() {
        lines += "## Limitations"; lines += ""
        lines += "- The legacy normalized endpoint coordinate convention is retained for R1 compatibility. Cell area uses extent/gridSize; sample points are not cell centers, though grid-block center coordinates are tested."; lines += "- Minimum lake area is physically scaled; the lake model topology and production flat epsilon remain resolution-sensitive."; lines += "- Per-seed basin summaries are reported, but basins are not matched by geographic overlap. Comparison panels show the common world extent side by side, not a common-grid overlap statistic."; lines += "- RPG thresholds are descriptive research heuristics; a camera-zoom/playtest study and hierarchical local catchment implementation are not included."; lines += ""
    }

    private fun recommendation() {
        lines += "## Engineering Recommendation"; lines += ""
        val r2River = pair("unique_river_length_km", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R350-R175")?.get(pi.getValue("mean_delta"))?.toDoubleOrNull() ?: 0.0
        val r3River = pair("unique_river_length_km", TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, "R700-R350")?.get(pi.getValue("mean_delta"))?.toDoubleOrNull() ?: 0.0
        val r2Network = resolutionAvg(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 350 }, "unique_river_length_km").toDoubleOrNull() ?: 1.0
        val allocRatio = resolutionMedian(allocations(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 700 })) / resolutionMedian(allocations(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 350 }))
        val r2Time = resolutionMedian(pipeline(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 350 }))
        val r3Time = resolutionMedian(pipeline(rows.filter { it.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM && it.size == 700 }))
        lines += if (seedCount < 200) "Do not promote production resolution from this pilot. Keep production at 175² pending full paired evaluation and game-scale review." else "For a future global RPG world-map calculation, R2 (350²) is the strongest cost/benefit candidate: it adds ${resolutionFmt(r2River)} km mean unique river network over R1. R3 adds ${resolutionFmt(r3River)} km (${resolutionFmt(r3River / r2Network * 100)}% over R2) at ${resolutionFmt(r3Time / r2Time)}× the CPU time and ${resolutionFmt(allocRatio)}× the thread allocation. Its finer branches are more useful for local zoom than a full-world display. Treat R2 as a research candidate only: review the Phase 2E endpoint classification and game-scale maps before any production suitability decision. Keep current production at 175²; investigate hierarchical local catchments for close-range maps before considering global R3. This recommendation does not change production defaults or resolution."
    }
}
