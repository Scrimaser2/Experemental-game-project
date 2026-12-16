package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.Phase2FGridOps.flattenToSet
import kotlin.math.hypot
import kotlin.math.roundToInt

internal object Phase2FRouteMath {
    fun chooseAnchors(mask: BooleanArray): Pair<Phase2FSpatial.Point, Phase2FSpatial.Point> {
        val ids = largestLandComponent(mask)
        if (ids.size < 2) return Phase2FSpatial.Point(75_000.0, 175_000.0) to Phase2FSpatial.Point(275_000.0, 175_000.0)
        val start = ids.minBy { hypot((it % 70 + .5) * 5_000.0 - 75_000.0, (it / 70 + .5) * 5_000.0 - 175_000.0) }
        val goal = ids.maxBy { hypot((it % 70 + .5) * 5_000.0 - (start % 70 + .5) * 5_000.0, (it / 70 + .5) * 5_000.0 - (start / 70 + .5) * 5_000.0) }
        return Phase2FSpatial.Point((start % 70 + .5) * 5_000.0, (start / 70 + .5) * 5_000.0) to
            Phase2FSpatial.Point((goal % 70 + .5) * 5_000.0, (goal / 70 + .5) * 5_000.0)
    }

    fun largestLandComponent(mask: BooleanArray): List<Int> {
        val seen = BooleanArray(4900)
        var best = emptyList<Int>()
        for (i in mask.indices) if (mask[i] && !seen[i]) {
            val group = collectLandComponent(mask, seen, i)
            if (group.size > best.size) best = group
        }
        return best
    }

    private fun collectLandComponent(mask: BooleanArray, seen: BooleanArray, start: Int): MutableList<Int> {
        val dx = intArrayOf(-1, 1, 0, 0)
        val dy = intArrayOf(0, 0, -1, 1)
        val group = mutableListOf<Int>()
        val q = ArrayDeque<Int>()
        q += start
        seen[start] = true
        while (q.isNotEmpty()) {
            val u = q.removeFirst()
            group += u
            val x = u % 70
            val y = u / 70
            expandLandNeighbors(mask, seen, q, x, y, dx, dy)
        }
        return group
    }

    private fun expandLandNeighbors(mask: BooleanArray, seen: BooleanArray, q: ArrayDeque<Int>, x: Int, y: Int, dx: IntArray, dy: IntArray) {
        for (k in 0..3) {
            val nx = x + dx[k]
            val ny = y + dy[k]
            if (nx in 0..69 && ny in 0..69) {
                val v = ny * 70 + nx
                if (mask[v] && !seen[v]) {
                    seen[v] = true
                    q += v
                }
            }
        }
    }

    fun coarseId(p: Phase2FSpatial.Point): Int {
        val x = (p.x / 5_000).toInt().coerceIn(0, 69)
        val y = (p.y / 5_000).toInt().coerceIn(0, 69)
        return y * 70 + x
    }

    private data class RouteCell(val elevation: Double, val land: Boolean, val river: Boolean, val biome: Int)

    fun routeGrid(
        land: Array<BooleanArray>,
        elev: DoubleArray,
        river: Array<BooleanArray>,
        biome: List<List<Biome>>,
        lakeCells: List<Set<Int>>
    ): Phase2FRouteGrid {
        val lakes = Phase2FGridOps.rasterize(lakeCells.flattenToSet())
        val z = DoubleArray(70 * 70)
        val l = BooleanArray(70 * 70)
        val r = BooleanArray(70 * 70)
        val b = IntArray(70 * 70)
        for (cy in 0 until 70) for (cx in 0 until 70) {
            val id = cy * 70 + cx
            val cell = routeCell(cx, cy, land, elev, river, biome, lakes)
            z[id] = cell.elevation
            l[id] = cell.land
            r[id] = cell.river
            b[id] = cell.biome
        }
        return Phase2FRouteGrid(z, l, r, b)
    }

    private fun routeCell(
        cx: Int,
        cy: Int,
        land: Array<BooleanArray>,
        elev: DoubleArray,
        river: Array<BooleanArray>,
        biome: List<List<Biome>>,
        lakes: Array<BooleanArray>
    ): RouteCell {
        val biomeCounts = IntArray(Biome.values().size)
        var landCount = 0
        var riverAny = false
        var sum = 0.0
        for (dy in 0 until 5) for (dx in 0 until 5) {
            val y = cy * 5 + dy
            val x = cx * 5 + dx
            val i = y * PHASE2F_COMMON + x
            if (land[y][x]) landCount++
            if (river[y][x]) riverAny = true
            sum += elev[i]
            biomeCounts[biome[y][x].ordinal]++
        }
        val hasLake = (cy * 5 until cy * 5 + 5).any { yy -> (cx * 5 until cx * 5 + 5).any { xx -> lakes[yy][xx] } }
        return RouteCell(sum / 25, landCount >= 13 && !hasLake, riverAny, biomeCounts.indices.maxBy { biomeCounts[it] })
    }

    private fun routePoints(path: List<Int>): List<Phase2FSpatial.Point> =
        path.map { Phase2FSpatial.Point(((it % 70) + .5) * 5_000.0, ((it / 70) + .5) * 5_000.0) }

    fun routeDeviation(a: List<Int>, b: List<Int>): List<Double> {
        val pa = routePoints(a)
        val pb = routePoints(b)
        val d = (pa.map { Phase2FSpatial.nearestPolylineDistance(it, pb) } + pb.map { Phase2FSpatial.nearestPolylineDistance(it, pa) }).sorted()
        return listOf(d[d.size / 2], d[((d.size - 1) * .95).roundToInt()])
    }

    fun settlementMask(
        land: Array<BooleanArray>,
        slope: DoubleArray,
        elev: DoubleArray,
        fresh: Array<DoubleArray>,
        maxSlope: Double,
        maxRelief: Double,
        maxWater: Double
    ): Array<BooleanArray> {
        val out = Array(PHASE2F_COMMON) { BooleanArray(PHASE2F_COMMON) }
        for (y in 2 until PHASE2F_COMMON - 2) for (x in 2 until PHASE2F_COMMON - 2) {
            val id = y * PHASE2F_COMMON + x
            if (!land[y][x] || slope[id] > maxSlope || fresh[y][x] > maxWater) continue
            out[y][x] = hasSettlementNeighborhood(land, elev, x, y, maxRelief)
        }
        return out
    }

    private fun hasSettlementNeighborhood(land: Array<BooleanArray>, elev: DoubleArray, x: Int, y: Int, maxRelief: Double): Boolean {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        var landNeighbors = 0
        for (dy in -2..2) for (dx in -2..2) {
            val j = (y + dy) * PHASE2F_COMMON + x + dx
            lo = kotlin.math.min(lo, elev[j])
            hi = kotlin.math.max(hi, elev[j])
            if (land[y + dy][x + dx]) landNeighbors++
        }
        return hi - lo <= maxRelief && landNeighbors >= 13
    }

    fun labelRaster(objects: List<Set<Int>>): IntArray {
        val result = IntArray(PHASE2F_COMMON * PHASE2F_COMMON) { -1 }
        objects.forEachIndexed { label, cells -> cells.forEach { result[it] = label } }
        return result
    }
}
