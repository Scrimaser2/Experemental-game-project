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
        assertTrue(result.status in setOf("PASS", "UNSATISFIED_CONSTRAINTS"))
        val sourceTerms = inventory.filter { partition.ownership.owner(it.cell) == region.id }
            .sumOf { it.precipitationM3PerYear - it.lakePrecipitationM3PerYear }
        val lossTerms = inventory.filter { partition.ownership.owner(it.cell) == region.id }
            .sumOf { it.lossesM3PerYear - it.lakeLossesM3PerYear }
        assertEquals(sourceTerms, result.precipitationM3PerYear.sum(), 1.0)
        assertEquals(lossTerms, result.lossesM3PerYear.sum(), 1.0)
        assertEquals(sourceTerms - lossTerms, result.localNetRunoffM3PerYear.sum(), 1.0)
        if (result.status == "PASS") {
            assertTrue(kotlin.math.abs(result.drainage.regionalResidualM3PerYear) <= 1.0)
            assertTrue(result.boundaryVolumeDiscrepancyM3PerYear <= 1.0)
        }
    }

    private fun RegionalTerrainResult.downstreamCount(): Int = drainage.downstream.size
}
