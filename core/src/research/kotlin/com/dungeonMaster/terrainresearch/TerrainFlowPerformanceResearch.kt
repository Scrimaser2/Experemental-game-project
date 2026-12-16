package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.DInfinityFlowRouter
import com.dungeonMaster.terrainresearch.flow.DInfinityReferenceRouter
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import kotlin.math.PI

/** Balanced representative benchmark including the full research-only flat-routing stage. */
object TerrainFlowPerformanceResearch {
    private const val N = 175
    private const val CELL = 2_000.0
    private const val RANGE = 3_500.0
    private const val REPEATS = 10
    private const val WARMUPS = 2
    private val terrains = listOf(
        "VALUE_PRODUCTION" to TerrainNoiseConfig.VALUE_PRODUCTION,
        "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
    )
    private data class Sample(val seed: Long, val terrain: String, val routing: String, val repeat: Int,
        val stages: Map<String, Double>, val heapMb: Double, val allocated: Long?)

    @JvmStatic fun main(args: Array<String>) {
        val options = args.mapNotNull { it.removePrefix("--").takeIf { x -> '=' in x } }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")
        val seeds = resolveSeeds(options, root)
        val out = File(options["out"] ?: "research/build/artifacts/flow-phase-2c-performance").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty benchmark output: $out" }; out.mkdirs()
        val samples = ArrayList<Sample>()
        val meter = createAllocationMeter()

        for (seed in seeds) for ((terrainIndex, pair) in terrains.withIndex()) {
            processSeed(seed, terrainIndex, pair, meter, samples)
        }
        val columns = listOf("priority_flood", "flat_routing", "direction", "facet_and_graph", "accumulation", "lake_balance_and_cascades", "river_extraction", "full_hydrology", "flow_pipeline")
        File(out, "performance-detailed.csv").writeText("schema_version,seed,terrain,routing,repeat,${columns.joinToString(",") { "${it}_ms" }},used_heap_mb,allocated_bytes\n" + buildDetailedRows(samples, columns).joinToString("\n"))
        val summaries = summarize(samples, columns)
        File(out, "performance-summary.csv").writeText("schema_version,terrain,routing,stage,samples,median,p95,min,max\n" + summaries.joinToString("\n"))
        File(out, "manifest.json").writeText("""{"schemaVersion":1,"status":"FLOW_ONLY","seedCount":${seeds.size},"repeats":$REPEATS,"warmups":$WARMUPS,"allocationBytesAvailable":${meter.available},"terrainECalibration":0.77466691,"heightInput":"physical DEM; Priority-Flood FLAT_EPSILON excluded from DINF facets","pairedAlgorithms":["DINF_REFERENCE_OBJECT_PER_FACET","DINF_OPTIMIZED_PRIMITIVE_SELECTION"],"note":"D8 full hydrology includes lakes and rivers; DINF remains FLOW_ONLY. DINF reference and optimized runs use identical inputs."}""")
        println("Detailed performance benchmark completed: $out")
    }

    private fun resolveSeeds(options: Map<String, String>, root: File): List<Long> {
        val seeds = options["seeds"]?.split(',')?.map(String::toLong) ?: File(root, "core/build/terrain-research/flow-phase-2c-pilot-validated/seeds.csv")
            .readLines().drop(1).filter(String::isNotBlank).map { it.substringAfter(',').toLong() }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size && 24301L in seeds)
        return seeds
    }

    private fun createAllocationMeter(): AllocationMeter {
        val threadBean = ManagementFactory.getThreadMXBean()
        val allocationBean = threadBean as? com.sun.management.ThreadMXBean
        val allocationAvailable = allocationBean?.isThreadAllocatedMemorySupported == true
        if (allocationAvailable && allocationBean?.isThreadAllocatedMemoryEnabled == false) runCatching { allocationBean.isThreadAllocatedMemoryEnabled = true }
        return AllocationMeter(allocationBean, allocationAvailable)
    }

    private fun processSeed(seed: Long, terrainIndex: Int, pair: Pair<String, TerrainNoiseConfig>, meter: AllocationMeter, samples: ArrayList<Sample>) {
        val (terrain, config) = pair
        val coefficient = if (config == TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED) 0.77466691f else 1f
        val fields = NoiseFields.generate(N, WorldSeed(seed), config, TerrainClimateMode.CONTROLLED, coefficient)
        val baseline = HydrologyResolver.resolve(fields)
        val land = BooleanArray(N * N) { fields.landMask[it / N][it % N] }
        val runoff = DoubleArray(N * N) { baseline.localRunoffM3PerYear[it].toDouble() }
        val physicalHeight = FloatArray(N * N) { i -> fields.height[i / N][i % N] }
        val arrays = PerfArrays(physicalHeight, land, runoff)
        warmUp(fields, arrays, seed, terrain)
        measureRepeats(seed, terrain, terrainIndex, fields, arrays, meter, samples)
    }

    private fun warmUp(fields: NoiseFields, arrays: PerfArrays, seed: Long, terrain: String) {
        repeat(WARMUPS) {
            HydrologyResolver.resolve(fields)
            val rank = TerrainFlowPerformanceFlatRank.flatRank(arrays.physicalHeight, arrays.land)
            val graph = DInfinityFlowRouter.route(N, arrays.physicalHeight, arrays.land, rank, CELL, RANGE)
            val referenceGraph = DInfinityReferenceRouter.route(N, arrays.physicalHeight, arrays.land, rank, CELL, RANGE)
            check(graph.flows == referenceGraph.flows) { "Optimized/reference route mismatch: seed=$seed terrain=$terrain" }
            DInfinityFlowRouter.accumulate(graph, arrays.runoff)
            DInfinityFlowRouter.accumulate(referenceGraph, arrays.runoff)
        }
    }

    private fun measureRepeats(seed: Long, terrain: String, terrainIndex: Int, fields: NoiseFields, arrays: PerfArrays, meter: AllocationMeter, samples: ArrayList<Sample>) {
        repeat(REPEATS) { repeatIndex ->
            if ((seed + terrainIndex + repeatIndex) % 2L == 0L) {
                measureD8(fields, seed, terrain, repeatIndex, meter, samples)
                measureDinf(true, arrays, seed, terrain, repeatIndex, meter, samples)
                measureDinf(false, arrays, seed, terrain, repeatIndex, meter, samples)
            } else {
                measureDinf(false, arrays, seed, terrain, repeatIndex, meter, samples)
                measureDinf(true, arrays, seed, terrain, repeatIndex, meter, samples)
                measureD8(fields, seed, terrain, repeatIndex, meter, samples)
            }
        }
    }

    private fun measureD8(fields: NoiseFields, seed: Long, terrain: String, repeatIndex: Int, meter: AllocationMeter, samples: ArrayList<Sample>) {
        val stages = linkedMapOf<String, Long>(); val before = allocatedBytes(meter.bean, meter.available)
        val totalStart = System.nanoTime(); HydrologyResolver.resolve(fields, HydrologyConfig(), stages)
        val total = System.nanoTime() - totalStart; val after = allocatedBytes(meter.bean, meter.available)
        samples += Sample(seed, terrain, "D8", repeatIndex, mapOf(
            "priority_flood" to ms(stages["priorityFlood"]), "direction" to ms(stages["d8FlowDirection"]),
            "accumulation" to ms(stages["flowAccumulation"]), "lake_balance_and_cascades" to ms(stages["lakeBalanceAndCascades"]),
            "river_extraction" to ms(stages["riverNetwork"]), "full_hydrology" to total / 1e6), heapMb(), diffBytes(before, after))
    }

    private fun measureDinf(reference: Boolean, arrays: PerfArrays, seed: Long, terrain: String, repeatIndex: Int, meter: AllocationMeter, samples: ArrayList<Sample>) {
        val stages = linkedMapOf<String, Double>(); val before = allocatedBytes(meter.bean, meter.available)
        val totalStart = System.nanoTime()
        var t = System.nanoTime()
        val rank = TerrainFlowPerformanceFlatRank.flatRank(arrays.physicalHeight, arrays.land)
        stages["flat_routing"] = (System.nanoTime() - t) / 1e6
        t = System.nanoTime()
        val graph = if (reference) DInfinityReferenceRouter.route(N, arrays.physicalHeight, arrays.land, rank, CELL, RANGE)
            else DInfinityFlowRouter.route(N, arrays.physicalHeight, arrays.land, rank, CELL, RANGE)
        stages["facet_and_graph"] = (System.nanoTime() - t) / 1e6
        t = System.nanoTime(); DInfinityFlowRouter.accumulate(graph, arrays.runoff); stages["accumulation"] = (System.nanoTime() - t) / 1e6
        stages["flow_pipeline"] = (System.nanoTime() - totalStart) / 1e6
        val after = allocatedBytes(meter.bean, meter.available)
        samples += Sample(seed, terrain, if (reference) "DINF_REFERENCE" else "DINF_OPTIMIZED", repeatIndex, stages, heapMb(), diffBytes(before, after))
    }

    private fun buildDetailedRows(samples: ArrayList<Sample>, columns: List<String>): List<String> {
        return samples.map { s -> "$seedSchema,${s.seed},${s.terrain},${s.routing},${s.repeat}," + columns.joinToString(",") { s.stages[it]?.let(::fmt) ?: "" } + ",${fmt(s.heapMb)},${s.allocated ?: ""}" }
    }

    private fun summarize(samples: ArrayList<Sample>, columns: List<String>): ArrayList<String> {
        val summaries = ArrayList<String>()
        for (terrain in terrains.map { it.first }) for (routing in listOf("D8", "DINF_REFERENCE", "DINF_OPTIMIZED")) for (column in columns + "used_heap_mb" + "allocated_bytes") {
            val values = samples.filter { it.terrain == terrain && it.routing == routing }.mapNotNull { sampleValue(it, column) }.sorted()
            if (values.isEmpty()) continue
            summaries += "$seedSchema,$terrain,$routing,$column,${values.size},${fmt(values[values.size / 2])},${fmt(values[((values.size - 1) * .95).toInt()])},${fmt(values.first())},${fmt(values.last())}"
        }
        return summaries
    }

    private fun sampleValue(sample: Sample, column: String): Double? {
        return if (column == "used_heap_mb") sample.heapMb
            else if (column == "allocated_bytes") sample.allocated?.toDouble()
            else sample.stages[column]
    }

    private const val seedSchema = 1
    private fun ms(value: Long?) = value?.div(1e6) ?: Double.NaN
    private fun heapMb() = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576.0
    private fun allocatedBytes(bean: com.sun.management.ThreadMXBean?, enabled: Boolean): Long? = if (enabled && bean != null) bean.getThreadAllocatedBytes(Thread.currentThread().id) else null
    private fun diffBytes(a: Long?, b: Long?) = if (a != null && b != null) b - a else null
    private fun fmt(v: Double) = String.format(Locale.ROOT, "%.9g", v)
}

private data class AllocationMeter(val bean: com.sun.management.ThreadMXBean?, val available: Boolean)

private data class PerfArrays(val physicalHeight: FloatArray, val land: BooleanArray, val runoff: DoubleArray)
