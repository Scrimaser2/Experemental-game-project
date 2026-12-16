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
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal fun resolutionSha256(s: String): String =
    MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

internal fun resolutionCsv(s: String): String = s.replace(",", ";").replace("\n", " ")

internal fun resolutionFmt(v: Double?): String =
    if (v == null || !v.isFinite()) "" else String.format(Locale.ROOT, "%.8f", v)

internal fun resolutionMedian(xs: List<Double>): Double = if (xs.isEmpty()) Double.NaN else xs.sorted().let {
    if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2
}

internal fun resolutionPercentile(xs: List<Double>, p: Double): Double {
    if (xs.isEmpty()) return Double.NaN
    require(p in 0.0..1.0)
    val sorted = xs.sorted()
    val index = (p * (sorted.size - 1)).roundToInt()
    return sorted[index]
}

internal fun resolutionSinuosityWindows(path: IntArray, size: Int, cellMeters: Double, windowMeters: Double): List<Double> {
    if (path.size < 2) return emptyList()
    val cumulative = DoubleArray(path.size)
    for (i in 1 until path.size) {
        val a = path[i - 1]
        val b = path[i]
        cumulative[i] = cumulative[i - 1] + ResolutionResearchMath.d8EdgeLengthMeters(b % size - a % size, b / size - a / size, cellMeters)
    }
    if (cumulative.last() < windowMeters) return emptyList()
    val result = mutableListOf<Double>()
    var start = 0.0
    while (start + windowMeters <= cumulative.last() + 1e-7) {
        val a = sinuosityPointAt(path, size, cellMeters, cumulative, start)
        val b = sinuosityPointAt(path, size, cellMeters, cumulative, start + windowMeters)
        val chord = hypot(b.first - a.first, b.second - a.second)
        if (chord > 0.0) result += windowMeters / chord
        start += windowMeters / 2
    }
    return result
}

private fun sinuosityPointAt(
    path: IntArray,
    size: Int,
    cellMeters: Double,
    cumulative: DoubleArray,
    distance: Double
): Pair<Double, Double> {
    var i = 1
    while (i < cumulative.lastIndex && cumulative[i] < distance) i++
    val span = cumulative[i] - cumulative[i - 1]
    val t = if (span == 0.0) 0.0 else (distance - cumulative[i - 1]) / span
    val a = path[i - 1]
    val b = path[i]
    return ((a % size + (b % size - a % size) * t) * cellMeters) to
        ((a / size.toDouble() + (b / size.toDouble() - a / size.toDouble()) * t) * cellMeters)
}

internal fun List<Double>.resolutionAverageOrZero(): Double = if (isEmpty()) 0.0 else average()

internal fun resolutionCorrelation(a: List<Double>, b: List<Double>): Double {
    if (a.size < 2) return Double.NaN
    val am = a.average()
    val bm = b.average()
    val cov = a.indices.sumOf { (a[it] - am) * (b[it] - bm) }
    val d = sqrt(a.sumOf { (it - am).pow(2) } * b.sumOf { (it - bm).pow(2) })
    return if (d == 0.0) Double.NaN else cov / d
}

internal fun resolutionAvg(rs: List<ResolutionResult>, key: String): String =
    resolutionFmt(rs.mapNotNull { it.metrics[key]?.takeIf(Double::isFinite) }.takeIf { it.isNotEmpty() }?.average())

internal fun writeResolutionSeeds(file: File, seeds: List<Long>) {
    file.writeText("schema_version,seed\n" + seeds.joinToString("\n") { "1,$it" } + "\n")
}

internal fun resolutionSourceHash(): String {
    val files = listOf(
        "core/src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt",
        "core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt",
        "core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt",
        "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResolutionSupport.kt",
        "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResolutionMeasurement.kt",
        "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResolutionArtifacts.kt",
        "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResolutionReport.kt",
        "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResolutionDiagnostics.kt"
    )
    return resolutionSha256(files.joinToString { f -> File(f).takeIf { it.isFile }?.readText() ?: f })
}

internal fun loadResolutionResults(dir: File): List<ResolutionResult> {
    val metricLines = File(dir, "resolution-metrics.csv").readLines()
    val header = metricLines.first().split(',')
    val index = header.withIndex().associate { it.value to it.index }
    val timing = HashMap<Triple<Long, Int, TerrainDetailMode>, MutableMap<String, Long>>()
    val perf = File(dir, "performance.csv").readLines()
    if (perf.isNotEmpty()) for (line in perf.drop(1).filter(String::isNotBlank)) {
        val c = line.split(',')
        if (c.size < 6) continue
        val key = Triple(c[1].toLong(), c[2].toInt(), TerrainDetailMode.valueOf(c[3]))
        timing.getOrPut(key) { linkedMapOf() }[c[4]] = c[5].toLong()
    }
    return metricLines.drop(1).filter(String::isNotBlank).map { line ->
        val c = line.split(',')
        val seed = c[index.getValue("seed")].toLong()
        val size = c[index.getValue("resolution")].toInt()
        val mode = TerrainDetailMode.valueOf(c[index.getValue("detail_mode")])
        val values = RESOLUTION_METRICS.associateWith { name -> c.getOrNull(index.getValue(name))?.toDoubleOrNull() ?: Double.NaN }
        ResolutionResult(seed, size, mode, values, timing[Triple(seed, size, mode)] ?: emptyMap())
    }
}
