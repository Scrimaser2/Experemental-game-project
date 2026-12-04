package com.dungeonMaster.lwjgl3

import com.dungeonMaster.spatial.ChunkKey
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class InterestPublicationTrackerTest {
    @Test
    fun `delayed runtime does not mark interest until submission and stationary observer submits once`() {
        val tracker = InterestPublicationTracker()
        val center = ChunkKey(0, 0)
        assertNull(tracker.lastPublished)
        var submissions = 0
        tracker.publishIfChanged(center) { submissions++ }
        assertFalse(tracker.publishIfChanged(center) { submissions++ })
        assertEquals(1, submissions)
    }

    @Test
    fun `failed submission and runtime replacement permit retry`() {
        val tracker = InterestPublicationTracker()
        val center = ChunkKey(3, 4)
        assertThrows(IllegalStateException::class.java) {
            tracker.publishIfChanged(center) { error("not ready") }
        }
        assertNull(tracker.lastPublished)
        tracker.publishIfChanged(center) { }
        tracker.invalidate()
        assertNull(tracker.lastPublished)
        assertTrue(tracker.publishIfChanged(center) { })
    }
}
