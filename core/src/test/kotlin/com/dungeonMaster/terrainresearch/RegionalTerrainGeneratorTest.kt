package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalTerrainGeneratorTest {
    @Test
    fun `constrained path preserves separate outlets and permits compatible confluence`() {
        val separate = intArrayOf(0, 0, 0, 1, 1)
        assertEquals(null, RegionalTerrainGenerator.constrainedPath(
            start = 2, end = 3, width = 5, height = 1, destination = 0,
            destinationByChild = separate, elevation = DoubleArray(5), terminals = setOf(0, 4)
        ))

        val shared = IntArray(5) { 4 }
        val first = RegionalTerrainGenerator.constrainedPath(
            start = 0, end = 4, width = 5, height = 1, destination = 4,
            destinationByChild = shared, elevation = DoubleArray(5), terminals = setOf(4)
        )!!
        val tributary = RegionalTerrainGenerator.constrainedPath(
            start = 2, end = 4, width = 5, height = 1, destination = 4,
            destinationByChild = shared, elevation = DoubleArray(5), terminals = setOf(4)
        )!!
        assertEquals(listOf(0, 1, 2, 3, 4), first.toList())
        assertEquals(listOf(2, 3, 4), tributary.toList())
    }

    @Test
    fun `real region generation binds terrain inventory to authoritative graph`() {
        val config = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(24301L), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = 24301L)
        val lakeCells = graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys
        val lakeRegions = lakeCells.map { partition.ownership.owner(it) }.toSet()
        val routesIntoLake = graph.routingReceivers.indices.filter { graph.routingReceivers[it] in lakeCells }
            .map { partition.ownership.owner(it) }.toSet()
        val region = partition.ownership.bounds.first { it.id !in lakeRegions && it.id !in routesIntoLake }

        val result = RegionalTerrainGenerator.generate(
            world, region, 16_000.0, 250, graph, partition, inventory
        )

        assertEquals(region.id, result.region)
        assertEquals(64, result.width)
        assertEquals(64, result.height)
        assertEquals(4096, result.downstreamCount())
        assertFalse(result.graphIdentity.isBlank())
        assertTrue(result.status in setOf("PASS", "UNSATISFIED_CONSTRAINTS", "UNSUPPORTED_TOPOLOGY_EMBEDDING", "UNSUPPORTED_PHYSICAL_PORTS"))
        val sourceTerms = inventory.filter { partition.ownership.owner(it.cell) == region.id }
            .sumOf { it.precipitationM3PerYear - it.lakePrecipitationM3PerYear }
        val lossTerms = inventory.filter { partition.ownership.owner(it.cell) == region.id }
            .sumOf { it.lossesM3PerYear - it.lakeLossesM3PerYear }
        assertEquals(sourceTerms, result.precipitationM3PerYear.sum(), 1.0)
        assertEquals(lossTerms, result.lossesM3PerYear.sum(), 1.0)
        assertEquals(sourceTerms - lossTerms, result.localNetRunoffM3PerYear.sum(), 1.0)
        val incoming = partition.physicalTransfers.filter { it.toRegion == region.id }
        incoming.forEach { transfer ->
            assertEquals(transfer.annualVolumeM3, result.importedBoundaryFlowByTransfer[transfer.id] ?: 0.0, 0.0)
        }
        incoming.groupBy { result.parentCellToChild[it.toCell] }.forEach { (child, transfers) ->
            assertEquals(transfers.sumOf { it.annualVolumeM3 }, result.importedBoundaryFlowByChild[child] ?: 0.0, 0.0)
        }
        if (result.status == "PASS") {
            assertTrue(kotlin.math.abs(result.drainage.regionalResidualM3PerYear) <= 1.0)
            assertTrue(result.boundaryVolumeDiscrepancyM3PerYear <= 1.0)
        }
    }

    private fun RegionalTerrainResult.downstreamCount(): Int = drainage.downstream.size
}
