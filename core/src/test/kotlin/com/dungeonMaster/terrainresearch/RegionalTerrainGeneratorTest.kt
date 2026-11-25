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
    fun `conflict aware pathfinding finds a valid corridor around an unrelated catchment`() {
        val width = 5; val height = 3
        val allowed = BooleanArray(width * height) { true }
        val localSource = 7
        allowed[localSource] = false
        val result = ConflictAwareRegionalRouter.findPath(5, 9, width, height, allowed, DoubleArray(width * height))
        assertEquals("PASS", result.status, result.message)
        assertEquals(5, result.path!!.first())
        assertEquals(9, result.path.last())
        assertFalse(localSource in result.path.toList())
        assertTrue(result.path.asList().zipWithNext().all { (a, b) ->
            kotlin.math.abs(a % width - b % width) <= 1 && kotlin.math.abs(a / width - b / width) <= 1 && a != b
        })
    }

    @Test
    fun `conflict aware search distinguishes exhausted budget from impossible corridor`() {
        val allowed = BooleanArray(25) { true }
        val exhausted = ConflictAwareRegionalRouter.findPath(0, 24, 5, 5, allowed, DoubleArray(25), maxExpandedNodes = 1)
        assertEquals("SEARCH_BUDGET_EXHAUSTED", exhausted.status)
        for (y in 0 until 5) allowed[y * 5 + 2] = false
        val impossible = ConflictAwareRegionalRouter.findPath(0, 24, 5, 5, allowed, DoubleArray(25))
        assertEquals("NO_VALID_PATH", impossible.status)
    }

    @Test
    fun `compatible existing corridor is reused without changing its destination`() {
        val allowed = BooleanArray(10) { true }
        val fixed = mapOf(1 to 2, 2 to 3, 3 to 4)
        val result = ConflictAwareRegionalRouter.findPath(0, 4, 5, 2, allowed, DoubleArray(10), fixed)
        assertEquals("PASS", result.status, result.message)
        val path = result.path!!.toList()
        assertEquals(0, path.first())
        assertEquals(4, path.last())
        assertTrue(path.zipWithNext().all { (from, to) -> fixed[from] == null || fixed[from] == to })
        assertEquals(listOf(2, 3, 4), path.dropWhile { it != 1 }.drop(1))
    }

    @Test
    fun `bounded route planner reroutes an earlier corridor when a second route needs its choke cell`() {
        val firstAllowed = BooleanArray(15).also { allowed -> listOf(1, 2, 5, 6, 7, 10, 11, 12, 13).forEach { allowed[it] = true } }
        val secondAllowed = BooleanArray(15).also { allowed -> listOf(6, 7, 8).forEach { allowed[it] = true } }
        val result = ConflictAwareRegionalRouter.findRoutes(listOf(
            ConflictAwareRegionalRouter.RouteRequest("a", 2, 12, firstAllowed),
            ConflictAwareRegionalRouter.RouteRequest("b", 6, 8, secondAllowed)
        ), 5, 3, DoubleArray(15), maxReroutes = 2)
        assertEquals("PASS", result.status, result.message)
        assertEquals(1, result.reroutes)
        assertFalse(7 in result.paths.getValue("a").toList())
        assertEquals(listOf(6, 7, 8), result.paths.getValue("b").toList())
    }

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
        assertTrue(result.status in setOf("PASS", "UNSATISFIED_CONSTRAINTS", "UNSUPPORTED_TOPOLOGY_EMBEDDING",
            "UNSUPPORTED_PHYSICAL_PORTS", "SEARCH_BUDGET_EXHAUSTED"))
        val sourceTerms = inventory.filter { partition.ownership.owner(it.cell) == region.id }
            .sumOf { it.precipitationM3PerYear - it.lakePrecipitationM3PerYear }
        val lossTerms = inventory.filter { partition.ownership.owner(it.cell) == region.id }
            .sumOf { it.lossesM3PerYear - it.lakeLossesM3PerYear }
        assertEquals(sourceTerms, result.precipitationM3PerYear.sum(), 1.0)
        assertEquals(lossTerms, result.lossesM3PerYear.sum(), 1.0)
        assertEquals(sourceTerms - lossTerms, result.localNetRunoffM3PerYear.sum(), 1.0)
        val incoming = partition.physicalTransfers.filter { it.toRegion == region.id }
        val outgoing = partition.physicalTransfers.filter { it.fromRegion == region.id }
        val regionPorts = result.physicalBoundaryPorts.associateBy { it.transferId }
        assertEquals(incoming.map { it.id }.toSet(), regionPorts.values.filter { it.direction == "IN" && "#crossing:" !in it.crossingId }.map { it.transferId }.toSet())
        assertEquals(outgoing.map { it.id }.toSet(), regionPorts.values.filter { it.direction == "OUT" && "#crossing:" !in it.crossingId }.map { it.transferId }.toSet())
        incoming.forEach { transfer ->
            val port = regionPorts.getValue(transfer.id)
            assertEquals(transfer.crossingX_M, port.crossingX_M)
            assertEquals(transfer.crossingY_M, port.crossingY_M)
            assertTrue(port.adjacentChildCell in 0 until result.width * result.height)
            assertTrue(port.drainageDestinationChildCell in 0 until result.width * result.height)
            assertEquals(transfer.annualVolumeM3, result.importedBoundaryFlowByTransfer[transfer.id] ?: 0.0, 0.0)
            var at = port.adjacentChildCell
            var steps = 0
            while (result.drainage.downstream[at] >= 0 && steps++ < result.width * result.height) at = result.drainage.downstream[at]
            assertEquals(port.drainageDestinationChildCell, at)
        }
        incoming.forEach { transfer ->
            assertEquals(transfer.annualVolumeM3, result.importedBoundaryFlowByTransfer[transfer.id] ?: 0.0, 0.0)
        }
        incoming.groupBy { regionPorts.getValue(it.id).routingEntryChildCell }
            .forEach { (child, transfers) ->
            assertEquals(transfers.sumOf { it.annualVolumeM3 }, result.importedBoundaryFlowByChild[child] ?: 0.0, 0.0)
        }
        outgoing.groupBy { regionPorts.getValue(it.id).adjacentChildCell }.forEach { (child, transfers) ->
            assertEquals(-1, result.drainage.downstream[child])
            if (result.drainage.regionalResidualM3PerYear.isFinite()) {
                assertEquals(transfers.sumOf { it.annualVolumeM3 }, result.drainage.accumulationM3PerYear[child], 1.0)
            }
        }
        if (result.status == "PASS") {
            assertTrue(kotlin.math.abs(result.drainage.regionalResidualM3PerYear) <= 1.0)
            assertTrue(result.boundaryVolumeDiscrepancyM3PerYear <= 1.0)
        }
    }

    @Test
    fun `real lake remains unsupported and intermediate region receives routed transit contract`() {
        val config = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(24301L), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = 24301L)

        val transit = partition.physicalTransfers.single { it.id == "raster:27905:28079" }
        val projected = SpatialTransferProjector.project(listOf(transit))
        val projectedPartition = SpatialTransferProjector.project(partition)
        assertEquals(listOf(RegionId(10, 19), RegionId(10, 20), RegionId(9, 20)).toSet(), projected.keys)
        assertEquals(listOf(RegionId(10, 19), RegionId(10, 20)), transit.crossings.map { it.fromRegion })
        assertEquals(listOf(RegionId(10, 20), RegionId(9, 20)), transit.crossings.map { it.toRegion })
        assertEquals(160747.12643678163, projected.getValue(RegionId(10, 20)).ports[0].xM)
        assertEquals(320000.0, projected.getValue(RegionId(10, 20)).ports[0].yM)
        assertEquals(160000.0, projected.getValue(RegionId(10, 20)).ports[1].xM)
        assertEquals(320747.1264367816, projected.getValue(RegionId(10, 20)).ports[1].yM)
        assertEquals(transit.annualVolumeM3, projected.getValue(RegionId(10, 20)).transitSegments.single().annualVolumeM3PerYear)
        assertTrue(projected.getValue(RegionId(10, 20)).ownershipTransfers.isEmpty())
        val sourceResult = RegionalTerrainGenerator.generate(world,
            partition.ownership.bounds.single { it.id == RegionId(10, 19) }, 16_000.0, 250, graph, partition, inventory)
        val destinationResult = RegionalTerrainGenerator.generate(world,
            partition.ownership.bounds.single { it.id == RegionId(9, 20) }, 16_000.0, 250, graph, partition, inventory)
        assertEquals(projectedPartition.getValue(RegionId(10, 19)), sourceResult.spatialFlowContract)
        assertEquals(projectedPartition.getValue(RegionId(9, 20)), destinationResult.spatialFlowContract)
        val transitRegion = partition.ownership.bounds.single { it.id == RegionId(10, 20) }
        val transitResult = RegionalTerrainGenerator.generate(world, transitRegion, 16_000.0, 250, graph, partition, inventory)
        assertEquals(projectedPartition.getValue(RegionId(10, 20)), transitResult.spatialFlowContract)
        assertFalse(transitResult.status == "UNSUPPORTED_TOPOLOGY_EMBEDDING")
        val crossingPorts = transitResult.physicalBoundaryPorts.distinctBy { it.crossingId }
            .filter { it.transferId == transit.id && "#crossing:" in it.crossingId }
        assertEquals(2, crossingPorts.size)
        assertEquals(listOf(160747.12643678163, 160000.0), crossingPorts.map { it.crossingX_M })
        assertEquals(listOf(320000.0, 320747.1264367816), crossingPorts.map { it.crossingY_M })
        assertEquals(transit.annualVolumeM3, transitResult.importedBoundaryFlowByTransfer.getValue("${transit.id}#crossing:0"), 0.0)
        assertEquals("PASS", transitResult.status, transitResult.message)
        assertEquals("BOUNDED_MIXED_BREACH", transitResult.drainage.conditioningMode)
        assertTrue(transitResult.drainage.maximumConditioningM <= 100.0)
        var at = crossingPorts.single { it.crossingSequenceIndex == 0 }.adjacentChildCell
        val target = crossingPorts.single { it.crossingSequenceIndex == 1 }.adjacentChildCell
        val visited = hashSetOf(at)
        while (at != target && transitResult.mandatoryDownstream[at] != null && visited.size <= transitResult.width * transitResult.height) {
            at = transitResult.mandatoryDownstream.getValue(at)
            assertTrue(visited.add(at), "Transit connector contains a cycle")
        }
        assertEquals(target, at, "Projected transit ports must be connected by mandatory L1 drainage geometry")

        val lakeCell = (graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys).first()
        val lakeRegion = partition.ownership.bounds.single { it.id == partition.ownership.owner(lakeCell) }
        val lakeResult = RegionalTerrainGenerator.generate(world, lakeRegion, 16_000.0, 250, graph, partition, inventory)
        assertEquals("UNSUPPORTED_LAKE_CASE", lakeResult.status)
    }

    private fun RegionalTerrainResult.downstreamCount(): Int = drainage.downstream.size
}
