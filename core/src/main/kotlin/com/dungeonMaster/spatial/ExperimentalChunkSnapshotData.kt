package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionId

/** Region-level qualification evidence frozen at the materialization boundary. */
data class SnapshotRegionQualifications(
    val sourceRegions: List<RegionId>,
    val capabilities: List<ComponentCapability>,
    val statuses: Map<RegionId, String>
)

data class SnapshotGridGeometry(
    val sampleSpacingM: Int,
    val width: Int,
    val height: Int,
    val xCoordinatesM: DoubleArray,
    val yCoordinatesM: DoubleArray
)

data class SnapshotElevationValues(val original: DoubleArray, val conditioned: DoubleArray)

data class SnapshotGridData(
    val geometry: SnapshotGridGeometry,
    val elevations: SnapshotElevationValues,
    val sampleSourceRegions: List<RegionId>,
    val sampleQualificationStatuses: List<String>
)

data class SnapshotFeatureData(
    val adaptiveNodes: List<SpatialAdaptiveNode>,
    val adaptiveVertices: List<SpatialAdaptiveVertex>,
    val waterFeatures: List<CanonicalWaterFeature>,
    val protectedFeatureAnchors: List<WorldPosition>,
    val constraintInfluenceRadiusM: Double
)

data class SnapshotSourceProvenance(
    val contentRevision: ChunkContentRevision,
    val sourceAnchorGrid: L1SourceAnchorGrid?
)

/** Grouped immutable materialization result passed into the published snapshot. */
data class ExperimentalChunkSnapshotData(
    val identity: ChunkSpatialIdentity,
    val bounds: SpatialBounds,
    val regionQualifications: SnapshotRegionQualifications,
    val grid: SnapshotGridData,
    val features: SnapshotFeatureData,
    val provenance: SnapshotSourceProvenance
)
