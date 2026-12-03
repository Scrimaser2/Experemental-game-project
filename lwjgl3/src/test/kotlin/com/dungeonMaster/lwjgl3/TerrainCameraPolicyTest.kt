package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TerrainCameraPolicyTest {
    @Test fun `ground-relative and absolute elevation are viewer policies`() {
        assertEquals(620.0, cameraWorldElevation(-120.0, 740.0))
        assertEquals(620.0, cameraWorldElevation(0.0, 620.0))
        assertEquals(1_120.0, cameraWorldElevation(800.0, 320.0))
        assertEquals(250.0, cameraWorldElevation(null, 620.0, absoluteElevationMode = true, absoluteElevationM = 250.0))
        assertNull(cameraWorldElevation(null, 620.0))
    }
}
