package com.dungeonMaster.generation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Property-based checks for the public continuous landness sampling contract:
 * bilinear interpolation is exact on affine fields, cell centers reproduce the
 * field, and coordinates clamp to the field border. These properties do not
 * restate the implementation formula.
 */
class TileResolverLandnessTest {
    @Test
    fun `cell centers reproduce the field and coordinates clamp to the border`() {
        val field = Array(5) { y -> FloatArray(5) { x -> (y * 5 + x).toFloat() } }
        for (y in field.indices) for (x in field.indices) {
            assertEquals(field[y][x], TileResolver.sampleLandness(field, x + 0.5f, y + 0.5f), 0f, "center ($x,$y)")
        }
        assertEquals(field[0][0], TileResolver.sampleLandness(field, -100f, -100f), 0f)
        assertEquals(field[0][0], TileResolver.sampleLandness(field, 0f, 0f), 0f)
        assertEquals(field[4][4], TileResolver.sampleLandness(field, 100f, 100f), 0f)
        assertEquals(field[4][4], TileResolver.sampleLandness(field, 4.5f, 4.5f), 0f)
    }

    @Test
    fun `bilinear sampling is exact on an affine field`() {
        val field = Array(6) { y -> FloatArray(6) { x -> 0.25f * x + 0.5f * y + 1f } }
        val samples = listOf(0.5f to 0.5f, 1.5f to 2.5f, 3.25f to 1.75f, 2.5f to 4.5f, 4.75f to 0.25f)
        for ((x, y) in samples) {
            val shiftedX = (x - 0.5f).coerceIn(0f, 5f)
            val shiftedY = (y - 0.5f).coerceIn(0f, 5f)
            val expected = 0.25f * shiftedX + 0.5f * shiftedY + 1f
            assertEquals(expected, TileResolver.sampleLandness(field, x, y), 1e-6f, "sample ($x,$y)")
        }
    }

    @Test
    fun `midpoints between neighbors average the two cells`() {
        val field = Array(4) { y -> FloatArray(4) { x -> (x * 10 + y).toFloat() } }
        for (y in 0 until 3) for (x in 0 until 3) {
            val horizontal = TileResolver.sampleLandness(field, x + 1f, y + 0.5f)
            assertEquals((field[y][x] + field[y][x + 1]) / 2f, horizontal, 1e-6f)
            val vertical = TileResolver.sampleLandness(field, x + 0.5f, y + 1f)
            assertEquals((field[y][x] + field[y + 1][x]) / 2f, vertical, 1e-6f)
        }
    }

    @Test
    fun `sampling stays within the field value range`() {
        val field = Array(7) { y -> FloatArray(7) { x -> ((x * 31 + y * 17) % 23 - 11) * 0.075f } }
        val minimum = field.minOf { row -> row.min() }
        val maximum = field.maxOf { row -> row.max() }
        for (i in 0..200) {
            val x = -2f + i * 0.055f
            val y = 6f - i * 0.045f
            val sample = TileResolver.sampleLandness(field, x, y)
            assertTrue(sample >= minimum - 1e-6f && sample <= maximum + 1e-6f, "sample $sample at ($x,$y) must stay in [$minimum,$maximum]")
        }
    }
}
