package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.DInfinityFlowRouter
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale

/** FLOW_ONLY scaling experiment using independently generated terrain at each requested resolution. */
object TerrainFlowScalingResearch {
    private val sizes = listOf(175, 350, 700)
    private const val SEED = 24301L
    private const val CELL_M = 2_000.0
    private const val ELEVATION_M = 3_500.0
    private const val WARMUPS = 5
    private const val REPEATS = 20

    @JvmStatic fun main(args: Array<String>) {
        val outArg = args.firstOrNull { it.startsWith("--out=") }?.substringAfter('=') ?: "research/build/artifacts/flow-phase-2c1/scaling"
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")
        val out = File(root, outArg).canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite scaling output: $out" }
        out.mkdirs()
        val allocationBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val allocationAvailable = allocationBean?.isThreadAllocatedMemorySupported == true
        if (allocationAvailable && allocationBean?.isThreadAllocatedMemoryEnabled == false) runCatching { allocationBean.isThreadAllocatedMemoryEnabled = true }
        val rows = ArrayList<String>()
        for (size in sizes) {
            val fields = NoiseFields.generate(size, WorldSeed(SEED), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, 1f)
            val hydrology = HydrologyResolver.resolve(fields)
            val land = BooleanArray(size * size) { fields.landMask[it / size][it % size] }
            val physicalHeight = FloatArray(size * size) { i -> fields.height[i / size][i % size] }
            val rank = flatRank(size, physicalHeight, land)
            val runoff = DoubleArray(size * size) { hydrology.localRunoffM3PerYear[it].toDouble() }
            repeat(WARMUPS) {
                val warm = DInfinityFlowRouter.route(size, physicalHeight, land, rank, CELL_M, ELEVATION_M)
                DInfinityFlowRouter.accumulate(warm, runoff)
            }
            var graph = DInfinityFlowRouter.route(size, physicalHeight, land, rank, CELL_M, ELEVATION_M)
            val routeMs = DoubleArray(REPEATS); val routeAllocated = DoubleArray(REPEATS)
            repeat(REPEATS) { r ->
                val before = allocatedBytes(allocationBean, allocationAvailable)
                val t = System.nanoTime(); graph = DInfinityFlowRouter.route(size, physicalHeight, land, rank, CELL_M, ELEVATION_M)
                routeMs[r] = (System.nanoTime() - t) / 1e6
                routeAllocated[r] = (allocatedBytes(allocationBean, allocationAvailable) - before).toDouble()
            }
            repeat(WARMUPS) { DInfinityFlowRouter.accumulate(graph, runoff) }
            val accumulationMs = DoubleArray(REPEATS); val accumulationAllocated = DoubleArray(REPEATS)
            repeat(REPEATS) { r ->
                val before = allocatedBytes(allocationBean, allocationAvailable)
                val t = System.nanoTime(); val acc = DInfinityFlowRouter.accumulate(graph, runoff)
                accumulationMs[r] = (System.nanoTime() - t) / 1e6
                check(acc.flowBalance.conservationResidualM3PerYear.isFinite())
                accumulationAllocated[r] = (allocatedBytes(allocationBean, allocationAvailable) - before).toDouble()
            }
            rows += "$size,${size * size},${fmt(median(routeMs))},${fmt(percentile(routeMs, .95))},${fmt(median(accumulationMs))},${fmt(percentile(accumulationMs, .95))},${fmt(median(routeAllocated))},${fmt(median(accumulationAllocated))},${fmt(heapMb())},${graph.flows.size}"
        }
        File(out, "benchmark-scaling.csv").writeText("resolution,cells,route_median_ms,route_p95_ms,accumulation_median_ms,accumulation_p95_ms,route_allocated_bytes_per_run,accumulation_allocated_bytes_per_run,used_heap_mb,flow_records\n" + rows.joinToString("\n") + "\n")
        File(out, "manifest.json").writeText("""{"schemaVersion":1,"status":"FLOW_ONLY","seed":$SEED,"terrain":"VALUE_PRODUCTION generated independently per resolution","resolutions":${sizes.joinToString(prefix="[", postfix="]")},"warmups":$WARMUPS,"repeats":$REPEATS,"allocatedBytesAvailable":$allocationAvailable,"cellSizeMeters":$CELL_M,"elevationRangeMeters":$ELEVATION_M,"heightInput":"physical DEM, not Priority-Flood filled","note":"Resolution microbenchmark only; no lake-aware processing or production resolution change."}""")
        println("FLOW_ONLY scaling experiment completed: $out")
    }

    private fun flatRank(size: Int, height: FloatArray, land: BooleanArray): IntArray {
        val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size); val q = IntArray(height.size)
        val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        for (start in height.indices) {
            if (!land[start] || seen[start]) continue
            var head = 0; var tail = 0; val outlets = ArrayList<Int>(); q[tail++] = start; seen[start] = true
            while (head < tail) {
                val i = q[head++]; val x = i % size; val y = i / size
                var outlet = x == 0 || y == 0 || x == size - 1 || y == size - 1
                for (d in 0..7) {
                    val nx = x + dx[d]; val ny = y + dy[d]; if (nx !in 0 until size || ny !in 0 until size) continue
                    val j = ny * size + nx
                    if (!land[j] || height[j] < height[i]) outlet = true
                    if (land[j] && !seen[j] && height[j] == height[start]) { seen[j] = true; q[tail++] = j }
                }
                if (outlet) outlets += i
            }
            head = 0; tail = 0
            for (i in outlets) { rank[i] = 0; q[tail++] = i }
            while (head < tail) {
                val i = q[head++]; val x = i % size; val y = i / size
                for (d in 0..7) {
                    val nx = x + dx[d]; val ny = y + dy[d]; if (nx !in 0 until size || ny !in 0 until size) continue
                    val j = ny * size + nx
                    if (land[j] && height[j] == height[i] && rank[j] < 0) { rank[j] = rank[i] + 1; q[tail++] = j }
                }
            }
        }
        return rank
    }
    private fun allocatedBytes(bean: com.sun.management.ThreadMXBean?, enabled: Boolean) = if (enabled && bean != null) bean.getThreadAllocatedBytes(Thread.currentThread().id) else 0L
    private fun heapMb() = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576.0
    private fun median(a: DoubleArray) = a.sortedArray()[a.size / 2]
    private fun percentile(a: DoubleArray, p: Double) = a.sortedArray()[((a.size - 1) * p).toInt()]
    private fun fmt(x: Double) = String.format(Locale.ROOT, "%.9g", x)
}
