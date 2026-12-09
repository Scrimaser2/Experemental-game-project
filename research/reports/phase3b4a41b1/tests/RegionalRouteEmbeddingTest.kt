package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.OwnedRegionBounds
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionOwnership
import com.dungeonMaster.geography.regionalstage.RegionalConflictAwarePathSearch
import com.dungeonMaster.geography.regionalstage.RegionalParentRouteEmbedder
import com.dungeonMaster.geography.regionalstage.RegionalParentRoutingContext
import com.dungeonMaster.geography.regionalstage.RegionalRouteEmbedder
import com.dungeonMaster.geography.regionalstage.RegionalRouteOwnershipState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingInput
import com.dungeonMaster.geography.regionalstage.RegionalRoutingPortState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingSourceState
import com.dungeonMaster.geography.regionalstage.RegionalRoutingWorkspace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalRouteEmbeddingTest {
    @Test
    fun `route application preserves and extends a compatible mandatory edge`() {
        val workspace = workspace(width = 3, height = 2, terminals = setOf(2))
        workspace.mandatoryDownstream[0] = 3
        val embedder = RegionalRouteEmbedder(input(3, 2), workspace, RegionalConflictAwarePathSearch(), emptyList())

        embedder.connectPath(0, 2, 7, "existing-corridor")

        assertNull(embedder.failureMessage)
        assertEquals(linkedMapOf(0 to 3, 3 to 4, 4 to 2), workspace.mandatoryDownstream)
    }

    @Test
    fun `route application leaves an incompatible mandatory edge unchanged on failure`() {
        val workspace = workspace(width = 2, height = 2, terminals = setOf(3))
        workspace.mandatoryDownstream[0] = 3
        val before = workspace.mandatoryDownstream.toMap()
        val embedder = RegionalRouteEmbedder(input(2, 2), workspace, RegionalConflictAwarePathSearch(), emptyList())

        embedder.connectPath(0, 1, 7, "blocked-corridor")

        assertTrue(embedder.failureMessage != null)
        assertEquals(before, workspace.mandatoryDownstream)
    }

    @Test
    fun `parent receiver route is embedded into mandatory child edges and terminal`() {
        val routingInput = input(width = 2, height = 1, parentSize = 2, parentSpacingM = 250.0).copy(
            parentToChild = intArrayOf(0, 1),
            parentCellByAnchor = intArrayOf(0, 1),
            parentReceiver = intArrayOf(1, -1),
            landMask = Array(2) { BooleanArray(2) { true } },
            ownership = RegionOwnership(2, listOf(RegionId(0, 0), RegionId(0, 0)),
                listOf(OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 500.0, 500.0)))
        )
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(
                intArrayOf(0, 1), intArrayOf(1, 1), linkedMapOf(0 to 1, 1 to 1), linkedSetOf()
            ),
            RegionalRoutingSourceState(DoubleArray(2), Array(2) { linkedSetOf() }, linkedMapOf(), linkedMapOf()),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        )
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(),
            terminals = emptySet(), routingReceivers = listOf(1, -1)
        )
        val pathSearch = RegionalConflictAwarePathSearch()
        val routeEmbedder = RegionalRouteEmbedder(routingInput, workspace, pathSearch, emptyList())
        val parentEmbedder = RegionalParentRouteEmbedder(
            RegionalParentRoutingContext(
                routingInput, workspace, pathSearch, routeEmbedder, graph,
                outgoingTransfers = emptyList(), regionParentCells = listOf(0, 1), lakeIdByTerminalChild = emptyMap()
            )
        )

        assertNull(parentEmbedder.embed(null))
        assertEquals(mapOf(0 to 1), workspace.mandatoryDownstream)
        assertEquals(setOf(1), workspace.terminals)
        assertEquals(intArrayOf(1, 1).toList(), workspace.expectedTerminalByChild.toList())
    }

    @Test
    fun `collapsed parent anchors connect through the first distinct child receiver`() {
        val routingInput = input(
            width = 2, height = 1, parentSize = 3, parentSpacingM = 250.0, cellSizeM = 500
        ).copy(
            parentToChild = intArrayOf(0, 0, 1),
            parentCellByAnchor = intArrayOf(0, 1),
            parentReceiver = intArrayOf(1, 2, -1)
        )
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(
                intArrayOf(0, 1), intArrayOf(1, 1), linkedMapOf(0 to 1, 1 to 1), linkedSetOf(1)
            ),
            RegionalRoutingSourceState(DoubleArray(2), Array(2) { linkedSetOf() }, linkedMapOf(), linkedMapOf()),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        )
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(),
            terminals = emptySet(), routingReceivers = listOf(1, 2, -1)
        )
        val pathSearch = RegionalConflictAwarePathSearch()
        val routeEmbedder = RegionalRouteEmbedder(routingInput, workspace, pathSearch, emptyList())
        val parentEmbedder = RegionalParentRouteEmbedder(
            RegionalParentRoutingContext(
                routingInput, workspace, pathSearch, routeEmbedder, graph,
                outgoingTransfers = emptyList(), regionParentCells = emptyList(), lakeIdByTerminalChild = emptyMap()
            )
        )

        assertNull(parentEmbedder.embed(null))
        assertEquals(mapOf(0 to 1), workspace.mandatoryDownstream)
        assertEquals(setOf(1), workspace.terminals)
        assertEquals(intArrayOf(1, 1).toList(), workspace.expectedTerminalByChild.toList())
    }

    @Test
    fun `incompatible parent receiver preserves its preexisting mandatory edge`() {
        val routingInput = input(width = 2, height = 1).copy(
            parentToChild = intArrayOf(0, 1),
            parentCellByAnchor = intArrayOf(0, 1),
            parentReceiver = intArrayOf(1, -1)
        )
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(
                intArrayOf(0, 1), intArrayOf(1, 1), linkedMapOf(0 to 1, 1 to 1), linkedSetOf(1)
            ),
            RegionalRoutingSourceState(DoubleArray(2), Array(2) { linkedSetOf() }, linkedMapOf(), linkedMapOf()),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        )
        workspace.mandatoryDownstream[0] = 0
        val before = workspace.mandatoryDownstream.toMap()
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(),
            terminals = emptySet(), routingReceivers = listOf(1, -1)
        )
        val pathSearch = RegionalConflictAwarePathSearch()
        val routeEmbedder = RegionalRouteEmbedder(routingInput, workspace, pathSearch, emptyList())
        val parentEmbedder = RegionalParentRouteEmbedder(
            RegionalParentRoutingContext(
                routingInput, workspace, pathSearch, routeEmbedder, graph,
                outgoingTransfers = emptyList(), regionParentCells = listOf(0, 1), lakeIdByTerminalChild = emptyMap()
            )
        )

        val conflict = parentEmbedder.embed(null)

        assertTrue(conflict.orEmpty().contains("No destination-preserving child path"))
        assertEquals(before, workspace.mandatoryDownstream)
        assertEquals(setOf(1), workspace.terminals)
    }

    private fun input(
        width: Int,
        height: Int,
        parentSize: Int = width * height,
        parentSpacingM: Double = 250.0,
        cellSizeM: Int = 250
    ): RegionalRoutingInput {
        val bounds = OwnedRegionBounds(
            RegionId(0, 0), 0.0, 0.0, width * cellSizeM.toDouble(), height * cellSizeM.toDouble()
        )
        return RegionalRoutingInput(
            bounds = bounds,
            width = width,
            height = height,
            cellSizeM = cellSizeM,
            parentSize = parentSize,
            parentSpacingM = parentSpacingM,
            parentToChild = IntArray(parentSize) { it.coerceAtMost(width * height - 1) },
            parentCellByAnchor = IntArray(width * height) { it.coerceAtMost(parentSize - 1) },
            parentReceiver = IntArray(parentSize) { -1 },
            ownership = RegionOwnership(parentSize, List(parentSize) { RegionId(0, 0) }, listOf(bounds)),
            landMask = Array(parentSize) { BooleanArray(parentSize) { true } },
            originalElevationM = DoubleArray(width * height),
            conditioningReferenceElevationM = DoubleArray(width * height),
            precipitationM3PerYear = DoubleArray(width * height),
            lossesM3PerYear = DoubleArray(width * height),
            physicalTermsByChildParent = Array(width * height) { linkedMapOf() },
            spatialPorts = emptyList(),
            sharedBoundaryElevationByCrossing = emptyMap(),
            maxConditioningM = 100.0,
            riverThresholdM3PerYear = 18_000_000.0,
            sampleTerrainM = { _, _ -> 0.0 }
        )
    }

    private fun workspace(width: Int, height: Int, terminals: Set<Int>): RegionalRoutingWorkspace {
        val count = width * height
        return RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(IntArray(count) { 0 }, IntArray(count) { 7 }, linkedMapOf(), terminals.toMutableSet()),
            RegionalRoutingSourceState(DoubleArray(count), Array(count) { linkedSetOf() }, linkedMapOf(), linkedMapOf()),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        )
    }
}
