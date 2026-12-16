package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.generation.*
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.security.MessageDigest

/**
 * GH25 retained global publication and physical inventory evidence over lake-bearing worlds.
 *
 * The fingerprint below inventories every published field of the conservative result and the
 * effective graph. Mutable primitive buffers are included because a Kotlin `val` or a read-only
 * collection interface does not imply deep immutability; their ownership is asserted separately.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GlobalHydrologyRetainedContractTest {
    private val size = 175
    private val config = HydrologyConfig()

    private val worldA by lazy { WorldModelGenerator(size).generate(WorldSeed(24301L), config) }
    private val resolvedA by lazy { ConservativeHydrologyResolver.resolveTerrain(worldA.fields, worldA.hydrology, config) }
    private val graphA by lazy { EffectiveHydrologyGraphBuilder.fromConservative(worldA, resolvedA) }
    private val inventoryA by lazy { ConservativeRegionPartitioner.physicalInventory(worldA, resolvedA, config) }
    private val partitionA by lazy {
        ConservativeRegionPartitioner.partition(graphA, inventoryA, 16_000.0, seed = 24301L)
    }
    private val contractA by lazy { materialize(worldA, resolvedA, graphA, inventoryA, partitionA) }

    private fun materialize(
        world: GeneratedWorld,
        resolved: ConservativeHydrologyResultV1,
        graph: EffectiveHydrologyGraphV1,
        inventory: List<PhysicalCellInventory>,
        partition: RegionalPartitionResult
    ): RegionalHydrologyContract {
        val region = partition.ownership.bounds.first().id
        return partition.contract(
            region, graph,
            originalParentElevationM = world.hydrology.filledHeight.map { it.toDouble() }.toDoubleArray(),
            conditionedParentElevationM = graph.conditionedElevationByCell.toDoubleArray(),
            physicalInventory = inventory
        )
    }

    /** Representative subsequent regional generation consuming world B partition state. */
    private fun generateRegion(
        world: GeneratedWorld,
        graph: EffectiveHydrologyGraphV1,
        inventory: List<PhysicalCellInventory>,
        partition: RegionalPartitionResult
    ): RegionalTerrainResult {
        val bounds = partition.ownership.bounds.first()
        return RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, bounds, 16_000.0, 250, graph, partition, inventory))
    }

    private fun digest(payload: String): String =
        MessageDigest.getInstance("SHA-256").digest(payload.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun bits(value: Double) = java.lang.Double.doubleToRawLongBits(value)

    private fun floatBits(value: Float) = java.lang.Float.floatToRawIntBits(value)

    private fun solutionFingerprint(solution: ConservativeLakeSolution): String = buildString {
        append(bits(solution.surfaceElevationM)).append(':')
        append(bits(solution.physicalAreaCells)).append(':')
        append(bits(solution.volumeM3)).append(':')
        append(bits(solution.dryCatchmentInflowM3PerYear)).append(':')
        append(bits(solution.externalInflowM3PerYear)).append(':')
        append(bits(solution.precipitationM3PerYear)).append(':')
        append(bits(solution.evaporationM3PerYear)).append(':')
        append(bits(solution.infiltrationM3PerYear)).append(':')
        append(bits(solution.overflowM3PerYear)).append(':')
        append(solution.spills).append(':')
        append(bits(solution.balanceResidualM3PerYear)).append(':')
        solution.floodedFractions.toSortedMap().forEach { (cell, fraction) ->
            append(cell).append('=').append(bits(fraction)).append(',')
        }
    }

    private fun lakeInputFingerprint(input: ConservativeLakeInput): String = buildString {
        append(bits(input.spillwayElevationM)).append(':')
        append(bits(input.externalInflowM3PerYear)).append(':')
        append(bits(input.localDryCatchmentInflowM3PerYear)).append(':')
        append(input.minimumLakeAreaCells).append(':')
        append(bits(input.toleranceM3PerYear)).append(':')
        input.cells.forEach { cell ->
            append(cell.cellId).append(',')
            append(bits(cell.bottomElevationM)).append(',')
            append(bits(cell.bandHeightM)).append(',')
            append(bits(cell.dryRunoffM3PerYear)).append(',')
            append(bits(cell.precipitationM3PerYear)).append(',')
            append(bits(cell.evaporationM3PerYear)).append(',')
            append(bits(cell.infiltrationM3PerYear)).append(',')
            append(bits(cell.cellAreaM2)).append(';')
        }
    }

    private fun edgeFingerprint(edge: EffectiveFlowEdge): String = buildString {
        append(edge.id).append(':').append(edge.from).append('>').append(edge.to).append(':')
        append(bits(edge.annualVolumeM3)).append(':').append(edge.type).append(':')
        append(edge.parentCell).append(':').append(edge.provenance).append(':')
        edge.parentRasterPath.forEach { append(it).append(',') }
        append(':').append(edge.entryCoordinate).append(':').append(edge.exitCoordinate)
        append(':').append(edge.lakeSemantics).append(':').append(edge.parentCatchmentId)
        append(':').append(edge.spatialStatus)
    }

    /** Complete published-state inventory: scalars, value objects, arrays and collections with backing storage. */
    private fun globalFingerprint(resolved: ConservativeHydrologyResultV1, graph: EffectiveHydrologyGraphV1): String =
        digest(buildString {
            resolved.lakes.toSortedMap().forEach { (lakeId, solution) ->
                append("lake:").append(lakeId).append(':').append(solutionFingerprint(solution)).append('\n')
            }
            resolved.lakeOwnerByCell.toSortedMap().forEach { (cell, lakeId) ->
                append("owner:").append(cell).append(':').append(lakeId).append('\n')
            }
            resolved.lakeInputs.toSortedMap().forEach { (lakeId, input) ->
                append("input:").append(lakeId).append(':').append(lakeInputFingerprint(input)).append('\n')
            }
            resolved.cascadeNodes.forEach { lake ->
                append("cascade:").append(lake.id).append(':').append(lake.downstreamLakeId).append(':')
                    .append(lake.outletCell).append(':').append(lake.spillCell).append(':')
                    .append(lakeInputFingerprint(lake.input)).append('\n')
            }
            append("terminal-discharge:").append(bits(resolved.terminalDischargeM3PerYear)).append('\n')
            resolved.routingReceivers.forEachIndexed { cell, receiver ->
                append("receiver:").append(cell).append(':').append(receiver).append('\n')
            }
            resolved.conditionedSurface.forEach { value ->
                append("conditioned:").append(floatBits(value)).append('\n')
            }
            graph.nodes.forEach {
                append("node:").append(it.id).append(':').append(it.kind).append(':')
                    .append(bits(it.storageChangeM3PerYear)).append('\n')
            }
            graph.edges.forEach { append("edge:").append(edgeFingerprint(it)).append('\n') }
            graph.sources.forEach {
                append("source:").append(it.id).append(':').append(it.nodeId).append(':')
                    .append(bits(it.annualVolumeM3)).append(':').append(it.type).append(':')
                    .append(it.physicalCellId).append('\n')
            }
            graph.losses.forEach {
                append("loss:").append(it.id).append(':').append(it.nodeId).append(':')
                    .append(bits(it.annualVolumeM3)).append(':').append(it.type).append('\n')
            }
            graph.terminals.sorted().forEach { append("terminal:").append(it).append('\n') }
            graph.lakeEquilibria.forEach {
                append("equilibrium:").append(it.lakeNodeId).append(':').append(bits(it.surfaceElevationM))
                    .append(':').append(bits(it.spillwayElevationM)).append(':')
                    .append(bits(it.overflowM3PerYear)).append(':').append(it.spills).append('\n')
            }
            graph.routingReceivers.forEachIndexed { cell, receiver ->
                append("graph-receiver:").append(cell).append(':').append(receiver).append('\n')
            }
            graph.floodedLakeByCell.toSortedMap().forEach { (cell, lake) ->
                append("flooded:").append(cell).append(':').append(lake).append('\n')
            }
            graph.conditionedElevationByCell.forEachIndexed { cell, elevation ->
                append("graph-conditioned:").append(cell).append(':').append(bits(elevation)).append('\n')
            }
            graph.spillwayByLakeNode.toSortedMap().forEach { (lake, transition) ->
                append("spillway:").append(lake).append(':').append(transition).append('\n')
            }
            graph.lakeOwnershipByCell.toSortedMap().forEach { (cell, lake) ->
                append("lake-owner:").append(cell).append(':').append(lake).append('\n')
            }
        })

    private fun partitionFingerprint(partition: RegionalPartitionResult): String = digest(buildString {
        append("hash:").append(partition.canonicalHash).append('\n')
        partition.ownership.byCell.forEachIndexed { cell, region -> append("owner:").append(cell).append(':').append(region).append('\n') }
        partition.physicalTransfers.forEach {
            append("transfer:").append(it.id).append(':').append(it.fromRegion).append('>').append(it.toRegion)
                .append(':').append(bits(it.annualVolumeM3)).append('\n')
        }
        partition.lakeTransfers.forEach {
            append("lake-transfer:").append(it.id).append(':').append(bits(it.annualVolumeM3)).append('\n')
        }
        partition.ledgers.forEach {
            append("ledger:").append(it.region).append(':').append(bits(it.localPrecipitationM3)).append(':')
                .append(bits(it.boundaryInflowM3)).append(':').append(bits(it.localLossesM3)).append(':')
                .append(bits(it.boundaryOutflowM3)).append(':').append(bits(it.terminalDischargeM3)).append(':')
                .append(bits(it.residualM3)).append('\n')
        }
        partition.mandatoryRiverTransferIds.sorted().forEach { append("river:").append(it).append('\n') }
    })


    /** Complete published-state inventory of one physical inventory item list (raw bits). */
    private fun inventoryFingerprint(inventory: List<PhysicalCellInventory>): String =
        digest(buildString {
            inventory.forEach { item ->
                append(item.cell).append(':').append(item.lakeId)
                    .append(':').append(bits(item.precipitationM3PerYear))
                    .append(':').append(bits(item.lossesM3PerYear))
                    .append(':').append(bits(item.lakePrecipitationM3PerYear))
                    .append(':').append(bits(item.lakeLossesM3PerYear))
                    .append(':').append(bits(item.physicalAreaM2))
                    .append(':').append(bits(item.dryFraction))
                    .append(':').append(bits(item.floodedFraction))
                    .append(':').append(bits(item.dryEvaporationM3PerYear))
                    .append(':').append(bits(item.dryInfiltrationM3PerYear))
                    .append(':').append(bits(item.lakeEvaporationM3PerYear))
                    .append(':').append(bits(item.lakeInfiltrationM3PerYear))
                    .append(':').append(bits(item.lakeVolumeM3))
                    .append(':').append(bits(item.expectedPrecipitationM3PerYear)).append('\n')
            }
        })

    /** Complete published-state inventory of the independent audit result objects. */
    private fun auditFingerprint(
        audit: EffectiveHydrologyAudit,
        spatial: SpatialPathAudit,
        worldAudit: EffectiveHydrologyAudit
    ): String = digest(buildString {
        fun appendAudit(label: String, value: EffectiveHydrologyAudit) {
            append(label).append(':').append(value.valid).append(':').append(value.issues).append('\n')
            value.balances.forEach { balance ->
                append(label).append("-balance:").append(balance.nodeId)
                    .append(':').append(bits(balance.incomingM3))
                    .append(':').append(bits(balance.sourcesM3))
                    .append(':').append(bits(balance.outgoingM3))
                    .append(':').append(bits(balance.lossesM3))
                    .append(':').append(bits(balance.storageChangeM3))
                    .append(':').append(bits(balance.residualM3)).append('\n')
            }
        }
        appendAudit("audit", audit)
        appendAudit("world-audit", worldAudit)
        append("spatial:").append(spatial.valid).append(':').append(spatial.issues)
            .append(':').append(spatial.unsupportedEdgeIds)
            .append(':').append(spatial.uphillOriginalTransitions)
            .append(':').append(spatial.uphillConditionedTransitions)
            .append(':').append(bits(spatial.maximumPositiveOriginalDelta))
            .append(':').append(bits(spatial.maximumPositiveConditionedDelta))
            .append(':').append(spatial.conditionedToleranceViolations).append('\n')
    })

    /** Published world surfaces retained for the GH25 before/after comparison. */
    private fun worldFingerprint(world: GeneratedWorld): String = digest(buildString {
        append(world.size).append(':')
        world.hydrology.downstream.forEach { append(it).append(',') }
        append(':')
        world.hydrology.filledHeight.forEach { append(floatBits(it)).append(',') }
    })

    private fun contractFingerprint(contract: RegionalHydrologyContract): String = digest(contract.toString())

    @Test
    fun `retained global and partition publication survives later world graph and contract generation`() {
        val globalBefore = globalFingerprint(resolvedA, graphA)
        val partitionBefore = partitionFingerprint(partitionA)
        val contractBefore = contractFingerprint(contractA)
        // GH25: retain the actual published inventory, world and independent audit objects.
        // RegionalPhysicalInventoryValidation.validate publishes no result object (Unit), so
        // it is exercised before the later operations and cannot be retained as an instance.
        RegionalPhysicalInventoryValidation.validate(graphA, inventoryA, size * size)
        val inventoryBefore = inventoryFingerprint(inventoryA)
        val worldBefore = worldFingerprint(worldA)
        val auditA = EffectiveHydrologyValidator.validate(graphA)
        val spatialAuditA = EffectiveHydrologyValidator.validateSpatialPaths(graphA, worldA)
        val worldAuditA = EffectiveHydrologyValidator.validateAgainstWorld(graphA, worldA)
        val auditBefore = auditFingerprint(auditA, spatialAuditA, worldAuditA)

        val worldB = WorldModelGenerator(size).generate(WorldSeed(285101L), config)
        val resolvedB = ConservativeHydrologyResolver.resolveTerrain(worldB.fields, worldB.hydrology, config)
        val graphB = EffectiveHydrologyGraphBuilder.fromConservative(worldB, resolvedB)
        val inventoryB = ConservativeRegionPartitioner.physicalInventory(worldB, resolvedB, config)
        val partitionB = ConservativeRegionPartitioner.partition(graphB, inventoryB, 16_000.0, seed = 285101L)
        materialize(worldB, resolvedB, graphB, inventoryB, partitionB)
        val regionB = generateRegion(worldB, graphB, inventoryB, partitionB)
        assertTrue(regionB.status in setOf("PASS", "UNSATISFIED_CONSTRAINTS", "UNSATISFIED_LAKE_FOOTPRINT",
            "UNSUPPORTED_LAKE_SHORELINE", "UNSUPPORTED_PHYSICAL_PORTS"),
            "representative regional generation status ${regionB.status}: ${regionB.message}")
        assertEquals(partitionB.ownership.bounds.first().id, regionB.region)

        assertEquals(globalBefore, globalFingerprint(resolvedA, graphA))
        assertEquals(partitionBefore, partitionFingerprint(partitionA))
        assertEquals(contractBefore, contractFingerprint(contractA))
        // The same retained inventory/world/audit instances still publish identical state.
        assertEquals(inventoryBefore, inventoryFingerprint(inventoryA))
        assertEquals(worldBefore, worldFingerprint(worldA))
        assertEquals(auditBefore, auditFingerprint(auditA, spatialAuditA, worldAuditA))
        assertNotEquals(inventoryBefore, inventoryFingerprint(inventoryB))
        assertNotEquals(auditBefore, auditFingerprint(
            EffectiveHydrologyValidator.validate(graphB),
            EffectiveHydrologyValidator.validateSpatialPaths(graphB, worldB),
            EffectiveHydrologyValidator.validateAgainstWorld(graphB, worldB)))
        assertEquals(contractBefore, contractFingerprint(
            materialize(worldA, resolvedA, graphA, inventoryA, partitionA)
        ))
        assertNotEquals(globalBefore, globalFingerprint(resolvedB, graphB))
        assertNotEquals(partitionBefore, partitionFingerprint(partitionB))
    }

    @Test
    fun `published hydrology buffers own their storage and never alias world state`() {
        // conditionedSurface is a defensive copy of the legacy conditioned height field.
        val worldConditioned = worldA.hydrology.filledHeight.copyOf()
        resolvedA.conditionedSurface[0] = resolvedA.conditionedSurface[0] + 1.0f
        assertArrayEquals(worldConditioned, worldA.hydrology.filledHeight)
        resolvedA.conditionedSurface[0] = worldConditioned[0]

        // routingReceivers is a transferred owned buffer, not the legacy downstream array.
        assertNotSame(worldA.hydrology.downstream, resolvedA.routingReceivers)
        assertFalse(resolvedA.routingReceivers === worldA.hydrology.downstream)

        // The effective graph publishes copies: keeping a reference does not observe later mutation
        // of the conservative result arrays.
        val graphReceivers = graphA.routingReceivers.toIntArray()
        val graphConditioned = graphA.conditionedElevationByCell.toDoubleArray()
        val savedReceiver = resolvedA.routingReceivers[0]
        val savedConditioned = resolvedA.conditionedSurface[0]
        resolvedA.routingReceivers[0] = 123_456_789
        resolvedA.conditionedSurface[0] = savedConditioned + 7.0f
        try {
            assertArrayEquals(graphReceivers, graphA.routingReceivers.toIntArray())
            assertArrayEquals(graphConditioned, graphA.conditionedElevationByCell.toDoubleArray(), 0.0)
        } finally {
            resolvedA.routingReceivers[0] = savedReceiver
            resolvedA.conditionedSurface[0] = savedConditioned
        }
    }

    @Test
    fun `physical inventory reconciles land lake and expected precipitation terms`() {
        RegionalPhysicalInventoryValidation.validate(graphA, inventoryA, size * size)

        val landCells = (0 until size * size).filter {
            worldA.fields.landMask[it / size][it % size]
        }.toSet()
        assertEquals(landCells, inventoryA.map { it.cell }.toSet())
        assertTrue(inventoryA.any { it.lakeId != null })

        inventoryA.forEach { item ->
            assertEquals(item.expectedPrecipitationM3PerYear * item.dryFraction +
                item.lakePrecipitationM3PerYear, item.precipitationM3PerYear, 1e-6)
            assertEquals(item.physicalAreaM2, config.cellAreaM2, 1e-9)
            assertEquals(1.0, item.dryFraction + item.floodedFraction, 1e-9)
            assertEquals(item.dryEvaporationM3PerYear + item.dryInfiltrationM3PerYear +
                item.lakeEvaporationM3PerYear + item.lakeInfiltrationM3PerYear,
                item.lossesM3PerYear, 1e-9)
            assertTrue(item.floodedFraction in 0.0..1.0)
            if (item.lakeId == null) assertEquals(0.0, item.floodedFraction)
        }
        assertEquals(inventoryA.sumOf { it.precipitationM3PerYear },
            graphA.sources.sumOf { it.annualVolumeM3 }, 1.0)
        assertEquals(inventoryA.sumOf { it.lossesM3PerYear },
            graphA.losses.sumOf { it.annualVolumeM3 }, 1.0)
    }

    @Test
    fun `legacy topology duplicate identities are structurally uniform before first wins`() {
        listOf(24301L, 285101L, 229668L).forEach { seed ->
            val world = if (seed == 24301L) worldA else WorldModelGenerator(size).generate(WorldSeed(seed), config)
            val topology = LegacyEffectiveHydrologyTopologyPreparation.prepare(world)
            val duplicates = topology.nodes.groupBy { it.id }.filterValues { it.size > 1 }
            assertTrue(duplicates.isNotEmpty(), "seed $seed expected repeated ocean/boundary identities")
            duplicates.forEach { (id, group) ->
                assertEquals(1, group.map { it.kind }.distinct().size, "seed $seed conflicting duplicate kind for $id")
                assertEquals(1, group.map { it.storageChangeM3PerYear }.distinct().size,
                    "seed $seed conflicting duplicate storage for $id")
            }

            val graph = EffectiveHydrologyGraphBuilder.fromLegacy(world)
            assertEquals(graph.nodes.size, graph.nodes.map { it.id }.distinct().size, "seed $seed")
            assertEquals(topology.nodes.map { it.id }.distinct(), graph.nodes.map { it.id }, "seed $seed")
        }
    }
}
