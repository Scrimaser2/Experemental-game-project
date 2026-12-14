package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Replays the established regional corpus in both immutable-contract execution modes. */
class RegionalLakeDifferentialCharacterizationTest {
    @Test
    fun `RG01 through RG07 preserve status fields and canonical identities across both modes`() {
        val configs = HydrologyConfig()
        val regionalConfig = RegionalTerrainConfig()
        val contexts = listOf(24301L, 285101L, 229668L).associateWith { seed ->
            prepare(seed, configs)
        }
        val cases = listOf(
            Case("RG01-PIN", 24301L, listOf(RegionId(0, 0))),
            Case("RG01", 24301L, listOf(RegionId(10, 19))),
            Case("RG02", 285101L, listOf(RegionId(11, 16))),
            Case("RG03", 285101L, listOf(RegionId(12, 16))),
            Case("RG04", 24301L, listOf(RegionId(9, 14))),
            Case("RG05", 229668L, listOf(RegionId(13, 18))),
            Case("RG06", 24301L, listOf(RegionId(21, 0))),
            Case("RG07", 285101L, listOf(RegionId(11, 16), RegionId(12, 16)))
        )
        val hashesByCaseAndMode = linkedMapOf<Pair<String, String>, Map<RegionId, Observation>>()

        cases.forEach { case ->
            listOf("uncached", "shared-contracts").forEach { mode ->
                val context = contexts.getValue(case.seed)
                val observations = case.regions.associateWith { region ->
                    val bounds = context.partition.ownership.bounds.single { it.id == region }
                    val precomputed = mode == "shared-contracts"
                    val result = RegionalTerrainGenerator.generate(
                        context.world, bounds, 16_000.0, 250, context.graph, context.partition,
                        context.inventory, regionalConfig,
                        precomputedSpatialContracts = if (precomputed) context.spatialContracts else null,
                        precomputedGraphIdentity = if (precomputed) context.graphIdentity else null
                    )
                    val fingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(
                        result, case.seed, configs, regionalConfig
                    )
                    fingerprint.components.toSortedMap().forEach { (component, hash) ->
                        println("RG_DIFF|schema=regional-physical-state-v2|id=${case.id}|seed=${case.seed}|" +
                            "region=$region|mode=$mode|status=${result.status}|component=$component|sha256=$hash")
                    }
                    println("RG_IDENTITY|schema=regional-physical-state-v2|id=${case.id}|seed=${case.seed}|" +
                        "region=$region|mode=$mode|graph=${result.graphIdentity}|lakeIds=${result.refinedLakeFootprints.keys.sorted()}|" +
                        "ports=${result.physicalBoundaryPorts.map { it.crossingId }.sorted()}|" +
                        "lakeEdges=${result.regionalLakeGraph?.edges.orEmpty().filter { it.kind != RegionalLakeEdgeKind.LAND_DRAINAGE }
                            .map { it.id }.sorted()}|status=${result.status}")
                    println("RG_AGGREGATE|schema=regional-physical-state-v2|id=${case.id}|seed=${case.seed}|" +
                        "region=$region|mode=$mode|status=${result.status}|sha256=${fingerprint.sha256}")
                    Observation(result.status, fingerprint.sha256, fingerprint.components,
                        result.physicalBoundaryPorts.map { it.crossingId }.sorted())
                }
                hashesByCaseAndMode[case.id to mode] = observations
            }
            assertEquals(hashesByCaseAndMode.getValue(case.id to "uncached"),
                hashesByCaseAndMode.getValue(case.id to "shared-contracts"), "${case.id} cache-mode equality")
        }

        assertEquals("UNSATISFIED_CONSTRAINTS", hashesByCaseAndMode.getValue("RG05" to "uncached")
            .getValue(RegionId(13, 18)).status)
        assertEquals("f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec",
            hashesByCaseAndMode.getValue("RG05" to "uncached").getValue(RegionId(13, 18)).fingerprint,
            "RG05 retains its established aggregate regional-physical-state-v2 digest")
        val rg07Context = contexts.getValue(285101L)
        val transfer = rg07Context.partition.physicalTransfers.single { it.id == "raster:22495:22321" }
        val canonicalCrossings = SpatialTransferProjector.project(listOf(transfer)).values
            .flatMap { it.ports }.map { it.crossingId }.distinct().sorted()
        assertEquals(listOf("raster:22495:22321#crossing:0", "raster:22495:22321#crossing:1"), canonicalCrossings)
        val rg07Ports = listOf(RegionId(11, 16), RegionId(12, 16)).flatMap { region ->
            hashesByCaseAndMode.getValue("RG07" to "shared-contracts").getValue(region)
                .ports
        }.toSet()
        assertTrue(rg07Ports.containsAll(canonicalCrossings), "RG07 generated ports must retain both canonical crossings")
        println("RG07_CANONICAL|seed=285101|regions=11,16;12,16|transfer=${transfer.id}|crossings=${canonicalCrossings.joinToString(",")}")
    }

    private fun prepare(seed: Long, config: HydrologyConfig): Context {
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
        val spatialContracts = SpatialTransferProjector.project(partition)
        val graphIdentity = RegionalTerrainGenerator.graphIdentity(graph)
        return Context(world, graph, inventory, partition, spatialContracts, graphIdentity)
    }

    private data class Case(val id: String, val seed: Long, val regions: List<RegionId>)
    private data class Observation(
        val status: String,
        val fingerprint: String,
        val components: Map<String, String>,
        val ports: List<String>
    )
    private data class Context(
        val world: com.dungeonMaster.generation.GeneratedWorld,
        val graph: EffectiveHydrologyGraphV1,
        val inventory: List<PhysicalCellInventory>,
        val partition: RegionalPartitionResult,
        val spatialContracts: Map<RegionId, RegionalSpatialFlowContract>,
        val graphIdentity: String
    )
}
