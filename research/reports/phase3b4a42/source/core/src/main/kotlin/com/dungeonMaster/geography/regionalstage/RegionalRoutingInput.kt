package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.OwnedRegionBounds
import com.dungeonMaster.geography.RegionOwnership
import com.dungeonMaster.geography.SpatialBoundaryPort

/** Read-only borrowed data used by regional route, transit, parent-embedding, and repair stages. */
internal data class RegionalRoutingInput(
    val bounds: OwnedRegionBounds,
    val width: Int,
    val height: Int,
    val cellSizeM: Int,
    val parentSize: Int,
    val parentSpacingM: Double,
    val parentToChild: IntArray,
    val parentCellByAnchor: IntArray,
    val parentReceiver: IntArray,
    val ownership: RegionOwnership,
    val landMask: Array<BooleanArray>,
    val originalElevationM: DoubleArray,
    val conditioningReferenceElevationM: DoubleArray,
    val precipitationM3PerYear: DoubleArray,
    val lossesM3PerYear: DoubleArray,
    val physicalTermsByChildParent: Array<LinkedHashMap<Int, DoubleArray>>,
    val spatialPorts: List<SpatialBoundaryPort>,
    val sharedBoundaryElevationByCrossing: Map<String, Double>,
    val maxConditioningM: Double,
    val riverThresholdM3PerYear: Double,
    val sampleTerrainM: (xM: Double, yM: Double) -> Double
)
