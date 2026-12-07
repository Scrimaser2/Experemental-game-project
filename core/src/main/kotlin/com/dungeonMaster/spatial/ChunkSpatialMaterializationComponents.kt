package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalTerrainSnapshot

/** Call-scoped sampled L1 inputs used while assembling one immutable chunk snapshot. */
internal data class ChunkSpatialSamples(
    val xs: DoubleArray,
    val ys: DoubleArray,
    val original: DoubleArray,
    val conditioned: DoubleArray,
    val sampleOwners: List<RegionId>,
    val sampleStatuses: List<String>,
    val sourceAnchorGrid: L1SourceAnchorGrid,
    val regions: List<RegionId>,
    val statuses: Map<RegionId, String>,
    val capabilities: List<ComponentCapability>
)

/** Samples base elevations and the one-cell source-anchor halo from captured regional snapshots. */
private class SampleGridBuffer(val xs: DoubleArray, val ys: DoubleArray) {
    val original = DoubleArray(xs.size * ys.size)
    val conditioned = DoubleArray(original.size)
    val regions = linkedSetOf<RegionId>()
    val sampleOwners = MutableList(original.size) { RegionId(0, 0) }
    val sampleStatuses = MutableList(original.size) { "NOT_EVALUATED" }
    val capabilitiesByRegion = linkedMapOf<RegionId, List<ComponentCapability>>()
}

internal class RegionalElevationSampler(private val spatial: L1SpatialContract, private val config: ChunkConfig) {
    fun sample(
        dependencies: ChunkDependencyPlan,
        snapshots: Map<RegionId, RegionalTerrainSnapshot>
    ): ChunkSpatialSamples {
        val bounds = dependencies.bounds
        val nx = coordinateCount(bounds.minX, bounds.maxX)
        val ny = coordinateCount(bounds.minY, bounds.maxY)
        require(nx.toLong() * ny <= config.maximumSamples) {
            "Chunk grid exceeds maximum sample count ${config.maximumSamples}"
        }
        val xs = axis(bounds.minX, bounds.maxX, nx)
        val ys = axis(bounds.minY, bounds.maxY, ny)
        val grid = SampleGridBuffer(xs, ys)
        sampleGrid(grid, snapshots)
        val sourceAnchorGrid = sampleSourceAnchors(dependencies, snapshots)
        // Footprint intersections matter even when the region contains no sample center.
        dependencies.footprintRegions.forEach { region ->
            val snapshot = snapshots.getValue(region)
            grid.regions += region
            grid.capabilitiesByRegion.getOrPut(region) { spatial.capability(snapshot) }
        }
        val statuses = grid.regions.associateWith { snapshots.getValue(it).status }
        val capabilities = aggregateCapabilities(grid.regions, grid.capabilitiesByRegion)
        return ChunkSpatialSamples(xs, ys, grid.original, grid.conditioned, grid.sampleOwners, grid.sampleStatuses,
            sourceAnchorGrid, grid.regions.toList(), statuses, capabilities)
    }

    private fun coordinateCount(min: Double, max: Double): Int =
        (kotlin.math.ceil((max - min) / config.sampleSpacingM).toLong() + 1L).toInt()

    private fun axis(min: Double, max: Double, count: Int): DoubleArray {
        val intervals = count - 1
        return DoubleArray(intervals + 1) { i -> if (i == intervals) max else min + i * config.sampleSpacingM }
    }

    private fun sampleGrid(grid: SampleGridBuffer, snapshots: Map<RegionId, RegionalTerrainSnapshot>) {
        for (y in grid.ys.indices) for (x in grid.xs.indices) {
            val position = WorldPosition(grid.xs[x], grid.ys[y])
            val region = spatial.regionAt(position)
            val snapshot = snapshots.getValue(region)
            val sample = spatial.sampleElevation(position, snapshot)
            val index = y * grid.xs.size + x
            grid.regions += sample.sourceRegion
            grid.sampleOwners[index] = sample.sourceRegion
            grid.sampleStatuses[index] = snapshot.status
            grid.capabilitiesByRegion.getOrPut(region) { spatial.capability(snapshot) }
            grid.original[index] = sample.originalM
            grid.conditioned[index] = sample.conditionedM
        }
    }

    /** Keeps the original row-major traversal and source-revision insertion order. */
    private fun sampleSourceAnchors(
        dependencies: ChunkDependencyPlan,
        snapshots: Map<RegionId, RegionalTerrainSnapshot>
    ): L1SourceAnchorGrid {
        val xs = dependencies.sourceAnchorXCoordinatesM
        val ys = dependencies.sourceAnchorYCoordinatesM
        val original = DoubleArray(xs.size * ys.size)
        val conditioned = DoubleArray(original.size)
        val statuses = MutableList(original.size) { "NOT_EVALUATED" }
        val regions = MutableList(original.size) { RegionId(0, 0) }
        val revisions = linkedSetOf<String>()
        for (y in ys.indices) for (x in xs.indices) {
            val position = WorldPosition(xs[x], ys[y])
            val region = spatial.regionAt(position)
            val regional = snapshots.getValue(region)
            val sample = spatial.sampleElevation(position, regional)
            val index = y * xs.size + x
            original[index] = sample.originalM
            conditioned[index] = sample.conditionedM
            statuses[index] = regional.status
            regions[index] = sample.sourceRegion
            revisions += "${region.x},${region.y}:${regional.status}:${regional.graphIdentity}:${regional.qualificationScope}:${regional.regionalMeasurementsComplete}"
        }
        return L1SourceAnchorGrid(xs, ys, original, conditioned, statuses, revisions.toList(), regions)
    }

    private fun aggregateCapabilities(
        regions: Set<RegionId>,
        capabilitiesByRegion: Map<RegionId, List<ComponentCapability>>
    ): List<ComponentCapability> = regions.asSequence().flatMap { capabilitiesByRegion.getValue(it).asSequence() }
        .distinctBy { it.component }
        .map { capability ->
            val states = regions.map { region ->
                capabilitiesByRegion.getValue(region).single { it.component == capability.component }.state
            }
            capability.copy(state = states.maxBy { capabilityRank(it) })
        }.toList()

    private fun capabilityRank(value: SpatialCapability) = when (value) {
        SpatialCapability.NOT_APPLICABLE -> 0
        SpatialCapability.AVAILABLE -> 1
        SpatialCapability.PARTIALLY_QUALIFIED -> 2
        SpatialCapability.NOT_EVALUATED -> 3
        SpatialCapability.UNSUPPORTED -> 4
        SpatialCapability.UNSATISFIED -> 5
    }
}

/** Canonical water, adaptive and protected-feature evidence associated with one chunk footprint. */
internal data class ChunkSpatialFeatures(
    val waterFeatures: List<CanonicalWaterFeature>,
    val adaptiveNodes: List<SpatialAdaptiveNode>,
    val adaptiveVertices: List<SpatialAdaptiveVertex>,
    val protectedFeatureAnchors: List<WorldPosition>,
    val constraintSourceRevisions: List<String>
)

/** Extracts bounded canonical features without owning region loading or terrain sampling. */
internal class SpatialFeatureExtractor(
    private val bounds: SpatialBounds,
    private val regions: List<RegionId>,
    private val snapshots: Map<RegionId, RegionalTerrainSnapshot>,
    private val dependencies: ChunkDependencyPlan,
    private val constraintInfluenceRadiusM: Double
) {
    fun extract(): ChunkSpatialFeatures {
        val water = regions.flatMap { region -> extractRegionalWaterFeatures(snapshots.getValue(region)) }
            .distinctBy { it.id }.sortedBy { it.id }
        val nodes = regions.sorted().flatMap { region -> extractNodes(snapshots.getValue(region)) }
            .filter { containsInclusive(it.position) }
            .sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters }))
        val vertices = regions.sorted().flatMap { region -> extractVertices(snapshots.getValue(region)) }
            .filter { containsInclusive(it.position) }
            .sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters }))
        val constraintEvidence = extractConstraintEvidence()
        return ChunkSpatialFeatures(water, nodes, vertices, constraintEvidence.anchors, constraintEvidence.sourceRevisions)
    }

    private fun extractRegionalWaterFeatures(snapshot: RegionalTerrainSnapshot): List<CanonicalWaterFeature> =
        extractRiverCrossings(snapshot) + extractLakeFootprints(snapshot)

    private fun extractRiverCrossings(snapshot: RegionalTerrainSnapshot): List<CanonicalWaterFeature> {
        val geometry = (snapshot.adaptiveRefinementPatches().flatMap { it.nodes }
            .associate { it.id to WorldPosition(it.xM, it.yM) } +
            snapshot.typedAdaptiveConnectorRoutes().flatMap { it.vertices }
                .associate { it.id to WorldPosition(it.xM, it.yM) })
        val metadata = snapshot.spatialBoundaryPorts().associateBy { it.crossingId }
        return snapshot.physicalBoundaryPorts().mapNotNull { port ->
            if (!bounds.containsInclusive(WorldPosition(port.crossingX_M, port.crossingY_M))) return@mapNotNull null
            val owner = metadata[port.crossingId]
            CanonicalWaterFeature("river:${port.crossingId}", "river-crossing", null, false,
                WorldPosition(port.crossingX_M, port.crossingY_M), owner?.sourceRegion, owner?.destinationRegion,
                port.direction, port.annualVolumeM3PerYear, port.adaptiveConnectorPath.mapNotNull { geometry[it] },
                snapshot.qualificationScope, owner?.sourceRegion,
                if (port.crossingX_M == bounds.minX || port.crossingX_M == bounds.maxX ||
                    port.crossingY_M == bounds.minY || port.crossingY_M == bounds.maxY)
                    SpatialFeatureVisibility.SHARED_BOUNDARY else SpatialFeatureVisibility.INTERIOR,
                qualificationReason = "Regional evidence only; physical route continuity is not independently qualified")
        }
    }

    private fun extractLakeFootprints(snapshot: RegionalTerrainSnapshot): List<CanonicalWaterFeature> =
        snapshot.lakeFootprintCellIndices().mapNotNull { (id, cells) ->
            if (cells.isEmpty()) return@mapNotNull null
            val regionalBounds = snapshot.bounds
            val lakeBounds = SpatialBounds(
                regionalBounds.minX + cells.minOf { it % snapshot.width } * snapshot.cellSizeM,
                regionalBounds.minY + cells.minOf { it / snapshot.width } * snapshot.cellSizeM,
                regionalBounds.minX + (cells.maxOf { it % snapshot.width } + 1) * snapshot.cellSizeM,
                regionalBounds.minY + (cells.maxOf { it / snapshot.width } + 1) * snapshot.cellSizeM)
            if (!bounds.intersectsPositiveArea(lakeBounds)) return@mapNotNull null
            val clipped = SpatialBounds(maxOf(lakeBounds.minX, bounds.minX), maxOf(lakeBounds.minY, bounds.minY),
                minOf(lakeBounds.maxX, bounds.maxX), minOf(lakeBounds.maxY, bounds.maxY))
            val shared = lakeBounds.minX <= bounds.minX || lakeBounds.maxX >= bounds.maxX ||
                lakeBounds.minY <= bounds.minY || lakeBounds.maxY >= bounds.maxY
            CanonicalWaterFeature("lake:$id", "lake-footprint", lakeBounds, false,
                qualificationScope = snapshot.qualificationScope,
                visibility = if (shared) SpatialFeatureVisibility.SHARED_BOUNDARY else SpatialFeatureVisibility.INTERIOR,
                clippedBounds = clipped, qualificationReason = "Footprint fragment is available; shoreline and bathymetry are unsupported")
        }

    private fun extractNodes(snapshot: RegionalTerrainSnapshot): List<SpatialAdaptiveNode> =
        snapshot.adaptiveRefinementPatches().flatMap { it.nodes }.map { node ->
            SpatialAdaptiveNode(node.id, WorldPosition(node.xM, node.yM), node.cellSizeM, node.elevationM,
                node.conditionedElevationM, snapshot.status)
        }

    private fun extractVertices(snapshot: RegionalTerrainSnapshot): List<SpatialAdaptiveVertex> =
        snapshot.typedAdaptiveConnectorRoutes().flatMap { it.vertices }.map { vertex ->
            SpatialAdaptiveVertex(vertex.id, WorldPosition(vertex.xM, vertex.yM), vertex.originalElevationM,
                vertex.conditionedElevationM, snapshot.status)
        }

    private data class ConstraintEvidence(val anchors: List<WorldPosition>, val sourceRevisions: List<String>)

    private fun extractConstraintEvidence(): ConstraintEvidence {
        val anchors = linkedSetOf<WorldPosition>()
        val sources = linkedSetOf<String>()
        dependencies.constraintRegions.forEach { region ->
            val snapshot = snapshots.getValue(region)
            sources += "${region.x},${region.y}:${snapshot.status}:${snapshot.graphIdentity}:${snapshot.qualificationScope}:${snapshot.regionalMeasurementsComplete}"
            val vertices = snapshot.typedAdaptiveConnectorRoutes().flatMap { it.vertices }
            val vertexById = vertices.associateBy { it.id }
            snapshot.adaptiveRefinementPatches().flatMap { it.nodes }.forEach { node ->
                addIfInInfluenceRadius(anchors, WorldPosition(node.xM, node.yM))
            }
            vertices.forEach { vertex -> addIfInInfluenceRadius(anchors, WorldPosition(vertex.xM, vertex.yM)) }
            snapshot.physicalBoundaryPorts().forEach { port ->
                addIfInInfluenceRadius(anchors, WorldPosition(port.crossingX_M, port.crossingY_M))
                port.adaptiveConnectorPath.mapNotNull(vertexById::get).forEach { vertex ->
                    addIfInInfluenceRadius(anchors, WorldPosition(vertex.xM, vertex.yM))
                }
            }
        }
        return ConstraintEvidence(anchors.toList(), sources.toList())
    }

    private fun addIfInInfluenceRadius(anchors: MutableSet<WorldPosition>, point: WorldPosition) {
        val dx = maxOf(bounds.minX - point.xMeters, 0.0, point.xMeters - bounds.maxX)
        val dy = maxOf(bounds.minY - point.yMeters, 0.0, point.yMeters - bounds.maxY)
        if (dx * dx + dy * dy <= constraintInfluenceRadiusM * constraintInfluenceRadiusM) anchors += point
    }

    private fun containsInclusive(position: WorldPosition) =
        position.xMeters >= bounds.minX && position.xMeters <= bounds.maxX &&
            position.yMeters >= bounds.minY && position.yMeters <= bounds.maxY
}

private fun SpatialBounds.containsInclusive(position: WorldPosition) =
    position.xMeters >= minX && position.xMeters <= maxX && position.yMeters >= minY && position.yMeters <= maxY

private fun SpatialBounds.intersectsPositiveArea(other: SpatialBounds) =
    minX < other.maxX && other.minX < maxX && minY < other.maxY && other.minY < maxY
