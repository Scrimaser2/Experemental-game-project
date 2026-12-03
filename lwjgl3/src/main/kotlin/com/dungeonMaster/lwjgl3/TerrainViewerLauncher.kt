package com.dungeonMaster.lwjgl3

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
import com.dungeonMaster.terrainresearch.*
import java.util.ArrayDeque
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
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
    private var cameraHeight = 620.0
    private var yawDegrees = 0f
    private var pitchDegrees = -42f
    private val lodSelector = RenderLodSelector()
    private val previousLods = HashMap<ChunkKey, RenderLod>()
    private val requested = HashMap<ChunkKey, ResourceKey>()
    private val building = HashSet<ResourceKey>()
    private val built = ArrayBlockingQueue<TerrainMeshData>(32)
    private val uploadQueue = ArrayDeque<TerrainMeshData>()
    private val resources = LinkedHashMap<ResourceKey, GpuTerrain>(16, .75f, true)
    private val meshWorker = Executors.newSingleThreadExecutor { task -> Thread(task, "terrain-cpu-mesh").apply { isDaemon = true } }
    private val lodCounts = RenderLod.entries.associateWith { 0 }.toMutableMap()
    private val frameTimes = ArrayDeque<Float>()
    private var lastFrameTime = 0f
    private var lastMeshBuildMs = 0.0
    private var lastUploadMs = 0.0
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
                    Input.Keys.EQUALS, Input.Keys.PLUS -> cameraHeight = (cameraHeight * .85).coerceAtLeast(120.0)
                    Input.Keys.MINUS -> cameraHeight = (cameraHeight * 1.18).coerceAtMost(2_500.0)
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
                val generator = ExperimentalChunkGenerator(contract, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 25))
                val streaming = ChunkStreamingManager(generator, ChunkStreamingConfig())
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
        manager?.let { it.update(); updateInterest(); collectMeshes(it) }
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
        updateCamera()
    }

    private fun updateCamera() {
        camera.viewportWidth = Gdx.graphics.width.toFloat(); camera.viewportHeight = Gdx.graphics.height.toFloat()
        camera.position.set(0f, cameraHeight.toFloat(), 0f)
        val yaw = Math.toRadians(yawDegrees.toDouble())
        val pitch = Math.toRadians(pitchDegrees.toDouble())
        val direction = Vector3((sin(yaw) * cos(pitch)).toFloat(), sin(pitch).toFloat(), (-cos(yaw) * cos(pitch)).toFloat())
        camera.direction.set(direction).nor(); camera.up.set(Vector3.Y); camera.update()
    }

    private fun updateInterest() {
        manager?.updateInterest(centerInterest, SpatialInterest(WorldPosition(worldX, worldZ), 2, 3))
    }

    private fun teleport(x: Double, z: Double) { worldX = x; worldZ = z; updateCamera(); updateInterest() }

    private fun collectMeshes(streaming: ChunkStreamingManager) {
        val snapshots = streaming.lifecycle().filter { it.state == ChunkMaterializationState.ACTIVE || it.state == ChunkMaterializationState.RESTRICTED }
            .mapNotNull { it.snapshot }
        activeSnapshots = snapshots
        val activeChunkKeys = snapshots.map { it.identity.key }.toSet()
        requested.keys.retainAll(activeChunkKeys)
        val desiredKeys = HashSet<ResourceKey>()
        lodCounts.keys.forEach { lodCounts[it] = 0 }
        snapshots.forEach { snapshot ->
            val key = snapshot.identity.key
            val centerX = snapshot.bounds.minX + (snapshot.bounds.maxX - snapshot.bounds.minX) * .5
            val centerZ = snapshot.bounds.minY + (snapshot.bounds.maxY - snapshot.bounds.minY) * .5
            val distance = hypot(centerX - worldX, centerZ - worldZ)
            val lod = lodSelector.select(distance, previousLods[key]); previousLods[key] = lod; lodCounts[lod] = lodCounts.getValue(lod) + 1
            val request = ResourceKey(key, lod, snapshot.contentRevision.fingerprint)
            desiredKeys += request; requested[key] = request
            if (!resources.containsKey(request) && building.add(request) && built.remainingCapacity() + uploadQueue.size < 64) {
                meshWorker.execute {
                    val start = System.nanoTime()
                    try { built.offer(TerrainMeshBuilder.build(snapshot, lod)) } finally {
                        lastMeshBuildMs = (System.nanoTime() - start) / 1_000_000.0
                        Gdx.app.postRunnable { building.remove(request) }
                    }
                }
            }
        }
        while (built.isNotEmpty() && uploadQueue.size < 32) uploadQueue.addLast(built.poll())
        val iterator = resources.entries.iterator()
        while (resources.size > 128 && iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in desiredKeys) { entry.value.mesh.dispose(); iterator.remove() }
        }
    }

    private fun uploadMeshes() {
        val start = System.nanoTime(); var count = 0
        while (count < 2 && uploadQueue.isNotEmpty() && System.nanoTime() - start < 2_000_000L) {
            val data = uploadQueue.removeFirst(); val key = ResourceKey(data.identity.key, data.lod, data.contentFingerprint)
            if (requested[data.identity.key] != key || disposed) { count++; continue }
            val mesh = Mesh(true, data.vertexCount, data.indices.size,
                VertexAttribute(Usage.Position, 3, "a_position"), VertexAttribute(Usage.Normal, 3, "a_normal"), VertexAttribute(Usage.ColorUnpacked, 3, "a_color"))
            mesh.setVertices(interleave(data)); mesh.setIndices(data.indices)
            val old = resources.entries.firstOrNull { it.key.chunk == key.chunk && it.key != key }
            old?.value?.mesh?.dispose(); if (old != null) resources.remove(old.key)
            resources[key] = GpuTerrain(mesh, data, Vector3(), System.nanoTime()); count++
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

    private fun drawTerrain() {
        drawCalls = 0; visible = 0; culled = 0; submittedVertices = 0; submittedTriangles = 0
        shader.bind(); shader.setUniformMatrix("u_projView", camera.combined); shader.setUniformf("u_lightDir", -0.4f, -0.8f, -0.3f)
        Gdx.gl.glEnable(GL20.GL_CULL_FACE); Gdx.gl.glCullFace(GL20.GL_BACK)
        resources.forEach { (key, resource) ->
            val wanted = requested[key.chunk]
            if (wanted == null || wanted.fingerprint != key.fingerprint) return@forEach
            val originX = key.chunk.x * 250.0 - worldX
            val originZ = key.chunk.y * 250.0 - worldZ
            val translation = Vector3(originX.toFloat(), 0f, originZ.toFloat())
            resource.translation.set(translation); resource.lastUse = System.nanoTime()
            val bounds = resource.data.bounds
            val box = com.badlogic.gdx.math.collision.BoundingBox(
                Vector3(translation.x, resource.data.minElevationM.toFloat(), translation.z),
                Vector3(translation.x + (bounds.maxX - bounds.minX).toFloat(), resource.data.maxElevationM.toFloat(), translation.z + (bounds.maxY - bounds.minY).toFloat()))
            if (!camera.frustum.boundsInFrustum(box)) { culled++; return@forEach }
            visible++; drawCalls++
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
            val x = (key.chunk.x * 250.0 - worldX).toFloat(); val z = (key.chunk.y * 250.0 - worldZ).toFloat(); val size = 250f
            lines.color = if (resource.data.restricted) Color.MAGENTA else Color(1f, 1f, 1f, .5f)
            lines.line(x, 2f, z, x + size, 2f, z); lines.line(x + size, 2f, z, x + size, 2f, z + size)
            lines.line(x + size, 2f, z + size, x, 2f, z + size); lines.line(x, 2f, z + size, x, 2f, z)
        }
        val firstRegionX = floor((worldX - 8_000.0) / 16_000.0).toInt()
        val lastRegionX = floor((worldX + 8_000.0) / 16_000.0).toInt()
        val firstRegionZ = floor((worldZ - 8_000.0) / 16_000.0).toInt()
        val lastRegionZ = floor((worldZ + 8_000.0) / 16_000.0).toInt()
        lines.color = Color.CYAN
        for (regionX in firstRegionX..lastRegionX) {
            val x = (regionX * 16_000.0 - worldX).toFloat()
            lines.line(x, 3f, -8_000f, x, 3f, 8_000f)
        }
        for (regionZ in firstRegionZ..lastRegionZ) {
            val z = (regionZ * 16_000.0 - worldZ).toFloat()
            lines.line(-8_000f, 3f, z, 8_000f, 3f, z)
        }
        activeSnapshots.forEach { snapshot ->
            snapshot.waterFeatures.forEach { feature ->
                feature.position?.let { point ->
                    val x = (point.xMeters - worldX).toFloat(); val z = (point.yMeters - worldZ).toFloat()
                    lines.color = if (feature.qualified) Color.BLUE else Color.ORANGE
                    lines.line(x - 9f, 4f, z, x + 9f, 4f, z); lines.line(x, 4f, z - 9f, x, 4f, z + 9f)
                }
                feature.clippedBounds?.let { bounds ->
                    val x0 = (bounds.minX - worldX).toFloat(); val x1 = (bounds.maxX - worldX).toFloat()
                    val z0 = (bounds.minY - worldZ).toFloat(); val z1 = (bounds.maxY - worldZ).toFloat()
                    lines.color = Color.MAGENTA
                    lines.line(x0, 5f, z0, x1, 5f, z0); lines.line(x1, 5f, z0, x1, 5f, z1)
                    lines.line(x1, 5f, z1, x0, 5f, z1); lines.line(x0, 5f, z1, x0, 5f, z0)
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
            "Phase 3B.2 terrain viewer · experimental visual reconstruction", startup,
            "WASD move · +/- altitude · Q/E yaw · R/F pitch · 1 supported start · 2 seam area · 3 world edge · 4 corner",
            "World (${worldX.toLong()}, ${worldZ.toLong()}) m · FPS ${Gdx.graphics.framesPerSecond} · frame median ${"%.2f".format(median)} ms · P95 ${"%.2f".format(p95)} ms",
            "Region (${floor(worldX / 16_000).toInt()},${floor(worldZ / 16_000).toInt()}) · chunk (${floor(worldX / 250).toInt()},${floor(worldZ / 250).toInt()}) · height ${cameraHeight.toInt()}m",
            "Geo active ${view?.activeChunks ?: 0} · prefetch candidates ${view?.prefetchCandidates ?: 0} · queue ${view?.queuedRequests ?: 0} · deferred ${view?.deferredCandidates ?: 0} · in-flight ${view?.inFlightTasks ?: 0}",
            "CPU mesh pending ${built.size + building.size} · GPU uploads ${uploadQueue.size} · resident ${resources.size}/128 · visible $visible · culled $culled · draw calls $drawCalls · submitted $submittedVertices verts/$submittedTriangles tris",
            "LOD near ${lodCounts[RenderLod.NEAR]} · medium ${lodCounts[RenderLod.MEDIUM]} · far ${lodCounts[RenderLod.FAR]} · GPU estimate ${resources.values.sumOf { it.data.estimatedBytes } / 1024} KiB · CPU snapshots est ${view?.estimatedRetainedSnapshotBytes?.div(1024) ?: 0} KiB",
            "Last geo ${"%.1f".format((view?.lastMaterializationNanos ?: 0L) / 1e6)} ms · mesh ${"%.2f".format(lastMeshBuildMs)} ms · upload ${"%.2f".format(lastUploadMs)} ms · overruns ${uploadOverruns + (view?.completionBudgetOverruns ?: 0)} · restricted ${view?.restrictedChunks ?: 0}",
            "Provider L1 hits ${view?.l1ProviderCache?.hits ?: 0} · misses ${view?.l1ProviderCache?.misses ?: 0} · cached ${view?.l1ProviderCache?.currentEntries ?: 0}",
            "Conditioned source samples; visual triangulation only. Elevation tint is diagnostic, not a biome classification."
        )
        var y = Gdx.graphics.height - 18f; lines.forEach { font.draw(batch, it, 12f, y); y -= 20f }; batch.end()
    }

    override fun resize(width: Int, height: Int) { camera.viewportWidth = width.toFloat(); camera.viewportHeight = height.toFloat(); camera.update() }
    override fun dispose() {
        disposed = true; manager?.close(); meshWorker.shutdownNow()
        resources.values.forEach { it.mesh.dispose() }; resources.clear()
        shader.dispose(); batch.dispose(); font.dispose(); lines.dispose()
    }

    companion object {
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
