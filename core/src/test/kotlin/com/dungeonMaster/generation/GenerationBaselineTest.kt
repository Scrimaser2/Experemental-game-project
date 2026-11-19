package com.dungeonMaster.generation

import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.system.measureNanoTime

class GenerationBaselineTest {
    @Test
    fun `measure model and visual geometry stages at production resolution`() {
        val seed = WorldSeed(24301L)
        val samplesCount = 11
        fun samples(action: () -> Unit): List<Double> {
            repeat(5) { action() } // warm up JIT and caches
            return List(samplesCount) { measureNanoTime(action) / 1_000_000.0 }.sorted()
        }
        fun fmt(value: Double) = String.format(Locale.ROOT, "%.3f", value)
        fun summary(values: List<Double>) = "median=${fmt(values[values.size / 2])},min=${fmt(values.first())},max=${fmt(values.last())}"

        val noise = NoiseFields.generate(175, seed)
        val hydrology = HydrologyResolver.resolve(noise)
        repeat(5) { HydrologyResolver.resolve(noise) }
        val phaseSamples = List(samplesCount) {
            val timings = mutableMapOf<String, Long>()
            measureNanoTime { HydrologyResolver.resolve(noise, timingsNanos = timings) }
            timings
        }
        val hydroSamples = phaseSamples.map { timings -> timings.values.sum() / 1_000_000.0 }.sorted()
        val uninstrumentedHydrologySamples = samples { HydrologyResolver.resolve(noise) }
        val phaseKeys = phaseSamples.first().keys
        val phaseSummary = phaseKeys.joinToString(";") { key ->
            val values = phaseSamples.map { it.getValue(key) / 1_000_000.0 }.sorted()
            "$key:${summary(values)}"
        }
        val biomeSamples = samples { BiomeResolver.resolve(noise, hydrology) }
        val lakeMaskSamples = samples { LakeSurfaceMask.rasterize(noise, hydrology, 4) }
        val riverGeometrySamples = samples {
            hydrology.riverPaths.forEach { RiverGeometryResolver.smooth(it, hydrology) }
        }
        val modelSamples = samples { WorldModelGenerator(175).generate(seed) }
        val compositeStageSamples = samples {
            val fields = NoiseFields.generate(175, seed)
            val resolved = HydrologyResolver.resolve(fields)
            BiomeResolver.resolve(fields, resolved)
        }
        println("BENCH_SEED=${seed.value} GRID=175x175 WARMUP=5 SAMPLES=$samplesCount")
        println("BENCH_NOISE_MS=${summary(samples { NoiseFields.generate(175, seed) })}")
        println("BENCH_HYDROLOGY_MS=${summary(hydroSamples)}")
        println("BENCH_HYDROLOGY_UNINSTRUMENTED_MS=${summary(uninstrumentedHydrologySamples)}")
        println("BENCH_HYDROLOGY_PHASES_MS=$phaseSummary")
        println("BENCH_BIOMES_MS=${summary(biomeSamples)}")
        println("BENCH_LAKE_MASK_4X_MS=${summary(lakeMaskSamples)}")
        println("BENCH_RIVER_GEOMETRY_MS=${summary(riverGeometrySamples)}")
        println("BENCH_MODEL_TOTAL_MS=${summary(modelSamples)}")
        println("BENCH_COMPOSITE_STAGES_MS=${summary(compositeStageSamples)}")
        check(hydrology.downstream.size == 175 * 175)
    }
}
