package com.dungeonMaster.generation

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import java.util.Random
import kotlin.math.floor

/** Resolves biome masks, transitions, rivers and feature overlays into the final map pixels. */
object TileResolver {
    private const val TILE = 32
    private data class Direction(val dx: Int, val dy: Int, val bit: Int)
    private val directions = arrayOf(Direction(0, -1, 1), Direction(1, 0, 2), Direction(0, 1, 4), Direction(-1, 0, 8))
    fun resolve(atlas: Pixmap, fields: NoiseFields, biomes: Array<Array<Biome>>, hydrology: Hydrology, seed: WorldSeed): Texture {
        val map = resolvePixmap(atlas, fields, biomes, hydrology, seed)
        return try { Texture(map).apply { setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest) } }
        finally { map.dispose() }
    }

    internal fun resolvePixmap(atlas: Pixmap, fields: NoiseFields, biomes: Array<Array<Biome>>, hydrology: Hydrology, seed: WorldSeed): Pixmap {
        val size = fields.size
        val map = Pixmap(size * TILE, size * TILE, Pixmap.Format.RGBA8888)
        map.setBlending(Pixmap.Blending.SourceOver)
        try {
            val baseVariants = Array(size) { IntArray(size) }
            val materialWeights = Array(size) { Array(size) { TerrainMaterialResolver.Weights(1f, 0f, 0f, 0f) } }
            for (y in 0 until size) for (x in 0 until size) {
                if (biomes[y][x] == Biome.PLAINS) {
                    materialWeights[y][x] = TerrainMaterialResolver.resolve(fields, biomes, x, y, seed)
                }
            }
            for (y in 0 until size) for (x in 0 until size) {
                val variant = variantAt(seed, x, y)
                baseVariants[y][x] = variant
                val baseBiome = if (biomes[y][x] == Biome.LAKE) BiomeResolver.climateBiome(fields, x, y) else biomes[y][x]
                if (baseBiome == Biome.PLAINS) {
                    val weights = materialWeights[y][x]
                    materialTile(map, atlas, variant, x, y, materialWeights, weights)
                } else tile(map, atlas, variant, baseBiome.atlasRow, x, y)
            }
            drawTransitions(map, atlas, biomes)
            drawRivers(map, hydrology)
            // Reapply geographically classified water after strokes so outlets merge into seas.
            drawCoastlines(map, atlas, fields, biomes, baseVariants)
            drawLakeSurfaces(map, atlas, fields, hydrology, baseVariants)
            drawTerrainFeatures(map, atlas, biomes, seed)
            return map
        } catch (failure: Throwable) {
            map.dispose()
            throw failure
        }
    }

    private fun variantAt(seed: WorldSeed, x: Int, y: Int): Int {
        var value = seed.derive(0x710E5L) xor (x.toLong() * -7046029254386353131L) xor (y.toLong() * -4417276706812531889L)
        value = (value xor (value ushr 30)) * -4658895280553007687L
        value = (value xor (value ushr 27)) * -7723592293110705685L
        return ((value xor (value ushr 31)) and 15L).toInt()
    }

    /** Pixel-space interpolation of tile-scale weights keeps material changes off tile edges. */
    private fun materialTile(
        map: Pixmap, atlas: Pixmap, variant: Int, x: Int, y: Int,
        weights: Array<Array<TerrainMaterialResolver.Weights>>,
        center: TerrainMaterialResolver.Weights
    ) {
        val size = weights.size
        for (py in 0 until TILE) for (px in 0 until TILE) {
            val gx = x + (px + 0.5f) / TILE - 0.5f
            val gy = y + (py + 0.5f) / TILE - 0.5f
            val x0 = floor(gx).toInt().coerceIn(0, size - 1); val y0 = floor(gy).toInt().coerceIn(0, size - 1)
            val x1 = (x0 + 1).coerceAtMost(size - 1); val y1 = (y0 + 1).coerceAtMost(size - 1)
            val tx = (gx - floor(gx)).coerceIn(0f, 1f); val ty = (gy - floor(gy)).coerceIn(0f, 1f)
            val w00 = if (x0 == x && y0 == y) center else weights[y0][x0]
            val w10 = if (x1 == x && y0 == y) center else weights[y0][x1]
            val w01 = if (x0 == x && y1 == y) center else weights[y1][x0]
            val w11 = if (x1 == x && y1 == y) center else weights[y1][x1]
            val grass = bilerp(w00.grass, w10.grass, w01.grass, w11.grass, tx, ty)
            val dry = bilerp(w00.dryGrass, w10.dryGrass, w01.dryGrass, w11.dryGrass, tx, ty)
            val dirt = bilerp(w00.dirt, w10.dirt, w01.dirt, w11.dirt, tx, ty)
            val forest = bilerp(w00.forestFloor, w10.forestFloor, w01.forestFloor, w11.forestFloor, tx, ty)
            val sourceX = variant * TILE + px
            val color = blendColors(
                atlas.getPixel(sourceX, 3 * TILE + py), atlas.getPixel(sourceX, 25 * TILE + py),
                atlas.getPixel(sourceX, 26 * TILE + py), atlas.getPixel(sourceX, 4 * TILE + py),
                grass, dry, dirt, forest
            )
            map.drawPixel(x * TILE + px, y * TILE + py, color)
        }
    }

    private fun bilerp(a: Float, b: Float, c: Float, d: Float, tx: Float, ty: Float): Float =
        (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * ty

    private fun blendColors(a: Int, b: Int, c: Int, d: Int, wa: Float, wb: Float, wc: Float, wd: Float): Int {
        val r = ((((a ushr 24) and 255) * wa + ((b ushr 24) and 255) * wb + ((c ushr 24) and 255) * wc + ((d ushr 24) and 255) * wd).toInt()).coerceIn(0, 255)
        val g = ((((a ushr 16) and 255) * wa + ((b ushr 16) and 255) * wb + ((c ushr 16) and 255) * wc + ((d ushr 16) and 255) * wd).toInt()).coerceIn(0, 255)
        val blue = ((((a ushr 8) and 255) * wa + ((b ushr 8) and 255) * wb + ((c ushr 8) and 255) * wc + ((d ushr 8) and 255) * wd).toInt()).coerceIn(0, 255)
        return (r shl 24) or (g shl 16) or (blue shl 8) or 255
    }

    private fun drawTransitions(map: Pixmap, atlas: Pixmap, biomes: Array<Array<Biome>>) {
        val size = biomes.size
        for (y in 0 until size) for (x in 0 until size) {
            val current = biomes[y][x]
            val masks = IntArray(23)
            for (d in directions) {
                val nx = x + d.dx; val ny = y + d.dy
                if (nx !in 0 until size || ny !in 0 until size) continue
                val other = biomes[ny][nx]
                val row = when {
                    current == other -> -1
                    current.water -> -1 // Shore foam is painted only from the land side to avoid a double-width border.
                    other.water -> -1 // The continuous shoreline pass draws coast transitions below.
                    (current == Biome.MOUNTAIN || other == Biome.MOUNTAIN) -> 19
                    (current == Biome.SNOW || other == Biome.SNOW) -> 20
                    current == Biome.FOREST || other == Biome.FOREST || current == Biome.TAIGA || other == Biome.TAIGA -> 16
                    current == Biome.DESERT || other == Biome.DESERT -> 15
                    current == Biome.MARSH || other == Biome.MARSH -> 17
                    else -> 21
                }
                if (row >= 0) masks[row] = masks[row] or d.bit
            }
            for (row in 14..22) if (masks[row] != 0) tile(map, atlas, masks[row], row, x, y)
        }
    }

    /** Rebuilds shore-adjacent tiles per pixel from the interpolated landness field.
     * Water depth bands are selected from the same scalar field on both sides of tile edges,
     * so an atlas variant boundary cannot introduce a rectangular water material patch.
     */
    private fun drawCoastlines(
        map: Pixmap,
        atlas: Pixmap,
        fields: NoiseFields,
        biomes: Array<Array<Biome>>,
        variants: Array<IntArray>
    ) {
        val size = fields.size
        for (y in 0 until size) for (x in 0 until size) {
            for (py in 0 until TILE) for (px in 0 until TILE) {
                    val gx = x + (px + 0.5f) / TILE.toFloat()
                    val gy = y + (py + 0.5f) / TILE.toFloat()
                    val landness = sampleLandness(fields.landness, gx, gy)
                    // Rasterize water depth and the shore shelf from the same continuous field.
                    // Whole-cell DEEP_WATER/SHALLOW_WATER selection creates 32px material blocks.
                    if (landness >= 0.04f) continue
                    val row = when {
                        landness < -0.22f -> 0
                        landness < -0.07f -> 1
                        landness < 0.04f -> 2
                        else -> nearestLandBiome(biomes, gx, gy).atlasRow
                    }
                    val sourceX = variants[y][x] * TILE + px
                    val sourceY = row * TILE + py
                    map.drawPixel(x * TILE + px, y * TILE + py, atlas.getPixel(sourceX, sourceY))
            }
        }
    }

    fun sampleLandness(field: Array<FloatArray>, x: Float, y: Float): Float {
        val maxIndex = field.lastIndex
        val gx = (x - 0.5f).coerceIn(0f, maxIndex.toFloat())
        val gy = (y - 0.5f).coerceIn(0f, maxIndex.toFloat())
        val x0 = gx.toInt(); val y0 = gy.toInt()
        val x1 = (x0 + 1).coerceAtMost(maxIndex); val y1 = (y0 + 1).coerceAtMost(maxIndex)
        val tx = gx - x0; val ty = gy - y0
        val top = field[y0][x0] + (field[y0][x1] - field[y0][x0]) * tx
        val bottom = field[y1][x0] + (field[y1][x1] - field[y1][x0]) * tx
        return top + (bottom - top) * ty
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

    private fun drawTerrainFeatures(map: Pixmap, atlas: Pixmap, biomes: Array<Array<Biome>>, seed: WorldSeed) {
        val size = biomes.size
        val canopyPlacement = Random(seed.derive(0xF0E57L))
        for (y in 0 until size) for (x in 0 until size) {
            if (biomes[y][x] == Biome.FOREST || biomes[y][x] == Biome.TAIGA) {
                if (canopyPlacement.nextFloat() < 0.22f) {
                    feature(map, atlas, canopyPlacement.nextInt(16), 11, x, y)
                }
            }
        }
    }

    /** Renders a 4x subcell lake mask while retaining the physical lake IDs from the model. */
    private fun drawLakeSurfaces(
        map: Pixmap,
        atlas: Pixmap,
        fields: NoiseFields,
        hydrology: Hydrology,
        variants: Array<IntArray>
    ) {
        val scale = 4
        val outputSize = hydrology.gridSize * scale
        val depths = FloatArray(outputSize * outputSize)
        val mask = LakeSurfaceMask.rasterize(fields, hydrology, scale, depths)
        for (py in 0 until outputSize) for (px in 0 until outputSize) {
            val lakeId = mask[py * outputSize + px]
            if (lakeId < 0) continue
            val x = px / scale; val y = py / scale
            val depthMeters = depths[py * outputSize + px]
            val waterRow = when {
                depthMeters < 8f -> 2
                depthMeters < 80f -> 1
                else -> 0
            }
            val subX = px % scale; val subY = py % scale
            val sourceX = variants[y][x] * TILE + subX * (TILE / scale)
            val sourceY = waterRow * TILE + subY * (TILE / scale)
            val destinationX = x * TILE + subX * (TILE / scale)
            val destinationY = y * TILE + subY * (TILE / scale)
            map.drawPixmap(atlas, sourceX, sourceY, TILE / scale, TILE / scale,
                destinationX, destinationY, TILE / scale, TILE / scale)
        }
    }

    private fun drawRivers(map: Pixmap, hydrology: Hydrology) {
        hydrology.riverPaths.forEach { path -> drawSmoothedRiverPath(map, path, hydrology) }
    }

    /** Catmull-Rom smoothing follows the traced drainage cells without changing their flow order. */
    private fun drawSmoothedRiverPath(map: Pixmap, path: IntArray, hydrology: Hydrology) {
        if (path.size < 2) return
        val points = RiverGeometryResolver.smooth(path, hydrology, TILE)
        strokeRiverLayer(map, points, 3f, 0.16f, 0.21f, 0.17f, 0.62f)
        strokeRiverLayer(map, points, 1.5f, 0.10f, 0.34f, 0.37f, 0.88f)
        strokeRiverLayer(map, points, 0f, 0.08f, 0.46f, 0.58f, 0.96f)
    }

    private fun strokeRiverLayer(
        map: Pixmap, points: List<RiverPoint>, expansion: Float,
        red: Float, green: Float, blue: Float, alpha: Float
    ) {
        map.setColor(red, green, blue, alpha)
        points.zipWithNext().forEach { (a, b) ->
            val x0 = a.x.toInt(); val y0 = a.y.toInt()
            val x1 = b.x.toInt(); val y1 = b.y.toInt()
            val width = ((a.radius + b.radius) * 0.5f + expansion).toInt().coerceAtLeast(2)
            // Pixmap line caps plus compact square stamps avoid the rounded vector-dot look.
            map.drawLine(x0, y0, x1, y1)
            val half = width / 2
            map.fillRectangle(x0 - half, y0 - half, width, width)
        }
        points.lastOrNull()?.let {
            val width = (it.radius + expansion).toInt().coerceAtLeast(2)
            map.fillRectangle(it.x.toInt() - width / 2, it.y.toInt() - width / 2, width, width)
        }
    }

    private fun tile(map: Pixmap, atlas: Pixmap, col: Int, row: Int, x: Int, y: Int) {
        map.drawPixmap(atlas, col * TILE, row * TILE, TILE, TILE, x * TILE, y * TILE, TILE, TILE)
    }

    private fun feature(map: Pixmap, atlas: Pixmap, col: Int, row: Int, x: Int, y: Int) {
        map.drawPixmap(atlas, col * TILE, row * TILE, TILE, TILE, x * TILE - TILE / 2, y * TILE - TILE / 2, TILE * 2, TILE * 2)
    }
}
