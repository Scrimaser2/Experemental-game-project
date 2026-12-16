package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.FractionalFlow
import com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.util.zip.GZIPInputStream
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.ln

internal data class TerrainFlowDiagnosticTarget(val out: File, val seed: Long, val terrain: String)

internal data class TerrainFlowDiagnosticInputs(
    val fields: NoiseFields,
    val d8Graph: FractionalFlowGraph,
    val dinfGraph: FractionalFlowGraph,
    val d8Accum: DoubleArray,
    val dinfAccum: DoubleArray,
    val referenceDinfAccum: DoubleArray?
)

internal class TerrainFlowDiagnosticContext(val dir: File, val inputs: TerrainFlowDiagnosticInputs)

/** Diagnostic PNG rendering for the TerrainFlowResearch experiment. */
internal object TerrainFlowResearchDiagnostics {
    private const val SIZE = 175

    fun renderDiagnostics(target: TerrainFlowDiagnosticTarget, inputs: TerrainFlowDiagnosticInputs) {
        val dir = File(target.out, "diagnostics/seed-${target.seed}/${if (target.terrain == "VALUE_PRODUCTION") "terrain-a" else "terrain-e"}")
        dir.mkdirs()
        val context = TerrainFlowDiagnosticContext(dir, inputs)
        renderHeightAndDirections(context)
        renderAccumulationAndDifferences(context)
        TerrainFlowResearchLabeledDiagnostics.renderLabeledMaps(context)
    }

    fun writeImage(dir: File, name: String, pixel: (Int) -> Int) {
        val img = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB)
        for (i in 0 until SIZE * SIZE) img.setRGB(i % SIZE, i / SIZE, pixel(i))
        ImageIO.write(img, "png", File(dir, name))
    }

    fun writeLabeledImage(dir: File, name: String, title: String, units: String, legend: String, pixel: (Int) -> Int) {
        val img = BufferedImage(SIZE * 2, SIZE + 42, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, img.width, img.height)
        g.color = Color.BLACK; g.font = java.awt.Font("SansSerif", java.awt.Font.PLAIN, 10)
        g.drawString(title.take(62), 4, 13); g.drawString("$units · $legend".take(72), 4, SIZE + 36)
        val xOffset = (img.width - SIZE) / 2
        for (i in 0 until SIZE * SIZE) img.setRGB(i % SIZE + xOffset, i / SIZE + 18, pixel(i))
        g.dispose(); ImageIO.write(img, "png", File(dir, name))
    }

    private fun renderHeightAndDirections(context: TerrainFlowDiagnosticContext) {
        val fields = context.inputs.fields
        val minH = fields.height.minOf { row -> row.minOrNull() ?: 0f }
        val maxH = fields.height.maxOf { row -> row.maxOrNull() ?: 1f }
        writeImage(context.dir, "heightmap.png") { i ->
            val value = fields.height[i / SIZE][i % SIZE]
            val gray = (((value - minH) / (maxH - minH).coerceAtLeast(1e-9f)) * 255).toInt().coerceIn(0, 255)
            Color(gray, gray, gray).rgb
        }
        writeImage(context.dir, "d8-directions.png") { i -> directionPixel(context.inputs.d8Graph, i) }
        writeImage(context.dir, "dinf-directions.png") { i -> directionPixel(context.inputs.dinfGraph, i) }
    }

    private fun directionPixel(graph: FractionalFlowGraph, i: Int): Int {
        val f = graph.byCell[i]
        return when {
            f?.directionRadians != null -> Color.HSBtoRGB((f.directionRadians / (2 * PI)).toFloat(), .9f, .95f)
            f?.terminal == FractionalFlow.Terminal.MAP_EXIT -> Color(15, 35, 100).rgb
            else -> Color.BLACK.rgb
        }
    }

    private fun renderAccumulationAndDifferences(context: TerrainFlowDiagnosticContext) {
        val d8Accum = context.inputs.d8Accum
        val dinfAccum = context.inputs.dinfAccum
        val commonMax = maxOf(d8Accum.maxOrNull() ?: 0.0, dinfAccum.maxOrNull() ?: 0.0)
        val logMax = ln(1.0 + commonMax)
        writeImage(context.dir, "d8-accumulation.png") { i -> accumulationPixel(d8Accum[i], logMax) }
        writeImage(context.dir, "dinf-accumulation.png") { i -> accumulationPixel(dinfAccum[i], logMax) }
        val differences = DoubleArray(d8Accum.size) { ln(1.0 + dinfAccum[it].coerceAtLeast(0.0)) - ln(1.0 + d8Accum[it].coerceAtLeast(0.0)) }
        val diffMax = differences.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-12)
        writeImage(context.dir, "accumulation-difference.png") { i -> differencePixel(differences[i], diffMax) }
        writeImage(context.dir, "fractional-splits.png") { i -> splitPixel(context.inputs.dinfGraph, i) }
    }

    fun accumulationPixel(value: Double, logMax: Double): Int {
        val t = if (logMax > 0) (ln(1.0 + value.coerceAtLeast(0.0)) / logMax).toFloat().coerceIn(0f, 1f) else 0f
        return if (t == 0f) Color.BLACK.rgb else Color.HSBtoRGB(.68f * (1f - t), 1f, .15f + .85f * t)
    }

    private fun differencePixel(value: Double, diffMax: Double): Int {
        val v = (value / diffMax).coerceIn(-1.0, 1.0)
        return if (v >= 0) Color((255 * v).toInt(), (255 * (1 - v)).toInt(), 0).rgb
        else Color(0, (255 * (1 + v)).toInt(), (255 * -v).toInt()).rgb
    }

    private fun splitPixel(graph: FractionalFlowGraph, i: Int): Int {
        val f = graph.byCell[i]
        return if (f?.receiverA != null && f.receiverB != null && f.weightA > 0 && f.weightB > 0) Color(255, 128, 0).rgb else Color.BLACK.rgb
    }

    fun loadReferenceDinfAccumulations(seeds: Set<Long>): Map<Pair<Long, String>, DoubleArray> {
        val file = File(TerrainFlowResearchSupport.repoRoot(), "core/build/terrain-research/flow-phase-2c-full/flow-accumulation.csv.gz")
        if (!file.isFile || seeds.isEmpty()) return emptyMap()
        val wanted = setOf("VALUE_PRODUCTION", "SIMPLEX_PRODUCTION_CALIBRATED")
        val result = HashMap<Pair<Long, String>, DoubleArray>()
        val found = HashMap<Pair<Long, String>, Int>()
        for (seed in seeds) for (terrain in wanted) {
            val k = seed to terrain; result[k] = DoubleArray(SIZE * SIZE); found[k] = 0
        }
        readReferenceAccumulations(file, result, found)
        return result.filterKeys { found[it] == SIZE * SIZE }
    }

    private fun readReferenceAccumulations(
        file: File, result: HashMap<Pair<Long, String>, DoubleArray>, found: HashMap<Pair<Long, String>, Int>
    ) {
        GZIPInputStream(file.inputStream()).bufferedReader().useLines { lines ->
            val it = lines.iterator(); if (it.hasNext()) it.next()
            while (it.hasNext()) {
                val p = it.next().split(',')
                if (p.size >= 6 && p[3] == "DINF") processReferenceLine(p, result, found)
            }
        }
    }

    private fun processReferenceLine(
        p: List<String>, result: HashMap<Pair<Long, String>, DoubleArray>, found: HashMap<Pair<Long, String>, Int>
    ) {
        val key = p[1].toLongOrNull()?.let { s -> s to p[2] }
        val values = key?.let(result::get)
        if (key != null && values != null && found.getValue(key) < values.size) {
            values[p[4].toInt()] = p[5].toDouble(); found[key] = found.getValue(key) + 1
        }
    }
}
