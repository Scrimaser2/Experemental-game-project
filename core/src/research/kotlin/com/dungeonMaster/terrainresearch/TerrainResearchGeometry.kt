package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import com.dungeonMaster.terrain.*
import java.util.ArrayDeque
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Pure river-graph and route-geometry helpers used by the terrain baseline collector. */
internal object TerrainResearchGeometry {

    private class StrahlerState(
        val downstream: IntArray,
        val included: BooleanArray
    ) {
        val indegree = IntArray(downstream.size)
        val maxUp = IntArray(downstream.size)
        val maxCount = IntArray(downstream.size)
        val order = IntArray(downstream.size)
        val queue = ArrayDeque<Int>()

        fun initialize() {
            downstream.indices.filter { included[it] }.forEach {
                val n = downstream[it]
                if (n >= 0 && included[n]) indegree[n]++
            }
            downstream.indices.filter { included[it] && indegree[it] == 0 }.forEach(queue::addLast)
        }

        fun process(): Int {
            var visited = 0
            while (queue.isNotEmpty()) {
                val cell = queue.removeFirst()
                visited++
                updateOrder(cell)
                propagate(cell)
            }
            return visited
        }

        private fun updateOrder(cell: Int) {
            order[cell] = if (maxUp[cell] == 0) 1 else maxUp[cell] + if (maxCount[cell] >= 2) 1 else 0
        }

        private fun propagate(cell: Int) {
            val next = downstream[cell]
            if (next < 0 || !included[next]) return
            val current = order[cell]
            if (current > maxUp[next]) {
                maxUp[next] = current
                maxCount[next] = 1
            } else if (current == maxUp[next]) {
                maxCount[next]++
            }
            if (--indegree[next] == 0) queue.addLast(next)
        }
    }

    internal fun strahlerOrders(
        downstream: IntArray,
        included: BooleanArray = BooleanArray(downstream.size) { true }
    ): IntArray {
        require(downstream.size == included.size)
        val state = StrahlerState(downstream, included)
        state.initialize()
        val visited = state.process()
        require(visited == included.count { it }) {
            "Drainage graph contains a cycle (${included.count { it } - visited} included cells unresolved)"
        }
        return state.order
    }

    internal fun strahlerOrders(h: Hydrology) = strahlerOrders(h.downstream, h.riverMask)

    internal fun screenAngleDegrees(dx: Double, dy: Double): Double {
        require(dx != 0.0 || dy != 0.0)
        return (Math.toDegrees(atan2(dy, dx)) + 360.0) % 360.0
    }

    internal fun directionIndex(dx: Double, dy: Double, continuous: Boolean = false): Int =
        (floor((screenAngleDegrees(dx, dy) + 22.5) / 45.0).toInt() % 8)

    internal fun directionIndex(dx: Int, dy: Int) = directionIndex(dx.toDouble(), dy.toDouble())

    internal fun geometryEdgeIndex(segmentIndex: Int, pointCount: Int, pathPointCount: Int): Int {
        require(pathPointCount >= 2) { "At least two source D8 points are required" }
        val sourceEdges = pathPointCount - 1
        val geometrySegments = pointCount - 1
        require(geometrySegments > 0 && geometrySegments % sourceEdges == 0) {
            "Geometry points cannot be mapped evenly to source D8 edges"
        }
        require(segmentIndex in 0 until geometrySegments)
        val subdivisions = geometrySegments / sourceEdges
        return (segmentIndex / subdivisions).coerceAtMost(sourceEdges - 1)
    }

    internal fun routeSinuosity(points: List<Pair<Double, Double>>): Double? {
        if (points.size < 2) return null
        val length = (0 until points.lastIndex).sumOf { i ->
            hypot(points[i + 1].first - points[i].first, points[i + 1].second - points[i].second)
        }
        val chord = hypot(points.last().first - points.first().first, points.last().second - points.first().second)
        return (length / chord).takeIf { chord > 1e-12 && it.isFinite() }
    }

    /** Samples are (start distance, end distance, value); partial overlaps contribute by covered length. */
    internal fun lengthWeightedMean(
        segments: List<Triple<Double, Double, Double>>,
        start: Double,
        end: Double
    ): Double? {
        val windowLength = end - start
        if (!windowLength.isFinite() || windowLength <= 0.0) return null
        var weightedTotal = 0.0
        var coveredLength = 0.0
        segments.forEach { (segmentStart, segmentEnd, value) ->
            if (!segmentStart.isFinite() || !segmentEnd.isFinite() || !value.isFinite() || segmentEnd <= segmentStart) {
                return@forEach
            }
            val overlap = min(end, segmentEnd) - max(start, segmentStart)
            if (overlap > 0.0) {
                weightedTotal += value * overlap
                coveredLength += overlap
            }
        }
        if (coveredLength + 1e-8 < windowLength || coveredLength - windowLength > 1e-8) return null
        return weightedTotal / coveredLength
    }

    internal fun countSelfIntersections(points: List<Pair<Double, Double>>): Int {
        if (points.size < 4) return 0
        val buckets = HashMap<Long, MutableList<Int>>()
        val seen = HashSet<Long>()
        var hits = 0
        for (i in 0 until points.lastIndex) {
            val range = segmentRange(points[i], points[i + 1])
            hits += crossingsForSegment(points, i, range, buckets, seen)
            registerSegment(buckets, range, i)
        }
        return hits
    }

    private data class BucketRange(val minX: Int, val maxX: Int, val minY: Int, val maxY: Int)

    private fun bucketKey(x: Int, y: Int) = ((x.toLong()) shl 32) xor (y.toLong() and 0xffffffffL)

    private fun segmentRange(a: Pair<Double, Double>, b: Pair<Double, Double>): BucketRange = BucketRange(
        minX = floor(min(a.first, b.first) * 4).toInt(),
        maxX = floor(max(a.first, b.first) * 4).toInt(),
        minY = floor(min(a.second, b.second) * 4).toInt(),
        maxY = floor(max(a.second, b.second) * 4).toInt()
    )

    private fun candidatesFor(buckets: HashMap<Long, MutableList<Int>>, range: BucketRange): HashSet<Int> {
        val candidates = HashSet<Int>()
        for (x in range.minX..range.maxX) {
            for (y in range.minY..range.maxY) {
                buckets[bucketKey(x, y)]?.let { candidates.addAll(it) }
            }
        }
        return candidates
    }

    private fun registerSegment(buckets: HashMap<Long, MutableList<Int>>, range: BucketRange, segment: Int) {
        for (x in range.minX..range.maxX) {
            for (y in range.minY..range.maxY) {
                buckets.getOrPut(bucketKey(x, y)) { mutableListOf() } += segment
            }
        }
    }

    private fun crossingsForSegment(
        points: List<Pair<Double, Double>>,
        index: Int,
        range: BucketRange,
        buckets: HashMap<Long, MutableList<Int>>,
        seen: HashSet<Long>
    ): Int {
        var hits = 0
        val a = points[index]
        val b = points[index + 1]
        for (j in candidatesFor(buckets, range)) {
            if (j >= index - 1) continue
            val pair = (j.toLong() shl 32) or (index.toLong() and 0xffffffffL)
            if (seen.add(pair) && segmentsCross(points[j], points[j + 1], a, b)) hits++
        }
        return hits
    }

    private fun segmentsCross(
        a: Pair<Double, Double>,
        b: Pair<Double, Double>,
        c: Pair<Double, Double>,
        d: Pair<Double, Double>
    ): Boolean {
        val x = orient(a, b, c)
        val y = orient(a, b, d)
        val z = orient(c, d, a)
        val w = orient(c, d, b)
        val scale =
            maxOf(1.0, hypot(b.first - a.first, b.second - a.second), hypot(d.first - c.first, d.second - c.second))
        val eps = 1e-12 * scale * scale
        return (x > eps && y < -eps || x < -eps && y > eps) && (z > eps && w < -eps || z < -eps && w > eps)
    }

    private fun orient(p: Pair<Double, Double>, q: Pair<Double, Double>, r: Pair<Double, Double>) =
        (q.first - p.first) * (r.second - p.second) - (q.second - p.second) * (r.first - p.first)
}
