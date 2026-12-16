package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.geography.*
import kotlin.math.floor

/**
 * Prepared raster, boundary, ownership, source and lake-geometry state for one regional
 * generation call. Arrays and mutable boundary collections are owned by this call and are
 * transferred, never copied, into the later routing and snapshot stages.
 */
internal data class RegionalPreparedRegion(
    val width: Int,
    val height: Int,
    val count: Int,
    val parentSpacingM: Double,
    val parentElevationM: DoubleArray,
    val originalElevationM: DoubleArray,
    val boundary: RegionalPreparedBoundary,
    val childOwnership: RegionalParentChildOwnership,
    val sources: RegionalAllocatedSources,
    val lakeGeometry: RegionalPreparedLakeGeometry
)

/**
 * Validates the regional request geometry, builds the refined elevation field, and prepares
 * boundary contracts, parent/child ownership, physical source allocation and lake geometry.
 * The two generation metric records happen at their established boundaries.
 */
internal class RegionalRegionPreparation {
    fun prepare(request: RegionalTerrainGenerationRequest): RegionalPreparedRegion {
        require(request.cellSizeM == 250 || request.cellSizeM == 125)
        require(request.regionSizeM > 0.0 && request.bounds.maxX > request.bounds.minX && request.bounds.maxY > request.bounds.minY)
        val width = floor((request.bounds.maxX - request.bounds.minX) / request.cellSizeM).toInt()
        val height = floor((request.bounds.maxY - request.bounds.minY) / request.cellSizeM).toInt()
        require(width > 1 && height > 1)
        val count = width * height
        val elevationField = buildElevationField(request)
        val parentSpacing = WORLD_EXTENT_M / (request.world.size - 1)
        val boundary = prepareBoundary(request, width, height)
        val childOwnership = prepareChildOwnership(request, boundary, width, height, parentSpacing)
        val sources = allocateSources(request, childOwnership, width, height, count, parentSpacing)
        val lakeGeometry = RegionalLakeGeometryPreparation().prepare(
            RegionalLakeGeometryPreparationInput(
                request.world, request.bounds, width, height, request.cellSizeM, parentSpacing,
                request.physicalInventory, request.graph, request.partition, request.config
            ),
            request.metrics
        )
        return RegionalPreparedRegion(
            width, height, count, parentSpacing,
            elevationField.parentElevationM, elevationField.originalElevationM,
            boundary, childOwnership, sources, lakeGeometry
        )
    }

    private fun buildElevationField(request: RegionalTerrainGenerationRequest): RegionalElevationField {
        val terrainStarted = request.metrics?.let { System.nanoTime() }
        val elevationField = RegionalElevationFieldBuilder().build(
            request.world, request.bounds, request.cellSizeM,
            request.config.detail2KmPeakAmplitudeM, request.config.detail1KmPeakAmplitudeM
        )
        terrainStarted?.let { request.metrics?.record("regional_terrain_refinement", System.nanoTime() - it) }
        return elevationField
    }

    private fun prepareBoundary(
        request: RegionalTerrainGenerationRequest, width: Int, height: Int
    ): RegionalPreparedBoundary {
        val contractStarted = request.metrics?.let { System.nanoTime() }
        val boundary = RegionalBoundaryPreparation().prepare(
            request.partition, request.bounds, width, height, request.cellSizeM,
            request.precomputedSpatialContracts
        )
        contractStarted?.let { request.metrics?.record("contract_projection_or_lookup", System.nanoTime() - it) }
        return boundary
    }

    private fun prepareChildOwnership(
        request: RegionalTerrainGenerationRequest,
        boundary: RegionalPreparedBoundary,
        width: Int,
        height: Int,
        parentSpacing: Double
    ): RegionalParentChildOwnership = RegionalParentChildOwnershipPreparation.prepare(
        RegionalParentChildOwnershipInput(
            request.partition, request.graph, request.bounds, width, height, request.cellSizeM, parentSpacing,
            boundary.outgoingTransfers, boundary.incomingTransfers, boundary.portChildByTransferId
        )
    )

    private fun allocateSources(
        request: RegionalTerrainGenerationRequest,
        childOwnership: RegionalParentChildOwnership,
        width: Int,
        height: Int,
        count: Int,
        parentSpacing: Double
    ): RegionalAllocatedSources = RegionalSourceAllocation().allocate(
        RegionalSourceAllocationInput(
            count, request.physicalInventory, request.partition.ownership, request.bounds.id,
            childOwnership.parentToChild, childOwnership.childCellsByAnchor,
            RegionalSourceGrid(request.bounds, width, height, request.cellSizeM, parentSpacing, request.world.size)
        )
    )

    private companion object {
        const val WORLD_EXTENT_M = 350_000.0
    }
}
