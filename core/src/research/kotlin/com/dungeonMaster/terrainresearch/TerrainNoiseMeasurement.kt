package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/** Opaque research-artifact rows emitted while a noise case is measured; owned per run. */
internal class NoiseArtifactAccumulator {
    val depressionRows = mutableListOf<String>()
    val basinRows = mutableListOf<String>()
    val lakeRows = mutableListOf<String>()
    val riverNetworkRows = mutableListOf<String>()
    val validationRows = mutableListOf<String>()
}

internal data class NoiseRun(
    val rows: List<NoiseRow>,
    val failures: List<String>,
    val artifacts: NoiseArtifactAccumulator
)

internal object TerrainNoiseMeasurement {
    fun run(options: TerrainNoiseOptions, coefficients: Map<TerrainNoiseConfig, Float>): NoiseRun {
        val rows = mutableListOf<NoiseRow>()
        val failures = mutableListOf<String>()
        val artifacts = NoiseArtifactAccumulator()
        for (seed in options.seeds) for (variant in options.variants) try {
            rows += measureCase(options, seed, variant, coefficients, artifacts)
        } catch (e: Throwable) {
            failures += "$NOISE_SCHEMA,$seed,$variant,${NoiseIo.csv(e.javaClass.simpleName + ": " + e.message)}"
        }
        return NoiseRun(rows, failures, artifacts)
    }

    private fun measureCase(
        options: TerrainNoiseOptions,
        seed: Long,
        variant: TerrainNoiseConfig,
        coefficients: Map<TerrainNoiseConfig, Float>,
        artifacts: NoiseArtifactAccumulator
    ): NoiseRow {
        val coefficient = coefficients[variant]?.toDouble() ?: 1.0
        val fields = NoiseFields.generate(NOISE_SIZE, WorldSeed(seed), variant, options.mode, coefficient.toFloat())
        val h = HydrologyResolver.resolve(fields)
        val evidence = appendHydrologyArtifacts(artifacts, seed, variant, fields, h)
        val cycleCount = evidence.cycleCount
        val uniqueLength = evidence.uniqueLength
        val distribution = distributionMetrics(fields)
        val performance = measurePerformance(seed, variant, coefficient, options.mode)
        return NoiseRow(
            seed, variant, distribution.mean, distribution.sd, distribution.slopeMean, distribution.flatLandFraction,
            distribution.landFraction, h.depressionIds.count { it >= 0 }, h.basins.size, h.lakes.size,
            h.riverMask.count { it }, h.riverPaths.size, h.landConservationErrorM3PerYear,
            performance.noiseMedian, performance.hydrologyMedian, performance.biomeMedian, performance.pipelineMedian,
            autocorr(fields.height, fields.landMask, 1, 0), autocorr(fields.height, fields.landMask, 0, 1), autocorr(fields.height, fields.landMask, 1, 1),
            performance.stageTimes, performance.heapMb,
            listOf(1, 2, 4, 8).flatMap { lag ->
                listOf("x" to Pair(lag, 0), "y" to Pair(0, lag), "diagonal" to Pair(lag, lag)).map { (axis, delta) ->
                    "${axis}_$lag" to autocorr(fields.height, fields.landMask, delta.first, delta.second)
                }
            }.toMap(),
            h.lakes.sumOf { it.areaCells * NOISE_CELL * NOISE_CELL }, h.lakes.sumOf { it.volumeM3 }, uniqueLength,
            h.lakes.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0,
            h.lakes.maxOfOrNull { abs(it.equilibriumResidualM3PerYear) } ?: 0.0,
            h.cascadeTransfers.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0, cycleCount
        )
    }

    private data class HydrologyEvidence(val cycleCount: Int, val uniqueLength: Double)

    private fun appendHydrologyArtifacts(
        artifacts: NoiseArtifactAccumulator,
        seed: Long,
        variant: TerrainNoiseConfig,
        fields: NoiseFields,
        h: Hydrology
    ): HydrologyEvidence {
        h.depressionIds.filter { it >= 0 }.toSet().sorted().forEach { id ->
            val cells = h.depressionIds.count { it == id }
            artifacts.depressionRows += "$NOISE_SCHEMA,$seed,$variant,$id,$cells,${cells * NOISE_CELL * NOISE_CELL}"
        }
        h.basins.forEach { basin ->
            artifacts.basinRows += "$NOISE_SCHEMA,$seed,$variant,${basin.id},${basin.cells.size},${basin.cells.size * NOISE_CELL * NOISE_CELL},${NoiseIo.fmt(basin.catchmentAreaCells * NOISE_CELL * NOISE_CELL)},${NoiseIo.fmt(basin.spillElevationMeters.toDouble())},${NoiseIo.fmt(basin.maximumVolumeM3)}"
        }
        h.lakes.forEach { lake ->
            val maxDepth = lake.cells.maxOfOrNull { (lake.surfaceElevationMeters - fields.height[it / NOISE_SIZE][it % NOISE_SIZE] * 3500f).coerceAtLeast(0f) } ?: 0f
            artifacts.lakeRows += "$NOISE_SCHEMA,$seed,$variant,${lake.id},${lake.basinId},${lake.areaCells},${NoiseIo.fmt(lake.areaCells * NOISE_CELL * NOISE_CELL)},${NoiseIo.fmt(lake.volumeM3)},${NoiseIo.fmt(maxDepth.toDouble())},${NoiseIo.fmt(lake.surfaceElevationMeters.toDouble())},${NoiseIo.fmt(lake.totalInflowM3PerYear)},${NoiseIo.fmt(lake.evaporationLossM3PerYear)},${NoiseIo.fmt(lake.infiltrationLossM3PerYear)},${NoiseIo.fmt(lake.overflowM3PerYear)},${lake.endorheic},${NoiseIo.fmt(lake.equilibriumResidualM3PerYear)},${NoiseIo.fmt(lake.conservationErrorM3PerYear)}"
        }
        val uniqueEdges = uniqueRiverEdges(h)
        val uniqueLength = uniqueEdges.sumOf { edge ->
            val a = (edge ushr 32).toInt()
            val b = edge.toInt()
            hypot(((a % NOISE_SIZE) - (b % NOISE_SIZE)).toDouble() * NOISE_CELL, ((a / NOISE_SIZE) - (b / NOISE_SIZE)).toDouble() * NOISE_CELL)
        }
        artifacts.riverNetworkRows += "$NOISE_SCHEMA,$seed,$variant,${uniqueEdges.size},${NoiseIo.fmt(uniqueLength)}"
        val cycleCount = downstreamCycleCount(h.downstream)
        artifacts.validationRows += "$NOISE_SCHEMA,$seed,$variant,$cycleCount,${h.lakes.count { it.volumeM3 < 0.0 }},${h.lakes.count { !it.conservationErrorM3PerYear.isFinite() }},${NoiseIo.fmt(h.lakes.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0)},${NoiseIo.fmt(h.lakes.maxOfOrNull { abs(it.equilibriumResidualM3PerYear) } ?: 0.0)},${NoiseIo.fmt(h.cascadeTransfers.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0)},${NoiseIo.fmt(h.landConservationErrorM3PerYear)}"
        return HydrologyEvidence(cycleCount, uniqueLength)
    }

    private fun uniqueRiverEdges(h: Hydrology): Set<Long> {
        val uniqueEdges = mutableSetOf<Long>()
        h.riverPaths.forEach { path ->
            for (i in 0 until path.lastIndex) {
                val a = path[i]
                val b = path[i + 1]
                val lo = minOf(a, b)
                val hi = maxOf(a, b)
                uniqueEdges += (lo.toLong() shl 32) or (hi.toLong() and 0xffffffffL)
            }
        }
        return uniqueEdges
    }

    private data class DistributionMetrics(
        val mean: Double,
        val sd: Double,
        val slopeMean: Double,
        val flatLandFraction: Double,
        val landFraction: Double
    )

    private fun distributionMetrics(fields: NoiseFields): DistributionMetrics {
        val landHeights = buildList { for (y in 0 until NOISE_SIZE) for (x in 0 until NOISE_SIZE) if (fields.landMask[y][x]) add(fields.height[y][x].toDouble()) }
        val mean = landHeights.average()
        val sd = sqrt(landHeights.sumOf { (it - mean).pow(2) } / landHeights.size)
        val slope = slopeMetrics(fields)
        val n = NOISE_SIZE * NOISE_SIZE
        return DistributionMetrics(mean, sd, slope.sum / slope.count, slope.flat.toDouble() / slope.count, landHeights.size.toDouble() / n)
    }

    private data class SlopeMetrics(val sum: Double, val count: Int, val flat: Int)

    private fun slopeMetrics(fields: NoiseFields): SlopeMetrics {
        var slopeSum = 0.0
        var slopeN = 0
        var flat = 0
        for (y in 0 until NOISE_SIZE - 1) for (x in 0 until NOISE_SIZE - 1) if (fields.landMask[y][x]) {
            val dx = (fields.height[y][x + 1] - fields.height[y][x]) * 3500.0 / NOISE_CELL
            val dy = (fields.height[y + 1][x] - fields.height[y][x]) * 3500.0 / NOISE_CELL
            val s = hypot(dx, dy)
            slopeSum += s
            slopeN++
            if (s < 0.02) flat++
        }
        return SlopeMetrics(slopeSum, slopeN, flat)
    }

    private data class PerformanceMetrics(
        val noiseMedian: Double,
        val hydrologyMedian: Double,
        val biomeMedian: Double,
        val pipelineMedian: Double,
        val stageTimes: Map<String, Double>,
        val heapMb: Double
    )

    private fun measurePerformance(seed: Long, variant: TerrainNoiseConfig, coefficient: Double, mode: TerrainClimateMode): PerformanceMetrics {
        // Separate warmed, repeated measurements from the diagnostic generation above.
        run {
            val warmFields = NoiseFields.generate(NOISE_SIZE, WorldSeed(seed), variant, mode, coefficient.toFloat())
            val warmHydrology = HydrologyResolver.resolve(warmFields)
            BiomeResolver.resolve(warmFields, warmHydrology)
        }
        val samples = repeatSamples(seed, variant, coefficient, mode)
        val stageTimes = samples.stageSamples.mapValues { (_, values) -> noiseMedian(values.map { it / 1e6 }) }
        return PerformanceMetrics(
            noiseMedian(samples.noiseSamples.map { it / 1e6 }),
            noiseMedian(samples.hydrologySamples.map { it / 1e6 }),
            noiseMedian(samples.biomeSamples.map { it / 1e6 }),
            noiseMedian(samples.pipelineSamples.map { it / 1e6 }),
            stageTimes,
            (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576.0
        )
    }

    private class Samples(
        val noiseSamples: List<Long>,
        val hydrologySamples: List<Long>,
        val biomeSamples: List<Long>,
        val pipelineSamples: List<Long>,
        val stageSamples: Map<String, List<Long>>
    )

    private fun repeatSamples(seed: Long, variant: TerrainNoiseConfig, coefficient: Double, mode: TerrainClimateMode): Samples {
        val noiseSamples = mutableListOf<Long>()
        val hydrologySamples = mutableListOf<Long>()
        val biomeSamples = mutableListOf<Long>()
        val pipelineSamples = mutableListOf<Long>()
        val stageSamples = linkedMapOf<String, MutableList<Long>>()
        repeat(5) {
            val pipelineStart = System.nanoTime()
            val ns = System.nanoTime()
            val measuredFields = NoiseFields.generate(NOISE_SIZE, WorldSeed(seed), variant, mode, coefficient.toFloat())
            noiseSamples += System.nanoTime() - ns
            val stage = linkedMapOf<String, Long>()
            val hs = System.nanoTime()
            val measuredHydrology = HydrologyResolver.resolve(measuredFields, timingsNanos = stage)
            hydrologySamples += System.nanoTime() - hs
            val bs = System.nanoTime()
            BiomeResolver.resolve(measuredFields, measuredHydrology)
            biomeSamples += System.nanoTime() - bs
            pipelineSamples += System.nanoTime() - pipelineStart
            stage.forEach { (key, value) -> stageSamples.getOrPut(key) { mutableListOf() } += value }
        }
        return Samples(noiseSamples, hydrologySamples, biomeSamples, pipelineSamples, stageSamples)
    }

    private fun downstreamCycleCount(downstream: IntArray): Int {
        val state = ByteArray(downstream.size)
        var cycles = 0
        for (start in downstream.indices) {
            var current = start
            val path = mutableListOf<Int>()
            while (current >= 0 && state[current].toInt() == 0) {
                state[current] = 1
                path += current
                current = downstream[current]
            }
            if (current >= 0 && state[current].toInt() == 1) cycles++
            path.forEach { state[it] = 2 }
        }
        return cycles
    }

    private fun autocorr(h: Array<FloatArray>, mask: Array<BooleanArray>, dx: Int, dy: Int): Double {
        var a = 0.0
        var b = 0.0
        var n = 0
        for (y in 0 until NOISE_SIZE - dy) for (x in 0 until NOISE_SIZE - dx) if (mask[y][x] && mask[y + dy][x + dx]) {
            a += h[y][x]
            b += h[y + dy][x + dx]
            n++
        }
        if (n < 2) return Double.NaN
        val ma = a / n
        val mb = b / n
        var cov = 0.0
        var va = 0.0
        var vb = 0.0
        for (y in 0 until NOISE_SIZE - dy) for (x in 0 until NOISE_SIZE - dx) if (mask[y][x] && mask[y + dy][x + dx]) {
            val p = h[y][x] - ma
            val q = h[y + dy][x + dx] - mb
            cov += p * q
            va += p * p
            vb += q * q
        }
        return cov / sqrt(va * vb)
    }
}
