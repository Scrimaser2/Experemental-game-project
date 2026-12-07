package com.dungeonMaster.spatial

import com.dungeonMaster.geography.*

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.math.floor

/** Shared default for terrain feature attenuation and the materializer's protected-feature halo. */
object TerrainConstraintDefaults {
    const val FEATURE_INFLUENCE_RADIUS_M: Double = 25.0
}

/** Canonical L1/L2 coordinates. X and Y are meters from the southwest (0,0) world origin. */
data class WorldPosition(val xMeters: Double, val yMeters: Double) {
    init { require(xMeters.isFinite() && yMeters.isFinite()) }
}

data class ChunkKey(val x: Long, val y: Long)
data class SpatialBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    init { require(listOf(minX, minY, maxX, maxY).all { it.isFinite() } && maxX >= minX && maxY >= minY) }
    fun containsHalfOpen(p: WorldPosition) = p.xMeters >= minX && p.xMeters < maxX && p.yMeters >= minY && p.yMeters < maxY
}

enum class SpatialCapability { AVAILABLE, PARTIALLY_QUALIFIED, UNSUPPORTED, UNSATISFIED, NOT_EVALUATED, NOT_APPLICABLE }
enum class SpatialGameplaySuitability { EXPERIMENTAL_BASELINE_ONLY, UNSUITABLE }
data class ComponentCapability(val component: String, val state: SpatialCapability, val reason: String? = null)
data class ElevationSample(val position: WorldPosition, val originalM: Double, val conditionedM: Double, val sourceRegion: RegionId)
enum class SpatialFeatureVisibility { INTERIOR, SHARED_BOUNDARY }
data class CanonicalWaterFeature(val id: String, val kind: String, val bounds: SpatialBounds?, val qualified: Boolean,
    val position: WorldPosition? = null, val sourceRegion: RegionId? = null, val destinationRegion: RegionId? = null,
    val direction: String? = null, val annualVolumeM3PerYear: Double? = null,
    val geometry: List<WorldPosition> = emptyList(), val qualificationScope: String? = null,
    val featureOwnerRegion: RegionId? = null, val visibility: SpatialFeatureVisibility = SpatialFeatureVisibility.INTERIOR,
    val clippedBounds: SpatialBounds? = null, val qualificationReason: String? = null)
data class SpatialAdaptiveNode(val id: RefinedCellId, val position: WorldPosition, val cellSizeM: Double,
    val originalElevationM: Double, val conditionedElevationM: Double, val qualificationStatus: String)
data class SpatialAdaptiveVertex(val id: RefinedCellId, val position: WorldPosition,
    val originalElevationM: Double, val conditionedElevationM: Double, val qualificationStatus: String)
data class L1RegionView(
    val region: RegionId,
    val bounds: SpatialBounds,
    val qualificationStatus: String,
    val capabilities: List<ComponentCapability>,
    val adaptiveNodes: List<SpatialAdaptiveNode>,
    val adaptiveRouteVertices: List<SpatialAdaptiveVertex>,
    val riverCrossings: List<CanonicalWaterFeature>,
    val lakeFeatureIds: List<String>
)

data class ChunkSpatialIdentity(val worldId: String, val configurationId: String, val key: ChunkKey, val schemaVersion: Int = 2, val partitionId: String = "legacy") {
    val spatialChunkId = SpatialChunkId(WorldIdentity(worldId), WorldConfigurationIdentity(configurationId), partitionId, key)
    val stableId: String = digest("$schemaVersion|$worldId|$configurationId|$partitionId|${key.x}|${key.y}")
}

data class ChunkContentRevision(val algorithmVersion: String, private val revisions: List<String>, val fingerprint: String) {
    val sourceContentRevision = SourceContentRevision(fingerprint)
    val sourceRevisions: List<String> = java.util.Collections.unmodifiableList(revisions.toList())
}

/** Compact halo of canonical cell-centered L1 observations used by continuous reconstruction. */
class L1SourceAnchorGrid(
    xCentersM: DoubleArray, yCentersM: DoubleArray,
    originalElevationM: DoubleArray, conditionedElevationM: DoubleArray,
    qualificationStatuses: List<String>, sourceRevisions: List<String> = emptyList(), sourceRegions: List<RegionId> = emptyList()
) {
    private val xs = xCentersM.copyOf()
    private val ys = yCentersM.copyOf()
    private val original = originalElevationM.copyOf()
    private val conditioned = conditionedElevationM.copyOf()
    val xCentersM: DoubleArray get() = xs.copyOf()
    val yCentersM: DoubleArray get() = ys.copyOf()
    val originalElevationM: DoubleArray get() = original.copyOf()
    val conditionedElevationM: DoubleArray get() = conditioned.copyOf()
    val qualificationStatuses: List<String> = java.util.Collections.unmodifiableList(qualificationStatuses.toList())
    val sourceRevisions: List<String> = java.util.Collections.unmodifiableList(sourceRevisions.distinct().sorted())
    val sourceRegions: List<RegionId> = java.util.Collections.unmodifiableList(sourceRegions.toList())
    init {
        require(xCentersM.size >= 2 && yCentersM.size >= 2)
        require(xCentersM.all { it.isFinite() } && yCentersM.all { it.isFinite() })
        require(xCentersM.asList().zipWithNext().all { it.first < it.second } && yCentersM.asList().zipWithNext().all { it.first < it.second })
        require(original.size == xs.size * ys.size && conditioned.size == original.size)
        require(original.all { it.isFinite() } && conditioned.all { it.isFinite() })
        require(this.qualificationStatuses.size == original.size)
        require(this.sourceRegions.isEmpty() || this.sourceRegions.size == original.size)
    }
    internal fun conditionedAt(index: Int) = conditioned[index]
    internal fun originalAt(index: Int) = original[index]
    internal val xCount: Int get() = xs.size
    internal val yCount: Int get() = ys.size
    internal fun xCenterAt(index: Int): Double = xs[index]
    internal fun yCenterAt(index: Int): Double = ys[index]
    internal fun sourceRegionAt(index: Int): RegionId? = sourceRegions.getOrNull(index)
    val fingerprint: String by lazy {
        digest(buildString {
            xs.forEach { append(java.lang.Double.toHexString(it)).append('|') }
            ys.forEach { append(java.lang.Double.toHexString(it)).append('|') }
            original.forEach { append(java.lang.Double.toHexString(it)).append('|') }
            conditioned.forEach { append(java.lang.Double.toHexString(it)).append('|') }
            this@L1SourceAnchorGrid.qualificationStatuses.forEach { append(it).append('|') }
            this@L1SourceAnchorGrid.sourceRevisions.forEach { append(it).append('|') }
            this@L1SourceAnchorGrid.sourceRegions.forEach { append(it.x).append(',').append(it.y).append('|') }
        })
    }
}

enum class ChunkBoundarySide { WEST, EAST, SOUTH, NORTH }
class ChunkBoundaryDescriptor internal constructor(
    val side: ChunkBoundarySide,
    positions: List<WorldPosition>,
    original: List<Double>,
    conditioned: List<Double>,
    sourceRegions: List<RegionId>,
    qualificationStatuses: List<String>,
    crossingIds: List<String>,
    val qualification: SpatialCapability
) {
    val positions: List<WorldPosition> = java.util.Collections.unmodifiableList(positions.toList())
    val originalElevationM: List<Double> = java.util.Collections.unmodifiableList(original.toList())
    val conditionedElevationM: List<Double> = java.util.Collections.unmodifiableList(conditioned.toList())
    val sourceRegions: List<RegionId> = java.util.Collections.unmodifiableList(sourceRegions.toList())
    val qualificationStatuses: List<String> = java.util.Collections.unmodifiableList(qualificationStatuses.toList())
    val crossingIds: List<String> = java.util.Collections.unmodifiableList(crossingIds.toList())
}

/** Experimental immutable chunk. All array getters return detached copies. */
class ExperimentalChunkSnapshot internal constructor(
    val identity: ChunkSpatialIdentity,
    val bounds: SpatialBounds,
    sourceRegions: List<RegionId>,
    capabilities: List<ComponentCapability>,
    qualificationStatuses: Map<RegionId, String>,
    val sampleSpacingM: Int,
    private val original: DoubleArray,
    private val conditioned: DoubleArray,
    val width: Int,
    val height: Int,
    sampleXCoordinatesM: DoubleArray,
    sampleYCoordinatesM: DoubleArray,
    sampleSourceRegions: List<RegionId>,
    sampleQualificationStatuses: List<String>,
    adaptiveNodes: List<SpatialAdaptiveNode>,
    adaptiveVertices: List<SpatialAdaptiveVertex>,
    waterFeatures: List<CanonicalWaterFeature>,
    val contentRevision: ChunkContentRevision,
    val sourceAnchorGrid: L1SourceAnchorGrid? = null,
    protectedFeatureAnchors: List<WorldPosition> = emptyList(),
    val constraintInfluenceRadiusM: Double = TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M
) {
    val sourceRegions: List<RegionId> = java.util.Collections.unmodifiableList(sourceRegions.toList())
    val capabilities: List<ComponentCapability> = java.util.Collections.unmodifiableList(capabilities.toList())
    val qualificationStatuses: Map<RegionId, String> = java.util.Collections.unmodifiableMap(qualificationStatuses.toMap())
    val adaptiveNodes: List<SpatialAdaptiveNode> = java.util.Collections.unmodifiableList(adaptiveNodes.toList())
    val adaptiveRouteVertices: List<SpatialAdaptiveVertex> = java.util.Collections.unmodifiableList(adaptiveVertices.toList())
    val waterFeatures: List<CanonicalWaterFeature> = java.util.Collections.unmodifiableList(waterFeatures.map { feature ->
        feature.copy(geometry = java.util.Collections.unmodifiableList(feature.geometry.toList()))
    })
    val protectedFeatureAnchors: List<WorldPosition> = java.util.Collections.unmodifiableList(
        (protectedFeatureAnchors.ifEmpty {
            this.adaptiveNodes.map { it.position } + this.adaptiveRouteVertices.map { it.position } +
                this.waterFeatures.flatMap { it.geometry + listOfNotNull(it.position) }
        }).distinct().sortedWith(compareBy({ it.xMeters }, { it.yMeters }))
    )
    val gameplaySuitability: SpatialGameplaySuitability = if (
        this.qualificationStatuses.values.all { it == "PASS" } &&
        this.capabilities.filter { it.component in setOf("original-elevation", "conditioned-elevation", "effective-drainage", "lake-footprint", "lake-shoreline-and-bathymetry") }
            .all { it.state == SpatialCapability.AVAILABLE || it.state == SpatialCapability.NOT_APPLICABLE || it.state == SpatialCapability.PARTIALLY_QUALIFIED }
    ) SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY else SpatialGameplaySuitability.UNSUITABLE
    private val sampleXs = sampleXCoordinatesM.copyOf()
    private val sampleYs = sampleYCoordinatesM.copyOf()
    private val sampleOwners = java.util.Collections.unmodifiableList(sampleSourceRegions.toList())
    private val sampleStatuses = java.util.Collections.unmodifiableList(sampleQualificationStatuses.toList())
    val sampleXCoordinatesM: DoubleArray get() = sampleXs.copyOf()
    val sampleYCoordinatesM: DoubleArray get() = sampleYs.copyOf()
    val boundaries: List<ChunkBoundaryDescriptor> = java.util.Collections.unmodifiableList(
        ChunkBoundarySide.entries.map { side ->
            val indices = when (side) {
                ChunkBoundarySide.WEST -> (0 until height).map { it * width }
                ChunkBoundarySide.EAST -> (0 until height).map { it * width + width - 1 }
                ChunkBoundarySide.SOUTH -> (0 until width).toList()
                ChunkBoundarySide.NORTH -> ((height - 1) * width until height * width).toList()
            }
            val points = indices.map { i -> WorldPosition(sampleXs[i % width], sampleYs[i / width]) }
            val ids = waterFeatures.filter { feature -> feature.position?.let { p -> points.any { it == p } } == true }.map { it.id }
            ChunkBoundaryDescriptor(side, points, indices.map { original[it] }, indices.map { conditioned[it] },
                indices.map { sampleOwners[it] }, indices.map { sampleStatuses[it] }, ids,
                capabilities.maxByOrNull { capabilityRank(it.state) }?.state ?: SpatialCapability.UNSUPPORTED)
        }
    )
    fun originalAt(index: Int) = original[index]
    fun conditionedAt(index: Int) = conditioned[index]
    fun originalElevationM() = original.copyOf()
    fun conditionedElevationM() = conditioned.copyOf()
}

/** Renderer independent projection over the existing bounded regional provider. */
class L1SpatialContract(
    private val provider: RegionalTerrainProvider,
    val worldId: String,
    val configurationId: String,
    val worldExtentM: Double = 350_000.0,
    val regionSizeM: Double = 16_000.0,
    val cellSizeM: Int = 250
) {
    val coordinates = WorldCoordinateSystem(WorldSpatialConfig(worldExtentM, regionSizeM, 250, cellSizeM))
    init {
        require(worldId.isNotBlank() && configurationId.isNotBlank())
        require(worldExtentM.isFinite() && regionSizeM.isFinite() && worldExtentM > 0 && regionSizeM > 0 && cellSizeM > 0)
        require(kotlin.math.ceil(worldExtentM / regionSizeM) <= Int.MAX_VALUE) { "Region grid exceeds supported integer coordinates" }
    }
    val worldBounds get() = coordinates.worldBounds
    fun authoritativeContextRevision(): String = java.security.MessageDigest.getInstance("SHA-256").digest(
        "${provider.authoritativeContextRevision()}|$worldExtentM|$regionSizeM|$cellSizeM".toByteArray(StandardCharsets.UTF_8)
    ).joinToString("") { "%02x".format(it) }
    fun providerCacheStatistics(): RegionCacheStatistics = provider.cacheStatistics()

    fun regionAt(position: WorldPosition): RegionId {
        return coordinates.regionAt(position)
    }

    /** Reads the floor-owned L1 cell; exact internal boundaries belong to the positive-side cell. No interpolation. */
    fun sampleElevation(position: WorldPosition): ElevationSample {
        val region = regionAt(position)
        val snapshot = provider.getRegion(region)
        return sampleElevation(position, snapshot)
    }

    internal fun sampleElevation(position: WorldPosition, snapshot: RegionalTerrainSnapshot): ElevationSample {
        val region = regionAt(position)
        require(snapshot.region == region) { "Snapshot ${snapshot.region} does not own $position" }
        val bounds = snapshot.bounds
        val ix = floor((position.xMeters - bounds.minX) / cellSizeM).toInt().coerceIn(0, snapshot.width - 1)
        val iy = floor((position.yMeters - bounds.minY) / cellSizeM).toInt().coerceIn(0, snapshot.height - 1)
        val index = iy * snapshot.width + ix
        return ElevationSample(position, snapshot.originalAt(index), snapshot.conditionedAt(index), region)
    }

    fun capability(region: RegionId): List<ComponentCapability> {
        return capability(provider.getRegion(region))
    }

    /** Explicit regional detail view retains adaptive samples instead of resampling them onto the base grid. */
    fun regionView(region: RegionId): L1RegionView {
        val snapshot = provider.getRegion(region)
        val bounds = snapshot.bounds
        val adaptive = snapshot.adaptiveRefinementPatches().flatMap { patch -> patch.nodes }.map { node ->
            SpatialAdaptiveNode(node.id, WorldPosition(node.xM, node.yM), node.cellSizeM, node.elevationM, node.conditionedElevationM, snapshot.status)
        }
        val routeVertices = snapshot.typedAdaptiveConnectorRoutes().flatMap { it.vertices }.map { vertex ->
            SpatialAdaptiveVertex(vertex.id, WorldPosition(vertex.xM, vertex.yM), vertex.originalElevationM,
                vertex.conditionedElevationM, snapshot.status)
        }.distinctBy { it.id }.sortedBy { it.id }
        val routeGeometry = routeVertices.associate { it.id to it.position }
        val adaptiveGeometry = adaptive.associate { it.id to it.position } + routeGeometry
        val portMetadata = snapshot.spatialBoundaryPorts().associateBy { it.crossingId }
        val crossings = snapshot.physicalBoundaryPorts().map { port ->
            val metadata = portMetadata[port.crossingId]
            CanonicalWaterFeature("river:${port.crossingId}", "river-crossing", null, false,
                WorldPosition(port.crossingX_M, port.crossingY_M), metadata?.sourceRegion, metadata?.destinationRegion,
                port.direction, port.annualVolumeM3PerYear,
                port.adaptiveConnectorPath.mapNotNull { adaptiveGeometry[it] }, snapshot.qualificationScope,
                metadata?.sourceRegion, qualificationReason = "Regional evidence only; physical route continuity is not independently qualified")
        }.distinctBy { it.id }.sortedBy { it.id }
        return L1RegionView(region, SpatialBounds(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY), snapshot.status,
            java.util.Collections.unmodifiableList(capability(snapshot).toList()),
            java.util.Collections.unmodifiableList(adaptive.toList()), java.util.Collections.unmodifiableList(routeVertices.toList()),
            java.util.Collections.unmodifiableList(crossings.map { it.copy(geometry = java.util.Collections.unmodifiableList(it.geometry.toList())) }),
            java.util.Collections.unmodifiableList(snapshot.lakeIds.sorted().map { "lake:$it" }))
    }

    internal fun capability(snapshot: RegionalTerrainSnapshot): List<ComponentCapability> =
        SourceQualificationPolicy.capabilities(snapshot)

    internal fun regionBounds(region: RegionId) = provider.getRegion(region).bounds.let { SpatialBounds(it.minX, it.minY, it.maxX, it.maxY) }
    internal fun regionGridBounds(region: RegionId): SpatialBounds {
        require(region.x in 0 until coordinates.regionCount && region.y in 0 until coordinates.regionCount)
        return SpatialBounds(region.x * regionSizeM, region.y * regionSizeM,
            ((region.x + 1) * regionSizeM).coerceAtMost(worldExtentM),
            ((region.y + 1) * regionSizeM).coerceAtMost(worldExtentM))
    }
    internal fun providerSnapshotView(region: RegionId) = provider.getRegion(region)
}

data class ChunkConfig(
    val chunkSizeM: Int = WorldSpatialConfig.BASELINE.chunkSizeM,
    val sampleSpacingM: Int = 25,
    val algorithmVersion: String = "experimental-l2-v3",
    val maximumSamples: Int = 1_000_000,
    val constraintInfluenceRadiusM: Double = TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M
) {
    init {
        require(chunkSizeM > 0 && sampleSpacingM > 0 && maximumSamples in 1..HARD_MAXIMUM_SAMPLES && algorithmVersion.isNotBlank())
        require(constraintInfluenceRadiusM.isFinite() && constraintInfluenceRadiusM >= 0.0)
    }
    companion object { const val HARD_MAXIMUM_SAMPLES = 1_000_000 }
}

interface ChunkMaterializer {
    val config: ChunkConfig
    fun identityContext(): Pair<String, String>
    fun authoritativeContextRevision(): String = identityContext().let { "${it.first}|${it.second}" }
    fun providerCacheStatistics(): RegionCacheStatistics? = null
    fun generate(key: ChunkKey): ExperimentalChunkSnapshot
}

class ExperimentalChunkGenerator(private val l1: L1SpatialContract, override val config: ChunkConfig = ChunkConfig()) : ChunkMaterializer {
    private val dependencyResolver = ChunkDependencyResolver(l1, config)
    override fun identityContext(): Pair<String, String> = l1.worldId to l1.configurationId
    override fun authoritativeContextRevision(): String = l1.authoritativeContextRevision()
    override fun providerCacheStatistics(): RegionCacheStatistics = l1.providerCacheStatistics()

    override fun generate(key: ChunkKey): ExperimentalChunkSnapshot {
        val dependencies = dependencyResolver.resolve(key)
        val bounds = dependencies.bounds
        fun coordinateCount(min: Double, max: Double) = kotlin.math.ceil((max - min) / config.sampleSpacingM).toLong() + 1L
        val nxCount = coordinateCount(bounds.minX, bounds.maxX)
        val nyCount = coordinateCount(bounds.minY, bounds.maxY)
        require(nxCount * nyCount <= config.maximumSamples) { "Chunk grid exceeds maximum sample count ${config.maximumSamples}" }
        fun axis(min: Double, max: Double, count: Int): DoubleArray {
            val intervals = count - 1
            return DoubleArray(intervals + 1) { i -> if (i == intervals) max else min + i * config.sampleSpacingM }
        }
        val nx = nxCount.toInt()
        val ny = nyCount.toInt()
        val xs = axis(bounds.minX, bounds.maxX, nx)
        val ys = axis(bounds.minY, bounds.maxY, ny)
        val original = DoubleArray(nx * ny)
        val conditioned = DoubleArray(nx * ny)
        val regions = linkedSetOf<RegionId>()
        val sampleOwners = MutableList(nx * ny) { RegionId(0, 0) }
        val sampleStatuses = MutableList(nx * ny) { "NOT_EVALUATED" }
        val snapshots = linkedMapOf<RegionId, RegionalTerrainSnapshot>()
        dependencies.regionsToLoad.forEach { snapshots[it] = l1.providerSnapshotView(it) }
        val capabilitiesByRegion = linkedMapOf<RegionId, List<ComponentCapability>>()
        for (y in 0 until ny) for (x in 0 until nx) {
            val px = xs[x]
            val py = ys[y]
            val position = WorldPosition(px, py)
            val region = l1.regionAt(position)
            val snapshot = snapshots.getValue(region)
            val sample = l1.sampleElevation(position, snapshot)
            regions += sample.sourceRegion
            sampleOwners[y * nx + x] = sample.sourceRegion
            sampleStatuses[y * nx + x] = snapshot.status
            capabilitiesByRegion.getOrPut(region) { l1.capability(snapshot) }
            original[y * nx + x] = sample.originalM
            conditioned[y * nx + x] = sample.conditionedM
        }
        // Fetch a one-cell L1 halo once per chunk so cell-centered interpolation has a
        // complete stencil and both neighboring chunks evaluate the same boundary field.
        val anchorXs = dependencies.sourceAnchorXCoordinatesM
        val anchorYs = dependencies.sourceAnchorYCoordinatesM
        val anchors = ArrayList<Triple<WorldPosition, ElevationSample, String>>()
        val anchorSourceRevisions = linkedSetOf<String>()
        for (py in anchorYs) for (px in anchorXs) {
            val p = WorldPosition(px, py)
            val region = l1.regionAt(p)
            val regional = snapshots.getValue(region)
            anchors += Triple(p, l1.sampleElevation(p, regional), regional.status)
            anchorSourceRevisions += "${region.x},${region.y}:${regional.status}:${regional.graphIdentity}:${regional.qualificationScope}:${regional.regionalMeasurementsComplete}"
        }
        val anchorLookup = anchors.associateBy { it.first }
        val anchorOriginal = DoubleArray(anchorXs.size * anchorYs.size)
        val anchorConditioned = DoubleArray(anchorOriginal.size)
        val anchorStatuses = MutableList(anchorOriginal.size) { "NOT_EVALUATED" }
        val anchorRegions = MutableList(anchorOriginal.size) { RegionId(0, 0) }
        for (ay in anchorYs.indices) for (ax in anchorXs.indices) {
            val index = ay * anchorXs.size + ax
            val point = WorldPosition(anchorXs[ax], anchorYs[ay])
            val anchor = anchorLookup[point] ?: continue
            anchorOriginal[index] = anchor.second.originalM
            anchorConditioned[index] = anchor.second.conditionedM
            anchorStatuses[index] = anchor.third
            anchorRegions[index] = anchor.second.sourceRegion
        }
        val sourceAnchorGrid = L1SourceAnchorGrid(anchorXs, anchorYs, anchorOriginal, anchorConditioned, anchorStatuses,
            anchorSourceRevisions.toList(), anchorRegions)
        // Include every L1 region intersecting the footprint, including narrow edge-only dependencies.
        dependencies.footprintRegions.forEach { region ->
            val snapshot = snapshots.getValue(region)
            regions += region
            capabilitiesByRegion.getOrPut(region) { l1.capability(snapshot) }
        }
        val statuses = regions.associateWith { snapshots.getValue(it).status }
        val caps = regions.flatMap { capabilitiesByRegion.getValue(it) }.distinctBy { it.component }.map { cap ->
            val states = regions.map { region -> capabilitiesByRegion.getValue(region).single { it.component == cap.component }.state }
            cap.copy(state = states.maxBy { capabilityRank(it) })
        }
        val features = regions.flatMap { region ->
            val snapshot = snapshots.getValue(region)
            val adaptiveGeometry = (snapshot.adaptiveRefinementPatches().flatMap { it.nodes }.associate { it.id to WorldPosition(it.xM, it.yM) } +
                snapshot.typedAdaptiveConnectorRoutes().flatMap { it.vertices }.associate { it.id to WorldPosition(it.xM, it.yM) })
            val portMetadata = snapshot.spatialBoundaryPorts().associateBy { it.crossingId }
            snapshot.physicalBoundaryPorts().mapNotNull { p ->
                if (p.crossingX_M in bounds.minX..bounds.maxX && p.crossingY_M in bounds.minY..bounds.maxY)
                    CanonicalWaterFeature("river:${p.crossingId}", "river-crossing", null, false, WorldPosition(p.crossingX_M, p.crossingY_M),
                        portMetadata[p.crossingId]?.sourceRegion, portMetadata[p.crossingId]?.destinationRegion, p.direction,
                        p.annualVolumeM3PerYear, p.adaptiveConnectorPath.mapNotNull { adaptiveGeometry[it] }, snapshot.qualificationScope,
                        portMetadata[p.crossingId]?.sourceRegion,
                        if (p.crossingX_M == bounds.minX || p.crossingX_M == bounds.maxX || p.crossingY_M == bounds.minY || p.crossingY_M == bounds.maxY)
                            SpatialFeatureVisibility.SHARED_BOUNDARY else SpatialFeatureVisibility.INTERIOR,
                        qualificationReason = "Regional evidence only; physical route continuity is not independently qualified") else null
            } + snapshot.lakeFootprintCellIndices().mapNotNull { (id, cells) ->
                if (cells.isEmpty()) null else {
                    val rb = snapshot.bounds
                    val lakeBounds = SpatialBounds(rb.minX + cells.minOf { it % snapshot.width } * snapshot.cellSizeM,
                        rb.minY + cells.minOf { it / snapshot.width } * snapshot.cellSizeM,
                        rb.minX + (cells.maxOf { it % snapshot.width } + 1) * snapshot.cellSizeM,
                        rb.minY + (cells.maxOf { it / snapshot.width } + 1) * snapshot.cellSizeM)
                    if (lakeBounds.minX < bounds.maxX && bounds.minX < lakeBounds.maxX && lakeBounds.minY < bounds.maxY && bounds.minY < lakeBounds.maxY) {
                        val clipped = SpatialBounds(maxOf(lakeBounds.minX, bounds.minX), maxOf(lakeBounds.minY, bounds.minY),
                            minOf(lakeBounds.maxX, bounds.maxX), minOf(lakeBounds.maxY, bounds.maxY))
                        val shared = lakeBounds.minX <= bounds.minX || lakeBounds.maxX >= bounds.maxX ||
                            lakeBounds.minY <= bounds.minY || lakeBounds.maxY >= bounds.maxY
                        CanonicalWaterFeature("lake:$id", "lake-footprint", lakeBounds, false,
                            qualificationScope = snapshot.qualificationScope,
                            visibility = if (shared) SpatialFeatureVisibility.SHARED_BOUNDARY else SpatialFeatureVisibility.INTERIOR,
                            clippedBounds = clipped, qualificationReason = "Footprint fragment is available; shoreline and bathymetry are unsupported")
                    } else null
                }
            }
        }.distinctBy { it.id }.sortedBy { it.id }
        fun withinChunk(p: WorldPosition) = p.xMeters >= bounds.minX && p.xMeters <= bounds.maxX && p.yMeters >= bounds.minY && p.yMeters <= bounds.maxY
        val adaptiveNodes = regions.sorted().flatMap { region -> snapshots.getValue(region).adaptiveRefinementPatches().flatMap { it.nodes }.map { node ->
            SpatialAdaptiveNode(node.id, WorldPosition(node.xM, node.yM), node.cellSizeM, node.elevationM,
                node.conditionedElevationM, snapshots.getValue(region).status)
        } }.filter { withinChunk(it.position) }.sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters }))
        val adaptiveVertices = regions.sorted().flatMap { region -> snapshots.getValue(region).typedAdaptiveConnectorRoutes().flatMap { it.vertices }.map { vertex ->
            SpatialAdaptiveVertex(vertex.id, WorldPosition(vertex.xM, vertex.yM), vertex.originalElevationM,
                vertex.conditionedElevationM, snapshots.getValue(region).status)
        } }.filter { withinChunk(it.position) }.sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters }))
        val sources = regions.sorted().map {
            val source = snapshots.getValue(it)
            "${it.x},${it.y}:${statuses.getValue(it)}:${source.graphIdentity}:${source.qualificationScope}:${source.regionalMeasurementsComplete}"
        }
        val identity = ChunkSpatialIdentity(l1.worldId, l1.configurationId, key, partitionId = "square:${config.chunkSizeM}m@0,0")
        val constraintAnchors = linkedSetOf<WorldPosition>()
        val constraintSources = linkedSetOf<String>()
        val radius = config.constraintInfluenceRadiusM
        fun withinConstraintHalo(point: WorldPosition): Boolean {
            val dx = maxOf(bounds.minX - point.xMeters, 0.0, point.xMeters - bounds.maxX)
            val dy = maxOf(bounds.minY - point.yMeters, 0.0, point.yMeters - bounds.maxY)
            return dx * dx + dy * dy <= radius * radius
        }
        for (region in dependencies.constraintRegions) {
            val regional = snapshots.getValue(region)
            constraintSources += "${region.x},${region.y}:${regional.status}:${regional.graphIdentity}:${regional.qualificationScope}:${regional.regionalMeasurementsComplete}"
            val patches = regional.adaptiveRefinementPatches()
            patches.flatMap { it.nodes }.forEach { node ->
                val point = WorldPosition(node.xM, node.yM)
                if (withinConstraintHalo(point)) constraintAnchors += point
            }
            val vertices = regional.typedAdaptiveConnectorRoutes().flatMap { it.vertices }
            vertices.forEach { vertex ->
                val point = WorldPosition(vertex.xM, vertex.yM)
                if (withinConstraintHalo(point)) constraintAnchors += point
            }
            val vertexById = vertices.associateBy { it.id }
            regional.physicalBoundaryPorts().forEach { port ->
                val crossing = WorldPosition(port.crossingX_M, port.crossingY_M)
                if (withinConstraintHalo(crossing)) constraintAnchors += crossing
                port.adaptiveConnectorPath.mapNotNull(vertexById::get).forEach { vertex ->
                    val point = WorldPosition(vertex.xM, vertex.yM)
                    if (withinConstraintHalo(point)) constraintAnchors += point
                }
            }
        }
        val sampledContent = SpatialSnapshotFingerprintBuilder.build(SpatialFingerprintInput(
            config.algorithmVersion, config.sampleSpacingM, identity, bounds, xs, ys, nx, ny,
            original, conditioned, sources + constraintSources, caps, statuses, features,
            adaptiveNodes, adaptiveVertices, constraintAnchors.toList()))
        val content = digest("$sampledContent|${sourceAnchorGrid.fingerprint}|constraint-radius=${config.constraintInfluenceRadiusM}")
        return ExperimentalChunkSnapshot(identity, bounds, regions.sorted(), caps, statuses, config.sampleSpacingM, original, conditioned,
            nx, ny, xs.copyOf(), ys.copyOf(), sampleOwners, sampleStatuses, adaptiveNodes, adaptiveVertices, features,
            ChunkContentRevision(config.algorithmVersion, (sources + constraintSources).distinct().sorted(), content), sourceAnchorGrid,
            constraintAnchors.toList(), config.constraintInfluenceRadiusM)
    }
}

private fun digest(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8)).joinToString("") { "%02x".format(it) }
private fun capabilityRank(value: SpatialCapability) = when (value) {
    SpatialCapability.NOT_APPLICABLE -> 0
    SpatialCapability.AVAILABLE -> 1
    SpatialCapability.PARTIALLY_QUALIFIED -> 2
    SpatialCapability.NOT_EVALUATED -> 3
    SpatialCapability.UNSUPPORTED -> 4
    SpatialCapability.UNSATISFIED -> 5
}
