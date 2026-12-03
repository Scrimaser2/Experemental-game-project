package com.dungeonMaster.generation

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture

/** Compatibility facade for the game: CPU model and Pixmap renderer remain separate stages. */
class WorldGenerationPipeline(private val mapSize: Int = 5600, private val tileSize: Int = 32) {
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
