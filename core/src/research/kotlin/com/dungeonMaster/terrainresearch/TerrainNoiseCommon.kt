package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File
import java.security.MessageDigest
import java.util.Locale

internal const val NOISE_SIZE = 175
internal const val NOISE_CELL = 2000.0
internal const val NOISE_SCHEMA = 1

internal data class NoiseRow(
    val seed: Long,
    val variant: TerrainNoiseConfig,
    val heightMean: Double,
    val heightSd: Double,
    val slopeMean: Double,
    val flatLandFraction: Double,
    val landFraction: Double,
    val depressions: Int,
    val basins: Int,
    val lakes: Int,
    val riverCells: Int,
    val riverPaths: Int,
    val landError: Double,
    val noiseMs: Double,
    val hydrologyMs: Double,
    val biomeMs: Double,
    val totalMs: Double,
    val acX: Double,
    val acY: Double,
    val acD: Double,
    val stageTimesMs: Map<String, Double>,
    val processHeapMb: Double,
    val multiLagAutocorrelation: Map<String, Double>,
    val lakeAreaM2: Double,
    val lakeVolumeM3: Double,
    val uniqueRiverLengthM: Double,
    val maxLakeConservationError: Double,
    val maxLakeEquilibriumResidual: Double,
    val maxCascadeError: Double,
    val downstreamCycles: Int
)

internal object NoiseIo {
    fun write(d: File, n: String, s: String) {
        File(d, n).writeText(s.trimEnd() + "\n")
    }

    fun fmt(v: Double) = if (v.isFinite()) String.format(Locale.US, "%.8f", v) else ""

    fun csv(s: String) = "\"${s.replace("\"", "\"\"")}\""

    fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun json(s: String) = "\"${s.replace("\\", "\\\\").replace("\"", "\\\"")}\""
}

internal fun noiseMedian(values: List<Double>): Double {
    val s = values.sorted()
    return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
}

internal fun noiseCorrelation(a: List<Double>, b: List<Double>): Double {
    if (a.size != b.size || a.size < 2) return Double.NaN
    val ma = a.average()
    val mb = b.average()
    var cov = 0.0
    var va = 0.0
    var vb = 0.0
    for (i in a.indices) {
        val x = a[i] - ma
        val y = b[i] - mb
        cov += x * y
        va += x * x
        vb += y * y
    }
    return cov / kotlin.math.sqrt(va * vb)
}
