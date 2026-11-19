package com.dungeonMaster.generation

import kotlin.math.floor
import kotlin.math.max

/** Subtile display mask; each pixel remains assigned to its model depression to preserve lake topology. */
internal object LakeSurfaceMask {
    fun rasterize(fields: NoiseFields, hydrology: Hydrology, scale: Int = 4, depthOutput: FloatArray? = null): IntArray {
        require(scale >= 1)
        val size = fields.size
        val outputSize = size * scale
        require(depthOutput == null || depthOutput.size == outputSize * outputSize)
        val result = IntArray(outputSize * outputSize) { -1 }
        // Walk the subcell raster once. Only cells in the physical lake mask can receive water pixels;
        // interpolation cuts shoreline corners inward without growing lakes into forest or plains tiles.
        for (py in 0 until outputSize) for (px in 0 until outputSize) {
            val tileX = px / scale
            val tileY = py / scale
            val tileIndex = tileY * size + tileX
            val lakeId = hydrology.lakeIds[tileIndex]
            if (lakeId < 0) continue
            val lake = hydrology.lakes[lakeId]
            val basinId = lake.basinId
            val worldX = (px + 0.5f) / scale
            val worldY = (py + 0.5f) / scale
            val depth = sampleDepth(fields, hydrology, basinId, lake.surfaceElevationMeters,
                worldX - 0.5f, worldY - 0.5f, hydrology.elevationRangeMeters)
            // The model's lake ID limits the candidate basin; the interpolated water level
            // decides which subcells are actually covered. The former second condition was
            // always true for candidate cells and restored square, whole-cell shorelines.
            val isModelCellCenter = px % scale == scale / 2 && py % scale == scale / 2
            val outputIndex = py * outputSize + px
            if (depth > 0f || isModelCellCenter) {
                result[outputIndex] = lakeId
                depthOutput?.set(outputIndex, depth.coerceAtLeast(0f))
            }
        }
        return result
    }

    private fun sampleDepth(
        fields: NoiseFields,
        hydrology: Hydrology,
        basinId: Int,
        waterLevelMeters: Float,
        gx: Float,
        gy: Float,
        heightScaleMeters: Float
    ): Float {
        val size = fields.size
        val floorX = floor(gx); val floorY = floor(gy)
        val x0 = floorX.toInt().coerceIn(0, size - 1)
        val y0 = floorY.toInt().coerceIn(0, size - 1)
        val x1 = (x0 + 1).coerceAtMost(size - 1)
        val y1 = (y0 + 1).coerceAtMost(size - 1)
        val tx = (gx - floorX).coerceIn(0f, 1f)
        val ty = (gy - floorY).coerceIn(0f, 1f)
        fun node(x: Int, y: Int): Float {
            val index = y * size + x
            val depth = waterLevelMeters - fields.height[y][x] * heightScaleMeters
            return if (hydrology.depressionIds[index] == basinId) depth else -max(0.25f, kotlin.math.abs(depth))
        }
        val a = node(x0, y0); val b = node(x1, y0)
        val c = node(x0, y1); val d = node(x1, y1)
        val top = a + (b - a) * tx
        val bottom = c + (d - c) * tx
        return top + (bottom - top) * ty
    }
}
