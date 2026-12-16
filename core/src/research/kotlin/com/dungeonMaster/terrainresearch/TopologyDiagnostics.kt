package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.log10

private data class TopologyPanelLayout(val ox: Int, val oy: Int, val extent: Int, val panel: Int)

private data class TopologyPanelGeometry(
    val layout: TopologyPanelLayout,
    val size: Int,
    val zoom: Boolean,
    val cellPx: Double,
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int
) {
    fun screenX(x: Int): Int = if (zoom) layout.ox + ((x - minX) * cellPx).toInt() else layout.ox + (x * cellPx).toInt()
    fun screenY(y: Int): Int = if (zoom) layout.oy + ((y - minY) * cellPx).toInt() else layout.oy + (y * cellPx).toInt()
    fun contains(cell: Int): Boolean = cell % size in minX..maxX && cell / size in minY..maxY
}

/** Diagnostic map composition for audited terminal endpoints; geometry and draw order are preserved verbatim. */
internal object TopologyDiagnostics {
    fun renderDiagnostics(out: File, context: TopologyReplayContext, diagnostic: TopologyDiagnostic) {
        val diagnosticDir = File(out, "diagnostics").apply { mkdirs() }
        val key = "seed-${context.seed}-r${context.n}-${context.detail.name.lowercase()}"
        writeTopologyMap(diagnosticDir, key, context, diagnostic)
        writeComparisonMap(diagnosticDir, key, context, diagnostic)
    }

    private fun writeTopologyMap(diagnosticDir: File, key: String, context: TopologyReplayContext, diagnostic: TopologyDiagnostic) {
        val map = BufferedImage(1120, 1120, BufferedImage.TYPE_INT_RGB)
        val g = map.createGraphics()
        initialiseGraphics(g, map.width, map.height)
        val panels = listOf("Original elevation", "Priority-Flood filled elevation", "Log flow accumulation", "Endpoint neighborhood (25 × 25 cells)")
        val panelX = intArrayOf(24, 568, 24, 568)
        val panelY = intArrayOf(54, 54, 598, 598)
        val panelSize = 520
        for (p in 0..3) {
            g.color = Color.WHITE
            g.font = Font("SansSerif", Font.BOLD, 16)
            g.drawString(panels[p], panelX[p], panelY[p] - 12)
            drawDiagnosticPanel(g, TopologyPanelLayout(panelX[p], panelY[p], panelSize, p), context, diagnostic)
        }
        g.dispose()
        ImageIO.write(map, "png", File(diagnosticDir, "$key-topology.png"))
    }

    private fun writeComparisonMap(diagnosticDir: File, key: String, context: TopologyReplayContext, diagnostic: TopologyDiagnostic) {
        val comparison = BufferedImage(1120, 590, BufferedImage.TYPE_INT_RGB)
        val cg = comparison.createGraphics()
        initialiseGraphics(cg, comparison.width, comparison.height)
        cg.color = Color.WHITE
        cg.font = Font("SansSerif", Font.BOLD, 18)
        cg.drawString("Phase 2D diagnostic label: terminal", 24, 34)
        cg.drawString("Phase 2E evidence-based label: ${diagnostic.endpointClass}", 568, 34)
        drawDiagnosticPanel(cg, TopologyPanelLayout(24, 52, 520, 3), context, diagnostic, beforeFix = true)
        drawDiagnosticPanel(cg, TopologyPanelLayout(568, 52, 520, 3), context, diagnostic, beforeFix = false)
        cg.dispose()
        ImageIO.write(comparison, "png", File(diagnosticDir, "$key-before-after.png"))
    }

    private fun initialiseGraphics(g: Graphics2D, width: Int, height: Int) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(20, 24, 30)
        g.fillRect(0, 0, width, height)
    }

    private fun panelGeometry(layout: TopologyPanelLayout, context: TopologyReplayContext, diagnostic: TopologyDiagnostic): TopologyPanelGeometry {
        val size = context.n
        val px = diagnostic.endpoint % size
        val py = diagnostic.endpoint / size
        val zoom = layout.panel == 3
        val radius = 12
        val cellPx = if (zoom) layout.extent.toDouble() / (radius * 2 + 1) else layout.extent.toDouble() / size
        val minX = if (zoom) (px - radius).coerceAtLeast(0) else 0
        val maxX = if (zoom) (px + radius).coerceAtMost(size - 1) else size - 1
        val minY = if (zoom) (py - radius).coerceAtLeast(0) else 0
        val maxY = if (zoom) (py + radius).coerceAtMost(size - 1) else size - 1
        return TopologyPanelGeometry(layout, size, zoom, cellPx, minX, maxX, minY, maxY)
    }

    private fun drawDiagnosticPanel(
        g: Graphics2D,
        layout: TopologyPanelLayout,
        context: TopologyReplayContext,
        diagnostic: TopologyDiagnostic,
        beforeFix: Boolean = false
    ) {
        val geometry = panelGeometry(layout, context, diagnostic)
        drawTerrainPixels(g, geometry, layout.panel, context)
        g.color = Color.WHITE
        g.stroke = BasicStroke(if (geometry.zoom) 3f else 1.5f)
        drawPolyline(g, diagnostic.riverPath, geometry)
        g.color = Color.YELLOW
        g.stroke = BasicStroke(if (geometry.zoom) 3f else 2f)
        drawPolyline(g, diagnostic.downstreamTrace, geometry)
        drawMarkers(g, geometry, context, diagnostic, beforeFix)
        g.color = Color.WHITE
        g.stroke = BasicStroke(1f)
        g.drawRect(layout.ox, layout.oy, layout.extent, layout.extent)
        if (geometry.zoom) {
            g.font = Font("SansSerif", Font.PLAIN, 12)
            g.drawString("river (blue/white) • trace (yellow) • lake edge (cyan) • outlet (magenta)", layout.ox, layout.oy + layout.extent + 18)
        }
    }

    private fun drawTerrainPixels(g: Graphics2D, geometry: TopologyPanelGeometry, panel: Int, context: TopologyReplayContext) {
        val h = context.h
        val fields = context.fields
        val size = geometry.size
        val logMax = log10((h.accumulation.maxOrNull() ?: 1f).toDouble().coerceAtLeast(1.0))
        for (y in geometry.minY..geometry.maxY) for (x in geometry.minX..geometry.maxX) {
            val i = y * size + x
            val height = panelHeight(panel, context, i, x, y, logMax)
            g.color = cellColor(panel, fields.landMask[y][x], height)
            val x0 = geometry.screenX(x)
            val y0 = geometry.screenY(y)
            val x1 = geometry.screenX(x + 1)
            val y1 = geometry.screenY(y + 1)
            g.fillRect(x0, y0, (x1 - x0 + 1).coerceAtLeast(1), (y1 - y0 + 1).coerceAtLeast(1))
            if (h.lakeIds[i] >= 0 && isLakeEdge(h, size, x, y, i)) {
                g.color = Color(35, 220, 230)
                g.drawRect(x0, y0, (x1 - x0).coerceAtLeast(1), (y1 - y0).coerceAtLeast(1))
            }
            if (h.riverMask[i]) {
                g.color = Color(25, 100, 255)
                g.fillRect(x0, y0, (x1 - x0 + 1).coerceAtLeast(1), (y1 - y0 + 1).coerceAtLeast(1))
            }
        }
    }

    private fun panelHeight(panel: Int, context: TopologyReplayContext, i: Int, x: Int, y: Int, logMax: Double): Double {
        val h = context.h
        return when (panel) {
            0, 3 -> context.fields.height[y][x].toDouble()
            1 -> h.filledHeight[i].toDouble()
            else -> log10(h.accumulation[i].toDouble().coerceAtLeast(1.0)) / logMax
        }.coerceIn(0.0, 1.0)
    }

    private fun cellColor(panel: Int, land: Boolean, height: Double): Color {
        if (!land) return Color(24, 52, 100)
        return when (panel) {
            2 -> Color((20 + 220 * height).toInt(), (10 + 80 * height).toInt(), (30 + 30 * (1 - height)).toInt())
            else -> Color((55 + 150 * height).toInt(), (75 + 105 * height).toInt(), (42 + 70 * height).toInt())
        }
    }

    private fun isLakeEdge(h: Hydrology, size: Int, x: Int, y: Int, i: Int): Boolean {
        if (x == 0 || y == 0 || x == size - 1 || y == size - 1) return true
        val id = h.lakeIds[i]
        return h.lakeIds[i - 1] != id || h.lakeIds[i + 1] != id || h.lakeIds[i - size] != id || h.lakeIds[i + size] != id
    }

    private fun drawPolyline(g: Graphics2D, path: IntArray, geometry: TopologyPanelGeometry) {
        for (j in 0 until path.lastIndex) {
            val a = path[j]
            val b = path[j + 1]
            if (!geometry.contains(a) || !geometry.contains(b)) continue
            val ax = (geometry.screenX(a % geometry.size) + geometry.cellPx / 2).toInt()
            val ay = (geometry.screenY(a / geometry.size) + geometry.cellPx / 2).toInt()
            val bx = (geometry.screenX(b % geometry.size) + geometry.cellPx / 2).toInt()
            val by = (geometry.screenY(b / geometry.size) + geometry.cellPx / 2).toInt()
            g.drawLine(ax, ay, bx, by)
        }
    }

    private fun drawMarkers(
        g: Graphics2D,
        geometry: TopologyPanelGeometry,
        context: TopologyReplayContext,
        diagnostic: TopologyDiagnostic,
        beforeFix: Boolean
    ) {
        val h = context.h
        val size = geometry.size
        val endpoint = diagnostic.endpoint
        val lakeId = h.lakeIds.getOrNull(h.downstream[endpoint].takeIf { it in h.lakeIds.indices } ?: -1) ?: -1
        val lake = h.lakes.firstOrNull { it.id == lakeId }
        val spill = lake?.outletCell ?: -1
        if (spill in h.downstream.indices && geometry.contains(spill)) {
            g.color = Color.MAGENTA
            val sx = geometry.screenX(spill % size)
            val sy = geometry.screenY(spill / size)
            g.fillOval(sx, sy, (geometry.cellPx * 1.5).toInt().coerceAtLeast(5), (geometry.cellPx * 1.5).toInt().coerceAtLeast(5))
        }
        if (geometry.contains(endpoint)) {
            g.color = if (beforeFix) Color.RED else Color.GREEN
            val x = geometry.screenX(endpoint % size)
            val y = geometry.screenY(endpoint / size)
            val d = (geometry.cellPx * 2.2).toInt().coerceAtLeast(9)
            g.drawOval(x - d / 2, y - d / 2, d, d)
        }
    }
}
