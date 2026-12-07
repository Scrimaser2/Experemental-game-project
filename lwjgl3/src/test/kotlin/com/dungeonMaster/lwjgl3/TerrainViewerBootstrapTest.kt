package com.dungeonMaster.lwjgl3

import com.dungeonMaster.rendering.terrain.CpuTerrainMeshScheduler
import com.dungeonMaster.runtime.streaming.ChunkStreamingConfig
import com.dungeonMaster.runtime.streaming.ChunkStreamingManager
import com.dungeonMaster.spatial.ChunkConfig
import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ChunkMaterializer
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.spatial.ChunkContentRevision
import com.dungeonMaster.spatial.ChunkSpatialIdentity
import com.dungeonMaster.spatial.SpatialBounds
import com.dungeonMaster.spatial.WorldPosition
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TerrainViewerBootstrapTest {
    private fun runtime(config: TerrainViewerConfig, materializerOverride: ChunkMaterializer? = null): TerrainViewerRuntime {
        val materializer = object : ChunkMaterializer {
            override val config = ChunkConfig(chunkSizeM = config.spatial.chunkSizeM, sampleSpacingM = config.sampleSpacingM)
            override fun identityContext() = "bootstrap-test" to "bootstrap-config"
            override fun generate(key: ChunkKey): ExperimentalChunkSnapshot = error("not used by bootstrap lifecycle test")
        }
        return TerrainViewerRuntime(
            ChunkStreamingManager(materializerOverride ?: materializer, ChunkStreamingConfig(worldExtentM = config.spatial.worldExtentM,
                chunkSizeM = config.spatial.chunkSizeM, sampleSpacingM = config.sampleSpacingM, maximumPrefetchChunks = 0)),
            CpuTerrainMeshScheduler(config.cpuQueueCapacity, config.completionQueueCapacity, config.cpuOutstandingBytes),
            TerrainSurfaceConfig.forWorldSeed(config.seed), config
        )
    }

    private fun awaitIgnoringInterrupt(latch: CountDownLatch) {
        while (true) {
            try { latch.await(); return } catch (_: InterruptedException) { }
        }
    }

    @Test
    fun `default terrain surface seed follows configured world seed`() {
        val config = TerrainViewerConfig(seed = 17_321L)
        val ready = CountDownLatch(1)
        val receivedConfig = AtomicReference<TerrainSurfaceConfig?>()
        val bootstrap = TerrainViewerBootstrap(config = config, createRuntime = { surfaceConfig, cfg ->
            receivedConfig.set(surfaceConfig)
            runtime(cfg)
        })
        bootstrap.start({ it.close(); ready.countDown() }, { throw AssertionError("Bootstrap failed", it) })
        try {
            assertTrue(ready.await(3, TimeUnit.SECONDS))
            assertEquals(TerrainSurfaceConfig.forWorldSeed(config.seed), receivedConfig.get())
        } finally { bootstrap.close() }
    }

    @Test
    fun `delayed startup activates once and stationary ready callback is delivered`() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val ready = CountDownLatch(1)
        val failures = AtomicInteger()
        val config = TerrainViewerConfig()
        val bootstrap = TerrainViewerBootstrap(config = config, createRuntime = { _, cfg ->
            entered.countDown()
            awaitIgnoringInterrupt(release)
            runtime(cfg)
        })
        var received: TerrainViewerRuntime? = null
        bootstrap.start({ received = it; ready.countDown() }, { failures.incrementAndGet() })
        assertTrue(entered.await(3, TimeUnit.SECONDS))
        release.countDown()
        assertTrue(ready.await(3, TimeUnit.SECONDS))
        assertEquals(0, failures.get())
        assertNotNull(received)
        received?.close()
        bootstrap.close()
    }

    @Test
    fun `stationary observer receives first chunk only after delayed runtime publishes interest`() {
        val entered = CountDownLatch(1)
        val releaseBootstrap = CountDownLatch(1)
        val generationStarted = CountDownLatch(1)
        val ready = CountDownLatch(1)
        val cfg = TerrainViewerConfig(
            spatial = com.dungeonMaster.spatial.WorldSpatialConfig(worldExtentM = 100.0, chunkSizeM = 50),
            sampleSpacingM = 25,
            interestRadiusChunks = 0
        )
        val materializer = object : ChunkMaterializer {
            override val config = ChunkConfig(chunkSizeM = 50, sampleSpacingM = 25)
            override fun identityContext() = "stationary-world" to "stationary-config"
            override fun generate(key: ChunkKey): ExperimentalChunkSnapshot {
                generationStarted.countDown()
                val xs = doubleArrayOf(key.x * 50.0, key.x * 50.0 + 25.0, key.x * 50.0 + 50.0)
                val zs = doubleArrayOf(key.y * 50.0, key.y * 50.0 + 25.0, key.y * 50.0 + 50.0)
                val heights = DoubleArray(9) { 0.0 }
                val region = RegionId(0, 0)
                return ExperimentalChunkSnapshot(
                    ChunkSpatialIdentity("stationary-world", "stationary-config", key, partitionId = "square:50m@0,0"),
                    SpatialBounds(xs.first(), zs.first(), xs.last(), zs.last()), listOf(region), emptyList(),
                    mapOf(region to "PASS"), 25, heights, heights, 3, 3, xs, zs, List(9) { region },
                    List(9) { "PASS" }, emptyList(), emptyList(), emptyList(),
                    ChunkContentRevision("stationary-fixture", emptyList(), "stable")
                )
            }
        }
        val bootstrap = TerrainViewerBootstrap(config = cfg, createRuntime = { _, config ->
            entered.countDown()
            awaitIgnoringInterrupt(releaseBootstrap)
            runtime(config, materializer)
        })
        val runtimeRef = AtomicReference<TerrainViewerRuntime?>()
        val interest = SpatialInterestController(cfg.spatial, cfg.interestRadiusChunks)
        val stationaryPosition = WorldPosition(25.0, 25.0)
        bootstrap.start({ active ->
            runtimeRef.set(active)
            interest.publishIfChanged(stationaryPosition) { id, value -> active.streaming.updateInterest(id, value) }
            ready.countDown()
        }, { throw AssertionError("Bootstrap failed", it) })

        try {
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            // Application updates during bootstrap have no runtime to publish into.
            repeat(4) { runtimeRef.get()?.let { active ->
                interest.publishIfChanged(stationaryPosition) { id, value -> active.streaming.updateInterest(id, value) }
            } }
            assertNull(runtimeRef.get())
            releaseBootstrap.countDown()
            assertTrue(ready.await(3, TimeUnit.SECONDS))
            val active = requireNotNull(runtimeRef.get())
            assertTrue(generationStarted.await(3, TimeUnit.SECONDS))

            repeat(4) {
                interest.publishIfChanged(stationaryPosition) { id, value -> active.streaming.updateInterest(id, value) }
                active.streaming.update()
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            while (active.streaming.activeChunks().isEmpty() && System.nanoTime() < deadline) {
                active.streaming.update()
                Thread.yield()
            }
            assertEquals(1, active.streaming.activeChunks().size, active.streaming.lifecycle().toString())
            assertEquals(ChunkKey(0, 0), active.streaming.activeChunks().single().identity.key)
        } finally {
            releaseBootstrap.countDown()
            runtimeRef.get()?.close()
            bootstrap.close()
        }
    }

    @Test
    fun `runtime replacement republishes the same center and retires the previous runtime`() {
        val cfg = TerrainViewerConfig(
            spatial = com.dungeonMaster.spatial.WorldSpatialConfig(worldExtentM = 100.0, chunkSizeM = 50),
            sampleSpacingM = 25,
            interestRadiusChunks = 0
        )
        val controller = SpatialInterestController(cfg.spatial, cfg.interestRadiusChunks)
        val position = WorldPosition(25.0, 25.0)
        val activation = TerrainViewerRuntimeActivation<TerrainViewerRuntime>(controller::invalidate) { active ->
            assertTrue(controller.publishIfChanged(position) { id, interest -> active.streaming.updateInterest(id, interest) })
        }
        val first = runtime(cfg)
        val replacement = runtime(cfg)

        try {
            activation.activate(first)
            assertEquals(1, first.streaming.lifecycle().size)
            activation.activate(replacement)
            assertTrue(first.meshScheduler.awaitWorkerTermination(3, TimeUnit.SECONDS))
            assertEquals(1, replacement.streaming.lifecycle().size)
            assertTrue(replacement.streaming.lifecycle().single().key.chunk == ChunkKey(0, 0))
        } finally {
            activation.close()
        }
        assertTrue(replacement.meshScheduler.awaitWorkerTermination(3, TimeUnit.SECONDS))
    }

    @Test
    fun `dispose before delayed bootstrap completion closes late runtime and never activates it`() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val created = CountDownLatch(1)
        val readyCalls = AtomicInteger()
        val failureCalls = AtomicInteger()
        val lateRuntime = AtomicReference<TerrainViewerRuntime?>()
        val bootstrap = TerrainViewerBootstrap(createRuntime = { _, config ->
            entered.countDown()
            awaitIgnoringInterrupt(release)
            runtime(config).also { lateRuntime.set(it); created.countDown() }
        })
        bootstrap.start({ readyCalls.incrementAndGet(); it.close() }, { failureCalls.incrementAndGet() })
        assertTrue(entered.await(3, TimeUnit.SECONDS))
        bootstrap.close()
        release.countDown()
        assertTrue(created.await(3, TimeUnit.SECONDS))
        // Worker termination proves the bootstrap closed the late runtime; delivery remains suppressed.
        assertTrue(lateRuntime.get()!!.meshScheduler.awaitWorkerTermination(3, TimeUnit.SECONDS))
        assertEquals(0, readyCalls.get())
        assertEquals(0, failureCalls.get())
    }

    @Test
    fun `initialization failure is reported once while active`() {
        val reported = CountDownLatch(1)
        val count = AtomicInteger()
        val bootstrap = TerrainViewerBootstrap(createRuntime = { _, _ -> throw IllegalStateException("fixture failure") })
        bootstrap.start({ it.close() }, { if (it.message == "fixture failure") count.incrementAndGet(); reported.countDown() })
        assertTrue(reported.await(3, TimeUnit.SECONDS))
        assertEquals(1, count.get())
        bootstrap.close()
    }
}
