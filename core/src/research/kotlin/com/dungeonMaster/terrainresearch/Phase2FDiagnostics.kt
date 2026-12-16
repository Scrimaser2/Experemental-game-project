package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.Phase2FGridOps.flattenToSet
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

internal data class DiagnosticInputs(
    val out: File,
    val seed: Long,
    val detail: TerrainDetailMode,
    val a: Int,
    val b: Int,
    val landMask: Pair<Array<BooleanArray>, Array<BooleanArray>>,
    val elevations: Pair<DoubleArray, DoubleArray>,
    val biomeMap: Pair<List<List<Biome>>, List<List<Biome>>>,
    val labeledLakes: Pair<Phase2FLabeledObjects, Phase2FLabeledObjects>,
    val labeledCatchments: Pair<Phase2FLabeledObjects, Phase2FLabeledObjects>,
    val rivers: Pair<Array<BooleanArray>, Array<BooleanArray>>,
    val slopeA: DoubleArray,
    val slopeB: DoubleArray,
    val freshA: Array<DoubleArray>,
    val freshB: Array<DoubleArray>
)

internal object Phase2FDiagnostics {
    private const val COMMON = PHASE2F_COMMON
    private val palette = intArrayOf(0x17324D, 0x3D6C82, 0xA6C7B1, 0xD6C49A, 0x74A95C, 0x2F704E, 0xD3B44E, 0x777D83, 0xE8F0F2, 0x648A7A, 0xA09A69)

    fun writeDiagnostics(inputs: DiagnosticInputs) {
        val dir = File(inputs.out, "diagnostics/seed-${inputs.seed}/${inputs.detail.name.lowercase()}/r${inputs.a}-r${inputs.b}").apply { mkdirs() }
        writeAllImages(dir, inputs)
    }

    private fun writeAllImages(dir: File, i: DiagnosticInputs) {
        val image = imageWriter(dir)
        writeElevationImages(image, i)
        writeOverlayImages(image, i)
        writeAnalysisImages(image, dir, i)
    }

    private fun imageWriter(dir: File): (String, (Int, Int) -> Int) -> Unit = { name, pixel ->
        val img = BufferedImage(COMMON, COMMON, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until COMMON) for (x in 0 until COMMON) img.setRGB(x, y, pixel(x, y))
        ImageIO.write(img, "png", File(dir, "$name.png"))
    }

    private fun writeElevationImages(image: (String, (Int, Int) -> Int) -> Unit, i: DiagnosticInputs) {
        image("elevation-a") { x, y -> elevationColor(i.elevations.first[y * COMMON + x]) }
        image("elevation-b") { x, y -> elevationColor(i.elevations.second[y * COMMON + x]) }
        image("elevation-difference") { x, y -> differenceColor(i.elevations.second[y * COMMON + x] - i.elevations.first[y * COMMON + x], 50.0) }
    }

    private fun writeOverlayImages(image: (String, (Int, Int) -> Int) -> Unit, i: DiagnosticInputs) {
        val coastA = Phase2FGeometryMath.boundary(i.landMask.first)
        val coastB = Phase2FGeometryMath.boundary(i.landMask.second)
        val lakesA = Phase2FGridOps.rasterize(i.labeledLakes.first.cells.flattenToSet())
        val lakesB = Phase2FGridOps.rasterize(i.labeledLakes.second.cells.flattenToSet())
        image("land-mask-overlay") { x, y -> landMaskOverlayPixel(i, x, y) }
        image("coastline-overlay") { x, y -> coastlineOverlayPixel(coastA, coastB, x, y) }
        image("biome-agreement") { x, y -> biomeAgreementPixel(i, x, y) }
        image("lakes-overlay") { x, y -> lakesOverlayPixel(lakesA, lakesB, x, y) }
        val catchLabelsA = Phase2FRouteMath.labelRaster(i.labeledCatchments.first.cells)
        val catchLabelsB = Phase2FRouteMath.labelRaster(i.labeledCatchments.second.cells)
        image("catchments-a") { x, y -> labelColor(catchLabelsA[y * COMMON + x]) }
        image("catchments-b") { x, y -> labelColor(catchLabelsB[y * COMMON + x]) }
        image("rivers-overlay") { x, y -> riversOverlayPixel(i, x, y) }
    }

    private fun landMaskOverlayPixel(i: DiagnosticInputs, x: Int, y: Int): Int = when {
        i.landMask.first[y][x] && i.landMask.second[y][x] -> Color.WHITE.rgb
        i.landMask.first[y][x] -> Color(220, 70, 60).rgb
        i.landMask.second[y][x] -> Color(40, 150, 220).rgb
        else -> Color(20, 35, 55).rgb
    }

    private fun coastlineOverlayPixel(coastA: Array<BooleanArray>, coastB: Array<BooleanArray>, x: Int, y: Int): Int = when {
        coastA[y][x] && coastB[y][x] -> Color.WHITE.rgb
        coastA[y][x] -> Color.RED.rgb
        coastB[y][x] -> Color.CYAN.rgb
        else -> Color(22, 38, 50).rgb
    }

    private fun biomeAgreementPixel(i: DiagnosticInputs, x: Int, y: Int): Int =
        if (i.biomeMap.first[y][x] == i.biomeMap.second[y][x]) palette[i.biomeMap.first[y][x].ordinal] or (0xFF shl 24) else Color.MAGENTA.rgb

    private fun lakesOverlayPixel(lakesA: Array<BooleanArray>, lakesB: Array<BooleanArray>, x: Int, y: Int): Int = when {
        lakesA[y][x] && lakesB[y][x] -> Color.WHITE.rgb
        lakesA[y][x] -> Color(30, 120, 240).rgb
        lakesB[y][x] -> Color(245, 145, 25).rgb
        else -> Color(18, 30, 44).rgb
    }

    private fun riversOverlayPixel(i: DiagnosticInputs, x: Int, y: Int): Int = when {
        i.rivers.first[y][x] && i.rivers.second[y][x] -> Color.WHITE.rgb
        i.rivers.first[y][x] -> Color(245, 70, 40).rgb
        i.rivers.second[y][x] -> Color(40, 170, 255).rgb
        else -> Color(18, 30, 44).rgb
    }

    private fun writeAnalysisImages(image: (String, (Int, Int) -> Int) -> Unit, dir: File, i: DiagnosticInputs) {
        val rdA = Phase2FGeometryMath.distanceTransform(i.rivers.first)
        val rdB = Phase2FGeometryMath.distanceTransform(i.rivers.second)
        image("river-network-displacement") { x, y -> differenceColor(rdB[y][x] - rdA[y][x], 4_000.0) }
        image("walkability") { x, y -> walkabilityPixel(i, x, y) }
        val settleA = Phase2FRouteMath.settlementMask(i.landMask.first, i.slopeA, i.elevations.first, i.freshA, 5.0, 100.0, 3_000.0)
        val settleB = Phase2FRouteMath.settlementMask(i.landMask.second, i.slopeB, i.elevations.second, i.freshB, 5.0, 100.0, 3_000.0)
        image("settlement-candidates") { x, y -> settlementPixel(settleA, settleB, x, y) }
        cropImage(File(dir, "local-elevation-difference.png"), 135, 135, 80, 80) { x, y ->
            differenceColor(i.elevations.second[(y + 135) * COMMON + x + 135] - i.elevations.first[(y + 135) * COMMON + x + 135], 50.0)
        }
        cropImage(File(dir, "local-rivers-overlay.png"), 135, 135, 80, 80) { x, y ->
            val xx = x + 135
            val yy = y + 135
            when {
                i.rivers.first[yy][xx] && i.rivers.second[yy][xx] -> Color.WHITE.rgb
                i.rivers.first[yy][xx] -> Color.RED.rgb
                i.rivers.second[yy][xx] -> Color.CYAN.rgb
                else -> Color(18, 30, 44).rgb
            }
        }
    }

    private fun walkabilityPixel(i: DiagnosticInputs, x: Int, y: Int): Int {
        val idx = y * COMMON + x
        val aa = i.landMask.first[y][x] && i.slopeA[idx] <= 25
        val bb = i.landMask.second[y][x] && i.slopeB[idx] <= 25
        return when {
            aa && bb -> Color(90, 210, 110).rgb
            aa -> Color(230, 155, 40).rgb
            bb -> Color(45, 150, 220).rgb
            else -> Color(25, 35, 44).rgb
        }
    }

    private fun settlementPixel(settleA: Array<BooleanArray>, settleB: Array<BooleanArray>, x: Int, y: Int): Int = when {
        settleA[y][x] && settleB[y][x] -> Color.WHITE.rgb
        settleA[y][x] -> Color(30, 190, 110).rgb
        settleB[y][x] -> Color(40, 130, 240).rgb
        else -> Color(20, 32, 44).rgb
    }

    internal data class RouteMapRequest(
        val out: File,
        val seed: Long,
        val detail: TerrainDetailMode,
        val a: Int,
        val b: Int,
        val pathA: List<Int>,
        val pathB: List<Int>,
        val riverA: BooleanArray,
        val riverB: BooleanArray
    )

    fun writeRouteMap(request: RouteMapRequest) {
        val dir = File(request.out, "diagnostics/seed-${request.seed}/${request.detail.name.lowercase()}/r${request.a}-r${request.b}").apply { mkdirs() }
        val img = BufferedImage(COMMON, COMMON, BufferedImage.TYPE_INT_RGB)
        val crossings = BufferedImage(COMMON, COMMON, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until COMMON) for (x in 0 until COMMON) {
            img.setRGB(x, y, Color(18, 30, 44).rgb)
            crossings.setRGB(x, y, Color(18, 30, 44).rgb)
        }
        RouteMapPainter(img, crossings).apply {
            paint(request.pathA, Color(240, 75, 55), request.riverA)
            paint(request.pathB, Color(45, 155, 245), request.riverB)
            ImageIO.write(img, "png", File(dir, "traversal-routes.png"))
            paintCrossings(request.pathA, Color(245, 130, 35), request.riverA)
            paintCrossings(request.pathB, Color(35, 180, 245), request.riverB)
            ImageIO.write(crossings, "png", File(dir, "potential-river-crossings.png"))
        }
    }

    private class RouteMapPainter(private val img: BufferedImage, private val crossings: BufferedImage) {
        fun paint(path: List<Int>, color: Color, river: BooleanArray) {
            for (id in path) {
                val cx = id % 70
                val cy = id / 70
                for (y in cy * 5 until cy * 5 + 5) for (x in cx * 5 until cx * 5 + 5)
                    img.setRGB(x, y, if (river[id]) Color.WHITE.rgb else color.rgb)
            }
        }

        fun paintCrossings(path: List<Int>, color: Color, river: BooleanArray) {
            for (id in path) if (river[id]) {
                val cx = id % 70
                val cy = id / 70
                for (y in cy * 5 until cy * 5 + 5) for (x in cx * 5 until cx * 5 + 5)
                    crossings.setRGB(x, y, color.rgb)
            }
        }
    }

    private fun elevationColor(m: Double): Int {
        val t = (m / 3500).coerceIn(0.0, 1.0)
        return Color((40 + 190 * t).toInt(), (85 + 120 * t).toInt(), (150 - 105 * t).toInt()).rgb
    }

    private fun differenceColor(v: Double, scale: Double): Int {
        val t = (kotlin.math.abs(v) / scale).coerceIn(0.0, 1.0)
        return if (v >= 0) Color(255, (255 * (1 - t)).toInt(), (255 * (1 - t)).toInt()).rgb else Color((255 * (1 - t)).toInt(), (255 * (1 - t)).toInt(), 255).rgb
    }

    private fun cropImage(file: File, x0: Int, y0: Int, w: Int, h: Int, pixel: (Int, Int) -> Int) {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, pixel(x, y))
        ImageIO.write(img, "png", file)
    }

    private fun labelColor(label: Int): Int = if (label < 0) Color(18, 30, 44).rgb else Color((label * 73 + 75) % 230, (label * 131 + 95) % 230, (label * 191 + 110) % 230).rgb
}
