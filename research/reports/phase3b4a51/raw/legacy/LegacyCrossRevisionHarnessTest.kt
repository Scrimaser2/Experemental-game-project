package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.EffectiveHydrologyGraphBuilder
import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.EffectiveHydrologyValidator
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest

/**
 * Observation-only cross-revision harness (Phase 3B.4a.5.1, section 21).
 *
 * This exact source is copied into isolated worktrees at the historical revision
 * 51c863afd9d615b351a029a9a544373602c4ffbe and into the candidate worktree; it only
 * observes and prints published state. It must not modify any production algorithm.
 */
class LegacyCrossRevisionHarnessTest {
    private fun bits(value: Double): Long = java.lang.Double.doubleToRawLongBits(value)
    private fun floatBits(value: Float): Int = java.lang.Float.floatToRawIntBits(value)
    private fun digest(payload: String): String =
        MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
            .joinToString("") { "%02x".format(it) }

    @Test
    fun `emit legacy flow observations for the three pinned seeds`() {
        val config = HydrologyConfig()
        val out = StringBuilder()
        listOf(24301L, 285101L, 229668L).forEach { seed ->
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
            val graph: EffectiveHydrologyGraphV1 = EffectiveHydrologyGraphBuilder.fromLegacy(world)
            val audit = EffectiveHydrologyValidator.validate(graph)
            val spatial = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
            val sectionStart = out.length
            out.append("SEED=").append(seed).append('\n')
            // World identity digest: distinguishes world-generation divergence from graph divergence.
            out.append("WORLD=").append(digest(buildString {
                append(world.size).append(':')
                world.hydrology.downstream.forEach { append(it).append(',') }
                append(':')
                world.hydrology.filledHeight.forEach { append(floatBits(it)).append(',') }
                append(':').append(world.hydrology.lakes.size)
            })).append('\n')
            graph.nodes.forEach {
                out.append("NODE ").append(it.id).append(' ').append(it.kind).append(' ')
                    .append(bits(it.storageChangeM3PerYear)).append('\n')
            }
            graph.edges.forEach { e ->
                out.append("EDGE ").append(e.id).append(' ').append(e.from).append('>').append(e.to)
                    .append(' ').append(bits(e.annualVolumeM3)).append(' ').append(e.type)
                    .append(' ').append(e.parentCell).append(' ').append(e.provenance)
                    .append(" path=").append(e.parentRasterPath.joinToString(","))
                    .append(" entry=").append(e.entryCoordinate)
                    .append(" exit=").append(e.exitCoordinate)
                    .append(" semantics=").append(e.lakeSemantics)
                    .append(" catchment=").append(e.parentCatchmentId)
                    .append(" spatial=").append(e.spatialStatus).append('\n')
            }
            graph.sources.forEach {
                out.append("SOURCE ").append(it.id).append(' ').append(it.nodeId).append(' ')
                    .append(bits(it.annualVolumeM3)).append(' ').append(it.type).append(' ')
                    .append(it.physicalCellId).append('\n')
            }
            graph.losses.forEach {
                out.append("LOSS ").append(it.id).append(' ').append(it.nodeId).append(' ')
                    .append(bits(it.annualVolumeM3)).append(' ').append(it.type).append('\n')
            }
            graph.terminals.sorted().forEach { out.append("TERMINAL ").append(it).append('\n') }
            graph.lakeEquilibria.forEach {
                out.append("EQUILIBRIUM ").append(it.lakeNodeId).append(' ')
                    .append(bits(it.surfaceElevationM)).append(' ').append(bits(it.spillwayElevationM))
                    .append(' ').append(bits(it.overflowM3PerYear)).append(' ').append(it.spills).append('\n')
            }
            graph.floodedLakeByCell.toSortedMap().forEach { (cell, lake) ->
                out.append("FLOODED ").append(cell).append(' ').append(lake).append('\n')
            }
            graph.lakeOwnershipByCell.toSortedMap().forEach { (cell, lake) ->
                out.append("LAKEOWNER ").append(cell).append(' ').append(lake).append('\n')
            }
            out.append("RECEIVERS ").append(graph.routingReceivers.size).append(' ')
                .append(graph.routingReceivers.joinToString(",")).append('\n')
            out.append("CONDITIONED ").append(graph.conditionedElevationByCell.size).append(' ')
                .append(graph.conditionedElevationByCell.joinToString(",") { bits(it).toString() }).append('\n')
            graph.spillwayByLakeNode.toSortedMap().forEach { (lake, transition) ->
                out.append("SPILLWAY ").append(lake).append(' ').append(transition.first)
                    .append('>').append(transition.second).append('\n')
            }
            out.append("AUDIT valid=").append(audit.valid).append(" issues=").append(audit.issues).append('\n')
            audit.balances.forEach {
                out.append("BALANCE ").append(it.nodeId).append(' ').append(bits(it.incomingM3)).append(' ')
                    .append(bits(it.sourcesM3)).append(' ').append(bits(it.outgoingM3)).append(' ')
                    .append(bits(it.lossesM3)).append(' ').append(bits(it.storageChangeM3)).append(' ')
                    .append(bits(it.residualM3)).append('\n')
            }
            out.append("SPATIAL valid=").append(spatial.valid).append(" issues=").append(spatial.issues)
                .append(" unsupported=").append(spatial.unsupportedEdgeIds)
                .append(" uphillOriginal=").append(spatial.uphillOriginalTransitions)
                .append(" uphillConditioned=").append(spatial.uphillConditionedTransitions)
                .append(" maxOriginal=").append(bits(spatial.maximumPositiveOriginalDelta))
                .append(" maxConditioned=").append(bits(spatial.maximumPositiveConditionedDelta))
                .append(" violations=").append(spatial.conditionedToleranceViolations).append('\n')
            // Coverage summary for this seed.
            val nodeKinds = graph.nodes.groupingBy { it.kind }.eachCount().toSortedMap()
            val edgeTypes = graph.edges.groupingBy { it.type }.eachCount().toSortedMap()
            out.append("SUMMARY nodes=").append(graph.nodes.size)
                .append(" edges=").append(graph.edges.size)
                .append(" sources=").append(graph.sources.size)
                .append(" losses=").append(graph.losses.size)
                .append(" terminals=").append(graph.terminals.size)
                .append(" nodeKinds=").append(nodeKinds)
                .append(" edgeTypes=").append(edgeTypes)
                .append(" distinctNodeIds=").append(graph.nodes.map { it.id }.distinct().size)
                .append('\n')
            out.append("GRAPH-DIGEST ").append(digest(out.substring(sectionStart))).append('\n')
        }
        File("legacy-cross-revision-output.txt").writeText(out.toString())
    }
}
