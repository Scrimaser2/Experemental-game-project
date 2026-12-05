package com.dungeonMaster.lwjgl3

/** Bounded render-thread telemetry; snapshots contain no mutable history references. */
internal class TerrainViewerPerformanceMonitor(private val capacity: Int = 240) {
    private val frameMillis = DoubleArray(capacity)
    private var sampleCount = 0
    private var nextSample = 0
    private var firstTerrainVisibleMs: Double? = null

    init { require(capacity > 0) }

    fun recordFrameProcessing(nanos: Long) {
        frameMillis[nextSample] = nanos.coerceAtLeast(0L) / 1_000_000.0
        nextSample = (nextSample + 1) % capacity
        sampleCount = (sampleCount + 1).coerceAtMost(capacity)
    }

    fun recordFirstTerrainVisible(startedNanos: Long, observedNanos: Long) {
        if (firstTerrainVisibleMs == null) {
            firstTerrainVisibleMs = (observedNanos - startedNanos).coerceAtLeast(0L) / 1_000_000.0
        }
    }

    fun snapshot(): TerrainViewerPerformanceSnapshot {
        if (sampleCount == 0) return TerrainViewerPerformanceSnapshot(0.0, 0.0, firstTerrainVisibleMs)
        val ordered = frameMillis.copyOf(sampleCount)
        ordered.sort()
        val p95Index = (sampleCount * .95).toInt().coerceAtMost(sampleCount - 1)
        return TerrainViewerPerformanceSnapshot(ordered[sampleCount / 2], ordered[p95Index], firstTerrainVisibleMs)
    }
}

internal data class TerrainViewerPerformanceSnapshot(
    val medianFrameMs: Double,
    val p95FrameMs: Double,
    val firstTerrainVisibleMs: Double?
)
