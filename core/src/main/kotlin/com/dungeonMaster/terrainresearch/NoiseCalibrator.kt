package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import kotlin.math.sqrt

/** RMS amplitude calibration based only on a declared, independent calibration sample. */
object NoiseCalibrator {
    /** Returns target/source RMS; constant source fields have no identifiable scale and fail explicitly. */
    fun coefficient(calibrationFields: List<FloatArray>, targetRms: Double? = null): Double {
        require(calibrationFields.isNotEmpty() && calibrationFields.all { it.isNotEmpty() })
        val values = calibrationFields.flatMap { it.asIterable() }.map(Float::toDouble)
        require(values.all(Double::isFinite))
        val mean = values.average()
        val rms = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        require(rms > 0.0) { "Cannot calibrate a zero-variance field" }
        val target = targetRms ?: rms
        require(target.isFinite() && target > 0.0)
        return target / rms
    }
}
