package com.dungeonMaster

import java.util.Random

/** Paints shore, blend and foam transition masks between adjacent biomes. */
internal object TerrainAtlasTransitionTiles {
    private val BITS = intArrayOf(1, 2, 4, 8)

    fun transitionTile(canvas: AtlasCanvas, row: Int, mask: Int, colors: List<Rgb>, width: Int, kind: String) {
        val ox = mask * LOGICAL_TILE
        val oy = row * LOGICAL_TILE
        val random = atlasRandomFor(row, mask)
        canvas.setClip(mask, row)
        for (bit in BITS) {
            if (mask and bit == 0) continue
            for (position in 0 until LOGICAL_TILE) {
                val depth = transitionDepth(row, mask, width, position)
                for (d in 0 until depth) {
                    paintTransitionDepth(canvas, kind, colors, row, mask, position, d, bit, ox, oy, width, random)
                }
                if (kind == "shore" && position % 3 == 0) paintShoreDarkening(canvas, bit, position, ox, oy, width)
            }
        }
    }

    private fun transitionDepth(row: Int, mask: Int, width: Int, position: Int): Int = maxOf(
        2,
        width + (if ((position + mask) % 4 == 0) 1 else 0) - (if ((position + row) % 7 == 0) 1 else 0)
    )

    private fun paintTransitionDepth(
        canvas: AtlasCanvas,
        kind: String,
        colors: List<Rgb>,
        row: Int,
        mask: Int,
        position: Int,
        d: Int,
        bit: Int,
        ox: Int,
        oy: Int,
        width: Int,
        random: Random
    ) {
        val (baseX, baseY) = edgePoint(bit, position, ox, oy)
        val (x, y) = offsetFromEdge(bit, d, baseX, baseY)
        if (kind == "foam") {
            val color = if (d == 0) colors.first() else colors[1 + (position + d) % (colors.size - 1)]
            if (d == 0 || random.nextFloat() < 0.72f) canvas.pixel(x, y, color)
        } else if (random.nextFloat() < if (d < width - 1) 0.96f else 0.78f) {
            canvas.pixel(x, y, colors[(position + d / 2 + mask) % colors.size])
        }
    }

    private fun paintShoreDarkening(canvas: AtlasCanvas, bit: Int, position: Int, ox: Int, oy: Int, width: Int) {
        val (baseX, baseY) = edgePoint(bit, position, ox, oy)
        for (d in width until width + 2) {
            val (x, y) = offsetFromEdge(bit, d, baseX, baseY)
            canvas.pixel(x, y, Rgb(102, 91, 67))
        }
    }

    private fun edgePoint(bit: Int, position: Int, ox: Int, oy: Int): Pair<Int, Int> = when (bit) {
        1 -> ox + position to oy
        2 -> ox + 15 to oy + position
        4 -> ox + position to oy + 15
        else -> ox to oy + position
    }

    private fun offsetFromEdge(bit: Int, distance: Int, x: Int, y: Int): Pair<Int, Int> = when (bit) {
        1 -> x to y + distance
        2 -> x - distance to y
        4 -> x to y - distance
        else -> x + distance to y
    }
}
