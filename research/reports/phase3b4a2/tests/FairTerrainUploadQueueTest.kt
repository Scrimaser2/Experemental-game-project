package com.dungeonMaster.terrainresearch

import com.dungeonMaster.rendering.terrain.FairTerrainUploadQueue
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class FairTerrainUploadQueueTest {
    @Test
    fun `saturation is explicit and deferred head cannot block later admissible work`() {
        val queue = FairTerrainUploadQueue<String>(3)
        assertTrue(queue.offer("deferred"))
        assertTrue(queue.offer("admissible"))
        assertTrue(queue.offer("later"))
        assertFalse(queue.offer("overflow"))

        val frameAttempts = queue.size
        assertEquals("deferred", queue.poll())
        queue.defer("deferred")
        assertEquals("admissible", queue.poll())
        assertEquals("later", queue.poll())
        assertEquals(1, queue.size)
        assertEquals(frameAttempts, 3)

        // The deferred item remains for the next frame and can progress then.
        assertEquals("deferred", queue.poll())
    }

    @Test
    fun `stale requests can be removed without losing retained requests`() {
        val queue = FairTerrainUploadQueue<Int>(4)
        listOf(1, 2, 3).forEach { assertTrue(queue.offer(it)) }
        assertEquals(2, queue.removeIf { it < 3 })
        assertEquals(3, queue.poll())
        assertNull(queue.poll())
    }
}
