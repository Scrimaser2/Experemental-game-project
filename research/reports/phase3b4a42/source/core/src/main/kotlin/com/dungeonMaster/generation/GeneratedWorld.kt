package com.dungeonMaster.generation

/** Immutable CPU result of world generation, independent of graphical resources. */
data class GeneratedWorld(
    val seed: WorldSeed,
    val fields: NoiseFields,
    val hydrology: Hydrology,
    val biomes: Array<Array<Biome>>
) {
    val size: Int get() = fields.size
}

/** Pure model pipeline: seed -> noise/domain warp -> drainage/lakes/rivers -> biomes. */
class WorldModelGenerator(private val size: Int) {
    fun generate(seed: WorldSeed, config: HydrologyConfig = HydrologyConfig()): GeneratedWorld {
        require(size >= 3)
        val fields = NoiseFields.generate(size, seed)
        val hydrology = HydrologyResolver.resolve(fields, config)
        val biomes = BiomeResolver.resolve(fields, hydrology)
        return GeneratedWorld(seed, fields, hydrology, biomes)
    }
}
