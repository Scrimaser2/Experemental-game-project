package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.Vector3
import kotlin.math.cos
import kotlin.math.sin

/** LibGDX adapter that applies framework-free viewer camera state on the graphics thread. */
internal object TerrainViewerCameraProjection {
    fun update(camera: PerspectiveCamera, state: TerrainViewerCameraController, width: Float, height: Float) {
        camera.viewportWidth = width; camera.viewportHeight = height
        camera.position.set(0f, state.cameraElevationM().toFloat(), 0f)
        val yaw = Math.toRadians(state.yawDegrees.toDouble())
        val pitch = Math.toRadians(state.pitchDegrees.toDouble())
        camera.direction.set(Vector3((sin(yaw) * cos(pitch)).toFloat(), sin(pitch).toFloat(), (-cos(yaw) * cos(pitch)).toFloat())).nor()
        camera.up.set(Vector3.Y); camera.update()
    }
}
