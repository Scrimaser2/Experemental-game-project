package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SpatialTransferProjectorTest {
    private val a = RegionId(0, 0)
    private val b = RegionId(0, 1)
    private val c = RegionId(1, 1)
    private fun transfer(crossings: List<PhysicalBoundaryCrossing>) = PhysicalBoundaryTransfer(
        "raster:27905:28079", 27905, 28079, a, c, 2_076_439.990234375,
        crossings.first().crossingX_M, crossings.first().crossingY_M,
        crossings.map { it.toRegion }.dropLast(1), crossings
    )

    @Test fun `sequential crossings project exact shared ports and conserved transit`() {
        val crossings = listOf(
            PhysicalBoundaryCrossing(160747.12643678163, 320000.0, a, b),
            PhysicalBoundaryCrossing(160000.0, 320747.1264367816, b, c)
        )
        val contracts = SpatialTransferProjector.project(listOf(transfer(crossings)))
        val from = contracts.getValue(a); val transit = contracts.getValue(b); val to = contracts.getValue(c)
        assertEquals(1, from.ports.size); assertEquals(1, to.ports.size)
        assertEquals(2, transit.ports.size)
        assertEquals(listOf("raster:27905:28079#crossing:0", "raster:27905:28079#crossing:1"),
            transit.ports.map { it.crossingId })
        assertEquals(160747.12643678163, transit.ports[0].xM)
        assertEquals(320000.0, transit.ports[0].yM)
        assertEquals(160000.0, transit.ports[1].xM)
        assertEquals(320747.1264367816, transit.ports[1].yM)
        assertEquals(2_076_439.990234375, transit.transitSegments.single().annualVolumeM3PerYear)
        assertEquals(28079, transit.transitSegments.single().parentDrainageDestination)
        assertTrue(transit.ownershipTransfers.isEmpty())
        assertEquals(1, from.ownershipTransfers.size)
        assertEquals(1, to.ownershipTransfers.size)
        assertEquals(0.0, (from.ports.sumOf { it.annualVolumeM3PerYear } +
            to.ports.sumOf { it.annualVolumeM3PerYear } - 2 * transit.transitSegments.sumOf { it.annualVolumeM3PerYear }), 0.0)
    }

    @Test fun `direct and exact corner transfers retain a single physical crossing`() {
        val direct = PhysicalBoundaryCrossing(8_000.0, 8_000.0, a, c)
        val t = transfer(listOf(direct))
        val contracts = SpatialTransferProjector.project(listOf(t))
        assertEquals(setOf(a, c), contracts.keys)
        assertEquals(1, contracts.getValue(a).ports.size)
        assertTrue(contracts.values.all { it.transitSegments.isEmpty() })
        assertEquals(8_000.0, contracts.getValue(c).ports.single().xM)
    }

    @Test fun `rejects malformed crossing order and duplicate ownership transfer`() {
        val malformed = transfer(listOf(
            PhysicalBoundaryCrossing(1.0, 2.0, a, b),
            PhysicalBoundaryCrossing(3.0, 4.0, c, a)
        ))
        val error = assertThrows(IllegalArgumentException::class.java) { SpatialTransferProjector.project(listOf(malformed)) }
        assertTrue(error.message.orEmpty().contains("Crossing sequence endpoints"))
        val valid = transfer(listOf(PhysicalBoundaryCrossing(1.0, 2.0, a, c)))
        assertTrue(assertThrows(IllegalArgumentException::class.java) {
            SpatialTransferProjector.project(listOf(valid, valid))
        }.message.orEmpty().contains("Duplicate ownership transfer"))
    }

    @Test fun `transit projection order hashes canonically and inherited flow traverses an actual D8 route`() {
        val crossings = listOf(
            PhysicalBoundaryCrossing(160747.12643678163, 320000.0, a, b),
            PhysicalBoundaryCrossing(160000.0, 320747.1264367816, b, c)
        )
        val transfer = transfer(crossings)
        val forward = SpatialTransferProjector.project(listOf(transfer), listOf(a, b, c))
        val reverse = SpatialTransferProjector.project(listOf(transfer), listOf(c, b, a))
        val shuffled = SpatialTransferProjector.project(listOf(transfer), listOf(b, a, c))
        val hash = SpatialTransferProjector.canonicalHash(forward)
        assertEquals(hash, SpatialTransferProjector.canonicalHash(reverse))
        assertEquals(hash, SpatialTransferProjector.canonicalHash(shuffled))

        val flow = 8.0
        val routed = RegionalDrainageResolver.resolve(
            width = 7, height = 1, elevationM = DoubleArray(7) { 10.0 - it },
            localNetRunoffM3PerYear = doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 3.0),
            terminalCells = setOf(4, 6), mandatoryDownstream = mapOf(0 to 1, 1 to 2, 2 to 3, 3 to 4),
            importedFlowM3PerYear = mapOf(0 to flow)
        )
        assertEquals("PASS", routed.status, routed.message)
        assertEquals(flow, routed.accumulationM3PerYear[4])
        assertEquals(3.0, routed.accumulationM3PerYear[6])
        assertEquals(0.0, routed.regionalResidualM3PerYear)
        assertTrue(routed.downstream.sliceArray(0..3).contentEquals(intArrayOf(1, 2, 3, 4)))
    }

    @Test fun `subcell transit keeps distinct physical ports while using one raster terminal`() {
        val crossings = listOf(
            PhysicalBoundaryCrossing(10.0, 10.0, a, b),
            PhysicalBoundaryCrossing(11.0, 11.0, b, c)
        )
        val transfer = transfer(crossings)
        val middle = SpatialTransferProjector.project(listOf(transfer)).getValue(b)
        assertEquals(2, middle.ports.map { it.crossingId }.distinct().size)
        assertEquals(middle.ports[0].crossingSequenceIndex + 1, middle.ports[1].crossingSequenceIndex)
        val routed = RegionalDrainageResolver.resolve(
            width = 1, height = 1, elevationM = doubleArrayOf(0.0), localNetRunoffM3PerYear = doubleArrayOf(0.0),
            terminalCells = setOf(0), importedFlowM3PerYear = mapOf(0 to transfer.annualVolumeM3)
        )
        assertEquals("PASS", routed.status)
        assertEquals(transfer.annualVolumeM3, routed.accumulationM3PerYear[0])
    }

    @Test fun `distinct outgoing port flows sharing a raster terminal are explicitly unrepresentable`() {
        val first = transfer(listOf(PhysicalBoundaryCrossing(1.0, 1.0, a, c)))
        val second = transfer(listOf(PhysicalBoundaryCrossing(2.0, 2.0, a, c))).copy(id = "raster:other")
        val contracts = SpatialTransferProjector.project(listOf(first, second))
        val outgoing = contracts.getValue(a).ports.map { it to 7 }
        val conflicts = SpatialTransferProjector.validateDistinctOutgoingPortCells(outgoing)
        assertEquals(1, conflicts.size)
        assertEquals(7, conflicts.single().rasterCell)
        assertEquals(listOf("raster:27905:28079#crossing:0", "raster:other#crossing:0"), conflicts.single().crossingIds)
    }

    @Test fun `outgoing crossing collision is resolved to distinct boundary adjacent cells`() {
        val bounds = OwnedRegionBounds(a, 0.0, 0.0, 1_000.0, 1_000.0)
        val ports = listOf(
            SpatialBoundaryPort("raster:one", 0, "raster:one#crossing:0", 0.0, 400.0, a, b, 10.0, 1, 2, 2),
            SpatialBoundaryPort("raster:two", 0, "raster:two#crossing:0", 0.0, 450.0, a, c, 20.0, 3, 4, 4)
        )
        val cells = SpatialTransferProjector.assignDistinctBoundaryCells(ports, bounds, 4, 4, 250)!!
        assertEquals(2, cells.values.distinct().size)
        cells.values.forEach { assertEquals(0, it % 4) }
        assertTrue(cells.values.all { it in 0 until 16 })
    }
}
