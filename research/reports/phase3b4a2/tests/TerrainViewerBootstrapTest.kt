package com.dungeonMaster.lwjgl3

import com.dungeonMaster.rendering.terrain.CpuTerrainMeshScheduler
import com.dungeonMaster.runtime.streaming.ChunkStreamingConfig
import com.dungeonMaster.runtime.streaming.ChunkStreamingManager
import com.dungeonMaster.spatial.ChunkConfig
import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ChunkMaterializer
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class TerrainViewerBootstrapTest {
    private fun runtime(config: TerrainViewerConfig): TerrainViewerRuntime {
        val materializer = object : ChunkMaterializer {
            override val config = ChunkConfig(chunkSizeM = config.spatial.chunkSizeM, sampleSpacingM = config.sampleSpacingM)
            override fun identityContext() = "bootstrap-test" to "bootstrap-config"
            override fun generate(key: ChunkKey): ExperimentalChunkSnapshot = error("not used by bootstrap lifecycle test")
        }
        return TerrainViewerRuntime(
            ChunkStreamingManager(materializer, ChunkStreamingConfig(worldExtentM = config.spatial.worldExtentM,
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
