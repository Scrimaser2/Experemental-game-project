package com.dungeonMaster.terrainresearch

import java.io.File
import java.security.MessageDigest

/**
 * Source revision and dirty-worktree fingerprint recorded in qualification checkpoints.
 *
 * The fingerprinted path list is part of the checkpoint schema and is preserved exactly, even
 * where a listed path no longer exists in the research source layout.
 */
internal class ReplayProvenance(val sourceRevision: String, val dirtyWorktreeFingerprint: String) {
    companion object {
        fun capture(): ReplayProvenance {
            val sourceRevision = runCatching {
                ProcessBuilder("git", "rev-parse", "HEAD").directory(File(".")).start()
                    .inputStream.bufferedReader().readText().trim()
            }.getOrDefault("UNKNOWN_REVISION")
            val dirtyWorktreeFingerprint = MessageDigest.getInstance("SHA-256").let { digest ->
                listOf(
                    "core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalLakeShoreline.kt",
                    "core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalTerrainGenerator.kt",
                    "core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt",
                    "core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt"
                ).forEach { path ->
                    digest.update(path.toByteArray())
                    val file = File(path)
                    if (file.isFile) digest.update(file.readBytes())
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
            return ReplayProvenance(sourceRevision, dirtyWorktreeFingerprint)
        }
    }
}
