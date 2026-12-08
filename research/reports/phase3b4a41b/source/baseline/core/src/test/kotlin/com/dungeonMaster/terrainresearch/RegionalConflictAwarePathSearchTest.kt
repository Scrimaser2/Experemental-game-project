package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.regionalstage.RegionalConflictAwarePathSearch
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RegionalConflictAwarePathSearchTest {
    private val search = RegionalConflictAwarePathSearch()

    @Test
    fun `search preserves the deterministic conflict free corridor`() {
        val outcome = search.findPath(
            start = 0,
            end = 4,
            destination = 7,
            destinations = IntArray(5) { 7 },
            terminals = setOf(0, 4),
            width = 5,
            height = 1,
            elevationM = DoubleArray(5),
            fixedEdges = emptyMap(),
            conditioningReferenceM = DoubleArray(5)
        )

        assertEquals("PASS", outcome?.result?.status)
        assertEquals(listOf(0, 1, 2, 3, 4), outcome?.result?.path?.toList())
        assertEquals(5, outcome?.eligibleCellCount)
    }

    @Test
    fun `search rejects a corridor blocked by an existing downstream edge`() {
        val outcome = search.findPath(
            start = 0,
            end = 2,
            destination = 7,
            destinations = IntArray(3) { 7 },
            terminals = emptySet(),
            width = 3,
            height = 1,
            elevationM = DoubleArray(3),
            fixedEdges = mapOf(1 to 0),
            conditioningReferenceM = DoubleArray(3)
        )

        assertEquals("NO_VALID_PATH", outcome?.result?.status)
        assertNull(outcome?.result?.path)
    }
}
