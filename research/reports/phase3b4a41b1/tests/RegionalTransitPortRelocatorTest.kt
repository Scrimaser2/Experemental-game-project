package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.OwnedRegionBounds
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionOwnership
import com.dungeonMaster.geography.SpatialBoundaryPort
import com.dungeonMaster.geography.regionalstage.RegionalRoutingInput
import com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace
import com.dungeonMaster.geography.regionalstage.RegionalRouteOwnershipState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingPortState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingSourceState
import com.dungeonMaster.geography.regionalstage.RegionalTransitPortRelocator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RegionalTransitPortRelocatorTest {
    private val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 1_000.0, 1_000.0)
    private val port = SpatialBoundaryPort(
        "transfer", 0, "entry", -50.0, 400.0, RegionId(1, 0), RegionId(0, 0),
        5.0, 0, 1, 1
    )

    @Test
    fun `successful entry relocation preserves the imported volume and canonical port owner`() {
        val workspace = workspace()
        val diagnostics = mutableListOf<String>()
        val relocator = RegionalTransitPortRelocator(input(), workspace)

        val moved = relocator.relocate("entry", 4, 8, 5.0, entry = true, diagnostics = diagnostics)

        assertEquals(8, moved)
        assertEquals(mapOf(8 to 5.0), workspace.imported)
        assertEquals(8, workspace.crossingChild["entry"])
        assertEquals(1, diagnostics.size)
    }

    @Test
    fun `failed relocation leaves routing assignment and imported volume unchanged`() {
        val workspace = workspace(runoff = DoubleArray(16) { 1.0 }, imported = linkedMapOf(4 to 5.0))
        val diagnostics = mutableListOf<String>()
        val relocator = RegionalTransitPortRelocator(input(), workspace)

        val moved = relocator.relocate("entry", 4, 8, 5.0, entry = true, diagnostics = diagnostics)

        assertNull(moved)
        assertEquals(mapOf(4 to 5.0), workspace.imported)
        assertEquals(4, workspace.crossingChild["entry"])
        assertEquals(1, diagnostics.size)
    }

    private fun workspace(
        runoff: DoubleArray = DoubleArray(16),
        imported: MutableMap<Int, Double> = linkedMapOf(4 to 5.0)
    ) = RegionalRoutingWorkspace(
        RegionalRouteOwnershipState(IntArray(16), IntArray(16), linkedMapOf(), linkedSetOf()),
        RegionalRoutingSourceState(runoff, Array(16) { linkedSetOf<Int>() }, linkedMapOf(), imported),
        RegionalRoutingPortState(linkedMapOf("entry" to 4), linkedMapOf("transfer" to 4))
    )

    private fun input() = RegionalRoutingInput(
        bounds = bounds,
        width = 4,
        height = 4,
        cellSizeM = 250,
        parentSize = 2,
        parentSpacingM = 500.0,
        parentToChild = IntArray(4),
        parentCellByAnchor = IntArray(16),
        parentReceiver = IntArray(4) { -1 },
        ownership = RegionOwnership(2, List(4) { RegionId(0, 0) }, listOf(bounds)),
        landMask = Array(2) { BooleanArray(2) { true } },
        originalElevationM = DoubleArray(16),
        conditioningReferenceElevationM = DoubleArray(16),
        precipitationM3PerYear = DoubleArray(16),
        lossesM3PerYear = DoubleArray(16),
        physicalTermsByChildParent = Array(16) { linkedMapOf() },
        spatialPorts = listOf(port),
        sharedBoundaryElevationByCrossing = emptyMap(),
        maxConditioningM = 100.0,
        riverThresholdM3PerYear = 18_000_000.0,
        sampleTerrainM = { _, _ -> 0.0 }
    )
}
