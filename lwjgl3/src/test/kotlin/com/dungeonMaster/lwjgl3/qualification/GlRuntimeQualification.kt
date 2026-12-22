package com.dungeonMaster.lwjgl3.qualification

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.dungeonMaster.GameAssets
import com.dungeonMaster.Main
import com.dungeonMaster.MenuScreen
import com.dungeonMaster.WorldMapScreen
import java.io.File
import java.security.MessageDigest

/**
 * Real OpenGL runtime qualification for the menu and world screens. It drives the
 * production [Main] application through the actual input processor, captures real
 * framebuffer pixels at deterministic frame boundaries, and records observable
 * resource ownership facts. Nondeterministic frames (time-derived seed) are marked
 * explicitly and excluded from cross-worktree pixel comparison.
 */
object GlRuntimeQualification {
    @JvmStatic
    fun main(args: Array<String>) {
        val output = File(args.getOrElse(0) { "build/gl-qualification" }).apply { mkdirs() }
        val configuration = Lwjgl3ApplicationConfiguration().apply {
            setTitle("Phase 3B.4a.5.5 GL qualification")
            setWindowedMode(1920, 1080)
            useVsync(false)
            setForegroundFPS(60)
            setInitialVisible(false)
            disableAudio(true)
        }
        Lwjgl3Application(QualificationListener(output), configuration)
    }

    private class QualificationListener(private val output: File) : ApplicationListener {
        private val game = Main()
        private val checkpoints = mutableListOf<Checkpoint>()
        private val captures = mutableListOf<Capture>()
        private val glErrors = mutableListOf<String>()
        private var frame = 0
        private var failed = false
        private var randomSeedLow = 0L
        private var randomSeedHigh = 0L
        private var initialWorldTextureHandle = 0
        private var firstWorldTextureHandle = 0
        private var secondWorldTextureHandle = 0
        private var firstMenu: MenuScreen? = null
        private var firstMenuProgramHandle = 0
        private var windowWidth = 0
        private var windowHeight = 0
        private var backBufferWidth = 0
        private var backBufferHeight = 0
        private var glVendor = ""
        private var glRenderer = ""
        private var glVersion = ""

        override fun create() {
            game.create()
            firstMenu = game.screen as MenuScreen
            firstMenuProgramHandle = stageProgramHandle(firstMenu!!)
            check(firstMenuProgramHandle != 0 && Gdx.gl.glIsProgram(firstMenuProgramHandle), "menu stage program must be live")
            glVendor = Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_VENDOR).orEmpty()
            glRenderer = Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_RENDERER).orEmpty()
            glVersion = Gdx.gl.glGetString(com.badlogic.gdx.graphics.GL20.GL_VERSION).orEmpty()
            record("create", "screen=${screenName()} input=${inputProcessorName()} glError=${glError()} vendor=$glVendor renderer=$glRenderer version=$glVersion")
            initialWorldTextureHandle = assets().worldMap.textureObjectHandle
        }

        override fun render() {
            game.render()
            frame++
            try {
                step(frame)
            } catch (failure: Throwable) {
                failed = true
                record("FAILURE", "frame=$frame ${failure::class.java.name}: ${failure.message}")
                Gdx.app.exit()
            }
        }

        private fun step(frame: Int) {
            when (frame) {
                5 -> {
                    capture("01-menu-initial")
                    check(screenName() == "MenuScreen", "initial screen must be MenuScreen")
                    check(assets().worldMap.textureObjectHandle == initialWorldTextureHandle, "menu must not replace the shared world texture")
                    val rightX = (Gdx.graphics.width / 2).toInt()
                    val rightY = (Gdx.graphics.height - (Gdx.graphics.height * 0.25f + minOf(62f, Gdx.graphics.height * 0.18f) / 2f)).toInt()
                    val accepted = Gdx.input.inputProcessor.touchDown(rightX, rightY, 0, Input.Buttons.RIGHT)
                    Gdx.input.inputProcessor.touchUp(rightX, rightY, 0, Input.Buttons.RIGHT)
                    check(!accepted, "right button must not be accepted by the start hit area")
                    record("rightClick", "accepted=$accepted dialog=${menuField("seedDialogVisible")}")
                }
                6 -> dispatchKeyDown(Input.Keys.ENTER)
                9 -> {
                    capture("02-seed-dialog")
                    check(screenName() == "MenuScreen", "seed dialog must not transition the world")
                    check(menuField("seedDialogVisible") == true, "seed dialog must be visible")
                    val backspace = dispatchKeyDown(Input.Keys.BACKSPACE)
                    check(backspace && menuField("seedInput") == "", "Backspace on an empty seed stays empty and is consumed")
                    check(dispatchKeyTyped('A'), "non-digit typing is consumed while the dialog is visible")
                    check(menuField("seedInput") == "", "non-digit typing must not append")
                    typeSeed("24301")
                }
                10 -> {
                    check(dispatchKeyDown(Input.Keys.BACKSPACE), "Backspace is consumed")
                    check(menuField("seedInput") == "2430", "Backspace removes one character")
                    dispatchKeyTyped('1')
                    check(menuField("seedInput") == "24301", "digit typing appends")
                    repeat(20) { dispatchKeyTyped('7') }
                    val capped = menuField("seedInput") as String
                    check(capped.length == 18 && capped.startsWith("24301") && capped.all { it in '0'..'9' }, "seed input is capped at 18 characters")
                    repeat(18) { dispatchKeyDown(Input.Keys.BACKSPACE) }
                    check(menuField("seedInput") == "", "seed input is fully editable")
                    check(dispatchKeyDown(Input.Keys.ESCAPE), "Escape is consumed while visible")
                    check(menuField("seedDialogVisible") == false, "Escape closes the dialog")
                }
                11 -> dispatchKeyDown(Input.Keys.ENTER)
                12 -> typeSeed("24301")
                13 -> {
                    capture("03-seed-dialog-typed")
                    check(menuField("seedInput") == "24301", "typed seed must be retained after reopening")
                    check(captures.last().pngSha256 != captures.first { it.id == "02-seed-dialog" }.pngSha256, "typed dialog must differ from the empty dialog")
                    dispatchKeyDown(Input.Keys.ENTER)
                }
                16 -> {
                    check(screenName() == "WorldMapScreen", "ENTER must start the world once")
                    val worldScreen = game.screen as WorldMapScreen
                    check(worldScreen.privateField("seed") == 24301L, "world screen must carry the typed seed")
                    firstWorldTextureHandle = assets().worldMap.textureObjectHandle
                    check(firstWorldTextureHandle != 0, "world texture must be uploaded")
                    check(firstWorldTextureHandle != initialWorldTextureHandle, "new world must replace the previous texture")
                    check(initialWorldTextureHandle != 0, "recorded previous handle must have been live")
                    check(Gdx.gl.glIsTexture(firstWorldTextureHandle), "replacement world texture must be a live GL texture")
                    check(!Gdx.gl.glIsTexture(initialWorldTextureHandle), "replaced world texture must be deleted exactly once")
                    check(!assetsDisposed(), "shared assets must survive the screen switch")
                    assertNearestFilters()
                    check(!Gdx.gl.glIsProgram(firstMenuProgramHandle), "menu stage program must be disposed on screen switch")
                    check(Gdx.gl.glIsProgram(batchProgramHandle(assets().batch)), "shared sprite batch program must stay alive")
                    check(inputProcessorName() != "com.badlogic.gdx.InputMultiplexer", "world screen owns its own input processor")
                }
                17 -> capture("04-world-first")
                18 -> {
                    val worldScreen = game.screen as WorldMapScreen
                    val cameraX = worldScreen.privateField("cameraX") as Float
                    val cameraY = worldScreen.privateField("cameraY") as Float
                    val zoom = worldScreen.privateField("zoom") as Float
                    val processor = Gdx.input.inputProcessor
                    processor.touchDown(960, 540, 0, Input.Buttons.LEFT)
                    processor.touchDragged(1060, 590, 0)
                    processor.touchUp(1060, 590, 0, Input.Buttons.LEFT)
                    processor.scrolled(0f, 1f)
                    val movedX = worldScreen.privateField("cameraX") as Float
                    val movedY = worldScreen.privateField("cameraY") as Float
                    val zoomed = worldScreen.privateField("zoom") as Float
                    check(cameraX != movedX || cameraY != movedY, "drag must move the world camera")
                    check(zoomed != zoom, "scroll must change the zoom")
                    record("drag", "cameraBefore=$cameraX,$cameraY cameraAfter=$movedX,$movedY zoomBefore=$zoom zoomAfter=$zoomed")
                }
                20 -> capture("05-world-panned")
                21 -> Gdx.graphics.setWindowedMode(1280, 720)
                24 -> {
                    capture("06-world-resized")
                    check(Gdx.graphics.width == 1280 && Gdx.graphics.height == 720, "window must resize to the second supported size")
                }
                25 -> dispatchKeyDown(Input.Keys.ESCAPE)
                28 -> {
                    check(screenName() == "MenuScreen", "Escape must return to the menu")
                    capture("07-menu-returned")
                    val menu = game.screen as MenuScreen
                    val hitArea = menu.privateField("startButtonHitArea") as Actor
                    val bounds = "${hitArea.x},${hitArea.y},${hitArea.width},${hitArea.height}"
                    menu.resize(0, 0)
                    menu.resize(-5, 10)
                    val after = "${hitArea.x},${hitArea.y},${hitArea.width},${hitArea.height}"
                    check(bounds == after, "invalid sizes must be a no-op")
                    record("invalidResize", "bounds=$bounds after=$after")
                }
                29 -> clickStartButton()
                31 -> {
                    capture("08-menu-dialog-after-return")
                    check(menuField("seedDialogVisible") == true, "click must reopen the seed dialog")
                    check(menuField("seedInput") == "", "reopened dialog must reset the seed input")
                    randomSeedLow = System.currentTimeMillis()
                    dispatchKeyDown(Input.Keys.ENTER)
                    randomSeedHigh = System.currentTimeMillis()
                }
                35 -> {
                    check(screenName() == "WorldMapScreen", "empty seed ENTER must still start the world")
                    randomSeedHigh = System.currentTimeMillis()
                    val seed = (game.screen as WorldMapScreen).privateField("seed") as Long
                    check(seed in randomSeedLow..randomSeedHigh, "time fallback seed $seed must be inside [$randomSeedLow,$randomSeedHigh]")
                    secondWorldTextureHandle = assets().worldMap.textureObjectHandle
                    check(secondWorldTextureHandle != 0 && secondWorldTextureHandle != firstWorldTextureHandle, "second world must replace the first texture")
                    check(Gdx.gl.glIsTexture(secondWorldTextureHandle), "second world texture must be a live GL texture")
                    check(!Gdx.gl.glIsTexture(firstWorldTextureHandle), "first world texture must be deleted on replacement")
                    capture("09-world-time-seed", deterministic = false)
                }
                36 -> dispatchKeyDown(Input.Keys.ESCAPE)
                39 -> {
                    check(screenName() == "MenuScreen", "second Escape must return to the menu")
                    capture("10-menu-final")
                }
                41 -> {
                    check(glError() == 0, "no GL error before shutdown")
                    record("shutdown", "screen=${screenName()} worldHandle=${assets().worldMap.textureObjectHandle}")
                    Gdx.app.exit()
                }
            }
        }

        override fun resize(width: Int, height: Int) {
            record("resize", "width=$width height=$height backBuffer=${Gdx.graphics.backBufferWidth}x${Gdx.graphics.backBufferHeight}")
        }

        override fun pause() {}
        override fun resume() {}

        override fun dispose() {
            try {
                game.dispose()
                val assets = assets()
                val worldHandle = assets.worldMap.textureObjectHandle
                val atlasHandle = assets.terrainAtlas.textureObjectHandle
                val backgroundHandle = assets.menuBackground.textureObjectHandle
                val fontHandle = assets.font.region.texture.textureObjectHandle
                val atlasPixmap = assets.privateField("terrainAtlasPixmap") as Pixmap
                check(worldHandle == 0, "world texture must be released on dispose")
                check(atlasHandle == 0, "terrain atlas texture must be released on dispose")
                check(backgroundHandle == 0, "menu background must be released on dispose")
                check(fontHandle == 0, "font texture must be released on dispose")
                check(atlasPixmap.isDisposed, "terrain atlas pixmap must be released on dispose")
                record("dispose", "world=$worldHandle atlas=$atlasHandle background=$backgroundHandle font=$fontHandle atlasPixmapDisposed=${atlasPixmap.isDisposed}")
            } finally {
                writeReport()
            }
        }

        private fun typeSeed(seed: String) {
            val keycodes = mapOf('0' to Input.Keys.NUM_0, '1' to Input.Keys.NUM_1, '2' to Input.Keys.NUM_2, '3' to Input.Keys.NUM_3, '4' to Input.Keys.NUM_4, '5' to Input.Keys.NUM_5)
            for (character in seed) {
                dispatchKeyDown(keycodes.getValue(character))
                dispatchKeyTyped(character)
            }
        }

        private fun clickStartButton() {
            val width = Gdx.graphics.width.toFloat()
            val height = Gdx.graphics.height.toFloat()
            val buttonWidth = minOf(310f, width * 0.78f)
            val buttonHeight = minOf(62f, height * 0.18f)
            val screenX = (width / 2f).toInt()
            val screenY = (height - (height * 0.25f + buttonHeight / 2f)).toInt()
            val processor = Gdx.input.inputProcessor
            val down = processor.touchDown(screenX, screenY, 0, Input.Buttons.LEFT)
            val up = processor.touchUp(screenX, screenY, 0, Input.Buttons.LEFT)
            record("click", "x=$screenX y=$screenY buttonWidth=$buttonWidth down=$down up=$up")
            check(down, "start button hit area must accept the click")
        }

        private fun dispatchKeyDown(keycode: Int): Boolean {
            val handled = Gdx.input.inputProcessor.keyDown(keycode)
            record("keyDown", "key=$keycode handled=$handled")
            return handled
        }

        private fun dispatchKeyTyped(character: Char): Boolean {
            val handled = Gdx.input.inputProcessor.keyTyped(character)
            record("keyTyped", "char=$character handled=$handled")
            return handled
        }

        private fun capture(id: String, deterministic: Boolean = true) {
            val width = Gdx.graphics.backBufferWidth
            val height = Gdx.graphics.backBufferHeight
            windowWidth = Gdx.graphics.width
            windowHeight = Gdx.graphics.height
            backBufferWidth = width
            backBufferHeight = height
            val pixmap = Pixmap.createFromFrameBuffer(0, 0, width, height)
            try {
                val file = File(output, "$id.png")
                PixmapIO.writePNG(FileHandle(file), pixmap)
                val bytes = file.readBytes()
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                val colorSamples = sampleColors(pixmap)
                captures += Capture(id, width, height, digest, deterministic, colorSamples)
                record("capture", "id=$id size=${width}x$height pngSha256=$digest deterministic=$deterministic samples=$colorSamples")
            } finally {
                pixmap.dispose()
            }
        }

        private fun sampleColors(pixmap: Pixmap): String {
            val points = listOf(
                0 to 0,
                pixmap.width / 2 to pixmap.height / 2,
                pixmap.width / 4 to pixmap.height / 3,
                pixmap.width / 2 to pixmap.height / 4,
                pixmap.width - 1 to pixmap.height - 1
            )
            return points.joinToString("|") { (x, y) -> "%08x".format(pixmap.getPixel(x, y)) }
        }

        private fun assertNearestFilters() {
            val assets = assets()
            check(assets.worldMap.minFilter == Texture.TextureFilter.Nearest && assets.worldMap.magFilter == Texture.TextureFilter.Nearest, "world texture must use nearest filtering")
            check(assets.terrainAtlas.minFilter == Texture.TextureFilter.Nearest && assets.terrainAtlas.magFilter == Texture.TextureFilter.Nearest, "atlas must use nearest filtering")
        }

        private fun stageProgramHandle(menu: MenuScreen): Int {
            val stage = menu.privateField("stage") as Stage
            return batchProgramHandle(stage.batch)
        }

        private fun batchProgramHandle(batch: com.badlogic.gdx.graphics.g2d.Batch): Int =
            (batch as com.badlogic.gdx.graphics.g2d.SpriteBatch).shader.handle

        private fun assets(): GameAssets = game.assets

        private fun assetsDisposed(): Boolean =
            assets().worldMap.textureObjectHandle == 0 || assets().terrainAtlas.textureObjectHandle == 0

        private fun menuField(name: String): Any? = (game.screen as MenuScreen).privateField(name)

        private fun screenName(): String = game.screen?.javaClass?.simpleName ?: "null"

        private fun inputProcessorName(): String = Gdx.input.inputProcessor?.javaClass?.name ?: "null"

        private fun glError(): Int {
            val error = Gdx.gl.glGetError()
            if (error != 0) glErrors += "frame=$frame error=0x${Integer.toHexString(error)}"
            return error
        }

        private fun check(condition: Boolean, message: String) {
            if (!condition) throw IllegalStateException(message)
        }

        private fun record(event: String, detail: String) {
            checkpoints += Checkpoint(frame, event, detail)
        }

        private fun writeReport() {
            val report = StringBuilder()
            report.appendLine("{")
            report.appendLine("  \"schema\": \"gl-runtime-qualification/1\",")
            report.appendLine("  \"failed\": $failed,")
            report.appendLine("  \"window\": {\"width\": $windowWidth, \"height\": $windowHeight, \"backBufferWidth\": $backBufferWidth, \"backBufferHeight\": $backBufferHeight},")
            report.appendLine("  \"gl\": {")
            report.appendLine("    \"vendor\": \"${escape(glVendor)}\",")
            report.appendLine("    \"renderer\": \"${escape(glRenderer)}\",")
            report.appendLine("    \"version\": \"${escape(glVersion)}\"")
            report.appendLine("  },")
            report.appendLine("  \"glErrors\": [${glErrors.joinToString(",") { "\"${escape(it)}\"" }}],")
            report.appendLine("  \"captures\": [")
            captures.forEachIndexed { index, capture ->
                val comma = if (index == captures.lastIndex) "" else ","
                report.appendLine("    {\"id\": \"${capture.id}\", \"width\": ${capture.width}, \"height\": ${capture.height}, \"pngSha256\": \"${capture.pngSha256}\", \"deterministic\": ${capture.deterministic}, \"colorSamples\": \"${capture.colorSamples}\"}$comma")
            }
            report.appendLine("  ],")
            report.appendLine("  \"events\": [")
            checkpoints.forEachIndexed { index, checkpoint ->
                val comma = if (index == checkpoints.lastIndex) "" else ","
                report.appendLine("    {\"frame\": ${checkpoint.frame}, \"event\": \"${escape(checkpoint.event)}\", \"detail\": \"${escape(checkpoint.detail)}\"}$comma")
            }
            report.appendLine("  ]")
            report.appendLine("}")
            File(output, "gl-runtime-report.json").writeText(report.toString(), Charsets.UTF_8)
            if (failed) throw IllegalStateException("GL runtime qualification failed")
        }

    }

    private data class Checkpoint(val frame: Int, val event: String, val detail: String)
    private data class Capture(val id: String, val width: Int, val height: Int, val pngSha256: String, val deterministic: Boolean, val colorSamples: String)
}

private fun Any.privateField(name: String): Any? {
    var type: Class<*> = javaClass
    while (type != Any::class.java) {
        try {
            val field = type.getDeclaredField(name)
            field.isAccessible = true
            return field.get(this)
        } catch (_: NoSuchFieldException) {
            type = type.superclass
        }
    }
    throw NoSuchFieldException(name)
}

private val Texture.textureObjectHandle: Int get() = getTextureObjectHandle()

private fun escape(value: String?): String = value.orEmpty().replace("\\", "\\\\").replace("\"", "\\\"")
