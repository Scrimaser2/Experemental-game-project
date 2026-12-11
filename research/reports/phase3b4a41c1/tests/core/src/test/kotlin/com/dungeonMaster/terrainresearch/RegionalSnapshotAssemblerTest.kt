package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class RegionalSnapshotAssemblerTest {
    @Test
    fun `publishes owned arrays and canonical boundary identities unchanged`() {
        val region = RegionId(4, 7)
        val bounds = OwnedRegionBounds(region, 64_000.0, 112_000.0, 80_000.0, 128_000.0)
        val parent = doubleArrayOf(11.0, 12.0)
        val original = doubleArrayOf(10.0, 11.0)
        val conditioned = doubleArrayOf(10.0, 10.5)
        val precipitation = doubleArrayOf(100.0, 20.0)
        val losses = doubleArrayOf(10.0, 2.0)
        val runoff = doubleArrayOf(90.0, 18.0)
        val anchors = intArrayOf(0, 0)
        val terminals = intArrayOf(1, 1)
        val port = RegionalPhysicalBoundaryPort(
            "transfer:canonical", 72_000.0, 120_000.0, "OUT", 12.0, 10, 11,
            1, 1, listOf(region), crossingId = "transfer:canonical#crossing:0"
        )
        val result = RegionalSnapshotAssembler().assemble(
            core = RegionalSnapshotCore(
                "PASS", bounds, 250, 2, 1, parent, original, conditioned,
                precipitation, losses, runoff,
                RegionalDrainageResult("PASS", intArrayOf(-1, -1), conditioned, doubleArrayOf(90.0, 18.0),
                    emptySet(), emptySet(), 0.0, DoubleArray(2), 0.0),
                1, 0.0, "graph:canonical", null
            ),
            flows = RegionalSnapshotFlows(
                emptySet(), mapOf(1 to 12.0), mapOf(1 to 12.0), mapOf(11 to 1), emptyMap(),
                mapOf("transfer:canonical" to 12.0), mapOf(0 to 1), mapOf(1 to -1),
                mapOf(1 to setOf(11)), listOf(port), mapOf(port.crossingId to 12.0),
                mapOf(port.crossingId to 12.0), null, emptySet(), emptyMap()
            ),
            adaptive = RegionalSnapshotAdaptive(anchors, terminals, emptyList(), emptyList(), emptyList()),
            lakes = RegionalSnapshotLakes(
                emptyMap(), emptyMap(), RegionalLakeGraph(emptySet(), emptyList()), emptyMap(), emptyMap(),
                emptyMap(), emptyMap(), emptyMap(), emptyMap(),
                RegionalResolvedWaterLedger(region, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
            )
        )

        assertSame(parent, result.parentElevationM)
        assertSame(original, result.originalElevationM)
        assertSame(conditioned, result.conditionedElevationM)
        assertSame(anchors, result.routingAnchorByChild)
        assertSame(terminals, result.expectedTerminalByChild)
        assertEquals("transfer:canonical#crossing:0", result.physicalBoundaryPorts.single().crossingId)
        assertEquals("graph:canonical", result.graphIdentity)
        assertEquals(region, result.resolvedWaterLedger!!.region)
    }
}
