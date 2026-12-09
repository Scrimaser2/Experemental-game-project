package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.regionalstage.RegionalConflictAwarePathSearch
import com.dungeonMaster.geography.OwnedRegionBounds
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionOwnership
import com.dungeonMaster.geography.regionalstage.RegionalRouteOwnershipState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingPortState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingSourceState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingInput
import com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RegionalConflictAwarePathSearchTest {
    private val search = RegionalConflictAwarePathSearch()

    @Test
    fun `search preserves the deterministic conflict free corridor`() {
        val outcome = search.findPath(
            0, 4, 7, IntArray(5) { 7 }, input(5, 1), workspace(setOf(0, 4)), emptyMap()
        )

        assertEquals(listOf(0, 1, 2, 3, 4), outcome?.toList())
    }

    @Test
    fun `search rejects a corridor blocked by an existing downstream edge`() {
        val blockedWorkspace = workspace(emptySet())
        blockedWorkspace.mandatoryDownstream[1] = 0
        val outcome = search.findPath(
            0, 2, 7, IntArray(3) { 7 }, input(3, 1), blockedWorkspace
        )

        assertNull(outcome)
    }

    @Test
    fun `search uses the stable cell order for equal cost corridors`() {
        val routingInput = input(3, 2)
        val routingWorkspace = workspace(setOf(0, 5))

        val first = search.findPath(
            0, 5, 7, IntArray(6) { 7 }, routingInput, routingWorkspace
        )
        val repeated = search.findPath(
            0, 5, 7, IntArray(6) { 7 }, routingInput, routingWorkspace
        )

        assertEquals(listOf(0, 1, 5), first?.toList())
        assertEquals(first?.toList(), repeated?.toList())
    }

    private fun input(width: Int, height: Int): RegionalRoutingInput {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, width * 250.0, height * 250.0)
        val parentSize = width * height
        return RegionalRoutingInput(
            bounds, width, height, 250, parentSize, 250.0, IntArray(parentSize) { it },
            IntArray(width * height), IntArray(parentSize) { -1 },
            RegionOwnership(parentSize, List(parentSize) { RegionId(0, 0) }, listOf(bounds)),
            Array(parentSize) { BooleanArray(parentSize) { true } }, DoubleArray(width * height),
            DoubleArray(width * height), DoubleArray(width * height), DoubleArray(width * height),
            Array(width * height) { linkedMapOf() }, emptyList(), emptyMap(), 100.0, 10.0,
            { _, _ -> 0.0 }
        )
    }

    private fun workspace(terminals: Set<Int>) = RegionalRoutingWorkspace(
        RegionalRouteOwnershipState(IntArray(terminals.maxOrNull()?.plus(1) ?: 5), IntArray(terminals.maxOrNull()?.plus(1) ?: 5), linkedMapOf(), terminals.toMutableSet()),
        RegionalRoutingSourceState(DoubleArray(terminals.maxOrNull()?.plus(1) ?: 5),
            Array(terminals.maxOrNull()?.plus(1) ?: 5) { linkedSetOf<Int>() }, linkedMapOf(), linkedMapOf()),
        RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
    )
}
