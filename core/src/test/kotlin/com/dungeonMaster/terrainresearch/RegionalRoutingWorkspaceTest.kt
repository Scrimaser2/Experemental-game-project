package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace
import com.dungeonMaster.geography.regionalstage.RegionalRouteOwnershipState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingPortState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingSourceState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class RegionalRoutingWorkspaceTest {
    @Test
    fun `workspace adopts routing buffers and relocates transit state together`() {
        val anchors = intArrayOf(0, 0, 2, 2)
        val expectedTerminals = intArrayOf(2, 2, 2, 2)
        val runoff = doubleArrayOf(3.0, 0.0, 0.0, 0.0)
        val sourceParents = Array(4) { linkedSetOf<Int>() }
        val terminals = linkedSetOf(2)
        val expectedByTerminal = linkedMapOf(2 to 7.0)
        val imported = linkedMapOf(0 to 5.0)
        val crossingChild = linkedMapOf("entry" to 0, "exit" to 2)
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(anchors, expectedTerminals, linkedMapOf(0 to 2), terminals),
            RegionalRoutingSourceState(runoff, sourceParents, expectedByTerminal, imported),
            RegionalRoutingPortState(crossingChild, linkedMapOf("transfer" to 2))
        )

        workspace.relocateTransitPort("entry", 0, 1, 5.0, entry = true)
        workspace.relocateTransitPort("exit", 2, 3, 7.0, entry = false)

        assertSame(anchors, workspace.zoneAnchorByChild)
        assertSame(runoff, workspace.localRunoff)
        assertSame(sourceParents, workspace.physicalSourceParentsByChild)
        assertEquals(mapOf(1 to 5.0), imported)
        assertEquals(mapOf(3 to 7.0), expectedByTerminal)
        assertEquals(setOf(3), terminals)
        assertEquals(mapOf("entry" to 1, "exit" to 3), crossingChild)
    }

    @Test
    fun `parent terminal relocation retargets assignments and retires the old endpoint`() {
        val expected = intArrayOf(2, 2, 2, 2, 4, 4, 4, 4, 4)
        val anchors = intArrayOf(2, 2, 2, 2, 4, 4, 4, 4, 4)
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(anchors, expected, linkedMapOf(2 to 4, 4 to 4), linkedSetOf(4)),
            RegionalRoutingSourceState(DoubleArray(9), Array(9) { linkedSetOf<Int>() },
                linkedMapOf(4 to 12.0), linkedMapOf()),
            RegionalRoutingPortState(linkedMapOf("transfer#crossing:0" to 4), linkedMapOf("transfer" to 4))
        )
        workspace.boundaryPathDestination[1] = 0
        workspace.boundaryPathDestination[4] = 4
        workspace.mandatoryDownstream[4] = 7

        workspace.relocateParentTerminal(4, 5, "transfer#crossing:0", "transfer", 12.0, width = 3)

        assertEquals(setOf(5), workspace.terminals)
        assertEquals(mapOf(5 to 12.0), workspace.expectedByTerminal)
        assertEquals(5, workspace.crossingChild["transfer#crossing:0"])
        assertEquals(5, workspace.portChildByTransferId["transfer"])
        assertEquals(5, workspace.expectedTerminalByAnchor[2])
        assertEquals(5, workspace.expectedTerminalByAnchor[5])
        assertEquals(5, workspace.expectedTerminalByChild[5])
        assertEquals(2, workspace.expectedTerminalByChild[4])
        assertEquals(2, workspace.zoneAnchorByChild[4])
        assertEquals(0, workspace.boundaryPathDestination[4])
        assertEquals(null, workspace.mandatoryDownstream[4])
    }
}
