package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.util.Random
import kotlin.math.abs

/** Paired bootstrap summaries and factor interactions over measured noise rows. */
internal object TerrainNoiseStatistics {
    private val COMPARISONS = listOf(
        TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE to TerrainNoiseConfig.VALUE_PRODUCTION,
        TerrainNoiseConfig.SIMPLEX_FBM5 to TerrainNoiseConfig.VALUE_FBM5,
        TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED to TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE,
        TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED to TerrainNoiseConfig.SIMPLEX_FBM5,
        TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED to TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED
    )

    private fun metricValues(): List<Pair<String, (NoiseRow) -> Double>> = listOf(
        "height_mean_land" to { r: NoiseRow -> r.heightMean }, "height_sd_land" to { r: NoiseRow -> r.heightSd },
        "mean_slope" to { r: NoiseRow -> r.slopeMean }, "flat_land_fraction" to { r: NoiseRow -> r.flatLandFraction },
        "depression_cells" to { r: NoiseRow -> r.depressions.toDouble() }, "potential_basins" to { r: NoiseRow -> r.basins.toDouble() },
        "lakes" to { r: NoiseRow -> r.lakes.toDouble() }, "lake_area_m2" to { r: NoiseRow -> r.lakeAreaM2 },
        "lake_volume_m3" to { r: NoiseRow -> r.lakeVolumeM3 }, "river_cells" to { r: NoiseRow -> r.riverCells.toDouble() },
        "river_paths" to { r: NoiseRow -> r.riverPaths.toDouble() }, "unique_river_length_m" to { r: NoiseRow -> r.uniqueRiverLengthM },
        "land_conservation_error_abs_m3_per_year" to { r: NoiseRow -> abs(r.landError) },
        "lake_conservation_error_abs_m3_per_year" to { r: NoiseRow -> r.maxLakeConservationError },
        "lake_equilibrium_residual_abs_m3_per_year" to { r: NoiseRow -> r.maxLakeEquilibriumResidual },
        "cascade_conservation_error_abs_m3_per_year" to { r: NoiseRow -> r.maxCascadeError },
        "downstream_cycles" to { r: NoiseRow -> r.downstreamCycles.toDouble() },
        "autocorrelation_x_1" to { r: NoiseRow -> r.acX }, "autocorrelation_y_1" to { r: NoiseRow -> r.acY },
        "autocorrelation_diagonal_1" to { r: NoiseRow -> r.acD }, "biome_ms" to { r: NoiseRow -> r.biomeMs },
        "total_ms" to { r: NoiseRow -> r.totalMs }
    )

    fun pairedSummary(rows: List<NoiseRow>, seeds: List<Long>): String {
        val summary = StringBuilder("schema_version,metric,comparison,n_pairs,mean_delta,median_delta,ci95_low,ci95_high,relative_effect,paired_correlation\n")
        for ((metric, value) in metricValues()) for ((a, b) in COMPARISONS) {
            summary.append(pairedSummaryLine(rows, seeds, metric, value, a, b))
        }
        return summary.toString()
    }

    private fun pairedSummaryLine(
        rows: List<NoiseRow>,
        seeds: List<Long>,
        metric: String,
        value: (NoiseRow) -> Double,
        a: TerrainNoiseConfig,
        b: TerrainNoiseConfig
    ): String {
        val paired = seeds.mapNotNull { seed ->
            val x = rows.firstOrNull { it.seed == seed && it.variant == a }
            val y = rows.firstOrNull { it.seed == seed && it.variant == b }
            if (x == null || y == null) null else value(x) to value(y)
        }
        val deltas = paired.map { it.first - it.second }
        if (deltas.isEmpty()) return ""
        val sorted = deltas.sorted()
        val boot = Random(24301).let { rng -> DoubleArray(2000) { (0 until deltas.size).map { deltas[rng.nextInt(deltas.size)] }.average() }.sortedArray() }
        val base = rows.filter { it.variant == b }.map(value).average()
        return "$NOISE_SCHEMA,$metric,$a-$b,${deltas.size},${NoiseIo.fmt(deltas.average())},${NoiseIo.fmt(sorted[sorted.size / 2])},${NoiseIo.fmt(boot[49])},${NoiseIo.fmt(boot[1949])},${NoiseIo.fmt(if (base == 0.0) Double.NaN else deltas.average() / base)},${NoiseIo.fmt(noiseCorrelation(paired.map { it.first }, paired.map { it.second }))}\n"
    }

    fun interactions(rows: List<NoiseRow>, seeds: List<Long>): List<String> {
        val interactionLines = mutableListOf("schema_version,metric,n_pairs,frequency_interaction_mean,ci95_low,ci95_high")
        for ((metric, value) in metricValues()) {
            val bySeed = seeds.mapNotNull { seed -> interactionSample(rows, seed, value) }
            if (bySeed.isNotEmpty()) {
                val boot = Random(24301L).let { rng -> DoubleArray(2000) { DoubleArray(bySeed.size) { bySeed[rng.nextInt(bySeed.size)] }.average() }.sortedArray() }
                interactionLines += "$NOISE_SCHEMA,$metric,${bySeed.size},${NoiseIo.fmt(bySeed.average())},${NoiseIo.fmt(boot[49])},${NoiseIo.fmt(boot[1949])}"
            }
        }
        return interactionLines
    }

    private fun interactionSample(rows: List<NoiseRow>, seed: Long, value: (NoiseRow) -> Double): Double? {
        val a = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }
        val b = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE }
        val c = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.VALUE_FBM5 }
        val d = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.SIMPLEX_FBM5 }
        if (a == null || b == null || c == null || d == null) return null
        return (value(d) - value(c)) - (value(b) - value(a))
    }
}
