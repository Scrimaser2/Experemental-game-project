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
class ExperimentalChunkSnapshot internal constructor(private val data: ExperimentalChunkSnapshotData) {
    val identity = data.identity
    val bounds = data.bounds
    val sampleSpacingM = data.grid.geometry.sampleSpacingM
    val width = data.grid.geometry.width
    val height = data.grid.geometry.height
    val contentRevision = data.provenance.contentRevision
    val sourceAnchorGrid = data.provenance.sourceAnchorGrid
    val constraintInfluenceRadiusM = data.features.constraintInfluenceRadiusM
    private val original = data.grid.elevations.original.copyOf()
    private val conditioned = data.grid.elevations.conditioned.copyOf()
    val sourceRegions: List<RegionId> = java.util.Collections.unmodifiableList(data.regionQualifications.sourceRegions.toList())
    val capabilities: List<ComponentCapability> = java.util.Collections.unmodifiableList(data.regionQualifications.capabilities.toList())
    val qualificationStatuses: Map<RegionId, String> = java.util.Collections.unmodifiableMap(data.regionQualifications.statuses.toMap())
    val adaptiveNodes: List<SpatialAdaptiveNode> = java.util.Collections.unmodifiableList(data.features.adaptiveNodes.toList())
    val adaptiveRouteVertices: List<SpatialAdaptiveVertex> = java.util.Collections.unmodifiableList(data.features.adaptiveVertices.toList())
    val waterFeatures: List<CanonicalWaterFeature> = java.util.Collections.unmodifiableList(data.features.waterFeatures.map { feature ->
        feature.copy(geometry = java.util.Collections.unmodifiableList(feature.geometry.toList()))
    })
    val protectedFeatureAnchors: List<WorldPosition> = java.util.Collections.unmodifiableList(
        (data.features.protectedFeatureAnchors.ifEmpty {
            adaptiveNodes.map { it.position } + adaptiveRouteVertices.map { it.position } +
                waterFeatures.flatMap { it.geometry + listOfNotNull(it.position) }
        }).distinct().sortedWith(compareBy({ it.xMeters }, { it.yMeters }))
    )
    private val sampleXs = data.grid.geometry.xCoordinatesM.copyOf()
    private val sampleYs = data.grid.geometry.yCoordinatesM.copyOf()
    private val sampleOwners = java.util.Collections.unmodifiableList(data.grid.sampleSourceRegions.toList())
    private val sampleStatuses = java.util.Collections.unmodifiableList(data.grid.sampleQualificationStatuses.toList())
    val sampleXCoordinatesM: DoubleArray get() = sampleXs.copyOf()
    val sampleYCoordinatesM: DoubleArray get() = sampleYs.copyOf()
    val gameplaySuitability: SpatialGameplaySuitability = if (
        this.qualificationStatuses.values.all { it == "PASS" } &&
        this.capabilities.filter { it.component in setOf("original-elevation", "conditioned-elevation", "effective-drainage", "lake-footprint", "lake-shoreline-and-bathymetry") }
            .all { it.state == SpatialCapability.AVAILABLE || it.state == SpatialCapability.NOT_APPLICABLE || it.state == SpatialCapability.PARTIALLY_QUALIFIED }
    ) SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY else SpatialGameplaySuitability.UNSUITABLE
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
        val snapshots = linkedMapOf<RegionId, RegionalTerrainSnapshot>()
        dependencies.regionsToLoad.forEach { snapshots[it] = l1.providerSnapshotView(it) }
        val samples = RegionalElevationSampler(l1, config).sample(dependencies, snapshots)
        val identity = ChunkSpatialIdentity(l1.worldId, l1.configurationId, key,
            partitionId = "square:${config.chunkSizeM}m@0,0")
        val features = SpatialFeatureExtractor(dependencies.bounds, samples.regions, snapshots,
            dependencies, config.constraintInfluenceRadiusM).extract()
        val sourceRevisions = samples.regions.sorted().map { region ->
            val source = snapshots.getValue(region)
            "${region.x},${region.y}:${samples.statuses.getValue(region)}:${source.graphIdentity}:${source.qualificationScope}:${source.regionalMeasurementsComplete}"
        }
        val allSourceRevisions = sourceRevisions + features.constraintSourceRevisions
        val sampledContent = SpatialSnapshotFingerprintBuilder.build(SpatialFingerprintInput(
            config.algorithmVersion, config.sampleSpacingM, identity, dependencies.bounds,
            samples.xs, samples.ys, samples.xs.size, samples.ys.size, samples.original, samples.conditioned,
            allSourceRevisions, samples.capabilities, samples.statuses, features.waterFeatures,
            features.adaptiveNodes, features.adaptiveVertices, features.protectedFeatureAnchors))
        val content = digest("$sampledContent|${samples.sourceAnchorGrid.fingerprint}|constraint-radius=${config.constraintInfluenceRadiusM}")
        val snapshotData = ExperimentalChunkSnapshotData(identity, dependencies.bounds,
            SnapshotRegionQualifications(samples.regions.sorted(), samples.capabilities, samples.statuses),
            SnapshotGridData(SnapshotGridGeometry(config.sampleSpacingM, samples.xs.size, samples.ys.size,
                samples.xs, samples.ys), SnapshotElevationValues(samples.original, samples.conditioned),
                samples.sampleOwners, samples.sampleStatuses),
            SnapshotFeatureData(features.adaptiveNodes, features.adaptiveVertices, features.waterFeatures,
                features.protectedFeatureAnchors, config.constraintInfluenceRadiusM),
            SnapshotSourceProvenance(ChunkContentRevision(config.algorithmVersion, allSourceRevisions.distinct().sorted(), content),
                samples.sourceAnchorGrid))
        return ExperimentalChunkSnapshot(snapshotData)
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
