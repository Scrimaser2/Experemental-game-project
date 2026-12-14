package com.dungeonMaster.geography

import java.util.PriorityQueue

/** Deterministic terrain-aware D8 path search constrained to one authoritative destination zone. */
internal object RegionalConstrainedPathSearch {
    private data class PathCell(val cell: Int, val cost: Double, val estimate: Double) : Comparable<PathCell> {
        override fun compareTo(other: PathCell): Int = compareValuesBy(this, other, PathCell::estimate, PathCell::cell)
    }

    fun search(
        start: Int,
        end: Int,
        width: Int,
        height: Int,
        destination: Int,
        destinationByChild: IntArray,
        elevation: DoubleArray,
        terminals: Set<Int>
    ): IntArray? = Search(width, height, start, end, destination, destinationByChild, elevation, terminals).run()

    private class Search(
        private val width: Int,
        private val height: Int,
        private val start: Int,
        private val end: Int,
        private val destination: Int,
        private val destinationByChild: IntArray,
        private val elevation: DoubleArray,
        private val terminals: Set<Int>
    ) {
        private val best = DoubleArray(width * height) { Double.POSITIVE_INFINITY }
        private val previous = IntArray(width * height) { -1 }
        private val open = PriorityQueue<PathCell>()

        fun run(): IntArray? {
            if (destinationByChild[start] != destination || destinationByChild[end] != destination) return null
            best[start] = 0.0
            open += PathCell(start, 0.0, heuristic(start))
            while (open.isNotEmpty()) {
                val current = open.remove()
                if (current.cost != best[current.cell]) continue
                if (current.cell == end) break
                expand(current)
            }
            return reconstruct()
        }

        private fun expand(current: PathCell) {
            val x = current.cell % width
            val y = current.cell / width
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                updatePath(current, ny * width + nx, dx, dy)
            }
        }

        private fun updatePath(current: PathCell, next: Int, dx: Int, dy: Int) {
            if (destinationByChild[next] != destination || (next in terminals && next != end)) return
            val uphill = (elevation[next] - elevation[current.cell]).coerceAtLeast(0.0)
            val terrainPenalty = uphill * 0.05 + kotlin.math.abs(elevation[next] - elevation[current.cell]) * 0.001
            val candidate = current.cost + (if (dx != 0 && dy != 0) kotlin.math.sqrt(2.0) else 1.0) + terrainPenalty
            if (candidate + 1e-12 < best[next]) {
                best[next] = candidate
                previous[next] = current.cell
                open += PathCell(next, candidate, candidate + heuristic(next))
            }
        }

        private fun heuristic(cell: Int): Double =
            maxOf(kotlin.math.abs(cell % width - end % width), kotlin.math.abs(cell / width - end / width)).toDouble()

        private fun reconstruct(): IntArray? {
            if (!best[end].isFinite()) return null
            val path = mutableListOf<Int>()
            var at = end
            while (at >= 0) {
                path += at
                if (at == start) break
                at = previous[at]
            }
            if (path.last() != start) return null
            return path.asReversed().toIntArray()
        }
    }
}
