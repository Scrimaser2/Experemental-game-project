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
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import java.util.ArrayDeque
import kotlin.math.*

/** Experimental 3D terrain consumer. It is intentionally separate from production launchers. */
object TerrainViewerLauncher {
    @JvmStatic fun main(args: Array<String>) {
        if (StartupHelper.startNewJvmIfRequired()) return
        Lwjgl3Application(TerrainViewerGame(), Lwjgl3ApplicationConfiguration().apply {
            setTitle("Phase 3B.2 Terrain Viewer")
            setWindowedMode(1440, 900)
            useVsync(true)
            setForegroundFPS(60)
        })
    }
}

private class TerrainViewerGame : Game() { override fun create() { setScreen(TerrainViewerScreen()) } }

private typealias ResourceKey = TerrainMeshRequestKey
private data class GpuTerrain(val mesh: Mesh, val data: TerrainMeshData, val translation: Vector3, var lastUse: Long)

private class TerrainViewerScreen : ScreenAdapter() {
    private val camera = PerspectiveCamera(55f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
    private val cameraController = TerrainViewerCameraController()
    private val worldX get() = cameraController.worldX
    private val worldZ get() = cameraController.worldZ
    private val cameraHeight get() = cameraController.cameraHeight
    private val absoluteElevationMode get() = cameraController.absoluteElevationMode
    private val groundElevationM get() = cameraController.groundElevationM
    private val groundLoadedForPosition get() = cameraController.groundLoadedForPosition
    private lateinit var shader: ShaderProgram
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private lateinit var lines: ShapeRenderer
    private var manager: ChunkStreamingManager? = null
    private var runtime: TerrainViewerRuntime? = null
    private var bootstrap: TerrainViewerBootstrap? = null
    @Volatile private var startup = "Bootstrapping procedural world…"
    @Volatile private var disposed = false
    private var cullingEnabled = true
    private val lodSelector = RenderLodSelector(450.0, 900.0)
    private val previousLods = HashMap<ChunkKey, RenderLod>()
    private val requested = HashMap<ChunkKey, ResourceKey>()
    private val requestEpochs = HashMap<ChunkKey, Long>()
    private var nextRequestEpoch = 1L
    private var meshScheduler: CpuTerrainMeshScheduler? = null
    private val uploadQueue = ArrayDeque<TerrainMeshBuildResult>()
    private val resources = LinkedHashMap<ResourceKey, GpuTerrain>(16, .75f, true)
    private val interestPublication = InterestPublicationTracker()
    private var desiredResources: Set<ResourceKey> = emptySet()
    private val terrainSurfaces = HashMap<ChunkKey, GameplayTerrainSurface>()
    private var cullingDisabledFrames = 0L
    private var gpuCreates = 0L
    private var gpuDisposals = 0L
    private val lodCounts = RenderLod.entries.associateWith { 0 }.toMutableMap()
    private val frameTimes = ArrayDeque<Float>()
    private var lastFrameTime = 0f
    @Volatile private var lastMeshBuildMs = 0.0
    private var lastUploadMs = 0.0
    @Volatile private var lastMeshQueueWaitMs = 0.0
    private var lastGpuQueueWaitMs = 0.0
    private var firstTerrainVisibleMs: Double? = null
    private val viewerStartedNanos = System.nanoTime()
    private var uploadOverruns = 0L
    private var drawCalls = 0
    private var visible = 0
    private var culled = 0
    private var submittedVertices = 0
    private var submittedTriangles = 0
    private var activeSnapshots: List<ExperimentalChunkSnapshot> = emptyList()
    private val projectionView = Matrix4()
    private val centerInterest = InterestSourceId("terrain-viewer-camera")

    override fun show() {
        ShaderProgram.pedantic = false
        shader = ShaderProgram(TerrainShaderSources.vertex, TerrainShaderSources.fragment)
        check(shader.isCompiled) { "Terrain shader compilation failed: ${shader.log}" }
        batch = SpriteBatch(); font = BitmapFont(); lines = ShapeRenderer()
        camera.near = 1f; camera.far = 8_000f
        TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        Gdx.input.inputProcessor = TerrainViewerInputController(cameraController,
            toggleCulling = { cullingEnabled = !cullingEnabled }, interestChanged = ::updateInterest,
            updateCamera = { TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()) })
        bootstrap = TerrainViewerBootstrap().also { bootstrapRoot ->
            bootstrapRoot.start(onReady = { createdRuntime ->
                Gdx.app.postRunnable {
                    if (disposed) createdRuntime.close() else {
                        runtime = createdRuntime
                        manager = createdRuntime.streaming
                        meshScheduler = createdRuntime.meshScheduler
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
        uploadMeshes()
        Gdx.gl.glClearColor(.055f, .07f, .085f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        drawTerrain()
        drawChunkBounds()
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
                activeManager.updateInterest(centerInterest, SpatialInterest(WorldPosition(worldX, worldZ), 4, 4, prefetchEnabled = false))
            }
        }
    }

    private fun collectMeshes(streaming: ChunkStreamingManager) {
        val snapshots = streaming.lifecycle().filter { it.state == ChunkMaterializationState.ACTIVE || it.state == ChunkMaterializationState.RESTRICTED }
            .mapNotNull { it.snapshot }
        activeSnapshots = snapshots
        val activeChunkKeys = snapshots.map { it.identity.key }.toSet()
        terrainSurfaces.keys.retainAll(activeChunkKeys)
        val surfaceConfig = runtime?.terrainSurfaceConfig ?: return
        snapshots.forEach { terrainSurfaces.getOrPut(it.identity.key) { ReconstructedGameplayTerrainSurface(it, surfaceConfig) } }
        requested.keys.retainAll(activeChunkKeys)
        requestEpochs.keys.retainAll(activeChunkKeys)
        previousLods.keys.retainAll(activeChunkKeys)
        val groundSnapshot = snapshots.firstOrNull { worldX in it.bounds.minX..it.bounds.maxX && worldZ in it.bounds.minY..it.bounds.maxY }
        val sampledGround = groundSnapshot?.let { terrainSurfaces.getValue(it.identity.key).sampleHeight(WorldPosition(worldX, worldZ)) }
        if (cameraController.onGroundSample(sampledGround?.status == TerrainQueryStatus.AVAILABLE, sampledGround?.elevationM))
            TerrainViewerCameraProjection.update(camera, cameraController, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        val desiredKeys = HashSet<ResourceKey>()
        lodCounts.keys.forEach { lodCounts[it] = 0 }
        snapshots.sortedBy { snapshot ->
            val centerX = (snapshot.bounds.minX + snapshot.bounds.maxX) * .5
            val centerZ = (snapshot.bounds.minY + snapshot.bounds.maxY) * .5
            hypot(centerX - worldX, centerZ - worldZ)
        }.forEach { snapshot ->
            val key = snapshot.identity.key
            val centerX = snapshot.bounds.minX + (snapshot.bounds.maxX - snapshot.bounds.minX) * .5
            val centerZ = snapshot.bounds.minY + (snapshot.bounds.maxY - snapshot.bounds.minY) * .5
            val distance = hypot(centerX - worldX, centerZ - worldZ)
            val lod = lodSelector.select(distance, previousLods[key]); previousLods[key] = lod; lodCounts[lod] = lodCounts.getValue(lod) + 1
            val request = ResourceKey(key, lod, terrainSurfaces.getValue(key).contentRevision)
            desiredKeys += request
            if (requested[key] != request) requestEpochs[key] = nextRequestEpoch++
            requested[key] = request
            if (!resources.containsKey(request) && uploadQueue.size < 32 && meshScheduler?.isPending(request) != true) {
                val epoch = requestEpochs.getValue(key)
                val surface = terrainSurfaces.getValue(key)
                meshScheduler?.submit(request, epoch, snapshot, surface)
            }
        }
        desiredResources = desiredKeys
        meshScheduler?.cancelQueued { key -> key.chunk !in activeChunkKeys || requested[key.chunk] != key }
        while (uploadQueue.size < 32) {
            val result = meshScheduler?.pollCompleted() ?: break
            lastMeshQueueWaitMs = result.queueWaitNanos / 1_000_000.0
            lastMeshBuildMs = result.buildNanos / 1_000_000.0
            uploadQueue.addLast(result)
        }
        uploadQueue.removeIf { result ->
            val data = result.data
            val stale = data == null || requestEpochs[data.identity.key] != result.epoch || requested[data.identity.key] != result.key
            if (stale) meshScheduler?.release(result.key)
            stale
        }
        val iterator = resources.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in desiredKeys && !camera.frustum.boundsInFrustum(resourceBounds(entry.key, entry.value))) {
                entry.value.mesh.dispose(); gpuDisposals++; iterator.remove()
            }
        }
    }

    private fun uploadMeshes() {
        val start = System.nanoTime(); var count = 0
        while (count < 2 && uploadQueue.isNotEmpty() && System.nanoTime() - start < 2_000_000L) {
            val result = uploadQueue.removeFirst(); val data = result.data
            if (data == null) { meshScheduler?.release(result.key); count++; continue }
            val key = result.key
            if (requestEpochs[data.identity.key] != result.epoch || requested[data.identity.key] != key || disposed) {
                meshScheduler?.release(key); count++; continue
            }
            lastGpuQueueWaitMs = (System.nanoTime() - result.completedNanos) / 1_000_000.0
            val old = resources.entries.firstOrNull { it.key.chunk == key.chunk && it.key != key }
            val candidateBytes = data.estimatedBytes
            if (!makeRoomForPublication(candidateBytes, old?.key)) {
                uploadQueue.addFirst(result); break
            }
            val mesh = Mesh(true, data.vertexCount, data.indices.size,
                VertexAttribute(Usage.Position, 3, "a_position"), VertexAttribute(Usage.Normal, 3, "a_normal"), VertexAttribute(Usage.ColorUnpacked, 3, "a_color"))
            try {
                mesh.setVertices(interleave(data)); mesh.setIndices(data.indices)
            } catch (failure: Throwable) {
                mesh.dispose()
                meshScheduler?.release(key)
                throw failure
            }
            if (old != null) { old.value.mesh.dispose(); gpuDisposals++; resources.remove(old.key) }
            resources[key] = GpuTerrain(mesh, data, Vector3(), System.nanoTime()); gpuCreates++; count++
            meshScheduler?.release(key)
        }
        lastUploadMs = (System.nanoTime() - start) / 1_000_000.0
        if (lastUploadMs > 2.0) uploadOverruns++
    }

    private fun interleave(data: TerrainMeshData): FloatArray {
        val result = FloatArray(data.vertexCount * 9)
        for (i in 0 until data.vertexCount) {
            val p = i * 3; val o = i * 9
            result[o] = data.positions[p]; result[o + 1] = data.positions[p + 1]; result[o + 2] = data.positions[p + 2]
            result[o + 3] = data.normals[p]; result[o + 4] = data.normals[p + 1]; result[o + 5] = data.normals[p + 2]
            result[o + 6] = data.colors[p]; result[o + 7] = data.colors[p + 1]; result[o + 8] = data.colors[p + 2]
        }
        return result
    }

    private fun residentGpuBytes() = resources.values.sumOf { it.data.estimatedBytes }

    private fun makeRoomForPublication(incomingBytes: Long, replacing: ResourceKey?): Boolean {
        if (incomingBytes > MAX_GPU_BYTES) return false
        fun overBudget(): Boolean {
            val replaced = replacing?.let { resources[it] }
            val countAfterSwap = resources.size - if (replaced == null) 0 else 1
            val bytesAfterSwap = residentGpuBytes() - (replaced?.data?.estimatedBytes ?: 0L)
            return countAfterSwap >= MAX_GPU_MESHES || bytesAfterSwap + incomingBytes > MAX_GPU_BYTES
        }
        while (overBudget()) {
            val victim = resources.entries.filter { it.key !in desiredResources && it.key != replacing }
                .minByOrNull { it.value.lastUse } ?: return false
            victim.value.mesh.dispose(); gpuDisposals++; resources.remove(victim.key)
        }
        return true
    }

    private fun resourceBounds(key: ResourceKey, resource: GpuTerrain): com.badlogic.gdx.math.collision.BoundingBox {
        val x = (key.chunk.x * 250.0 - worldX).toFloat(); val z = (key.chunk.y * 250.0 - worldZ).toFloat()
        val bounds = resource.data.bounds
        return com.badlogic.gdx.math.collision.BoundingBox(
            Vector3(x, resource.data.minElevationM.toFloat(), z),
            Vector3(x + (bounds.maxX - bounds.minX).toFloat(), resource.data.maxElevationM.toFloat(), z + (bounds.maxY - bounds.minY).toFloat()))
    }

    private fun surfaceAt(x: Double, z: Double): TerrainHeightResult? {
        val key = ChunkKey(chunkIndex(x), chunkIndex(z))
        return terrainSurfaces[key]?.sampleHeight(WorldPosition(x, z))
    }

    private fun chunkIndex(coordinateM: Double): Long = floor(coordinateM.coerceAtMost(Math.nextDown(350_000.0)) / 250.0).toLong()

    private fun projectedLine(x0: Double, z0: Double, x1: Double, z1: Double, color: Color) {
        val a = surfaceAt(x0, z0); val b = surfaceAt(x1, z1)
        if (a?.status != TerrainQueryStatus.AVAILABLE || b?.status != TerrainQueryStatus.AVAILABLE) return
        lines.color = color
        lines.line((x0 - worldX).toFloat(), (a.elevationM!! + OVERLAY_OFFSET_M).toFloat(), (z0 - worldZ).toFloat(),
            (x1 - worldX).toFloat(), (b.elevationM!! + OVERLAY_OFFSET_M).toFloat(), (z1 - worldZ).toFloat())
    }

    private fun drawTerrain() {
        drawCalls = 0; visible = 0; culled = 0; submittedVertices = 0; submittedTriangles = 0
        shader.bind(); shader.setUniformMatrix("u_projView", camera.combined); shader.setUniformf("u_lightDir", -0.4f, -0.8f, -0.3f)
        Gdx.gl.glEnable(GL20.GL_CULL_FACE); Gdx.gl.glCullFace(GL20.GL_BACK)
        resources.forEach { (key, resource) ->
            val wanted = requested[key.chunk]
            if (wanted == null || (key != wanted && (resources.containsKey(wanted) || wanted.fingerprint != key.fingerprint))) return@forEach
            val originX = key.chunk.x * 250.0 - worldX
            val originZ = key.chunk.y * 250.0 - worldZ
            val translation = Vector3(originX.toFloat(), 0f, originZ.toFloat())
            resource.translation.set(translation); resource.lastUse = System.nanoTime()
            val bounds = resource.data.bounds
            val box = resourceBounds(key, resource)
            if (cullingEnabled && !camera.frustum.boundsInFrustum(box)) { culled++; return@forEach }
            if (!cullingEnabled) cullingDisabledFrames++
            visible++; drawCalls++
            if (firstTerrainVisibleMs == null) firstTerrainVisibleMs = (System.nanoTime() - viewerStartedNanos) / 1_000_000.0
            submittedVertices += resource.data.vertexCount
            submittedTriangles += resource.data.triangleCount
            val transform = Matrix4().setToTranslation(translation)
            shader.setUniformMatrix("u_world", transform)
            shader.setUniformf("u_restricted", if (resource.data.restricted) 1f else 0f)
            resource.mesh.render(shader, GL20.GL_TRIANGLES)
        }
        Gdx.gl.glDisable(GL20.GL_CULL_FACE)
    }

    private fun drawChunkBounds() {
        lines.projectionMatrix = camera.combined; lines.begin(ShapeRenderer.ShapeType.Line)
        resources.forEach { (key, resource) ->
            val x0 = key.chunk.x * 250.0; val z0 = key.chunk.y * 250.0; val color = if (resource.data.restricted) Color.MAGENTA else Color(1f, 1f, 1f, .5f)
            for (step in 0 until 10) {
                val a = step * 25.0; val b = a + 25.0
                projectedLine(x0 + a, z0, x0 + b, z0, color); projectedLine(x0 + a, z0 + 250, x0 + b, z0 + 250, color)
                projectedLine(x0, z0 + a, x0, z0 + b, color); projectedLine(x0 + 250, z0 + a, x0 + 250, z0 + b, color)
            }
        }
        val firstRegionX = floor((worldX - 8_000.0) / 16_000.0).toInt()
        val lastRegionX = floor((worldX + 8_000.0) / 16_000.0).toInt()
        val firstRegionZ = floor((worldZ - 8_000.0) / 16_000.0).toInt()
        val lastRegionZ = floor((worldZ + 8_000.0) / 16_000.0).toInt()
        lines.color = Color.CYAN
        for (regionX in firstRegionX..lastRegionX) {
            val x = (regionX * 16_000.0 - worldX).toFloat()
            val start = max(0.0, worldZ - 8_000.0); val end = min(350_000.0, worldZ + 8_000.0)
            var z = start
            while (z < end) { projectedLine(regionX * 16_000.0, z, regionX * 16_000.0, min(end, z + 250.0), Color.CYAN); z += 250.0 }
        }
        for (regionZ in firstRegionZ..lastRegionZ) {
            val z = (regionZ * 16_000.0 - worldZ).toFloat()
            val start = max(0.0, worldX - 8_000.0); val end = min(350_000.0, worldX + 8_000.0)
            var x = start
            while (x < end) { projectedLine(x, regionZ * 16_000.0, min(end, x + 250.0), regionZ * 16_000.0, Color.CYAN); x += 250.0 }
        }
        activeSnapshots.forEach { snapshot ->
            snapshot.waterFeatures.forEach { feature ->
                feature.position?.let { point ->
                    val x = (point.xMeters - worldX).toFloat(); val z = (point.yMeters - worldZ).toFloat()
                    lines.color = if (feature.qualified) Color.BLUE else Color.ORANGE
                    surfaceAt(point.xMeters, point.yMeters)?.takeIf { it.status == TerrainQueryStatus.AVAILABLE }?.let { height ->
                        val y = (height.elevationM!! + OVERLAY_OFFSET_M).toFloat()
                        lines.line(x - 9f, y, z, x + 9f, y, z); lines.line(x, y, z - 9f, x, y, z + 9f)
                    }
                }
                feature.clippedBounds?.let { bounds ->
                    val x0 = (bounds.minX - worldX).toFloat(); val x1 = (bounds.maxX - worldX).toFloat()
                    val z0 = (bounds.minY - worldZ).toFloat(); val z1 = (bounds.maxY - worldZ).toFloat()
                    // This is a source diagnostic footprint, not a claimed terrain surface.
                    lines.color = Color.MAGENTA
                    val y = (groundElevationM ?: 0.0).toFloat() + 8f
                    lines.line(x0, y, z0, x1, y, z0); lines.line(x1, y, z0, x1, y, z1)
                    lines.line(x1, y, z1, x0, y, z1); lines.line(x0, y, z1, x0, y, z0)
                }
            }
        }
        lines.end()
    }

    private fun drawHud() {
        val view = manager?.statistics(); val ms = frameTimes.sorted()
        val median = ms.getOrNull(ms.size / 2) ?: 0f; val p95 = ms.getOrNull((ms.size * .95).toInt().coerceAtMost(ms.lastIndex)) ?: 0f
        batch.projectionMatrix = com.badlogic.gdx.math.Matrix4().setToOrtho2D(0f, 0f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        batch.begin(); font.color = Color.WHITE
        val lines = listOf(
            "Phase 3B.3 terrain surface viewer · experimental reconstructed gameplay surface", startup,
            "WASD move · +/- altitude · Q/E yaw · R/F pitch · O absolute/relative · C culling · HOME reset · 1-4 locations",
            "World (${worldX.toLong()}, ${worldZ.toLong()}) m · FPS ${Gdx.graphics.framesPerSecond} · frame median ${"%.2f".format(median)} ms · P95 ${"%.2f".format(p95)} ms",
            "Region (${floor(worldX / 16_000).toInt()},${floor(worldZ / 16_000).toInt()}) · chunk (${chunkIndex(worldX)},${chunkIndex(worldZ)}) · ground ${groundElevationM?.let { "%.1f".format(it) + if (groundLoadedForPosition) "m" else "m last valid/loading" } ?: "loading/restricted"} · camera ${"%.1f".format(camera.position.y)}m (${if (absoluteElevationMode) "absolute" else if (groundLoadedForPosition) "AGL ${cameraHeight.toInt()}m" else "terrain reference loading"})",
            "Geo active ${view?.activeChunks ?: 0} · prefetch candidates ${view?.prefetchCandidates ?: 0} · queue ${view?.queuedRequests ?: 0} · deferred ${view?.deferredCandidates ?: 0} · in-flight ${view?.inFlightTasks ?: 0}",
            "CPU worker queue ${meshScheduler?.workerQueueSize() ?: 0}/63 · completed ${meshScheduler?.completionQueueSize() ?: 0}/32 · GPU uploads ${uploadQueue.size}/32 · resident ${resources.size}/$MAX_GPU_MESHES · visible $visible · culled $culled · culling ${if (cullingEnabled) "on" else "off"}",
            "LOD near ${lodCounts[RenderLod.NEAR]} · medium ${lodCounts[RenderLod.MEDIUM]} · far ${lodCounts[RenderLod.FAR]} · estimated GPU buffers ${residentGpuBytes() / 1024} KiB / ${MAX_GPU_BYTES / 1024 / 1024} MiB · GPU create/dispose $gpuCreates/$gpuDisposals",
            "Geo wait/gen ${"%.1f".format((view?.lastQueueWaitNanos ?: 0L) / 1e6)}/${"%.1f".format((view?.lastMaterializationNanos ?: 0L) / 1e6)} ms · mesh wait/build ${"%.2f".format(lastMeshQueueWaitMs)}/${"%.2f".format(lastMeshBuildMs)} ms · GPU wait/upload ${"%.2f".format(lastGpuQueueWaitMs)}/${"%.2f".format(lastUploadMs)} ms · first visible ${firstTerrainVisibleMs?.let { "%.0f".format(it) } ?: "pending"} ms",
            "Provider L1 hits ${view?.l1ProviderCache?.hits ?: 0} · misses ${view?.l1ProviderCache?.misses ?: 0} · cached ${view?.l1ProviderCache?.currentEntries ?: 0}",
            "Shared bilinear + bounded deterministic detail surface; 5 m gameplay samples. Purple means restricted source. Magenta outlines are source diagnostics, not terrain projection."
        )
        var y = Gdx.graphics.height - 18f; lines.forEach { font.draw(batch, it, 12f, y); y -= 20f }; batch.end()
    }

    override fun resize(width: Int, height: Int) { TerrainViewerCameraProjection.update(camera, cameraController, width.toFloat(), height.toFloat()) }
    override fun dispose() {
        disposed = true; bootstrap?.close(); runtime?.close()
        resources.values.forEach { it.mesh.dispose(); gpuDisposals++ }; resources.clear()
        shader.dispose(); batch.dispose(); font.dispose(); lines.dispose()
    }

    companion object {
        private const val MAX_GPU_MESHES = 128
        private const val MAX_GPU_BYTES = 64L * 1024 * 1024
        private const val OVERLAY_OFFSET_M = 0.75
    }
}
