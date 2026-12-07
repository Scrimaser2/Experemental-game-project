package com.dungeonMaster.lwjgl3

import com.dungeonMaster.runtime.streaming.ChunkStreamingConfig
import com.dungeonMaster.runtime.streaming.ChunkStreamingManager
import com.dungeonMaster.spatial.ChunkConfig
import com.dungeonMaster.spatial.ExperimentalChunkGenerator
import com.dungeonMaster.spatial.L1SpatialContract
import com.dungeonMaster.runtime.terrain.CachedRegionalTerrainProvider
import com.dungeonMaster.rendering.terrain.CpuTerrainMeshScheduler
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import java.util.concurrent.atomic.AtomicBoolean

internal class TerrainViewerRuntime(
    val streaming: ChunkStreamingManager,
    val meshScheduler: CpuTerrainMeshScheduler,
    val terrainSurfaceConfig: TerrainSurfaceConfig,
    val config: TerrainViewerConfig
) : AutoCloseable {
    private val closed = AtomicBoolean()
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        streaming.close()
        meshScheduler.close()
    }
}

/** Desktop composition root for the opt-in terrain viewer's immutable world context and streaming runtime. */
internal class TerrainViewerBootstrap(
    private val config: TerrainViewerConfig = TerrainViewerConfig(),
    private val terrainSurfaceConfig: TerrainSurfaceConfig = TerrainSurfaceConfig.forWorldSeed(config.seed),
    private val createRuntime: (TerrainSurfaceConfig, TerrainViewerConfig) -> TerrainViewerRuntime = ::createTerrainViewerRuntime
) : AutoCloseable {
    @Volatile private var closed = false
    @Volatile private var worker: Thread? = null

    fun start(onReady: (TerrainViewerRuntime) -> Unit, onFailure: (Throwable) -> Unit) {
        check(worker == null) { "Terrain viewer bootstrap already started" }
        worker = Thread({
            try {
                val runtime = createRuntime(terrainSurfaceConfig, config)
                if (closed) runtime.close() else onReady(runtime)
            } catch (failure: Throwable) {
                if (!closed) onFailure(failure)
            }
        }, "terrain-viewer-bootstrap").apply { isDaemon = true; start() }
    }

    override fun close() {
        closed = true
        worker?.interrupt()
    }

    private companion object {
        fun createTerrainViewerRuntime(surfaceConfig: TerrainSurfaceConfig, config: TerrainViewerConfig): TerrainViewerRuntime {
            val provider = CachedRegionalTerrainProvider(seed = config.seed, mapSize = config.providerMapSize, cacheCapacity = 8)
            val contract = L1SpatialContract(provider, "seed:${config.seed}", "regional-terrain-v1|${config.spatial.chunkSizeM}m")
            val generator = ExperimentalChunkGenerator(contract,
                ChunkConfig(chunkSizeM = config.spatial.chunkSizeM, sampleSpacingM = config.sampleSpacingM, algorithmVersion = "experimental-l2-v3",
                    constraintInfluenceRadiusM = surfaceConfig.featureAttenuationRadiusM))
            val streaming = ChunkStreamingManager(generator, ChunkStreamingConfig(worldExtentM = config.spatial.worldExtentM,
                chunkSizeM = config.spatial.chunkSizeM, sampleSpacingM = config.sampleSpacingM,
                maximumActiveChunks = config.maximumActiveChunks, maximumPrefetchChunks = 0, maximumQueuedRequests = config.maximumQueuedRequests,
                generationRevision = "experimental-l2-v3"))
            return TerrainViewerRuntime(streaming, CpuTerrainMeshScheduler(config.cpuQueueCapacity,
                config.completionQueueCapacity, config.cpuOutstandingBytes), surfaceConfig, config)
        }
    }
}
