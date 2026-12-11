package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.ConservativeRegionPartitioner
import com.dungeonMaster.geography.EffectiveHydrologyGraphBuilder
import com.dungeonMaster.geography.EffectiveHydrologyValidator
import com.dungeonMaster.geography.RegionId
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Compact source-derived observations for the global-to-regional hydrology publication boundaries. */
class HydrologyStateDifferentialCharacterizationTest {
    private val baseline = mapOf(
        24301L to listOf(
            "0c9a8b20dec418cf1023cfa4c1615810eb4adbe33de9c1b3999090b571d20810",
            "f97660e87ebaf8839156dc050564186795f1242253d224ea2dc79000923183b2",
            "367d64d92186e0596c13e8c688e80316c8e60add6d0411df27d04f36c7f423e5",
            "11979ac0241eb28baf3d58ef8ea7b6b392229be03da84e53f998ff962ccc8448",
            "d8cf9bebfd5b7de2fe71120020d96cf13774b812b3b78d499741f4d513674828",
            "6c1205dc86a8fe8ae7232a23e401bf37ea219cae035f6463001196aa1121be31"
        ),
        285101L to listOf(
            "64c8c07348ce4d704b9de191f9664bbf78ddccf2285030de97ba428dadfdfb39",
            "bbe3cb3bd2fb89f7685b03098c74166b0d7d18bb635645cc6a6d207e03feb8bd",
            "98ed0b7150d3bd9726e476372bb082e1b4383385d276e190b3f7ec8e4119441b",
            "c5c6099d1d5714836a658fb891e05a685740f8c31f427e6c4976fbd7bcb67bdf",
            "b840dd135f081565e126278d0924472251a91b8dee91f631abec6e914f7a0f25",
            "f986a1036c9c526fd3d6166f5ff461097b0cfaa0cce016370a101fe98bd219d9"
        ),
        229668L to listOf(
            "f4a9e86f51b4044a610b1007dead7d4524621c8ca6ff20a8d52e9b49e22cf347",
            "1e8c5cc0a57a3850a3d6f8213dc3d93a85c3357b403189709244e5168d0d1be6",
            "a216f8ba051eb4d019014ebaa95cd9acb40f9b52652b918c0590a0bf45355083",
            "42e7c09bcdb2fe43d4996134474f35862ebc4c2e0ae45a4010bdfd45ab30881f",
            "a2f04df991efe6e50689a83fe2749a78a881533ec1487510cd6df19647b423a0",
            "e78206664f1b9381cc14250294eb904ece3419c3dd20825ecf5bc90eda2477be"
        )
    )

    @Test
    fun `baseline component fingerprints cover the established world seeds`() {
        val config = HydrologyConfig()
        val contractRegions = mapOf(
            24301L to RegionId(10, 19),
            285101L to RegionId(11, 16),
            229668L to RegionId(13, 18)
        )
        for (seed in contractRegions.keys) {
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
            val conservative = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
            val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, conservative)
            val graphAudit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world)
            val spatialAudit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
            assertTrue(graphAudit.valid, graphAudit.issues.take(8).joinToString())
            val inventory = ConservativeRegionPartitioner.physicalInventory(world, conservative, config)
            val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
            val contract = partition.contract(contractRegions.getValue(seed), graph, physicalInventory = inventory)
            val observations = linkedMapOf(
                "global-hydrology-state-v1" to globalFingerprint(conservative),
                "effective-hydrology-state-v1" to graphFingerprint(graph),
                "global-validation-state-v1" to hash(graphAudit.toString() + "\n" + spatialAudit.toString()),
                "physical-inventory-state-v1" to sequenceFingerprint(inventory.asSequence().map { it.toString() }),
                "regional-partition-state-v1" to partitionFingerprint(partition),
                "regional-contract-state-v1" to hash(contract.toString())
            )
            observations.values.forEachIndexed { index, fingerprint ->
                assertEquals(baseline.getValue(seed)[index], fingerprint,
                    "${observations.keys.elementAt(index)} baseline seed=$seed")
            }
            observations.forEach { (schema, fingerprint) ->
                println("HYDROLOGY_STATE|schema=$schema|seed=$seed|region=${contractRegions.getValue(seed)}|sha256=$fingerprint")
            }
        }
    }

    private fun globalFingerprint(result: com.dungeonMaster.generation.ConservativeHydrologyResultV1): String {
        val digest = MessageDigest.getInstance("SHA-256")
        result.lakes.toSortedMap().forEach { (id, lake) -> add(digest, "lake:$id:$lake") }
        result.lakeOwnerByCell.toSortedMap().forEach { (cell, lake) -> add(digest, "owner:$cell:$lake") }
        result.lakeInputs.toSortedMap().forEach { (id, input) -> add(digest, "input:$id:$input") }
        result.cascadeNodes.forEach { add(digest, "cascade:$it") }
        add(digest, "terminal:${java.lang.Double.toHexString(result.terminalDischargeM3PerYear)}")
        result.routingReceivers.forEach { add(digest, "receiver:$it") }
        result.conditionedSurface.forEach { add(digest, "surface:${it.toRawBits()}") }
        return digest.digest().hex()
    }

    private fun graphFingerprint(graph: com.dungeonMaster.geography.EffectiveHydrologyGraphV1): String {
        val digest = MessageDigest.getInstance("SHA-256")
        graph.nodes.forEach { add(digest, "node:$it") }
        graph.edges.forEach { add(digest, "edge:$it") }
        graph.sources.forEach { add(digest, "source:$it") }
        graph.losses.forEach { add(digest, "loss:$it") }
        graph.terminals.sorted().forEach { add(digest, "terminal:$it") }
        graph.lakeEquilibria.forEach { add(digest, "equilibrium:$it") }
        graph.routingReceivers.forEach { add(digest, "receiver:$it") }
        graph.floodedLakeByCell.toSortedMap().forEach { (cell, lake) -> add(digest, "flooded:$cell:$lake") }
        graph.conditionedElevationByCell.forEach { add(digest, "conditioned:${it.toRawBits()}") }
        graph.spillwayByLakeNode.toSortedMap().forEach { (lake, transition) -> add(digest, "spillway:$lake:$transition") }
        graph.lakeOwnershipByCell.toSortedMap().forEach { (cell, lake) -> add(digest, "ownership:$cell:$lake") }
        return digest.digest().hex()
    }

    private fun partitionFingerprint(result: com.dungeonMaster.geography.RegionalPartitionResult): String {
        val digest = MessageDigest.getInstance("SHA-256")
        add(digest, "seed:${result.seed}:hash:${result.canonicalHash}")
        result.ownership.byCell.forEachIndexed { cell, owner -> add(digest, "owner:$cell:$owner") }
        result.ownership.bounds.forEach { add(digest, "bounds:$it") }
        result.physicalTransfers.forEach { add(digest, "physical:$it") }
        result.lakeTransfers.forEach { add(digest, "lake-accounting:$it") }
        result.ledgers.forEach { add(digest, "ledger:$it") }
        result.lakeRegionResidualsM3.toSortedMap(compareBy<Pair<String, RegionId>>({ it.first }, { it.second }))
            .forEach { (key, value) -> add(digest, "lake-residual:$key:${java.lang.Double.toHexString(value)}") }
        result.mandatoryRiverTransferIds.sorted().forEach { add(digest, "mandatory-river:$it") }
        return digest.digest().hex()
    }

    private fun sequenceFingerprint(values: Sequence<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        values.forEach { add(digest, it) }
        return digest.digest().hex()
    }

    private fun hash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        add(digest, value)
        return digest.digest().hex()
    }

    private fun add(digest: MessageDigest, value: String) {
        digest.update(value.toByteArray(Charsets.UTF_8))
        digest.update(0.toByte())
    }

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
}
