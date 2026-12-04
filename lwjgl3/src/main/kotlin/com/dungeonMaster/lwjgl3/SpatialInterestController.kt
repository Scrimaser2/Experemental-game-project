package com.dungeonMaster.lwjgl3

import com.dungeonMaster.runtime.streaming.InterestSourceId
import com.dungeonMaster.runtime.streaming.SpatialInterest
import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.WorldPosition
import com.dungeonMaster.spatial.WorldSpatialConfig
import kotlin.math.floor

/** Publishes camera interest only after the active runtime accepts it. */
internal class SpatialInterestController(
    private val spatialConfig: WorldSpatialConfig,
    private val radiusChunks: Int,
    private val sourceId: InterestSourceId = InterestSourceId("terrain-viewer-camera")
) {
    private val publication = InterestPublicationTracker()

    init { require(radiusChunks >= 0) }

    fun publishIfChanged(position: WorldPosition, submit: (InterestSourceId, SpatialInterest) -> Unit): Boolean {
        val center = ChunkKey(chunkIndex(position.xMeters), chunkIndex(position.yMeters))
        return publication.publishIfChanged(center) {
            submit(sourceId, SpatialInterest(position, radiusChunks, radiusChunks, prefetchEnabled = false))
        }
    }

    fun invalidate() = publication.invalidate()

    private fun chunkIndex(coordinateM: Double): Long =
        floor(coordinateM.coerceAtMost(Math.nextDown(spatialConfig.worldExtentM)) / spatialConfig.chunkSizeM).toLong()
}
