package com.dungeonMaster.lwjgl3

import com.dungeonMaster.runtime.streaming.InterestSourceId
import com.dungeonMaster.runtime.streaming.SpatialInterest
import com.dungeonMaster.spatial.WorldPosition
import com.dungeonMaster.spatial.WorldSpatialConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SpatialInterestControllerTest {
    @Test
    fun `stationary observer publishes once after runtime accepts interest`() {
        val controller = SpatialInterestController(WorldSpatialConfig(worldExtentM = 1_000.0, chunkSizeM = 100), 2)
        var calls = 0
        val submit: (InterestSourceId, SpatialInterest) -> Unit = { _, interest ->
            calls++
            assertEquals(WorldPosition(125.0, 175.0), interest.position)
            assertEquals(2, interest.activeRadiusChunks)
            assertFalse(interest.prefetchEnabled)
        }

        assertTrue(controller.publishIfChanged(WorldPosition(125.0, 175.0), submit))
        assertFalse(controller.publishIfChanged(WorldPosition(125.0, 175.0), submit))
        assertEquals(1, calls)
    }

    @Test
    fun `only authoritative chunk-boundary movement republishes interest`() {
        val controller = SpatialInterestController(WorldSpatialConfig(worldExtentM = 1_000.0, chunkSizeM = 100), 1)
        val centers = mutableListOf<WorldPosition>()
        val submit: (InterestSourceId, SpatialInterest) -> Unit = { _, interest -> centers += interest.position }

        assertTrue(controller.publishIfChanged(WorldPosition(100.0, 150.0), submit))
        assertFalse(controller.publishIfChanged(WorldPosition(199.0, 199.0), submit))
        assertTrue(controller.publishIfChanged(WorldPosition(200.0, 150.0), submit))
        assertEquals(listOf(WorldPosition(100.0, 150.0), WorldPosition(200.0, 150.0)), centers)
    }

    @Test
    fun `rapid observer movement publishes every crossed chunk once`() {
        val controller = SpatialInterestController(WorldSpatialConfig(worldExtentM = 1_000.0, chunkSizeM = 50), 1)
        val centers = mutableListOf<Long>()
        val submit: (InterestSourceId, SpatialInterest) -> Unit = { _, interest ->
            centers += kotlin.math.floor(interest.position.xMeters / 50.0).toLong()
        }

        // Ten updates per chunk exercise fast motion without relying on frame sleeps.
        repeat(101) { step ->
            controller.publishIfChanged(WorldPosition(step * 5.0, 25.0), submit)
        }

        assertEquals((0L..10L).toList(), centers)
    }

    @Test
    fun `failed manager submission remains retryable and runtime replacement invalidates center`() {
        val controller = SpatialInterestController(WorldSpatialConfig.BASELINE, 3)
        val position = WorldPosition(25.0, 40.0)
        assertThrows(IllegalStateException::class.java) {
            controller.publishIfChanged(position) { _, _ -> error("runtime not ready") }
        }
        var submissions = 0
        assertTrue(controller.publishIfChanged(position) { _, _ -> submissions++ })
        assertFalse(controller.publishIfChanged(position) { _, _ -> submissions++ })
        controller.invalidate()
        assertTrue(controller.publishIfChanged(position) { _, _ -> submissions++ })
        assertEquals(2, submissions)
    }
}
