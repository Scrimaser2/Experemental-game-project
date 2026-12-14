package com.dungeonMaster.generation

import kotlin.math.ln

/** Converts discharge relative to the river threshold into a visual half-width in pixels. */
internal object RiverWidthResolver {
    fun radiusPixels(accumulatedFlowM3PerYear: Float, riverThresholdM3PerYear: Float): Float {
        require(riverThresholdM3PerYear > 0f)
        val relativeCatchment = (accumulatedFlowM3PerYear / riverThresholdM3PerYear).coerceAtLeast(1f)
        return (2.2f + ln(relativeCatchment) * 1.45f).coerceIn(2.4f, 8.5f)
    }
}
