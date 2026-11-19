package com.dungeonMaster.generation

/** Stable world identity. Every procedural stage derives its own stream from this value. */
@JvmInline
value class WorldSeed(val value: Long) {
    fun derive(salt: Long): Long {
        var z = value + salt + -7046029254386353131L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }
}
