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
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.InputListener
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.utils.viewport.ScreenViewport

/** Draws the main menu and routes the new-game action to the world map. */
class MenuScreen(private val game: Main) : ScreenAdapter() {
    private val assets get() = game.assets
    private val gold = Color(0.96f, 0.72f, 0.34f, 1f)
    private val ink = Color(0.035f, 0.055f, 0.09f, 1f)
    private lateinit var stage: Stage
    private val startButtonHitArea = Actor()
    private var startGameRequested = false
    private var seedDialogVisible = false
    private var seedInput = ""

    override fun show() {
        stage = Stage(ScreenViewport())
        startButtonHitArea.addListener(createStartButtonListener())
        stage.addActor(startButtonHitArea)
        Gdx.input.inputProcessor = InputMultiplexer(stage, createKeyboardProcessor())
        resize(Gdx.graphics.width, Gdx.graphics.height)
    }

    /** Mouse activation of the new-game hit area; only the left button is accepted. */
    private fun createStartButtonListener(): InputListener = object : InputListener() {
        override fun touchDown(event: InputEvent, x: Float, y: Float, pointer: Int, button: Int): Boolean {
            return button == Input.Buttons.LEFT
        }

        override fun touchUp(event: InputEvent, x: Float, y: Float, pointer: Int, button: Int) {
            startGameRequested = true
        }
    }

    /** Keyboard activation and seed-dialog editing, dispatched after the stage. */
    private fun createKeyboardProcessor(): InputAdapter = object : InputAdapter() {
        override fun keyDown(keycode: Int): Boolean = handleMenuKeyDown(keycode)

        override fun keyTyped(character: Char): Boolean = handleMenuKeyTyped(character)
    }

    private fun handleMenuKeyDown(keycode: Int): Boolean {
        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
            startGameRequested = true
            return true
        }
        if (seedDialogVisible && keycode == Input.Keys.BACKSPACE) {
            if (seedInput.isNotEmpty()) seedInput = seedInput.dropLast(1)
            return true
        }
        if (seedDialogVisible && keycode == Input.Keys.ESCAPE) {
            seedDialogVisible = false
            return true
        }
        return false
    }

    private fun handleMenuKeyTyped(character: Char): Boolean {
        if (!seedDialogVisible) return false
        if (character in '0'..'9' && seedInput.length < 18) seedInput += character
        return true
    }

    override fun render(delta: Float) {
        val width = Gdx.graphics.width.toFloat()
        val height = Gdx.graphics.height.toFloat()
        assets.resize(width.toInt(), height.toInt())
        Gdx.gl.glClearColor(0.025f, 0.04f, 0.065f, 1f)
        Gdx.gl.glClear(com.badlogic.gdx.graphics.GL20.GL_COLOR_BUFFER_BIT)

        assets.batch.begin()
        assets.batch.draw(assets.menuBackground, 0f, 0f, width, height)
        assets.batch.setColor(ink.r, ink.g, ink.b, 0.38f)
        assets.batch.draw(assets.menuBackground, 0f, 0f, width, height)
        assets.batch.setColor(Color.WHITE)
        drawCentered("ХРОНИКИ ЗАБЫТЫХ КОРОЛЕВСТВ", width / 2f, height * 0.63f, Color(0.82f, 0.79f, 0.68f, 1f))
        drawCentered("PIXEL FANTASY | WORLD PROTOTYPE", width / 2f, 26f, Color(0.58f, 0.61f, 0.60f, 1f))
        assets.batch.end()

        drawPixelTitle(width / 2f, height * 0.80f)
        val buttonWidth = minOf(310f, width * 0.78f)
        val buttonHeight = minOf(62f, height * 0.18f)
        val buttonX = (width - buttonWidth) / 2f
        val buttonY = height * 0.25f
        drawNewGameButton(buttonX, buttonY, buttonWidth, buttonHeight)
        if (seedDialogVisible) drawSeedDialog(width, height)
        if (startGameRequested) {
            startGameRequested = false
            if (!seedDialogVisible) {
                seedDialogVisible = true
                seedInput = ""
            } else {
                val seed = seedInput.toLongOrNull() ?: System.currentTimeMillis()
                game.startNewGame(seed)
            }
        }
    }

    override fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || !::stage.isInitialized) return
        assets.resize(width, height)
        stage.viewport.update(width, height, true)
        val buttonWidth = minOf(310f, width * 0.78f)
        val buttonHeight = minOf(62f, height * 0.18f)
        startButtonHitArea.setBounds(
            (width - buttonWidth) / 2f - 12f,
            height * 0.25f - 12f,
            buttonWidth + 24f,
            buttonHeight + 24f
        )
    }

    override fun dispose() {
        if (::stage.isInitialized) stage.dispose()
    }

    private fun drawNewGameButton(x: Float, y: Float, width: Float, height: Float) {
        assets.shapes.begin(com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType.Filled)
        assets.shapes.setColor(0.035f, 0.055f, 0.08f, 0.94f)
        assets.shapes.rect(x, y, width, height)
        assets.shapes.setColor(gold)
        assets.shapes.rect(x, y, width, 4f)
        assets.shapes.rect(x, y + height - 4f, width, 4f)
        assets.shapes.rect(x, y, 4f, height)
        assets.shapes.rect(x + width - 4f, y, 4f, height)
        assets.shapes.end()
        assets.batch.begin()
        drawCentered(if (seedDialogVisible) "СОЗДАТЬ МИР" else "НОВАЯ ИГРА", x + width / 2f, y + height / 2f + 7f, Color.WHITE)
        assets.batch.end()
    }

    private fun drawSeedDialog(width: Float, height: Float) {
        val panelWidth = minOf(390f, width * 0.88f)
        val panelHeight = 112f
        val x = (width - panelWidth) / 2f
        val y = height * 0.43f
        assets.shapes.begin(com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType.Filled)
        assets.shapes.setColor(0.025f, 0.04f, 0.06f, 0.98f)
        assets.shapes.rect(x, y, panelWidth, panelHeight)
        assets.shapes.setColor(gold)
        assets.shapes.rect(x, y + panelHeight - 3f, panelWidth, 3f)
        assets.shapes.rect(x, y, panelWidth, 3f)
        assets.shapes.rect(x, y, 3f, panelHeight)
        assets.shapes.rect(x + panelWidth - 3f, y, 3f, panelHeight)
        assets.shapes.setColor(0.10f, 0.13f, 0.15f, 1f)
        assets.shapes.rect(x + 20f, y + 24f, panelWidth - 40f, 34f)
        assets.shapes.end()
        assets.batch.begin()
        drawCentered("СИД МИРА (ЦИФРЫ)", width / 2f, y + 82f, Color.WHITE)
        val value = if (seedInput.isEmpty()) "СЛУЧАЙНЫЙ СИД" else seedInput + "_"
        drawCentered(value, width / 2f, y + 37f, Color(0.96f, 0.72f, 0.34f, 1f))
        drawCentered("ENTER - ПРОДОЛЖИТЬ | ESC - ОТМЕНА", width / 2f, y - 22f,
            Color(0.76f, 0.78f, 0.75f, 1f))
        assets.batch.end()
    }

    private fun drawCentered(text: String, x: Float, y: Float, color: Color) {
        val layout = com.badlogic.gdx.graphics.g2d.GlyphLayout(assets.font, text)
        assets.font.color = color
        assets.font.draw(assets.batch, text, x - layout.width / 2f, y)
    }

    private fun drawPixelTitle(centerX: Float, baseline: Float) {
        val glyphs = arrayOf(
            "10001/11011/10101/10101/10001/10001/10001", "10001/10001/01010/00100/00100/00100/00100",
            "11111/00100/00100/00100/00100/00100/00100", "10001/10001/10001/11111/10001/10001/10001",
            "01110/10001/10001/10001/10001/10001/01110", "11110/10001/10001/11110/10100/10010/10001",
            "11111/00100/00100/00100/00100/00100/11111", "01110/10001/10001/11111/10001/10001/10001"
        )
        val scale = (Gdx.graphics.height / 76).coerceIn(5, 10)
        val totalWidth = 8 * 5 * scale + 7 * 2 * scale
        val startX = centerX - totalWidth / 2f
        val startY = baseline - 7 * scale
        assets.shapes.begin(com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType.Filled)
        assets.shapes.setColor(0.11f, 0.075f, 0.04f, 1f)
        drawGlyphs(glyphs, startX + scale, startY - scale, scale)
        assets.shapes.setColor(gold)
        drawGlyphs(glyphs, startX, startY, scale)
        assets.shapes.end()
    }

    private fun drawGlyphs(glyphs: Array<String>, x: Float, y: Float, scale: Int) {
        var cursor = x
        for (glyph in glyphs) {
            val rows = glyph.split('/')
            for (row in 0 until 7) for (column in 0 until 5) {
                if (rows[row][column] == '1') {
                    assets.shapes.rect(cursor + column * scale, y + (6 - row) * scale, scale.toFloat(), scale.toFloat())
                }
            }
            cursor += 7 * scale
        }
    }
}
