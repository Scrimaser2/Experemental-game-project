package com.dungeonMaster.generation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TerrainMaterialResolverTest {
    @Test
    fun `weights are normalized nonnegative deterministic and do not mutate biomes`() {
        val size = 12
        val scalar = Array(size) { FloatArray(size) { 0.5f } }
        val fields = NoiseFields(
            height = scalar,
            temperature = scalar,
            moisture = scalar,
            precipitationMmPerYear = scalar,
            evaporationMmPerYear = scalar,
            infiltrationMmPerYear = scalar,
            landness = scalar,
            landMask = Array(size) { BooleanArray(size) { true } }
        )
        val biomes = Array(size) { Array(size) { Biome.PLAINS } }
        biomes[5][5] = Biome.FOREST
        val original = Array(size) { y -> biomes[y].copyOf() }
        val seed = WorldSeed(24301L)

        for (y in 0 until size) for (x in 0 until size) {
            if (biomes[y][x] != Biome.PLAINS) continue
            val first = TerrainMaterialResolver.resolve(fields, biomes, x, y, seed)
            val second = TerrainMaterialResolver.resolve(fields, biomes, x, y, seed)
            assertEquals(first, second)
            assertTrue(first.grass >= 0f && first.dryGrass >= 0f && first.dirt >= 0f && first.forestFloor >= 0f)
            assertEquals(1f, first.grass + first.dryGrass + first.dirt + first.forestFloor, 0.00001f)
        }
        assertTrue(biomes.indices.all { biomes[it].contentEquals(original[it]) })
    }

    @Test
    fun `meso weights vary smoothly across neighboring plains cells`() {
        val size = 20
        val scalar = Array(size) { FloatArray(size) { 0.5f } }
        val fields = NoiseFields(scalar, scalar, scalar, scalar, scalar, scalar, scalar, Array(size) { BooleanArray(size) { true } })
        val biomes = Array(size) { Array(size) { Biome.PLAINS } }
        val seed = WorldSeed(24301L)
        val a = TerrainMaterialResolver.resolve(fields, biomes, 9, 9, seed)
        val b = TerrainMaterialResolver.resolve(fields, biomes, 10, 9, seed)
        assertTrue(kotlin.math.abs(a.grass - b.grass) < 0.15f)
        assertTrue(kotlin.math.abs(a.dirt - b.dirt) < 0.15f)
    }
}
