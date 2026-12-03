package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.Input
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TerrainViewerCameraControllerTest {
    @Test fun `camera movement clamps to world and updates terrain relative pose`() {
        val controller = TerrainViewerCameraController()
        controller.move(1f) { it == Input.Keys.W }
        assertTrue(controller.worldZ < 305_000.0)
        controller.teleport(349_999.0, 349_999.0)
        controller.move(1f) { it == Input.Keys.W || it == Input.Keys.D }
        assertTrue(controller.worldX in 0.0..350_000.0)
        assertTrue(controller.worldZ in 0.0..350_000.0)
        controller.onGroundSample(true, 125.0)
        assertEquals(745.0, controller.cameraElevationM())
    }

    @Test fun `interest changing keys and home reset are explicit`() {
        val controller = TerrainViewerCameraController()
        var cullingToggles = 0
        assertTrue(controller.handleKey(Input.Keys.NUM_4, 620.0) { cullingToggles++ })
        assertEquals(10_000.0, controller.worldX)
        assertFalse(controller.handleKey(Input.Keys.C, 620.0) { cullingToggles++ })
        assertEquals(1, cullingToggles)
        assertTrue(controller.handleKey(Input.Keys.HOME, 620.0) { cullingToggles++ })
        assertEquals(169_000.0, controller.worldX)
        assertEquals(305_000.0, controller.worldZ)
    }
}
