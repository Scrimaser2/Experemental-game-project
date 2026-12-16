package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import java.io.File

/** Writes the Phase 2D CSV artifacts with the original headers and row order. */
internal object ResolutionArtifacts {
    fun writeAll(out: File, rows: List<ResolutionResult>, failures: List<String>, expected: Int, includeStatistics: Boolean = false) {
        writeConfigurations(out, rows)
        writeResolutionMetrics(out, rows)
        writeTerrainMetrics(out, rows)
        writeRiverMetrics(out, rows)
        writeBasinMetrics(out, rows)
        writeDepressionMetrics(out, rows)
        writeLakeMetrics(out, rows)
        writeHydrologyValidation(out, rows)
        writeProductionCompatibility(out, rows)
        writeSuitability(out, rows)
        writePerformance(out, rows)
        writeFailures(out, failures)
        writePaired(out, rows, includeStatistics)
        writeInteractions(out, rows, includeStatistics)
    }

    private fun writeCsv(out: File, name: String, header: String, content: List<String>) {
        File(out, name).writeText(header + "\n" + content.joinToString("\n") + if (content.isEmpty()) "" else "\n")
    }

    private fun metricHeader(): String = RESOLUTION_METRICS.joinToString(",")

    private fun resultLine(r: ResolutionResult): String =
        "1,${r.seed},${r.size},${r.detail}," + metricHeader().split(',').joinToString(",") { resolutionFmt(r.metrics[it]) }

    private fun selectedMetricsLine(r: ResolutionResult, keys: List<String>): String =
        "1,${r.seed},${r.size},${r.detail}," + keys.joinToString(",") { resolutionFmt(r.metrics[it]) }

    private fun writeConfigurations(out: File, rows: List<ResolutionResult>) {
        val lines = rows.map {
            "1,${it.seed},${it.size},${resolutionFmt(it.metrics["cell_size_m"])},${it.detail},VALUE_PRODUCTION,D8,18000000,${ResolutionResearchMath.minimumLakeAreaCells(3,2000.0,it.metrics.getValue("cell_size_m"))},${resolutionFmt(it.metrics["world_area_km2"])}"
        }
        writeCsv(out, "configurations.csv", "schema_version,seed,resolution,cell_size_m,detail_mode,noise,routing,river_threshold_m3_year,minimum_lake_area_cells,world_area_km2", lines)
    }

    private fun writeResolutionMetrics(out: File, rows: List<ResolutionResult>) {
        writeCsv(out, "resolution-metrics.csv", "schema_version,seed,resolution,detail_mode," + metricHeader(), rows.map { resultLine(it) })
    }

    private fun writeTerrainMetrics(out: File, rows: List<ResolutionResult>) {
        val lines = rows.map { "1,${it.seed},${it.size},${it.detail},${resolutionFmt(it.metrics["land_fraction"])},${resolutionFmt(it.metrics["mean_height_normalized"])}" }
        writeCsv(out, "terrain-metrics.csv", "schema_version,seed,resolution,detail_mode,land_fraction,mean_height_normalized", lines)
    }

    private fun writeRiverMetrics(out: File, rows: List<ResolutionResult>) {
        val keys = listOf("river_edge_count","unique_river_length_km","drainage_density_km_per_1000_km2","river_source_count","confluence_count","main_river_length_km","max_stream_order","directional_anisotropy","sinuosity_5km","sinuosity_10km","sinuosity_20km","unexplained_river_endings")
        writeCsv(out, "river-network-metrics.csv", "schema_version,seed,resolution,detail_mode," + keys.joinToString(","), rows.map { selectedMetricsLine(it, keys) })
    }

    private fun writeBasinMetrics(out: File, rows: List<ResolutionResult>) {
        val keys = listOf("basin_count","drainage_outlet_count","mean_basin_area_km2","median_basin_area_km2","max_basin_area_km2","catchment_area_mean_km2","catchment_area_max_km2","largest_basin_fraction_land")
        writeCsv(out, "basin-metrics.csv", "schema_version,seed,resolution,detail_mode,potential_basin_count,drainage_outlet_count,mean_basin_area_km2,median_basin_area_km2,max_basin_area_km2,mean_catchment_area_km2,max_catchment_area_km2,largest_basin_fraction_land", rows.map { selectedMetricsLine(it, keys) })
    }

    private fun writeDepressionMetrics(out: File, rows: List<ResolutionResult>) {
        val keys = listOf("depression_count","depression_cells","depression_density_per_1000_km2","depression_area_km2","depression_median_area_km2","depression_max_area_km2","depression_mean_depth_m","depression_max_depth_m","depression_potential_volume_km3","potential_lake_basins","spillway_elevation_mean_m","spillway_elevation_median_m")
        writeCsv(out, "depression-metrics.csv", "schema_version,seed,resolution,detail_mode,depression_count,depression_cells,depression_density_per_1000_km2,depression_area_km2,depression_median_area_km2,depression_max_area_km2,depression_mean_depth_m,depression_max_depth_m,depression_potential_volume_km3,potential_lake_basins,spillway_elevation_mean_m,spillway_elevation_median_m", rows.map { selectedMetricsLine(it, keys) })
    }

    private fun writeLakeMetrics(out: File, rows: List<ResolutionResult>) {
        val keys = listOf("lake_count","flowing_lakes","endorheic_lakes","lake_area_km2","lake_area_median_km2","lake_volume_km3","lake_volume_median_km3","lake_mean_depth_m","lake_median_mean_depth_m","lake_max_depth_m","lake_surface_elevation_mean_m","lake_shoreline_km")
        writeCsv(out, "lake-metrics.csv", "schema_version,seed,resolution,detail_mode,lake_count,flowing_lakes,endorheic_lakes,lake_area_km2,lake_area_median_km2,lake_volume_km3,lake_volume_median_km3,lake_mean_depth_m,lake_median_mean_depth_m,lake_max_depth_m,lake_surface_elevation_mean_m,lake_shoreline_km", rows.map { selectedMetricsLine(it, keys) })
    }

    private fun writeHydrologyValidation(out: File, rows: List<ResolutionResult>) {
        val keys = listOf("annual_precipitation_m3","annual_runoff_m3","annual_land_evaporation_m3","annual_land_infiltration_m3","land_balance_relative_error","land_conservation_error_m3_year","lake_conservation_error_abs_m3_year","cascade_transfer_error_abs_m3_year","river_threshold_m3_year")
        writeCsv(out, "hydrology-validation.csv", "schema_version,seed,resolution,detail_mode,annual_precipitation_m3,annual_runoff_m3,annual_land_evaporation_m3,annual_land_infiltration_m3,land_balance_relative_error,land_conservation_error_m3_year,lake_conservation_error_abs_m3_year,cascade_transfer_error_abs_m3_year,river_threshold_m3_year", rows.map { selectedMetricsLine(it, keys) })
    }

    private fun writeProductionCompatibility(out: File, rows: List<ResolutionResult>) {
        writeCsv(out, "production-compatibility.csv", "schema_version,seed,baseline_land_cells,current_land_cells,baseline_basin_count,current_basin_count,baseline_lake_count,current_lake_count,baseline_flowing_lakes,current_flowing_lakes,baseline_endorheic_lakes,current_endorheic_lakes,baseline_cascade_links,current_cascade_links,baseline_land_balance_error,current_land_balance_error,baseline_river_paths,current_river_paths,baseline_river_cells,current_river_cells,exact_structural_match", ResolutionStatistics.productionCompatibility(rows))
    }

    private fun writeSuitability(out: File, rows: List<ResolutionResult>) {
        val keys = listOf("passable_land_fraction","passable_component_count","largest_passable_component_fraction","land_near_water_fraction_3km","settlement_candidate_cells")
        writeCsv(out, "rpg-suitability.csv", "schema_version,seed,resolution,detail_mode,passable_land_fraction,passable_component_count,largest_passable_component_fraction,land_near_water_fraction_3km,settlement_candidate_cells", rows.map { selectedMetricsLine(it, keys) })
    }

    private fun writePerformance(out: File, rows: List<ResolutionResult>) {
        val lines = rows.flatMap { r ->
            r.timing.map { (stage, nanos) ->
                "1,${r.seed},${r.size},${r.detail},$stage,$nanos,${resolutionFmt(nanos / 1e6)},${resolutionFmt(nanos / (r.size.toDouble() * r.size))},${resolutionFmt(r.metrics["heap_delta_bytes"])},${resolutionFmt(r.metrics["allocated_bytes"])},${resolutionFmt(r.metrics["gc_count"])},${resolutionFmt(r.metrics["gc_time_ms"])}"
            }
        }
        writeCsv(out, "performance.csv", "schema_version,seed,resolution,detail_mode,stage,nanos,millis,time_per_cell_ns,heap_delta_bytes,allocated_bytes,gc_count,gc_time_ms", lines)
    }

    private fun writeFailures(out: File, failures: List<String>) {
        writeCsv(out, "failures.csv", "seed,resolution,detail_mode,error", failures)
    }

    private fun writePaired(out: File, rows: List<ResolutionResult>, includeStatistics: Boolean) {
        writeCsv(out, "paired-comparisons.csv", "schema_version,detail_mode,metric,comparison,pairs,mean_delta,median_delta,bootstrap_95_ci_low,bootstrap_95_ci_high,relative_effect,paired_correlation", if (includeStatistics) ResolutionStatistics.paired(rows) else emptyList())
    }

    private fun writeInteractions(out: File, rows: List<ResolutionResult>, includeStatistics: Boolean) {
        writeCsv(out, "resolution-interactions.csv", "schema_version,metric,mode,mean_delta_r350_r175,mean_delta_r700_r350,interaction", if (includeStatistics) ResolutionStatistics.interactions(rows) else emptyList())
    }
}

/** Reserved for expected-row validation in the experiment writer. */
internal val RESOLUTION_DEFAULT_DETAIL: TerrainDetailMode = TerrainDetailMode.FIXED_TERRAIN_SPECTRUM
