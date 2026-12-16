package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.hypot

/** PNG diagnostic maps for selected noise samples; common fixed scales preserved. */
internal object TerrainNoiseDiagnostics {
    private class NoiseRecord(val variant: TerrainNoiseConfig, val fields: NoiseFields, val hydrology: Hydrology, val slope: Array<FloatArray>)

    fun writeSamples(
        out: File,
        rows: List<NoiseRow>,
        seeds: List<Long>,
        variants: List<TerrainNoiseConfig>,
        mode: TerrainClimateMode,
        coefficients: Map<TerrainNoiseConfig, Float>
    ) {
        val baseline = rows.filter { it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }.sortedBy { it.landFraction }
        val samples = (
            listOfNotNull(24301L.takeIf { it in seeds }) +
                listOfNotNull(baseline.firstOrNull()?.seed, baseline.getOrNull(baseline.size / 2)?.seed, baseline.lastOrNull()?.seed, rows.filter { it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }.maxByOrNull { it.heightSd }?.seed)
            ).distinct()
        for (sample in samples) writeDiagnostics(out, sample, variants, mode, coefficients)
    }

    private fun writeDiagnostics(out: File, seed: Long, variants: List<TerrainNoiseConfig>, mode: TerrainClimateMode, coefficients: Map<TerrainNoiseConfig, Float>) {
        val records = variants.map { v ->
            val f = NoiseFields.generate(NOISE_SIZE, WorldSeed(seed), v, mode, coefficients[v] ?: 1f)
            val h = HydrologyResolver.resolve(f)
            val s = Array(NOISE_SIZE) { y ->
                FloatArray(NOISE_SIZE) { x ->
                    if (x + 1 < NOISE_SIZE && y + 1 < NOISE_SIZE) hypot((f.height[y][x + 1] - f.height[y][x]).toDouble(), (f.height[y + 1][x] - f.height[y][x]).toDouble()).toFloat() else 0f
                }
            }
            NoiseRecord(v, f, h, s)
        }
        for (record in records) writeVariantDiagnostics(out, seed, record)
        writeComparison(out, seed, records)
    }

    private fun writeVariantDiagnostics(out: File, seed: Long, record: NoiseRecord) {
        val f = record.fields
        val h = record.hydrology
        val slope = record.slope
        val dir = File(out, "diagnostics/seed-$seed/${record.variant.name.lowercase().replace('_', '-')}")
        dir.mkdirs()
        image(f.height, File(dir, "heightmap.png"), 0.0, 1.0)
        image(slope, File(dir, "slope-map.png"), 0.0, 0.15)
        val depression = Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> (h.filledHeight[y * NOISE_SIZE + x] - f.height[y][x]).coerceAtLeast(0f) } }
        val basin = Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> h.watershedIds[y * NOISE_SIZE + x].coerceAtLeast(0).toFloat() } }
        val rivers = Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> if (h.riverMask[y * NOISE_SIZE + x]) 1f else 0f } }
        val lakes = Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> if (h.lakeIds[y * NOISE_SIZE + x] >= 0) 1f else 0f } }
        image(depression, File(dir, "depression-map.png"), 0.0, 0.25)
        image(basin, File(dir, "basin-map.png"), 0.0, (h.watershedIds.maxOrNull()?.coerceAtLeast(1) ?: 1).toDouble())
        image(rivers, File(dir, "rivers.png"), 0.0, 1.0)
        image(lakes, File(dir, "lakes.png"), 0.0, 1.0)
    }

    private fun writeComparison(out: File, seed: Long, records: List<NoiseRecord>) {
        val comp = File(out, "diagnostics/seed-$seed/comparison")
        comp.mkdirs()
        combined(records, comp, { it.fields.height }, "heightmaps-side-by-side.png", 0.0, 1.0)
        combined(records, comp, { it.slope }, "slopes-side-by-side.png", 0.0, 0.15)
        combined(records, comp, { r -> Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> if (r.hydrology.riverMask[y * NOISE_SIZE + x]) 1f else 0f } } }, "rivers-side-by-side.png", 0.0, 1.0)
        combined(records, comp, { r -> Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> if (r.hydrology.lakeIds[y * NOISE_SIZE + x] >= 0) 1f else 0f } } }, "lake-distribution.png", 0.0, 1.0)
        if (records.size > 1) {
            val base = records.first().fields.height
            val diffs = records.drop(1).map { r -> Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE) { x -> abs(r.fields.height[y][x] - base[y][x]) } } }
            val joined = Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE * diffs.size) { i -> diffs[i / NOISE_SIZE][y][i % NOISE_SIZE] } }
            image(joined, File(comp, "terrain-difference.png"), 0.0, 0.25)
        }
    }

    private fun combined(
        records: List<NoiseRecord>,
        comp: File,
        selector: (NoiseRecord) -> Array<FloatArray>,
        name: String,
        lo: Double,
        hi: Double
    ) {
        val mats = records.map(selector)
        val joined = Array(NOISE_SIZE) { y -> FloatArray(NOISE_SIZE * mats.size) { i -> mats[i / NOISE_SIZE][y][i % NOISE_SIZE] } }
        image(joined, File(comp, name), lo, hi)
    }

    private fun image(a: Array<FloatArray>, f: File, lo: Double, hi: Double) {
        val im = BufferedImage(a[0].size, a.size, BufferedImage.TYPE_INT_RGB)
        for (y in a.indices) for (x in a[y].indices) {
            val t = ((a[y][x] - lo) / (hi - lo)).coerceIn(0.0, 1.0)
            im.setRGB(x, a.size - 1 - y, Color.getHSBColor((0.68f - (t.toFloat() * 0.68f)), 0.82f, 0.2f + t.toFloat() * 0.8f).rgb)
        }
        ImageIO.write(im, "png", f)
    }
}
