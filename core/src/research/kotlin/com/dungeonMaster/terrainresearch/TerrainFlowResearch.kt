package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.DInfinityFlowRouter
import com.dungeonMaster.terrainresearch.flow.FractionalAccumulation
import com.dungeonMaster.terrainresearch.flow.FractionalFlow
import com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.GZIPOutputStream
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.ln

/** Paired, research-only D8/D-infinity flow experiment. Lake statistics are intentionally FLOW_ONLY. */
object TerrainFlowResearch {
    private const val SIZE = 175
    private const val CELL_M = 2_000.0
    private const val ELEVATION_M = 3_500.0
    private const val SCHEMA = 1
    private val diagnosticSeeds = setOf(24301L, 649375L, 625618L, 506833L)
    private val terrainConfigs = listOf(
        "VALUE_PRODUCTION" to TerrainNoiseConfig.VALUE_PRODUCTION,
        "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
    )

    @JvmStatic fun main(args: Array<String>) {
        val options = args.mapNotNull { it.removePrefix("--").takeIf { arg -> '=' in arg } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        val full = options["full"]?.toBooleanStrictOrNull() ?: false
        val repeats = (options["repeats"]?.toInt() ?: if (full) 5 else 3).also { require(it in 1..25) }
        val root = repoRoot()
        val seedPath = File(root, "core/build/terrain-research/noise-phase-2b/evaluation-seeds.csv")
        require(seedPath.isFile) { "Phase 2B fixed evaluation seed list is missing: $seedPath" }
        val fixedSeeds = seedPath.readLines().drop(1).filter(String::isNotBlank).map { it.substringAfter(',').toLong() }
        val baselineFile = File(root, "core/build/terrain-research/noise-phase-2b/noise-baseline-compatibility.csv")
        require(baselineFile.isFile) { "Phase 2B baseline v6 compatibility data is missing: $baselineFile" }
        val baseline = baselineFile.readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
            .groupBy { it[1].toLong() }
        val seeds = options["seeds"]?.split(',')?.map(String::toLong) ?: if (full) fixedSeeds else {
            (fixedSeeds.take(19) + 24301L).distinct()
        }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size && seeds.all { it in fixedSeeds }) {
            "Seed list must be a unique subset of Phase 2B evaluation seeds"
        }
        require(24301L in seeds) { "Evaluation must include control seed 24301" }
        val referenceDiagnostics = loadReferenceDinfAccumulations(diagnosticSeeds.intersect(seeds.toSet()))
        val out = File(options["out"] ?: "research/build/artifacts/flow-phase-2c-pilot").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty output directory: $out" }
        out.mkdirs()
        val configCanonical = "schema=$SCHEMA|size=$SIZE|cell=$CELL_M|elevationRange=$ELEVATION_M|A=VALUE_PRODUCTION|E=SIMPLEX_PRODUCTION_CALIBRATED|calibrationFloat=${0.77466691f}|climate=CONTROLLED|routing=D8,TARBOTON_DINF_1997|seedSet=${seeds.joinToString(",")}|repeats=$repeats|status=FLOW_ONLY"
        val configHash = sha(configCanonical)
        write(out, "seeds.csv", "schema_version,seed\n" + seeds.joinToString("\n") { "$SCHEMA,$it" })
        write(out, "routing-configurations.csv", "schema_version,terrain,routing,algorithm,cell_m,elevation_range_m,status\n" +
            terrainConfigs.flatMap { (terrain, _) -> listOf("$SCHEMA,$terrain,D8,PRODUCTION_D8,$CELL_M,$ELEVATION_M,FLOW_ONLY", "$SCHEMA,$terrain,DINF,TARBOTON_1997,$CELL_M,$ELEVATION_M,FLOW_ONLY") }.joinToString("\n"))
        val metrics = out.bufferedWriter("metrics.csv", "schema_version,seed,terrain,routing,input_hash,local_runoff_m3_year,accum_mean_m3_year,accum_p95_m3_year,accum_p99_m3_year,accum_max_m3_year,axis_preference,split_cell_fraction,split_cell_count,map_exit_m3_year,closed_sink_m3_year,conservation_error_m3_year,direction_ms,accumulation_ms,flow_total_ms,d8_baseline_hydrology_ms,used_heap_mb")
        val directionWriter = out.gzipCsvWriter("flow-directions.csv.gz", "schema_version,seed,terrain,routing,cell,angle_ccw_east_rad,slope_m_per_m,terminal")
        val edgeWriter = out.gzipCsvWriter("fractional-edges.csv.gz", "schema_version,seed,terrain,routing,from_cell,receiver,weight")
        val accumulationWriter = out.gzipCsvWriter("flow-accumulation.csv.gz", "schema_version,seed,terrain,routing,cell,accumulation_m3_year")
        val validationWriter = out.bufferedWriter("hydrology-validation.csv", "schema_version,seed,terrain,routing,total_input_m3_year,map_exit_m3_year,closed_sink_m3_year,conservation_error_m3_year,absolute_tolerance_m3_year,relative_tolerance,cycle_count,status")
        val seedHashes = mutableListOf<String>()
        val baselineChecks = mutableListOf<String>()
        try {
            for (seed in seeds) for ((terrainName, terrainConfig) in terrainConfigs) {
                val coefficient = if (terrainConfig == TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED) 0.77466691f else 1f
                val fields = NoiseFields.generate(SIZE, WorldSeed(seed), terrainConfig, TerrainClimateMode.CONTROLLED, coefficient)
                val inputHash = fieldsHash(fields)
                seedHashes += "$SCHEMA,$seed,$terrainName,$inputHash"
                // The first full resolver run is a warmup and supplies the shared D8 topographic baseline.
                val hydrology = HydrologyResolver.resolve(fields)
                if (terrainName == "VALUE_PRODUCTION") {
                    val actual = mapOf(
                        "land_fraction" to landCount(fields).toDouble() / (SIZE * SIZE),
                        "basins" to hydrology.basins.size.toDouble(), "lakes" to hydrology.lakes.size.toDouble(),
                        "river_paths" to hydrology.riverPaths.size.toDouble(),
                        "river_cells" to hydrology.riverMask.count { it }.toDouble(),
                        "land_conservation_error_m3_per_year" to hydrology.landConservationErrorM3PerYear
                    )
                    val expected = baseline[seed] ?: error("Phase 2B baseline does not include seed $seed")
                    for (record in expected) {
                        val fieldName = record[2]
                        val old = record[3].toDouble()
                        val now = actual[fieldName] ?: continue
                        val delta = now - old
                        val tolerance = maxOf(1e-6, kotlin.math.abs(old) * 1e-12)
                        val status = if (kotlin.math.abs(delta) <= tolerance && record[5] == "PASS") "PASS" else "FAIL"
                        baselineChecks += "$SCHEMA,$seed,$fieldName,${fmt(old)},${fmt(now)},${fmt(delta)},$tolerance,$status"
                        check(status == "PASS") { "Production A baseline v6 mismatch: seed=$seed field=$fieldName delta=$delta" }
                    }
                }
                val land = BooleanArray(SIZE * SIZE) { i -> fields.landMask[i / SIZE][i % SIZE] }
                // D∞ facets must see the physical DEM. Priority-Flood's technical
                // FLAT_EPSILON is only an ordering device and must not become a slope.
                val height = FloatArray(SIZE * SIZE) { i -> fields.height[i / SIZE][i % SIZE] }
                val flatRank = rankFromPhysicalSurface(height, land)
                val runoff = DoubleArray(SIZE * SIZE) { hydrology.localRunoffM3PerYear[it].toDouble() }

                // Warm D-infinity once, then alternate measured order within each seed/terrain pair.
                val firstGraph = DInfinityFlowRouter.route(SIZE, height, land, flatRank, CELL_M, ELEVATION_M)
                val firstAccum = DInfinityFlowRouter.accumulate(firstGraph, runoff)
                val dinfMeasured = ArrayList<Triple<Long, Long, Long>>(repeats)
                val d8TotalTimes = ArrayList<Long>(repeats)
                val d8Stages = mutableMapOf<String, MutableList<Long>>()
                repeat(repeats) { repeatIndex ->
                    fun measureD8() {
                        val stages = linkedMapOf<String, Long>()
                        val start = System.nanoTime()
                        val measured = HydrologyResolver.resolve(fields, HydrologyConfig(), stages)
                        d8TotalTimes += System.nanoTime() - start
                        check(measured.downstream.contentEquals(hydrology.downstream) && measured.accumulation.contentEquals(hydrology.accumulation)) {
                            "D8 baseline was not deterministic for seed=$seed terrain=$terrainName"
                        }
                        stages.forEach { (key, value) -> d8Stages.getOrPut(key) { ArrayList(repeats) } += value }
                    }
                    fun measureDinf() {
                        val totalStart = System.nanoTime()
                        val startDirection = System.nanoTime()
                        val graph = DInfinityFlowRouter.route(SIZE, height, land, flatRank, CELL_M, ELEVATION_M)
                        val directionNs = System.nanoTime() - startDirection
                        val startAccumulation = System.nanoTime()
                        DInfinityFlowRouter.accumulate(graph, runoff)
                        val accumulationNs = System.nanoTime() - startAccumulation
                        dinfMeasured += Triple(directionNs, accumulationNs, System.nanoTime() - totalStart)
                    }
                    if ((seed + terrainConfigs.indexOfFirst { it.first == terrainName } + repeatIndex) % 2L == 0L) { measureD8(); measureDinf() }
                    else { measureDinf(); measureD8() }
                }
                val d8Ms = median(d8TotalTimes) / 1e6
                val d8DirectionMs = d8Stages["d8FlowDirection"]?.let(::median)?.div(1e6)
                val d8AccumulationMs = d8Stages["flowAccumulation"]?.let(::median)?.div(1e6)
                val directionNs = median(dinfMeasured.map { it.first })
                val accumulationNs = median(dinfMeasured.map { it.second })
                val flowNs = median(dinfMeasured.map { it.third })
                val graph = firstGraph
                val dinfAccum = firstAccum
                val d8Accum = DoubleArray(SIZE * SIZE) { hydrology.accumulation[it].toDouble() }
                val d8Graph = d8Graph(hydrology.downstream, height, land, SIZE)
                if (seed in diagnosticSeeds) renderDiagnostics(out, seed, terrainName, fields, d8Graph, graph, d8Accum,
                    dinfAccum.accumulation, referenceDiagnostics[seed to terrainName])
                emitConfig(seed, terrainName, inputHash, "D8", d8Graph, d8Accum, runoff, d8Ms, d8DirectionMs,
                    d8AccumulationMs, 0, d8Ms, metrics, directionWriter, edgeWriter, accumulationWriter, validationWriter)
                val splitCount = graph.flows.count { it.receiverA != null && it.receiverB != null && it.weightA > 0.0 && it.weightB > 0.0 }
                emitConfig(seed, terrainName, inputHash, "DINF", graph, dinfAccum.accumulation, runoff, flowNs / 1e6,
                    directionNs / 1e6, accumulationNs / 1e6, splitCount, null, metrics, directionWriter, edgeWriter, accumulationWriter, validationWriter)
                // Keep lake output deliberately out of the flow comparison: current lake code consumes D8 arrays.
            }
        } finally { metrics.close(); directionWriter.close(); edgeWriter.close(); accumulationWriter.close(); validationWriter.close() }
        write(out, "input-hashes.csv", "schema_version,seed,terrain,field_hash\n" + seedHashes.joinToString("\n"))
        write(out, "baseline-compatibility.csv", "schema_version,seed,field,baseline_v6,current,delta,tolerance,status\n" + baselineChecks.joinToString("\n"))
        val statisticalResults = writePairedStatistics(out, seeds)
        val performanceResults = writePerformanceSummary(out)
        write(out, "manifest.json", """{"schemaVersion":$SCHEMA,"experimentId":"flow-phase-2c","status":"FLOW_ONLY","configHash":"$configHash","implementationHash":"${sourceHash(root)}","seedCount":${seeds.size},"configurationCount":${seeds.size * 4},"resolution":$SIZE,"cellSizeMeters":$CELL_M,"elevationRangeMeters":$ELEVATION_M,"calibrationCoefficientE":$coefficientJson,"seedFile":"seeds.csv","seedSetSource":"noise-phase-2b/evaluation-seeds.csv","baselineCompatibilityFile":"baseline-compatibility.csv","baselineCompatibilityStatus":"PASS","algorithm":"Tarboton 1997 triangular facets; angles CCW from east","climateMode":"CONTROLLED","lakeIntegration":false,"diagnosticSeed":24301,"repeats":$repeats,"configCanonical":"${json(configCanonical)}"}""")
        write(out, "flow-phase-2c-report.md", report(seeds.size, repeats, configHash, statisticalResults, performanceResults, seeds == fixedSeeds))
        println("FLOW_ONLY experiment completed: $out")
    }

    private const val coefficientJson = "0.77466691"
    private data class Stats(val mean: Double, val p95: Double, val p99: Double, val max: Double, val axis: Double, val input: Double, val exit: Double, val sink: Double, val error: Double)
    private data class PairedSummary(val terrain: String, val metric: String, val n: Int, val mean: Double, val median: Double, val ciLow: Double, val ciHigh: Double, val relative: Double, val correlation: Double)

    private fun writePairedStatistics(out: File, seeds: List<Long>): String {
        val rows = File(out, "metrics.csv").readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
        val byKey = rows.associateBy { "${it[1]}|${it[2]}|${it[3]}" }
        val paired = ArrayList<String>()
        val summaries = ArrayList<PairedSummary>()
        val columns = listOf("accum_p95_m3_year" to 7, "accum_p99_m3_year" to 8, "accum_max_m3_year" to 9, "axis_preference" to 10, "split_cell_fraction" to 11, "direction_ms" to 16, "accumulation_ms" to 17)
        for (terrain in terrainConfigs.map { it.first }) for ((metric, column) in columns) {
            val deltas = ArrayList<Double>()
            val d8values = ArrayList<Double>()
            val dinfValues = ArrayList<Double>()
            for (seed in seeds) {
                val a = byKey["$seed|$terrain|D8"] ?: error("Missing D8 pair: seed=$seed terrain=$terrain")
                val b = byKey["$seed|$terrain|DINF"] ?: error("Missing DINF pair: seed=$seed terrain=$terrain")
                val av = a[column].toDouble(); val bv = b[column].toDouble(); val delta = bv - av
                val relative = if (av != 0.0) fmt(delta / kotlin.math.abs(av)) else ""
                paired += "$SCHEMA,$seed,$terrain,$metric,${fmt(av)},${fmt(bv)},${fmt(delta)},$relative"
                deltas += delta; d8values += av; dinfValues += bv
            }
            val boot = bootstrapMean(deltas, 2000, 24301L + column)
            summaries += PairedSummary(terrain, metric, deltas.size, deltas.average(), medianDouble(deltas), boot.first, boot.second,
                if (d8values.average() != 0.0) deltas.average() / kotlin.math.abs(d8values.average()) else Double.NaN,
                correlation(d8values, dinfValues))
        }
        File(out, "paired-comparisons.csv").writeText("schema_version,seed,terrain,metric,d8,dinf,delta_dinf_minus_d8,relative_delta\n" + paired.joinToString("\n"))
        File(out, "statistical-results.csv").writeText("schema_version,terrain,metric,n,mean_delta,median_delta,bootstrap95_low,bootstrap95_high,relative_mean_effect,paired_correlation\n" +
            summaries.joinToString("\n") { "$SCHEMA,${it.terrain},${it.metric},${it.n},${fmt(it.mean)},${fmt(it.median)},${fmt(it.ciLow)},${fmt(it.ciHigh)},${fmtFinite(it.relative)},${fmtFinite(it.correlation)}" })
        val interactions = summaries.groupBy { it.metric }.map { (metric, group) ->
            val a = group.first { it.terrain == terrainConfigs[0].first }.mean
            val e = group.first { it.terrain == terrainConfigs[1].first }.mean
            "$metric: A=${fmt(a)}, E=${fmt(e)}, Routing×Terrain (E−A)=${fmt(e - a)}"
        }
        return summaries.joinToString("\n") { "${it.terrain} / ${it.metric}: n=${it.n}, mean Δ=${fmt(it.mean)}, median Δ=${fmt(it.median)}, paired bootstrap 95% CI [${fmt(it.ciLow)}, ${fmt(it.ciHigh)}], relative mean effect=${fmtFinite(it.relative).ifBlank { "n/a" }}, paired r=${fmtFinite(it.correlation).ifBlank { "n/a" }}" } +
            "\n\nRouting × Terrain interaction (difference of mean paired deltas):\n" + interactions.joinToString("\n")
    }

    private fun bootstrapMean(values: List<Double>, iterations: Int, seed: Long): Pair<Double, Double> {
        val random = java.util.Random(seed); val means = DoubleArray(iterations)
        repeat(iterations) { b -> var total = 0.0; repeat(values.size) { total += values[random.nextInt(values.size)] }; means[b] = total / values.size }
        means.sort()
        return means[(iterations * .025).toInt()] to means[(iterations * .975).toInt()]
    }
    private fun writePerformanceSummary(out: File): String {
        val rows = File(out, "metrics.csv").readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
        File(out, "performance.csv").writeText("schema_version,seed,terrain,routing,direction_ms,accumulation_ms,flow_total_ms,d8_baseline_hydrology_ms,used_heap_mb\n" +
            rows.joinToString("\n") { r -> listOf(r[0], r[1], r[2], r[3], r[16], r[17], r[18], r[19], r[20]).joinToString(",") })
        val result = ArrayList<String>()
        for (terrain in terrainConfigs.map { it.first }) for (routing in listOf("D8", "DINF")) {
            val group = rows.filter { it[2] == terrain && it[3] == routing }
            for ((metric, col) in listOf("direction_ms" to 16, "accumulation_ms" to 17, "flow_total_ms" to 18, "d8_baseline_hydrology_ms" to 19, "used_heap_mb" to 20)) {
                val values = group.mapNotNull { it[col].takeIf(String::isNotBlank)?.toDoubleOrNull() }.sorted()
                if (values.isEmpty()) continue
                result += "$SCHEMA,$terrain,$routing,$metric,${values.size},${fmt(values[values.size / 2])},${fmt(values[((values.size - 1) * .95).toInt()])},${fmt(values.first())},${fmt(values.last())}"
            }
        }
        File(out, "performance-summary.csv").writeText("schema_version,terrain,routing,metric,seed_count,median,p95,min,max\n" + result.joinToString("\n"))
        return result.joinToString("\n") { it.removePrefix("$SCHEMA,").replace(',', ' ') }
    }
    private fun medianDouble(x: List<Double>) = x.sorted()[x.size / 2]
    private fun correlation(a: List<Double>, b: List<Double>): Double {
        val ma = a.average(); val mb = b.average()
        val numerator = a.indices.sumOf { (a[it] - ma) * (b[it] - mb) }
        val da = a.sumOf { (it - ma) * (it - ma) }; val db = b.sumOf { (it - mb) * (it - mb) }
        return if (da == 0.0 || db == 0.0) Double.NaN else numerator / kotlin.math.sqrt(da * db)
    }

    private fun emitConfig(seed: Long, terrain: String, inputHash: String, routing: String, graph: FractionalFlowGraph, accumulation: DoubleArray,
        runoff: DoubleArray, totalMs: Double, directionMs: Double?, accumulationMs: Double?, splitCount: Int, hydroMs: Double?,
        metrics: BufferedWriter, directions: BufferedWriter, edges: BufferedWriter, accumulations: BufferedWriter, validation: BufferedWriter) {
        val flows = graph.flows
        var axisWeighted = 0.0; var weightTotal = 0.0; var mapExit = 0.0; var sink = 0.0
        flows.forEach { f ->
            val a = f.directionRadians
            if (a != null) {
                val axialDistance = minOf(angleDistance(a, 0.0), angleDistance(a, PI / 2), angleDistance(a, PI), angleDistance(a, 3 * PI / 2))
                axisWeighted += if (axialDistance <= PI / 8) 1.0 else 0.0; weightTotal++
            }
            if (f.terminal == FractionalFlowTerminal.MAP_EXIT) mapExit += accumulation[f.fromCell]
            if (f.terminal == FractionalFlowTerminal.CLOSED_SINK) sink += accumulation[f.fromCell]
            directions.append("$SCHEMA,$seed,$terrain,$routing,${f.fromCell},${f.directionRadians?.let(::fmt) ?: ""},${fmt(f.slope)},${f.terminal ?: ""}\n")
            listOf(f.receiverA to f.weightA, f.receiverB to f.weightB).forEach { (receiver, weight) -> if (receiver != null && weight > 0.0) edges.append("$SCHEMA,$seed,$terrain,$routing,${f.fromCell},$receiver,${fmtWeight(weight)}\n") }
        }
        val landAcc = flows.filter { it.terminal == null }.map { accumulation[it.fromCell] }.sorted()
        val input = runoff.sum()
        val error = input - mapExit - sink
        val absoluteTolerance = 1e-3
        val relativeTolerance = 1e-6
        val tolerance = maxOf(absoluteTolerance, input * relativeTolerance)
        val status = if (kotlin.math.abs(error) <= tolerance) "PASS" else "FAIL"
        check(status == "PASS") { "$routing mass balance failed for seed=$seed terrain=$terrain: residual=$error tolerance=$tolerance" }
        val stats = Stats(landAcc.averageOrZero(), percentile(landAcc, .95), percentile(landAcc, .99), landAcc.lastOrNull() ?: 0.0,
            axisWeighted / maxOf(1.0, weightTotal), input, mapExit, sink, error)
        val activeCells = flows.count { it.directionRadians != null }
        val splitFraction = if (routing == "DINF") splitCount.toDouble() / maxOf(1, activeCells) else 0.0
        val runtime = Runtime.getRuntime()
        val usedHeap = (runtime.totalMemory() - runtime.freeMemory()) / 1048576.0
        metrics.append("$SCHEMA,$seed,$terrain,$routing,$inputHash,${fmt(input)},${fmt(stats.mean)},${fmt(stats.p95)},${fmt(stats.p99)},${fmt(stats.max)},${fmt(stats.axis)},${fmt(splitFraction)},$splitCount,${fmt(mapExit)},${fmt(sink)},${fmt(error)},${directionMs?.let(::fmt) ?: ""},${accumulationMs?.let(::fmt) ?: ""},${fmt(totalMs)},${hydroMs?.let(::fmt) ?: ""},${fmt(usedHeap)}\n")
        validation.append("$SCHEMA,$seed,$terrain,$routing,${fmt(input)},${fmt(mapExit)},${fmt(sink)},${fmt(error)},${fmt(absoluteTolerance)},${fmt(relativeTolerance)},0,$status\n")
        flows.forEach { accumulations.append("$SCHEMA,$seed,$terrain,$routing,${it.fromCell},${fmt(accumulation[it.fromCell])}\n") }
    }

    private fun d8Graph(downstream: IntArray, height: FloatArray, land: BooleanArray, size: Int): FractionalFlowGraph = FractionalFlowGraph(size, downstream.indices.map { i ->
        val n = downstream[i]
        if (n < 0) {
            val x = i % size; val y = i / size
            val terminal = if (!land[i] || x == 0 || y == 0 || x == size - 1 || y == size - 1) FractionalFlowTerminal.MAP_EXIT else FractionalFlowTerminal.CLOSED_SINK
            FractionalFlow(i, null, null, 0.0, 0.0, null, 0.0, terminal)
        }
        else {
            val dx = n % size - i % size; val dy = i / size - n / size
            val angle = ((atan2(dy.toDouble(), dx.toDouble()) % (2 * PI)) + 2 * PI) % (2 * PI)
            FractionalFlow(i, n, null, 1.0, 0.0, angle, maxOf(0.0, (height[i] - height[n]).toDouble() * ELEVATION_M / (CELL_M * hypot(dx.toDouble(), dy.toDouble()))))
        }
    })

    private fun rankFromPhysicalSurface(height: FloatArray, land: BooleanArray): IntArray {
        // Multi-source BFS ranks only exact physical-height flats toward lower terrain, coast, or map boundary.
        val size = kotlin.math.sqrt(height.size.toDouble()).toInt()
        val rank = IntArray(height.size) { -1 }
        val seen = BooleanArray(height.size)
        val dxs = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
        val dys = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        val queue = IntArray(height.size)
        for (start in height.indices) {
            if (!land[start] || seen[start]) continue
            var head = 0; var tail = 0
            val componentSeeds = ArrayList<Int>()
            queue[tail++] = start; seen[start] = true
            while (head < tail) {
                val i = queue[head++]
                val x = i % size; val y = i / size
                var isOutlet = x == 0 || y == 0 || x == size - 1 || y == size - 1
                for (d in dxs.indices) {
                    val nx = x + dxs[d]; val ny = y + dys[d]
                    if (nx !in 0 until size || ny !in 0 until size) continue
                    val j = ny * size + nx
                    if (!land[j] || height[j] < height[i]) isOutlet = true
                    if (land[j] && !seen[j] && height[j] == height[start]) { seen[j] = true; queue[tail++] = j }
                }
                if (isOutlet) componentSeeds += i
            }
            if (componentSeeds.isEmpty()) continue
            head = 0; tail = 0
            componentSeeds.forEach { rank[it] = 0; queue[tail++] = it }
            while (head < tail) {
                val i = queue[head++]; val x = i % size; val y = i / size
                for (d in dxs.indices) {
                    val nx = x + dxs[d]; val ny = y + dys[d]
                    if (nx !in 0 until size || ny !in 0 until size) continue
                    val j = ny * size + nx
                    if (land[j] && height[j] == height[i] && rank[j] < 0) { rank[j] = rank[i] + 1; queue[tail++] = j }
                }
            }
        }
        return rank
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

    private fun BufferedWriter.append(s: String) { write(s) }
    private fun File.bufferedWriter(name: String, header: String) = File(this, name).bufferedWriter().also { it.write(header); it.newLine() }
    private fun File.gzipCsvWriter(name: String, header: String): BufferedWriter = BufferedWriter(OutputStreamWriter(GZIPOutputStream(File(this, name).outputStream()), Charsets.UTF_8)).also { it.write(header); it.newLine() }
    private fun write(dir: File, name: String, content: String) { File(dir, name).writeText(content) }
    private fun fmt(v: Double) = String.format(Locale.ROOT, "%.9g", v)
    private fun fmtWeight(v: Double) = String.format(Locale.ROOT, "%.17g", v)
    private fun fmtFinite(v: Double) = if (v.isFinite()) fmt(v) else ""
    private fun median(values: List<Long>) = values.sorted()[values.size / 2]
    private fun percentile(x: List<Double>, p: Double): Double = if (x.isEmpty()) 0.0 else x[((x.size - 1) * p).toInt()]
    private fun List<Double>.averageOrZero() = if (isEmpty()) 0.0 else average()
    private fun angleDistance(a: Double, b: Double): Double { val d = kotlin.math.abs(a - b) % (2 * PI); return minOf(d, 2 * PI - d) }
    private fun repoRoot() = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")
    private fun fieldsHash(f: NoiseFields): String {
        val md = MessageDigest.getInstance("SHA-256")
        listOf(f.height, f.temperature, f.moisture, f.precipitationMmPerYear, f.evaporationMmPerYear,
            f.infiltrationMmPerYear, f.landness).forEach { field -> field.forEach { row -> row.forEach { value ->
            md.update(java.nio.ByteBuffer.allocate(4).putFloat(value).array())
        } } }
        f.landMask.forEach { row -> row.forEach { md.update((if (it) 1 else 0).toByte()) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
    private fun renderDiagnostics(out: File, seed: Long, terrain: String, fields: NoiseFields, d8: FractionalFlowGraph, dinf: FractionalFlowGraph,
        d8Accum: DoubleArray, dinfAccum: DoubleArray, referenceDinfAccum: DoubleArray?) {
        val dir = File(out, "diagnostics/seed-$seed/${if (terrain == "VALUE_PRODUCTION") "terrain-a" else "terrain-e"}")
        dir.mkdirs()
        fun image(name: String, pixel: (Int) -> Int) {
            val img = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB)
            for (i in 0 until SIZE * SIZE) img.setRGB(i % SIZE, i / SIZE, pixel(i))
            ImageIO.write(img, "png", File(dir, name))
        }
        val minH = fields.height.minOf { row -> row.minOrNull() ?: 0f }; val maxH = fields.height.maxOf { row -> row.maxOrNull() ?: 1f }
        image("heightmap.png") { i ->
            val value = fields.height[i / SIZE][i % SIZE]
            val gray = (((value - minH) / (maxH - minH).coerceAtLeast(1e-9f)) * 255).toInt().coerceIn(0, 255)
            Color(gray, gray, gray).rgb
        }
        fun directionMap(name: String, graph: FractionalFlowGraph) = image(name) { i ->
            val f = graph.byCell[i]
            when {
                f?.directionRadians != null -> Color.HSBtoRGB((f.directionRadians / (2 * PI)).toFloat(), .9f, .95f)
                f?.terminal == FractionalFlowTerminal.MAP_EXIT -> Color(15, 35, 100).rgb
                else -> Color.BLACK.rgb
            }
        }
        directionMap("d8-directions.png", d8); directionMap("dinf-directions.png", dinf)
        val commonMax = maxOf(d8Accum.maxOrNull() ?: 0.0, dinfAccum.maxOrNull() ?: 0.0)
        val logMax = ln(1.0 + commonMax)
        fun accumulationMap(name: String, values: DoubleArray) = image(name) { i ->
            val t = if (logMax > 0) (ln(1.0 + values[i].coerceAtLeast(0.0)) / logMax).toFloat().coerceIn(0f, 1f) else 0f
            if (t == 0f) Color.BLACK.rgb else Color.HSBtoRGB(.68f * (1f - t), 1f, .15f + .85f * t)
        }
        accumulationMap("d8-accumulation.png", d8Accum); accumulationMap("dinf-accumulation.png", dinfAccum)
        val differences = DoubleArray(d8Accum.size) { ln(1.0 + dinfAccum[it].coerceAtLeast(0.0)) - ln(1.0 + d8Accum[it].coerceAtLeast(0.0)) }
        val diffMax = differences.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-12)
        image("accumulation-difference.png") { i ->
            val v = (differences[i] / diffMax).coerceIn(-1.0, 1.0)
            if (v >= 0) Color((255 * v).toInt(), (255 * (1 - v)).toInt(), 0).rgb
            else Color(0, (255 * (1 + v)).toInt(), (255 * -v).toInt()).rgb
        }
        image("fractional-splits.png") { i ->
            val f = dinf.byCell[i]
            if (f?.receiverA != null && f.receiverB != null && f.weightA > 0 && f.weightB > 0) Color(255, 128, 0).rgb else Color.BLACK.rgb
        }

        val diagnosticDir = dir
        fun labeled(name: String, title: String, units: String, legend: String, pixel: (Int) -> Int) {
            val img = BufferedImage(SIZE * 2, SIZE + 42, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.color = Color.WHITE; g.fillRect(0, 0, img.width, img.height)
            g.color = Color.BLACK; g.font = java.awt.Font("SansSerif", java.awt.Font.PLAIN, 10)
            g.drawString(title.take(62), 4, 13); g.drawString("$units · $legend".take(72), 4, SIZE + 36)
            val xOffset = (img.width - SIZE) / 2
            for (i in 0 until SIZE * SIZE) img.setRGB(i % SIZE + xOffset, i / SIZE + 18, pixel(i))
            g.dispose(); ImageIO.write(img, "png", File(diagnosticDir, name))
        }
        val accumLogMax = ln(1.0 + (dinfAccum.maxOrNull() ?: 0.0))
        val diff = referenceDinfAccum?.let { old -> DoubleArray(old.size) { kotlin.math.abs(dinfAccum[it] - old[it]) } }
        val absDiffMax = diff?.maxOrNull() ?: 0.0
        labeled("direction-angles.png", "D∞ direction angle", "radians CCW from east", "hue: 0 to 2π", { i ->
            val a = dinf.byCell[i]?.directionRadians
            if (a == null) Color.DARK_GRAY.rgb else Color.HSBtoRGB((a / (2 * PI)).toFloat(), .9f, .95f)
        })
        labeled("fractional-weights.png", "D∞ receiver A weight", "unitless", "black 0 · white 1", { i ->
            val f = dinf.byCell[i]; val v = if (f?.receiverA != null) (255 * f.weightA).toInt() else 0
            Color(v, v, v).rgb
        })
        labeled("fractional-split-mask.png", "D∞ fractional split cells", "binary mask", "orange split · black otherwise", { i ->
            val f = dinf.byCell[i]
            if (f?.receiverA != null && f.receiverB != null && f.weightA > 0 && f.weightB > 0) Color(255, 128, 0).rgb else Color.BLACK.rgb
        })
        labeled("flat-routing.png", "D∞ flat fallback routing", "cell class", "yellow routed · blue map exit · magenta closed sink", { i ->
            val f = dinf.byCell[i]
            when { f?.directionRadians == null && f?.receiverA != null -> Color.YELLOW.rgb
                f?.terminal == FractionalFlowTerminal.MAP_EXIT -> Color.BLUE.rgb
                f?.terminal == FractionalFlowTerminal.CLOSED_SINK -> Color.MAGENTA.rgb
                else -> Color.BLACK.rgb }
        })
        labeled("terminal-types.png", "D∞ terminal type", "cell class", "blue MAP_EXIT · magenta CLOSED_SINK · black nonterminal", { i ->
            when (dinf.byCell[i]?.terminal) { FractionalFlowTerminal.MAP_EXIT -> Color.BLUE.rgb
                FractionalFlowTerminal.CLOSED_SINK -> Color.MAGENTA.rgb; else -> Color.BLACK.rgb }
        })
        labeled("closed-sink-contributions.png", "Runoff reaching CLOSED_SINK", "m³/year", "log color scale; max ${fmt(dinfAccum.indices.filter { dinf.byCell[it]?.terminal == FractionalFlowTerminal.CLOSED_SINK }.maxOfOrNull { dinfAccum[it] } ?: 0.0)}", { i ->
            val value = if (dinf.byCell[i]?.terminal == FractionalFlowTerminal.CLOSED_SINK) dinfAccum[i] else 0.0
            val t = if (accumLogMax > 0) (ln(1 + value) / accumLogMax).toFloat().coerceIn(0f, 1f) else 0f
            if (t == 0f) Color.BLACK.rgb else Color.HSBtoRGB(.68f * (1f - t), 1f, .15f + .85f * t)
        })
        labeled("accumulation.png", "D∞ flow accumulation", "m³/year", "log color scale; map max ${fmt(dinfAccum.maxOrNull() ?: 0.0)}", { i ->
            val t = if (accumLogMax > 0) (ln(1 + dinfAccum[i].coerceAtLeast(0.0)) / accumLogMax).toFloat().coerceIn(0f, 1f) else 0f
            if (t == 0f) Color.BLACK.rgb else Color.HSBtoRGB(.68f * (1f - t), 1f, .15f + .85f * t)
        })
        labeled("accumulation-difference-before-after.png", "Absolute D∞ accumulation change", "m³/year", "same extent; max abs ${fmt(absDiffMax)}", { i ->
            val t = if (absDiffMax > 0) (diff!![i] / absDiffMax).toFloat().coerceIn(0f, 1f) else 0f
            val c = (255 * t).toInt(); Color(c, c, c).rgb
        })
    }

    private fun loadReferenceDinfAccumulations(seeds: Set<Long>): Map<Pair<Long, String>, DoubleArray> {
        val file = File(repoRoot(), "core/build/terrain-research/flow-phase-2c-full/flow-accumulation.csv.gz")
        if (!file.isFile || seeds.isEmpty()) return emptyMap()
        val wanted = setOf("VALUE_PRODUCTION", "SIMPLEX_PRODUCTION_CALIBRATED")
        val result = HashMap<Pair<Long, String>, DoubleArray>()
        val found = HashMap<Pair<Long, String>, Int>()
        for (seed in seeds) for (terrain in wanted) {
            val k = seed to terrain; result[k] = DoubleArray(SIZE * SIZE); found[k] = 0
        }
        java.util.zip.GZIPInputStream(file.inputStream()).bufferedReader().useLines { lines ->
            val it = lines.iterator(); if (it.hasNext()) it.next()
            while (it.hasNext()) {
                val p = it.next().split(',')
                if (p.size >= 6 && p[3] == "DINF") {
                    val key = p[1].toLongOrNull()?.let { s -> s to p[2] }
                    val values = key?.let(result::get)
                    if (key != null && values != null && found.getValue(key) < values.size) {
                        values[p[4].toInt()] = p[5].toDouble(); found[key] = found.getValue(key) + 1
                    }
                }
            }
        }
        return result.filterKeys { found[it] == SIZE * SIZE }
    }
    private fun landCount(f: NoiseFields) = f.landMask.sumOf { row -> row.count { it } }
    private fun sourceHash(root: File) = sha(File(root, "core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt").readText() + File(root, "core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt").readText())
    private fun sha(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun json(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
}

private typealias FractionalFlowTerminal = com.dungeonMaster.terrainresearch.flow.FractionalFlow.Terminal
private inline fun measureNanoTime(action: () -> Unit): Long { val start = System.nanoTime(); action(); return System.nanoTime() - start }
