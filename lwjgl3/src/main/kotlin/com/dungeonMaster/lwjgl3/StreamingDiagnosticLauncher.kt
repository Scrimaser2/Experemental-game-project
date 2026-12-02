package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.dungeonMaster.terrainresearch.ChunkConfig
import com.dungeonMaster.terrainresearch.ChunkKey
import com.dungeonMaster.terrainresearch.ChunkStreamingConfig
import com.dungeonMaster.terrainresearch.ChunkStreamingManager
import com.dungeonMaster.terrainresearch.CachedRegionalTerrainProvider
import com.dungeonMaster.terrainresearch.ExperimentalChunkGenerator
import com.dungeonMaster.terrainresearch.InterestSourceId
import com.dungeonMaster.terrainresearch.L1SpatialContract
import com.dungeonMaster.terrainresearch.SpatialInterest
import com.dungeonMaster.terrainresearch.WorldPosition
import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.ScreenAdapter
import kotlin.math.floor
import kotlin.math.max

/** Opt-in desktop diagnostic; run StreamingDiagnosticLauncher without changing Main or production launch behavior. */
object StreamingDiagnosticLauncher {
    @JvmStatic fun main(args: Array<String>) {
        if (StartupHelper.startNewJvmIfRequired()) return
        Lwjgl3Application(StreamingDiagnosticGame(), Lwjgl3ApplicationConfiguration().apply {
            setTitle("Phase 3B.1 Chunk Streaming Diagnostic")
            setWindowedMode(1440, 900)
            useVsync(true)
            setForegroundFPS(60)
        })
    }
}

private class StreamingDiagnosticGame : Game() {
    override fun create() { setScreen(StreamingDiagnosticScreen()) }
}

private class StreamingDiagnosticScreen : ScreenAdapter() {
    private val camera = OrthographicCamera()
    private val hudCamera = OrthographicCamera()
    private lateinit var shapes: ShapeRenderer
    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    @Volatile private var manager: ChunkStreamingManager? = null
    @Volatile private var startup = "Initializing seed 24301 provider…"
    @Volatile private var disposed = false
    private var x = 168_000.0 + 1_000.0
    private var y = 304_000.0 + 1_000.0
    private var activeRadius = 2
    private var prefetch = true
    private var chunkBoundaries = true
    private var regionBoundaries = true
    private var paused = false
    private val panSpeed = 700.0
    private var lastInterestChunk: ChunkKey? = null
    private var lastInterestRadius = -1
    private var lastPrefetchEnabled: Boolean? = null
    private val interestId = InterestSourceId("diagnostic-camera")

    override fun show() {
        shapes = ShapeRenderer(); batch = SpriteBatch(); font = BitmapFont()
        camera.setToOrtho(false, Gdx.graphics.width.toFloat() * 2.2f, Gdx.graphics.height.toFloat() * 2.2f)
        camera.position.set(x.toFloat(), y.toFloat(), 0f); camera.update()
        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun keyDown(keycode: Int): Boolean {
                when (keycode) {
                    Input.Keys.NUM_1 -> teleport(168_000.0 + 1_000.0, 304_000.0 + 1_000.0)
                    Input.Keys.NUM_2 -> teleport(176_000.0, 304_000.0)
                    Input.Keys.NUM_3 -> teleport(349_500.0, 349_500.0)
                    Input.Keys.NUM_4 -> teleport(10_000.0, 10_000.0)
                    Input.Keys.COMMA -> activeRadius = max(0, activeRadius - 1)
                    Input.Keys.PERIOD -> activeRadius = (activeRadius + 1).coerceAtMost(4)
                    Input.Keys.P -> prefetch = !prefetch
                    Input.Keys.B -> chunkBoundaries = !chunkBoundaries
                    Input.Keys.R -> regionBoundaries = !regionBoundaries
                    Input.Keys.SPACE -> { paused = !paused; manager?.setSchedulingPaused(paused) }
                    Input.Keys.C -> manager?.clearEligibleInactiveCache()
                    Input.Keys.EQUALS, Input.Keys.PLUS -> camera.zoom = (camera.zoom * .8f).coerceAtLeast(.3f)
                    Input.Keys.MINUS -> camera.zoom = (camera.zoom * 1.25f).coerceAtMost(6f)
                }
                return true
            }
        }
        Thread({
            try {
                val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 8)
                val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
                val generator = ExperimentalChunkGenerator(l1, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 25))
                val streamingManager = ChunkStreamingManager(generator, ChunkStreamingConfig())
                if (disposed) streamingManager.close() else {
                    manager = streamingManager
                    Gdx.app.postRunnable { if (!disposed) updateInterest() }
                }
                startup = "Ready · seed 24301 · elevation shown as nearest-cell baseline"
            } catch (failure: Throwable) {
                startup = "Provider failed: ${failure::class.simpleName}: ${failure.message}"
            }
        }, "streaming-diagnostic-bootstrap").apply { isDaemon = true; start() }
    }

    override fun render(delta: Float) {
        val streaming = manager
        if (streaming != null) {
            if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) y += panSpeed * delta * camera.zoom
            if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) y -= panSpeed * delta * camera.zoom
            if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) x -= panSpeed * delta * camera.zoom
            if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) x += panSpeed * delta * camera.zoom
            x = x.coerceIn(0.0, 350_000.0); y = y.coerceIn(0.0, 350_000.0)
            camera.position.set(x.toFloat(), y.toFloat(), 0f); camera.update()
            updateInterest()
            streaming.update()
        }
        Gdx.gl.glClearColor(.055f, .065f, .08f, 1f); Gdx.gl.glClear(16384)
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        streaming?.lifecycle()?.forEach { view ->
            val key = view.key.chunk
            val size = 250f
            val color = when (view.state.name) {
                "QUEUED" -> Color.YELLOW; "GENERATING" -> Color.ORANGE; "ACTIVE" -> Color(0.12f, .58f, .22f, 1f)
                "CACHED" -> Color(0.1f, .34f, .38f, 1f); "RESTRICTED" -> Color.PURPLE; "FAILED" -> Color.RED
                else -> Color.DARK_GRAY
            }
            shapes.color = color
            shapes.rect(key.x * size, key.y * size, size, size)
            view.snapshot?.let { snapshot ->
                val xs = snapshot.sampleXCoordinatesM; val ys = snapshot.sampleYCoordinatesM
                val stepX = max(1, snapshot.width / 11); val stepY = max(1, snapshot.height / 11)
                for (iy in 0 until snapshot.height step stepY) for (ix in 0 until snapshot.width step stepX) {
                    val elevation = snapshot.originalAt(iy * snapshot.width + ix)
                    val shade = ((elevation + 100.0) / 4_000.0).toFloat().coerceIn(.08f, .8f)
                    shapes.color = if (snapshot.gameplaySuitability.name == "UNSUITABLE") Color(.45f, .08f, .5f, 1f) else Color(shade, shade * .85f, shade * .58f, 1f)
                    shapes.circle(xs[ix].toFloat(), ys[iy].toFloat(), 7f)
                }
                snapshot.waterFeatures.forEach { feature ->
                    feature.position?.let { point ->
                        shapes.color = Color.BLUE
                        shapes.circle(point.xMeters.toFloat(), point.yMeters.toFloat(), 12f)
                    }
                    feature.clippedBounds?.let { bounds ->
                        shapes.color = Color.PURPLE
                        shapes.rectLine(bounds.minX.toFloat(), bounds.minY.toFloat(), bounds.maxX.toFloat(), bounds.minY.toFloat(), 3f)
                        shapes.rectLine(bounds.maxX.toFloat(), bounds.minY.toFloat(), bounds.maxX.toFloat(), bounds.maxY.toFloat(), 3f)
                        shapes.rectLine(bounds.maxX.toFloat(), bounds.maxY.toFloat(), bounds.minX.toFloat(), bounds.maxY.toFloat(), 3f)
                        shapes.rectLine(bounds.minX.toFloat(), bounds.maxY.toFloat(), bounds.minX.toFloat(), bounds.minY.toFloat(), 3f)
                    }
                }
            }
        }
        if (chunkBoundaries) {
            shapes.color = Color(1f, 1f, 1f, .55f)
            val minX = floor((x - camera.viewportWidth * camera.zoom / 2) / 250).toInt() - 1
            val maxX = floor((x + camera.viewportWidth * camera.zoom / 2) / 250).toInt() + 1
            val minY = floor((y - camera.viewportHeight * camera.zoom / 2) / 250).toInt() - 1
            val maxY = floor((y + camera.viewportHeight * camera.zoom / 2) / 250).toInt() + 1
            for (ix in minX..maxX) shapes.rectLine(ix * 250f, minY * 250f, ix * 250f, maxY * 250f, 1f)
            for (iy in minY..maxY) shapes.rectLine(minX * 250f, iy * 250f, maxX * 250f, iy * 250f, 1f)
        }
        if (regionBoundaries) {
            shapes.color = Color.CYAN
            for (line in 0..22) {
                shapes.rectLine(line * 16_000f, 0f, line * 16_000f, 350_000f, 2f)
                shapes.rectLine(0f, line * 16_000f, 350_000f, line * 16_000f, 2f)
            }
            shapes.rectLine(350_000f, 0f, 350_000f, 350_000f, 3f)
            shapes.rectLine(0f, 350_000f, 350_000f, 350_000f, 3f)
        }
        val centerChunkX = floor(x / 250).toInt(); val centerChunkY = floor(y / 250).toInt()
        val activeMinX = ((centerChunkX - activeRadius) * 250f).coerceAtLeast(0f); val activeMinY = ((centerChunkY - activeRadius) * 250f).coerceAtLeast(0f)
        val activeMaxX = ((centerChunkX + activeRadius + 1) * 250f).coerceAtMost(350_000f); val activeMaxY = ((centerChunkY + activeRadius + 1) * 250f).coerceAtMost(350_000f)
        shapes.color = Color.YELLOW
        shapes.rectLine(activeMinX, activeMinY, activeMaxX, activeMinY, 3f)
        shapes.rectLine(activeMaxX, activeMinY, activeMaxX, activeMaxY, 3f)
        shapes.rectLine(activeMaxX, activeMaxY, activeMinX, activeMaxY, 3f)
        shapes.rectLine(activeMinX, activeMaxY, activeMinX, activeMinY, 3f)
        if (prefetch) {
            val radius = max(activeRadius, 3)
            val prefetchMinX = ((centerChunkX - radius) * 250f).coerceAtLeast(0f); val prefetchMinY = ((centerChunkY - radius) * 250f).coerceAtLeast(0f)
            val prefetchMaxX = ((centerChunkX + radius + 1) * 250f).coerceAtMost(350_000f); val prefetchMaxY = ((centerChunkY + radius + 1) * 250f).coerceAtMost(350_000f)
            shapes.color = Color.BLUE
            shapes.rectLine(prefetchMinX, prefetchMinY, prefetchMaxX, prefetchMinY, 2f)
            shapes.rectLine(prefetchMaxX, prefetchMinY, prefetchMaxX, prefetchMaxY, 2f)
            shapes.rectLine(prefetchMaxX, prefetchMaxY, prefetchMinX, prefetchMaxY, 2f)
            shapes.rectLine(prefetchMinX, prefetchMaxY, prefetchMinX, prefetchMinY, 2f)
        }
        shapes.color = Color(1f, .92f, .15f, 1f)
        shapes.circle(x.toFloat(), y.toFloat(), 12f)
        shapes.end()
        hudCamera.setToOrtho(false, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        hudCamera.update()
        batch.projectionMatrix = hudCamera.combined
        batch.begin()
        val state = streaming?.statistics()
        val regionX = floor(x / 16_000).toInt(); val regionY = floor(y / 16_000).toInt()
        val chunkX = floor(x / 250).toLong(); val chunkY = floor(y / 250).toLong()
        val lines = listOf(
            "Phase 3B.1 · Experimental baseline terrain (nearest-cell elevation)", startup,
            "World (${x.toLong()}, ${y.toLong()}) m · region ($regionX,$regionY) · chunk ($chunkX,$chunkY)",
            "Active radius: $activeRadius · prefetch: ${if (prefetch) "on" else "off"} · zoom ${"%.2f".format(camera.zoom)}",
            state?.let { "required ${it.requiredChunks} · prefetch ${it.prefetchCandidates} · queued ${it.queuedRequests} · running ${it.inFlightTasks} · active ${it.activeChunks} · cached ${it.cachedInactiveChunks}" } ?: "Waiting for provider…",
            state?.let { "done ${it.completedRequests} · dedup ${it.deduplicatedRequests} · cancelled ${it.cancelledQueuedRequests} · stale ${it.discardedStaleResults} · fail ${it.failedRequests} · cache ${it.cacheHits}/${it.cacheMisses}" } ?: "",
            state?.let { "retained estimate ${it.estimatedRetainedSnapshotBytes / 1024} KiB · queue high ${it.queueHighWaterMark} · deferred ${it.deferredCandidates} · queue wait ${it.lastQueueWaitNanos / 1_000_000.0} ms" } ?: "",
            state?.let { "latest materialization ${it.lastMaterializationNanos / 1_000_000.0} ms · end-to-end ${it.lastEndToEndNanos / 1_000_000.0} ms · worker ${"%.1f".format(it.workerUtilizationPercent)}% · L1 hits ${it.l1ProviderCache?.hits ?: 0}" } ?: "",
            "Tiles: queued yellow · generating orange · active green · cached cyan · restricted purple · failed red · active boundary yellow · prefetch boundary blue",
            "WASD/arrows move · +/- zoom · 1 supported area · 2 region edge · 3 world edge · 4 corner · ,/. radius · P prefetch · B/R bounds · Space pause · C clear cache"
        )
        font.color = Color.WHITE
        var lineY = Gdx.graphics.height - 18f
        lines.forEach { font.draw(batch, it, 12f, lineY); lineY -= 20f }
        batch.end()
    }

    private fun teleport(nx: Double, ny: Double) { x = nx; y = ny; updateInterest() }
    private fun updateInterest() {
        val chunk = ChunkKey(floor(x / 250).toLong(), floor(y / 250).toLong())
        if (chunk == lastInterestChunk && activeRadius == lastInterestRadius && prefetch == lastPrefetchEnabled) return
        manager?.updateInterest(interestId, SpatialInterest(WorldPosition(x, y), activeRadius, max(activeRadius, 3), prefetchEnabled = prefetch))
        lastInterestChunk = chunk; lastInterestRadius = activeRadius; lastPrefetchEnabled = prefetch
    }
    override fun resize(width: Int, height: Int) {
        camera.setToOrtho(false, width * 2.2f, height * 2.2f)
        hudCamera.setToOrtho(false, width.toFloat(), height.toFloat())
    }
    override fun dispose() { disposed = true; manager?.close(); shapes.dispose(); batch.dispose(); font.dispose() }
}
