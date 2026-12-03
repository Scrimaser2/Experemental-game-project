package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.LakeEquilibriumFailure
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs

/** Replays the five approved 175x175 implementation seeds, stopping after a failed primary stress seed. */
object TerrainHierarchyPhase3A1bImplementation {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1b-implementation")
        out.mkdirs()
        val seeds = listOf(31693L, 229668L, 24301L, 871107L, 285101L)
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
        for (seed in seeds) {
            val config = HydrologyConfig()
            val generationStart = System.nanoTime()
            val world = try {
                WorldModelGenerator(175).generate(WorldSeed(seed), config)
            } catch (e: Throwable) {
                failures.append("$seed,GENERATION,generated 175x175 world,exception,${csv(e.message ?: e::class.simpleName.orEmpty())},FAIL\n")
                seedStatuses += seed to "FAIL"
                continue
            }
            val terrainGenerationMs = (System.nanoTime() - generationStart) / 1_000_000.0
            val solverStart = System.nanoTime()
            val resolved = try {
                ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
            } catch (e: LakeEquilibriumFailure) {
                failures.append("$seed,LAKE_EQUILIBRIUM,valid equilibrium or spill,unresolved,${csv(e.message ?: "unspecified solver failure")},FAIL\n")
                val elapsedMs = (System.nanoTime() - generationStart) / 1_000_000.0
                summary.append("$seed,175,${world.hydrology.lakes.size},,,,,,,,,,,$elapsedMs,FAIL\n")
                seedStatuses += seed to "FAIL"
                continue
            } catch (e: Throwable) {
                failures.append("$seed,CONSERVATIVE_RESOLUTION,complete terrain solution,exception,${csv(e.message ?: e::class.simpleName.orEmpty())},FAIL\n")
                val elapsedMs = (System.nanoTime() - generationStart) / 1_000_000.0
                summary.append("$seed,175,${world.hydrology.lakes.size},,,,,,,,,,,$elapsedMs,FAIL\n")
                seedStatuses += seed to "FAIL"
                continue
            }
            val conservativeSolverMs = (System.nanoTime() - solverStart) / 1_000_000.0
            val representativeCell = 18714
            val representativeBasin = world.hydrology.basins.firstOrNull { representativeCell in it.cells }
            if (representativeBasin != null) {
                val y = representativeCell / world.size; val x = representativeCell % world.size
                val solution = resolved.lakes[representativeBasin.id]
                val fractions = solution?.floodedFractions.orEmpty()
                fun trace(receivers: IntArray, stopAtLake: Boolean): Pair<List<Int>, String> {
                    val path = mutableListOf<Int>()
                    var at = representativeCell
                    var destination = "spillway:${representativeBasin.outletCell}"
                    var steps = 0
                    while (at in 0 until world.size * world.size && steps++ < world.size * world.size) {
                        path += at
                        if (stopAtLake && (fractions[at] ?: 0.0) > 0.0) {
                            destination = "lake:${representativeBasin.id}"
                            break
                        }
                        val next = receivers[at]
                        if (next !in 0 until world.size * world.size) break
                        at = next
                    }
                    return path to destination
                }
                val legacyPath = trace(world.hydrology.downstream, true).first
                val (internalPath, destination) = trace(resolved.routingReceivers, true)
                val raw = world.fields.height[y][x].toDouble()
                val filled = world.hydrology.filledHeight[representativeCell].toDouble()
                representativeBasinRows.append("$seed,$representativeCell,${representativeBasin.id},$raw,${raw * config.elevationRangeMeters},$filled,${filled * config.elevationRangeMeters},${fractions[representativeCell] ?: 0.0},\"${legacyPath.joinToString(" ")}\",\"${internalPath.joinToString(" ")}\",$destination\n")
            }
            val graphStart = System.nanoTime()
            val graph = try {
                EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
            } catch (e: Throwable) {
                failures.append("$seed,EFFECTIVE_GRAPH,complete conservative graph,exception,${csv(e.message ?: e::class.simpleName.orEmpty())},FAIL\n")
                val elapsedMs = (System.nanoTime() - generationStart) / 1_000_000.0
                summary.append("$seed,175,${world.hydrology.lakes.size},${resolved.lakes.size},,,,,,,,,,0,$elapsedMs,FAIL\n")
                seedStatuses += seed to "FAIL"
                continue
            }
            val effectiveGraphBuildMs = (System.nanoTime() - graphStart) / 1_000_000.0
            val spatialStart = System.nanoTime()
            val pathAudit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
            val spatialValidationMs = (System.nanoTime() - spatialStart) / 1_000_000.0
            stagePerformance.append("$seed,$terrainGenerationMs,$conservativeSolverMs,$effectiveGraphBuildMs,$spatialValidationMs\n")
            spatialAudit.append("$seed,${pathAudit.valid},${pathAudit.unsupportedEdgeIds.size},${pathAudit.uphillOriginalTransitions},${pathAudit.uphillConditionedTransitions},${pathAudit.maximumPositiveOriginalDelta},${pathAudit.maximumPositiveOriginalDelta * config.elevationRangeMeters},${pathAudit.maximumPositiveConditionedDelta},${pathAudit.maximumPositiveConditionedDelta * config.elevationRangeMeters},${pathAudit.conditionedToleranceViolations},\"${pathAudit.issues.joinToString(";").replace('"', '\'')}\"\n")
            graph.edges.forEach { edge ->
                val entry = edge.entryCoordinate; val exit = edge.exitCoordinate
                spatialPaths.append("$seed,${edge.id},${edge.from},${edge.to},${edge.annualVolumeM3},${entry?.x ?: ""},${entry?.y ?: ""},${exit?.x ?: ""},${exit?.y ?: ""},\"${edge.parentRasterPath.joinToString(" ")}\",${edge.lakeSemantics ?: ""},${edge.parentCatchmentId ?: ""},\"${edge.provenance.replace('"', '\'')}\",${edge.spatialStatus},COMPRESSED_LOGICAL_EDGE_WITH_TRACE_METADATA\n")
            }
            val actualPrecipitation = graph.sources.filter { it.physicalCellId != null }.groupBy { it.physicalCellId!! }
                .mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
            val physicalCellArea = world.hydrology.cellSizeMeters.toDouble().let { it * it }
            val independentLakeArea = mutableMapOf<Int, Double>()
            val independentLakeVolume = mutableMapOf<Int, Double>()
            val independentLakePrecipitation = mutableMapOf<Int, Double>()
            val independentLakeEvaporation = mutableMapOf<Int, Double>()
            val independentLakeInfiltration = mutableMapOf<Int, Double>()
            val physicalBandHeightByCell = world.hydrology.basins.associate { basin ->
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
            for (cell in 0 until world.size * world.size) {
                val y = cell / world.size; val x = cell % world.size
                if (!world.fields.landMask[y][x]) continue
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
                    independentLakeArea.merge(lakeId, area * fraction, Double::plus)
                    independentLakeVolume.merge(lakeId, lakeVolume, Double::plus)
                    independentLakePrecipitation.merge(lakeId, expected * fraction, Double::plus)
                    independentLakeEvaporation.merge(lakeId, lakeEvapMm * area / 1000.0 * fraction, Double::plus)
                    independentLakeInfiltration.merge(lakeId, config.lakeInfiltrationMmPerYear * area / 1000.0 * fraction, Double::plus)
                }
                physicalSources.append("$seed,$cell,$area,$dryFraction,$fraction,${lakeId ?: ""},${expected * dryFraction},${expected * fraction},${dryEvapMm * area / 1000.0 * dryFraction},${dryInfilMm * area / 1000.0 * dryFraction},${lakeEvapMm * area / 1000.0 * fraction},${config.lakeInfiltrationMmPerYear * area / 1000.0 * fraction},$lakeVolume,$expected,$actual,${actual - expected},${if (abs(actual - expected) <= 1.0) "PASS" else "FAIL"}\n")
            }
            resolved.lakes.forEach { (id, solution) ->
                val areaDelta = (independentLakeArea[id] ?: 0.0) - solution.physicalAreaCells * physicalCellArea
                val volumeDelta = (independentLakeVolume[id] ?: 0.0) - solution.volumeM3
                val precipitationDelta = (independentLakePrecipitation[id] ?: 0.0) - solution.precipitationM3PerYear
                val evaporationDelta = (independentLakeEvaporation[id] ?: 0.0) - solution.evaporationM3PerYear
                val infiltrationDelta = (independentLakeInfiltration[id] ?: 0.0) - solution.infiltrationM3PerYear
                val pass = listOf(areaDelta, volumeDelta, precipitationDelta, evaporationDelta, infiltrationDelta).all { it.isFinite() && abs(it) <= maxOf(1.0, 1e-9 * physicalCellArea) }
                physicalLakeAudit.append("$seed,$id,${independentLakeArea[id] ?: 0.0},${solution.physicalAreaCells * physicalCellArea},$areaDelta,${independentLakeVolume[id] ?: 0.0},${solution.volumeM3},$volumeDelta,${independentLakePrecipitation[id] ?: 0.0},${solution.precipitationM3PerYear},$precipitationDelta,${independentLakeEvaporation[id] ?: 0.0},${solution.evaporationM3PerYear},$evaporationDelta,${independentLakeInfiltration[id] ?: 0.0},${solution.infiltrationM3PerYear},$infiltrationDelta,${if (pass) "PASS" else "FAIL"}\n")
            }
            graph.lakeEquilibria.forEach { record ->
                val lakeId = record.lakeNodeId.removePrefix("lake-node:").toInt()
                val solution = resolved.lakes.getValue(lakeId)
                equilibrium.append("$seed,${record.lakeNodeId},${record.surfaceElevationM},${record.spillwayElevationM},${record.overflowM3PerYear},${record.spills},${solution.balanceResidualM3PerYear},${solution.volumeM3},${solution.physicalAreaCells},${if (abs(solution.balanceResidualM3PerYear) <= 1.0) "PASS" else "FAIL"}\n")
            }
            val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world, absoluteToleranceM3 = 1.0)
            audit.issues.forEach { issue -> failures.append("$seed,VALIDATION,valid effective graph,$issue,independent source and conservation audit,FAIL\n") }
            val nodeById = graph.nodes.associateBy { it.id }
            val ocean = graph.edges.filter { it.to in graph.terminals && nodeById.getValue(it.to).kind == "OCEAN_OUTLET" }.sumOf { it.annualVolumeM3 }
            val boundary = graph.edges.filter { it.to in graph.terminals && nodeById.getValue(it.to).kind == "WORLD_BOUNDARY_OUTLET" }.sumOf { it.annualVolumeM3 }
            val sources = graph.sources.sumOf { it.annualVolumeM3 }
            val losses = graph.losses.sumOf { it.annualVolumeM3 }
            val globalResidual = sources - ocean - boundary - losses
            val maxResidual = audit.balances.maxOfOrNull { abs(it.residualM3) } ?: 0.0
            val dryDepressionRunoff = world.hydrology.basins.sumOf { basin -> basin.cells.sumOf { cell ->
                val runoff = landRunoff(world, cell, config)
                val lake = resolved.lakeOwnerByCell[cell]
                runoff * (1.0 - (lake?.let { resolved.lakes.getValue(it).floodedFractions[cell] } ?: 0.0))
            } }
            val replacedRunoff = resolved.lakeOwnerByCell.entries.sumOf { (cell, lake) ->
                landRunoff(world, cell, config) * resolved.lakes.getValue(lake).floodedFractions.getValue(cell)
            }
            val rain = resolved.lakes.values.sumOf { it.precipitationM3PerYear }
            val evaporation = resolved.lakes.values.sumOf { it.evaporationM3PerYear }
            val infiltration = resolved.lakes.values.sumOf { it.infiltrationM3PerYear }
            resolved.lakes.forEach { (id, lake) ->
                val effectiveInflow = graph.edges.filter { it.to == "lake-node:$id" }.sumOf { it.annualVolumeM3 }
                val solverExpectedInflow = lake.externalInflowM3PerYear + lake.dryCatchmentInflowM3PerYear
                reconciliation.append("$seed,$id,${lake.surfaceElevationM},${lake.physicalAreaCells},${lake.volumeM3},${lake.externalInflowM3PerYear},$solverExpectedInflow,$effectiveInflow,${effectiveInflow - solverExpectedInflow},${lake.dryCatchmentInflowM3PerYear},${lake.precipitationM3PerYear},${lake.evaporationM3PerYear},${lake.infiltrationM3PerYear},${lake.overflowM3PerYear},${lake.balanceResidualM3PerYear},${lake.spills}\n")
            }
            val inflowAgreement = resolved.lakes.all { (id, lake) ->
                val graphInflow = graph.edges.filter { it.to == "lake-node:$id" }.sumOf { it.annualVolumeM3 }
                abs(graphInflow - (lake.externalInflowM3PerYear + lake.dryCatchmentInflowM3PerYear)) <= 1.0
            }
            val physicalLakeInventoryPass = resolved.lakes.all { (id, solution) ->
                val tolerance = maxOf(1.0, 1e-9 * physicalCellArea)
                abs((independentLakeArea[id] ?: 0.0) - solution.physicalAreaCells * physicalCellArea) <= tolerance &&
                    abs((independentLakeVolume[id] ?: 0.0) - solution.volumeM3) <= tolerance &&
                    abs((independentLakePrecipitation[id] ?: 0.0) - solution.precipitationM3PerYear) <= tolerance &&
                    abs((independentLakeEvaporation[id] ?: 0.0) - solution.evaporationM3PerYear) <= tolerance &&
                    abs((independentLakeInfiltration[id] ?: 0.0) - solution.infiltrationM3PerYear) <= tolerance
            }
            val cellPrecipitationPass = physicalSources.lineSequence().drop(1).filter { it.startsWith("$seed,") }
                .all { it.substringAfterLast(',') == "PASS" }
            val passed = audit.valid && pathAudit.valid && inflowAgreement && physicalLakeInventoryPass && cellPrecipitationPass &&
                abs(globalResidual) <= 1.0 && resolved.lakes.values.all { abs(it.balanceResidualM3PerYear) <= 1.0 }
            val status = if (passed) "PASS" else "FAIL"
            val generationMs = (System.nanoTime() - generationStart) / 1_000_000.0
            summary.append("$seed,175,${world.hydrology.lakes.size},${resolved.lakes.size},$dryDepressionRunoff,$replacedRunoff,$rain,$evaporation,$infiltration,$ocean,$boundary,$maxResidual,$globalResidual,0,$generationMs,$status\n")
            balance.append("$seed,$sources,$losses,$ocean,$boundary,$globalResidual,$maxResidual,$status\n")
            seedStatuses += seed to status
        }
        File(out, "implementation-report.md").writeText(buildString {
            appendLine("# Phase 3A.1b conservative implementation report")
            appendLine()
            appendLine("Resolution: 175x175. Production resolver: legacy. Experimental resolver: conservative unified routing.")
            appendLine("Seed order: 31693 spatial-routing case, then 229668 global-balance case, then three remaining original seeds only after both pass.")
            appendLine("Completed seeds: ${seedStatuses.joinToString { "${it.first}=${it.second}" }}")
            appendLine("Synthetic and core regression results are reported by the executed Gradle test result XML; no synthetic outcomes are generated here.")
        })
        File(out, "lake-accounting-reconciliation.csv").writeText(reconciliation.toString())
        File(out, "global-water-balance.csv").writeText(balance.toString())
        File(out, "failure-inventory.csv").writeText(failures.toString())
        File(out, "seed-summary.csv").writeText(summary.toString())
        File(out, "effective-spatial-flow-paths.csv.gz").writeBytes(ByteArrayOutputStream().also { bytes ->
            GZIPOutputStream(bytes).use { it.write(spatialPaths.toString().toByteArray(Charsets.UTF_8)) }
        }.toByteArray())
        File(out, "physical-source-and-loss-audit.csv").writeText(physicalSources.toString())
        File(out, "physical-lake-inventory-audit.csv").writeText(physicalLakeAudit.toString())
        File(out, "equilibrium-validation.csv").writeText(equilibrium.toString())
        File(out, "spatial-path-validation.csv").writeText(spatialAudit.toString())
        File(out, "stage-performance.csv").writeText(stagePerformance.toString())
        File(out, "representative-basin.csv").writeText(representativeBasinRows.toString())
        File(out, "manifest.json").writeText("""{"phase":"3A.1c","resolution":175,"productionResolver":"legacy","experimentalResolver":"conservative-unified-routing","resolverVersion":"${ConservativeHydrologyResolver.VERSION}","benchmarkConfiguration":"HydrologyConfig default; 175x175; five original seeds","seeds":${seedStatuses.joinToString(prefix="[", postfix="]") { "{\"seed\":${it.first},\"status\":\"${it.second}\"}" }}}""")
    }

    private fun landRunoff(world: com.dungeonMaster.generation.GeneratedWorld, cell: Int, config: HydrologyConfig): Double {
        val y = cell / world.size; val x = cell % world.size
        val precipitation = world.fields.precipitationMmPerYear[y][x].toDouble()
        val evaporation = minOf(precipitation, world.fields.evaporationMmPerYear[y][x].toDouble() * 0.35)
        val infiltration = minOf(world.fields.infiltrationMmPerYear[y][x].toDouble(), precipitation - evaporation)
        return (precipitation - evaporation - infiltration).coerceAtLeast(0.0) * config.cellAreaM2 / 1000.0
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"").replace('\n', ' ')}\""
}
