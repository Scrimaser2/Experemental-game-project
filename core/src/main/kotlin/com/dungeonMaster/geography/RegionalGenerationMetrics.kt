package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

/** Aggregated operation timings for one or more regional generations; no per-cell records are retained. */
data class RegionalStageTiming(val calls: Long, val totalNanos: Long, val maximumNanos: Long)

class RegionalGenerationMetrics {
    private val values = linkedMapOf<String, RegionalStageTiming>()

    @Synchronized
    internal fun record(stage: String, elapsedNanos: Long) {
        require(stage.isNotBlank() && elapsedNanos >= 0)
        val previous = values[stage]
        values[stage] = RegionalStageTiming(
            calls = (previous?.calls ?: 0L) + 1,
            totalNanos = (previous?.totalNanos ?: 0L) + elapsedNanos,
            maximumNanos = maxOf(previous?.maximumNanos ?: 0L, elapsedNanos)
        )
    }

    /** Returns an immutable aggregate snapshot suitable for bounded diagnostic export. */
    @Synchronized
    fun snapshot(): Map<String, RegionalStageTiming> = values.toSortedMap().toMap()
}
