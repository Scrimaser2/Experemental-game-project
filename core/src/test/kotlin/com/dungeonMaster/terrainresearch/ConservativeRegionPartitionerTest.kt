package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ConservativeRegionPartitionerTest {
    private fun graph(): EffectiveHydrologyGraphV1 = EffectiveHydrologyGraphV1(
        nodes = listOf(EffectiveHydrologyNode("cell:0", "RASTER_DRAINAGE"), EffectiveHydrologyNode("cell:1", "RASTER_DRAINAGE"), EffectiveHydrologyNode("ocean:2", "OCEAN_OUTLET")),
        edges = listOf(
            EffectiveFlowEdge("raster:0:1", "cell:0", "cell:1", 10.0, "RASTER_D8", 0, "fixture", listOf(0, 1), spatialStatus = "RECONSTRUCTED"),
            EffectiveFlowEdge("ocean:1:2", "cell:1", "ocean:2", 10.0, "OCEAN_DISCHARGE", 1, "fixture", listOf(1, 2), spatialStatus = "RECONSTRUCTED")
        ),
        sources = listOf(HydrologicalSource("fixture-source", "cell:0", 10.0, "LAND_PRECIPITATION", 0)),
        losses = emptyList(), terminals = setOf("ocean:2"), routingReceivers = listOf(1, 2, -1, -1)
    )

    @Test
    fun `classifies sequential diagonal transit separately from exact corner crossing`() {
        val sequential = ConservativeRegionPartitioner.canonicalCrossing(
            from = 77, to = 98, size = 10, spacing = 2_000.0, regionSizeM = 16_000.0,
            worldExtentM = 350_000.0, fromRegion = RegionId(0, 0), toRegion = RegionId(1, 1)
        )
        assertEquals(15_000.0, sequential.x)
        assertEquals(16_000.0, sequential.y)
        assertEquals(listOf(RegionId(0, 1)), sequential.intermediateRegions)
        assertEquals(2, sequential.crossings.size)
        assertEquals(RegionId(0, 0), sequential.crossings[0].fromRegion)
        assertEquals(RegionId(0, 1), sequential.crossings[0].toRegion)
        assertEquals(RegionId(0, 1), sequential.crossings[1].fromRegion)
        assertEquals(RegionId(1, 1), sequential.crossings[1].toRegion)

        val corner = ConservativeRegionPartitioner.canonicalCrossing(
            from = 77, to = 99, size = 10, spacing = 1_000.0, regionSizeM = 8_000.0,
            worldExtentM = 350_000.0, fromRegion = RegionId(0, 0), toRegion = RegionId(1, 1)
        )
        assertEquals(8_000.0, corner.x)
        assertEquals(8_000.0, corner.y)
        assertTrue(corner.intermediateRegions.isEmpty())
        assertEquals(1, corner.crossings.size)
        assertEquals(RegionId(0, 0), corner.crossings.single().fromRegion)
        assertEquals(RegionId(1, 1), corner.crossings.single().toRegion)
    }

    @Test
    fun `assigns every parent cell once and records both sides of physical transfer`() {
        val result = ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 10.0, 0.0)),
            50.0, 100.0, 100.0, mandatoryRiverCellEdges = setOf(0 to 1))

        assertEquals(4, result.ownership.byCell.size)
        assertEquals(4, result.ownership.byCell.toSet().size)
        val transfer = result.physicalTransfers.single()
        assertEquals("raster:0:1", transfer.id)
        assertEquals(10.0, transfer.annualVolumeM3)
        assertEquals(50.0, transfer.crossingX_M)
        assertEquals(0.0, transfer.crossingY_M)
        val sourceLedger = result.ledgers.single { it.region == transfer.fromRegion }
        val destinationLedger = result.ledgers.single { it.region == transfer.toRegion }
        assertEquals(transfer.annualVolumeM3, sourceLedger.boundaryOutflowM3)
        assertEquals(transfer.annualVolumeM3, destinationLedger.boundaryInflowM3)
        assertTrue(result.ledgers.all { kotlin.math.abs(it.residualM3) <= 1.0 })
        val contract = result.contract(transfer.fromRegion, graph(), riverThresholdM3PerYear = 5.0)
        assertEquals(listOf(transfer.id), contract.physicalBoundaryConstraints.map { it.id })
        assertEquals(listOf(transfer.id), contract.mandatoryRiverConnections.map { it.id })
    }

    @Test
    fun `constructs the same canonical result for reversed and randomized region orders`() {
        val base = ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 10.0, 0.0)), 50.0, 100.0, 100.0)
        val reversed = ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 10.0, 0.0)), 50.0, 100.0, 100.0,
            regionEnumeration = base.ownership.bounds.map { it.id }.reversed())
        val randomized = ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 10.0, 0.0)), 50.0, 100.0, 100.0,
            regionEnumeration = listOf(RegionId(1, 1), RegionId(0, 1), RegionId(1, 0), RegionId(0, 0)))

        assertEquals(base.canonicalHash, reversed.canonicalHash)
        assertEquals(base.canonicalHash, randomized.canonicalHash)
    }

    @Test
    fun `rejects duplicate inventory cells and invalid lake attribution`() {
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 1.0, 0.0), PhysicalCellInventory(0, 1.0, 0.0)), 50.0, 100.0, 100.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 1.0, 0.0, lakeId = "unsupported")), 50.0, 100.0, 100.0)
        }
        val supportedElsewhere = graph().copy(
            lakeEquilibria = listOf(LakeEquilibriumRecord("lake-node:lake-A", 20.0, 25.0, 0.0, false)),
            lakeOwnershipByCell = mapOf(1 to "lake-node:lake-A")
        )
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeRegionPartitioner.partition(supportedElsewhere,
                listOf(PhysicalCellInventory(0, 1.0, 0.0, lakeId = "lake-A")), 50.0, 100.0, 100.0)
        }
    }

    @Test
    fun `independently rejects duplicate and wrongly owned physical transfers`() {
        val result = ConservativeRegionPartitioner.partition(graph(), listOf(PhysicalCellInventory(0, 10.0, 0.0)), 50.0, 100.0, 100.0)
        val transfer = result.physicalTransfers.single()
        assertFalse(ConservativeRegionPartitioner.validatePhysicalTransfers(result.ownership, listOf(transfer, transfer)).valid)
        assertFalse(ConservativeRegionPartitioner.validatePhysicalTransfers(
            result.ownership, listOf(transfer.copy(fromRegion = transfer.toRegion))
        ).valid)
    }

    @Test
    fun `aggregates shared directed raster edges before emitting one physical transfer`() {
        val source = graph()
        val repeated = source.copy(edges = listOf(
            source.edges[0].copy(id = "raster:0:1:a", annualVolumeM3 = 5.0),
            source.edges[0].copy(id = "raster:0:1:b", annualVolumeM3 = 5.0),
            source.edges[1]
        ))
        val result = ConservativeRegionPartitioner.partition(repeated, listOf(PhysicalCellInventory(0, 10.0, 0.0)), 50.0, 100.0, 100.0)

        assertEquals(1, result.physicalTransfers.size)
        assertEquals(10.0, result.physicalTransfers.single().annualVolumeM3)
    }

    @Test
    fun `keeps lake redistribution accounting-only and cancels across regions`() {
        val lakeGraph = graph().copy(
            edges = emptyList(),
            sources = listOf(
                HydrologicalSource("lake-p0", "lake-node:lake-A", 10.0, "LAKE_PRECIPITATION", 0),
                HydrologicalSource("lake-p1", "lake-node:lake-A", 0.0, "LAKE_PRECIPITATION", 1)
            ),
            losses = listOf(HydrologicalLoss("lake-loss", "lake-node:lake-A", 10.0, "LAKE_EVAPORATION")),
            lakeEquilibria = listOf(LakeEquilibriumRecord("lake-node:lake-A", 20.0, 25.0, 0.0, false)),
            floodedLakeByCell = mapOf(1 to "lake-node:lake-A")
        )
        val inventory = listOf(
            PhysicalCellInventory(0, 10.0, 0.0, "lake-A", 10.0, 0.0),
            PhysicalCellInventory(1, 0.0, 10.0, "lake-A", 0.0, 10.0)
        )
        val result = ConservativeRegionPartitioner.partition(lakeGraph, inventory, 50.0, 100.0, 100.0)

        assertTrue(result.physicalTransfers.isEmpty())
        assertEquals(1, result.lakeTransfers.size)
        assertTrue(result.lakeTransfers.single().id.startsWith("lake-internal:lake-A:"))
        assertTrue(result.ledgers.all { kotlin.math.abs(it.residualM3) <= 1.0 })
        val sourceContract = result.contract(result.lakeTransfers.single().fromRegion, lakeGraph)
        assertTrue(sourceContract.physicalBoundaryConstraints.isEmpty())
        assertTrue(sourceContract.mandatoryRiverConnections.isEmpty())
        assertEquals(1, sourceContract.accountingOnlyTransfers.size)
    }

    @Test
    fun `rejects non-adjacent spatial transfer paths`() {
        val invalid = graph().copy(edges = listOf(
            EffectiveFlowEdge("bad", "cell:0", "cell:1", 10.0, "RASTER_D8", 0, "fixture", listOf(0, 8), spatialStatus = "RECONSTRUCTED")
        ), routingReceivers = List(9) { -1 })
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeRegionPartitioner.partition(invalid, listOf(PhysicalCellInventory(0, 10.0, 0.0)), 25.0, 100.0, 50.0)
        }
    }
}
