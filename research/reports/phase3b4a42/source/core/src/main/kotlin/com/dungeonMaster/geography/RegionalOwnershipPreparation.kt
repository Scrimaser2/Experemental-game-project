package com.dungeonMaster.geography

import kotlin.math.ceil
import kotlin.math.floor

internal data class RegionalOwnershipPlan(
    val ownership: RegionOwnership,
    val regionIds: List<RegionId>
)

/** Assigns physical parent raster cells to regions using the established closed-world edge rule. */
internal object RegionalOwnershipPreparation {
    fun prepare(
        size: Int,
        spacing: Double,
        worldExtentM: Double,
        regionSizeM: Double,
        regionEnumeration: List<RegionId>?
    ): RegionalOwnershipPlan {
        val count = size * size
        val nx = ceil(worldExtentM / regionSizeM).toInt()
        val owners = (0 until count).map { cell ->
            val x = (cell % size) * spacing; val y = (cell / size) * spacing
            RegionId(if (x == worldExtentM) nx - 1 else floor(x / regionSizeM).toInt(),
                if (y == worldExtentM) nx - 1 else floor(y / regionSizeM).toInt())
        }
        val canonicalRegionIds = owners.distinct().sorted()
        val regionIds = regionEnumeration ?: canonicalRegionIds
        require(regionIds.toSet() == canonicalRegionIds.toSet() && regionIds.size == canonicalRegionIds.size) {
            "Region enumeration must contain each owned region exactly once"
        }
        val bounds = regionIds.map { id -> OwnedRegionBounds(id, id.x * regionSizeM, id.y * regionSizeM,
            minOf((id.x + 1) * regionSizeM, worldExtentM), minOf((id.y + 1) * regionSizeM, worldExtentM)) }
        return RegionalOwnershipPlan(RegionOwnership(size, owners, bounds), regionIds)
    }
}
