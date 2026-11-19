package com.dungeonMaster.generation

/** Sorted elevation profile used to convert water level to flooded area and storage volume. */
internal class LakeHypsometry(elevationsMeters: FloatArray, private val cellAreaM2: Double) {
    private val elevations = elevationsMeters.sortedArray()
    private val prefixElevation = DoubleArray(elevations.size + 1).also { prefix ->
        elevations.forEachIndexed { index, value -> prefix[index + 1] = prefix[index] + value }
    }

    init {
        require(elevations.isNotEmpty())
        require(cellAreaM2 > 0.0)
    }

    fun areaCellsAt(levelMeters: Float): Int = upperBound(levelMeters)

    fun volumeAt(levelMeters: Float): Double {
        val count = upperBound(levelMeters)
        return (levelMeters.toDouble() * count - prefixElevation[count]).coerceAtLeast(0.0) * cellAreaM2
    }

    /** Inverts V(H) with the pre-sorted profile, bounded by the basin spill elevation. */
    fun levelForVolume(volumeM3: Double, spillElevationMeters: Float): Float {
        require(volumeM3 >= 0.0)
        if (volumeM3 == 0.0) return elevations.first()
        val capped = volumeM3.coerceAtMost(volumeAt(spillElevationMeters))
        var low = elevations.first()
        var high = spillElevationMeters
        repeat(40) {
            val middle = (low + high) * 0.5f
            if (volumeAt(middle) < capped) low = middle else high = middle
        }
        return (low + high) * 0.5f
    }

    private fun upperBound(levelMeters: Float): Int {
        var low = 0
        var high = elevations.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (elevations[middle] <= levelMeters) low = middle + 1 else high = middle
        }
        return low
    }
}
