package com.dungeonMaster

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.dungeonMaster.generation.WorldGenerationPipeline
import com.dungeonMaster.generation.WorldSeed

/** Public game-facing entry point for the procedural world pipeline. */
object WorldMapGenerator {
    const val MAP_SIZE = 5600
    private const val TILE_SIZE = 32
    private val pipeline = WorldGenerationPipeline(MAP_SIZE, TILE_SIZE)

    fun createTexture(atlas: Pixmap, seed: Long = DEFAULT_SEED): Texture =
        pipeline.generate(atlas, WorldSeed(seed))

    /** CPU-only diagnostic output; caller owns and must dispose the returned Pixmap. */
    fun createPixmap(atlas: Pixmap, seed: Long = DEFAULT_SEED): Pixmap =
        pipeline.renderPixmap(atlas, pipeline.generateWorld(WorldSeed(seed)))

    private const val DEFAULT_SEED = 0xE1D0L
}
