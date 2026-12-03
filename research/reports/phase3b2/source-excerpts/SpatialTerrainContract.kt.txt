package com.dungeonMaster.terrainresearch

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.math.floor

/** Canonical L1/L2 coordinates. X and Y are meters from the southwest (0,0) world origin. */
data class WorldPosition(val xMeters: Double, val yMeters: Double) {
    init { require(xMeters.isFinite() && yMeters.isFinite()) }
}

data class ChunkKey(val x: Long, val y: Long)
data class SpatialBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    init { require(maxX >= minX && maxY >= minY) }
    fun containsHalfOpen(p: WorldPosition) = p.xMeters >= minX && p.xMeters < maxX && p.yMeters >= minY && p.yMeters < maxY
}

enum class SpatialCapability { AVAILABLE, PARTIALLY_QUALIFIED, UNSUPPORTED }
data class ComponentCapability(val component: String, val state: SpatialCapability, val reason: String? = null)
data class ElevationSample(val position: WorldPosition, val originalM: Double, val conditionedM: Double, val sourceRegion: RegionId)
data class CanonicalWaterFeature(val id: String, val kind: String, val bounds: SpatialBounds?, val qualified: Boolean)
data class SpatialAdaptiveNode(val position: WorldPosition, val cellSizeM: Double, val originalElevationM: Double, val conditionedElevationM: Double)
data class L1RegionView(
    val region: RegionId,
    val bounds: SpatialBounds,
    val qualificationStatus: String,
    val capabilities: List<ComponentCapability>,
    val adaptiveNodes: List<SpatialAdaptiveNode>,
    val riverCrossings: List<CanonicalWaterFeature>,
    val lakeFeatureIds: List<String>
)

data class ChunkSpatialIdentity(val worldId: String, val configurationId: String, val key: ChunkKey, val schemaVersion: Int = 1) {
    val stableId: String = digest("$schemaVersion|$worldId|$configurationId|${key.x}|${key.y}")
}

data class ChunkContentRevision(val algorithmVersion: String, val sourceRevisions: List<String>, val fingerprint: String)

/** Experimental immutable chunk. All array getters return detached copies. */
class ExperimentalChunkSnapshot internal constructor(
    val identity: ChunkSpatialIdentity,
    val bounds: SpatialBounds,
    val sourceRegions: List<RegionId>,
    val capabilities: List<ComponentCapability>,
    val qualificationStatuses: Map<RegionId, String>,
    val sampleSpacingM: Int,
    private val original: DoubleArray,
    private val conditioned: DoubleArray,
    val width: Int,
    val height: Int,
    val waterFeatures: List<CanonicalWaterFeature>,
    val contentRevision: ChunkContentRevision
) {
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
    init {
        require(worldId.isNotBlank() && configurationId.isNotBlank())
        require(worldExtentM > 0 && regionSizeM > 0 && cellSizeM > 0)
    }
    val worldBounds = SpatialBounds(0.0, 0.0, worldExtentM, worldExtentM)

    fun regionAt(position: WorldPosition): RegionId {
        require(position.xMeters in 0.0..worldExtentM && position.yMeters in 0.0..worldExtentM) { "Position outside world" }
        val last = floor((worldExtentM - 1e-9) / regionSizeM).toInt()
        val x = if (position.xMeters == worldExtentM) last else floor(position.xMeters / regionSizeM).toInt()
        val y = if (position.yMeters == worldExtentM) last else floor(position.yMeters / regionSizeM).toInt()
        return RegionId(x, y)
    }

    /** Nearest L1 cell-center sample; ties choose the lower raster index. No cross-region interpolation. */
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
        return ElevationSample(position, snapshot.originalElevationM()[index], snapshot.conditionedElevationM()[index], region)
    }

    fun capability(region: RegionId): List<ComponentCapability> {
        return capability(provider.getRegion(region))
    }

    /** Explicit regional detail view retains adaptive samples instead of resampling them onto the base grid. */
    fun regionView(region: RegionId): L1RegionView {
        val snapshot = provider.getRegion(region)
        val result = snapshot.copyResult()
        val bounds = snapshot.bounds
        val adaptive = result.adaptiveRefinementPatches.flatMap { patch -> patch.nodes }.map { node ->
            SpatialAdaptiveNode(WorldPosition(node.xM, node.yM), node.cellSizeM, node.elevationM, node.conditionedElevationM)
        }
        val crossings = result.physicalBoundaryPorts.map { port ->
            CanonicalWaterFeature("river:${port.crossingId}", "river-crossing", null, snapshot.status == "PASS")
        }.distinctBy { it.id }.sortedBy { it.id }
        return L1RegionView(region, SpatialBounds(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY), snapshot.status,
            capability(snapshot), adaptive, crossings, result.refinedLakeFootprints.keys.sorted().map { "lake:$it" })
    }

    internal fun capability(snapshot: RegionalTerrainSnapshot): List<ComponentCapability> {
        val terrain = if (snapshot.status == "PASS") SpatialCapability.AVAILABLE else SpatialCapability.PARTIALLY_QUALIFIED
        val lakes = when {
            snapshot.lakeIds.isEmpty() -> SpatialCapability.AVAILABLE
            snapshot.status == "PASS" -> SpatialCapability.PARTIALLY_QUALIFIED
            else -> SpatialCapability.UNSUPPORTED
        }
        return listOf(
            ComponentCapability("original-elevation", terrain, snapshot.message),
            ComponentCapability("conditioned-elevation", terrain, snapshot.message),
            ComponentCapability("effective-drainage", terrain, snapshot.message),
            ComponentCapability("physical-river-crossings", if (snapshot.status == "PASS") SpatialCapability.AVAILABLE else SpatialCapability.PARTIALLY_QUALIFIED, snapshot.message),
            ComponentCapability("lake-footprint", lakes, if (snapshot.lakeIds.isEmpty()) null else snapshot.message ?: "Scoped regional result; independent closure not implied"),
            ComponentCapability("lake-shoreline-and-bathymetry", if (snapshot.lakeIds.isEmpty()) SpatialCapability.AVAILABLE else SpatialCapability.UNSUPPORTED, "Historical shoreline and bathymetry qualification remains incomplete")
        )
    }

    internal fun regionBounds(region: RegionId) = provider.getRegion(region).bounds.let { SpatialBounds(it.minX, it.minY, it.maxX, it.maxY) }
    internal fun providerSnapshot(region: RegionId) = provider.getRegion(region).copyResult()
    internal fun providerSnapshotView(region: RegionId) = provider.getRegion(region)
}

data class ChunkConfig(val chunkSizeM: Int = 250, val sampleSpacingM: Int = 250, val algorithmVersion: String = "experimental-l2-v1") {
    init { require(chunkSizeM > 0 && sampleSpacingM > 0 && algorithmVersion.isNotBlank()) }
}

class ExperimentalChunkGenerator(private val l1: L1SpatialContract, private val config: ChunkConfig = ChunkConfig()) {
    fun generate(key: ChunkKey): ExperimentalChunkSnapshot {
        val minX = key.x.toDouble() * config.chunkSizeM
        val minY = key.y.toDouble() * config.chunkSizeM
        require(minX < l1.worldExtentM && minY < l1.worldExtentM && minX + config.chunkSizeM > 0 && minY + config.chunkSizeM > 0) { "Chunk outside world" }
        val bounds = SpatialBounds(minX.coerceAtLeast(0.0), minY.coerceAtLeast(0.0),
            (minX + config.chunkSizeM).coerceAtMost(l1.worldExtentM), (minY + config.chunkSizeM).coerceAtMost(l1.worldExtentM))
        val nx = floor((bounds.maxX - bounds.minX) / config.sampleSpacingM).toInt() + 1
        val ny = floor((bounds.maxY - bounds.minY) / config.sampleSpacingM).toInt() + 1
        val original = DoubleArray(nx * ny)
        val conditioned = DoubleArray(nx * ny)
        val regions = linkedSetOf<RegionId>()
        val snapshots = linkedMapOf<RegionId, RegionalTerrainSnapshot>()
        val capabilitiesByRegion = linkedMapOf<RegionId, List<ComponentCapability>>()
        for (y in 0 until ny) for (x in 0 until nx) {
            val px = (bounds.minX + x * config.sampleSpacingM).coerceAtMost(bounds.maxX)
            val py = (bounds.minY + y * config.sampleSpacingM).coerceAtMost(bounds.maxY)
            val position = WorldPosition(px, py)
            val region = l1.regionAt(position)
            val snapshot = snapshots.getOrPut(region) { l1.providerSnapshotView(region) }
            val sample = l1.sampleElevation(position, snapshot)
            regions += sample.sourceRegion
            capabilitiesByRegion.getOrPut(region) { l1.capability(snapshot) }
            original[y * nx + x] = sample.originalM
            conditioned[y * nx + x] = sample.conditionedM
        }
        val statuses = regions.associateWith { snapshots.getValue(it).status }
        val caps = regions.flatMap { capabilitiesByRegion.getValue(it) }.distinctBy { it.component }.map { cap ->
            val states = regions.map { region -> capabilitiesByRegion.getValue(region).single { it.component == cap.component }.state }
            when {
                SpatialCapability.UNSUPPORTED in states -> cap.copy(state = SpatialCapability.UNSUPPORTED)
                SpatialCapability.PARTIALLY_QUALIFIED in states -> cap.copy(state = SpatialCapability.PARTIALLY_QUALIFIED)
                else -> cap
            }
        }
        val features = regions.flatMap { region ->
            val s = snapshots.getValue(region).copyResult()
            s.physicalBoundaryPorts.mapNotNull { p ->
                if (p.crossingX_M in bounds.minX..bounds.maxX && p.crossingY_M in bounds.minY..bounds.maxY)
                    CanonicalWaterFeature("river:${p.crossingId}", "river-crossing", null, s.status == "PASS") else null
            } + s.refinedLakeFootprints.keys.map { id -> CanonicalWaterFeature("lake:$id", "lake-footprint", bounds, false) }
        }.distinctBy { it.id }.sortedBy { it.id }
        val sources = regions.sorted().map { "${it.x},${it.y}:${statuses.getValue(it)}" }
        val content = digest(original.joinToString(",") + "|" + conditioned.joinToString(",") + "|" + features.joinToString { it.id })
        val identity = ChunkSpatialIdentity(l1.worldId, l1.configurationId, key)
        return ExperimentalChunkSnapshot(identity, bounds, regions.sorted(), caps, statuses, config.sampleSpacingM, original, conditioned,
            nx, ny, features, ChunkContentRevision(config.algorithmVersion, sources, content))
    }
}

private fun digest(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8)).joinToString("") { "%02x".format(it) }
