package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.InputAdapter

/** Maps desktop key events to camera and viewer actions while leaving policy in their owners. */
internal class TerrainViewerInputController(
    private val camera: TerrainViewerCameraController,
    private val toggleCulling: () -> Unit,
    private val interestChanged: () -> Unit,
    private val updateCamera: () -> Unit
) : InputAdapter() {
    override fun keyDown(keycode: Int): Boolean {
        val movedInterest = camera.handleKey(keycode, camera.cameraElevationM(), toggleCulling)
        updateCamera()
        if (movedInterest) interestChanged()
        return true
    }
}
