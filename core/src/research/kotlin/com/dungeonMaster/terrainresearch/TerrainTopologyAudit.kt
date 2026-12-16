package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
object TerrainTopologyAudit {
    private const val INVENTORY_HEADER = "seed,resolution,detail_mode,path_id,path_length,endpoint_index,x,y,elevation_m,filled_elevation_m,accumulation_m3_year,endpoint_river,downstream_index,downstream_x,downstream_y,downstream_land,downstream_river,downstream_lake_id,lake_endorheic,lake_overflow_m3_year,lake_outlet_cell,endpoint_class,termination_reason,trace_length,trace_last_index,trace_cycle,invalid_reference,d8_distance_to_terminal_m,lake_transit_links"
    private const val TRACE_HEADER = "seed,resolution,detail_mode,path_id,trace_branch,step,index,x,y,elevation_m,filled_elevation_m,accumulation_m3_year,downstream_index,downstream_x,downstream_y,downstream_weight,land,river,lake_id,depression_id,basin_id,spillway_cell"
    private const val INVARIANT_HEADER = "seed,resolution,detail_mode,cells,invalid_downstream_refs,cycles,nonfinite_accumulation,negative_accumulation,river_path_edge_mismatches,nonriver_nonlake_path_cells,path_ocean_outlet_cells,path_land_unmasked_cells,river_cells_unrepresented,unrepresented_join_within_3_steps,unrepresented_sink_within_3_steps,unrepresented_long_fragments,lake_outlet_invalid_refs,nonfinite_lake_balances,nonfinite_cascade_errors,active_paths,terminal_paths,unexplained_terminal_paths,land_balance_error_m3_year"

    @JvmStatic fun main(args: Array<String>) {
        val options = parseOptions(args)
        val source = File(options["source"] ?: "research/build/artifacts/resolution-phase-2d")
        val out = File(options["out"] ?: "research/build/artifacts/topology-phase-2e").canonicalFile
        require(source.isDirectory) { "Phase 2D directory not found: $source" }
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        val configs = loadConfigurations(source, options)
        val inv = mutableListOf(INVENTORY_HEADER)
        val traces = mutableListOf(TRACE_HEADER)
        val invariants = mutableListOf(INVARIANT_HEADER)
        var done = 0
        val diagnosticGroups = HashSet<String>()
        for (c in configs) {
            val seed = c[1].toLong()
            val n = c[2].toInt()
            val detail = TerrainDetailMode.valueOf(c[4])
            val fields = NoiseFields.generate(n, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, detailMode = detail)
            val cell = 350_000f / n
            val h = HydrologyResolver.resolve(fields, HydrologyConfig(cellSizeMeters = cell,
                elevationRangeMeters = 3500f, minimumLakeAreaCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2000.0, cell.toDouble()),
                minimumRiverDischargeM3PerYear = 18_000_000f))
            val context = TopologyReplayContext(seed, n, detail, fields, h)
            val replay = TopologyReplay.replay(context)
            traces += replay.traces
            inv += replay.inventory
            invariants += TopologyReplay.invariants(context, replay)
            if (replay.diagnostic != null && diagnosticGroups.add("$n|$detail")) {
                TopologyDiagnostics.renderDiagnostics(out, context, replay.diagnostic)
            }
            done++
            if (done % 40 == 0) println("replayed $done/${configs.size}")
        }
        writeOutputs(out, source, done, inv, traces, invariants)
        println("Topology replay wrote $out ($done configurations, ${inv.size-1} endpoints)")
    }

    private fun parseOptions(args: Array<String>): Map<String, String> =
        args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }

    private fun loadConfigurations(source: File, options: Map<String, String>): List<List<String>> {
        var configs = source.resolve("configurations.csv").readLines().drop(1).filter(String::isNotBlank)
            .map { it.split(',') }.filter { it.size >= 5 }
        options["seeds"]?.split(',')?.map(String::toLong)?.toSet()?.let { selected -> configs = configs.filter { it[1].toLong() in selected } }
        options["resolutions"]?.split(',')?.map(String::toInt)?.toSet()?.let { selected -> configs = configs.filter { it[2].toInt() in selected } }
        options["details"]?.split(',')?.toSet()?.let { selected -> configs = configs.filter { it[4] in selected } }
        return configs
    }

    private fun writeOutputs(
        out: File,
        source: File,
        done: Int,
        inv: List<String>,
        traces: List<String>,
        invariants: List<String>
    ) {
        out.resolve("endpoint-inventory.csv").writeText(inv.joinToString("\n") + "\n")
        val classificationRows = inv.drop(1).map { row ->
            val p = row.split(',')
            listOf(p[0], p[1], p[2], p[3], p[21], p[22], p[23], p[24], p[25], p[26]).joinToString(",")
        }
        out.resolve("endpoint-classification.csv").writeText(
            "seed,resolution,detail_mode,path_id,endpoint_class,termination_reason,trace_length,trace_last_index,trace_cycle,invalid_reference\n" +
                classificationRows.joinToString("\n") + "\n"
        )
        out.resolve("downstream-traces.csv").writeText(traces.joinToString("\n") + "\n")
        out.resolve("topology-invariants.csv").writeText(invariants.joinToString("\n") + "\n")
        out.resolve("manifest.json").writeText("""{"schemaVersion":1,"experimentId":"terrain-topology-phase-2e","source":"${source.name}","replayedConfigurations":$done,"endpointRows":${inv.size-1},"classification":"D8 downstream independently followed; distributed branches not applicable because production uses single-receiver D8","status":"RESEARCH_AUDIT"}""")
    }
}
