package com.dungeonMaster.terrainresearch

import com.dungeonMaster.rendering.terrain.TerrainShaderSources
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TerrainShaderSourcesTest {
    @Test fun `terrain shaders load from rendering classpath with expected bindings`() {
        assertTrue(TerrainShaderSources.vertex.contains("u_projView"))
        assertTrue(TerrainShaderSources.vertex.contains("a_position"))
        assertTrue(TerrainShaderSources.fragment.contains("u_lightDir"))
        assertTrue(TerrainShaderSources.fragment.contains("u_restricted"))
    }
}
