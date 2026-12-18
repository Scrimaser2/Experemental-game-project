package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.BoundarySide
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeBoundaryValidator
import com.dungeonMaster.geography.RegionalLakeShorelineGeometry
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.geography.SharedEdgeGrid

/** Shared-lake-boundary identity, surface and canonical edge-grid validation rows. */
internal class ReplayLakeBoundaryExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val results: Map<RegionId, RegionalTerrainResult>,
    private val lakeFragmentRegionsById: Map<String, Set<RegionId>>,
    private val artifacts: ReplayArtifacts
) {
    fun export() {
        results.values.sortedBy { it.region }.forEach { result -> exportRegion(result) }
    }

    private fun exportRegion(result: RegionalTerrainResult) {
        result.lakeShorelines.toSortedMap().forEach { (lakeId, shoreline) ->
            val neighbors = results.values.filter { other ->
                other.region != result.region &&
                    sharedBoundary(result, other) != null && other.lakeShorelines.containsKey(lakeId)
            }
            if (neighbors.isEmpty()) exportWithoutNeighbors(result, lakeId, shoreline)
            neighbors.forEach { neighbor -> exportNeighbor(result, lakeId, shoreline, neighbor) }
        }
    }

    private fun exportWithoutNeighbors(
        result: RegionalTerrainResult,
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry
    ) {
        val adjacentLakeFragmentExists = lakeFragmentRegionsById[lakeId].orEmpty().any { neighborId ->
            if (neighborId == result.region) false else {
                val bounds = seedContext.partition.ownership.bounds.firstOrNull { it.id == neighborId }
                bounds != null && (
                    (kotlin.math.abs(result.bounds.maxX - bounds.minX) <= 1e-6 &&
                        minOf(result.bounds.maxY, bounds.maxY) > maxOf(result.bounds.minY, bounds.minY)) ||
                    (kotlin.math.abs(bounds.maxX - result.bounds.minX) <= 1e-6 &&
                        minOf(result.bounds.maxY, bounds.maxY) > maxOf(result.bounds.minY, bounds.minY)) ||
                    (kotlin.math.abs(result.bounds.maxY - bounds.minY) <= 1e-6 &&
                        minOf(result.bounds.maxX, bounds.maxX) > maxOf(result.bounds.minX, bounds.minX)) ||
                    (kotlin.math.abs(bounds.maxY - result.bounds.minY) <= 1e-6 &&
                        minOf(result.bounds.maxX, bounds.maxX) > maxOf(result.bounds.minX, bounds.minX))
                    )
            }
        }
        artifacts.lakeBoundaryRows += listOf(seedContext.seed, transferId, lakeId, result.region,
            "", "", shoreline.waterSurfaceElevationM, "", "", "", "",
            if (adjacentLakeFragmentExists) "NOT_CHECKED_NEIGHBOR_NOT_GENERATED"
            else "PASS_PROVEN_NO_ADJACENT_AUTHORITATIVE_FRAGMENT", "", "",
            "PASS_PROVEN_NO_ADJACENT_AUTHORITATIVE_FRAGMENT", "", "")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (adjacentLakeFragmentExists) artifacts.failureRows += listOf(seedContext.seed, transferId, result.region,
            "shared lake boundary", "neighbor generation", "NOT_CHECKED_NO_GENERATED_NEIGHBOR",
            "adjacent authoritative lake fragment generated", "neighbor missing", "neighbor required",
            "lake=$lakeId").joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportNeighbor(
        result: RegionalTerrainResult,
        lakeId: String,
        shoreline: RegionalLakeShorelineGeometry,
        neighbor: RegionalTerrainResult
    ) {
        val other = neighbor.lakeShorelines.getValue(lakeId)
        val delta = kotlin.math.abs(shoreline.waterSurfaceElevationM - other.waterSurfaceElevationM)
        val join = RegionalLakeBoundaryValidator.validate(
            BoundarySide(result.bounds, shoreline), BoundarySide(neighbor.bounds, other),
            SharedEdgeGrid(result.width, result.height, result.cellSizeM.toDouble(), refinement = 4))
        artifacts.lakeBoundaryRows += listOf(seedContext.seed, transferId, lakeId, result.region, neighbor.region,
            sharedBoundary(result, neighbor), shoreline.waterSurfaceElevationM,
            other.waterSurfaceElevationM, delta, join.sharedEdgeWetCellOverlapCount,
            join.sharedEdgeWetCellSymmetricDifferenceCount,
            when {
                !join.valid -> "FAIL_SHARED_BOUNDARY_GEOMETRY:${join.issues.joinToString("|")}"
                delta > 1e-9 -> "FAIL_SURFACE_DISCONTINUITY"
                else -> "PASS_IDENTITY_SURFACE_AND_CANONICAL_GRID_EDGE"
            }, join.terrainThresholdEdgeOverlapCount,
            join.terrainThresholdEdgeSymmetricDifferenceCount,
            if (join.terrainThresholdEdgeSymmetricDifferenceCount == 0 &&
                shoreline.terrainFloodMeasurement != null && other.terrainFloodMeasurement != null)
                "PASS_TERRAIN_THRESHOLD_EDGE_MASK" else "FAIL_OR_UNMEASURED_TERRAIN_THRESHOLD_EDGE",
            join.sharedEdgeWetOverlapLengthM, join.sharedEdgeWetSymmetricDifferenceLengthM)
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (join.terrainThresholdEdgeSymmetricDifferenceCount != 0 ||
            shoreline.terrainFloodMeasurement == null || other.terrainFloodMeasurement == null)
            artifacts.failureRows += listOf(seedContext.seed, transferId, result.region, "shared lake boundary",
                "terrain threshold edge intersection", "FAIL_OR_UNMEASURED_TERRAIN_THRESHOLD_EDGE",
                "matching measured physical wet intervals", join.terrainThresholdEdgeSymmetricDifferenceCount,
                "0 subcell symmetric difference", "lake=$lakeId neighbor=${neighbor.region}")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun sharedBoundary(a: RegionalTerrainResult, b: RegionalTerrainResult): String? = when {
        kotlin.math.abs(a.bounds.maxX - b.bounds.minX) <= 1e-6 &&
            minOf(a.bounds.maxY, b.bounds.maxY) > maxOf(a.bounds.minY, b.bounds.minY) -> "EAST_WEST"
        kotlin.math.abs(b.bounds.maxX - a.bounds.minX) <= 1e-6 &&
            minOf(a.bounds.maxY, b.bounds.maxY) > maxOf(a.bounds.minY, b.bounds.minY) -> "WEST_EAST"
        kotlin.math.abs(a.bounds.maxY - b.bounds.minY) <= 1e-6 &&
            minOf(a.bounds.maxX, b.bounds.maxX) > maxOf(a.bounds.minX, b.bounds.minX) -> "NORTH_SOUTH"
        kotlin.math.abs(b.bounds.maxY - a.bounds.minY) <= 1e-6 &&
            minOf(a.bounds.maxX, b.bounds.maxX) > maxOf(a.bounds.minX, b.bounds.minX) -> "SOUTH_NORTH"
        else -> null
    }
}
