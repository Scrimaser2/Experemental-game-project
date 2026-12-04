package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import java.util.ArrayDeque
import kotlin.math.*

/** Experimental 3D terrain consumer. It is intentionally separate from production launchers. */
object TerrainViewerLauncher {
    @JvmStatic fun main(args: Array<String>) {
        if (StartupHelper.startNewJvmIfRequired()) return
        Lwjgl3Application(TerrainViewerGame(), Lwjgl3ApplicationConfiguration().apply {
            setTitle("Phase 3B.4a.2 Terrain Surface Viewer")
            setWindowedMode(1440, 900)
            useVsync(true)
            setForegroundFPS(60)
        })
    }
}

private class TerrainViewerGame : Game() { override fun create() { setScreen(TerrainViewerScreen()) } }

private class TerrainViewerScreen : ScreenAdapter() {
    private val viewerConfig = TerrainViewerConfig()
    private val camera = PerspectiveCamera(55f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
    private val cameraController = TerrainViewerCameraController()
    private val worldX get() = cameraController.worldX
    private val worldZ get() = cameraController.worldZ
    private val cameraHeight get() = cameraController.cameraHeight
    private val absoluteElevationMode get() = cameraController.absoluteElevationMode
    private val groundElevationM get() = cameraController.groundElevationM
    private val groundLoadedForPosition get() = cameraController.groundLoadedForPosition
    private val spatialConfig get() = runtime?.config?.spatial ?: viewerConfig.spatial
    private lateinit var shader: ShaderProgram
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private lateinit var lines: ShapeRenderer
    private lateinit var overlayRenderer: TerrainOverlayRenderer
    private val terrainRenderer = TerrainRenderer()
    private lateinit var graphicsThread: Thread
    private var manager: ChunkStreamingManager? = null
    private var runtime: TerrainViewerRuntime? = null
    private var bootstrap: TerrainViewerBootstrap? = null
    @Volatile private var startup = "Bootstrapping procedural world…"
    @Volatile private var disposed = false
    private var cullingEnabled = true
    private var meshScheduler: CpuTerrainMeshScheduler? = null
    private lateinit var gpuResources: TerrainGpuResourceManager<GpuTerrain>
    private lateinit var meshLifecycle: TerrainMeshLifecycle
    private val interestPublication = InterestPublicationTracker()
    private val terrainSurfaces = TerrainSurfaceRegistry()
    private val frameTimes = ArrayDeque<Float>()
    private var lastFrameTime = 0f
    private var firstTerrainVisibleMs: Double? = null
    private val viewerStartedNanos = System.nanoTime()
    private var visible = 0
    private var culled = 0
    private var activeSnapshots: List<ExperimentalChunkSnapshot> = emptyList()
    private val centerInterest = InterestSourceId("terrain-viewer-camera")

    override fun show() {
        ShaderProgram.pedantic = false
        shader = ShaderProgram(TerrainShaderSources.vertex, TerrainShaderSources.fragment)
        check(shader.isCompiled) { "Terrain shader compilation failed: ${shader.log}" }
        batch = SpriteBatch(); font = BitmapFont(); lines = ShapeRenderer()
        overlayRenderer = TerrainOverlayRenderer(lines) { x, z -> surfaceAt(x, z) }
        graphicsThread = Thread.currentThread()
        gpuResources = TerrainGpuResourceManager(LibGdxTerrainGpuDevice(), TerrainGpuBudget(viewerConfig.gpuBudget, viewerConfig.gpuEstimatedBytes)) {
            check(Thread.currentThread() === graphicsThread) { "Terrain GPU lifecycle must run on the graphics thread" }
        }
        meshLifecycle = TerrainMeshLifecycle(viewerConfig, gpuResources, terrainSurfaces) { WorldPosition(worldX, worldZ) }
        camera.near = 1f; camera.far = 8_000f
        TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        Gdx.input.inputProcessor = TerrainViewerInputController(cameraController,
            toggleCulling = { cullingEnabled = !cullingEnabled }, interestChanged = ::updateInterest,
            updateCamera = { TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()) })
        bootstrap = TerrainViewerBootstrap(config = viewerConfig).also { bootstrapRoot ->
            bootstrapRoot.start(onReady = { createdRuntime ->
                Gdx.app.postRunnable {
                    if (disposed) createdRuntime.close() else {
                        runtime = createdRuntime
                        manager = createdRuntime.streaming
                        meshScheduler = createdRuntime.meshScheduler
                        meshLifecycle.attachScheduler(createdRuntime.meshScheduler)
                        interestPublication.invalidate()
                        updateInterest()
                        startup = "Ready · seed 24301 · visual conditioned-elevation reconstruction"
                    }
                }
            }, onFailure = { failure ->
                startup = "World initialization failed: ${failure::class.simpleName}: ${failure.message}"
            })
        }
    }

    override fun render(delta: Float) {
        val frameStart = System.nanoTime()
        moveCamera(delta)
        manager?.let { it.update(); collectMeshes(it) }
        meshLifecycle.uploadFrame()
        Gdx.gl.glClearColor(.055f, .07f, .085f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        drawTerrain()
        overlayRenderer.render(camera, worldX, worldZ, spatialConfig, gpuResources.snapshot(), activeSnapshots, groundElevationM)
        drawHud()
        lastFrameTime = ((System.nanoTime() - frameStart) / 1_000_000.0).toFloat()
        frameTimes.addLast(lastFrameTime); if (frameTimes.size > 240) frameTimes.removeFirst()
    }

    private fun moveCamera(delta: Float) {
        cameraController.move(delta, Gdx.input::isKeyPressed)
        updateInterest()
        TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
    }

    private fun updateInterest() {
        val center = ChunkKey(chunkIndex(worldX), chunkIndex(worldZ))
        if (center == interestPublication.lastPublished) return
        cameraController.invalidateGroundAtPosition()
        manager?.let { activeManager ->
            interestPublication.publishIfChanged(center) {
                activeManager.updateInterest(centerInterest, SpatialInterest(WorldPosition(worldX, worldZ), viewerConfig.interestRadiusChunks,
                    viewerConfig.interestRadiusChunks, prefetchEnabled = false))
            }
        }
    }

    private fun collectMeshes(streaming: ChunkStreamingManager) {
        val snapshots = streaming.lifecycle().filter { it.state == ChunkMaterializationState.ACTIVE || it.state == ChunkMaterializationState.RESTRICTED }
            .mapNotNull { it.snapshot }
        activeSnapshots = snapshots
        val activeChunkKeys = snapshots.map { it.identity.key }.toSet()
        terrainSurfaces.retain(activeChunkKeys)
        val surfaceConfig = runtime?.terrainSurfaceConfig ?: return
        snapshots.forEach { terrainSurfaces.resolve(it, surfaceConfig) }
        val groundSnapshot = snapshots.firstOrNull { worldX in it.bounds.minX..it.bounds.maxX && worldZ in it.bounds.minY..it.bounds.maxY }
        val sampledGround = groundSnapshot?.let { terrainSurfaces[it.identity.key]?.sampleHeight(WorldPosition(worldX, worldZ)) }
        if (cameraController.onGroundSample(sampledGround?.status == TerrainQueryStatus.AVAILABLE, sampledGround?.elevationM))
            TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        meshLifecycle.update(snapshots, activeChunkKeys, surfaceConfig, camera, ::resourceBounds)
    }

    private fun resourceBounds(resource: GpuTerrain): com.badlogic.gdx.math.collision.BoundingBox {
        val bounds = resource.data.bounds
        return com.badlogic.gdx.math.collision.BoundingBox(
            Vector3((bounds.minX - worldX).toFloat(), resource.data.minElevationM.toFloat(), (bounds.minY - worldZ).toFloat()),
            Vector3((bounds.maxX - worldX).toFloat(), resource.data.maxElevationM.toFloat(), (bounds.maxY - worldZ).toFloat()))
    }

    private fun surfaceAt(x: Double, z: Double): TerrainHeightResult? {
        val key = ChunkKey(chunkIndex(x), chunkIndex(z))
        return terrainSurfaces[key]?.sampleHeight(WorldPosition(x, z))
    }

    private fun chunkIndex(coordinateM: Double): Long = floor(coordinateM.coerceAtMost(Math.nextDown(spatialConfig.worldExtentM)) / spatialConfig.chunkSizeM).toLong()

    private fun drawTerrain() {
        val stats = terrainRenderer.render(camera, shader, gpuResources, gpuResources.snapshot(), meshLifecycle.requestedResources, worldX, worldZ, cullingEnabled)
        visible = stats.visible; culled = stats.culled
        if (visible > 0 && firstTerrainVisibleMs == null) {
            firstTerrainVisibleMs = (System.nanoTime() - viewerStartedNanos) / 1_000_000.0
        }
    }

    private fun drawHud() {
        val view = manager?.statistics(); val ms = frameTimes.sorted()
        val median = ms.getOrNull(ms.size / 2) ?: 0f; val p95 = ms.getOrNull((ms.size * .95).toInt().coerceAtMost(ms.lastIndex)) ?: 0f
        batch.projectionMatrix = com.badlogic.gdx.math.Matrix4().setToOrtho2D(0f, 0f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        batch.begin(); font.color = Color.WHITE
        val lines = listOf(
            "Phase 3B.4a.2 terrain surface viewer · experimental reconstructed gameplay surface", startup,
            "WASD move · +/- altitude · Q/E yaw · R/F pitch · O absolute/relative · C culling · HOME reset · 1-4 locations",
            TerrainHudFormatter.frameLine(worldX, worldZ, Gdx.graphics.framesPerSecond, median, p95),
            TerrainHudFormatter.worldLine(worldX, worldZ, spatialConfig.regionSizeM, chunkIndex(worldX), chunkIndex(worldZ),
                groundElevationM, groundLoadedForPosition, camera.position.y, absoluteElevationMode, cameraHeight),
            TerrainHudFormatter.streamingLine(view),
            TerrainHudFormatter.queues(meshScheduler?.workerQueueSize() ?: 0, viewerConfig.cpuQueueCapacity,
                meshScheduler?.completionQueueSize() ?: 0, viewerConfig.completionQueueCapacity, meshLifecycle.uploadQueueSize, viewerConfig.uploadQueueCapacity,
                gpuResources.residentCount, viewerConfig.gpuBudget, gpuResources.reservedCount, visible, culled, cullingEnabled),
            TerrainHudFormatter.gpu(meshLifecycle.lodCountsView, gpuResources.estimatedResidentBytes, gpuResources.estimatedReservedBytes,
                viewerConfig.gpuEstimatedBytes, meshLifecycle.uploadFailureCount, meshLifecycle.gpuCreates, gpuResources.disposalCount),
            TerrainHudFormatter.timing(view, meshLifecycle.lastMeshQueueWaitMs, meshLifecycle.lastMeshBuildMs, meshLifecycle.lastGpuQueueWaitMs, meshLifecycle.lastUploadMs, firstTerrainVisibleMs),
            TerrainHudFormatter.provider(view),
            "Shared bilinear + bounded deterministic detail surface; 5 m gameplay samples. Purple means restricted source. Magenta outlines are source diagnostics, not terrain projection."
        )
        var y = Gdx.graphics.height - 18f; lines.forEach { font.draw(batch, it, 12f, y); y -= 20f }; batch.end()
    }

    override fun resize(width: Int, height: Int) { TerrainViewerCameraProjection.update(camera, cameraController, width.toFloat(), height.toFloat()) }
    override fun dispose() {
        disposed = true; bootstrap?.close(); runtime?.close()
        if (::gpuResources.isInitialized) gpuResources.close()
        shader.dispose(); batch.dispose(); font.dispose(); lines.dispose()
    }

    companion object {
    }
}
