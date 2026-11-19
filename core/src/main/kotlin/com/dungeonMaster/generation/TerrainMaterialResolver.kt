package com.dungeonMaster.generation

import kotlin.math.floor

/** Visual-only material composition. It never changes the source biome or physical fields. */
internal object TerrainMaterialResolver {
    data class Weights(val grass: Float, val dryGrass: Float, val dirt: Float, val forestFloor: Float) {
        fun normalized(): Weights {
            val sum = grass + dryGrass + dirt + forestFloor
            if (sum <= 0f) return Weights(1f, 0f, 0f, 0f)
            return Weights(grass / sum, dryGrass / sum, dirt / sum, forestFloor / sum)
        }
    }

    fun resolve(fields: NoiseFields, biomes: Array<Array<Biome>>, x: Int, y: Int, seed: WorldSeed): Weights {
        val moisture = fields.moisture[y][x]
        val temperature = fields.temperature[y][x]
        val macro = valueNoise(x / 22f, y / 22f, seed.derive(0x4D4143524FL))
        val meso = valueNoise(x / 5.5f, y / 5.5f, seed.derive(0x4D45534FL))
        val dryness = smoothstep(0.18f, 0.78f, (1f - moisture) * 0.76f + temperature * 0.22f + macro * 0.34f + meso * 0.12f)
        val forestEdge = if (biomes[y][x] == Biome.PLAINS) {
            var distance = 3
            for (dy in -3..3) for (dx in -3..3) {
                val nx = x + dx; val ny = y + dy
                if (nx in biomes.indices && ny in biomes.indices && (biomes[ny][nx] == Biome.FOREST || biomes[ny][nx] == Biome.TAIGA)) {
                    distance = minOf(distance, kotlin.math.max(kotlin.math.abs(dx), kotlin.math.abs(dy)))
                }
            }
            when (distance) { 0 -> 0.5f; 1 -> 0.32f; 2 -> 0.14f; else -> 0f }
        } else 0f
        val dry = (dryness * (1f - forestEdge * 0.82f)).coerceIn(0f, 0.72f)
        val soil = (smoothstep(0.55f, 0.92f, macro * 0.62f + meso * 0.38f) * (0.12f + dry * 0.42f) + forestEdge * 0.16f).coerceIn(0f, 0.38f)
        val forest = forestEdge * 0.22f
        val weights = Weights((1f - dry - soil - forest).coerceAtLeast(0.08f), dry, soil, forest)
        return weights.normalized()
    }

    fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
        val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun valueNoise(x: Float, y: Float, seed: Long): Float {
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val tx = smoothstep(0f, 1f, x - x0); val ty = smoothstep(0f, 1f, y - y0)
        val a = lerp(hash(x0, y0, seed), hash(x0 + 1, y0, seed), tx)
        val b = lerp(hash(x0, y0 + 1, seed), hash(x0 + 1, y0 + 1, seed), tx)
        return lerp(a, b, ty)
    }

    private fun hash(x: Int, y: Int, seed: Long): Float {
        var value = seed xor (x.toLong() * -7046029254386353131L) xor (y.toLong() * -4417276706812531889L)
        value = (value xor (value ushr 30)) * -4658895280553007687L
        value = (value xor (value ushr 27)) * -7723592293110705685L
        value = value xor (value ushr 31)
        return ((value ushr 40).toInt() and 0xFFFFFF) / 16777215f
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
