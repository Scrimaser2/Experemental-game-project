package com.dungeonMaster.generation

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture

/** CPU-only result of world generation. It contains no LibGDX graphics resources. */
internal data class GeneratedWorld(
    val seed: WorldSeed,
    val fields: NoiseFields,
    val hydrology: Hydrology,
    val biomes: Array<Array<Biome>>
) {
    val size: Int get() = fields.size
}

/** Pure model pipeline: seed -> noise/domain warp -> drainage/lakes/rivers -> biomes. */
internal class WorldModelGenerator(private val size: Int) {
    fun generate(seed: WorldSeed, config: HydrologyConfig = HydrologyConfig()): GeneratedWorld {
        require(size >= 3)
        val fields = NoiseFields.generate(size, seed)
        val hydrology = HydrologyResolver.resolve(fields, config)
        val biomes = BiomeResolver.resolve(fields, hydrology)
        return GeneratedWorld(seed, fields, hydrology, biomes)
    }
}

/** Compatibility facade for the game: CPU model and Pixmap renderer remain separate stages. */
internal class WorldGenerationPipeline(private val mapSize: Int = 5600, private val tileSize: Int = 32) {
    fun generateWorld(seed: WorldSeed): GeneratedWorld {
        require(mapSize % tileSize == 0) { "Map size must be divisible by tile size" }
        return WorldModelGenerator(mapSize / tileSize).generate(seed)
    }

    fun render(atlas: Pixmap, world: GeneratedWorld): Texture =
        TileResolver.resolve(atlas, world.fields, world.biomes, world.hydrology, world.seed)

    fun renderPixmap(atlas: Pixmap, world: GeneratedWorld): Pixmap =
        TileResolver.resolvePixmap(atlas, world.fields, world.biomes, world.hydrology, world.seed)

    fun generate(atlas: Pixmap, seed: WorldSeed): Texture = render(atlas, generateWorld(seed))
}
