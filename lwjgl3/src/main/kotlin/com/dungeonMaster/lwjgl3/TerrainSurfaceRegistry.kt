package com.dungeonMaster.lwjgl3

import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.CanonicalSurfaceId
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.terrain.GameplayTerrainSurface
import com.dungeonMaster.terrain.ReconstructedGameplayTerrainSurface
import com.dungeonMaster.terrain.TerrainSurfaceConfig

/** Render-thread registry for immutable per-snapshot gameplay surface adapters. */
internal class TerrainSurfaceRegistry {
    private data class SurfaceKey(
        val identity: CanonicalSurfaceId,
        val sourceRevisions: List<String>
    )

    private val surfaces = HashMap<SurfaceKey, GameplayTerrainSurface>()
    private val latestByChunk = HashMap<ChunkKey, SurfaceKey>()

    fun retain(activeKeys: Set<ChunkKey>) {
        surfaces.keys.removeIf { it.identity.location.coordinates !in activeKeys }
        latestByChunk.keys.retainAll(activeKeys)
    }

    fun clear() {
        surfaces.clear()
        latestByChunk.clear()
    }

    fun resolve(snapshot: ExperimentalChunkSnapshot, config: TerrainSurfaceConfig): GameplayTerrainSurface {
        val chunk = snapshot.identity.key
        val canonicalIdentity = CanonicalSurfaceId(snapshot.identity.spatialChunkId,
            snapshot.contentRevision.sourceContentRevision, config.toString(), config.algorithmVersion)
        val key = SurfaceKey(canonicalIdentity, snapshot.contentRevision.sourceRevisions)
        // A runtime has one current owner for each spatial chunk. Retire obsolete revisions
        // immediately so a same-coordinate world replacement cannot keep or reuse them.
        surfaces.keys.removeIf { it.identity.location.coordinates == chunk && it != key }
        val surface = surfaces.getOrPut(key) { ReconstructedGameplayTerrainSurface(snapshot, config) }
        latestByChunk[chunk] = key
        return surface
    }

    operator fun get(key: ChunkKey): GameplayTerrainSurface? = latestByChunk[key]?.let(surfaces::get)
    val size: Int get() = surfaces.size
}
