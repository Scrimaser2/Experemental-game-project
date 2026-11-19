package com.dungeonMaster.generation

import kotlin.math.max
import kotlin.math.min

internal data class RiverPoint(val x: Float, val y: Float, val radius: Float)

/** Subtile river centerline interpolation; flow-cell topology and junction anchors are unchanged. */
internal object RiverGeometryResolver {
    fun smooth(path: IntArray, hydrology: Hydrology, tilePixels: Int = 32, stepsPerSegment: Int = 8): List<RiverPoint> {
        if (path.size < 2) return emptyList()
        require(stepsPerSegment >= 1)
        val size = hydrology.gridSize
        val points = ArrayList<RiverPoint>(path.size * stepsPerSegment)
        fun cellPoint(index: Int) = (index % size + 0.5f) to (index / size + 0.5f)
        for (segment in 0 until path.lastIndex) {
            val cell0 = path[(segment - 1).coerceAtLeast(0)]
            val cell1 = path[segment]
            val cell2 = path[segment + 1]
            val cell3 = path[(segment + 2).coerceAtMost(path.lastIndex)]
            val (x0, y0) = cellPoint(cell0)
            val (x1, y1) = cellPoint(cell1)
            val (x2, y2) = cellPoint(cell2)
            val (x3, y3) = cellPoint(cell3)
            val radius1 = RiverWidthResolver.radiusPixels(hydrology.accumulation[cell1], hydrology.riverThreshold)
            val radius2 = RiverWidthResolver.radiusPixels(hydrology.accumulation[cell2], hydrology.riverThreshold)
            for (step in 0 until stepsPerSegment) {
                val t = step.toFloat() / stepsPerSegment
                val t2 = t * t; val t3 = t2 * t
                fun curve(a: Float, b: Float, c: Float, d: Float): Float = 0.5f * (
                    2f * b + (-a + c) * t + (2f * a - 5f * b + 4f * c - d) * t2 +
                        (-a + 3f * b - 3f * c + d) * t3
                    )
                // Catmull-Rom can overshoot sharp D8 corners; keep each sample in a narrow segment corridor.
                val x = curve(x0, x1, x2, x3).coerceIn(min(x1, x2) - 0.12f, max(x1, x2) + 0.12f)
                val y = curve(y0, y1, y2, y3).coerceIn(min(y1, y2) - 0.12f, max(y1, y2) + 0.12f)
                points += RiverPoint(x * tilePixels, y * tilePixels, radius1 + (radius2 - radius1) * t)
            }
        }
        val end = path.last()
        val (endX, endY) = cellPoint(end)
        points += RiverPoint(endX * tilePixels, endY * tilePixels,
            RiverWidthResolver.radiusPixels(hydrology.accumulation[end], hydrology.riverThreshold))
        return points
    }
}
