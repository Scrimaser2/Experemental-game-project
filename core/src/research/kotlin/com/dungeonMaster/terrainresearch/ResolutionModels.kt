package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import java.io.File
import java.util.HashSet
import kotlin.math.roundToInt

internal const val RESOLUTION_WORLD_METERS = 350_000.0
internal const val RESOLUTION_ELEVATION_RANGE_METERS = 3_500f
internal const val RESOLUTION_REPORT = "resolution-phase-2d-report.md"
internal val RESOLUTION_SIZES = listOf(175, 350, 700)
internal val RESOLUTION_DETAILS = listOf(TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, TerrainDetailMode.SCALE_AWARE_DETAIL)

internal data class ResolutionResult(
    val seed: Long,
    val size: Int,
    val detail: TerrainDetailMode,
    val metrics: Map<String, Double>,
    val timing: Map<String, Long>
)

internal data class ResolutionExperimentPlan(
    val out: File,
    val seedFile: File,
    val seeds: List<Long>,
    val selected: List<Int>,
    val pngEnabled: Boolean,
    val expected: Int
)

internal val RESOLUTION_METRICS = listOf(
    "cell_size_m","cell_area_km2","world_area_km2","land_fraction","mean_height_normalized","land_cells","cascade_links",
    "basin_count","drainage_outlet_count","mean_basin_area_km2","median_basin_area_km2","max_basin_area_km2","largest_basin_fraction_land",
    "depression_count","depression_cells","depression_density_per_1000_km2","depression_area_km2","depression_median_area_km2","depression_max_area_km2","depression_mean_depth_m","depression_max_depth_m","depression_potential_volume_km3","potential_lake_basins","spillway_elevation_mean_m","spillway_elevation_median_m",
    "lake_count","flowing_lakes","endorheic_lakes","lake_area_km2","lake_area_median_km2","lake_volume_km3","lake_volume_median_km3","lake_mean_depth_m","lake_median_mean_depth_m","lake_max_depth_m","lake_surface_elevation_mean_m","lake_shoreline_km",
    "river_edge_count","unique_river_length_km","drainage_density_km_per_1000_km2","river_source_count","confluence_count","river_path_count","river_cell_count","main_river_length_km","mean_river_route_length_km","max_stream_order","directional_anisotropy","sinuosity_5km","sinuosity_10km","sinuosity_20km","unexplained_river_endings",
    "annual_precipitation_m3","annual_runoff_m3","annual_land_evaporation_m3","annual_land_infiltration_m3","land_balance_relative_error","flow_accumulation_mean_m3_year","flow_accumulation_median_m3_year","flow_accumulation_p95_m3_year","flow_accumulation_max_m3_year","land_conservation_error_m3_year","lake_conservation_error_abs_m3_year","cascade_transfer_error_abs_m3_year",
    "catchment_area_max_km2","catchment_area_mean_km2","passable_land_fraction","passable_component_count","largest_passable_component_fraction","land_near_water_fraction_3km","settlement_candidate_cells","river_threshold_m3_year","heap_delta_bytes","allocated_bytes","gc_count","gc_time_ms"
)

internal fun parseResolutionOptions(args: Array<String>): Map<String, String> =
    args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
        .associate { it.substringBefore('=') to it.substringAfter('=') }

internal fun buildResolutionPlan(options: Map<String, String>): ResolutionExperimentPlan {
    val out = File(options["out"] ?: "research/build/artifacts/resolution-phase-2d").canonicalFile
    require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
    out.mkdirs()
    val seedFile = options["seed-file"]?.let(::File)
        ?: File("build/terrain-research/terrain-baseline-v6-final/seeds.csv")
    val baseSeeds = loadBaselineSeeds(seedFile)
    val requestedSeeds = options["seeds"]?.split(',')?.filter(String::isNotBlank)?.map(String::toLong)
    val count = options["count"]?.toInt()
    val seeds = when {
        requestedSeeds != null -> requestedSeeds
        count != null && count < 200 -> pilotResolutionSeeds(baseSeeds, count)
        else -> baseSeeds
    }
    require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size)
    val pngEnabled = options["png"]?.toBooleanStrictOrNull() ?: true
    val selected = if (options["resolutions"] != null) options.getValue("resolutions").split(',').map(String::toInt) else RESOLUTION_SIZES
    require(selected.all { it in RESOLUTION_SIZES })
    val expected = seeds.size * selected.size * RESOLUTION_DETAILS.size
    return ResolutionExperimentPlan(out, seedFile, seeds, selected, pngEnabled, expected)
}

internal fun loadBaselineSeeds(seedFile: File): List<Long> =
    seedFile.takeIf { it.isFile }?.readLines()?.drop(1)?.filter(String::isNotBlank)
        ?.map { it.substringAfter(',').toLong() } ?: (0 until 200).map { it * 7919L + 17L }.dropLast(1) + 24301L

internal fun pilotResolutionSeeds(all: List<Long>, n: Int): List<Long> {
    require(n in 1..all.size)
    if (n == all.size) return all
    val chosen = (0 until n).map { all[(it.toDouble() * (all.size - 1) / (n - 1).coerceAtLeast(1)).roundToInt()] }.toMutableList()
    if (24301L in all && 24301L !in chosen) chosen[chosen.lastIndex] = 24301L
    return chosen.distinct()
}
