package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import java.lang.management.ManagementFactory

/** Runs the common-coordinate terrain/object comparison using the unchanged production generator. */
object TerrainPhase2FResearch {
    @JvmStatic fun main(args: Array<String>) {
        val opts = args.mapNotNull { it.removePrefix("--").takeIf { s -> s.contains('=') } }.associate { it.substringBefore('=') to it.substringAfter('=') }
        opts["report-from"]?.let { Phase2FReport.writeReportFrom(File(it).canonicalFile); Phase2FReport.qualifyDecision(File(it).canonicalFile); return }
        opts["diagnostics-from"]?.let { Phase2FRepresentativeDiagnostics.representativeDiagnostics(File(it).canonicalFile); return }
        val out = File(opts["out"] ?: "research/build/artifacts/qualification-phase-2f").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        val sourceSeeds = File(opts["seed-file"] ?: "research/build/artifacts/resolution-phase-2d/seeds.csv")
        val seeds = opts["seeds"]?.split(',')?.map(String::toLong) ?: sourceSeeds.readLines().drop(1).filter(String::isNotBlank).map { it.substringAfter(',').toLong() }
        val selected = opts["count"]?.toInt()?.let { seeds.take(it) } ?: seeds
        require(selected.isNotEmpty() && selected.distinct().size == selected.size)
        val detailModes = PHASE2F_DETAIL_MODES
        val collectors = Phase2FCollectors()
        // A fixed-spectrum R1 untimed JVM warm-up, excluded from reported observations.
        Phase2FGridOps.generateLayer(selected.first(), 175, TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)
        runSeedLoop(out, selected, detailModes, collectors)
        Phase2FReport.writeManifestAndReport(out, selected, seeds, detailModes, sourceSeeds, collectors)
        println("Wrote Phase 2F spatial export for ${selected.size} seeds to $out")
    }

    private fun runSeedLoop(out: File, selected: List<Long>, detailModes: List<TerrainDetailMode>, collectors: Phase2FCollectors) {
        var completedModes = 0
        for (seed in selected) for (detail in detailModes) {
            // Fresh anchor state per (seed, detail): shared only across this seed/mode's resolution pairs.
            val anchors = Phase2FAnchorState()
            val worlds = generateWorlds(seed, detail, collectors)
            for ((a, b) in PHASE2F_PAIRS) {
                val ctx = Phase2FPairContext(
                    seed = seed,
                    detail = detail,
                    a = a,
                    b = b,
                    layerA = worlds.getValue(a),
                    layerB = worlds.getValue(b),
                    out = out,
                    selected = selected,
                    collectors = collectors,
                    anchors = anchors
                )
                Phase2FComparison.processPair(ctx)
            }
            completedModes++
            File(out, "progress.txt").writeText("completedSeedDetailRuns=$completedModes/${selected.size*detailModes.size}\nlastSeed=$seed\nlastMode=${detail.name}\n")
        }
    }

    private fun generateWorlds(seed: Long, detail: TerrainDetailMode, collectors: Phase2FCollectors): Map<Int, Phase2FLayer> {
        val worlds = linkedMapOf<Int, Phase2FLayer>()
        for (n in PHASE2F_SIZES) {
            val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
            val allocatedBefore = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.let { if (!it.isThreadAllocatedMemoryEnabled) it.isThreadAllocatedMemoryEnabled = true; it.getThreadAllocatedBytes(Thread.currentThread().id) } ?: -1L
            val usedBefore = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
            val t = System.nanoTime()
            worlds[n] = Phase2FGridOps.generateLayer(seed, n, detail)
            val elapsed = System.nanoTime() - t
            val allocatedAfter = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(Thread.currentThread().id) ?: -1L
            collectors.timings += "$seed,${detail.name},$n,$elapsed,${allocatedAfter-allocatedBefore},${(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory())-usedBefore}"
        }
        return worlds
    }
}
