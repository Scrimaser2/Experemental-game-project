package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs

internal class Phase3A1bOutputs {
    val summary = StringBuilder("seed,resolution,legacy_lakes,corrected_lakes,dry_depression_runoff_m3_year,replaced_flooded_runoff_m3_year,lake_precipitation_m3_year,lake_evaporation_m3_year,lake_infiltration_m3_year,effective_ocean_discharge_m3_year,world_boundary_discharge_m3_year,max_node_residual_m3_year,global_residual_m3_year,unresolved_equilibria,generation_time_ms,audit_status\n")
    val reconciliation = StringBuilder("seed,lake_id,spill_m,area_cells,volume_m3,external_inflow_m3_year,solver_expected_graph_inflow_m3_year,effective_graph_inflow_m3_year,inflow_delta_m3_year,dry_catchment_inflow_m3_year,lake_precipitation_m3_year,evaporation_m3_year,infiltration_m3_year,overflow_m3_year,residual_m3_year,spills\n")
    val balance = StringBuilder("seed,physical_sources_m3_year,losses_m3_year,ocean_discharge_m3_year,world_boundary_discharge_m3_year,global_residual_m3_year,maximum_node_residual_m3_year,status\n")
    val failures = StringBuilder("seed,category,expected,actual,root_cause,status\n")
    val spatialPaths = StringBuilder("seed,edge_id,from,to,annual_volume_m3_year,entry_x,entry_y,exit_x,exit_y,parent_raster_path,lake_semantics,parent_catchment_id,provenance,spatial_status,representation\n")
    val physicalSources = StringBuilder("seed,cell,physical_area_m2,dry_fraction,flooded_fraction,lake_id,dry_precipitation_m3_year,lake_precipitation_m3_year,dry_evaporation_m3_year,dry_infiltration_m3_year,lake_evaporation_m3_year,lake_infiltration_m3_year,lake_volume_m3,expected_precipitation_m3_year,represented_precipitation_m3_year,precipitation_residual_m3_year,status\n")
    val physicalLakeAudit = StringBuilder("seed,lake_id,independent_area_m2,solver_area_m2,area_delta_m2,independent_volume_m3,solver_volume_m3,volume_delta_m3,independent_precipitation_m3_year,solver_precipitation_m3_year,precipitation_delta_m3_year,independent_evaporation_m3_year,solver_evaporation_m3_year,evaporation_delta_m3_year,independent_infiltration_m3_year,solver_infiltration_m3_year,infiltration_delta_m3_year,status\n")
    val equilibrium = StringBuilder("seed,lake_node,surface_elevation_m,spillway_elevation_m,overflow_m3_year,spills,balance_residual_m3_year,volume_m3,physical_area_cells,status\n")
    val spatialAudit = StringBuilder("seed,valid,unsupported_paths,uphill_original_transitions,uphill_conditioned_transitions,max_positive_original_delta_normalized,max_positive_original_delta_m,max_positive_conditioned_delta_normalized,max_positive_conditioned_delta_m,conditioned_tolerance_violations,issues\n")
    val stagePerformance = StringBuilder("seed,terrain_generation_ms,conservative_solver_ms,effective_graph_build_ms,spatial_validation_ms\n")
    val representativeBasinRows = StringBuilder("seed,cell,basin_id,original_elevation_normalized,original_elevation_m,filled_elevation_normalized,filled_elevation_m,flooded_fraction,legacy_d8_path,authoritative_internal_path,physical_destination\n")
    val seedStatuses = mutableListOf<Pair<Long, String>>()
}

internal class IndependentLakeAudit(
    val area: MutableMap<Int, Double>,
    val volume: MutableMap<Int, Double>,
    val precipitation: MutableMap<Int, Double>,
    val evaporation: MutableMap<Int, Double>,
    val infiltration: MutableMap<Int, Double>
)

internal fun csvQuoted(value: String): String = "\"${value.replace("\"", "\"\"").replace('\n', ' ')}\""

internal fun landRunoff(world: GeneratedWorld, cell: Int, config: HydrologyConfig): Double {
    val y = cell / world.size
    val x = cell % world.size
    val precipitation = world.fields.precipitationMmPerYear[y][x].toDouble()
    val evaporation = minOf(precipitation, world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
    val infiltration = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), precipitation - evaporation)
    return (precipitation - evaporation - infiltration).coerceAtLeast(0.0) * config.cellAreaM2 / 1000.0
}

/** Independent per-cell precipitation accounting; returns the per-lake maps reused by the lake audit. */
internal fun appendPhysicalSources(
    world: GeneratedWorld,
    resolved: ConservativeHydrologyResultV1,
    config: HydrologyConfig,
    graph: EffectiveHydrologyGraphV1,
    output: StringBuilder,
    seed: Long
): IndependentLakeAudit {
    val actualPrecipitation = graph.sources.filter { it.physicalCellId != null }.groupBy { it.physicalCellId!! }
        .mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
    val physicalCellArea = world.hydrology.cellSizeMeters.toDouble().let { it * it }
    val audit = IndependentLakeAudit(mutableMapOf(), mutableMapOf(), mutableMapOf(), mutableMapOf(), mutableMapOf())
    val physicalBandHeightByCell = physicalBandHeights(world, config)
    for (cell in 0 until world.size * world.size) {
        if (!world.fields.landMask[cell / world.size][cell % world.size]) continue
        appendPhysicalSourceCell(PhysicalSourceCellInput(world, resolved, config, actualPrecipitation, physicalBandHeightByCell, audit, output, seed), cell)
    }
    return audit
}

private class PhysicalSourceCellInput(
    val world: GeneratedWorld,
    val resolved: ConservativeHydrologyResultV1,
    val config: HydrologyConfig,
    val actualPrecipitation: Map<Int, Double>,
    val physicalBandHeightByCell: Map<Int, Map<Int, Double>>,
    val audit: IndependentLakeAudit,
    val output: StringBuilder,
    val seed: Long
)

private fun appendPhysicalSourceCell(input: PhysicalSourceCellInput, cell: Int) {
    val world = input.world
    val resolved = input.resolved
    val config = input.config
    val actualPrecipitation = input.actualPrecipitation
    val physicalBandHeightByCell = input.physicalBandHeightByCell
    val audit = input.audit
    val output = input.output
    val seed = input.seed
    val y = cell / world.size
    val x = cell % world.size
    val area = world.hydrology.cellSizeMeters.toDouble().let { it * it }
    val precipitationMm = world.fields.precipitationMmPerYear[y][x].toDouble()
    val expected = precipitationMm * area / 1000.0
    val actual = actualPrecipitation[cell] ?: 0.0
    val lakeId = resolved.lakeOwnerByCell[cell]
    val fraction = lakeId?.let { resolved.lakes.getValue(it).floodedFractions[cell] ?: 0.0 } ?: 0.0
    val dryFraction = 1.0 - fraction
    val dryEvapMm = minOf(precipitationMm, world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
    val dryInfilMm = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), precipitationMm - dryEvapMm)
    val lakeEvapMm = world.fields.evaporationMmPerYear[y][x].toDouble()
    val solution = lakeId?.let(resolved.lakes::getValue)
    val lakeElevation = world.fields.height[y][x].toDouble() * config.elevationRangeMeters
    val bandHeight = lakeId?.let { physicalBandHeightByCell[it]?.get(cell) }
    val depth = solution?.let { (it.surfaceElevationM - lakeElevation).coerceAtLeast(0.0) } ?: 0.0
    val lakeVolume = if (bandHeight == null) 0.0 else area *
        (if (depth <= bandHeight) depth * depth / (2.0 * bandHeight) else depth - bandHeight * 0.5)
    if (lakeId != null) {
        audit.area.merge(lakeId, area * fraction, Double::plus)
        audit.volume.merge(lakeId, lakeVolume, Double::plus)
        audit.precipitation.merge(lakeId, expected * fraction, Double::plus)
        audit.evaporation.merge(lakeId, lakeEvapMm * area / 1000.0 * fraction, Double::plus)
        audit.infiltration.merge(lakeId, config.lakeInfiltrationMmPerYear * area / 1000.0 * fraction, Double::plus)
    }
    output.append("$seed,$cell,$area,$dryFraction,$fraction,${lakeId ?: ""},${expected * dryFraction},${expected * fraction},${dryEvapMm * area / 1000.0 * dryFraction},${dryInfilMm * area / 1000.0 * dryFraction},${lakeEvapMm * area / 1000.0 * fraction},${config.lakeInfiltrationMmPerYear * area / 1000.0 * fraction},$lakeVolume,$expected,$actual,${actual - expected},${if (abs(actual - expected) <= 1.0) "PASS" else "FAIL"}\n")
}

private fun physicalBandHeights(world: GeneratedWorld, config: HydrologyConfig): Map<Int, Map<Int, Double>> =
    world.hydrology.basins.associate { basin ->
        val spill = basin.spillElevationMeters.toDouble()
        val elevations = basin.cells.map { cell -> world.fields.height[cell / world.size][cell % world.size].toDouble() * config.elevationRangeMeters }
            .filter { it < spill }.distinct().sorted()
        basin.id to basin.cells.associateWith { cell ->
            val elevation = world.fields.height[cell / world.size][cell % world.size].toDouble() * config.elevationRangeMeters
            val index = elevations.binarySearch(elevation)
            val next = elevations.getOrNull((index + 1).coerceAtLeast(0)) ?: spill
            (next - elevation).coerceAtLeast(1e-6)
        }
    }

/** Appends the solver-vs-independent lake inventory rows and returns whether every lake agrees. */
internal fun appendPhysicalLakeAudit(
    resolved: ConservativeHydrologyResultV1,
    audit: IndependentLakeAudit,
    physicalCellArea: Double,
    output: StringBuilder,
    seed: Long
): Boolean {
    var allPass = true
    resolved.lakes.forEach { (id, solution) ->
        val areaDelta = (audit.area[id] ?: 0.0) - solution.physicalAreaCells * physicalCellArea
        val volumeDelta = (audit.volume[id] ?: 0.0) - solution.volumeM3
        val precipitationDelta = (audit.precipitation[id] ?: 0.0) - solution.precipitationM3PerYear
        val evaporationDelta = (audit.evaporation[id] ?: 0.0) - solution.evaporationM3PerYear
        val infiltrationDelta = (audit.infiltration[id] ?: 0.0) - solution.infiltrationM3PerYear
        val pass = listOf(areaDelta, volumeDelta, precipitationDelta, evaporationDelta, infiltrationDelta).all { it.isFinite() && abs(it) <= maxOf(1.0, 1e-9 * physicalCellArea) }
        if (!pass) allPass = false
        output.append("$seed,$id,${audit.area[id] ?: 0.0},${solution.physicalAreaCells * physicalCellArea},$areaDelta,${audit.volume[id] ?: 0.0},${solution.volumeM3},$volumeDelta,${audit.precipitation[id] ?: 0.0},${solution.precipitationM3PerYear},$precipitationDelta,${audit.evaporation[id] ?: 0.0},${solution.evaporationM3PerYear},$evaporationDelta,${audit.infiltration[id] ?: 0.0},${solution.infiltrationM3PerYear},$infiltrationDelta,${if (pass) "PASS" else "FAIL"}\n")
    }
    return allPass
}
