package com.dungeonMaster.spatial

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
    }

    companion object { val BASELINE = WorldSpatialConfig() }
}
