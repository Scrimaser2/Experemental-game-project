package com.dungeonMaster.lwjgl3

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class TerrainViewerPerformanceMonitorTest {
    @Test
    fun `rolling frame samples are bounded and first visible time is stable`() {
        val monitor = TerrainViewerPerformanceMonitor(capacity = 3)
        assertNull(monitor.snapshot().firstTerrainVisibleMs)
        monitor.recordFrameProcessing(1_000_000L)
        monitor.recordFrameProcessing(3_000_000L)
        monitor.recordFrameProcessing(2_000_000L)
        monitor.recordFirstTerrainVisible(1_000_000_000L, 1_123_000_000L)
        var metrics = monitor.snapshot()
        assertEquals(2.0, metrics.medianFrameMs)
        assertEquals(3.0, metrics.p95FrameMs)
        assertEquals(123.0, metrics.firstTerrainVisibleMs)

        monitor.recordFrameProcessing(10_000_000L)
        monitor.recordFirstTerrainVisible(1_000_000_000L, 1_500_000_000L)
        metrics = monitor.snapshot()
        assertEquals(3.0, metrics.medianFrameMs)
        assertEquals(10.0, metrics.p95FrameMs)
        assertEquals(123.0, metrics.firstTerrainVisibleMs)
    }

    @Test
    fun `history capacity must be positive`() {
        assertThrows(IllegalArgumentException::class.java) { TerrainViewerPerformanceMonitor(0) }
    }
}
