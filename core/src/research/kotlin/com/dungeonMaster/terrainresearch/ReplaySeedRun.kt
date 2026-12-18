package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.geography.ConservativeRegionPartitioner
import com.dungeonMaster.geography.EffectiveHydrologyGraphBuilder
import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.EffectiveHydrologyValidator
import com.dungeonMaster.geography.PhysicalCellInventory
import com.dungeonMaster.geography.RegionalPartitionResult
import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed

/** Immutable per-seed authoritative inputs shared by every transfer of that seed. */
internal class ReplaySeedContext(
    val seed: Long,
    val world: GeneratedWorld,
    val hydrologyConfig: HydrologyConfig,
    val graph: EffectiveHydrologyGraphV1,
    val partition: RegionalPartitionResult,
    val inventory: List<PhysicalCellInventory>
)

/** Builds the authoritative world, graph and partition for one seed, then replays its transfers. */
internal class ReplaySeedRun(
    private val seed: Long,
    private val transferIds: List<String>,
    private val provenance: ReplayProvenance,
    private val artifacts: ReplayArtifacts
) {
    fun run() {
        val contractStarted = System.nanoTime()
        val hydrologyConfig = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), hydrologyConfig)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, hydrologyConfig)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val effectiveGraphAudit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world)
        val spatialPathAudit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        artifacts.effectiveGraphValidationRows += listOf(
            seed, effectiveGraphAudit.valid, spatialPathAudit.valid, graph.nodes.size, graph.edges.size,
            graph.sources.size, graph.losses.size, effectiveGraphAudit.issues.joinToString("|"),
            spatialPathAudit.issues.joinToString("|")
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, hydrologyConfig)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
        artifacts.phasePerformanceRows.add(
            listOf(
                seed, "", "world_graph_partition_contract", "per_seed", (System.nanoTime() - contractStarted) / 1e6,
                0, 0, 0, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(), "COMPLETED"
            ).joinToString(",")
        )
        val context = ReplaySeedContext(seed, world, hydrologyConfig, graph, partition, inventory)
        val transferById = partition.physicalTransfers.associateBy { it.id }
        transferIds.forEach { transferId ->
            ReplayTransferRun(context, transferById[transferId], transferId, provenance, artifacts).run()
        }
    }
}
