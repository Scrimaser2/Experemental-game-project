package com.dungeonMaster

/** Paints river, forest, mountain and snow-cap feature masks. */
internal object TerrainAtlasFeatureTiles {
    private data class RiverEdge(val bit: Int, val x: Int, val y: Int, val inwardX: Int, val inwardY: Int)

    private val RIVER_EDGES = listOf(
        RiverEdge(1, 8, 0, 0, 1), RiverEdge(2, 15, 8, -1, 0),
        RiverEdge(4, 8, 15, 0, -1), RiverEdge(8, 0, 8, 1, 0)
    )

    fun featureTile(canvas: AtlasCanvas, row: Int, mask: Int, kind: String) {
        val ox = mask * LOGICAL_TILE
        val oy = row * LOGICAL_TILE
        canvas.setClip(mask, row)
        when (kind) {
            "river", "river_medium", "river_wide" -> riverFeature(canvas, ox, oy, mask, kind)
            "forest" -> forestFeature(canvas, ox, oy, mask)
            "mountain" -> mountainFeature(canvas, ox, oy, mask)
            "snowcap" -> snowcapFeature(canvas, ox, oy, mask)
        }
    }

    private fun riverFeature(canvas: AtlasCanvas, ox: Int, oy: Int, mask: Int, kind: String) {
        val channelWidth = when (kind) { "river_medium" -> 5; "river_wide" -> 7; else -> 3 }
        val innerWidth = channelWidth + 2
        val bankWidth = channelWidth + 4
        val edges = RIVER_EDGES.filter { mask and it.bit != 0 }
        val paths = riverPaths(edges)
        if (paths.isEmpty()) canvas.circle(ox + 8, oy + 8, 2, Rgb(43, 125, 146))
        for (path in paths) {
            strokePath(canvas, path, ox, oy, Rgb(111, 97, 72), bankWidth)
            strokePath(canvas, path, ox, oy, Rgb(47, 107, 117), innerWidth)
            strokePath(canvas, path, ox, oy, Rgb(43, 125, 146), channelWidth)
            path.filterIndexed { index, _ -> index % 3 == 1 }.forEach { (x, y) ->
                canvas.pixel(ox + x, oy + y - 1, Rgb(116, 188, 188))
            }
        }
        canvas.circle(ox + 8, oy + 8, 2, Rgb(43, 125, 146))
    }

    private fun riverPaths(edges: List<RiverEdge>): List<List<Pair<Int, Int>>> = when {
        edges.size == 2 && (edges[0].bit xor edges[1].bit) in setOf(5, 10) ->
            listOf(listOf(8 to 8, edges[0].x to edges[0].y), listOf(8 to 8, edges[1].x to edges[1].y))
        edges.size == 2 -> listOf(curvedRiverPath(edges[0], edges[1]))
        else -> edges.map { listOf(8 to 8, it.x to it.y) }
    }

    private fun forestFeature(canvas: AtlasCanvas, ox: Int, oy: Int, mask: Int) {
        val points = mutableListOf(Triple(4, 6, 0), Triple(12, 11, 1), Triple(9, 4, 2))
        if (mask and 1 != 0) points += Triple(8, 5, 2)
        if (mask and 2 != 0) points += Triple(11, 8, 0)
        if (mask and 4 != 0) points += Triple(8, 11, 1)
        if (mask and 8 != 0) points += Triple(5, 8, 2)
        points.forEach { (x, y, variant) -> pine(canvas, ox + x, oy + y, variant) }
    }

    private fun mountainFeature(canvas: AtlasCanvas, ox: Int, oy: Int, mask: Int) {
        val centers = mutableListOf(8 to 8)
        if (mask and 1 != 0) centers += 8 to 6
        if (mask and 2 != 0) centers += 10 to 8
        if (mask and 4 != 0) centers += 8 to 10
        if (mask and 8 != 0) centers += 6 to 8
        centers.forEachIndexed { index, (x, y) ->
            canvas.line(ox + x - 5, oy + y + 4, ox + x, oy + y - 5, Rgb(57, 68, 68), 3)
            canvas.line(ox + x, oy + y - 5, ox + x + 5, oy + y + 4, Rgb(144, 141, 118), 3)
            canvas.line(ox + x - 2, oy + y - 1, ox + x, oy + y - 3, Rgb(219, 224, 210), 2)
            canvas.line(ox + x + 1, oy + y, ox + x + 3, oy + y + 2, Rgb(171, 165, 137), 2)
            if (index % 2 == 1) canvas.pixel(ox + x + 2, oy + y + 2, Rgb(172, 167, 140))
        }
    }

    private fun snowcapFeature(canvas: AtlasCanvas, ox: Int, oy: Int, mask: Int) {
        val centers = mutableListOf(8 to 7)
        if (mask and 1 != 0) centers += 4 to 12
        if (mask and 2 != 0) centers += 12 to 12
        centers.forEach { (x, y) ->
            canvas.line(ox + x - 3, oy + y, ox + x, oy + y - 3, Rgb(231, 238, 221), 2)
            canvas.line(ox + x, oy + y - 3, ox + x + 3, oy + y, Rgb(194, 215, 211), 2)
        }
    }

    private fun pine(canvas: AtlasCanvas, x: Int, y: Int, variant: Int) {
        val dark = Rgb(28, 67, 48)
        val mid = Rgb(37 + variant * 2, 86 + variant * 2, 54)
        val light = Rgb(75, 127 + variant, 69)
        canvas.line(x, y - 5, x, y + 5, Rgb(82, 64, 43))
        canvas.line(x, y - 5, x - 4, y + 1, dark, 2)
        canvas.line(x, y - 5, x + 4, y + 1, dark, 2)
        canvas.line(x, y - 3, x - 3, y + 3, mid, 2)
        canvas.line(x, y - 3, x + 3, y + 3, mid, 2)
        canvas.line(x, y, x - 3, y + 4, light, 2)
        canvas.pixel(x - 1, y - 3, Rgb(95, 147, 77))
        canvas.pixel(x + 1, y + 1, Rgb(31, 75, 49))
    }

    private fun curvedRiverPath(from: RiverEdge, to: RiverEdge): List<Pair<Int, Int>> {
        val p0x = from.x.toFloat()
        val p0y = from.y.toFloat()
        val p1x = p0x + from.inwardX * 5f
        val p1y = p0y + from.inwardY * 5f
        val p3x = to.x.toFloat()
        val p3y = to.y.toFloat()
        val p2x = p3x + to.inwardX * 5f
        val p2y = p3y + to.inwardY * 5f
        return (0..16).map { step ->
            val t = step / 16f
            val inverse = 1f - t
            val x = inverse * inverse * inverse * p0x + 3f * inverse * inverse * t * p1x +
                3f * inverse * t * t * p2x + t * t * t * p3x
            val y = inverse * inverse * inverse * p0y + 3f * inverse * inverse * t * p1y +
                3f * inverse * t * t * p2y + t * t * t * p3y
            x.toInt() to y.toInt()
        }.distinct()
    }

    private fun strokePath(canvas: AtlasCanvas, path: List<Pair<Int, Int>>, offsetX: Int, offsetY: Int, color: Rgb, width: Int) {
        path.zipWithNext().forEach { (from, to) ->
            canvas.line(offsetX + from.first, offsetY + from.second, offsetX + to.first, offsetY + to.second, color, width)
        }
    }
}
