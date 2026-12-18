package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.generation.HydrologyConfig
import java.security.MessageDigest

/**
 * Bounded spatial-transit qualification and conflict replay.
 *
 * The object keeps only the external entrypoint identity and the fingerprint contract consumed by
 * tests, Stage C replay and benchmark support. Execution is owned by [ReplayDriver] and its
 * per-seed/per-transfer collaborators.
 */
object TerrainHierarchyPhase3A2bReplay {
    @JvmStatic fun main(args: Array<String>) = ReplayDriver.run(args)

    internal fun hashResult(result: RegionalTerrainResult): String = ReplayHashes.hashResult(result)

    internal fun hashResultComponents(
        result: RegionalTerrainResult,
        seed: Long,
        hydrologyConfig: HydrologyConfig,
        config: RegionalTerrainConfig
    ): Map<String, String> = ReplayComponentHashes.hashResultComponents(result, seed, hydrologyConfig, config)

    internal data class RegionalStateFingerprint(
        val sha256: String,
        val components: Map<String, String>
    )

    /** Composite v2 fingerprint: whole-state hash plus every canonical component hash. */
    internal fun regionalStateFingerprint(
        result: RegionalTerrainResult,
        seed: Long,
        hydrologyConfig: HydrologyConfig,
        regionalConfig: RegionalTerrainConfig,
        existingWholeStateHash: String = hashResult(result)
    ): RegionalStateFingerprint {
        val components = hashResultComponents(result, seed, hydrologyConfig, regionalConfig)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("regional-physical-state-v2|$seed|$existingWholeStateHash\n".toByteArray(Charsets.UTF_8))
        components.toSortedMap().forEach { (component, hash) ->
            digest.update("$component|$hash\n".toByteArray(Charsets.UTF_8))
        }
        return RegionalStateFingerprint(digest.digest().joinToString("") { "%02x".format(it) }, components)
    }
}
