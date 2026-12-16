package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import com.dungeonMaster.terrain.*
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Per-seed terrain metrics and terrain distributions for the baseline collector. */
internal object TerrainResearchMeasurement {

    internal data class Row(
        val seed: Long,
        val heightMin: Double,
        val heightMax: Double,
        val heightMean: Double,
        val heightMedian: Double,
        val heightStd: Double,
        val landFraction: Double,
        val slopeMean: Double,
        val slopeMedian: Double,
        val slopeMax: Double,
        val autocorr1: Double,
        val landCells: Int,
        val basins: Int,
        val lakes: Int,
        val flowing: Int,
        val endorheic: Int,
        val cascade: Int,
        val landError: Double,
        val rivers: Int,
        val riverCells: Int,
        val totalNanos: Long,
        val directions: LongArray
    ) {
        val hydroCsv
            get() = listOf(
                TerrainResearchCommon.RESULT_SCHEMA,
                seed,
                landCells,
                basins,
                lakes,
                flowing,
                endorheic,
                cascade,
                landError,
                rivers,
                riverCells
            ).joinToString(",")
    }

    private class Accum {
        val heights = ArrayList<Double>()
        var land = 0
        var slopeSum = 0.0
        var slopeMax = 0.0
        val slopes = ArrayList<Double>()
        val dirs = LongArray(8)
        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumYY = 0.0
        var sumXY = 0.0
        var count = 0
    }

    private data class DistributionRequest(
        val seed: Long,
        val name: String,
        val unit: String,
        val values: List<Double>
    )

    fun measure(seed: Long, f: NoiseFields, h: Hydrology, t: Map<String, Long>, total: Long): Row {
        val n = f.size
        val accum = Accum()
        for (y in 0 until n) {
            for (x in 0 until n) {
                accumulateTerrain(accum, f, h, n, x, y)
                accumulateDirection(accum, h, n, x, y)
            }
        }
        accum.heights.sort()
        accum.slopes.sort()
        val mean = accum.heights.average()
        val std = sqrt(accum.heights.sumOf { (it - mean).pow(2) } / accum.heights.size)
        val riverCells = h.riverMask.count { it }
        return Row(
            seed,
            accum.heights.first(),
            accum.heights.last(),
            mean,
            TerrainResearchCommon.q(accum.heights, .5),
            std,
            accum.land.toDouble() / (n * n),
            accum.slopeSum / accum.slopes.size,
            TerrainResearchCommon.q(accum.slopes, .5),
            accum.slopeMax,
            autocorrValue(accum),
            accum.land,
            h.basins.size,
            h.lakes.size,
            h.lakes.count { !it.endorheic },
            h.lakes.count { it.endorheic },
            h.cascadeTransfers.size,
            h.landConservationErrorM3PerYear,
            h.riverPaths.size,
            riverCells,
            total,
            accum.dirs
        )
    }

    private fun accumulateTerrain(accum: Accum, f: NoiseFields, h: Hydrology, n: Int, x: Int, y: Int) {
        val z = f.height[y][x].toDouble()
        accum.heights += z
        if (f.landMask[y][x]) accum.land++
        if (x < n - 1 && y < n - 1 && f.landMask[y][x]) {
            val dzdx = (f.height[y][x + 1] - f.height[y][x]) * h.elevationRangeMeters / TerrainResearchCommon.CELL_METERS
            val dzdy = (f.height[y + 1][x] - f.height[y][x]) * h.elevationRangeMeters / TerrainResearchCommon.CELL_METERS
            val s = hypot(dzdx, dzdy)
            accum.slopes += s
            accum.slopeSum += s
            accum.slopeMax = max(accum.slopeMax, s)
            val a = z
            val b = f.height[y][x + 1].toDouble()
            accum.sumX += a
            accum.sumY += b
            accum.sumXX += a * a
            accum.sumYY += b * b
            accum.sumXY += a * b
            accum.count++
        }
    }

    private fun accumulateDirection(accum: Accum, h: Hydrology, n: Int, x: Int, y: Int) {
        val next = h.downstream[y * n + x]
        if (next < 0) return
        val dx = next % n - x
        val dy = next / n - y
        accum.dirs[directionStepIndex(dx, dy)]++
    }

    private fun directionStepIndex(dx: Int, dy: Int): Int {
        val sx = dx.sign()
        val sy = dy.sign()
        return DIRECTION_INDEX[(sy + 1) * 3 + (sx + 1)]
    }

    private fun Int.sign(): Int = when {
        this > 0 -> 1
        this < 0 -> -1
        else -> 0
    }

    // Lookup over (dy,dx) sign pairs, index (dy+1)*3+(dx+1); matches the original when-chain exactly.
    private val DIRECTION_INDEX = intArrayOf(
        5, 6, 7,
        4, 7, 0,
        3, 2, 1
    )

    private fun autocorrValue(accum: Accum): Double {
        val cov = accum.sumXY - accum.sumX * accum.sumY / accum.count
        val var0 = accum.sumXX - accum.sumX * accum.sumX / accum.count
        val var1 = accum.sumYY - accum.sumY * accum.sumY / accum.count
        return if (var0 * var1 <= 0.0) 0.0 else cov / sqrt(var0 * var1)
    }

    fun terrainDistributions(seed: Long, f: NoiseFields, h: Hydrology): List<String> {
        val heights = f.height.flatMap { row -> row.map { it.toDouble() } }.sorted()
        val slopes = collectSlopes(f, h).sorted()
        return listOf(
            distributionLine(DistributionRequest(seed, "height", "normalized", heights)),
            distributionLine(DistributionRequest(seed, "slope", "m_per_m", slopes))
        )
    }

    private fun collectSlopes(f: NoiseFields, h: Hydrology): List<Double> {
        val slopes = mutableListOf<Double>()
        val n = f.size
        for (y in 0 until n - 1) {
            for (x in 0 until n - 1) {
                if (!f.landMask[y][x]) continue
                val gx = (f.height[y][x + 1] - f.height[y][x]) * h.elevationRangeMeters / TerrainResearchCommon.CELL_METERS
                val gy = (f.height[y + 1][x] - f.height[y][x]) * h.elevationRangeMeters / TerrainResearchCommon.CELL_METERS
                slopes += hypot(gx, gy)
            }
        }
        return slopes
    }

    private fun distributionLine(request: DistributionRequest): String {
        val v = request.values
        val mean = v.average()
        val flat: Any = if (request.name == "slope") v.count { it < .01 }.toDouble() / v.size else ""
        val steep: Any = if (request.name == "slope") v.count { it >= .05 }.toDouble() / v.size else ""
        return listOf(
            TerrainResearchCommon.RESULT_SCHEMA,
            request.seed,
            request.name,
            request.unit,
            TerrainResearchCommon.q(v, .05),
            TerrainResearchCommon.q(v, .25),
            TerrainResearchCommon.q(v, .5),
            TerrainResearchCommon.q(v, .75),
            TerrainResearchCommon.q(v, .95),
            mean,
            v.last(),
            flat,
            steep
        ).joinToString(",")
    }
}
