package com.dungeonMaster.geography

import com.dungeonMaster.generation.GeneratedWorld

/**
 * Owns the newly allocated parent and refined elevation arrays until the caller consumes them.
 * Arrays are intentionally transferred without copying into the regional result assembly path.
 */
internal data class RegionalElevationField(
    val parentElevationM: DoubleArray,
    val originalElevationM: DoubleArray
)

/** Builds the regional L0 parent samples and canonical refined L1 terrain samples. */
internal class RegionalElevationFieldBuilder {
    fun build(
        world: GeneratedWorld,
        bounds: OwnedRegionBounds,
        cellSizeM: Int,
        detail2KmPeakAmplitudeM: Double,
        detail1KmPeakAmplitudeM: Double
    ): RegionalElevationField {
        val width = kotlin.math.floor((bounds.maxX - bounds.minX) / cellSizeM).toInt()
        val height = kotlin.math.floor((bounds.maxY - bounds.minY) / cellSizeM).toInt()
        val count = width * height
        val parentElevation = DoubleArray(count)
        val originalElevation = DoubleArray(count)
        var index = 0
        for (y in 0 until height) for (x in 0 until width) {
            val wx = bounds.minX + (x + .5) * cellSizeM
            val wy = bounds.minY + (y + .5) * cellSizeM
            parentElevation[index] = HierarchyPhase3A.sampleParentElevation(world, wx, wy)
            originalElevation[index] = HierarchyPhase3A.sampleTerrain(
                world, wx, wy, detail2KmPeakAmplitudeM, detail1KmPeakAmplitudeM
            )
            index++
        }
        return RegionalElevationField(parentElevation, originalElevation)
    }
}
