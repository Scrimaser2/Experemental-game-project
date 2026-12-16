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
import kotlin.math.roundToInt

/** Deterministic diagnostic maps and chart images for the resolution experiment. */
internal object ResolutionDiagnostics {
    private const val OUT_SIZE = 350

    fun renderDiagnostics(out: File, r: ResolutionResult) {
        val modeName = if (r.detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM) "fixed-spectrum" else "scale-aware"
        val dir = File(out, "diagnostics/seed-24301/$modeName/r${r.size}").apply { mkdirs() }
        val fields = NoiseFields.generate(r.size, WorldSeed(r.seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, detailMode = r.detail)
        val cell = ResolutionResearchMath.cellSizeMeters(RESOLUTION_WORLD_METERS, r.size).toFloat()
        val cfg = HydrologyConfig(cellSizeMeters = cell, elevationRangeMeters = RESOLUTION_ELEVATION_RANGE_METERS, minimumLakeAreaCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2000.0, cell.toDouble()))
        val h = HydrologyResolver.resolve(fields, cfg)
        val images = listOf("heightmap.png", "slope.png", "rivers.png", "lakes.png", "basins.png")
        val buffers = images.associateWith { BufferedImage(OUT_SIZE, OUT_SIZE, BufferedImage.TYPE_INT_RGB) }
        val context = DiagnosticSampleContext(fields, h, fields.size, cell, buffers)
        drawHeightmap(context)
        drawSlope(context)
        drawMarkers(context, "rivers.png", Color(20, 80, 220)) { i -> context.h.riverMask[i] }
        drawMarkers(context, "lakes.png", Color(20, 100, 230)) { i -> context.h.lakeIds[i] >= 0 }
        drawBasins(context)
        buffers.forEach { (name, img) -> ImageIO.write(img, "png", File(dir, name)) }
    }

    private data class DiagnosticSampleContext(
        val fields: NoiseFields,
        val h: Hydrology,
        val n: Int,
        val cell: Float,
        val buffers: Map<String, BufferedImage>
    ) {
        fun sampleCell(px: Int, py: Int): Int {
            val x = (px.toDouble() / OUT_SIZE * n).toInt().coerceAtMost(n - 1)
            val y = (py.toDouble() / OUT_SIZE * n).toInt().coerceAtMost(n - 1)
            return y * n + x
        }
    }

    private fun drawHeightmap(context: DiagnosticSampleContext) {
        val image = context.buffers.getValue("heightmap.png")
        for (py in 0 until OUT_SIZE) for (px in 0 until OUT_SIZE) {
            val i = context.sampleCell(px, py)
            val x = i % context.n
            val y = i / context.n
            val height = (context.fields.height[y][x] * 255).roundToInt().coerceIn(0, 255)
            image.setRGB(px, py, Color(height, height, height).rgb)
        }
    }

    private fun drawSlope(context: DiagnosticSampleContext) {
        val image = context.buffers.getValue("slope.png")
        for (py in 0 until OUT_SIZE) for (px in 0 until OUT_SIZE) {
            val i = context.sampleCell(px, py)
            val x = i % context.n
            val y = i / context.n
            val slope = if (x < context.n - 1) kotlin.math.abs(context.fields.height[y][x + 1] - context.fields.height[y][x]) * 3500 / context.cell else 0f
            val sc = (slope * 8).roundToInt().coerceIn(0, 255)
            image.setRGB(px, py, Color(sc, 40, 255 - sc).rgb)
        }
    }


    private fun drawMarkers(context: DiagnosticSampleContext, name: String, marker: Color, marked: (Int) -> Boolean) {
        val image = context.buffers.getValue(name)
        for (py in 0 until OUT_SIZE) for (px in 0 until OUT_SIZE) {
            val i = context.sampleCell(px, py)
            val x = i % context.n
            val y = i / context.n
            val height = (context.fields.height[y][x] * 255).roundToInt().coerceIn(0, 255)
            image.setRGB(px, py, if (marked(i)) marker.rgb else Color(height, height, height).rgb)
        }
    }

    private fun drawBasins(context: DiagnosticSampleContext) {
        val image = context.buffers.getValue("basins.png")
        for (py in 0 until OUT_SIZE) for (px in 0 until OUT_SIZE) {
            val i = context.sampleCell(px, py)
            val x = i % context.n
            val y = i / context.n
            val height = (context.fields.height[y][x] * 255).roundToInt().coerceIn(0, 255)
            val base = height
            val dep = context.h.depressionIds[i]
            val hue = if (dep < 0) height / 255f else ((dep * 0.61803398875f) % 1f)
            val c = if (dep < 0) Color(base, base, base) else Color.getHSBColor(hue, .65f, .85f)
            image.setRGB(px, py, c.rgb)
        }
    }

    fun renderComparisonPanels(out: File) {
        renderPanels(out)
        renderAnalysisCharts(out)
    }

    private val imageNames = listOf("heightmap.png" to "heightmaps.png", "rivers.png" to "rivers.png", "lakes.png" to "lake-shapes.png", "basins.png" to "watersheds.png")

    private fun renderPanels(out: File) {
        for (mode in listOf("fixed-spectrum", "scale-aware")) {
            val root = File(out, "diagnostics/seed-24301/$mode/comparison").apply { mkdirs() }
            for ((source, target) in imageNames) renderPanel(out, mode, source, target, root)
        }
    }

    private fun renderPanel(out: File, mode: String, source: String, target: String, root: File) {
        val inputs = RESOLUTION_SIZES.map { ImageIO.read(File(out, "diagnostics/seed-24301/$mode/r$it/$source")) }
        if (inputs.any { it == null }) return
        val panel = BufferedImage(inputs.sumOf { it.width }, inputs.maxOf { it.height }, BufferedImage.TYPE_INT_RGB)
        val g = panel.createGraphics()
        var x = 0
        inputs.forEachIndexed { i, img -> g.drawImage(img, x, 0, null); g.color = Color.WHITE; g.drawString("R${RESOLUTION_SIZES[i]}", x + 8, 18); x += img.width }
        g.dispose()
        ImageIO.write(panel, "png", File(root, target))
    }

    private fun renderAnalysisCharts(out: File) {
        val analysis = File(out, "diagnostics/analysis").apply { mkdirs() }
        val csv = File(out, "resolution-metrics.csv").readLines().drop(1).map { it.split(',') }.filter { it.size > 4 }
        val header = File(out, "resolution-metrics.csv").readLines().first().split(',')
        val chart = ResolutionChartRenderer(out, analysis, csv, header)
        chart.chart("river-length.png", "Unique river-network length (km)", "unique_river_length_km")
        chart.chart("depression-density.png", "Geometric depression count per 1,000 km²", "depression_density_per_1000_km2")
        chart.chart("lake-area.png", "Total modeled lake area (km²)", "lake_area_km2")
        chart.chart("performance.png", "Mean full mathematical pipeline time (ms)", "nanos", "performance.csv", "fullPipeline")
        chart.chart("memory.png", "Mean allocated bytes by configuration", "allocated_bytes")
    }
}

private class ResolutionChartRenderer(
    private val out: File,
    private val analysis: File,
    private val csv: List<List<String>>,
    private val header: List<String>
) {
    private val labels = RESOLUTION_DETAILS.flatMap { detail ->
        RESOLUTION_SIZES.map { "${if (detail == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM) "Fixed" else "Scale"} R$it" }
    }

    fun chart(file: String, title: String, metric: String, source: String = "resolution-metrics.csv", stage: String = "") {
        val sourceRows = if (source == "resolution-metrics.csv") csv else File(out, source).readLines().drop(1).map { it.split(',') }
        val sourceHeader = if (source == "resolution-metrics.csv") header else File(out, source).readLines().first().split(',')
        val col = sourceHeader.indexOf(metric)
        if (col < 0) return
        val values = labels.map { label -> averageValue(label, metric, col, sourceRows, stage, sourceHeader) }
        if (values.isEmpty() || values.any { !it.isFinite() }) return
        val maxValue = values.maxOrNull()?.coerceAtLeast(1e-12) ?: return
        val image = BufferedImage(1100, 480, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, image.width, image.height)
        g.color = Color(35, 40, 48)
        g.font = g.font.deriveFont(18f)
        g.drawString(title, 30, 34)
        drawBars(g, values, maxValue)
        g.dispose()
        ImageIO.write(image, "png", File(analysis, file))
    }

    private fun averageValue(label: String, metric: String, col: Int, sourceRows: List<List<String>>, stage: String, sourceHeader: List<String>): Double {
        val parts = label.split(' ')
        val mode = if (parts[0] == "Fixed") "FIXED_TERRAIN_SPECTRUM" else "SCALE_AWARE_DETAIL"
        val size = parts[1].drop(1).toInt()
        val modeIndex = sourceHeader.indexOf("detail_mode").takeIf { it >= 0 } ?: 3
        val seedRows = sourceRows.filter { it[2].toInt() == size && it[modeIndex] == mode && (stage.isEmpty() || it[4] == stage) }
        return seedRows.mapNotNull {
            it.getOrNull(col)?.toDoubleOrNull()?.let { v -> if (metric == "nanos") v / 1e6 else v }?.takeIf(Double::isFinite)
        }.average()
    }

    private fun drawBars(g: java.awt.Graphics2D, values: List<Double>, maxValue: Double) {
        val left = 60
        val top = 65
        val chartH = 330
        val barW = 95
        val gap = 55
        values.forEachIndexed { i, v ->
            val x = left + i * (barW + gap)
            val h = (chartH * v / maxValue).roundToInt()
            g.color = if (i < 3) Color(45, 112, 180) else Color(221, 139, 48)
            g.fillRect(x, top + chartH - h, barW, h)
            g.color = Color.DARK_GRAY
            g.font = g.font.deriveFont(12f)
            g.drawString(resolutionFmt(v), x - 4, top + chartH - h - 8)
            g.drawString(labels[i], x - 4, top + chartH + 24)
        }
    }
}
