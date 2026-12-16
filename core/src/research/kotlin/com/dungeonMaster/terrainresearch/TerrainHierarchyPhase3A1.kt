package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.io.File

/** Executes parent-graph validation and complete ownership/interface partition checks. */
object TerrainHierarchyPhase3A1 {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1")
        out.mkdirs()
        val seeds = listOf(24301L, 871107L, 285101L, 31693L, 229668L)
        val outputs = Phase3A1Outputs()
        for (seed in seeds) {
            System.err.println("[phase3a1] generating seed=$seed")
            val generationStart = System.nanoTime()
            val world = WorldModelGenerator(175).generate(WorldSeed(seed))
            System.err.println("[phase3a1] generated seed=$seed in ${(System.nanoTime() - generationStart) / 1e9}s")
            val graph = GlobalHydrologyGraphAdapter.from(world)
            val validation = RegionGraphPartitioner.validateGraph(graph)
            val d8 = graph.edges.filter { it.id.startsWith("d8:") }
            appendLakeAudit(outputs.lakeAudit, world, seed)
            appendReconciliation(outputs.reconciliation, world, seed)
            val budget = globalBudget(world, graph, d8)
            appendGlobalRow(outputs.global, seed, graph, validation, d8)
            validation.issues.forEach { outputs.failures.append("$seed,${it.code},1,${it.subject}:${it.detail.replace(',', ';')},FAIL\n") }
            for (regionSize in listOf(16_000.0, 32_000.0)) appendRegionSize(outputs, seed, world, graph, regionSize, budget)
        }
        writeOutputs(out, outputs)
    }
}
