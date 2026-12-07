package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionId
import kotlin.math.floor

/** Complete, canonically ordered regional inputs needed before a chunk is materialized. */
data class ChunkDependencyPlan(
    val bounds: SpatialBounds,
    val footprintRegions: List<RegionId>,
    val sampleRegions: List<RegionId>,
    val anchorRegions: List<RegionId>,
    val constraintRegions: List<RegionId>,
    val sourceAnchorXCoordinatesM: DoubleArray,
    val sourceAnchorYCoordinatesM: DoubleArray
) {
    val regionsToLoad: List<RegionId> = (footprintRegions + sampleRegions + anchorRegions + constraintRegions)
        .distinct().sortedWith(compareBy<RegionId> { it.y }.thenBy { it.x })
}

/** Resolves all regional dependencies for one materialization without reading provider data. */
class ChunkDependencyResolver(private val spatial: L1SpatialContract, private val config: ChunkConfig) {
    private val coordinates = WorldCoordinateSystem(spatial.coordinates.config.copy(chunkSizeM = config.chunkSizeM))

    fun resolve(key: ChunkKey): ChunkDependencyPlan {
        val bounds = coordinates.chunkBounds(key) ?: throw IllegalArgumentException("Chunk outside world")
        val sampleXCount = kotlin.math.ceil((bounds.maxX - bounds.minX) / config.sampleSpacingM).toLong() + 1L
        val sampleYCount = kotlin.math.ceil((bounds.maxY - bounds.minY) / config.sampleSpacingM).toLong() + 1L
        require(sampleXCount <= config.maximumSamples && sampleYCount <= config.maximumSamples &&
            sampleXCount <= config.maximumSamples / sampleYCount) {
            "Chunk grid exceeds maximum sample count ${config.maximumSamples}"
        }
        val cell = spatial.cellSizeM.toDouble()
        val anchorXs = anchorAxis(bounds.minX, bounds.maxX, cell, spatial.worldExtentM)
        val anchorYs = anchorAxis(bounds.minY, bounds.maxY, cell, spatial.worldExtentM)
        val sampleXs = sampleAxis(bounds.minX, bounds.maxX, config.sampleSpacingM)
        val sampleYs = sampleAxis(bounds.minY, bounds.maxY, config.sampleSpacingM)
        val sampleRegions = linkedSetOf<RegionId>()
        sampleYs.forEach { y -> sampleXs.forEach { x -> sampleRegions += spatial.regionAt(WorldPosition(x, y)) } }
        val anchorRegions = linkedSetOf<RegionId>()
        anchorYs.forEach { y -> anchorXs.forEach { x -> anchorRegions += spatial.regionAt(WorldPosition(x, y)) } }

        val radius = config.constraintInfluenceRadiusM
        val constraintBounds = SpatialBounds((bounds.minX - radius).coerceAtLeast(0.0),
            (bounds.minY - radius).coerceAtLeast(0.0), (bounds.maxX + radius).coerceAtMost(spatial.worldExtentM),
            (bounds.maxY + radius).coerceAtMost(spatial.worldExtentM))
        return ChunkDependencyPlan(bounds,
            regionsIntersecting(bounds),
            sampleRegions.sortedWith(regionOrder),
            anchorRegions.sortedWith(regionOrder),
            regionsIntersecting(constraintBounds),
            anchorXs,
            anchorYs)
    }

    private fun regionsIntersecting(bounds: SpatialBounds): List<RegionId> {
        val maxX = Math.nextDown(bounds.maxX)
        val maxY = Math.nextDown(bounds.maxY)
        if (maxX < bounds.minX || maxY < bounds.minY) return emptyList()
        val first = spatial.regionAt(WorldPosition(bounds.minX, bounds.minY))
        val last = spatial.regionAt(WorldPosition(maxX, maxY))
        val result = ArrayList<RegionId>()
        for (y in first.y..last.y) for (x in first.x..last.x) {
            val region = RegionId(x, y)
            val regionBounds = spatial.regionGridBounds(region)
            if (regionBounds.minX < bounds.maxX && bounds.minX < regionBounds.maxX &&
                regionBounds.minY < bounds.maxY && bounds.minY < regionBounds.maxY) result += region
        }
        return result
    }

    private fun anchorAxis(min: Double, max: Double, cell: Double, worldExtent: Double): DoubleArray {
        val first = floor(min / cell).toInt() - 1
        val last = floor(max / cell).toInt() + 1
        return (first..last).asSequence().map { (it * cell + cell / 2.0).coerceIn(0.0, worldExtent) }
            .distinct().sorted().toList().toDoubleArray()
    }

    private fun sampleAxis(min: Double, max: Double, spacing: Int): DoubleArray {
        val count = kotlin.math.ceil((max - min) / spacing).toLong() + 1L
        return DoubleArray(count.toInt()) { index -> if (index.toLong() == count - 1L) max else min + index * spacing }
    }

    private companion object {
        val regionOrder = compareBy<RegionId> { it.y }.thenBy { it.x }
    }
}
