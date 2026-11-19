package com.dungeonMaster.generation

import kotlin.math.floor

/** Warps normalized map coordinates with two independent low-frequency noise fields. */
internal class DomainWarping(private val seed: WorldSeed) {
    fun warp(x: Float, y: Float, amplitude: Float): Pair<Float, Float> {
        val dx = valueNoise(x * 3.1f + 17f, y * 3.1f - 9f, seed.derive(0xD04A1L)) - 0.5f
        val dy = valueNoise(x * 3.1f - 31f, y * 3.1f + 23f, seed.derive(0xD04A2L)) - 0.5f
        return (x + dx * amplitude) to (y + dy * amplitude)
    }

    fun noise(x: Float, y: Float, salt: Long): Float {
        val a = valueNoise(x * 3f, y * 3f, seed.derive(salt))
        val b = valueNoise(x * 7.2f, y * 7.2f, seed.derive(salt + 1))
        val c = valueNoise(x * 15.5f, y * 15.5f, seed.derive(salt + 2))
        return ((a - 0.5f) * 0.58f + (b - 0.5f) * 0.28f + (c - 0.5f) * 0.14f) * 2f
    }

    /** Exposes the same deterministic lattice sampler to the research fBm adapter. */
    fun valueNoise(x: Float, y: Float, seed: Long): Float {
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val fx = smooth(x - x0); val fy = smooth(y - y0)
        val top = lerp(hash(x0, y0, seed), hash(x0 + 1, y0, seed), fx)
        val bottom = lerp(hash(x0, y0 + 1, seed), hash(x0 + 1, y0 + 1, seed), fx)
        return lerp(top, bottom, fy)
    }

    private fun hash(x: Int, y: Int, seed: Long): Float {
        var z = seed + x * -7046029254386353131L + y * -4658895280553007687L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        z = z xor (z ushr 31)
        return (z ushr 40).toInt() / 16777215f
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
