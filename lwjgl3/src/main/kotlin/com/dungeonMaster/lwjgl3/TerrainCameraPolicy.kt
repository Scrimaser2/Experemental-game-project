package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

/** Applies the viewer's camera altitude policy to an authoritative terrain sample. */
internal fun cameraWorldElevation(
    groundElevationM: Double?,
    altitudeAboveGroundM: Double,
    absoluteElevationMode: Boolean = false,
    absoluteElevationM: Double = altitudeAboveGroundM
): Double? {
    require(altitudeAboveGroundM.isFinite() && absoluteElevationM.isFinite())
    if (absoluteElevationMode) return absoluteElevationM
    val ground = groundElevationM ?: return null
    require(ground.isFinite())
    return ground + altitudeAboveGroundM
}
