package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import java.security.MessageDigest

internal object Phase2FHash {
    fun experimentConfigHash(selected: List<Long>): String =
        sha256("$PHASE2F_EXTENT|$PHASE2F_COMMON|$PHASE2F_SIZES|$PHASE2F_DETAIL_MODES|$selected|bootstrap=2000:24301|thresholds=0.98,25,50,0.90,2000,5000,0.80,0.75,2.0")

    fun sourceHash(): String {
        val paths = listOf(
            "core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt",
            "core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt",
            "core/src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt",
            "core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt",
            "core/src/main/kotlin/com/dungeonMaster/generation/BiomeResolver.kt"
        )
        return sha256(paths.joinToString("\n") { p -> "$p\n${File(p).takeIf { it.isFile }?.readText().orEmpty()}" })
    }

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
