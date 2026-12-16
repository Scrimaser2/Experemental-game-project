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

    private class FlatRankWorkspace(val size: Int, val height: FloatArray, val land: BooleanArray) {
        val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size); val q = IntArray(height.size)
        val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        var head = 0; var tail = 0
    }

    private fun flatRank(size: Int, height: FloatArray, land: BooleanArray): IntArray {
        val workspace = FlatRankWorkspace(size, height, land)
        for (start in height.indices) {
            processComponent(workspace, start)
        }
        return workspace.rank
    }

    private fun processComponent(workspace: FlatRankWorkspace, start: Int) {
        if (!workspace.land[start] || workspace.seen[start]) return
        val outlets = collectOutlets(workspace, start)
        if (outlets.isEmpty()) return
        assignRanks(workspace, outlets)
    }

    private fun collectOutlets(workspace: FlatRankWorkspace, start: Int): ArrayList<Int> {
        val outlets = ArrayList<Int>()
        workspace.head = 0; workspace.tail = 0
        workspace.q[workspace.tail++] = start; workspace.seen[start] = true
        while (workspace.head < workspace.tail) {
            val i = workspace.q[workspace.head++]; val x = i % workspace.size; val y = i / workspace.size
            var outlet = isBorderCell(x, y, workspace.size)
            for (d in 0..7) {
                val nx = x + workspace.dx[d]; val ny = y + workspace.dy[d]
                if (nx !in 0 until workspace.size || ny !in 0 until workspace.size) continue
                val j = ny * workspace.size + nx
                if (visitOutletNeighbor(workspace, i, j, start)) outlet = true
            }
            if (outlet) outlets += i
        }
        return outlets
    }

    private fun visitOutletNeighbor(workspace: FlatRankWorkspace, i: Int, j: Int, start: Int): Boolean {
        var outlet = false
        if (!workspace.land[j] || workspace.height[j] < workspace.height[i]) outlet = true
        if (workspace.land[j] && !workspace.seen[j] && workspace.height[j] == workspace.height[start]) {
            workspace.seen[j] = true; workspace.q[workspace.tail++] = j
        }
        return outlet
    }

    private fun assignRanks(workspace: FlatRankWorkspace, outlets: ArrayList<Int>) {
        workspace.head = 0; workspace.tail = 0
        for (i in outlets) { workspace.rank[i] = 0; workspace.q[workspace.tail++] = i }
        while (workspace.head < workspace.tail) {
            val i = workspace.q[workspace.head++]; val x = i % workspace.size; val y = i / workspace.size
            for (d in 0..7) {
                val nx = x + workspace.dx[d]; val ny = y + workspace.dy[d]
                if (nx !in 0 until workspace.size || ny !in 0 until workspace.size) continue
                val j = ny * workspace.size + nx
                visitRankNeighbor(workspace, i, j)
            }
        }
    }

    private fun visitRankNeighbor(workspace: FlatRankWorkspace, i: Int, j: Int) {
        if (workspace.land[j] && workspace.height[j] == workspace.height[i] && workspace.rank[j] < 0) {
            workspace.rank[j] = workspace.rank[i] + 1; workspace.q[workspace.tail++] = j
        }
    }

    private fun isBorderCell(x: Int, y: Int, size: Int): Boolean {
        return x == 0 || y == 0 || x == size - 1 || y == size - 1
    }
    private fun allocatedBytes(bean: com.sun.management.ThreadMXBean?, enabled: Boolean) = if (enabled && bean != null) bean.getThreadAllocatedBytes(Thread.currentThread().id) else 0L
    private fun heapMb() = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576.0
    private fun median(a: DoubleArray) = a.sortedArray()[a.size / 2]
    private fun percentile(a: DoubleArray, p: Double) = a.sortedArray()[((a.size - 1) * p).toInt()]
    private fun fmt(x: Double) = String.format(Locale.ROOT, "%.9g", x)
}
