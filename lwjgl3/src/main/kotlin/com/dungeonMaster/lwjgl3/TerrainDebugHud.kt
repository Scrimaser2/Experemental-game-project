package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import com.dungeonMaster.runtime.streaming.ChunkStreamingStatistics

/** Owns debug HUD presentation resources and formats one immutable per-frame view of viewer state. */
internal class TerrainDebugHud : AutoCloseable {
    private val batch = SpriteBatch()
    private val font = BitmapFont()

    fun render(state: TerrainViewerHudSnapshot) {
        val lines = listOf(
            "Phase 3B.4a.2 terrain surface viewer · experimental reconstructed gameplay surface", state.status,
            "WASD move · +/- altitude · Q/E yaw · R/F pitch · O absolute/relative · C culling · HOME reset · 1-4 locations",
            TerrainHudFormatter.frameLine(state.worldX, state.worldZ, state.fps,
                state.performance.medianFrameMs.toFloat(), state.performance.p95FrameMs.toFloat()),
            TerrainHudFormatter.worldLine(state.worldX, state.worldZ, state.regionSizeM, state.chunkX, state.chunkZ,
                state.groundElevationM, state.groundLoaded, state.cameraY, state.absoluteElevationMode, state.cameraHeightM),
            TerrainHudFormatter.streamingLine(state.streaming),
            TerrainHudFormatter.queues(state.cpuQueue, state.cpuCapacity, state.completed, state.completionCapacity,
                state.uploadQueue, state.uploadCapacity, state.resident, state.gpuBudget, state.reserved,
                state.visible, state.culled, state.cullingEnabled),
            TerrainHudFormatter.gpu(state.lodNear, state.lodMedium, state.lodFar,
                state.residentBytes, state.reservedBytes, state.gpuEstimatedBytes, state.uploadFailures,
                state.deferred, state.permanentlyInadmissible, state.gpuCreates, state.disposalAttempts,
                state.disposalFailure),
            TerrainHudFormatter.timing(state.streaming, state.meshQueueWaitMs, state.meshBuildMs,
                state.gpuQueueWaitMs, state.gpuUploadMs, state.performance.firstTerrainVisibleMs),
            TerrainHudFormatter.provider(state.streaming),
            "Shared bilinear + bounded deterministic detail surface; 5 m gameplay samples. Purple means restricted source. Magenta outlines are source diagnostics, not terrain projection."
        )
        batch.projectionMatrix = Matrix4().setToOrtho2D(0f, 0f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        batch.begin()
        font.color = Color.WHITE
        var y = Gdx.graphics.height - 18f
        lines.forEach { font.draw(batch, it, 12f, y); y -= 20f }
        batch.end()
    }

    override fun close() {
        try { batch.dispose() } finally { font.dispose() }
    }
}

/** Values are captured by the screen once per frame; this presentation component does not retain mutable services. */
internal data class TerrainViewerHudSnapshot(
    val status: String,
    val worldX: Double,
    val worldZ: Double,
    val fps: Int,
    val performance: TerrainViewerPerformanceSnapshot,
    val regionSizeM: Double,
    val chunkX: Long,
    val chunkZ: Long,
    val groundElevationM: Double?,
    val groundLoaded: Boolean,
    val cameraY: Float,
    val absoluteElevationMode: Boolean,
    val cameraHeightM: Double,
    val streaming: ChunkStreamingStatistics?,
    val cpuQueue: Int,
    val cpuCapacity: Int,
    val completed: Int,
    val completionCapacity: Int,
    val uploadQueue: Int,
    val uploadCapacity: Int,
    val resident: Int,
    val gpuBudget: Int,
    val reserved: Int,
    val visible: Int,
    val culled: Int,
    val cullingEnabled: Boolean,
    val lodNear: Int,
    val lodMedium: Int,
    val lodFar: Int,
    val residentBytes: Long,
    val reservedBytes: Long,
    val gpuEstimatedBytes: Long,
    val uploadFailures: Int,
    val deferred: Int,
    val permanentlyInadmissible: Int,
    val gpuCreates: Long,
    val disposalAttempts: Long,
    val disposalFailure: String?,
    val meshQueueWaitMs: Double,
    val meshBuildMs: Double,
    val gpuQueueWaitMs: Double,
    val gpuUploadMs: Double
)
