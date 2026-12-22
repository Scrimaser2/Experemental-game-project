package com.dungeonMaster.generation

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.utils.GdxNativesLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.io.File

/**
 * Native ownership at the [TileResolver.resolvePixmap] boundary. The allocator seam
 * is internal and drives the same production painting path; the injected Pixmap is a
 * real native map that fails at a controlled pixel-draw boundary, so disposal can be
 * observed exactly instead of inferred from memory statistics.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TileResolverOwnershipTest {
    @BeforeAll
    fun loadNatives() {
        GdxNativesLoader.load()
    }

    @Test
    fun `successful resolve transfers a caller-owned map and leaves the atlas intact`() {
        val atlas = loadAtlas()
        val world = WorldModelGenerator(16).generate(WorldSeed(7))
        val map = TileResolver.resolvePixmap(atlas, world.fields, world.biomes, world.hydrology, world.seed)
        try {
            assertFalse(map.isDisposed)
            assertTrue(map.width > 0 && map.height > 0)
            assertFalse(atlas.isDisposed)
            atlas.getPixel(0, 0)
        } finally {
            map.dispose()
        }
        assertTrue(map.isDisposed)
        atlas.dispose()
    }

    @Test
    fun `painting failure disposes the allocated map exactly once and keeps the borrowed atlas valid`() {
        val atlas = loadAtlas()
        val world = WorldModelGenerator(32).generate(WorldSeed(1))
        val failing = FailingPixmap(world.size * 32, world.size * 32, failAfterDraws = 64)
        val failure = assertThrows(IllegalStateException::class.java) {
            TileResolver.resolvePixmap(atlas, world.fields, world.biomes, world.hydrology, world.seed) { _, _ -> failing }
        }
        assertEquals("injected painting failure", failure.message)
        assertEquals(1, failing.disposeCount, "owned map must be disposed exactly once")
        assertTrue(failing.isDisposed)
        assertFalse(atlas.isDisposed, "borrowed atlas must stay alive")
        atlas.getPixel(0, 0)
        atlas.dispose()
    }

    private fun loadAtlas(): Pixmap {
        val file = System.getProperty("renderQualification.atlas")?.let(::File) ?: File("../assets/sprites/terrain_atlas.png")
        val bytes = file.readBytes()
        return Pixmap(bytes, 0, bytes.size)
    }

    /** Real native Pixmap that fails after a controlled number of pixel writes and counts disposal. */
    private class FailingPixmap(width: Int, height: Int, private val failAfterDraws: Int) :
        Pixmap(width, height, Pixmap.Format.RGBA8888) {
        private var draws = 0
        var disposeCount = 0
            private set

        override fun drawPixel(x: Int, y: Int, color: Int) {
            if (++draws > failAfterDraws) throw IllegalStateException("injected painting failure")
            super.drawPixel(x, y, color)
        }

        override fun dispose() {
            disposeCount++
            super.dispose()
        }
    }
}
