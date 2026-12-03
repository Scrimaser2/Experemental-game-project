package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GlobalHydrologyGraphTest {
    @Test fun canonicalOwnershipCoversRemainderAndExactEdges() {
        val owned = (0..350 step 1).map { x -> RegionGraphPartitioner.owner(x.toDouble() * 1000, 350000.0, 350000.0, 16000.0) }
        assertEquals(21, owned.last().first)
        assertEquals(1 to 0, RegionGraphPartitioner.owner(16000.0, 0.0, 350000.0, 16000.0))
        assertEquals(21 to 21, RegionGraphPartitioner.owner(350000.0, 350000.0, 350000.0, 16000.0))
        assertEquals(1 to 1, RegionGraphPartitioner.owner(16000.0, 16000.0, 350000.0, 16000.0))
    }

    @Test fun sharedTerminalDoesNotCollapseDistinctBranchesOrDependOnIndexOrder() {
        val downstream = IntArray(16) { -1 }
        downstream[10] = 5; downstream[5] = 1
        downstream[15] = 5
        assertEquals(1, GlobalHydrologyGraphAdapter.resolveTerminal(downstream, 10))
        assertEquals(1, GlobalHydrologyGraphAdapter.resolveTerminal(downstream, 15))
        assertTrue(1 < 10 && 1 < 15)
        val branchA=HydrologyNode("cell:10",10,HydrologyNode.Kind.LAND,1,"cell:1","segment:A",null)
        val branchB=HydrologyNode("cell:15",15,HydrologyNode.Kind.LAND,1,"cell:1","segment:B",null)
        assertEquals(branchA.terminalReceiverId,branchB.terminalReceiverId)
        assertNotEquals(branchA.riverSegmentId,branchB.riverSegmentId)
        val receiverNodes=(0..8).associate { cell ->
            val id="cell:$cell"
            id to HydrologyNode(id,cell,if(cell==4) HydrologyNode.Kind.OCEAN_OUTLET else HydrologyNode.Kind.LAND,
                1,"cell:4",null,null)
        }
        val receiverGraph=GlobalHydrologyGraph(2,3,receiverNodes,
            listOf(DirectedFlowEdge("upstream", "cell:8", "cell:7", 4.0, "fixture"),
                DirectedFlowEdge("terminal", "cell:7", "cell:4", 4.0, "fixture")),
            mapOf("cell:4" to DrainageDestination("cell:4",HydrologyNode.Kind.OCEAN_OUTLET,4)),
            emptyList(),emptyList(),GraphValidation(true,emptyList()))
        val oneRegion=RegionGraphPartitioner.partitions(receiverGraph,350000.0).single()
        assertTrue("cell:4" in oneRegion.internalTerminalReceivers)
        assertEquals("cell:4",receiverGraph.nodes.getValue("cell:8").terminalReceiverId)
        assertNull(GlobalHydrologyGraphAdapter.resolveTerminal(intArrayOf(1, 0), 0))
        assertNull(GlobalHydrologyGraphAdapter.resolveTerminal(intArrayOf(3), 0))
    }

    @Test fun partitionCarriesAllCrossingEdgesRegardlessOfRiverVisibility() {
        val nodes = (0..3).associate { i -> "cell:$i" to HydrologyNode("cell:$i", i,
            HydrologyNode.Kind.LAND, 7, "cell:0", null, null, if (i == 3) 4.0 else 0.0) }
        val edges = listOf(DirectedFlowEdge("e32", "cell:3", "cell:2", 9.0, "fixture"),
            DirectedFlowEdge("e21", "cell:2", "cell:1", 9.0, "fixture"))
        val graph = GlobalHydrologyGraph(1, 2, nodes, edges, emptyMap(), emptyList(), emptyList(), GraphValidation(true, emptyList()))
        val partitions = RegionGraphPartitioner.partitions(graph, 175000.0, 350000.0, 350000.0)
        assertEquals(setOf("e32", "e21"), partitions.flatMap { it.incomingEdges + it.outgoingEdges }.map { it.id }.toSet())
        assertTrue(partitions.flatMap { it.ownedParentCells }.containsAll((0..3).toList()))
        assertTrue(RegionGraphPartitioner.validateOwnership(graph, partitions).valid)
    }

    @Test fun syntheticConnectivityLakeSinkCornerAndOrderScenariosExecute() {
        val cells = (0..3).associate { i -> "cell:$i" to HydrologyNode("cell:$i", i,
            if (i == 0) HydrologyNode.Kind.OCEAN_OUTLET else HydrologyNode.Kind.LAND,
            4, "cell:0", if (i == 3) "branch-a" else null, null, if (i == 3) 2.0 else 0.0) }.toMutableMap()
        cells["lake:global"] = HydrologyNode("lake:global", null, HydrologyNode.Kind.LAKE, null, "cell:0", null, "lake:global", partitionAnchorCell=1)
        cells["sink:endo"] = HydrologyNode("sink:endo", null, HydrologyNode.Kind.ENDOREIC_SINK, null, "sink:endo", null, "lake:endo", partitionAnchorCell=1)
        val edges = listOf(DirectedFlowEdge("edge-diagonal", "cell:3", "cell:0", 7.0, "fixture"),
            DirectedFlowEdge("in-a", "cell:1", "cell:0", 3.0, "fixture"),
            DirectedFlowEdge("in-b", "cell:2", "cell:0", 4.0, "fixture"),
            DirectedFlowEdge("out-b", "cell:3", "cell:1", 2.0, "fixture"),
            DirectedFlowEdge("spill", "lake:global", "cell:0", 5.0, "fixture"))
        val graph = GlobalHydrologyGraph(9, 2, cells, edges,
            mapOf("cell:0" to DrainageDestination("cell:0", HydrologyNode.Kind.OCEAN_OUTLET, 0),
                "sink:endo" to DrainageDestination("sink:endo", HydrologyNode.Kind.ENDOREIC_SINK, null)),
            listOf(GlobalRiverSegment("branch-a", 3, listOf(3, 0), "cell:0")),
            listOf(GlobalLakeNode("lake:global", listOf(1, 3), false, 0, 8.0, 2.0, 1.0, 1.0, 5.0, 0.0),
                GlobalLakeNode("lake:endo", listOf(1), true, 1, 4.0, 1.0, 1.0, 1.0, 0.0, 2.0)),
            GraphValidation(true, emptyList()))
        assertTrue(RegionGraphPartitioner.validateGraph(graph).valid)
        val forward = RegionGraphPartitioner.partitions(graph, 175000.0)
        val randomizedNodes = graph.nodes.entries.shuffled(kotlin.random.Random(24301)).associate { it.toPair() }
        val reverse = RegionGraphPartitioner.partitions(graph.copy(nodes = randomizedNodes), 175000.0)
        assertEquals(forward, reverse, "partition result is independent of node iteration order")
        val crossings = forward.flatMap { it.incomingEdges + it.outgoingEdges }.groupBy { it.id }
        assertTrue(crossings.keys.containsAll(setOf("edge-diagonal", "spill")))
        assertEquals(2, crossings.getValue("edge-diagonal").size)
        assertEquals(7.0, crossings.getValue("edge-diagonal").map { it.fluxM3PerYear }.distinct().single())
        assertEquals(2, crossings.getValue("spill").size)
        assertEquals(5.0, crossings.getValue("spill").map { it.fluxM3PerYear }.distinct().single())
        crossings.filterKeys { it != "spill" }.forEach { (id, _) ->
            val signed = forward.sumOf { region ->
                region.outgoingEdges.filter { it.id == id }.sumOf { it.fluxM3PerYear ?: 0.0 } -
                    region.incomingEdges.filter { it.id == id }.sumOf { it.fluxM3PerYear ?: 0.0 }
            }
            assertEquals(0.0, signed, 0.0, "internal accounting cancels for $id")
        }
        assertTrue(forward.flatMap { it.ownedParentCells }.containsAll((0..3).toList()))
        assertEquals(1, forward.flatMap { it.internalSources }.count { it == "cell:3" })
        assertEquals(8, crossings.filterKeys { it != "spill" }.values.sumOf { it.size }) // four parent crossings mirrored on both sides
        assertEquals(0.0, WaterBudget(7.0, 2.0, 9.0).residual, 0.0) // internal transfer cancels globally
        assertEquals("cell:0", graph.lakes.first().let { "cell:${it.outletCell}" })
        assertEquals(8.0, graph.lakes.first().inflowM3PerYear)
        assertEquals(5.0, graph.lakes.first().overflowM3PerYear)
        assertEquals(2.0, graph.nodes.getValue("cell:3").localRunoffM3PerYear)
        assertTrue(graph.destinations.values.any { it.kind == HydrologyNode.Kind.ENDOREIC_SINK })
        assertTrue(forward.filter { it.id in setOf("1,0", "1,1") }.all { "lake:global" in it.lakeIds },
            "lake membership is carried into every region touched by the parent lake")
        assertEquals(21 to 21, RegionGraphPartitioner.owner(350000.0, 350000.0, 350000.0, 16000.0))
    }

    @Test fun aRiverCanLeaveAndReenterTheSameRegionByParentTraversal() {
        val nodes = (0..8).associate { i -> "cell:$i" to HydrologyNode("cell:$i", i,
            HydrologyNode.Kind.LAND, 2, "cell:5", "branch-reentry", null) }
        val edges = listOf(DirectedFlowEdge("a-b", "cell:0", "cell:2", 6.0, "fixture"),
            DirectedFlowEdge("b-a", "cell:2", "cell:3", 6.0, "fixture"),
            DirectedFlowEdge("a-b2", "cell:3", "cell:5", 6.0, "fixture"))
        val graph = GlobalHydrologyGraph(2, 3, nodes, edges, emptyMap(), emptyList(), emptyList(), GraphValidation(true, emptyList()))
        val parts = RegionGraphPartitioner.partitions(graph, 150000.0, 200000.0)
        val pathCells = listOf(0, 2, 3, 5)
        val pathRegionIds = pathCells.map { cell -> parts.single { cell in it.ownedParentCells }.id }
        assertEquals(listOf("0,0", "1,0", "0,0", "1,0"), pathRegionIds)
        assertEquals(listOf("a-b", "b-a", "a-b2"), edges.map { it.id })
    }

    @Test fun graphValidationRejectsInvalidReferencesAndCycles() {
        val nodes = (0..3).associate { i -> "cell:$i" to HydrologyNode("cell:$i", i,
            HydrologyNode.Kind.LAND, 1, null, null, null) }
        val invalid = GlobalHydrologyGraph(1, 2, nodes,
            listOf(DirectedFlowEdge("bad", "cell:0", "missing", 1.0, "fixture")), emptyMap(), emptyList(), emptyList(), GraphValidation(true, emptyList()))
        assertFalse(RegionGraphPartitioner.validateGraph(invalid).valid)
        assertTrue(RegionGraphPartitioner.validateGraph(invalid).issues.any { it.code == "INVALID_REFERENCE" })
        val cyclic = invalid.copy(edges = listOf(DirectedFlowEdge("a", "cell:0", "cell:1", 1.0, "fixture"),
            DirectedFlowEdge("b", "cell:1", "cell:0", 1.0, "fixture")))
        assertTrue(RegionGraphPartitioner.validateGraph(cyclic).issues.any { it.code == "CYCLE" })
    }
}
