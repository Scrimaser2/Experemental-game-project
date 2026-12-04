package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.rendering.terrain.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class TerrainMeshLifecycleTest {
    private class Handle : AutoCloseable {
        var closed = false
        override fun close() { check(!closed); closed = true }
    }

    private fun snapshot(): ExperimentalChunkSnapshot {
        val coords = doubleArrayOf(0.0, 25.0, 50.0)
        val elevations = DoubleArray(9) { index -> coords[index % 3] * .1 + coords[index / 3] * .2 }
        return ExperimentalChunkSnapshot(
            ChunkSpatialIdentity("lifecycle-world", "lifecycle-config", ChunkKey(0, 0)),
            SpatialBounds(0.0, 0.0, 50.0, 50.0), listOf(RegionId(0, 0)), emptyList(),
            mapOf(RegionId(0, 0) to "PASS"), 25, elevations, elevations, 3, 3, coords, coords,
            List(9) { RegionId(0, 0) }, List(9) { "PASS" }, emptyList(), emptyList(), emptyList(),
            ChunkContentRevision("lifecycle", emptyList(), "stable")
        )
    }

    private fun config() = TerrainViewerConfig(
        spatial = WorldSpatialConfig(worldExtentM = 1_000.0, chunkSizeM = 50),
        sampleSpacingM = 25,
        mediumLodDistanceM = 50.0,
        farLodDistanceM = 100.0,
        cpuQueueCapacity = 4,
        completionQueueCapacity = 4,
        uploadQueueCapacity = 4
    )

    private fun awaitCondition(description: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (System.nanoTime() < deadline) {
            if (condition()) return
            Thread.yield()
        }
        throw AssertionError("Timed out waiting for " + description)
    }

    @Test
    fun rapidLodOscillationReusesSnapshotAndLeavesOneCurrentGpuResource() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        var position = WorldPosition(25.0, 25.0)
        val manager = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(8, 8L * 1024 * 1024))
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4)
        val lifecycle = TerrainMeshLifecycle(cfg, manager, surfaces) { position }
        lifecycle.attachScheduler(scheduler)

        fun publish(lod: RenderLod) {
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            awaitCondition("CPU completion for " + lod) { scheduler.completionQueueSize() > 0 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            lifecycle.uploadFrame()
            assertEquals(lod, lifecycle.requestedResources.getValue(source.identity.key).lod)
        }

        try {
            publish(RenderLod.NEAR)
            position = WorldPosition(100.0, 25.0)
            publish(RenderLod.MEDIUM)
            position = WorldPosition(200.0, 25.0)
            publish(RenderLod.FAR)
            position = WorldPosition(25.0, 25.0)
            publish(RenderLod.NEAR)

            assertEquals(1, manager.residentCount)
            assertEquals(3L, manager.disposalCount)
            assertEquals(source.identity, manager.snapshot().single().data.identity)
        } finally {
            scheduler.close()
            manager.close()
        }
    }

    @Test
    fun teleportInvalidatesQueuedOldEpochAndOnlyFarCandidateBecomesResident() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        val startedOld = CountDownLatch(1)
        val releaseOld = CountDownLatch(1)
        val builtFar = CountDownLatch(1)
        val builds = AtomicInteger()
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4, build = { snap, lod, surface ->
            if (builds.incrementAndGet() == 1) {
                startedOld.countDown()
                while (true) {
                    try { releaseOld.await(); break } catch (_: InterruptedException) { }
                }
            } else if (lod == RenderLod.FAR) builtFar.countDown()
            TerrainMeshBuilder.build(snap, lod, surface)
        })
        val manager = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(4, 4L * 1024 * 1024))
        var position = WorldPosition(25.0, 25.0)
        val lifecycle = TerrainMeshLifecycle(cfg, manager, surfaces) { position }
        lifecycle.attachScheduler(scheduler)
        try {
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertTrue(startedOld.await(3, TimeUnit.SECONDS))
            val obsolete = lifecycle.requestedResources.getValue(source.identity.key)
            position = WorldPosition(250.0, 25.0)
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            val current = lifecycle.requestedResources.getValue(source.identity.key)
            assertEquals(RenderLod.FAR, current.lod)
            assertNotEquals(obsolete, current)

            releaseOld.countDown()
            assertTrue(builtFar.await(3, TimeUnit.SECONDS))
            awaitCondition("both old and current CPU completions") { scheduler.completionQueueSize() == 2 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertEquals(1, lifecycle.uploadQueueSize)
            lifecycle.uploadFrame()

            assertEquals(current, manager.snapshot().single().key)
            assertEquals(1, manager.residentCount)
            assertTrue(builds.get() >= 2)
        } finally {
            releaseOld.countDown()
            scheduler.close()
            manager.close()
        }
    }
}
