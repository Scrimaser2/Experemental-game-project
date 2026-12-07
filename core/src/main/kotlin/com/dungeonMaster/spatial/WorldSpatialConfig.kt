package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionId
import kotlin.math.ceil
import kotlin.math.floor

/** Authoritative dimensions shared by geography, chunking, and runtime spatial queries. */
data class WorldSpatialConfig(
    val worldExtentM: Double = 350_000.0,
    val regionSizeM: Double = 16_000.0,
    val chunkSizeM: Int = 250,
    val sourceCellSizeM: Int = 250
) {
    init {
        require(worldExtentM > 0.0 && worldExtentM.isFinite())
        require(regionSizeM > 0.0 && regionSizeM.isFinite())
        require(chunkSizeM > 0 && sourceCellSizeM > 0)
        require(ceil(worldExtentM / regionSizeM) <= Int.MAX_VALUE) { "Region grid exceeds supported integer coordinates" }
        require(ceil(worldExtentM / chunkSizeM) <= Long.MAX_VALUE.toDouble()) { "Chunk grid exceeds supported long coordinates" }
    }

    companion object { val BASELINE = WorldSpatialConfig() }
}

/** Canonical ownership and geometry rules for the square world/region/chunk grids. */
class WorldCoordinateSystem(val config: WorldSpatialConfig) {
    val worldBounds = SpatialBounds(0.0, 0.0, config.worldExtentM, config.worldExtentM)
    val regionCount: Int = ceil(config.worldExtentM / config.regionSizeM).toInt()
    val chunkCount: Long = ceil(config.worldExtentM / config.chunkSizeM).toLong()

    init { require(regionCount > 0 && chunkCount > 0) }

    /** Internal boundaries belong to the positive-side cell; the exact world maximum belongs to the final cell. */
    fun regionAt(position: WorldPosition): RegionId {
        require(ownsWorldPosition(position)) { "Position outside world" }
        val last = regionCount - 1
        val x = if (position.xMeters == config.worldExtentM) last else floor(position.xMeters / config.regionSizeM).toInt()
        val y = if (position.yMeters == config.worldExtentM) last else floor(position.yMeters / config.regionSizeM).toInt()
        return RegionId(x, y)
    }

    fun chunkAt(position: WorldPosition): ChunkKey {
        require(ownsWorldPosition(position)) { "Position outside world" }
        return ChunkKey(chunkIndex(position.xMeters), chunkIndex(position.yMeters))
    }

    fun chunkIndex(coordinateM: Double): Long {
        require(coordinateM.isFinite() && coordinateM in 0.0..config.worldExtentM) { "Coordinate outside world" }
        return if (coordinateM == config.worldExtentM) chunkCount - 1 else floor(coordinateM / config.chunkSizeM).toLong()
    }

    /** Returns the world-clipped bounds for a chunk, or null when it has no world intersection. */
    fun chunkBounds(key: ChunkKey): SpatialBounds? {
        val size = config.chunkSizeM.toDouble()
        val minX = key.x.toDouble() * size
        val minY = key.y.toDouble() * size
        val maxX = minX + size
        val maxY = minY + size
        if (minX >= config.worldExtentM || minY >= config.worldExtentM || maxX <= 0.0 || maxY <= 0.0) return null
        return SpatialBounds(minX.coerceAtLeast(0.0), minY.coerceAtLeast(0.0),
            maxX.coerceAtMost(config.worldExtentM), maxY.coerceAtMost(config.worldExtentM))
    }

    fun ownsWorldPosition(position: WorldPosition): Boolean =
        position.xMeters in 0.0..config.worldExtentM && position.yMeters in 0.0..config.worldExtentM
}
