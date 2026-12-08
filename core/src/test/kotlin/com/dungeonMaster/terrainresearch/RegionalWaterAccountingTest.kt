package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RegionalWaterAccountingTest {
    @Test
    fun `ledger preserves land lake transit and boundary terms`() {
        val region = RegionId(0, 0)
        val other = RegionId(1, 0)
        val incomingTransit = SpatialBoundaryPort("t", 0, "tin", 1.0, 0.0, other, region, 5.0, 0, 1, 1)
        val outgoing = SpatialBoundaryPort("p", 0, "out", 2.0, 0.0, region, other, 10.0, 1, 2, 2)
        val result = RegionalWaterAccounting().evaluate(
            RegionalWaterAccountingInput(
                region = region,
                precipitationM3PerYear = doubleArrayOf(100.0),
                lossesM3PerYear = doubleArrayOf(20.0),
                physicalInventory = listOf(
                    PhysicalCellInventory(0, 40.0, 9.0, lakeId = "lake:fixture", lakePrecipitationM3PerYear = 30.0, lakeLossesM3PerYear = 4.0)
                ),
                ownership = RegionOwnership(1, listOf(region), emptyList()),
                spatialPorts = listOf(incomingTransit, outgoing),
                outgoingSpatialPorts = listOf(outgoing),
                transitPorts = listOf(
                    RegionalPhysicalBoundaryPort("t", 1.0, 0.0, "IN", 5.0, 0, 1, 0, 0, listOf(region), crossingId = "tin"),
                    RegionalPhysicalBoundaryPort("t", 2.0, 0.0, "OUT", 5.0, 0, 1, 1, 1, listOf(region), crossingId = "tout")
                ),
                transitSegments = listOf(RegionalTransitSegment("t", "tin", "tout", region, 5.0, 1)),
                actualFlowByPort = mapOf("out" to 10.0),
                drainage = RegionalDrainageResult(
                    "PASS", intArrayOf(-1, -1), doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 7.0), emptySet(), emptySet(),
                    0.0, DoubleArray(2), 0.0, null
                ),
                totalOutflowM3PerYear = 25.0,
                lakeAccountingInM3PerYear = 3.0,
                lakeAccountingOutM3PerYear = 4.0,
                externalLakeSpillwayInflowM3PerYear = 2.0,
                routedLakeNodeInputM3PerYear = 1.0
            )
        )

        assertEquals(100.0, result.landPrecipitationM3PerYear)
        assertEquals(30.0, result.lakePrecipitationM3PerYear)
        assertEquals(20.0, result.landLossesM3PerYear)
        assertEquals(4.0, result.lakeLossesM3PerYear)
        assertEquals(0.0, result.physicalBoundaryInflowM3PerYear)
        assertEquals(5.0, result.transitInflowM3PerYear)
        assertEquals(10.0, result.physicalBoundaryOutflowM3PerYear)
        assertEquals(7.0, result.transitOutflowM3PerYear)
        assertEquals(8.0, result.terminalDischargeM3PerYear)
        assertEquals(63.0, result.residualM3PerYear)
    }
}
