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
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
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

private class TerrainViewerGame : Game() {
    override fun create() {
        val config = TerrainViewerConfig()
        setScreen(TerrainViewerScreen(TerrainViewerCompositionRoot.create(config)))
    }
}

private class TerrainViewerScreen(private val session: TerrainViewerSession) : ScreenAdapter() {
    private val viewerConfig = session.config
    private val camera = session.camera
    private val cameraController = session.cameraController
    private val worldX get() = cameraController.worldX
    private val worldZ get() = cameraController.worldZ
    private val cameraHeight get() = cameraController.cameraHeight
    private val absoluteElevationMode get() = cameraController.absoluteElevationMode
    private val groundElevationM get() = cameraController.groundElevationM
    private val groundLoadedForPosition get() = cameraController.groundLoadedForPosition
    private val spatialConfig get() = runtime?.config?.spatial ?: viewerConfig.spatial
    private var coordinates = WorldCoordinateSystem(viewerConfig.spatial)
    private lateinit var shader: ShaderProgram
    private lateinit var debugHud: TerrainDebugHud
    private lateinit var lines: ShapeRenderer
    private lateinit var overlayRenderer: TerrainOverlayRenderer
    private val terrainRenderer = session.terrainRenderer
    private var manager: ChunkStreamingManager? = null
    private var runtime: TerrainViewerRuntime? = null
    private var bootstrap: TerrainViewerBootstrap? = null
    @Volatile private var startup = "Bootstrapping procedural world…"
    @Volatile private var disposed = false
    private var cullingEnabled = true
    private var meshScheduler: CpuTerrainMeshScheduler? = null
    private val gpuResources = session.gpuResources
    private val meshLifecycle = session.meshLifecycle
    private val spatialInterest = session.spatialInterest
    private val terrainSurfaces = session.terrainSurfaces
    private val runtimeActivation = TerrainViewerRuntimeActivation<TerrainViewerRuntime>(
        invalidatePublication = {
            spatialInterest.invalidate()
            cameraController.invalidateGroundAtPosition()
        },
        install = ::installRuntime
    )
    private val performanceMonitor = TerrainViewerPerformanceMonitor()
    private val viewerStartedNanos = System.nanoTime()
    private var visible = 0
    private var culled = 0
    private var activeSnapshots: List<ExperimentalChunkSnapshot> = emptyList()

    override fun show() {
        ShaderProgram.pedantic = false
        shader = ShaderProgram(TerrainShaderSources.vertex, TerrainShaderSources.fragment)
        check(shader.isCompiled) { "Terrain shader compilation failed: ${shader.log}" }
        debugHud = TerrainDebugHud(); lines = ShapeRenderer()
        overlayRenderer = TerrainOverlayRenderer(lines) { x, z -> surfaceAt(x, z) }
        camera.near = 1f; camera.far = 8_000f
        TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        Gdx.input.inputProcessor = TerrainViewerInputController(cameraController,
            toggleCulling = { cullingEnabled = !cullingEnabled }, interestChanged = ::updateInterest,
            updateCamera = { TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()) })
        bootstrap = TerrainViewerBootstrap(config = viewerConfig).also { bootstrapRoot ->
            bootstrapRoot.start(onReady = { createdRuntime ->
                Gdx.app.postRunnable {
                    if (disposed) createdRuntime.close() else {
                        runtimeActivation.activate(createdRuntime)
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
        debugHud.render(hudSnapshot())
        performanceMonitor.recordFrameProcessing(System.nanoTime() - frameStart)
    }

    private fun moveCamera(delta: Float) {
        cameraController.move(delta, Gdx.input::isKeyPressed)
        updateInterest()
        TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
    }

    private fun updateInterest() {
        val activeManager = manager ?: return
        val published = spatialInterest.publishIfChanged(WorldPosition(worldX, worldZ)) { source, interest ->
            activeManager.updateInterest(source, interest)
        }
        if (published) cameraController.invalidateGroundAtPosition()
    }

    private fun installRuntime(createdRuntime: TerrainViewerRuntime) {
        val previousRuntime = runtime
        val previousManager = manager
        val previousScheduler = meshScheduler
        val previousCoordinates = coordinates
        try {
            meshLifecycle.attachScheduler(createdRuntime.meshScheduler)
            coordinates = WorldCoordinateSystem(createdRuntime.config.spatial)
            runtime = createdRuntime
            manager = createdRuntime.streaming
            meshScheduler = createdRuntime.meshScheduler
            updateInterest()
            startup = "Ready · seed ${createdRuntime.config.seed} · visual conditioned-elevation reconstruction"
        } catch (failure: Throwable) {
            runtime = previousRuntime
            manager = previousManager
            meshScheduler = previousScheduler
            coordinates = previousCoordinates
            if (previousScheduler != null) {
                try { meshLifecycle.attachScheduler(previousScheduler) }
                catch (rollbackFailure: Throwable) { failure.addSuppressed(rollbackFailure) }
            }
            try { updateInterest() } catch (rollbackFailure: Throwable) { failure.addSuppressed(rollbackFailure) }
            throw failure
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
        meshLifecycle.update(snapshots, activeChunkKeys, surfaceConfig) { resource ->
            camera.frustum.boundsInFrustum(resourceBounds(resource))
        }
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

    private fun chunkIndex(coordinateM: Double): Long = coordinates.chunkIndex(coordinateM)

    private fun drawTerrain() {
        val stats = terrainRenderer.render(camera, shader, gpuResources, gpuResources.snapshot(), meshLifecycle.requestedResources, worldX, worldZ, cullingEnabled)
        visible = stats.visible; culled = stats.culled
        if (visible > 0) {
            performanceMonitor.recordFirstTerrainVisible(viewerStartedNanos, System.nanoTime())
        }
    }

    private fun hudSnapshot(): TerrainViewerHudSnapshot {
        val view = manager?.statistics()
        val lod = meshLifecycle.lodCountsView
        return TerrainViewerHudSnapshot(
            status = startup,
            worldX = worldX,
            worldZ = worldZ,
            fps = Gdx.graphics.framesPerSecond,
            performance = performanceMonitor.snapshot(),
            regionSizeM = spatialConfig.regionSizeM,
            chunkX = chunkIndex(worldX),
            chunkZ = chunkIndex(worldZ),
            groundElevationM = groundElevationM,
            groundLoaded = groundLoadedForPosition,
            cameraY = camera.position.y,
            absoluteElevationMode = absoluteElevationMode,
            cameraHeightM = cameraHeight,
            streaming = view,
            cpuQueue = meshScheduler?.workerQueueSize() ?: 0,
            cpuCapacity = viewerConfig.cpuQueueCapacity,
            completed = meshScheduler?.completionQueueSize() ?: 0,
            completionCapacity = viewerConfig.completionQueueCapacity,
            uploadQueue = meshLifecycle.uploadQueueSize,
            uploadCapacity = viewerConfig.uploadQueueCapacity,
            resident = gpuResources.residentCount,
            gpuBudget = viewerConfig.gpuBudget,
            reserved = gpuResources.reservedCount,
            visible = visible,
            culled = culled,
            cullingEnabled = cullingEnabled,
            lodNear = lod.getValue(RenderLod.NEAR),
            lodMedium = lod.getValue(RenderLod.MEDIUM),
            lodFar = lod.getValue(RenderLod.FAR),
            residentBytes = gpuResources.estimatedResidentBytes,
            reservedBytes = gpuResources.estimatedReservedBytes,
            gpuEstimatedBytes = viewerConfig.gpuEstimatedBytes,
            uploadFailures = meshLifecycle.uploadFailureCount,
            deferred = meshLifecycle.deferredAdmissionCount,
            permanentlyInadmissible = meshLifecycle.permanentlyInadmissibleCount,
            gpuCreates = meshLifecycle.gpuCreates,
            disposalAttempts = gpuResources.disposalCount,
            disposalFailure = gpuResources.lastDisposalFailure?.message,
            meshQueueWaitMs = meshLifecycle.lastMeshQueueWaitMs,
            meshBuildMs = meshLifecycle.lastMeshBuildMs,
            gpuQueueWaitMs = meshLifecycle.lastGpuQueueWaitMs,
            gpuUploadMs = meshLifecycle.lastUploadMs
        )
    }

    override fun resize(width: Int, height: Int) { TerrainViewerCameraProjection.update(camera, cameraController, width.toFloat(), height.toFloat()) }
    override fun dispose() {
        disposed = true; bootstrap?.close(); runtimeActivation.close()
        gpuResources.close()
        debugHud.close(); shader.dispose(); lines.dispose()
    }

    companion object {
    }
}
