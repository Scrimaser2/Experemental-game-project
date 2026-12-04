package com.dungeonMaster.lwjgl3

import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.terrain.GameplayTerrainSurface
import com.dungeonMaster.terrain.ReconstructedGameplayTerrainSurface
import com.dungeonMaster.terrain.TerrainSurfaceConfig

/** Render-thread registry for immutable per-snapshot gameplay surface adapters. */
internal class TerrainSurfaceRegistry {
    private val surfaces = HashMap<ChunkKey, GameplayTerrainSurface>()

    fun retain(activeKeys: Set<ChunkKey>) {
        surfaces.keys.retainAll(activeKeys)
    }

    fun resolve(snapshot: ExperimentalChunkSnapshot, config: TerrainSurfaceConfig): GameplayTerrainSurface =
        surfaces.getOrPut(snapshot.identity.key) { ReconstructedGameplayTerrainSurface(snapshot, config) }

    operator fun get(key: ChunkKey): GameplayTerrainSurface? = surfaces[key]
    val size: Int get() = surfaces.size
}
