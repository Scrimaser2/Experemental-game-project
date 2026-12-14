package com.dungeonMaster.headless

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.ConservativeRegionPartitioner
import com.dungeonMaster.geography.EffectiveHydrologyGraphBuilder
import com.dungeonMaster.geography.RegionalTerrainGenerator
import java.security.MessageDigest

/**
 * ARCH-024: executes real production world generation, hydrology, effective graph construction,
 * regional partition/contract generation and regional terrain generation in a separate JVM whose
 * runtime classpath contains no graphics framework.
 *
 * This launcher is verification-only; production entrypoints remain the core domain objects.
 */
object HeadlessRuntimeQualification {
    @JvmStatic
    fun main(args: Array<String>) {
        requireGraphicsFreeClasspath()
        val seed = args.firstOrNull()?.toLongOrNull() ?: 24301L
        val size = args.getOrNull(1)?.toIntOrNull() ?: 175
        val config = HydrologyConfig()

        val world = WorldModelGenerator(size).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
        val bounds = partition.ownership.bounds.first()
        val contract = partition.contract(
            bounds.id, graph,
            originalParentElevationM = world.hydrology.filledHeight.map { it.toDouble() }.toDoubleArray(),
            conditionedParentElevationM = graph.conditionedElevationByCell.toDoubleArray(),
            physicalInventory = inventory
        )
        val region = RegionalTerrainGenerator.generate(world, bounds, 16_000.0, 250, graph, partition, inventory)

        val payload = buildString {
            append("seed=").append(seed).append('|')
            append("lakes=").append(resolved.lakes.size).append('|')
            append("lake-owners=").append(resolved.lakeOwnerByCell.size).append('|')
            append("nodes=").append(graph.nodes.size).append('|')
            append("edges=").append(graph.edges.size).append('|')
            append("terminals=").append(graph.terminals.size).append('|')
            append("regions=").append(partition.ownership.bounds.size).append('|')
            append("partition=").append(partition.canonicalHash).append('|')
            append("contract=").append(contract.authoritativeGraphIdentity).append('|')
            append("region=").append(region.region).append(':').append(region.status).append('|')
            append("region-cells=").append(region.parentElevationM.size)
        }
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
            .joinToString("") { "%02x".format(it) }
        println("HEADLESS_JAVA=${System.getProperty("java.version")} vendor=${System.getProperty("java.vendor")}")
        println("HEADLESS_CLASSPATH=${System.getProperty("java.class.path")}")
        println("HEADLESS_RESULT=$payload")
        println("HEADLESS_FINGERPRINT=$fingerprint")
    }

    private fun requireGraphicsFreeClasspath() {
        val entries = System.getProperty("java.class.path").split(java.io.File.pathSeparator)
        // Exact artifact recognition: jdkgdxds is a primitive-collections library, not LibGDX.
        val forbiddenArtifactPrefixes = listOf("gdx-", "lwjgl", "android.jar")
        val offenders = entries.filter { entry ->
            val name = entry.substringAfterLast('/').lowercase()
            forbiddenArtifactPrefixes.any { name.startsWith(it) } || name.contains("libgdx") ||
                entry.contains("/rendering/build/") || entry.contains("/lwjgl3/build/") ||
                entry.contains("/research/build/") || entry.contains("/android/build/")
        }
        require(offenders.isEmpty()) { "ARCH-024 graphics or research infrastructure present on headless runtime classpath: $offenders" }
    }
}
