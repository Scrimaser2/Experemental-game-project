package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.Input
import kotlin.math.cos
import kotlin.math.sin

/** Framework-free camera state and movement policy for the desktop terrain viewer. */
internal class TerrainViewerCameraController {
    var worldX = 169_000.0
        private set
    var worldZ = 305_000.0
        private set
    var cameraHeight = 620.0
        private set
    var absoluteElevationMode = false
        private set
    var absoluteCameraElevationM = 620.0
        private set
    var groundElevationM: Double? = null
        private set
    var groundLoadedForPosition = false
        private set
    var yawDegrees = 0f
        private set
    var pitchDegrees = -42f
        private set

    fun move(delta: Float, isPressed: (Int) -> Boolean) {
        val speed = 700.0 * delta * (cameraHeight / 620.0)
        val radians = Math.toRadians(yawDegrees.toDouble())
        val forwardX = sin(radians); val forwardZ = -cos(radians)
        if (isPressed(Input.Keys.W) || isPressed(Input.Keys.UP)) { worldX += forwardX * speed; worldZ += forwardZ * speed }
        if (isPressed(Input.Keys.S) || isPressed(Input.Keys.DOWN)) { worldX -= forwardX * speed; worldZ -= forwardZ * speed }
        if (isPressed(Input.Keys.A) || isPressed(Input.Keys.LEFT)) { worldX -= forwardZ * speed; worldZ += forwardX * speed }
        if (isPressed(Input.Keys.D) || isPressed(Input.Keys.RIGHT)) { worldX += forwardZ * speed; worldZ -= forwardX * speed }
        worldX = worldX.coerceIn(0.0, WORLD_EXTENT_M); worldZ = worldZ.coerceIn(0.0, WORLD_EXTENT_M)
    }

    fun cameraElevationM(): Double = cameraWorldElevation(groundElevationM, cameraHeight, absoluteElevationMode, absoluteCameraElevationM) ?: cameraHeight

    fun onGroundSample(statusAvailable: Boolean, elevationM: Double?): Boolean {
        groundLoadedForPosition = statusAvailable
        if (!statusAvailable || elevationM == null || groundElevationM == elevationM) return false
        groundElevationM = elevationM
        return true
    }

    fun invalidateGroundAtPosition() { groundLoadedForPosition = false }

    fun teleport(x: Double, z: Double) {
        worldX = x.coerceIn(0.0, WORLD_EXTENT_M); worldZ = z.coerceIn(0.0, WORLD_EXTENT_M)
        groundLoadedForPosition = false
    }

    fun reset() {
        worldX = 169_000.0; worldZ = 305_000.0; cameraHeight = 620.0
        absoluteElevationMode = false; groundLoadedForPosition = false
    }

    /** Returns true when input changes the spatial interest position. */
    fun handleKey(keycode: Int, cameraElevationM: Double, toggleCulling: () -> Unit): Boolean {
        when (keycode) {
            Input.Keys.NUM_1 -> { teleport(169_000.0, 305_000.0); return true }
            Input.Keys.NUM_2 -> { teleport(175_750.0, 304_000.0); return true }
            Input.Keys.NUM_3 -> { teleport(349_500.0, 349_500.0); return true }
            Input.Keys.NUM_4 -> { teleport(10_000.0, 10_000.0); return true }
            Input.Keys.EQUALS, Input.Keys.PLUS, Input.Keys.MINUS -> adjustAltitude(keycode)
            Input.Keys.O -> { absoluteElevationMode = !absoluteElevationMode; absoluteCameraElevationM = cameraElevationM }
            Input.Keys.C -> toggleCulling()
            Input.Keys.HOME -> { reset(); return true }
            Input.Keys.Q -> yawDegrees -= 5f
            Input.Keys.E -> yawDegrees += 5f
            Input.Keys.R -> pitchDegrees = (pitchDegrees - 3f).coerceIn(-78f, -15f)
            Input.Keys.F -> pitchDegrees = (pitchDegrees + 3f).coerceIn(-78f, -15f)
        }
        return false
    }

    private fun adjustAltitude(keycode: Int) {
        val increase = keycode == Input.Keys.MINUS
        if (absoluteElevationMode) {
            absoluteCameraElevationM = if (increase) (absoluteCameraElevationM + 100.0).coerceAtMost(8_000.0)
            else (absoluteCameraElevationM - 100.0).coerceAtLeast(-500.0)
        } else {
            cameraHeight = if (increase) (cameraHeight * 1.18).coerceAtMost(4_000.0)
            else (cameraHeight * .85).coerceAtLeast(20.0)
        }
    }

    private companion object { const val WORLD_EXTENT_M = 350_000.0 }
}
