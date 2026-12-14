package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RegionalLakeGraphAssemblyTest {
    @Test
    fun `assembles deterministic land shoreline spillway cascade and physical port edges`() {
        val drainage = RegionalDrainageResult(
            "PASS", intArrayOf(1, -1), doubleArrayOf(20.0, 10.0), doubleArrayOf(8.0, 8.0),
            setOf(1), emptySet(), 0.0, DoubleArray(2), 0.0
        )
        val result = RegionalLakeGraphAssembly().assemble(
            drainage = drainage,
            lakeIdByTerminalChild = mapOf(1 to "L1"),
            lakeInflowByTerminalCell = mapOf(1 to 8.0),
            spillwayOutflowByLake = mapOf("L1" to 5.0),
            spillwayOutletChildByLake = mapOf("L1" to 0),
            lakeCascadeTransfers = listOf(RegionalLakeCascadeTransfer("cascade:L2:L1", "L2", "L1", 5.0)),
            spillwayOutletNodeByLake = mapOf("L1" to "cell:0"),
            physicalPortEdges = listOf(RegionalLakeGraphEdge(
                "port:canonical", "cell:1", "port:canonical", RegionalLakeEdgeKind.PHYSICAL_PORT, 3.0
            ))
        )

        assertEquals(listOf("cell:0", "cell:1", "lake-node:L1", "lake-node:L2", "port:canonical"), result.nodes.sorted())
        assertEquals(
            listOf("land:0:1", "shoreline:L1:1", "spillway:L1:cell:0", "cascade:L2:L1", "port:canonical"),
            result.edges.map { it.id }
        )
        assertEquals(listOf(8.0, 8.0, 5.0, 5.0, 3.0), result.edges.map { it.annualVolumeM3PerYear })
        assertEquals(RegionalLakeEdgeKind.PHYSICAL_PORT, result.edges.last().kind)
    }
}
