package com.dungeonMaster

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import java.util.Random

internal const val TILE = 32
internal const val LOGICAL_TILE = 16
internal const val PIXEL_SCALE = TILE / LOGICAL_TILE
internal const val COLUMNS = 16
internal const val ROWS = 27

internal fun atlasRandomFor(row: Int, col: Int) = Random(0xE1D0L + row * 257L + col * 31L)

internal data class Rgb(val r: Int, val g: Int, val b: Int, val a: Int = 255) {
    fun packed(): Int = Color.rgba8888(r / 255f, g / 255f, b / 255f, a / 255f)
}

/**
 * Per-run drawing surface owning the atlas pixmap and its logical clip window.
 * Replaces the former global mutable image/clip state while keeping pixel semantics identical.
 */
internal class AtlasCanvas(val image: Pixmap) {
    private var clipLeft = 0
    private var clipTop = 0
    private var clipRight = 0
    private var clipBottom = 0

    fun setClip(col: Int, row: Int) {
        clipLeft = col * LOGICAL_TILE
        clipTop = row * LOGICAL_TILE
        clipRight = clipLeft + LOGICAL_TILE
        clipBottom = clipTop + LOGICAL_TILE
    }

    fun pixel(x: Int, y: Int, color: Rgb) {
        if (x in clipLeft until clipRight && y in clipTop until clipBottom) {
            image.setColor(color.packed())
            image.fillRectangle(x * PIXEL_SCALE, y * PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE)
        }
    }

    fun microPixel(x: Int, y: Int, color: Rgb) {
        val left = clipLeft * PIXEL_SCALE
        val top = clipTop * PIXEL_SCALE
        val right = clipRight * PIXEL_SCALE
        val bottom = clipBottom * PIXEL_SCALE
        if (x in left until right && y in top until bottom) image.drawPixel(x, y, color.packed())
    }

    fun rect(x: Int, y: Int, width: Int, height: Int, color: Rgb) {
        image.setColor(color.packed())
        for (py in y until y + height) for (px in x until x + width) pixel(px, py, color)
    }

    fun circle(cx: Int, cy: Int, radius: Int, color: Rgb) {
        for (y in cy - radius..cy + radius) for (x in cx - radius..cx + radius) {
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) pixel(x, y, color)
        }
    }

    fun line(x0: Int, y0: Int, x1: Int, y1: Int, color: Rgb, width: Int = 1) {
        var x = x0
        var y = y0
        val dx = kotlin.math.abs(x1 - x0)
        val dy = kotlin.math.abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var error = dx - dy
        while (true) {
            val half = width / 2
            rect(x - half, y - half, width, width, color)
            if (x == x1 && y == y1) break
            val twice = error * 2
            if (twice > -dy) { error -= dy; x += sx }
            if (twice < dx) { error += dx; y += sy }
        }
    }

    fun averageColor(first: Int, second: Int): Int {
        val r = (((first ushr 24) and 255) + ((second ushr 24) and 255)) / 2
        val g = (((first ushr 16) and 255) + ((second ushr 16) and 255)) / 2
        val b = (((first ushr 8) and 255) + ((second ushr 8) and 255)) / 2
        val a = ((first and 255) + (second and 255)) / 2
        return (r shl 24) or (g shl 16) or (b shl 8) or a
    }

    /** Blends a narrow border across opposing edges so varied painted samples tile cleanly. */
    fun softenTileEdges(x: Int, y: Int) {
        for (offset in 0 until 4) for (position in 0 until TILE) {
            val left = image.getPixel(x + offset, y + position)
            val right = image.getPixel(x + TILE - 1 - offset, y + position)
            val horizontal = averageColor(left, right)
            image.drawPixel(x + offset, y + position, horizontal)
            image.drawPixel(x + TILE - 1 - offset, y + position, horizontal)

            val top = image.getPixel(x + position, y + offset)
            val bottom = image.getPixel(x + position, y + TILE - 1 - offset)
            val vertical = averageColor(top, bottom)
            image.drawPixel(x + position, y + offset, vertical)
            image.drawPixel(x + position, y + TILE - 1 - offset, vertical)
        }
    }
}
