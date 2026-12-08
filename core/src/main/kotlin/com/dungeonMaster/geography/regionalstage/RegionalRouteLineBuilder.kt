package com.dungeonMaster.geography.regionalstage

/** Preserves the generator's ordered integer line used to test direct L1 route embeddings. */
internal object RegionalRouteLineBuilder {
    fun childLine(start: Int, end: Int, width: Int): IntArray {
        var x = start % width
        var y = start / width
        val x1 = end % width
        val y1 = end / width
        val dx = kotlin.math.abs(x1 - x)
        val sx = if (x < x1) 1 else -1
        val dy = -kotlin.math.abs(y1 - y)
        val sy = if (y < y1) 1 else -1
        var error = dx + dy
        val path = mutableListOf(start)
        while (x != x1 || y != y1) {
            val twice = 2 * error
            if (twice >= dy) {
                error += dy
                x += sx
            }
            if (twice <= dx) {
                error += dx
                y += sy
            }
            path += y * width + x
        }
        return path.toIntArray()
    }
}
