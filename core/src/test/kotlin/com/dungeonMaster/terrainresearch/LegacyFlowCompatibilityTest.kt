package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest
import java.util.PriorityQueue

/**
 * Legacy Flow compatibility between the historical monolithic propagation at
 * 51c863afd9d615b351a029a9a544373602c4ffbe and the extracted implementation.
 *
 * The oracle below is a line-faithful reimplementation of the historical algorithm: it keeps
 * `nodes.associateBy { it.id }` (last occurrence wins) for propagation while publishing
 * `nodes.distinctBy { it.id }` (first occurrence wins). It is an analytical oracle, not a mock of
 * the current code.
 */
class LegacyFlowCompatibilityTest {
    private val config = HydrologyConfig()
    private val seeds = listOf(24301L, 285101L, 229668L)

    private fun historicalLegacyVolumes(
        nodes: List<EffectiveHydrologyNode>,
        edges: List<EffectiveFlowEdge>,
        sources: List<HydrologicalSource>,
        losses: List<HydrologicalLoss>
    ): Map<String, Double> {
        val incomingEdges = edges.groupBy { it.to }
        val outgoingEdges = edges.groupBy { it.from }
        val nodeById = nodes.associateBy { it.id }
        val indegree = nodes.associate { it.id to incomingEdges[it.id].orEmpty().size }.toMutableMap()
        val ready = PriorityQueue<String>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val order = mutableListOf<String>()
        while (ready.isNotEmpty()) {
            val id = ready.remove()
            order += id
            outgoingEdges[id].orEmpty().forEach { edge ->
                indegree[edge.to] = indegree.getValue(edge.to) - 1
                if (indegree.getValue(edge.to) == 0) ready.add(edge.to)
            }
        }
        require(order.size == nodes.distinctBy { it.id }.size) { "Effective hydrology cascade contains a cycle" }
        val inFlow = nodes.associate { it.id to 0.0 }.toMutableMap()
        val sourceByNode = sources.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val lossesByNode = losses.groupBy { it.nodeId }.mapValues { (_, values) -> values.sumOf { it.annualVolumeM3 } }
        val volumes = mutableMapOf<String, Double>()
        for (id in order) {
            val kind = nodeById.getValue(id).kind
            val available = inFlow.getValue(id) + (sourceByNode[id] ?: 0.0)
            val routed = if (kind == "LAKE") (available - (lossesByNode[id] ?: 0.0)).coerceAtLeast(0.0)
            else available - (lossesByNode[id] ?: 0.0)
            val out = if (kind == "ENDORHEIC_LAKE" || kind.endsWith("OUTLET") || kind == "UNSUPPORTED_TERMINAL") 0.0
            else routed
            outgoingEdges[id].orEmpty().forEach { edge ->
                val volume = if (edge.type == "LAKE_OVERFLOW" && kind == "LAKE") out
                else if (edge.type == "LAKE_OVERFLOW") 0.0 else out
                volumes[edge.id] = volume
                inFlow[edge.to] = inFlow.getValue(edge.to) + volume
            }
        }
        require(volumes.size == edges.size) { "Effective graph has unresolved edge volumes" }
        return volumes
    }

    private fun bits(value: Double) = java.lang.Double.doubleToRawLongBits(value)

    private fun digest(payload: String): String =
        MessageDigest.getInstance("SHA-256").digest(payload.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun graphFingerprint(graph: EffectiveHydrologyGraphV1): String = digest(buildString {
        graph.nodes.forEach { append("node:").append(it.id).append(':').append(it.kind).append(':')
            .append(bits(it.storageChangeM3PerYear)).append('\n') }
        graph.edges.forEach {
            append("edge:").append(it.id).append(':').append(it.from).append('>').append(it.to).append(':')
                .append(bits(it.annualVolumeM3)).append(':').append(it.type).append(':')
                .append(it.parentCell).append(':').append(it.provenance).append('\n')
        }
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
        graph.floodedLakeByCell.toSortedMap().forEach { (cell, lake) ->
            append("flooded:").append(cell).append(':').append(lake).append('\n')
        }
        graph.lakeOwnershipByCell.toSortedMap().forEach { (cell, lake) ->
            append("owner:").append(cell).append(':').append(lake).append('\n')
        }
    })

    @Test
    fun `legacy flow matches historical last occurrence semantics across the differential corpus`() {
        var lossEdges = 0
        var boundaryTerminals = 0
        var oceanTerminals = 0
        var lakeOverflowEdges = 0
        var duplicateIds = 0
        seeds.forEach { seed ->
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
            val topology = LegacyEffectiveHydrologyTopologyPreparation.prepare(world)
            val graph = EffectiveHydrologyGraphBuilder.fromLegacy(world)
            val historical = historicalLegacyVolumes(topology.nodes, topology.edges, topology.sources, topology.losses)

            assertEquals(topology.edges.size, historical.size, "seed $seed")
            graph.edges.forEach { edge ->
                assertEquals(bits(historical.getValue(edge.id)), bits(edge.annualVolumeM3), "seed $seed edge ${edge.id}")
            }
            assertEquals(topology.nodes.distinctBy { it.id }, graph.nodes, "seed $seed published identities")
            assertEquals(topology.sources, graph.sources, "seed $seed sources")
            assertEquals(topology.losses, graph.losses, "seed $seed losses")
            assertEquals(topology.terminals, graph.terminals, "seed $seed terminals")
            assertEquals(topology.lakeEquilibria, graph.lakeEquilibria, "seed $seed lake equilibria")

            lossEdges += graph.losses.size
            boundaryTerminals += graph.terminals.count { it.startsWith("boundary:") }
            oceanTerminals += graph.terminals.count { it.startsWith("ocean:") }
            lakeOverflowEdges += graph.edges.count { it.type == "LAKE_OVERFLOW" }
            duplicateIds += topology.nodes.groupBy { it.id }.count { it.value.size > 1 }

            assertTrue(graph.edges.all { it.annualVolumeM3.isFinite() }, "seed $seed propagated volumes finite")
            println("LEGACY_FLOW seed=$seed nodes=${graph.nodes.size} edges=${graph.edges.size} " +
                "terminals=${graph.terminals.size} fingerprint=${graphFingerprint(graph)}")
        }
        assertTrue(lossEdges > 0, "corpus must exercise ordinary terrestrial losses")
        assertTrue(boundaryTerminals > 0, "corpus must exercise boundary discharge")
        assertTrue(oceanTerminals > 0, "corpus must exercise ocean terminals")
        assertTrue(lakeOverflowEdges > 0, "corpus must exercise lake overflow")
        assertTrue(duplicateIds > 0, "corpus must exercise repeated outlet identities")
    }

    @Test
    fun `duplicate identity uniformity is what makes first and last occurrence semantics equivalent`() {
        val uniform = listOf(
            EffectiveHydrologyNode("ocean:1", "OCEAN_OUTLET"),
            EffectiveHydrologyNode("ocean:1", "OCEAN_OUTLET")
        )
        assertEquals(uniform.first(), uniform.last())

        // Negative control: the oracle is sensitive to a semantically distinct duplicate, which the
        // legacy construction sites never produce (proved by the corpus test above).
        val divergent = listOf(
            EffectiveHydrologyNode("lake", "LAKE"),
            EffectiveHydrologyNode("lake", "OCEAN_OUTLET"),
            EffectiveHydrologyNode("outlet:1", "OCEAN_OUTLET")
        )
        val edges = listOf(EffectiveFlowEdge("overflow", "lake", "outlet:1", 0.0, "LAKE_OVERFLOW",
            provenance = "analytical fixture"))
        val sources = listOf(HydrologicalSource("lake-source", "lake", 10.0, "LAKE_PRECIPITATION"))
        val lastWins = historicalLegacyVolumes(divergent, edges, sources, emptyList())
        val firstWins = historicalLegacyVolumes(divergent.reversed(), edges, sources, emptyList())
        assertEquals(0.0, lastWins.getValue("overflow"))
        assertEquals(10.0, firstWins.getValue("overflow"))
        assertNotEquals(lastWins, firstWins)
    }
}
