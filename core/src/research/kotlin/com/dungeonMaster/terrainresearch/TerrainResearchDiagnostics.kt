package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt

/** PNG diagnostic rendering for selected terrain seeds (CPU/AWT, as in the original runner). */
internal object TerrainResearchDiagnostics {
    private const val SCALE = 32

    fun renderDiagnostics(dir: File, f: NoiseFields, h: Hydrology, paired: String, windowRows: List<String>) {
        dir.mkdirs()
        val base = heightmapImage(f)
        ImageIO.write(base, "png", File(dir, "heightmap.png"))
        val raw = riverImage(base, f, h, smoothed = false)
        val smooth = riverImage(base, f, h, smoothed = true)
        ImageIO.write(raw, "png", File(dir, "rivers-raw.png"))
        ImageIO.write(smooth, "png", File(dir, "rivers-smoothed.png"))
        ImageIO.write(sideBySideImage(raw, smooth), "png", File(dir, "rivers-side-by-side.png"))
        ImageIO.write(directionHistogramImage(f, h), "png", File(dir, "river-direction-histogram.png"))
        renderPairedCharts(dir, paired, windowRows)
    }

    private fun heightmapImage(f: NoiseFields): BufferedImage {
        val n = f.size
        val img = BufferedImage(n * SCALE, n * SCALE, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until n) for (x in 0 until n) {
            val v = (f.height[y][x] * 255).roundToInt().coerceIn(0, 255)
            val c = if (f.landMask[y][x]) (v shl 16) or (v shl 8) or v else 0x17304f
            for (sy in 0 until SCALE) for (sx in 0 until SCALE) img.setRGB(x * SCALE + sx, y * SCALE + sy, c)
        }
        return img
    }

    private fun riverImage(base: BufferedImage, f: NoiseFields, h: Hydrology, smoothed: Boolean): BufferedImage {
        val n = f.size
        val im = BufferedImage(n * SCALE, n * SCALE, BufferedImage.TYPE_INT_RGB)
        val g = im.createGraphics()
        g.drawImage(base, 0, 0, null)
        g.color = java.awt.Color(30, 180, 235)
        g.stroke = java.awt.BasicStroke(1f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
        h.riverPaths.forEach { path ->
            if (smoothed) drawSmoothedPath(g, path, h) else drawRawPath(g, path, h, n)
        }
        g.dispose()
        return im
    }

    private fun drawSmoothedPath(g: java.awt.Graphics2D, path: IntArray, h: Hydrology) {
        val pts = RiverGeometryResolver.smooth(path, h, tilePixels = SCALE, stepsPerSegment = 8)
        for (i in 0 until pts.lastIndex) {
            g.stroke = java.awt.BasicStroke(
                max(1f, pts[i].radius + pts[i + 1].radius),
                java.awt.BasicStroke.CAP_ROUND,
                java.awt.BasicStroke.JOIN_ROUND
            )
            g.drawLine(pts[i].x.toInt(), pts[i].y.toInt(), pts[i + 1].x.toInt(), pts[i + 1].y.toInt())
        }
    }

    private fun drawRawPath(g: java.awt.Graphics2D, path: IntArray, h: Hydrology, n: Int) {
        for (i in 0 until path.lastIndex) {
            val a = path[i]
            val b = path[i + 1]
            val radius = RiverWidthResolver.radiusPixels(h.accumulation[a], h.riverThreshold)
            g.stroke = java.awt.BasicStroke(radius * 2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
            g.drawLine(
                (a % n * SCALE + SCALE / 2),
                (a / n * SCALE + SCALE / 2),
                (b % n * SCALE + SCALE / 2),
                (b / n * SCALE + SCALE / 2)
            )
        }
    }

    private fun sideBySideImage(raw: BufferedImage, smooth: BufferedImage): BufferedImage {
        val panel = raw.width / 2
        val side = BufferedImage(panel * 2, panel, BufferedImage.TYPE_INT_RGB)
        val sg = side.createGraphics()
        sg.drawImage(raw, 0, 0, panel, panel, null)
        sg.drawImage(smooth, panel, 0, panel, panel, null)
        sg.color = java.awt.Color.WHITE
        sg.drawString("RAW D8", 20, 30)
        sg.drawString("CURRENT SMOOTHED", panel + 20, 30)
        sg.dispose()
        return side
    }

    private fun directionCounts(f: NoiseFields, h: Hydrology): Array<DoubleArray> {
        val n = f.size
        val counts = Array(3) { DoubleArray(8) }
        for (nextIndex in h.downstream.indices) {
            val next = h.downstream[nextIndex]
            if (next < 0) continue
            val dx = next % n - nextIndex % n
            val dy = next / n - nextIndex / n
            counts[0][TerrainResearchGeometry.directionIndex(dx, dy)]++
        }
        h.riverPaths.forEach { path ->
            for (i in 0 until path.lastIndex) {
                val a = path[i]
                val b = path[i + 1]
                counts[1][TerrainResearchGeometry.directionIndex(b % n - a % n, b / n - a / n)]++
            }
            val pts = RiverGeometryResolver.smooth(path, h, tilePixels = 1, stepsPerSegment = 8)
            for (i in 0 until pts.lastIndex) {
                counts[2][TerrainResearchGeometry.directionIndex((pts[i + 1].x - pts[i].x).toDouble(), (pts[i + 1].y - pts[i].y).toDouble())]++
            }
        }
        return counts
    }

    private fun directionHistogramImage(f: NoiseFields, h: Hydrology): BufferedImage {
        val hist = BufferedImage(760, 400, BufferedImage.TYPE_INT_RGB)
        val hg = hist.createGraphics()
        hg.color = java.awt.Color.WHITE
        hg.fillRect(0, 0, hist.width, hist.height)
        hg.color = java.awt.Color.DARK_GRAY
        hg.drawString("Direction counts: D8, raw paths, smoothed geometry", 20, 24)
        val counts = directionCounts(f, h)
        val colors = listOf(java.awt.Color(35, 135, 190), java.awt.Color(70, 165, 85), java.awt.Color(235, 135, 45))
        val maxCount = counts.flatMap { it.toList() }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        for (i in 0..7) drawHistogramGroup(hg, counts, colors, maxCount, i)
        drawHistogramLegend(hg, colors)
        hg.dispose()
        return hist
    }

    private fun drawHistogramGroup(
        g: java.awt.Graphics2D,
        counts: Array<DoubleArray>,
        colors: List<java.awt.Color>,
        maxCount: Double,
        i: Int
    ) {
        val center = 35 + i * 88
        for (series in 0..2) {
            val height = (counts[series][i] / maxCount * 280).toInt()
            g.color = colors[series]
            g.fillRect(center + series * 15, 320 - height, 13, height)
        }
        g.color = java.awt.Color.DARK_GRAY
        g.drawString(TerrainResearchCommon.DIRECTIONS[i], center, 340)
    }

    private fun drawHistogramLegend(g: java.awt.Graphics2D, colors: List<java.awt.Color>) {
        listOf("D8 cells", "Raw paths", "Smoothed").forEachIndexed { idx, label ->
            g.color = colors[idx]
            g.fillRect(30 + idx * 120, 370, 12, 12)
            g.color = java.awt.Color.DARK_GRAY
            g.drawString(label, 48 + idx * 120, 381)
        }
    }

    private fun renderPairedCharts(dir: File, paired: String, windowRows: List<String>) {
        val pairedFields = TerrainResearchReport.pairedDiagnosticFields(paired)
        val rawRouteSinuosity = pairedFields.getValue("raw_route_sinuosity").toDoubleOrNull()
        val smoothRouteSinuosity = pairedFields.getValue("smoothed_route_sinuosity").toDoubleOrNull()
        renderMetricChart(
            File(dir, "river-sinuosity-comparison.png"),
            "Paired whole-route sinuosity (ratio; mean across routes)",
            listOf("RAW D8" to rawRouteSinuosity, "Smoothed" to smoothRouteSinuosity)
        )
        renderMetricChart(
            File(dir, "river-sinuosity-windows.png"),
            "Descriptive window sinuosity (unitless; mean of complete windows)",
            windowChartValues(windowRows)
        )
        renderMetricChart(
            File(dir, "river-self-intersections.png"),
            "Self-intersections (total strict crossings across routes; count)",
            listOf(
                "RAW D8" to pairedFields.getValue("raw_self_intersections").toDoubleOrNull(),
                "Smoothed" to pairedFields.getValue("smoothed_self_intersections").toDoubleOrNull()
            )
        )
    }

    private fun windowChartValues(windowRows: List<String>): List<Pair<String, Double?>> {
        val windowHeader = "schema_version,seed,river_id,mode,window_length_m,path_length_m,straight_distance_m,sinuosity,mean_directed_slope_m_per_m,total_elevation_variation_m_per_m,mean_accumulated_runoff_m3_per_year".split(',')
        val parsedWindows = windowRows.map { windowHeader.zip(TerrainResearchCommon.parseCsv(it)).toMap() }
        return listOf(5_000, 10_000, 20_000).flatMap { window ->
            listOf("RAW_D8_GEOMETRY", "CURRENT_SMOOTHED_GEOMETRY").map { mode ->
                val selected = parsedWindows.filter { it["mode"] == mode && it["window_length_m"]?.toDoubleOrNull() == window.toDouble() }
                    .mapNotNull { it["sinuosity"]?.toDoubleOrNull()?.takeIf(Double::isFinite) }
                "${window / 1000} km ${if (mode == "RAW_D8_GEOMETRY") "RAW" else "smooth"}" to selected.takeIf { it.isNotEmpty() }?.average()
            }
        }
    }

    fun renderMetricChart(file: File, title: String, values: List<Pair<String, Double?>>) {
        val image = BufferedImage(760, 390, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.color = java.awt.Color.WHITE
        g.fillRect(0, 0, image.width, image.height)
        g.color = java.awt.Color.DARK_GRAY
        g.drawString(title, 20, 24)
        val maxValue = values.mapNotNull { it.second }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        values.forEachIndexed { index, (label, value) ->
            drawMetricBar(g, index, label, value, maxValue, values.size)
        }
        g.dispose()
        file.parentFile?.mkdirs()
        ImageIO.write(image, "png", file)
    }

    private fun drawMetricBar(g: java.awt.Graphics2D, index: Int, label: String, value: Double?, maxValue: Double, count: Int) {
        val x = 35 + index * (700 / max(1, count))
        val height = ((value ?: 0.0) / maxValue * 280).toInt()
        g.color = if (index % 2 == 0) java.awt.Color(30, 130, 190) else java.awt.Color(235, 135, 45)
        g.fillRect(x, 330 - height, 34, height)
        g.color = java.awt.Color.DARK_GRAY
        g.drawString(label, x, 352)
        g.drawString(value?.let { String.format(Locale.ROOT, "%.3f", it) } ?: "n/a", x, 315 - height)
    }
}
