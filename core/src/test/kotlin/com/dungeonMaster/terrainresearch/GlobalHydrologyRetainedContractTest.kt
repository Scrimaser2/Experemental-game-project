package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.generation.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.security.MessageDigest

/** Retained global/partition publication and physical inventory evidence over a lake-bearing world. */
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

    private fun digest(payload: String): String =
        MessageDigest.getInstance("SHA-256").digest(payload.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun bits(value: Double) = java.lang.Double.doubleToRawLongBits(value)

    private fun globalFingerprint(resolved: ConservativeHydrologyResultV1, graph: EffectiveHydrologyGraphV1): String =
        digest(buildString {
            resolved.lakes.toSortedMap().forEach { (lakeId, solution) ->
                append("lake:").append(lakeId).append(':').append(bits(solution.surfaceElevationM))
                append(':').append(bits(solution.volumeM3)).append(':').append(bits(solution.overflowM3PerYear))
                solution.floodedFractions.toSortedMap().forEach { (cell, fraction) ->
                    append(':').append(cell).append('=').append(bits(fraction))
                }
                append('\n')
            }
            resolved.routingReceivers.forEachIndexed { cell, receiver ->
                append("receiver:").append(cell).append(':').append(receiver).append('\n')
            }
            resolved.conditionedSurface.forEach { value ->
                append("conditioned:").append(java.lang.Float.floatToRawIntBits(value)).append('\n')
            }
            graph.nodes.forEach {
                append("node:").append(it.id).append(':').append(it.kind).append(':')
                    .append(bits(it.storageChangeM3PerYear)).append('\n')
            }
            graph.edges.forEach {
                append("edge:").append(it.id).append(':').append(it.from).append('>').append(it.to).append(':')
                    .append(bits(it.annualVolumeM3)).append(':').append(it.spatialStatus).append('\n')
            }
            graph.sources.forEach {
                append("source:").append(it.id).append(':').append(it.nodeId).append(':')
                    .append(bits(it.annualVolumeM3)).append('\n')
            }
            graph.losses.forEach {
                append("loss:").append(it.id).append(':').append(it.nodeId).append(':')
                    .append(bits(it.annualVolumeM3)).append('\n')
            }
            graph.lakeEquilibria.forEach {
                append("equilibrium:").append(it.lakeNodeId).append(':').append(bits(it.surfaceElevationM))
                    .append(':').append(bits(it.overflowM3PerYear)).append('\n')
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

    private fun contractFingerprint(contract: RegionalHydrologyContract): String = digest(contract.toString())

    @Test
    fun `retained global and partition publication survives later world graph and contract generation`() {
        val globalBefore = globalFingerprint(resolvedA, graphA)
        val partitionBefore = partitionFingerprint(partitionA)
        val contractBefore = contractFingerprint(contractA)

        val worldB = WorldModelGenerator(size).generate(WorldSeed(285101L), config)
        val resolvedB = ConservativeHydrologyResolver.resolveTerrain(worldB.fields, worldB.hydrology, config)
        val graphB = EffectiveHydrologyGraphBuilder.fromConservative(worldB, resolvedB)
        val inventoryB = ConservativeRegionPartitioner.physicalInventory(worldB, resolvedB, config)
        val partitionB = ConservativeRegionPartitioner.partition(graphB, inventoryB, 16_000.0, seed = 285101L)
        materialize(worldB, resolvedB, graphB, inventoryB, partitionB)

        assertEquals(globalBefore, globalFingerprint(resolvedA, graphA))
        assertEquals(partitionBefore, partitionFingerprint(partitionA))
        assertEquals(contractBefore, contractFingerprint(contractA))
        assertEquals(contractBefore, contractFingerprint(
            materialize(worldA, resolvedA, graphA, inventoryA, partitionA)
        ))
        assertNotEquals(globalBefore, globalFingerprint(resolvedB, graphB))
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
        val topology = LegacyEffectiveHydrologyTopologyPreparation.prepare(worldA)
        val duplicates = topology.nodes.groupBy { it.id }.filterValues { it.size > 1 }
        assertTrue(duplicates.isNotEmpty(), "expected repeated ocean/boundary identities")
        duplicates.forEach { (id, group) ->
            assertEquals(1, group.map { it.kind }.distinct().size, "conflicting duplicate kind for $id")
            assertEquals(1, group.map { it.storageChangeM3PerYear }.distinct().size,
                "conflicting duplicate storage for $id")
        }

        val graph = EffectiveHydrologyGraphBuilder.fromLegacy(worldA)
        assertEquals(graph.nodes.size, graph.nodes.map { it.id }.distinct().size)
        assertEquals(topology.nodes.map { it.id }.distinct(),
            graph.nodes.map { it.id })
    }
}
