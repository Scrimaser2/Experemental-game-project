package com.dungeonMaster.generation

import com.badlogic.gdx.graphics.Pixmap
import kotlin.math.floor

/** Tile edge length in pixels shared by the map renderer and its painting passes. */
internal const val TERRAIN_TILE = 32

/**
 * Tile-scale painting passes for biome transition overlays, coastline shelves and
 * material blends. Every pass keeps the original traversal order, priority order
 * and per-pixel arithmetic; the object only separates those responsibilities from
 * the world-level orchestration in [TileResolver].
 */
internal object TerrainTilePainter {
    private data class Direction(val dx: Int, val dy: Int, val bit: Int)
    private val directions = arrayOf(Direction(0, -1, 1), Direction(1, 0, 2), Direction(0, 1, 4), Direction(-1, 0, 8))

    /** Accumulates one bitmask row per neighbour pair, then draws rows 14..22 in ascending order. */
    fun drawTransitions(map: Pixmap, atlas: Pixmap, biomes: Array<Array<Biome>>) {
        val size = biomes.size
        for (y in 0 until size) for (x in 0 until size) {
            val masks = transitionMasks(biomes, x, y)
            for (row in 14..22) if (masks[row] != 0) tile(map, atlas, masks[row], row, x, y)
        }
    }

    private fun transitionMasks(biomes: Array<Array<Biome>>, x: Int, y: Int): IntArray {
        val size = biomes.size
        val current = biomes[y][x]
        val masks = IntArray(23)
        for (direction in directions) {
            val nx = x + direction.dx
            val ny = y + direction.dy
            if (nx !in 0 until size || ny !in 0 until size) continue
            val row = transitionRow(current, biomes[ny][nx])
            if (row >= 0) masks[row] = masks[row] or direction.bit
        }
        return masks
    }

    /**
     * Ordered contact priority. Identical biomes and water pairs are handled by other
     * passes; the first matching category wins for each neighbour.
     */
    private fun transitionRow(current: Biome, other: Biome): Int = when {
        skipsTransition(current, other) -> -1
        involves(current, other, Biome.MOUNTAIN) -> 19
        involves(current, other, Biome.SNOW) -> 20
        involves(current, other, Biome.FOREST) || involves(current, other, Biome.TAIGA) -> 16
        involves(current, other, Biome.DESERT) -> 15
        involves(current, other, Biome.MARSH) -> 17
        else -> 21
    }

    /** Same-biome contacts and water pairs are drawn by the base, shoreline or lake passes. */
    private fun skipsTransition(current: Biome, other: Biome): Boolean =
        // Shore foam is painted only from the land side to avoid a double-width border;
        // the continuous shoreline pass draws coast transitions below.
        current == other || current.water || other.water

    private fun involves(current: Biome, other: Biome, biome: Biome): Boolean = current == biome || other == biome

    /** Rebuilds shore-adjacent tiles per pixel from the interpolated landness field. */
    fun drawCoastlines(
        map: Pixmap,
        atlas: Pixmap,
        fields: NoiseFields,
        biomes: Array<Array<Biome>>,
        variants: Array<IntArray>
    ) {
        val size = fields.size
        for (y in 0 until size) for (x in 0 until size) {
            drawCoastlineTile(map, atlas, fields, biomes, variants, x, y)
        }
    }

    private fun drawCoastlineTile(
        map: Pixmap,
        atlas: Pixmap,
        fields: NoiseFields,
        biomes: Array<Array<Biome>>,
        variants: Array<IntArray>,
        x: Int,
        y: Int
    ) {
        for (py in 0 until TERRAIN_TILE) for (px in 0 until TERRAIN_TILE) {
            val gx = x + (px + 0.5f) / TERRAIN_TILE.toFloat()
            val gy = y + (py + 0.5f) / TERRAIN_TILE.toFloat()
            val landness = TileResolver.sampleLandness(fields.landness, gx, gy)
            // Rasterize water depth and the shore shelf from the same continuous field.
            // Whole-cell DEEP_WATER/SHALLOW_WATER selection creates 32px material blocks.
            if (landness >= 0.04f) continue
            val row = coastlineRow(landness, biomes, gx, gy)
            val sourceX = variants[y][x] * TERRAIN_TILE + px
            val sourceY = row * TERRAIN_TILE + py
            map.drawPixel(x * TERRAIN_TILE + px, y * TERRAIN_TILE + py, atlas.getPixel(sourceX, sourceY))
        }
    }

    /**
     * Water depth bands are selected from the same scalar field on both sides of tile
     * edges, so an atlas variant boundary cannot introduce a rectangular material patch.
     */
    private fun coastlineRow(landness: Float, biomes: Array<Array<Biome>>, gx: Float, gy: Float): Int = when {
        landness < -0.22f -> 0
        landness < -0.07f -> 1
        landness < 0.04f -> 2
        // NaN comparisons fall through here; preserve the original nearest-land fallback.
        else -> nearestLandBiome(biomes, gx, gy).atlasRow
    }

    private fun nearestLandBiome(biomes: Array<Array<Biome>>, x: Float, y: Float): Biome {
        val size = biomes.size
        val centerX = (x - 0.5f).toInt().coerceIn(0, size - 1)
        val centerY = (y - 0.5f).toInt().coerceIn(0, size - 1)
        var best = Biome.COAST
        var bestDistance = Int.MAX_VALUE
        for (dy in -2..2) for (dx in -2..2) {
            val nx = centerX + dx; val ny = centerY + dy
            if (nx !in 0 until size || ny !in 0 until size || biomes[ny][nx].water) continue
            val distance = dx * dx + dy * dy
            if (distance < bestDistance) { best = biomes[ny][nx]; bestDistance = distance }
        }
        return best
    }

    /** Blits one atlas tile at tile coordinates. */
    fun tile(map: Pixmap, atlas: Pixmap, col: Int, row: Int, x: Int, y: Int) {
        map.drawPixmap(atlas, col * TERRAIN_TILE, row * TERRAIN_TILE, TERRAIN_TILE, TERRAIN_TILE,
            x * TERRAIN_TILE, y * TERRAIN_TILE, TERRAIN_TILE, TERRAIN_TILE)
    }
}

/**
 * Paints one tile of interpolated material weights. The painter owns only the
 * per-tile pixel traversal; it reads the immutable weight grid and writes into the
 * caller-owned map, without allocating per pixel.
 */
internal class MaterialTilePainter(
    private val map: Pixmap,
    private val atlas: Pixmap,
    private val variant: Int,
    private val x: Int,
    private val y: Int,
    private val weights: Array<Array<TerrainMaterialResolver.Weights>>,
    private val center: TerrainMaterialResolver.Weights
) {
    private val size = weights.size

    fun paint() {
        for (py in 0 until TERRAIN_TILE) for (px in 0 until TERRAIN_TILE) {
            map.drawPixel(x * TERRAIN_TILE + px, y * TERRAIN_TILE + py, colorAt(px, py))
        }
    }

    /** Pixel-space interpolation of tile-scale weights keeps material changes off tile edges. */
    private fun colorAt(px: Int, py: Int): Int {
        val gx = x + (px + 0.5f) / TERRAIN_TILE - 0.5f
        val gy = y + (py + 0.5f) / TERRAIN_TILE - 0.5f
        val x0 = floor(gx).toInt().coerceIn(0, size - 1); val y0 = floor(gy).toInt().coerceIn(0, size - 1)
        val x1 = (x0 + 1).coerceAtMost(size - 1); val y1 = (y0 + 1).coerceAtMost(size - 1)
        val tx = (gx - floor(gx)).coerceIn(0f, 1f); val ty = (gy - floor(gy)).coerceIn(0f, 1f)
        val w00 = cornerWeight(x0, y0)
        val w10 = cornerWeight(x1, y0)
        val w01 = cornerWeight(x0, y1)
        val w11 = cornerWeight(x1, y1)
        val grass = bilerp(w00.grass, w10.grass, w01.grass, w11.grass, tx, ty)
        val dry = bilerp(w00.dryGrass, w10.dryGrass, w01.dryGrass, w11.dryGrass, tx, ty)
        val dirt = bilerp(w00.dirt, w10.dirt, w01.dirt, w11.dirt, tx, ty)
        val forest = bilerp(w00.forestFloor, w10.forestFloor, w01.forestFloor, w11.forestFloor, tx, ty)
        val sourceX = variant * TERRAIN_TILE + px
        return blendColors(
            atlas.getPixel(sourceX, 3 * TERRAIN_TILE + py), atlas.getPixel(sourceX, 25 * TERRAIN_TILE + py),
            atlas.getPixel(sourceX, 26 * TERRAIN_TILE + py), atlas.getPixel(sourceX, 4 * TERRAIN_TILE + py),
            grass, dry, dirt, forest
        )
    }

    private fun cornerWeight(cellX: Int, cellY: Int): TerrainMaterialResolver.Weights =
        if (cellX == x && cellY == y) center else weights[cellY][cellX]
}

private fun bilerp(a: Float, b: Float, c: Float, d: Float, tx: Float, ty: Float): Float =
    (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * ty

private fun blendColors(a: Int, b: Int, c: Int, d: Int, wa: Float, wb: Float, wc: Float, wd: Float): Int {
    val r = ((((a ushr 24) and 255) * wa + ((b ushr 24) and 255) * wb + ((c ushr 24) and 255) * wc + ((d ushr 24) and 255) * wd).toInt()).coerceIn(0, 255)
    val g = ((((a ushr 16) and 255) * wa + ((b ushr 16) and 255) * wb + ((c ushr 16) and 255) * wc + ((d ushr 16) and 255) * wd).toInt()).coerceIn(0, 255)
    val blue = ((((a ushr 8) and 255) * wa + ((b ushr 8) and 255) * wb + ((c ushr 8) and 255) * wc + ((d ushr 8) and 255) * wd).toInt()).coerceIn(0, 255)
    return (r shl 24) or (g shl 16) or (blue shl 8) or 255
}
