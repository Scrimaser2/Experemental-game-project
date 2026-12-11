package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RegionalLakeGraphIntegrationTest {
    @Test
    fun `graph integration publishes canonical lake port cascade and outlet identities`() {
        val region = RegionId(0, 0)
        val outside = RegionId(1, 0)
        val ports = listOf(
            port("raster:10:11", 0, "raster:10:11#crossing:0", region, outside, 8.0),
            port("raster:20:21", 0, "raster:20:21#crossing:0", outside, region, 9.0),
            port("raster:30:31", 0, "raster:30:31#crossing:0", outside, region, 5.0),
            port("raster:40:41", 0, "raster:40:41#crossing:0", outside, region, 6.0),
            port("raster:50:51", 0, "raster:50:51#crossing:0", outside, region, 1e-9),
            port("raster:60:61", 0, "raster:60:61#crossing:0", region, outside, 1e-9),
            port("raster:70:71", 0, "raster:70:71#crossing:0", outside, region, Math.nextUp(1e-9))
        )
        val crossingChildren = ports.associate { it.crossingId to (it.crossingSequenceIndex + 2 + ports.indexOf(it)) }.toMutableMap()
        val transferChildren = linkedMapOf(
            "raster:20:21" to 8,
            "raster:30:31" to 10,
            "raster:50:51" to 13
        )
        val routingWorkspace = routingWorkspace(16, crossingChildren, transferChildren).also {
            it.adaptiveRoutingEntryByPort[ports[1].crossingId] = 7
        }
        val routing = routingWorkspace.publish(emptyMap(), null)
        val actualByPort = mapOf(
            ports[0].crossingId to 12.0,
            ports[5].crossingId to 1e-9
        )
        val cascadeOutflowByCrossing = mapOf(ports[0].crossingId to 3.0)
        val importedByPort = mapOf(ports[1].crossingId to 7.0)
        val evidence = RegionalLakeGraphIntegration().assemble(
            RegionalLakeGraphIntegrationInput(
                drainage = drainage(16), routing = routing, region = region, spatialPorts = ports,
                importedByPort = importedByPort, actualByPort = actualByPort,
                cascadeOutflowByCrossing = cascadeOutflowByCrossing,
                lakeIdByTerminalChild = mapOf(0 to "a", 1 to "b"),
                lakeInflowByTerminalCell = mapOf(0 to 100.0, 1 to 200.0),
                lakeSpillwayOutflowByLake = mapOf("a" to 4.0, "b" to 5.0),
                lakeSpillwayOutletChildByLake = mapOf("a" to 10, "b" to 11),
                lakeCascadeTransfers = listOf(RegionalLakeCascadeTransfer("cascade:c:d", "c", "d", 3.0)),
                lakeSpillwayOutletNodeByLake = mapOf("b" to "port:spillway-b")
            )
        )
        val edgesById = evidence.graph.edges.associateBy { it.id }

        assertTrue(evidence.graph.nodes.containsAll(setOf(
            "lake-node:a", "lake-node:b", "lake-node:c", "lake-node:d", "port:${ports[0].crossingId}",
            "port:${ports[1].crossingId}", "port:spillway-b"
        )))
        assertEquals(RegionalLakeGraphEdge("shoreline:a:0", "cell:0", "lake-node:a",
            RegionalLakeEdgeKind.SHORELINE_INFLOW, 100.0), edgesById.getValue("shoreline:a:0"))
        assertEquals(RegionalLakeGraphEdge("shoreline:b:1", "cell:1", "lake-node:b",
            RegionalLakeEdgeKind.SHORELINE_INFLOW, 200.0), edgesById.getValue("shoreline:b:1"))
        assertEquals(RegionalLakeGraphEdge("spillway:a:cell:10", "lake-node:a", "cell:10",
            RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 4.0), edgesById.getValue("spillway:a:cell:10"))
        assertEquals(RegionalLakeGraphEdge("spillway:b:port:spillway-b", "lake-node:b", "port:spillway-b",
            RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 5.0), edgesById.getValue("spillway:b:port:spillway-b"))
        assertEquals(RegionalLakeGraphEdge("cascade:c:d", "lake-node:c", "lake-node:d",
            RegionalLakeEdgeKind.LAKE_CASCADE, 3.0), edgesById.getValue("cascade:c:d"))

        val physicalOut = edgesById.getValue("physical-port-out:${ports[0].crossingId}")
        assertEquals("cell:${crossingChildren.getValue(ports[0].crossingId)}", physicalOut.fromNode)
        assertEquals("port:${ports[0].crossingId}", physicalOut.toNode)
        assertEquals(RegionalLakeEdgeKind.PHYSICAL_PORT, physicalOut.kind)
        assertEquals(9.0, physicalOut.annualVolumeM3PerYear, 1e-12,
            "physical output subtracts the source-reconstructed cascade from ordinary outflow")

        val adaptiveEntry = edgesById.getValue("physical-port-in:${ports[1].crossingId}")
        assertEquals("port:${ports[1].crossingId}", adaptiveEntry.fromNode)
        assertEquals("cell:7", adaptiveEntry.toNode, "adaptive routing entry takes precedence over transfer/crossing cells")
        assertEquals(7.0, adaptiveEntry.annualVolumeM3PerYear,
            "measured imported volume takes precedence over the port's authoritative fallback volume")
        assertEquals("cell:10", edgesById.getValue("physical-port-in:${ports[2].crossingId}").toNode,
            "physical transfer child is the next fallback")
        assertEquals("cell:${crossingChildren.getValue(ports[3].crossingId)}",
            edgesById.getValue("physical-port-in:${ports[3].crossingId}").toNode,
            "crossing child is the last fallback")
        assertFalse(edgesById.containsKey("physical-port-in:${ports[4].crossingId}"),
            "the exact 1e-9 positive threshold is omitted")
        assertFalse(edgesById.containsKey("physical-port-out:${ports[5].crossingId}"),
            "outgoing physical flow at the exact 1e-9 threshold is omitted")
        assertTrue(edgesById.containsKey("physical-port-in:${ports[6].crossingId}"))
        assertTrue(evidence.validation.valid, evidence.validation.issues.toString())
        assertTrue(evidence.validation.issues.isEmpty())
    }

    @Test
    fun `integrated graph validator preserves multiple outlet before cycle diagnostic ordering`() {
        val region = RegionId(0, 0)
        val evidence = RegionalLakeGraphIntegration().assemble(
            RegionalLakeGraphIntegrationInput(
                drainage = drainage(4), routing = routingWorkspace(
                    4, mutableMapOf<String, Int>(), mutableMapOf<String, Int>()
                ).publish(emptyMap(), null),
                region = region, spatialPorts = emptyList(), importedByPort = emptyMap(), actualByPort = emptyMap(),
                cascadeOutflowByCrossing = emptyMap(), lakeIdByTerminalChild = emptyMap(),
                lakeInflowByTerminalCell = emptyMap(), lakeSpillwayOutflowByLake = mapOf("a" to 2.0),
                lakeSpillwayOutletChildByLake = mapOf("a" to 1),
                lakeCascadeTransfers = listOf(
                    RegionalLakeCascadeTransfer("cascade:a:b", "a", "b", 1.0),
                    RegionalLakeCascadeTransfer("cascade:b:a", "b", "a", 1.0)
                ),
                lakeSpillwayOutletNodeByLake = emptyMap()
            )
        )

        assertEquals(
            listOf(
                "MULTIPLE_LAKE_OUTLETS:a:[cascade:a:b, spillway:a:cell:1]",
                "EFFECTIVE_DRAINAGE_CYCLE:[cell:1, lake-node:a, lake-node:b]"
            ),
            evidence.validation.issues
        )
    }

    private fun port(
        transferId: String,
        crossingSequenceIndex: Int,
        crossingId: String,
        source: RegionId,
        destination: RegionId,
        volume: Double
    ) = SpatialBoundaryPort(
        transferId, crossingSequenceIndex, crossingId, 0.0, 0.0, source, destination, volume,
        crossingSequenceIndex, crossingSequenceIndex + 1, crossingSequenceIndex + 1
    )

    private fun routingWorkspace(
        count: Int,
        crossingChild: MutableMap<String, Int>,
        portChildByTransfer: MutableMap<String, Int>
    ) = RegionalRoutingWorkspace(
        RegionalRouteOwnershipState(IntArray(count) { it }, IntArray(count) { it },
            (0 until count).associateWith { it }.toMutableMap(), (0 until count).toMutableSet()),
        RegionalRoutingSourceState(DoubleArray(count), Array(count) { linkedSetOf() }, linkedMapOf(), linkedMapOf()),
        RegionalRoutingPortState(crossingChild, portChildByTransfer)
    )

    private fun drainage(count: Int) = RegionalDrainageResult(
        "PASS", IntArray(count) { -1 }, DoubleArray(count), DoubleArray(count),
        (0 until count).toSet(), emptySet(), 0.0, DoubleArray(count), 0.0
    )
}
