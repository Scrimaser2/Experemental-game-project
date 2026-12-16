package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.DInfinityFlowRouter
import java.io.BufferedWriter
import java.io.File

private class FlowRunConfig(
    val root: File,
    val repeats: Int,
    val seeds: List<Long>,
    val fixedSeeds: List<Long>,
    val out: File,
    val configCanonical: String,
    val configHash: String,
    val baseline: Map<Long, List<List<String>>>
)

private class FlowRunFiles(
    val metrics: BufferedWriter,
    val directions: BufferedWriter,
    val edges: BufferedWriter,
    val accumulations: BufferedWriter,
    val validation: BufferedWriter
)

private class FlowRunState(val referenceDiagnostics: Map<Pair<Long, String>, DoubleArray>) {
    val seedHashes = mutableListOf<String>()
    val baselineChecks = mutableListOf<String>()
}

private class RoutingInputs(val land: BooleanArray, val height: FloatArray, val flatRank: IntArray, val runoff: DoubleArray)

private class RepeatContext(
    val seed: Long,
    val terrainName: String,
    val terrainIndex: Int,
    val repeats: Int,
    val fields: NoiseFields,
    val hydrology: Hydrology
) {
    val dinfMeasured = ArrayList<Triple<Long, Long, Long>>(repeats)
    val d8TotalTimes = ArrayList<Long>(repeats)
    val d8Stages = mutableMapOf<String, MutableList<Long>>()
}

private data class TimingSummary(
    val d8Ms: Double, val d8DirectionMs: Double?, val d8AccumulationMs: Double?,
    val directionNs: Long, val accumulationNs: Long, val flowNs: Long
)

/** Paired, research-only D8/D-infinity flow experiment. Lake statistics are intentionally FLOW_ONLY. */
object TerrainFlowResearch {
    private const val SIZE = 175
    private const val CELL_M = 2_000.0
    private const val ELEVATION_M = 3_500.0
    private const val SCHEMA = 1
    private const val coefficientJson = "0.77466691"
    private val diagnosticSeeds = setOf(24301L, 649375L, 625618L, 506833L)
    private val terrainConfigs = listOf(
        "VALUE_PRODUCTION" to TerrainNoiseConfig.VALUE_PRODUCTION,
        "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
    )

    @JvmStatic fun main(args: Array<String>) {
        val options = parseOptions(args)
        val config = buildRunConfig(options)
        val referenceDiagnostics = TerrainFlowResearchDiagnostics.loadReferenceDinfAccumulations(diagnosticSeeds.intersect(config.seeds.toSet()))
        val files = createRunFiles(config)
        val state = FlowRunState(referenceDiagnostics)
        try {
            runExperiment(config, files, state)
        } finally {
            files.metrics.close(); files.directions.close(); files.edges.close(); files.accumulations.close(); files.validation.close()
        }
        finishRun(config, state)
    }

    private fun parseOptions(args: Array<String>): Map<String, String> {
        return args.mapNotNull { it.removePrefix("--").takeIf { arg -> '=' in arg } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
    }

    private fun buildRunConfig(options: Map<String, String>): FlowRunConfig {
        val full = options["full"]?.toBooleanStrictOrNull() ?: false
        val repeats = (options["repeats"]?.toInt() ?: if (full) 5 else 3).also { require(it in 1..25) }
        val root = TerrainFlowResearchSupport.repoRoot()
        val seedPath = File(root, "core/build/terrain-research/noise-phase-2b/evaluation-seeds.csv")
        require(seedPath.isFile) { "Phase 2B fixed evaluation seed list is missing: $seedPath" }
        val fixedSeeds = seedPath.readLines().drop(1).filter(String::isNotBlank).map { it.substringAfter(',').toLong() }
        val baseline = loadBaseline(root)
        val seeds = resolveSeeds(options, fixedSeeds, full)
        val out = File(options["out"] ?: "research/build/artifacts/flow-phase-2c-pilot").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty output directory: $out" }
        out.mkdirs()
        val configCanonical = "schema=$SCHEMA|size=$SIZE|cell=$CELL_M|elevationRange=$ELEVATION_M|A=VALUE_PRODUCTION|E=SIMPLEX_PRODUCTION_CALIBRATED|calibrationFloat=${0.77466691f}|climate=CONTROLLED|routing=D8,TARBOTON_DINF_1997|seedSet=${seeds.joinToString(",")}|repeats=$repeats|status=FLOW_ONLY"
        val configHash = TerrainFlowResearchSupport.sha(configCanonical)
        return FlowRunConfig(root, repeats, seeds, fixedSeeds, out, configCanonical, configHash, baseline)
    }

    private fun loadBaseline(root: File): Map<Long, List<List<String>>> {
        val baselineFile = File(root, "core/build/terrain-research/noise-phase-2b/noise-baseline-compatibility.csv")
        require(baselineFile.isFile) { "Phase 2B baseline v6 compatibility data is missing: $baselineFile" }
        return baselineFile.readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
            .groupBy { it[1].toLong() }
    }

    private fun resolveSeeds(options: Map<String, String>, fixedSeeds: List<Long>, full: Boolean): List<Long> {
        val seeds = options["seeds"]?.split(',')?.map(String::toLong) ?: if (full) fixedSeeds else {
            (fixedSeeds.take(19) + 24301L).distinct()
        }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size && seeds.all { it in fixedSeeds }) {
            "Seed list must be a unique subset of Phase 2B evaluation seeds"
        }
        require(24301L in seeds) { "Evaluation must include control seed 24301" }
        return seeds
    }

    private fun createRunFiles(config: FlowRunConfig): FlowRunFiles {
        TerrainFlowResearchSupport.write(config.out, "seeds.csv", "schema_version,seed\n" + config.seeds.joinToString("\n") { "$SCHEMA,$it" })
        TerrainFlowResearchSupport.write(config.out, "routing-configurations.csv", "schema_version,terrain,routing,algorithm,cell_m,elevation_range_m,status\n" +
            terrainConfigs.flatMap { (terrain, _) -> listOf("$SCHEMA,$terrain,D8,PRODUCTION_D8,$CELL_M,$ELEVATION_M,FLOW_ONLY", "$SCHEMA,$terrain,DINF,TARBOTON_1997,$CELL_M,$ELEVATION_M,FLOW_ONLY") }.joinToString("\n"))
        val metrics = TerrainFlowResearchSupport.bufferedWriter(config.out, "metrics.csv", "schema_version,seed,terrain,routing,input_hash,local_runoff_m3_year,accum_mean_m3_year,accum_p95_m3_year,accum_p99_m3_year,accum_max_m3_year,axis_preference,split_cell_fraction,split_cell_count,map_exit_m3_year,closed_sink_m3_year,conservation_error_m3_year,direction_ms,accumulation_ms,flow_total_ms,d8_baseline_hydrology_ms,used_heap_mb")
        val directions = TerrainFlowResearchSupport.gzipCsvWriter(config.out, "flow-directions.csv.gz", "schema_version,seed,terrain,routing,cell,angle_ccw_east_rad,slope_m_per_m,terminal")
        val edges = TerrainFlowResearchSupport.gzipCsvWriter(config.out, "fractional-edges.csv.gz", "schema_version,seed,terrain,routing,from_cell,receiver,weight")
        val accumulations = TerrainFlowResearchSupport.gzipCsvWriter(config.out, "flow-accumulation.csv.gz", "schema_version,seed,terrain,routing,cell,accumulation_m3_year")
        val validation = TerrainFlowResearchSupport.bufferedWriter(config.out, "hydrology-validation.csv", "schema_version,seed,terrain,routing,total_input_m3_year,map_exit_m3_year,closed_sink_m3_year,conservation_error_m3_year,absolute_tolerance_m3_year,relative_tolerance,cycle_count,status")
        return FlowRunFiles(metrics, directions, edges, accumulations, validation)
    }

    private fun runExperiment(config: FlowRunConfig, files: FlowRunFiles, state: FlowRunState) {
        for (seed in config.seeds) {
            for ((terrainIndex, pair) in terrainConfigs.withIndex()) {
                val (terrainName, terrainConfig) = pair
                processSeedTerrain(config, files, state, seed, terrainName, terrainConfig, terrainIndex)
            }
        }
    }

    private fun processSeedTerrain(
        config: FlowRunConfig, files: FlowRunFiles, state: FlowRunState, seed: Long,
        terrainName: String, terrainConfig: TerrainNoiseConfig, terrainIndex: Int
    ) {
        val coefficient = if (terrainConfig == TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED) 0.77466691f else 1f
        val fields = NoiseFields.generate(SIZE, WorldSeed(seed), terrainConfig, TerrainClimateMode.CONTROLLED, coefficient)
        val inputHash = TerrainFlowResearchSupport.fieldsHash(fields)
        state.seedHashes += "$SCHEMA,$seed,$terrainName,$inputHash"
        // The first full resolver run is a warmup and supplies the shared D8 topographic baseline.
        val hydrology = HydrologyResolver.resolve(fields)
        if (terrainName == "VALUE_PRODUCTION") {
            checkBaseline(config, state, seed, fields, hydrology)
        }
        val inputs = buildRoutingInputs(fields, hydrology)
        // Warm D-infinity once, then alternate measured order within each seed/terrain pair.
        val firstGraph = DInfinityFlowRouter.route(SIZE, inputs.height, inputs.land, inputs.flatRank, CELL_M, ELEVATION_M)
        val firstAccum = DInfinityFlowRouter.accumulate(firstGraph, inputs.runoff)
        val context = RepeatContext(seed, terrainName, terrainIndex, config.repeats, fields, hydrology)
        measureRepeats(context, inputs)
        val timing = summarizeTimings(context)
        val d8Accum = DoubleArray(SIZE * SIZE) { hydrology.accumulation[it].toDouble() }
        val d8Graph = TerrainFlowResearchEmit.d8Graph(hydrology.downstream, inputs.height, inputs.land, SIZE)
        if (seed in diagnosticSeeds) {
            TerrainFlowResearchDiagnostics.renderDiagnostics(
                TerrainFlowDiagnosticTarget(config.out, seed, terrainName),
                TerrainFlowDiagnosticInputs(fields, d8Graph, firstGraph, d8Accum, firstAccum.accumulation, state.referenceDiagnostics[seed to terrainName]))
        }
        val writers = FlowEmitWriters(files.metrics, files.directions, files.edges, files.accumulations, files.validation)
        TerrainFlowResearchEmit.emitConfig(FlowEmitIdentity(seed, terrainName, inputHash, "D8"),
            FlowEmitData(d8Graph, d8Accum, inputs.runoff),
            FlowEmitMetrics(timing.d8Ms, timing.d8DirectionMs, timing.d8AccumulationMs, 0, timing.d8Ms), writers)
        val splitCount = firstGraph.flows.count { it.receiverA != null && it.receiverB != null && it.weightA > 0.0 && it.weightB > 0.0 }
        TerrainFlowResearchEmit.emitConfig(FlowEmitIdentity(seed, terrainName, inputHash, "DINF"),
            FlowEmitData(firstGraph, firstAccum.accumulation, inputs.runoff),
            FlowEmitMetrics(timing.flowNs / 1e6, timing.directionNs / 1e6, timing.accumulationNs / 1e6, splitCount, null), writers)
        // Keep lake output deliberately out of the flow comparison: current lake code consumes D8 arrays.
    }

    private fun checkBaseline(config: FlowRunConfig, state: FlowRunState, seed: Long, fields: NoiseFields, hydrology: Hydrology) {
        val actual = mapOf(
            "land_fraction" to TerrainFlowResearchSupport.landCount(fields).toDouble() / (SIZE * SIZE),
            "basins" to hydrology.basins.size.toDouble(), "lakes" to hydrology.lakes.size.toDouble(),
            "river_paths" to hydrology.riverPaths.size.toDouble(),
            "river_cells" to hydrology.riverMask.count { it }.toDouble(),
            "land_conservation_error_m3_per_year" to hydrology.landConservationErrorM3PerYear
        )
        val expected = config.baseline[seed] ?: error("Phase 2B baseline does not include seed $seed")
        for (record in expected) {
            val fieldName = record[2]
            val old = record[3].toDouble()
            val now = actual[fieldName] ?: continue
            val delta = now - old
            val tolerance = maxOf(1e-6, kotlin.math.abs(old) * 1e-12)
            val status = if (kotlin.math.abs(delta) <= tolerance && record[5] == "PASS") "PASS" else "FAIL"
            state.baselineChecks += "$SCHEMA,$seed,$fieldName,${TerrainFlowResearchSupport.fmt(old)},${TerrainFlowResearchSupport.fmt(now)},${TerrainFlowResearchSupport.fmt(delta)},$tolerance,$status"
            check(status == "PASS") { "Production A baseline v6 mismatch: seed=$seed field=$fieldName delta=$delta" }
        }
    }

    private fun buildRoutingInputs(fields: NoiseFields, hydrology: Hydrology): RoutingInputs {
        val land = BooleanArray(SIZE * SIZE) { i -> fields.landMask[i / SIZE][i % SIZE] }
        // D∞ facets must see the physical DEM. Priority-Flood's technical
        // FLAT_EPSILON is only an ordering device and must not become a slope.
        val height = FloatArray(SIZE * SIZE) { i -> fields.height[i / SIZE][i % SIZE] }
        val flatRank = TerrainFlowResearchFlatRank.rankFromPhysicalSurface(height, land)
        val runoff = DoubleArray(SIZE * SIZE) { hydrology.localRunoffM3PerYear[it].toDouble() }
        return RoutingInputs(land, height, flatRank, runoff)
    }

    private fun measureD8(context: RepeatContext) {
        val stages = linkedMapOf<String, Long>()
        val start = System.nanoTime()
        val measured = HydrologyResolver.resolve(context.fields, HydrologyConfig(), stages)
        context.d8TotalTimes += System.nanoTime() - start
        check(measured.downstream.contentEquals(context.hydrology.downstream) && measured.accumulation.contentEquals(context.hydrology.accumulation)) {
            "D8 baseline was not deterministic for seed=${context.seed} terrain=${context.terrainName}"
        }
        stages.forEach { (key, value) -> context.d8Stages.getOrPut(key) { ArrayList(context.repeats) } += value }
    }

    private fun measureDinf(context: RepeatContext, inputs: RoutingInputs) {
        val totalStart = System.nanoTime()
        val startDirection = System.nanoTime()
        val graph = DInfinityFlowRouter.route(SIZE, inputs.height, inputs.land, inputs.flatRank, CELL_M, ELEVATION_M)
        val directionNs = System.nanoTime() - startDirection
        val startAccumulation = System.nanoTime()
        DInfinityFlowRouter.accumulate(graph, inputs.runoff)
        val accumulationNs = System.nanoTime() - startAccumulation
        context.dinfMeasured += Triple(directionNs, accumulationNs, System.nanoTime() - totalStart)
    }

    private fun measureRepeats(context: RepeatContext, inputs: RoutingInputs) {
        repeat(context.repeats) { repeatIndex ->
            if ((context.seed + context.terrainIndex + repeatIndex) % 2L == 0L) { measureD8(context); measureDinf(context, inputs) }
            else { measureDinf(context, inputs); measureD8(context) }
        }
    }

    private fun summarizeTimings(context: RepeatContext): TimingSummary {
        val d8Ms = TerrainFlowResearchSupport.median(context.d8TotalTimes) / 1e6
        val d8DirectionMs = context.d8Stages["d8FlowDirection"]?.let(TerrainFlowResearchSupport::median)?.div(1e6)
        val d8AccumulationMs = context.d8Stages["flowAccumulation"]?.let(TerrainFlowResearchSupport::median)?.div(1e6)
        val directionNs = TerrainFlowResearchSupport.median(context.dinfMeasured.map { it.first })
        val accumulationNs = TerrainFlowResearchSupport.median(context.dinfMeasured.map { it.second })
        val flowNs = TerrainFlowResearchSupport.median(context.dinfMeasured.map { it.third })
        return TimingSummary(d8Ms, d8DirectionMs, d8AccumulationMs, directionNs, accumulationNs, flowNs)
    }

    private fun finishRun(config: FlowRunConfig, state: FlowRunState) {
        TerrainFlowResearchSupport.write(config.out, "input-hashes.csv", "schema_version,seed,terrain,field_hash\n" + state.seedHashes.joinToString("\n"))
        TerrainFlowResearchSupport.write(config.out, "baseline-compatibility.csv", "schema_version,seed,field,baseline_v6,current,delta,tolerance,status\n" + state.baselineChecks.joinToString("\n"))
        val statisticalResults = TerrainFlowResearchStatistics.writePairedStatistics(config.out, config.seeds)
        val performanceResults = TerrainFlowResearchStatistics.writePerformanceSummary(config.out)
        TerrainFlowResearchSupport.write(config.out, "manifest.json", """{"schemaVersion":$SCHEMA,"experimentId":"flow-phase-2c","status":"FLOW_ONLY","configHash":"${config.configHash}","implementationHash":"${TerrainFlowResearchSupport.sourceHash(config.root)}","seedCount":${config.seeds.size},"configurationCount":${config.seeds.size * 4},"resolution":$SIZE,"cellSizeMeters":$CELL_M,"elevationRangeMeters":$ELEVATION_M,"calibrationCoefficientE":$coefficientJson,"seedFile":"seeds.csv","seedSetSource":"noise-phase-2b/evaluation-seeds.csv","baselineCompatibilityFile":"baseline-compatibility.csv","baselineCompatibilityStatus":"PASS","algorithm":"Tarboton 1997 triangular facets; angles CCW from east","climateMode":"CONTROLLED","lakeIntegration":false,"diagnosticSeed":24301,"repeats":${config.repeats},"configCanonical":"${TerrainFlowResearchSupport.json(config.configCanonical)}"}""")
        TerrainFlowResearchSupport.write(config.out, "flow-phase-2c-report.md", report(config.seeds.size, config.repeats, config.configHash, statisticalResults, performanceResults, config.seeds == config.fixedSeeds))
        println("FLOW_ONLY experiment completed: ${config.out}")
    }

    private fun report(count: Int, repeats: Int, hash: String, stats: String, performance: String, fullEvaluation: Boolean) = """# Terrain Research — Phase 2C FLOW_ONLY

Status: FLOW_ONLY. The paired flow ${if (fullEvaluation) "200-seed evaluation" else "pilot"} completed for $count fixed Phase 2B seeds, 2 terrain configurations, and D8/D∞, with $repeats timed repeats per configuration. ConfigHash: `$hash`.

The experiment uses identical generated terrain/climate fields for the D8 and D∞ pair. E uses the saved Phase 2B calibration coefficient 0.77466691 (Float passed to generator). D∞ runs Tarboton triangular-facet directions on the shared Priority-Flood filled surface, then fractional DAG accumulation.

CSV files report per-cell flow directions, fractional edges and accumulation; per-configuration metrics include axis preference, accumulation quantiles, fractional split frequency, terminal outputs and mass residual. Review `hydrology-validation.csv` before interpreting a configuration; any detected cycle aborts the experiment.

For control seed 24301, `diagnostics/` shows both directions, accumulations on a shared logarithmic scale, their signed difference, and cells where D∞ splits flow. It does not show a D∞ river network because a validated channel extraction adapter is not implemented.

## Statistical Results

$stats

## Performance

`performance.csv` contains per-seed median stage timings; `performance-summary.csv` contains the median and P95 across seed-level medians plus min/max. D8 timings are measured inside the full production hydrology resolver. D∞ timing covers facet routing plus fractional accumulation only, so end-to-end numbers have different scope while the direction and accumulation stages can be inspected separately. Heap is the JVM used-heap snapshot; allocation bytes are unavailable.

$performance

Lake metrics, fractional watersheds, D∞ river extraction, matched rendering, and production baseline array-hash comparison are not claimed. Production lake logic consumes D8 `downstream` and accumulation before depression basins are constructed, so these outputs cannot be interpreted as lake-aware D∞ results. No promotion recommendation is made from these flow-only results.
"""
}
