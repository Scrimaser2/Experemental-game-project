package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Direct partition ownership, crossing, lake attribution and contract materialization fixtures. */
class RegionalPartitionContractTest {
    @Test
    fun `region enumeration permutations preserve ownership and invalid enumerations are rejected`() {
        val canonical = RegionalOwnershipPreparation.prepare(4, 1_000.0, 3_000.0, 1_000.0, null)
        val reversed = RegionalOwnershipPreparation.prepare(
            4, 1_000.0, 3_000.0, 1_000.0, canonical.regionIds.reversed()
        )
        val shuffled = RegionalOwnershipPreparation.prepare(
            4, 1_000.0, 3_000.0, 1_000.0,
            listOf(RegionId(2, 2), RegionId(0, 1), RegionId(2, 0), RegionId(1, 1),
                RegionId(0, 0), RegionId(1, 2), RegionId(0, 2), RegionId(1, 0), RegionId(2, 1))
        )

        assertEquals(canonical.ownership.byCell, reversed.ownership.byCell)
        assertEquals(canonical.ownership.byCell, shuffled.ownership.byCell)
        assertEquals(canonical.regionIds.toSet(), shuffled.regionIds.toSet())
        assertEquals(9, canonical.regionIds.size)

        val missing = assertThrows(IllegalArgumentException::class.java) {
            RegionalOwnershipPreparation.prepare(4, 1_000.0, 3_000.0, 1_000.0, canonical.regionIds.dropLast(1))
        }
        assertEquals("Region enumeration must contain each owned region exactly once", missing.message)
        assertThrows(IllegalArgumentException::class.java) {
            RegionalOwnershipPreparation.prepare(4, 1_000.0, 3_000.0, 1_000.0, canonical.regionIds + RegionId(0, 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RegionalOwnershipPreparation.prepare(4, 1_000.0, 3_000.0, 1_000.0, canonical.regionIds + RegionId(9, 9))
        }
    }

    @Test
    fun `canonical horizontal and vertical crossings preserve direction and endpoint geometry`() {
        val horizontal = ConservativeRegionPartitioner.canonicalCrossing(
            1, 2, 4, 1_000.0, 1_000.0, 3_000.0, RegionId(1, 0), RegionId(2, 0)
        )
        assertEquals(2_000.0, horizontal.x)
        assertEquals(0.0, horizontal.y)
        assertTrue(horizontal.intermediateRegions.isEmpty())
        assertEquals(RegionId(1, 0), horizontal.crossings.single().fromRegion)
        assertEquals(RegionId(2, 0), horizontal.crossings.single().toRegion)

        val reverse = ConservativeRegionPartitioner.canonicalCrossing(
            2, 1, 4, 1_000.0, 1_000.0, 3_000.0, RegionId(2, 0), RegionId(1, 0)
        )
        assertEquals(1_000.0, reverse.x)
        assertEquals(RegionId(2, 0), reverse.crossings.single().fromRegion)
        assertEquals(RegionId(1, 0), reverse.crossings.single().toRegion)

        val vertical = ConservativeRegionPartitioner.canonicalCrossing(
            4, 8, 4, 1_000.0, 1_000.0, 3_000.0, RegionId(0, 1), RegionId(0, 2)
        )
        assertEquals(0.0, vertical.x)
        assertEquals(2_000.0, vertical.y)
        assertEquals(RegionId(0, 1), vertical.crossings.single().fromRegion)
        assertEquals(RegionId(0, 2), vertical.crossings.single().toRegion)
    }

    private fun crossingGraph() = EffectiveHydrologyGraphV1(
        nodes = emptyList(),
        edges = listOf(
            EffectiveFlowEdge("raster:1:2", "cell:1", "cell:2", 10.0, "RASTER_D8", 1,
                "fixture", listOf(1, 2), spatialStatus = "RECONSTRUCTED"),
            EffectiveFlowEdge("boundary:2", "cell:2", "boundary:2", 10.0, "WORLD_BOUNDARY_DISCHARGE", 2,
                "fixture", listOf(2), spatialStatus = "RECONSTRUCTED"),
            EffectiveFlowEdge("raster:4:8", "cell:4", "cell:8", 20.0, "RASTER_D8", 4,
                "fixture", listOf(4, 8), spatialStatus = "RECONSTRUCTED"),
            EffectiveFlowEdge("boundary:8", "cell:8", "boundary:8", 20.0, "WORLD_BOUNDARY_DISCHARGE", 8,
                "fixture", listOf(8), spatialStatus = "RECONSTRUCTED")
        ),
        sources = listOf(
            HydrologicalSource("land:1", "cell:1", 10.0, "LAND_PRECIPITATION", 1),
            HydrologicalSource("land:4", "cell:4", 20.0, "LAND_PRECIPITATION", 4)
        ),
        losses = emptyList(), terminals = emptySet(),
        routingReceivers = List(16) { -1 }
    )

    @Test
    fun `directional boundary transfers reconstruct both horizontal and vertical crossings`() {
        val inventory = listOf(PhysicalCellInventory(1, 10.0, 0.0), PhysicalCellInventory(4, 20.0, 0.0))
        val partition = ConservativeRegionPartitioner.partition(
            crossingGraph(), inventory, 1_000.0, 3_000.0, 1_000.0
        )

        assertEquals(listOf("raster:1:2", "raster:4:8"), partition.physicalTransfers.map { it.id })
        val horizontal = partition.physicalTransfers[0]
        assertEquals(RegionId(1, 0), horizontal.fromRegion)
        assertEquals(RegionId(2, 0), horizontal.toRegion)
        assertEquals(10.0, horizontal.annualVolumeM3)
        assertEquals(2_000.0, horizontal.crossingX_M)
        val vertical = partition.physicalTransfers[1]
        assertEquals(RegionId(0, 1), vertical.fromRegion)
        assertEquals(RegionId(0, 2), vertical.toRegion)
        assertEquals(20.0, vertical.annualVolumeM3)
        assertEquals(2_000.0, vertical.crossingY_M)
        assertTrue(ConservativeRegionPartitioner.validatePhysicalTransfers(
            partition.ownership, partition.physicalTransfers
        ).valid)
    }

    @Test
    fun `lake accounting allocation orders donors and receivers canonically per lake`() {
        val regions = listOf(RegionId(0, 0), RegionId(0, 1), RegionId(1, 0), RegionId(1, 1))
        val transfers = RegionalLakeAccountingAllocation.allocate(
            mapOf(
                ("L" to RegionId(0, 0)) to 10.0,
                ("L" to RegionId(0, 1)) to -10.0,
                ("L" to RegionId(1, 0)) to -10.0,
                ("L" to RegionId(1, 1)) to 10.0,
                ("A" to RegionId(0, 0)) to 5.0,
                ("A" to RegionId(1, 0)) to -5.0
            ),
            regions
        )

        assertEquals(
            listOf(
                "lake-internal:A:0,0:1,0", "lake-internal:L:0,0:1,1", "lake-internal:L:0,0:1,0",
                "lake-internal:L:0,0:0,1"
            ),
            transfers.map { it.id }
        )
        val surplus = transfers.single { it.id == "lake-internal:L:0,0:1,1" }
        assertEquals(RegionId(1, 1), surplus.fromRegion)
        assertEquals(RegionId(0, 0), surplus.toRegion)
        assertEquals(10.0, surplus.annualVolumeM3)
        assertEquals(RegionId(0, 0), transfers.last().fromRegion)
        assertEquals(RegionId(0, 1), transfers.last().toRegion)

        val unbalanced = assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeAccountingAllocation.allocate(mapOf(("L" to RegionId(0, 0)) to 10.0), regions)
        }
        assertTrue(unbalanced.message!!.startsWith("Global lake accounting does not balance for lake L"))
        val disconnected = assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeAccountingAllocation.allocate(
                mapOf(("L" to RegionId(0, 0)) to 10.0, ("L" to RegionId(2, 2)) to -10.0),
                regions + RegionId(2, 2)
            )
        }
        assertEquals("Lake L attribution spans disconnected regions", disconnected.message)
    }

    private fun contractGraph() = EffectiveHydrologyGraphV1(
        nodes = emptyList(),
        edges = listOf(
            EffectiveFlowEdge("boundary:0", "cell:0", "boundary:0", 8.0, "WORLD_BOUNDARY_DISCHARGE", 0,
                "fixture", listOf(0), spatialStatus = "RECONSTRUCTED")
        ),
        sources = listOf(
            HydrologicalSource("land:0", "cell:0", 10.0, "LAND_PRECIPITATION", 0),
            HydrologicalSource("lake:1", "lake-node:lake-A", 5.0, "LAKE_PRECIPITATION", 1)
        ),
        losses = listOf(
            HydrologicalLoss("land-loss:0", "cell:0", 2.0, "LAND_EVAPORATION"),
            HydrologicalLoss("lake-loss:1", "lake-node:lake-A", 5.0, "LAKE_EVAPORATION")
        ),
        terminals = emptySet(),
        lakeEquilibria = listOf(LakeEquilibriumRecord("lake-node:lake-A", 20.0, 25.0, 0.0, false)),
        routingReceivers = listOf(1, 2, 3, -1),
        floodedLakeByCell = mapOf(1 to "lake-node:lake-A"),
        lakeOwnershipByCell = mapOf(1 to "lake-node:lake-A")
    )

    private fun contractInventory() = listOf(
        PhysicalCellInventory(0, 10.0, 2.0, dryEvaporationM3PerYear = 2.0),
        PhysicalCellInventory(1, 5.0, 5.0, lakeId = "lake-A", lakePrecipitationM3PerYear = 5.0,
            lakeLossesM3PerYear = 5.0, physicalAreaM2 = 4_000_000.0, dryFraction = 0.5,
            floodedFraction = 0.5, lakeEvaporationM3PerYear = 5.0, lakeVolumeM3 = 1_000.0)
    )

    private fun fullOwnership(size: Int): RegionOwnership =
        RegionOwnership(size, List(size * size) { RegionId(0, 0) },
            listOf(OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, size * 500.0, size * 500.0)))

    @Test
    fun `parent topology and source destination contracts expose only authoritative owned state`() {
        val graph = contractGraph()
        val inventory = contractInventory()
        val partition = ConservativeRegionPartitioner.partition(
            graph, inventory, 1_000.0, 1_000.0, 500.0
        )
        val contract = partition.contract(
            RegionId(0, 0), graph,
            doubleArrayOf(10.0, 11.0, 12.0, 13.0),
            doubleArrayOf(10.5, 11.5, 12.5, 13.5),
            inventory, riverThresholdM3PerYear = 5.0
        )

        assertEquals(listOf(0, 1, 2, 3), contract.parentCellIds)
        assertEquals(listOf(0, 1, 2, 3).associateWith { RegionId(0, 0) }, contract.parentOwnership)
        assertEquals(mapOf(0 to 1, 1 to 2, 2 to 3), contract.internalEffectiveDrainageTopology)
        assertEquals(mapOf(0 to 1, 1 to 2, 2 to 3, 3 to -1), contract.parentDrainageDestinations)
        assertEquals(listOf(10.0, 11.0, 12.0, 13.0), contract.originalParentElevationsM.values.toList())
        assertEquals(listOf(10.5, 11.5, 12.5, 13.5), contract.conditionedParentElevationsM.values.toList())

        assertEquals(2, contract.physicalTermsByParentCell.size)
        assertEquals(8.0, contract.physicalTermsByParentCell.single { it.parentCell == 0 }.netRunoffM3PerYear)
        assertEquals(0.0, contract.physicalTermsByParentCell.single { it.parentCell == 1 }.netRunoffM3PerYear)
        assertEquals(8.0, contract.localNetRunoffBudgetM3PerYear)
        assertEquals(setOf("lake-A"), contract.lakeMembership)
        assertEquals(mapOf(0 to "lake-A"), contract.authoritativeLakeDestinationByParentCell)
        assertEquals(20.0, contract.authoritativeLakeSurfaceElevationM.getValue("lake-A"))
        assertTrue(contract.regionalLakes.containsKey("lake-A"))
        assertEquals(0.0, RegionalSourceBudgetEvidence.measure(graph, partition, inventory, RegionId(0, 0)))
    }

    private fun bits(value: Double) = java.lang.Double.doubleToRawLongBits(value)

    /** RP24: canonical inventory of every published contract field; nested value objects use sorted data-class order. */
    private fun contractFingerprint(contract: RegionalHydrologyContract): String = buildString {
        append("region=").append(contract.region)
        append("|seed=").append(contract.seed)
        append("|version=").append(contract.generatorVersion)
        append("|identity=").append(contract.authoritativeGraphIdentity)
        append("|budget=").append(bits(contract.localPhysicalSourceBudgetM3)).append(',')
            .append(bits(contract.localNetRunoffBudgetM3PerYear))
        append("|boundary=").append(contract.physicalBoundaryConstraints.joinToString(";"))
        append("|rivers=").append(contract.mandatoryRiverConnections.joinToString(";"))
        append("|lakeMembership=").append(contract.lakeMembership.sorted())
        append("|lakeSurfaces=").append(contract.authoritativeLakeSurfaceElevationM.toSortedMap().mapValues { bits(it.value) })
        append("|accounting=").append(contract.accountingOnlyTransfers.joinToString(";"))
        append("|parentCells=").append(contract.parentCellIds)
        append("|ownership=").append(contract.parentOwnership.toSortedMap())
        append("|original=").append(contract.originalParentElevationsM.toSortedMap().mapValues { bits(it.value) })
        append("|conditioned=").append(contract.conditionedParentElevationsM.toSortedMap().mapValues { bits(it.value) })
        append("|topology=").append(contract.internalEffectiveDrainageTopology.toSortedMap())
        append("|destinations=").append(contract.parentDrainageDestinations.toSortedMap())
        append("|terms=").append(contract.physicalTermsByParentCell.joinToString(";"))
        append("|spillways=").append(contract.spillwayGeometry.toSortedMap())
        append("|lakeContracts=").append(contract.regionalLakes.toSortedMap())
        append("|lakeDestinations=").append(contract.authoritativeLakeDestinationByParentCell.toSortedMap())
        append("|footprints=").append(contract.refinedLakeFootprints.toSortedMap())
    }

    private fun sharedContractFingerprint(contracts: Map<RegionId, RegionalSpatialFlowContract>): Map<RegionId, String> =
        contracts.toSortedMap().mapValues { it.value.toString() }

    @Test
    fun `retained partition contracts survive rematerialization shared generation and a second partition`() {
        val size = 64
        val config = HydrologyConfig()
        val worldA = WorldModelGenerator(size).generate(WorldSeed(24301L), config)
        val resolvedA = ConservativeHydrologyResolver.resolveTerrain(worldA.fields, worldA.hydrology, config)
        val graphA = EffectiveHydrologyGraphBuilder.fromConservative(worldA, resolvedA)
        val inventoryA = ConservativeRegionPartitioner.physicalInventory(worldA, resolvedA, config)
        val partitionA = ConservativeRegionPartitioner.partition(graphA, inventoryA, 16_000.0, seed = 24301L)
        val regionsA = partitionA.ownership.bounds.map { it.id }
        assertTrue(regionsA.size >= 2, "partition fixture must retain multiple regions")
        val original = worldA.hydrology.filledHeight.map { it.toDouble() }.toDoubleArray()
        val conditioned = graphA.conditionedElevationByCell.toDoubleArray()

        fun materializeAll(order: List<RegionId>): Map<RegionId, RegionalHydrologyContract> =
            order.associateWith { partitionA.contract(it, graphA, original, conditioned, inventoryA) }

        // RP24: retain one actual shared-contract map and pass that same instance into
        // regional generation below; reprojection is asserted separately at the end.
        val retainedShared = SpatialTransferProjector.project(partitionA)
        val sharedBefore = sharedContractFingerprint(retainedShared)
        val partitionBefore = partitionInventoryFingerprint(partitionA)
        val canonical = materializeAll(regionsA)
        val canonicalFingerprints = canonical.mapValues { contractFingerprint(it.value) }
        assertEquals(canonical, materializeAll(regionsA))

        // Rematerialization in a different valid order is equal but not the same instances.
        val reversed = materializeAll(regionsA.reversed())
        reversed.forEach { (region, contract) ->
            assertEquals(canonicalFingerprints.getValue(region), contractFingerprint(contract),
                "reversed rematerialization for $region")
            assertTrue(canonical.getValue(region) !== contract, "rematerialization must not return retained instance")
        }

        // Representative regional generation consuming retained shared contracts.
        val bounds = partitionA.ownership.bounds.first()
        val generated = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(worldA, bounds, 16_000.0, 250, graphA, partitionA, inventoryA, precomputedSpatialContracts = retainedShared))
        assertEquals(bounds.id, generated.region)

        // Independent partition B from a meaningfully different world.
        val worldB = WorldModelGenerator(size).generate(WorldSeed(285101L), config)
        val resolvedB = ConservativeHydrologyResolver.resolveTerrain(worldB.fields, worldB.hydrology, config)
        val graphB = EffectiveHydrologyGraphBuilder.fromConservative(worldB, resolvedB)
        val inventoryB = ConservativeRegionPartitioner.physicalInventory(worldB, resolvedB, config)
        val partitionB = ConservativeRegionPartitioner.partition(graphB, inventoryB, 16_000.0, seed = 285101L)
        val originalB = worldB.hydrology.filledHeight.map { it.toDouble() }.toDoubleArray()
        val conditionedB = graphB.conditionedElevationByCell.toDoubleArray()
        partitionB.ownership.bounds.forEach {
            partitionB.contract(it.id, graphB, originalB, conditionedB, inventoryB)
        }
        assertNotEquals(partitionA.canonicalHash, partitionB.canonicalHash)

        // Retained partition A and its contracts are unchanged after B work. The first
        // assertion reads the retained canonical instances themselves; rematerialization
        // equality is a separate property asserted here again for completeness.
        assertEquals(canonicalFingerprints, canonical.mapValues { contractFingerprint(it.value) })
        assertEquals(canonicalFingerprints, materializeAll(regionsA).mapValues { contractFingerprint(it.value) })
        assertEquals(partitionBefore, partitionInventoryFingerprint(partitionA))
        assertEquals(sharedBefore, sharedContractFingerprint(retainedShared))
        assertEquals(sharedBefore, sharedContractFingerprint(SpatialTransferProjector.project(partitionA)))
    }


    /** Complete retained-state inventory of a partition: ownership, bounds, transfers,
     * crossings, lake accounting, ledgers, residuals and mandatory identities. */
    private fun partitionInventoryFingerprint(partition: RegionalPartitionResult): String {
        fun bits(value: Double): Long = java.lang.Double.doubleToRawLongBits(value)
        fun digest(payload: String): String =
            java.security.MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
                .joinToString("") { "%02x".format(it) }
        return digest(buildString {
            append("seed:").append(partition.seed).append('\n')
            append("hash:").append(partition.canonicalHash).append('\n')
            append("millis:").append(bits(partition.partitionMillis)).append('\n')
            append("raster:").append(partition.ownership.rasterSize).append('\n')
            partition.ownership.byCell.forEachIndexed { cell, region ->
                append("owner:").append(cell).append(':').append(region).append('\n')
            }
            partition.ownership.bounds.forEach { bound ->
                append("bounds:").append(bound.id).append(':').append(bits(bound.minX))
                    .append(':').append(bits(bound.minY)).append(':').append(bits(bound.maxX))
                    .append(':').append(bits(bound.maxY)).append('\n')
            }
            partition.physicalTransfers.forEach { transfer ->
                append("transfer:").append(transfer.id).append(':').append(transfer.fromCell)
                    .append('>').append(transfer.toCell).append(':').append(transfer.fromRegion)
                    .append('>').append(transfer.toRegion).append(':').append(bits(transfer.annualVolumeM3))
                    .append(':').append(bits(transfer.crossingX_M)).append(':').append(bits(transfer.crossingY_M))
                    .append(':').append(transfer.intermediateRegions).append('\n')
                transfer.crossings.forEach { crossing ->
                    append("crossing:").append(bits(crossing.crossingX_M)).append(':')
                        .append(bits(crossing.crossingY_M)).append(':').append(crossing.fromRegion)
                        .append('>').append(crossing.toRegion).append('\n')
                }
            }
            partition.lakeTransfers.forEach { transfer ->
                append("lake-transfer:").append(transfer.id).append(':').append(transfer.lakeId)
                    .append(':').append(transfer.fromRegion).append('>').append(transfer.toRegion)
                    .append(':').append(bits(transfer.annualVolumeM3)).append('\n')
            }
            partition.ledgers.forEach { ledger ->
                append("ledger:").append(ledger.region).append(':').append(bits(ledger.localPrecipitationM3))
                    .append(':').append(bits(ledger.boundaryInflowM3)).append(':').append(bits(ledger.lakeAccountingInM3))
                    .append(':').append(bits(ledger.localLossesM3)).append(':').append(bits(ledger.boundaryOutflowM3))
                    .append(':').append(bits(ledger.lakeAccountingOutM3)).append(':').append(bits(ledger.terminalDischargeM3))
                    .append(':').append(bits(ledger.residualM3)).append('\n')
            }
            partition.lakeRegionResidualsM3.toSortedMap(compareBy({ it.first }, { it.second.x }, { it.second.y }))
                .forEach { (key, residual) ->
                    append("lake-residual:").append(key.first).append(':').append(key.second)
                        .append(':').append(bits(residual)).append('\n')
                }
            partition.mandatoryRiverTransferIds.sorted().forEach { append("river:").append(it).append('\n') }
        })
    }

    @Test
    fun `empty and cross-region parent topology never leaks into the local contract`() {
        val graph = contractGraph().copy(routingReceivers = emptyList(), edges = emptyList(),
            floodedLakeByCell = emptyMap(), lakeOwnershipByCell = emptyMap(),
            lakeEquilibria = emptyList(), sources = emptyList(), losses = emptyList())
        val partition = ConservativeRegionPartitioner.partition(
            graph, emptyList(), 1_000.0, 1_000.0, 500.0
        )
        val emptyTopology = partition.contract(RegionId(0, 0), graph)

        assertTrue(emptyTopology.internalEffectiveDrainageTopology.isEmpty())
        assertTrue(emptyTopology.parentDrainageDestinations.isEmpty())
        assertTrue(emptyTopology.authoritativeLakeDestinationByParentCell.isEmpty())

        val crossGraph = graph.copy(routingReceivers = listOf(1, -1, -1, -1))
        val crossPartition = ConservativeRegionPartitioner.partition(
            crossGraph, emptyList(), 500.0, 1_000.0, 500.0
        )
        val region = RegionId(0, 0)
        val crossContract = crossPartition.contract(region, crossGraph)
        assertTrue(crossContract.internalEffectiveDrainageTopology.isEmpty())
        assertEquals(mapOf(0 to 1), crossContract.parentDrainageDestinations)
        assertEquals(listOf(0), crossContract.parentCellIds)
    }
}
