package com.dungeonMaster.terrainresearch

import com.dungeonMaster.rendering.terrain.CpuTerrainMeshScheduler
import com.dungeonMaster.rendering.terrain.RenderLod
import com.dungeonMaster.rendering.terrain.RenderLodSelector
import com.dungeonMaster.rendering.terrain.TerrainMeshBuilder
import com.dungeonMaster.rendering.terrain.TerrainMeshRequestKey
import com.dungeonMaster.rendering.terrain.TerrainMeshBuildResult
import com.dungeonMaster.rendering.terrain.TerrainGpuBudget
import com.dungeonMaster.rendering.terrain.TerrainGpuDevice
import com.dungeonMaster.rendering.terrain.TerrainGpuResourceManager
import com.dungeonMaster.rendering.terrain.TerrainGpuAdmission
import com.dungeonMaster.rendering.terrain.cameraRelativePosition
import com.dungeonMaster.runtime.terrain.CachedRegionalTerrainProvider
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.ReconstructedGameplayTerrainSurface
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.TimeUnit
import kotlin.system.measureNanoTime

/** Small repeatable CPU-only renderer workload; output is isolated under research/build/artifacts. */
object TerrainRendererMicrobenchmark {
    private data class Measurement(val metric: String, val sample: Int, val nanos: Long, val bytes: Long, val operations: Int)
    private val measurements = ArrayList<Measurement>()
    private val metadata = ArrayList<String>()
    @Volatile private var sink = 0.0

    @JvmStatic fun main(args: Array<String>) {
        val warmups = args.getOrNull(0)?.toInt() ?: 10
        val samples = args.getOrNull(1)?.toInt() ?: 15
        require(warmups >= 0 && samples >= 5)
        val snapshot = createSnapshot()
        val surface = ReconstructedGameplayTerrainSurface(snapshot)
        benchmarkMesh(snapshot, surface, warmups, samples)
        benchmarkQueries(surface, snapshot.bounds, warmups, samples)
        benchmarkCoordination(warmups, samples)
        benchmarkScheduler(snapshot, surface, warmups, samples)
        benchmarkGpuAdmission(snapshot, surface, warmups, samples)
        writeResults(warmups, samples)
    }

    private fun createSnapshot(): ExperimentalChunkSnapshot {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 2)
        val contract = L1SpatialContract(provider, "phase3b4a2-bench", "small-procedural-context")
        val generator = ExperimentalChunkGenerator(contract, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 5))
        return generator.generate(ChunkKey(4, 4))
    }

    private fun benchmarkMesh(snapshot: ExperimentalChunkSnapshot, surface: ReconstructedGameplayTerrainSurface,
                              warmups: Int, samples: Int) {
        for (lod in RenderLod.entries) {
            repeat(warmups) { repeat(10) { sink += TerrainMeshBuilder.build(snapshot, lod, surface).estimatedBytes } }
            repeat(samples) { sample ->
                recordBatch("mesh_" + lod.name.lowercase(), sample + 1, 10) {
                    sink += TerrainMeshBuilder.build(snapshot, lod, surface).estimatedBytes
                }
            }
        }
    }

    private fun benchmarkQueries(surface: ReconstructedGameplayTerrainSurface, bounds: SpatialBounds,
                                 warmups: Int, samples: Int) {
        val points = List(256) { i ->
            WorldPosition(bounds.minX + (i % 16) * 10.0, bounds.minY + (i / 16) * 10.0)
        }
        repeat(warmups) { queryPoints(surface, points) }
        repeat(samples) { sample ->
            recordBatch("surface_query", sample + 1, points.size) { queryPoints(surface, points) }
        }
    }

    private fun queryPoints(surface: ReconstructedGameplayTerrainSurface, points: List<WorldPosition>) {
        points.forEach { point -> sink += surface.sampleHeight(point).elevationM ?: 0.0 }
    }

    private fun benchmarkCoordination(warmups: Int, samples: Int) {
        val selector = RenderLodSelector(450.0, 900.0)
        val camera = WorldPosition(20_000.0, 20_000.0)
        val positions = List(128) { i -> WorldPosition(i * 83.0, i * 41.0) }
        val run = {
            positions.forEach { world ->
                val lod = selector.select(kotlin.math.hypot(world.xMeters - camera.xMeters, world.yMeters - camera.yMeters))
                sink += cameraRelativePosition(world, camera, lod.stride.toDouble())[1]
            }
        }
        repeat(warmups) { run() }
        repeat(samples) { sample -> recordBatch("render_coordination", sample + 1, positions.size, run) }
    }

    private fun benchmarkScheduler(snapshot: ExperimentalChunkSnapshot, surface: ReconstructedGameplayTerrainSurface,
                                  warmups: Int, samples: Int) {
        CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 2).use { scheduler ->
            val key = TerrainMeshRequestKey(snapshot.identity.key, RenderLod.MEDIUM,
                "bench:" + snapshot.contentRevision.fingerprint)
            repeat(warmups) { schedulerOperation(scheduler, key, it.toLong(), snapshot, surface) }
            repeat(samples) { sample ->
                val beforeBytes = allocatedBytes()
                val started = System.nanoTime()
                val submitted = scheduler.submit(key, (warmups + sample).toLong(), snapshot, surface)
                check(submitted)
                val submitNanos = System.nanoTime() - started
                val result = awaitCompletion(scheduler)
                measurements += Measurement("scheduler_submit", sample + 1, submitNanos, allocatedDelta(beforeBytes), 1)
                measurements += Measurement("scheduler_completion", sample + 1, result.completedNanos - started, 0L, 1)
                measurements += Measurement("scheduler_reported_queue_wait", sample + 1, result.queueWaitNanos, 0L, 1)
                measurements += Measurement("scheduler_mesh_build", sample + 1, result.buildNanos, 0L, 1)
                check(result.data != null)
                scheduler.release(key)
            }
        }
    }

    private class BenchmarkGpuHandle : AutoCloseable {
        override fun close() = Unit
    }

    /** Measures the live resource owner's admission/accounting path without initializing a GL context. */
    private fun benchmarkGpuAdmission(snapshot: ExperimentalChunkSnapshot, surface: ReconstructedGameplayTerrainSurface,
                                      warmups: Int, samples: Int) {
        val data = TerrainMeshBuilder.build(snapshot, RenderLod.NEAR, surface)
        var residentHighWater = 0
        var reservedHighWater = 0
        var estimatedByteHighWater = 0L
        val operations = 256
        val keys = List(operations) { index ->
            TerrainMeshRequestKey(ChunkKey(index.toLong(), 0), RenderLod.NEAR, "admission-$index")
        }
        val createManager = {
            lateinit var manager: TerrainGpuResourceManager<BenchmarkGpuHandle>
            manager = TerrainGpuResourceManager(
                TerrainGpuDevice {
                    residentHighWater = maxOf(residentHighWater, manager.residentCount)
                    reservedHighWater = maxOf(reservedHighWater, manager.reservedCount)
                    estimatedByteHighWater = maxOf(estimatedByteHighWater,
                        manager.estimatedResidentBytes + manager.estimatedReservedBytes)
                    BenchmarkGpuHandle()
                },
                TerrainGpuBudget(maxResources = 128, maxEstimatedBytes = 64L * 1024 * 1024)
            )
            manager
        }
        fun uploadBatch(manager: TerrainGpuResourceManager<BenchmarkGpuHandle>) {
            keys.forEach { key ->
                check(manager.upload(key, data, evictable = { true }) == TerrainGpuAdmission.ADMITTED)
                sink += manager.residentCount
            }
        }
        repeat(warmups) { createManager().use { uploadBatch(it) } }
        repeat(samples) { sample ->
            val manager = createManager()
            val beforeBytes = allocatedBytes()
            val nanos = measureNanoTime { uploadBatch(manager) }
            measurements += Measurement("gpu_admission_accounting", sample + 1, nanos,
                allocatedDelta(beforeBytes), operations)
            manager.close()
        }
        metadata += "# gpu_admission_high_water_resident=$residentHighWater"
        metadata += "# gpu_admission_high_water_reserved=$reservedHighWater"
        metadata += "# gpu_admission_high_water_estimated_bytes=$estimatedByteHighWater"
        check(residentHighWater + reservedHighWater <= 128)
        check(estimatedByteHighWater <= 64L * 1024 * 1024)
    }

    private fun schedulerOperation(scheduler: CpuTerrainMeshScheduler, key: TerrainMeshRequestKey, epoch: Long,
                                   snapshot: ExperimentalChunkSnapshot, surface: ReconstructedGameplayTerrainSurface) {
        check(scheduler.submit(key, epoch, snapshot, surface))
        check(awaitCompletion(scheduler).data != null)
        scheduler.release(key)
    }

    private fun awaitCompletion(scheduler: CpuTerrainMeshScheduler): TerrainMeshBuildResult {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            scheduler.pollCompleted()?.let { return it }
            Thread.yield()
        }
        error("mesh completion timed out")
    }

    private fun recordBatch(metric: String, sample: Int, operations: Int, block: () -> Unit) {
        val before = allocatedBytes()
        val nanos = measureNanoTime { repeat(operations) { block() } }
        measurements += Measurement(metric, sample, nanos, allocatedDelta(before), operations)
    }

    private fun allocatedBytes(): Long {
        val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean ?: return -1L
        if (!bean.isThreadAllocatedMemoryEnabled) bean.isThreadAllocatedMemoryEnabled = true
        return bean.getThreadAllocatedBytes(Thread.currentThread().id)
    }

    private fun allocatedDelta(before: Long): Long = if (before < 0L) -1L else (allocatedBytes() - before).coerceAtLeast(0L)

    private fun writeResults(warmups: Int, samples: Int) {
        val path: Path = Paths.get("research/build/artifacts/phase3b4a2-renderer-microbenchmark.csv")
        Files.createDirectories(path.parent)
        val header = listOf(
            "# revision=" + System.getProperty("renderer.revision", "unspecified"),
            "# java=" + System.getProperty("java.version"),
            "# vm=" + System.getProperty("java.vm.name"),
            "# os=" + System.getProperty("os.name") + " " + System.getProperty("os.arch"),
            "# warmups=" + warmups + ",samples=" + samples,
            "metric,sample,nanos_per_operation,allocated_bytes_per_operation,operations"
        )
        val rows = measurements.map { item ->
            item.metric + "," + item.sample + "," + item.nanos / item.operations + "," +
                (if (item.bytes < 0L) -1 else item.bytes / item.operations) + "," + item.operations
        }
        Files.write(path, (header + metadata + rows).joinToString(System.lineSeparator()).toByteArray())
        println("Wrote " + measurements.size + " samples to " + path + "; sink=" + sink)
    }
}
