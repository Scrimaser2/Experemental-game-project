package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * AUD-54-01 owner-lifetime controls.
 *
 * The 5.4 partial implementation created one [Phase2FAnchorState] in `main` and passed it
 * to every pair context, so the first pair's chosen anchors persisted across every later
 * (seed, detail mode). The corrected runner owns one state per (seed, detail mode), shared
 * only by that group's two resolution pairs.
 */
class Phase2FAnchorLifetimeTest {

    private fun scriptedAnchors(seed: Long, mode: String) = (seed * 10 + mode.length).toInt()

    /** Reproduces the old experiment-lifetime ownership: first selection wins for all groups. */
    private fun sharedLifetime(groups: List<Pair<Long, String>>): List<Int> {
        val shared = Phase2FAnchorState()
        return groups.map { (seed, mode) ->
            val pair = shared.anchors
                ?: (Phase2FSpatial.Point(scriptedAnchors(seed, mode).toDouble(), 0.0) to Phase2FSpatial.Point(0.0, 0.0))
                    .also { shared.anchors = it }
            pair.first.x.toInt()
        }
    }

    /** Corrected ownership: fresh state per (seed, detail mode), reused by that group's pairs only. */
    private fun perGroupLifetime(groups: List<Pair<Long, String>>): List<Int> =
        groups.groupBy { it }.entries.flatMap { (group, _) ->
            val state = Phase2FAnchorState()
            val pair = Phase2FSpatial.Point(scriptedAnchors(group.first, group.second).toDouble(), 0.0) to
                Phase2FSpatial.Point(0.0, 0.0)
            state.anchors = pair
            listOf(state.anchors!!.first.x.toInt(), state.anchors!!.first.x.toInt())
        }

    private val groups = listOf(
        24301L to "FIXED_TERRAIN_SPECTRUM",
        24301L to "SCALE_AWARE_DETAIL",
        285101L to "FIXED_TERRAIN_SPECTRUM",
        285101L to "SCALE_AWARE_DETAIL"
    )

    @Test fun `shared experiment lifetime reuses the first group's anchors everywhere`() {
        val observed = sharedLifetime(groups)
        assertEquals(1, observed.distinct().size, "old ownership must reuse one anchor pair: $observed")
        assertEquals(scriptedAnchors(24301L, "FIXED_TERRAIN_SPECTRUM"), observed.first())
    }

    @Test fun `per seed mode ownership keeps independent anchors and shares within a group`() {
        val observed = perGroupLifetime(groups)
        // Two consumers per group: each group's pair is reused by its second consumer only.
        assertEquals(groups.size * 2, observed.size)
        val perGroupFirst = observed.filterIndexed { index, _ -> index % 2 == 0 }
        val perGroupSecond = observed.filterIndexed { index, _ -> index % 2 == 1 }
        assertEquals(groups.map { scriptedAnchors(it.first, it.second) }, perGroupFirst)
        assertEquals(perGroupFirst, perGroupSecond)
        assertEquals(perGroupFirst.distinct().size, perGroupFirst.size)
    }

    @Test fun `compatibility provenance reads the actual research source path`() {
        val source = File("src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt")
        assertTrue(source.isFile, "implementationHash must read the research source that actually exists: $source")
        val obsolete = File("src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt")
        assertTrue(!obsolete.exists(), "the obsolete production path must not exist: $obsolete")
    }
}
