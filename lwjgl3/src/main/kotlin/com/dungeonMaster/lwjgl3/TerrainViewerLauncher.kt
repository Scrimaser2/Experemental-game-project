package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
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
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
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

private data class ResourceKey(val chunk: ChunkKey, val lod: RenderLod, val fingerprint: String)
private data class GpuTerrain(val mesh: Mesh, val data: TerrainMeshData, val translation: Vector3, var lastUse: Long)
private data class MeshBuildResult(val epoch: Long, val data: TerrainMeshData, val builtNanos: Long)

private class TerrainViewerScreen : ScreenAdapter() {
    private val camera = PerspectiveCamera(55f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
    private lateinit var shader: ShaderProgram
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private lateinit var lines: ShapeRenderer
    private var manager: ChunkStreamingManager? = null
    @Volatile private var startup = "Bootstrapping procedural world…"
    @Volatile private var disposed = false
    private var worldX = 169_000.0
    private var worldZ = 305_000.0
    private var cameraHeight = 620.0 // Altitude above supported terrain in terrain-relative mode.
    private var absoluteElevationMode = false
    private var absoluteCameraElevationM = 620.0
    private var groundElevationM: Double? = null
    private var groundLoadedForPosition = false
    private var cullingEnabled = true
    private var yawDegrees = 0f
    private var pitchDegrees = -42f
    private val lodSelector = RenderLodSelector(450.0, 900.0)
    private val previousLods = HashMap<ChunkKey, RenderLod>()
    private val terrainSurfaceConfig = TerrainSurfaceConfig.forWorldSeed(24301L)
    private val requested = HashMap<ChunkKey, ResourceKey>()
    private val requestEpochs = HashMap<ChunkKey, Long>()
    private var nextRequestEpoch = 1L
    private val building = HashSet<ResourceKey>()
    private val meshTasks = HashMap<ResourceKey, Runnable>()
    private val built = ArrayBlockingQueue<MeshBuildResult>(32)
    private val uploadQueue = ArrayDeque<MeshBuildResult>()
    private val resources = LinkedHashMap<ResourceKey, GpuTerrain>(16, .75f, true)
    private val meshWorker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(63),
        { task -> Thread(task, "terrain-cpu-mesh").apply { isDaemon = true } }, ThreadPoolExecutor.AbortPolicy())
    private var lastInterestChunk: ChunkKey? = null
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
        shader = ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        check(shader.isCompiled) { "Terrain shader compilation failed: ${shader.log}" }
        batch = SpriteBatch(); font = BitmapFont(); lines = ShapeRenderer()
        camera.near = 1f; camera.far = 8_000f; updateCamera()
        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun keyDown(keycode: Int): Boolean {
                when (keycode) {
                    Input.Keys.NUM_1 -> teleport(169_000.0, 305_000.0)
                    Input.Keys.NUM_2 -> teleport(175_750.0, 304_000.0)
                    Input.Keys.NUM_3 -> teleport(349_500.0, 349_500.0)
                    Input.Keys.NUM_4 -> teleport(10_000.0, 10_000.0)
                    Input.Keys.EQUALS, Input.Keys.PLUS -> if (absoluteElevationMode) absoluteCameraElevationM = (absoluteCameraElevationM - 100.0).coerceAtLeast(-500.0) else cameraHeight = (cameraHeight * .85).coerceAtLeast(20.0)
                    Input.Keys.MINUS -> if (absoluteElevationMode) absoluteCameraElevationM = (absoluteCameraElevationM + 100.0).coerceAtMost(8_000.0) else cameraHeight = (cameraHeight * 1.18).coerceAtMost(4_000.0)
                    Input.Keys.O -> { absoluteElevationMode = !absoluteElevationMode; absoluteCameraElevationM = camera.position.y.toDouble() }
                    Input.Keys.C -> cullingEnabled = !cullingEnabled
                    Input.Keys.HOME -> { worldX = 169_000.0; worldZ = 305_000.0; cameraHeight = 620.0; absoluteElevationMode = false; groundLoadedForPosition = false; updateInterest() }
                    Input.Keys.Q -> yawDegrees -= 5f
                    Input.Keys.E -> yawDegrees += 5f
                    Input.Keys.R -> pitchDegrees = (pitchDegrees - 3f).coerceIn(-78f, -15f)
                    Input.Keys.F -> pitchDegrees = (pitchDegrees + 3f).coerceIn(-78f, -15f)
                }
                updateCamera()
                return true
            }
        }
        Thread({
            try {
                val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 8)
                val contract = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
                val generator = ExperimentalChunkGenerator(contract, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 5, algorithmVersion = "experimental-l2-v3"))
                val streaming = ChunkStreamingManager(generator, ChunkStreamingConfig(sampleSpacingM = 5,
                    maximumActiveChunks = 81, maximumPrefetchChunks = 0, maximumQueuedRequests = 96, generationRevision = "experimental-l2-v3"))
                if (disposed) streaming.close() else Gdx.app.postRunnable {
                    if (disposed) streaming.close() else {
                        manager = streaming
                        updateInterest()
                        startup = "Ready · seed 24301 · visual conditioned-elevation reconstruction"
                    }
                }
            } catch (failure: Throwable) { startup = "World initialization failed: ${failure::class.simpleName}: ${failure.message}" }
        }, "terrain-viewer-bootstrap").apply { isDaemon = true; start() }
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
        val speed = 700.0 * delta * (cameraHeight / 620.0)
        val radians = Math.toRadians(yawDegrees.toDouble())
        val forwardX = sin(radians); val forwardZ = -cos(radians)
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) { worldX += forwardX * speed; worldZ += forwardZ * speed }
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) { worldX -= forwardX * speed; worldZ -= forwardZ * speed }
        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) { worldX -= forwardZ * speed; worldZ += forwardX * speed }
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) { worldX += forwardZ * speed; worldZ -= forwardX * speed }
        worldX = worldX.coerceIn(0.0, 350_000.0); worldZ = worldZ.coerceIn(0.0, 350_000.0)
        updateInterest()
        updateCamera()
    }

    private fun updateCamera() {
        camera.viewportWidth = Gdx.graphics.width.toFloat(); camera.viewportHeight = Gdx.graphics.height.toFloat()
        val absoluteY = cameraWorldElevation(groundElevationM, cameraHeight, absoluteElevationMode, absoluteCameraElevationM)
        camera.position.set(0f, (absoluteY ?: cameraHeight).toFloat(), 0f)
        val yaw = Math.toRadians(yawDegrees.toDouble())
        val pitch = Math.toRadians(pitchDegrees.toDouble())
        val direction = Vector3((sin(yaw) * cos(pitch)).toFloat(), sin(pitch).toFloat(), (-cos(yaw) * cos(pitch)).toFloat())
        camera.direction.set(direction).nor(); camera.up.set(Vector3.Y); camera.update()
    }

    private fun updateInterest() {
        val center = ChunkKey(chunkIndex(worldX), chunkIndex(worldZ))
        if (center == lastInterestChunk) return
        groundLoadedForPosition = false
        lastInterestChunk = center
        manager?.updateInterest(centerInterest, SpatialInterest(WorldPosition(worldX, worldZ), 4, 4, prefetchEnabled = false))
    }

    private fun teleport(x: Double, z: Double) { worldX = x; worldZ = z; groundLoadedForPosition = false; updateCamera(); updateInterest() }

    private fun collectMeshes(streaming: ChunkStreamingManager) {
        val snapshots = streaming.lifecycle().filter { it.state == ChunkMaterializationState.ACTIVE || it.state == ChunkMaterializationState.RESTRICTED }
            .mapNotNull { it.snapshot }
        activeSnapshots = snapshots
        val activeChunkKeys = snapshots.map { it.identity.key }.toSet()
        terrainSurfaces.keys.retainAll(activeChunkKeys)
        snapshots.forEach { terrainSurfaces.getOrPut(it.identity.key) { ReconstructedGameplayTerrainSurface(it, terrainSurfaceConfig) } }
        requested.keys.retainAll(activeChunkKeys)
        requestEpochs.keys.retainAll(activeChunkKeys)
        previousLods.keys.retainAll(activeChunkKeys)
        val groundSnapshot = snapshots.firstOrNull { worldX in it.bounds.minX..it.bounds.maxX && worldZ in it.bounds.minY..it.bounds.maxY }
        val sampledGround = groundSnapshot?.let { terrainSurfaces.getValue(it.identity.key).sampleHeight(WorldPosition(worldX, worldZ)) }
        groundLoadedForPosition = sampledGround?.status == TerrainQueryStatus.AVAILABLE
        if (sampledGround?.status == TerrainQueryStatus.AVAILABLE && groundElevationM != sampledGround.elevationM) {
            groundElevationM = sampledGround.elevationM
            updateCamera()
        }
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
            if (!resources.containsKey(request) && built.remainingCapacity() + uploadQueue.size < 64 && building.add(request)) {
                val epoch = requestEpochs.getValue(key)
                val requestNanos = System.nanoTime()
                val task = Runnable {
                    val start = System.nanoTime()
                    lastMeshQueueWaitMs = (start - requestNanos) / 1_000_000.0
                    try {
                        val mesh = TerrainMeshBuilder.build(snapshot, lod, terrainSurfaces.getValue(snapshot.identity.key))
                        built.offer(MeshBuildResult(epoch, mesh, System.nanoTime()))
                    } finally {
                        lastMeshBuildMs = (System.nanoTime() - start) / 1_000_000.0
                        Gdx.app.postRunnable { building.remove(request); meshTasks.remove(request) }
                    }
                }
                meshTasks[request] = task
                try { meshWorker.execute(task) } catch (_: RejectedExecutionException) { building.remove(request); meshTasks.remove(request) }
            }
        }
        desiredResources = desiredKeys
        meshTasks.toMap().forEach { (key, task) -> if (key !in desiredKeys && meshWorker.queue.remove(task)) { building.remove(key); meshTasks.remove(key) } }
        while (built.isNotEmpty() && uploadQueue.size < 32) uploadQueue.addLast(built.poll())
        built.removeIf { result ->
            val data = result.data
            requestEpochs[data.identity.key] != result.epoch || requested[data.identity.key] != ResourceKey(data.identity.key, data.lod, data.contentFingerprint)
        }
        uploadQueue.removeIf { result ->
            val data = result.data
            requestEpochs[data.identity.key] != result.epoch || requested[data.identity.key] != ResourceKey(data.identity.key, data.lod, data.contentFingerprint)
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
            val key = ResourceKey(data.identity.key, data.lod, data.contentFingerprint)
            if (requestEpochs[data.identity.key] != result.epoch || requested[data.identity.key] != key || disposed) { count++; continue }
            lastGpuQueueWaitMs = (System.nanoTime() - result.builtNanos) / 1_000_000.0
            val old = resources.entries.firstOrNull { it.key.chunk == key.chunk && it.key != key }
            val candidateBytes = data.estimatedBytes
            if (old != null) { old.value.mesh.dispose(); gpuDisposals++; resources.remove(old.key) }
            evictForAdmission(candidateBytes)
            if (resources.size >= MAX_GPU_MESHES || residentGpuBytes() + candidateBytes > MAX_GPU_BYTES) {
                uploadQueue.addFirst(result); break
            }
            val mesh = Mesh(true, data.vertexCount, data.indices.size,
                VertexAttribute(Usage.Position, 3, "a_position"), VertexAttribute(Usage.Normal, 3, "a_normal"), VertexAttribute(Usage.ColorUnpacked, 3, "a_color"))
            mesh.setVertices(interleave(data)); mesh.setIndices(data.indices)
            resources[key] = GpuTerrain(mesh, data, Vector3(), System.nanoTime()); gpuCreates++; count++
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

    private fun evictForAdmission(incomingBytes: Long) {
        while (resources.size >= MAX_GPU_MESHES || residentGpuBytes() + incomingBytes > MAX_GPU_BYTES) {
            val victim = resources.entries.filter { it.key !in desiredResources }
                .minByOrNull { it.value.lastUse } ?: return
            victim.value.mesh.dispose(); gpuDisposals++; resources.remove(victim.key)
        }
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
            "CPU builds ${building.size} (worker queue ${meshWorker.queue.size}/63) · completed ${built.size}/32 · GPU uploads ${uploadQueue.size}/32 · resident ${resources.size}/$MAX_GPU_MESHES · visible $visible · culled $culled · culling ${if (cullingEnabled) "on" else "off"}",
            "LOD near ${lodCounts[RenderLod.NEAR]} · medium ${lodCounts[RenderLod.MEDIUM]} · far ${lodCounts[RenderLod.FAR]} · estimated GPU buffers ${residentGpuBytes() / 1024} KiB / ${MAX_GPU_BYTES / 1024 / 1024} MiB · GPU create/dispose $gpuCreates/$gpuDisposals",
            "Geo wait/gen ${"%.1f".format((view?.lastQueueWaitNanos ?: 0L) / 1e6)}/${"%.1f".format((view?.lastMaterializationNanos ?: 0L) / 1e6)} ms · mesh wait/build ${"%.2f".format(lastMeshQueueWaitMs)}/${"%.2f".format(lastMeshBuildMs)} ms · GPU wait/upload ${"%.2f".format(lastGpuQueueWaitMs)}/${"%.2f".format(lastUploadMs)} ms · first visible ${firstTerrainVisibleMs?.let { "%.0f".format(it) } ?: "pending"} ms",
            "Provider L1 hits ${view?.l1ProviderCache?.hits ?: 0} · misses ${view?.l1ProviderCache?.misses ?: 0} · cached ${view?.l1ProviderCache?.currentEntries ?: 0}",
            "Shared bilinear + bounded deterministic detail surface; 5 m gameplay samples. Purple means restricted source. Magenta outlines are source diagnostics, not terrain projection."
        )
        var y = Gdx.graphics.height - 18f; lines.forEach { font.draw(batch, it, 12f, y); y -= 20f }; batch.end()
    }

    override fun resize(width: Int, height: Int) { camera.viewportWidth = width.toFloat(); camera.viewportHeight = height.toFloat(); camera.update() }
    override fun dispose() {
        disposed = true; manager?.close(); meshWorker.shutdownNow()
        resources.values.forEach { it.mesh.dispose(); gpuDisposals++ }; resources.clear()
        shader.dispose(); batch.dispose(); font.dispose(); lines.dispose()
    }

    companion object {
        private const val MAX_GPU_MESHES = 128
        private const val MAX_GPU_BYTES = 64L * 1024 * 1024
        private const val OVERLAY_OFFSET_M = 0.75
        private const val VERTEX_SHADER = """
            attribute vec3 a_position;
            attribute vec3 a_normal;
            attribute vec3 a_color;
            uniform mat4 u_projView;
            uniform mat4 u_world;
            varying vec3 v_normal;
            varying vec3 v_color;
            void main() { v_normal = a_normal; v_color = a_color; gl_Position = u_projView * u_world * vec4(a_position, 1.0); }
        """
        private const val FRAGMENT_SHADER = """
            #ifdef GL_ES
            precision mediump float;
            #endif
            uniform vec3 u_lightDir;
            uniform float u_restricted;
            varying vec3 v_normal;
            varying vec3 v_color;
            void main() {
                float light = 0.35 + 0.65 * max(dot(normalize(v_normal), normalize(-u_lightDir)), 0.0);
                vec3 base = mix(v_color, vec3(0.58, 0.12, 0.72), u_restricted);
                gl_FragColor = vec4(base * light, 1.0);
            }
        """
    }
}
