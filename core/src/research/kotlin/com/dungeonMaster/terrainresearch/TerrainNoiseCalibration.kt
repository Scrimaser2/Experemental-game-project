package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import kotlin.math.pow
import kotlin.math.sqrt

internal data class NoiseCalibration(
    val coefficients: Map<TerrainNoiseConfig, Float>,
    val calibrationRows: List<String>,
    val targetRms: Double
)

internal object TerrainNoiseCalibration {
    private val CALIBRATABLE = setOf(
        TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED,
        TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED,
        TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED
    )

    fun calibrate(options: TerrainNoiseOptions): NoiseCalibration {
        val mode = options.mode
        val calibrationSeeds = options.calibrationSeeds
        val calibratable = options.variants.filter { it in CALIBRATABLE }
        val calibrationRows = mutableListOf<String>()
        val referenceSamples = calibrationSeeds.map { seed ->
            contributionSamples(NoiseFields.generate(NOISE_SIZE, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, mode, captureNoiseContribution = true))
        }
        val targetRms = rms(referenceSamples.flatMap { it.asIterable() })
        val coefficients = calibratable.associateWith { config ->
            val source = calibrationSeeds.map { seed ->
                contributionSamples(NoiseFields.generate(NOISE_SIZE, WorldSeed(seed), sourceVariant(config), mode, captureNoiseContribution = true))
            }.flatMap { it.asIterable() }
            val coefficient = NoiseCalibrator.coefficient(listOf(source.toFloatArray()), targetRms)
            val appliedCoefficient = coefficient.toFloat()
            calibrationRows += "$NOISE_SCHEMA,$config,${calibrationSeeds.size},${NoiseIo.fmt(targetRms)},${NoiseIo.fmt(rms(source))},${NoiseIo.fmt(appliedCoefficient.toDouble())}"
            appliedCoefficient
        }
        return NoiseCalibration(coefficients, calibrationRows, targetRms)
    }

    fun writeCalibrationFiles(out: File, options: TerrainNoiseOptions, calibration: NoiseCalibration) {
        NoiseIo.write(out, "calibration-seeds.csv", "schema_version,seed\n" + options.calibrationSeeds.joinToString("\n") { "$NOISE_SCHEMA,$it" })
        NoiseIo.write(out, "evaluation-seeds.csv", "schema_version,seed\n" + options.seeds.joinToString("\n") { "$NOISE_SCHEMA,$it" })
        NoiseIo.write(
            out, "calibration-coefficients.csv",
            "schema_version,variant,calibration_seed_count,target_rms,source_rms,coefficient\n" + calibration.calibrationRows.joinToString("\n")
        )
    }

    private fun sourceVariant(config: TerrainNoiseConfig): TerrainNoiseConfig = when (config) {
        TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED -> TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE
        TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED -> TerrainNoiseConfig.SIMPLEX_FBM5
        TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED -> TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED
        else -> config
    }

    fun contributionSamples(f: NoiseFields): FloatArray = buildList {
        for (y in f.noiseContribution.indices) for (x in f.noiseContribution[y].indices) if (f.landMask[y][x]) add(f.noiseContribution[y][x])
    }.toFloatArray()

    fun rms(values: List<Float>): Double {
        require(values.isNotEmpty())
        val mean = values.map(Float::toDouble).average()
        return sqrt(values.sumOf { (it - mean).toDouble().pow(2) } / values.size)
    }
}
