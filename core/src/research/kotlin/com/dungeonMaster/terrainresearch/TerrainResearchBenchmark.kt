package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.ceil

/** Per-seed benchmark samples for the terrain baseline collector. Timing boundaries preserved from the original runner. */
internal object TerrainResearchBenchmark {
    private val STAGES = listOf(
        "noise",
        "priorityFlood",
        "d8FlowDirection",
        "flowAccumulation",
        "watersheds",
        "depressionsAndBasins",
        "lakeBalanceAndCascades",
        "riverNetwork",
        "hydrology_total",
        "biomes",
        "generation_total"
    )

    fun benchmark(seed: Long): List<String> {
        repeat(1) {
            val f = NoiseFields.generate(TerrainResearchCommon.SIZE, WorldSeed(seed))
            val h = HydrologyResolver.resolve(f, HydrologyConfig())
            BiomeResolver.resolve(f, h)
        }
        val samples = STAGES.associateWith { mutableListOf<Long>() }
        repeat(5) { collectSample(seed, samples) }
        return summarizeSamples(seed, samples)
    }

    private fun collectSample(seed: Long, samples: Map<String, MutableList<Long>>) {
        val allStart = System.nanoTime()
        val noiseStart = System.nanoTime()
        val fields = NoiseFields.generate(TerrainResearchCommon.SIZE, WorldSeed(seed))
        samples.getValue("noise") += System.nanoTime() - noiseStart
        val stagesMap = linkedMapOf<String, Long>()
        val hydroStart = System.nanoTime()
        val hydrology = HydrologyResolver.resolve(fields, HydrologyConfig(), stagesMap)
        samples.getValue("hydrology_total") += System.nanoTime() - hydroStart
        stagesMap.forEach { (stage, nanos) -> if (stage in samples) samples.getValue(stage) += nanos }
        val bioStart = System.nanoTime()
        BiomeResolver.resolve(fields, hydrology)
        samples.getValue("biomes") += System.nanoTime() - bioStart
        samples.getValue("generation_total") += System.nanoTime() - allStart
    }

    private fun summarizeSamples(seed: Long, samples: Map<String, MutableList<Long>>): List<String> {
        val runtime = java.lang.management.ManagementFactory.getRuntimeMXBean()
        val args = runtime.inputArguments.joinToString("|")
        val heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        return STAGES.map { stage -> stageRow(seed, stage, samples.getValue(stage).sorted(), runtime.vmVersion, args, heap) }
    }

    private fun stageRow(seed: Long, stage: String, v: List<Long>, vmVersion: String, args: String, heap: Long): String {
        val med = v[(v.size - 1) / 2]
        val p95 = v[ceil(v.size * .95).toInt() - 1]
        return listOf(
            TerrainResearchCommon.RESULT_SCHEMA,
            seed,
            stage,
            v.size,
            med,
            p95,
            v.first(),
            v.last(),
            vmVersion,
            TerrainResearchCommon.csv(args),
            Runtime.getRuntime().availableProcessors(),
            heap
        ).joinToString(",")
    }
}
