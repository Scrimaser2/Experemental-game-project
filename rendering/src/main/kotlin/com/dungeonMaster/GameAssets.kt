package com.dungeonMaster

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator

/** Resources shared by screens and released when the game closes. */
class GameAssets : AutoCloseable {
    val batch = SpriteBatch()
    val shapes = ShapeRenderer()
    val font = createPixelFont()
    private val terrainAtlasPixmap = Pixmap(Gdx.files.internal("sprites/terrain_atlas.png"))
    val terrainAtlas = Texture(terrainAtlasPixmap).apply {
        setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
    }
    var worldMap = WorldMapGenerator.createTexture(terrainAtlasPixmap)
        private set
    val menuBackground = MenuArtworkGenerator.createTexture()

    override fun close() = dispose()

    fun dispose() {
        batch.dispose()
        shapes.dispose()
        font.dispose()
        terrainAtlas.dispose()
        terrainAtlasPixmap.dispose()
        worldMap.dispose()
        menuBackground.dispose()
    }

    fun resize(width: Int, height: Int) {
        batch.projectionMatrix.setToOrtho2D(0f, 0f, width.toFloat(), height.toFloat())
        shapes.projectionMatrix.setToOrtho2D(0f, 0f, width.toFloat(), height.toFloat())
    }

    fun generateWorld(seed: Long) {
        val generated = WorldMapGenerator.createTexture(terrainAtlasPixmap, seed)
        worldMap.dispose()
        worldMap = generated
    }

    private fun createPixelFont(): BitmapFont {
        val generator = FreeTypeFontGenerator(Gdx.files.internal("fonts/PressStart2P-Regular.ttf"))
        return try {
            val parameters = FreeTypeFontGenerator.FreeTypeFontParameter().apply {
                size = 12
                characters = LATIN_CHARACTERS + CYRILLIC_CHARACTERS
                minFilter = Texture.TextureFilter.Nearest
                magFilter = Texture.TextureFilter.Nearest
            }
            generator.generateFont(parameters)
        } finally {
            generator.dispose()
        }
    }

    private companion object {
        const val LATIN_CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 .,!?'-:;|()[]+"
        const val CYRILLIC_CHARACTERS = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя"
    }
}

/** Builds the menu's compact pixel-art background texture. */
private object MenuArtworkGenerator {
    fun createTexture(): Texture {
        val width = 720
        val height = 405
        val pixmap = Pixmap(width, height, Pixmap.Format.RGBA8888)
        pixmap.setColor(0.035f, 0.065f, 0.105f, 1f)
        pixmap.fill()
        pixmap.setColor(0.08f, 0.15f, 0.20f, 1f)
        pixmap.fillTriangle(0, 105, 180, 270, 360, 105)
        pixmap.fillTriangle(260, 100, 490, 305, 720, 100)
        pixmap.setColor(0.12f, 0.22f, 0.23f, 1f)
        pixmap.fillTriangle(0, 80, 150, 190, 295, 80)
        pixmap.fillTriangle(340, 80, 520, 210, 720, 80)
        pixmap.setColor(0.16f, 0.25f, 0.20f, 1f)
        pixmap.fillRectangle(0, 0, width, 94)
        pixmap.setColor(0.90f, 0.68f, 0.36f, 1f)
        pixmap.fillCircle(555, 286, 31)
        pixmap.setColor(0.035f, 0.065f, 0.105f, 1f)
        pixmap.fillRectangle(522, 255, 65, 65)
        pixmap.setColor(0.04f, 0.07f, 0.09f, 1f)
        pixmap.fillRectangle(454, 80, 72, 85)
        pixmap.fillRectangle(465, 150, 13, 60)
        pixmap.fillRectangle(500, 150, 13, 60)
        pixmap.setColor(0.88f, 0.65f, 0.34f, 1f)
        pixmap.fillRectangle(475, 100, 8, 22)
        pixmap.fillRectangle(495, 100, 8, 22)
        for (i in 0 until 34) {
            val x = (i * 97 + 31) % width
            val y = 175 + (i * 53) % 205
            pixmap.setColor(0.88f, 0.76f, 0.51f, 0.35f + (i % 3) * 0.18f)
            pixmap.fillRectangle(x, y, 2, 2)
        }
        return Texture(pixmap).apply {
            setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
            pixmap.dispose()
        }
    }
}
