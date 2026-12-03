package com.dungeonMaster

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.math.MathUtils

/** Displays the generated world and handles map panning, zoom and return navigation. */
class WorldMapScreen(private val game: Main, private val seed: Long) : ScreenAdapter() {
    private val assets get() = game.assets
    private var cameraX = WorldMapGenerator.MAP_SIZE / 2f
    private var cameraY = WorldMapGenerator.MAP_SIZE / 2f
    // Start at adventurer scale: show a playable region rather than the full world overview.
    private var zoom = 8f
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var previousX = 0f
    private var previousY = 0f

    override fun show() {
        resize(Gdx.graphics.width, Gdx.graphics.height)
        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (button != Input.Buttons.LEFT) return false
                downX = screenX.toFloat()
                downY = screenY.toFloat()
                previousX = downX
                previousY = downY
                dragging = true
                return true
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (!dragging) return true
                val x = screenX.toFloat()
                val pixelsPerMapUnit = mapDrawSize() / WorldMapGenerator.MAP_SIZE
                cameraX -= (x - previousX) / pixelsPerMapUnit
                // Input Y grows down, while map coordinates grow up.
                cameraY += (screenY - previousY) / pixelsPerMapUnit
                previousX = x
                previousY = screenY.toFloat()
                clampCamera()
                return true
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                val x = screenX.toFloat()
                val yFromBottom = Gdx.graphics.height - screenY.toFloat()
                val wasClick = dragging && kotlin.math.abs(x - downX) < 5f &&
                    kotlin.math.abs(screenY - downY) < 5f
                dragging = false
                if (wasClick && x < 208f && yFromBottom > Gdx.graphics.height - 72f) game.showMenu()
                return true
            }

            override fun scrolled(amountX: Float, amountY: Float): Boolean {
                if (amountY == 0f) return false
                zoom = MathUtils.clamp(zoom * if (amountY > 0f) 1.12f else 0.89f, 0.65f, 16f)
                clampCamera()
                return true
            }

            override fun keyDown(keycode: Int): Boolean {
                if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                    game.showMenu()
                    return true
                }
                return false
            }
        }
    }

    override fun render(delta: Float) {
        val width = Gdx.graphics.width.toFloat()
        val height = Gdx.graphics.height.toFloat()
        Gdx.gl.glClearColor(0.025f, 0.04f, 0.065f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        val drawSize = mapDrawSize()
        val mapLeft = width / 2f - cameraX / WorldMapGenerator.MAP_SIZE * drawSize
        val mapBottom = height / 2f - cameraY / WorldMapGenerator.MAP_SIZE * drawSize
        assets.batch.begin()
        assets.batch.draw(assets.worldMap, mapLeft, mapBottom, drawSize, drawSize)
        assets.batch.end()

        drawHud(width, height)
    }

    override fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        assets.resize(width, height)
        clampCamera()
    }

    private fun mapDrawSize(): Float = minOf(Gdx.graphics.width, Gdx.graphics.height).toFloat() * zoom

    private fun clampCamera() {
        val scale = mapDrawSize() / WorldMapGenerator.MAP_SIZE
        if (scale <= 0f) return
        val visibleMapWidth = Gdx.graphics.width / scale
        val visibleMapHeight = Gdx.graphics.height / scale
        cameraX = clampAxis(cameraX, visibleMapWidth)
        cameraY = clampAxis(cameraY, visibleMapHeight)
    }

    private fun clampAxis(camera: Float, visibleMapUnits: Float): Float {
        val mapSize = WorldMapGenerator.MAP_SIZE.toFloat()
        if (visibleMapUnits >= mapSize) return mapSize / 2f
        val halfVisible = visibleMapUnits / 2f
        return MathUtils.clamp(camera, halfVisible, mapSize - halfVisible)
    }

    private fun drawHud(width: Float, height: Float) {
        assets.shapes.begin(com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType.Filled)
        assets.shapes.setColor(0.035f, 0.055f, 0.08f, 0.92f)
        assets.shapes.rect(0f, height - 72f, width, 72f)
        assets.shapes.rect(18f, height - 57f, 190f, 40f)
        assets.shapes.end()

        assets.batch.begin()
        assets.font.color = Color(0.96f, 0.72f, 0.34f, 1f)
        assets.font.draw(assets.batch, "ESC  |  В МЕНЮ", 34f, height - 33f)
        assets.font.color = Color.WHITE
        assets.font.data.setScale(1.2f)
        assets.font.draw(assets.batch, "МИРОВАЯ КАРТА", width / 2f - 78f, height - 32f)
        assets.font.data.setScale(1f)
        assets.font.color = Color(0.86f, 0.84f, 0.74f, 1f)
        assets.font.draw(assets.batch, "ПЕРЕТАСКИВАЙ КАРТУ | КОЛЕСО МЫШИ - МАСШТАБ", 24f, 28f)
        assets.font.color = Color(0.96f, 0.72f, 0.34f, 1f)
        assets.font.draw(assets.batch, "СИД: $seed", width - 230f, 34f)
        assets.font.color = Color.WHITE
        assets.batch.end()
    }
}
