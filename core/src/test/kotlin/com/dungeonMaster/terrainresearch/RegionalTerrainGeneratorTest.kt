package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.geography.regionalstage.ConflictAwareRegionalRouter
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import java.security.MessageDigest

class RegionalTerrainGeneratorTest {
    @Test
    fun `seed 24301 lake free region characterization fingerprint`() {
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
        val result = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, region, 16_000.0, 250, graph, partition, inventory))
        val fields = buildString {
            append("seed=24301|region=${region.id}|status=${result.status}|graph=${result.graphIdentity}|")
            append("parent="); result.parentElevationM.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|original="); result.originalElevationM.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|conditioned="); result.conditionedElevationM.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|precip="); result.precipitationM3PerYear.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|loss="); result.lossesM3PerYear.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|runoff="); result.localNetRunoffM3PerYear.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|downstream="); result.drainage.downstream.forEach { append(it).append(',') }
            append("|accumulation="); result.drainage.accumulationM3PerYear.forEach { append(java.lang.Double.doubleToRawLongBits(it)).append(',') }
            append("|ledger=").append(result.resolvedWaterLedger)
        }
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(fields.toByteArray())
            .joinToString("") { "%02x".format(it) }
        println("REGIONAL_CHARACTERIZATION_SHA256=$digest REGION=${region.id} STATUS=${result.status}")
        assertEquals("8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd", digest)
    }

    @Test
    fun `seed 24301 partial world edge region characterization fingerprint`() {
        val seed = 24301L
        val regionSizeM = 16_000.0
        val config = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, regionSizeM, seed = seed)
        val bounds = partition.ownership.bounds
            .filter { it.maxX - it.minX < regionSizeM || it.maxY - it.minY < regionSizeM }
            .minWithOrNull(compareBy({ it.id.y }, { it.id.x }))
            ?: error("World configuration has no partial edge region")

        val result = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, bounds, regionSizeM, 250, graph, partition, inventory))

        assertEquals(bounds.id, result.region)
        assertTrue(bounds.maxX - bounds.minX < regionSizeM || bounds.maxY - bounds.minY < regionSizeM)
        println("RG06_DIGEST=${routingFingerprint(result)} REGION=${result.region} STATUS=${result.status} " +
            "BOUNDS=${bounds.minX},${bounds.minY},${bounds.maxX},${bounds.maxY} SIZE=${result.width}x${result.height} " +
            "PORTS=${result.physicalBoundaryPorts.map { it.crossingId }.sorted()}")
    }

    @Test
    fun `conflict aware pathfinding finds a valid corridor around an unrelated catchment`() {
        val width = 5; val height = 3
        val allowed = BooleanArray(width * height) { true }
        val localSource = 7
        allowed[localSource] = false
        val result = ConflictAwareRegionalRouter.findPath(5, 9,
            ConflictAwareRegionalRouter.PathSearchGrid(width, height, allowed, DoubleArray(width * height)))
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
        val exhausted = ConflictAwareRegionalRouter.findPath(0, 24,
            ConflictAwareRegionalRouter.PathSearchGrid(5, 5, allowed, DoubleArray(25)),
            ConflictAwareRegionalRouter.PathSearchConstraints(maxExpandedNodes = 1))
        assertEquals("SEARCH_BUDGET_EXHAUSTED", exhausted.status)
        for (y in 0 until 5) allowed[y * 5 + 2] = false
        val impossible = ConflictAwareRegionalRouter.findPath(0, 24,
            ConflictAwareRegionalRouter.PathSearchGrid(5, 5, allowed, DoubleArray(25)))
        assertEquals("NO_VALID_PATH", impossible.status)
    }

    @Test
    fun `compatible existing corridor is reused without changing its destination`() {
        val allowed = BooleanArray(10) { true }
        val fixed = mapOf(1 to 2, 2 to 3, 3 to 4)
        val result = ConflictAwareRegionalRouter.findPath(0, 4,
            ConflictAwareRegionalRouter.PathSearchGrid(5, 2, allowed, DoubleArray(10)),
            ConflictAwareRegionalRouter.PathSearchConstraints(existingDownstream = fixed))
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
        ), ConflictAwareRegionalRouter.RouteSetSurface(5, 3, DoubleArray(15)),
            ConflictAwareRegionalRouter.RouteSetPolicy(maxReroutes = 2))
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

        val result = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, region, 16_000.0, 250, graph, partition, inventory))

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
    fun `real lake terrain threshold matches its footprint after bounded reconciliation`() {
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
        val sourceResult = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, partition.ownership.bounds.single { it.id == RegionId(10, 19) }, 16_000.0, 250, graph, partition, inventory))
        val destinationResult = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, partition.ownership.bounds.single { it.id == RegionId(9, 20) }, 16_000.0, 250, graph, partition, inventory))
        assertEquals(projectedPartition.getValue(RegionId(10, 19)), sourceResult.spatialFlowContract)
        assertEquals(projectedPartition.getValue(RegionId(9, 20)), destinationResult.spatialFlowContract)
        val transitRegion = partition.ownership.bounds.single { it.id == RegionId(10, 20) }
        val transitResult = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, transitRegion, 16_000.0, 250, graph, partition, inventory))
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
        val lakeResult = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, lakeRegion, 16_000.0, 250, graph, partition, inventory))
        assertEquals("PASS", lakeResult.status, lakeResult.message)
        assertTrue(lakeResult.lakeShorelines.isNotEmpty())
        assertTrue(lakeResult.lakeShorelines.all { (_, shoreline) ->
            shoreline.terrainFloodMeasurement != null && shoreline.terrainFloodMeasurement.seedCellCount > 0
        })
        assertTrue(lakeResult.lakeShorelines.all { (lakeId, shoreline) ->
            val measurement = shoreline.terrainFloodMeasurement!!
            kotlin.math.abs(measurement.floodedAreaM2 -
                lakeResult.refinedLakeFootprints.getValue(lakeId).authoritativeFloodedAreaM2) <=
                RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
                    measurement.shorelineLengthM, lakeResult.cellSizeM / 4.0
                ) && measurement.floodedCellsOutsideAuthoritativeFootprint == 0 &&
                shoreline.bathymetryAuditBySubcell.values.all { it.withinTerrainBudget }
        })
    }

    @Test
    fun `lake 114 alternative deterministic wet selections are independently measured`() {
        val seed = 229668L
        val config = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
        val targetTransfer = partition.physicalTransfers.single { it.id == "raster:22567:22393" }
        assertTrue(targetTransfer.id.isNotBlank())
        val bounds = partition.ownership.bounds.single { it.id == RegionId(20, 13) }
        val result = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, bounds, 16_000.0, 250, graph, partition, inventory))
        val lakeId = "114"
        val footprint = result.refinedLakeFootprints.getValue(lakeId)
        val surface = result.lakeShorelines.getValue(lakeId).waterSurfaceElevationM
        val width = result.width
        val fineWidth = width * 4
        val fineHeight = result.height * 4
        val step = result.cellSizeM / 4.0
        val raw = DoubleArray(fineWidth * fineHeight)
        val conditioned = DoubleArray(raw.size)
        val hydroDeltaByParent = DoubleArray(width * result.height) { i ->
            result.conditionedElevationM[i] - result.originalElevationM[i]
        }
        for (cell in raw.indices) {
            val x = cell % fineWidth
            val y = cell / fineWidth
            raw[cell] = HierarchyPhase3A.sampleTerrain(
                world,
                result.bounds.minX + (x + .5) * step,
                result.bounds.minY + (y + .5) * step,
                RegionalTerrainConfig().detail2KmPeakAmplitudeM,
                RegionalTerrainConfig().detail1KmPeakAmplitudeM
            )
            val parent = (y / 4) * width + x / 4
            conditioned[cell] = raw[cell] + hydroDeltaByParent[parent]
        }
        val supportParents = footprint.floodedCoverageByL1Cell.keys
        val support = buildSet {
            supportParents.forEach { parent ->
                val px = parent % width
                val py = parent / width
                for (sy in 0 until 4) for (sx in 0 until 4) add((py * 4 + sy) * fineWidth + px * 4 + sx)
            }
        }
        val distanceFromSupportEdge = IntArray(raw.size) { Int.MAX_VALUE }
        val queue = java.util.ArrayDeque<Int>()
        support.forEach { cell ->
            val x = cell % fineWidth
            val y = cell / fineWidth
            val touchesOutside = listOf(if (y > 0) cell - fineWidth else -1,
                if (x + 1 < fineWidth) cell + 1 else -1,
                if (y + 1 < fineHeight) cell + fineWidth else -1,
                if (x > 0) cell - 1 else -1).any { it < 0 || it !in support }
            if (touchesOutside) {
                distanceFromSupportEdge[cell] = 0
                queue.addLast(cell)
            }
        }
        while (queue.isNotEmpty()) {
            val cell = queue.removeFirst()
            val x = cell % fineWidth
            val y = cell / fineWidth
            listOf(if (y > 0) cell - fineWidth else -1,
                if (x + 1 < fineWidth) cell + 1 else -1,
                if (y + 1 < fineHeight) cell + fineWidth else -1,
                if (x > 0) cell - 1 else -1).filter { it in support }.forEach { neighbor ->
                if (distanceFromSupportEdge[neighbor] > distanceFromSupportEdge[cell] + 1) {
                    distanceFromSupportEdge[neighbor] = distanceFromSupportEdge[cell] + 1
                    queue.addLast(neighbor)
                }
            }
        }

        fun evaluate(strategy: String): Triple<Int, Double, Int> {
            val wet = linkedSetOf<Int>()
            footprint.floodedCoverageByL1Cell.toSortedMap().forEach { (parent, fraction) ->
                var area = fraction * 16.0
                val px = parent % width
                val py = parent / width
                val candidates = (0 until 4).flatMap { sy -> (0 until 4).map { sx -> (py * 4 + sy) * fineWidth + px * 4 + sx } }
                val ordered = when (strategy) {
                    "LOWEST_TERRAIN" -> candidates.sortedWith(compareBy<Int>({ conditioned[it] }, { it }))
                    "DEEPEST_INTERIOR" -> candidates.sortedWith(compareByDescending<Int> { distanceFromSupportEdge[it] }
                        .thenBy { conditioned[it] }.thenBy { it })
                    "AVOID_LOW_EXTERNAL_NEIGHBORS" -> candidates.sortedWith(compareBy<Int>({ cell ->
                        val x = cell % fineWidth
                        val y = cell / fineWidth
                        listOf(if (y > 0) cell - fineWidth else -1,
                            if (x + 1 < fineWidth) cell + 1 else -1,
                            if (y + 1 < fineHeight) cell + fineWidth else -1,
                            if (x > 0) cell - 1 else -1).count { it < 0 || it !in support && conditioned[it] <= surface }
                    }, { conditioned[it] }, { it }))
                    else -> error("Unknown selection strategy: $strategy")
                }
                for (cell in ordered) {
                    if (area <= 1e-12) break
                    wet += cell
                    area -= minOf(1.0, area)
                }
                assertTrue(area <= 1e-9)
            }
            val terrain = conditioned.copyOf()
            val failedBudgetCells = mutableSetOf<Int>()
            support.forEach { cell ->
                val parent = (cell / fineWidth / 4) * width + (cell % fineWidth) / 4
                val hydro = hydroDeltaByParent[parent]
                val available = (100.0 - kotlin.math.abs(hydro)).coerceAtLeast(0.0)
                val candidate = conditioned[cell]
                val finalElevation = if (cell in wet) {
                    candidate - minOf((candidate - (surface - .01)).coerceAtLeast(0.0), available)
                } else {
                    candidate + minOf((surface + .01 - candidate).coerceAtLeast(0.0), available)
                }
                val local = kotlin.math.abs(finalElevation - candidate)
                if (kotlin.math.abs(hydro) + local > 100.0 + 1e-9 ||
                    (cell in wet && finalElevation >= surface) || (cell !in wet && finalElevation <= surface))
                    failedBudgetCells += cell
                terrain[cell] = finalElevation
            }
            val measurement = RegionalLakeTerrainFloodMeasurer.measureConnectedFlood(
                terrain, wet, fineWidth, fineHeight, step, surface, support
            )
            val discrepancy = kotlin.math.abs(measurement.floodedAreaM2 - footprint.authoritativeFloodedAreaM2)
            val bound = RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(measurement.shorelineLengthM, step)
            println("LAKE114_SELECTION strategy=$strategy wet=${wet.size} flood=${measurement.floodedCells.size} " +
                "outside=${measurement.floodedCellsOutsideAuthoritativeFootprint} areaError=$discrepancy " +
                "bound=$bound budgetFailures=${failedBudgetCells.size} boundary=${measurement.floodedBoundaryCellCount}")
            return Triple(measurement.floodedCellsOutsideAuthoritativeFootprint, discrepancy, failedBudgetCells.size)
        }

        val lowest = evaluate("LOWEST_TERRAIN")
        val interior = evaluate("DEEPEST_INTERIOR")
        val protected = evaluate("AVOID_LOW_EXTERNAL_NEIGHBORS")
        assertTrue(lowest.first > 0, "The original elevation-first mask must retain the known leak")
        assertEquals(0, interior.first)
        assertEquals(0, protected.first)
        val generated = result.lakeShorelines.getValue(lakeId)
        val generatedMeasurement = generated.terrainFloodMeasurement!!
        assertEquals(lakeId, generated.lakeId)
        assertEquals(surface, generated.waterSurfaceElevationM, 0.0)
        assertEquals(footprint.authoritativeFloodedAreaM2, generated.floodedAreaM2, 1e-6)
        assertEquals(footprint.refinedFloodedAreaM2,
            generated.wetSubcellCoverage.values.sum() * step * step, 1e-6)
        val generatedAreaBound = RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
            generatedMeasurement.shorelineLengthM, step
        )
        assertEquals(0, generatedMeasurement.floodedCellsOutsideAuthoritativeFootprint)
        assertTrue(kotlin.math.abs(generatedMeasurement.floodedAreaM2 - footprint.authoritativeFloodedAreaM2) <=
            generatedAreaBound)
        assertTrue(generated.bathymetryAuditBySubcell.values.all { it.withinTerrainBudget })
    }

    @Test
    fun `seed 285101 routes local source and imported transit to separate authoritative outlets`() {
        val seed = 285101L
        val config = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
        val transfer = partition.physicalTransfers.single { it.id == "raster:22495:22321" }
        val projected = SpatialTransferProjector.project(listOf(transfer))
        val regions = projected.keys.sorted()
        val preliminary = regions.associateWith { id ->
            val bounds = partition.ownership.bounds.single { it.id == id }
            RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, bounds, 16_000.0, 250, graph, partition, inventory))
        }

        fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
            val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
            val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
            val x0 = gx.toInt(); val y0 = gy.toInt()
            val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
            val fx = gx - x0; val fy = gy - y0
            val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
            val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
            return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
        }
        val constraints = linkedMapOf<RegionId, MutableMap<String, Double>>()
        projected.values.flatMap { it.ports }.distinctBy { it.crossingId }.forEach { port ->
            val upstream = preliminary.getValue(port.sourceRegion)
            val downstream = preliminary.getValue(port.destinationRegion)
            val upPort = upstream.physicalBoundaryPorts.single { it.crossingId == port.crossingId }
            val downPort = downstream.physicalBoundaryPorts.single { it.crossingId == port.crossingId }
            fun center(result: RegionalTerrainResult, cell: Int) =
                result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                    result.bounds.minY + (cell / result.width + .5) * result.cellSizeM
            val upCenter = center(upstream, upPort.adjacentChildCell)
            val downCenter = center(downstream, downPort.routingEntryChildCell)
            val upConditioned = sample(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
            val downConditioned = sample(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
            val grade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
            val shared = SharedBoundaryElevationResolver.resolve(port.crossingId, port.xM, port.yM,
                sample(upstream, upstream.originalElevationM, port.xM, port.yM),
                sample(downstream, downstream.originalElevationM, port.xM, port.yM), 100.0,
                upConditioned + grade, downConditioned + grade)
            assertTrue(shared.withinConditioningLimit)
            constraints.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
            constraints.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
        }

        val transitRegion = RegionId(12, 16)
        val result = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, partition.ownership.bounds.single { it.id == transitRegion }, 16_000.0, 250, graph, partition, inventory, sharedBoundaryElevationByCrossing = constraints[transitRegion].orEmpty()))
        val sharedCanonicalIds = projected.values.flatMap { it.ports }.map { it.crossingId }.distinct().sorted()
        assertTrue(sharedCanonicalIds.isNotEmpty())
        println("RG07_SHARED_CANONICAL_IDS=${sharedCanonicalIds.joinToString(",")}")
        println("RG07_DIGEST=${routingFingerprint(result)} REGION=${result.region} STATUS=${result.status}")
        assertEquals("PASS", result.status, result.message)
        assertTrue(kotlin.math.abs(result.drainage.regionalResidualM3PerYear) <= 1.0)
        assertTrue(result.drainage.maximumConditioningM <= 100.0)

        val parentSources = setOf(22496, 22671, 22846, 23021, 23196)
        val expectedLocalRunoff = inventory.filter { it.cell in parentSources }
            .sumOf { (it.precipitationM3PerYear - it.lakePrecipitationM3PerYear -
                it.lossesM3PerYear + it.lakeLossesM3PerYear).coerceAtLeast(0.0) }
        fun terminal(start: Int): Int {
            var at = start; val seen = hashSetOf<Int>()
            while (at in result.drainage.downstream.indices && seen.add(at)) {
                val next = result.drainage.downstream[at]
                if (next < 0) return at
                at = next
            }
            return -1
        }
        val routedLocalSourceCells = result.physicalSourceParentsByChild.filterValues { parents ->
            parents.any { it in parentSources }
        }
        assertTrue(routedLocalSourceCells.isNotEmpty())
        assertTrue(routedLocalSourceCells.keys.all { terminal(it) == 4 },
            "Physical source cells must retain outlet 4: ${routedLocalSourceCells.keys.associateWith(::terminal)}")
        assertTrue(result.drainage.accumulationM3PerYear[4] + 1.0 >= expectedLocalRunoff)

        val transitRoute = result.typedAdaptiveConnectorRoutes.singleOrNull {
            it.crossingId == "${transfer.id}#crossing:0"
        }
        if (transitRoute != null) {
            assertEquals(2, transitRoute.terminalChildCell)
            assertEquals(transfer.annualVolumeM3, transitRoute.volumeM3PerYear, 0.0)
        } else {
            // This route needs no adaptive patch after its direct D8 path is resolved.
            val transitPort = result.physicalBoundaryPorts.single {
                it.crossingId == "${transfer.id}#crossing:0"
            }
            assertEquals(transitPort.drainageDestinationChildCell, terminal(transitPort.routingEntryChildCell))
        }
        assertEquals(transfer.annualVolumeM3,
            result.importedBoundaryFlowByTransfer.getValue("${transfer.id}#crossing:0"), 0.0)
        val localSourceSumBeforeRouting = inventory.filter { partition.ownership.owner(it.cell) == transitRegion }
            .sumOf { it.precipitationM3PerYear - it.lossesM3PerYear }
        assertEquals(localSourceSumBeforeRouting, result.localNetRunoffM3PerYear.sum(), 1.0)
        assertNotNull(result.sharedBoundaryElevationByCrossing["${transfer.id}#crossing:0"])

        parentSources.forEach { parent -> assertEquals(4, terminal(result.parentCellToChild.getValue(parent))) }
    }

    private fun routingFingerprint(result: RegionalTerrainResult): String {
        val fields = buildString {
            append("region=${result.region}|status=${result.status}|bounds=${result.bounds}|graph=${result.graphIdentity}|")
            fun ints(name: String, values: IntArray) {
                append(name).append('='); values.forEach { append(it).append(',') }; append('|')
            }
            fun doubles(name: String, values: DoubleArray) {
                append(name).append('='); values.forEach { append(it.toBits()).append(',') }; append('|')
            }
            ints("parentToChild", result.parentCellToChild.toSortedMap().flatMap { listOf(it.key, it.value) }.toIntArray())
            ints("anchors", result.routingAnchorByChild ?: IntArray(0))
            ints("expectedTerminals", result.expectedTerminalByChild ?: IntArray(0))
            ints("downstream", result.drainage.downstream)
            doubles("original", result.originalElevationM)
            doubles("conditioned", result.conditionedElevationM)
            doubles("runoff", result.localNetRunoffM3PerYear)
            doubles("accumulation", result.drainage.accumulationM3PerYear)
            result.mandatoryDownstream.toSortedMap().forEach { (from, to) -> append("edge|$from|$to\n") }
            result.authoritativeDestinationByAnchor.toSortedMap().forEach { (anchor, terminal) ->
                append("terminal|$anchor|$terminal\n")
            }
            result.physicalBoundaryPorts.sortedBy { it.crossingId }.forEach { port ->
                append("port|${port.crossingId}|${port.transferId}|${port.direction}|")
                    .append(port.crossingX_M.toBits()).append('|').append(port.crossingY_M.toBits()).append('|')
                    .append(port.annualVolumeM3PerYear.toBits()).append('|').append(port.fromCell).append('|')
                    .append(port.toCell).append('|').append(port.adjacentChildCell).append('|')
                    .append(port.drainageDestinationChildCell).append('|').append(port.routingEntryChildCell).append('|')
                    .append(port.crossingSequenceIndex).append('|').append(port.adaptiveConnectorPath).append('\n')
            }
            result.importedBoundaryFlowByTransfer.toSortedMap().forEach { (id, value) ->
                append("import|$id|${value.toBits()}\n")
            }
            result.sharedBoundaryElevationByCrossing.toSortedMap().forEach { (id, value) ->
                append("shared|$id|${value.toBits()}\n")
            }
            result.typedAdaptiveConnectorRoutes.sortedBy { it.crossingId }.forEach { route ->
                append("typed|${route.crossingId}|${route.terminalChildCell}|${route.volumeM3PerYear.toBits()}\n")
                route.vertices.forEach { vertex ->
                    append("vertex|${vertex.id}|${vertex.xM.toBits()}|${vertex.yM.toBits()}|")
                        .append(vertex.originalElevationM.toBits()).append('|')
                        .append(vertex.conditionedElevationM.toBits()).append('\n')
                }
            }
            result.resolvedWaterLedger?.let { append("ledger|$it\n") }
        }
        return MessageDigest.getInstance("SHA-256").digest(fields.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun RegionalTerrainResult.downstreamCount(): Int = drainage.downstream.size
}
