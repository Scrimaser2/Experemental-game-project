package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.GZIPOutputStream
import kotlin.math.PI

/** Shared formatting, hashing, writer and statistic helpers for the TerrainFlowResearch experiment. */
internal object TerrainFlowResearchSupport {
    fun fmt(v: Double) = String.format(Locale.ROOT, "%.9g", v)
    fun fmtWeight(v: Double) = String.format(Locale.ROOT, "%.17g", v)
    fun fmtFinite(v: Double) = if (v.isFinite()) fmt(v) else ""
    fun median(values: List<Long>) = values.sorted()[values.size / 2]
    fun medianDouble(x: List<Double>) = x.sorted()[x.size / 2]
    fun percentile(x: List<Double>, p: Double): Double = if (x.isEmpty()) 0.0 else x[((x.size - 1) * p).toInt()]
    fun averageOrZero(x: List<Double>) = if (x.isEmpty()) 0.0 else x.average()
    fun angleDistance(a: Double, b: Double): Double { val d = kotlin.math.abs(a - b) % (2 * PI); return minOf(d, 2 * PI - d) }
    fun repoRoot() = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")
    fun write(dir: File, name: String, content: String) { File(dir, name).writeText(content) }
    fun bufferedWriter(dir: File, name: String, header: String): BufferedWriter =
        File(dir, name).bufferedWriter().also { it.write(header); it.newLine() }
    fun gzipCsvWriter(dir: File, name: String, header: String): BufferedWriter =
        BufferedWriter(OutputStreamWriter(GZIPOutputStream(File(dir, name).outputStream()), Charsets.UTF_8)).also { it.write(header); it.newLine() }
    fun sha(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    fun json(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
    fun fieldsHash(f: NoiseFields): String {
        val md = MessageDigest.getInstance("SHA-256")
        listOf(f.height, f.temperature, f.moisture, f.precipitationMmPerYear, f.evaporationMmPerYear,
            f.infiltrationMmPerYear, f.landness).forEach { field -> field.forEach { row -> row.forEach { value ->
            md.update(java.nio.ByteBuffer.allocate(4).putFloat(value).array())
        } } }
        f.landMask.forEach { row -> row.forEach { md.update((if (it) 1 else 0).toByte()) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
    fun sourceHash(root: File) = sha(File(root, "core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt").readText() + File(root, "core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt").readText())
    fun landCount(f: NoiseFields) = f.landMask.sumOf { row -> row.count { it } }
}
