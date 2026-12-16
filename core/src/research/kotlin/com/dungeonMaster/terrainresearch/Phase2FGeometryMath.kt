package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object Phase2FGeometryMath {
    fun slopes(v: DoubleArray): DoubleArray {
        val result = DoubleArray(PHASE2F_COMMON * PHASE2F_COMMON) { Double.NaN }
        for (y in 1 until PHASE2F_COMMON - 1) for (x in 1 until PHASE2F_COMMON - 1) {
            val gx = (v[y * PHASE2F_COMMON + x + 1] - v[y * PHASE2F_COMMON + x - 1]) / 2000.0
            val gy = (v[(y + 1) * PHASE2F_COMMON + x] - v[(y - 1) * PHASE2F_COMMON + x]) / 2000.0
            result[y * PHASE2F_COMMON + x] = atan(hypot(gx, gy)) * 180 / PI
        }
        return result.filter(Double::isFinite).toDoubleArray()
    }

    fun slopeField(elev: DoubleArray): DoubleArray {
        val s = DoubleArray(PHASE2F_COMMON * PHASE2F_COMMON) { Double.POSITIVE_INFINITY }
        for (y in 1 until PHASE2F_COMMON - 1) for (x in 1 until PHASE2F_COMMON - 1) {
            val gx = (elev[y * PHASE2F_COMMON + x + 1] - elev[y * PHASE2F_COMMON + x - 1]) / 2000.0
            val gy = (elev[(y + 1) * PHASE2F_COMMON + x] - elev[(y - 1) * PHASE2F_COMMON + x]) / 2000.0
            s[y * PHASE2F_COMMON + x] = atan(hypot(gx, gy)) * 180 / PI
        }
        return s
    }

    private fun sortedQuantile(values: DoubleArray, p: Double): Double {
        val sorted = values.sortedArray()
        return sorted[((sorted.size - 1) * p).roundToInt()]
    }

    fun quantiles(a: DoubleArray, b: DoubleArray): List<Double> = listOf(
        sortedQuantile(a, .05), sortedQuantile(a, .5), sortedQuantile(a, .95),
        sortedQuantile(b, .05), sortedQuantile(b, .5), sortedQuantile(b, .95)
    )

    fun slopeQuantiles(a: DoubleArray, b: DoubleArray): List<Double> =
        quantiles(slopes(a), slopes(b)).let { listOf(it[1], it[2], it[4], it[5]) }

    /** Two-pass 8-neighbour chamfer distance with physical 1km cell spacing. */
    fun distanceTransform(feature: Array<BooleanArray>): Array<DoubleArray> {
        val d = Array(PHASE2F_COMMON) { y -> DoubleArray(PHASE2F_COMMON) { x -> if (feature[y][x]) 0.0 else Double.POSITIVE_INFINITY } }
        val diag = 1000.0 * sqrt(2.0)
        for (y in 0 until PHASE2F_COMMON) for (x in 0 until PHASE2F_COMMON) {
            d[y][x] = forwardRelaxation(d, x, y, diag)
        }
        backwardDistancePass(d, diag)
        return d
    }

    private fun forwardRelaxation(d: Array<DoubleArray>, x: Int, y: Int, diag: Double): Double {
        var v = d[y][x]
        if (x > 0) v = min(v, d[y][x - 1] + 1000)
        if (y > 0) v = min(v, d[y - 1][x] + 1000)
        if (x > 0 && y > 0) v = min(v, d[y - 1][x - 1] + diag)
        if (x + 1 < PHASE2F_COMMON && y > 0) v = min(v, d[y - 1][x + 1] + diag)
        return v
    }

    private fun backwardDistancePass(d: Array<DoubleArray>, diag: Double) {
        for (y in PHASE2F_COMMON - 1 downTo 0) for (x in PHASE2F_COMMON - 1 downTo 0) {
            d[y][x] = backwardRelaxation(d, x, y, diag)
        }
    }

    private fun backwardRelaxation(d: Array<DoubleArray>, x: Int, y: Int, diag: Double): Double {
        var v = d[y][x]
        if (x + 1 < PHASE2F_COMMON) v = min(v, d[y][x + 1] + 1000)
        if (y + 1 < PHASE2F_COMMON) v = min(v, d[y + 1][x] + 1000)
        if (x + 1 < PHASE2F_COMMON && y + 1 < PHASE2F_COMMON) v = min(v, d[y + 1][x + 1] + diag)
        if (x > 0 && y + 1 < PHASE2F_COMMON) v = min(v, d[y + 1][x - 1] + diag)
        return v
    }

    fun boundary(mask: Array<BooleanArray>): Array<BooleanArray> = Array(PHASE2F_COMMON) { y ->
        BooleanArray(PHASE2F_COMMON) { x ->
            mask[y][x] && ((x == 0 || !mask[y][x - 1]) || (x == PHASE2F_COMMON - 1 || !mask[y][x + 1]) ||
                (y == 0 || !mask[y - 1][x]) || (y == PHASE2F_COMMON - 1 || !mask[y + 1][x]))
        }
    }

    fun symmetricDistances(a: Array<BooleanArray>, b: Array<BooleanArray>, da: Array<DoubleArray>, db: Array<DoubleArray>): List<Double> {
        val v = mutableListOf<Double>()
        for (y in 0 until PHASE2F_COMMON) for (x in 0 until PHASE2F_COMMON) {
            if (a[y][x]) v += db[y][x]
            if (b[y][x]) v += da[y][x]
        }
        val z = v.filter(Double::isFinite).sorted()
        return listOf(z.getOrNull((z.size * .5).toInt()) ?: Double.NaN, z.getOrNull((z.size * .95).toInt()) ?: Double.NaN)
    }

    private fun distanceCoverage(mask: Array<BooleanArray>, dist: Array<DoubleArray>, radius: Double): Double {
        val total = Phase2FGridOps.count(mask)
        if (total == 0) return 0.0
        var hit = 0
        for (y in 0 until PHASE2F_COMMON) for (x in 0 until PHASE2F_COMMON) if (mask[y][x] && dist[y][x] <= radius) hit++
        return hit.toDouble() / total
    }

    private fun pairedDistanceQuantiles(a: Array<BooleanArray>, b: Array<BooleanArray>, da: Array<DoubleArray>, db: Array<DoubleArray>): List<Double> {
        val values = mutableListOf<Double>()
        for (y in 0 until PHASE2F_COMMON) for (x in 0 until PHASE2F_COMMON) {
            if (a[y][x]) values += db[y][x]
            if (b[y][x]) values += da[y][x]
        }
        val valid = values.filter(Double::isFinite).sorted()
        val q50 = valid.getOrNull(((valid.size - 1) * .5).roundToInt()) ?: Double.NaN
        val q95 = valid.getOrNull(((valid.size - 1) * .95).roundToInt()) ?: Double.NaN
        return listOf(q50, q95)
    }

    fun toleranceStats(a: Array<BooleanArray>, b: Array<BooleanArray>): List<Double> {
        val da = distanceTransform(a)
        val db = distanceTransform(b)
        val n = Phase2FGridOps.count(a)
        val m = Phase2FGridOps.count(b)
        if (n == 0 && m == 0) return listOf(1.0, 1.0, 1.0, 0.0, 0.0)
        val overlapStats = listOf(1_000.0, 2_000.0, 4_000.0).map {
            (distanceCoverage(a, db, it) + distanceCoverage(b, da, it)) / 2.0
        }
        return overlapStats + pairedDistanceQuantiles(a, b, da, db)
    }
}
