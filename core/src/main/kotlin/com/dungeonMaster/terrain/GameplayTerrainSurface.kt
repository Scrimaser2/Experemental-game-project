package com.dungeonMaster.terrain

import com.dungeonMaster.spatial.*

import com.dungeonMaster.generation.WorldSeed
import java.util.Collections
import kotlin.math.*

/** Sampling density for materialized gameplay surfaces; this never changes physical chunk identity. */
data class TerrainResolutionProfile(val id: String, val sampleSpacingM: Int, val maximumSamples: Int = 1_000_000) {
    init { require(id.isNotBlank() && sampleSpacingM > 0 && maximumSamples > 0) }
    fun chunkConfig(chunkSizeM: Int = 250, algorithmVersion: String = "gameplay-surface-v1",
                    constraintInfluenceRadiusM: Double = TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M) =
        ChunkConfig(chunkSizeM, sampleSpacingM, algorithmVersion, maximumSamples, constraintInfluenceRadiusM)
    companion object {
        // Prepared once at class initialization and never mutated; the
        // unmodifiable wrapper prevents external mutation of this shared
        // lookup table through the public companion reference (ARCH-015).
        val PROFILES = Collections.unmodifiableMap(listOf(1, 2, 5, 10, 25).associate { spacing ->
            val intervals = ceil(250.0 / spacing).toInt()
            "${spacing}m" to TerrainResolutionProfile("${spacing}m", spacing, (intervals + 1) * (intervals + 1))
        })
        val DEFAULT = PROFILES.getValue("5m")
    }
}

enum class TerrainQueryStatus { AVAILABLE, RESTRICTED, UNAVAILABLE }
data class TerrainHeightResult(val status: TerrainQueryStatus, val elevationM: Double?, val sourceRevision: String, val reason: String? = null)
data class TerrainNormalResult(val status: TerrainQueryStatus, val x: Double?, val y: Double?, val z: Double?, val sourceRevision: String, val reason: String? = null)
data class TerrainSlopeResult(val status: TerrainQueryStatus, val degrees: Double?, val sourceRevision: String, val reason: String? = null)
data class TerrainGroundIntersection(val status: TerrainQueryStatus, val position: WorldPosition?, val elevationM: Double?,
                                     val sourceRevision: String, val reason: String? = null)
enum class TerrainWaterClass { LAND, WATER, UNKNOWN, RESTRICTED }
data class TerrainWaterClassification(val classification: TerrainWaterClass, val featureIds: List<String>, val reason: String?)

data class TerrainSurfaceConfig(
    val maximumDetailM: Double = 3.0,
    val detailWavelengthM: Double = 32.0,
    val featureAttenuationRadiusM: Double = TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M,
    val sourceCellSizeM: Double = 250.0,
    val seed: Long = 24301L,
    val algorithmVersion: String = "gameplay-surface-v2"
) {
    init {
        require(maximumDetailM.isFinite() && maximumDetailM >= 0.0)
        require(detailWavelengthM.isFinite() && detailWavelengthM > 0.0)
        require(featureAttenuationRadiusM.isFinite() && featureAttenuationRadiusM > 0.0)
        require(sourceCellSizeM.isFinite() && sourceCellSizeM > 0.0)
        require(algorithmVersion.isNotBlank())
    }

    companion object {
        private const val DETAIL_NAMESPACE = 0x5445525241494EL
        private const val REFERENCE_WORLD_SEED = 24301L

        /** Derives a stable terrain-detail stream while preserving the qualified reference seed's existing field. */
        fun forWorldSeed(worldSeed: Long): TerrainSurfaceConfig {
            val seed = WorldSeed(worldSeed).derive(DETAIL_NAMESPACE) xor
                WorldSeed(REFERENCE_WORLD_SEED).derive(DETAIL_NAMESPACE) xor REFERENCE_WORLD_SEED
            return TerrainSurfaceConfig(seed = seed)
        }
    }
}

enum class RiverGeometryStatus { SUPPORTED_SOURCE_ROUTE, PARTIALLY_QUALIFIED_ROUTE, CROSSING_ONLY, UNSUPPORTED_ROUTE, NOT_EVALUATED }
data class RiverGeometry(val id: String, val status: RiverGeometryStatus, val centerline: List<WorldPosition>,
                         val annualVolumeM3PerYear: Double?, val reason: String?)

/** Projects only connected source geometry; isolated crossings never become a fabricated river. */
fun riverGeometry(feature: CanonicalWaterFeature): RiverGeometry {
    val route = feature.geometry.distinct()
    val status = when {
        feature.kind != "river-crossing" -> RiverGeometryStatus.NOT_EVALUATED
        route.size >= 2 && feature.qualified -> RiverGeometryStatus.SUPPORTED_SOURCE_ROUTE
        route.size >= 2 -> RiverGeometryStatus.PARTIALLY_QUALIFIED_ROUTE
        feature.qualificationScope?.contains("NOT_EVALUATED", ignoreCase = true) == true -> RiverGeometryStatus.NOT_EVALUATED
        feature.position != null -> RiverGeometryStatus.CROSSING_ONLY
        else -> RiverGeometryStatus.UNSUPPORTED_ROUTE
    }
    return RiverGeometry(feature.id, status, route, feature.annualVolumeM3PerYear, feature.qualificationReason)
}

/** Renderer-independent view of one immutable L1 chunk, shared by rendering and collision consumers. */
interface GameplayTerrainSurface {
    val identity: ChunkSpatialIdentity
    val contentRevision: String
    fun sampleHeight(position: WorldPosition): TerrainHeightResult
    fun sampleNormal(position: WorldPosition): TerrainNormalResult
    fun sampleSlope(position: WorldPosition): TerrainSlopeResult
    fun intersectVertical(position: WorldPosition, rayOriginElevationM: Double): TerrainGroundIntersection
    fun classifyWater(position: WorldPosition): TerrainWaterClassification

    /** Fills caller-owned row-major buffers to avoid allocating one result per terrain vertex. */
    fun sampleHeightGrid(xCoordinatesM: DoubleArray, yCoordinatesM: DoubleArray, elevationsOutM: DoubleArray, statusesOut: ByteArray) {
        require(elevationsOutM.size == xCoordinatesM.size * yCoordinatesM.size && statusesOut.size == elevationsOutM.size)
        for (row in yCoordinatesM.indices) for (column in xCoordinatesM.indices) {
            val index = row * xCoordinatesM.size + column
            val result = sampleHeight(WorldPosition(xCoordinatesM[column], yCoordinatesM[row]))
            elevationsOutM[index] = result.elevationM ?: Double.NaN
            statusesOut[index] = when (result.status) {
                TerrainQueryStatus.AVAILABLE -> 0
                TerrainQueryStatus.RESTRICTED -> 1
                TerrainQueryStatus.UNAVAILABLE -> 2
            }
        }
    }
}

/**
 * Continuous bilinear reconstruction over the chunk's canonical samples with bounded, world-anchored
 * detail. Input samples and qualification are preserved; the procedural field is a gameplay-only layer.
 */
class ReconstructedGameplayTerrainSurface(
    private val snapshot: ExperimentalChunkSnapshot,
    private val config: TerrainSurfaceConfig = TerrainSurfaceConfig()
) : GameplayTerrainSurface {
    override val identity: ChunkSpatialIdentity get() = snapshot.identity
    override val contentRevision: String = digest("${config.algorithmVersion}|${snapshot.identity.stableId}|${surfaceSourceRevision()}|${config.maximumDetailM}|${config.detailWavelengthM}|${config.featureAttenuationRadiusM}|${config.sourceCellSizeM}|${config.seed}")
    private val xs = snapshot.sampleXCoordinatesM
    private val ys = snapshot.sampleYCoordinatesM
    private val heights = snapshot.conditionedElevationM()
    private val sourceStatus = if (snapshot.gameplaySuitability == SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY) TerrainQueryStatus.AVAILABLE else TerrainQueryStatus.RESTRICTED
    private val protectedAnchors = snapshot.protectedFeatureAnchors

    init {
        require(xs.size == snapshot.width && ys.size == snapshot.height && heights.size == snapshot.width * snapshot.height)
        require(config.featureAttenuationRadiusM <= snapshot.constraintInfluenceRadiusM) {
            "Chunk constraint halo ${snapshot.constraintInfluenceRadiusM}m is smaller than surface influence ${config.featureAttenuationRadiusM}m"
        }
    }

    private fun surfaceSourceRevision(): String = digest(buildString {
        append(snapshot.sourceAnchorGrid?.fingerprint ?: snapshot.contentRevision.fingerprint)
        append('|').append(snapshot.contentRevision.sourceRevisions.sorted().joinToString("|"))
        snapshot.waterFeatures.sortedBy { it.id }.forEach { feature ->
            append('|').append(feature.id).append('|').append(feature.kind).append('|').append(feature.qualified)
            append('|').append(feature.qualificationScope).append('|').append(feature.qualificationReason)
            feature.bounds?.let { append('|').append(it.minX).append(',').append(it.minY).append(',').append(it.maxX).append(',').append(it.maxY) }
            feature.position?.let { append('|').append(it.xMeters).append(',').append(it.yMeters) }
            feature.geometry.forEach { append('|').append(it.xMeters).append(',').append(it.yMeters) }
        }
        snapshot.adaptiveNodes.sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters })).forEach {
            append('|').append(it.id).append('|').append(it.position.xMeters).append(',').append(it.position.yMeters)
                .append('|').append(it.conditionedElevationM).append('|').append(it.qualificationStatus)
        }
        snapshot.adaptiveRouteVertices.sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters })).forEach {
            append('|').append(it.id).append('|').append(it.position.xMeters).append(',').append(it.position.yMeters)
                .append('|').append(it.conditionedElevationM).append('|').append(it.qualificationStatus)
        }
        snapshot.protectedFeatureAnchors.forEach { append('|').append(it.xMeters).append(',').append(it.yMeters) }
    })

    override fun sampleHeight(position: WorldPosition): TerrainHeightResult {
        if (!snapshot.bounds.containsInclusive(position)) return TerrainHeightResult(TerrainQueryStatus.UNAVAILABLE, null, contentRevision, "Outside materialized chunk")
        if (sourceStatus == TerrainQueryStatus.RESTRICTED) return TerrainHeightResult(sourceStatus, null, contentRevision, "L1 source qualification does not support gameplay terrain")
        val base = interpolate(position)
        if (base == null) return TerrainHeightResult(TerrainQueryStatus.RESTRICTED, null, contentRevision, "L1 interpolation stencil is unavailable or unqualified")
        val detail = detail(position)
        return TerrainHeightResult(TerrainQueryStatus.AVAILABLE, base + detail, contentRevision)
    }

    override fun sampleHeightGrid(xCoordinatesM: DoubleArray, yCoordinatesM: DoubleArray, elevationsOutM: DoubleArray, statusesOut: ByteArray) {
        require(elevationsOutM.size == xCoordinatesM.size * yCoordinatesM.size && statusesOut.size == elevationsOutM.size)
        for (row in yCoordinatesM.indices) for (column in xCoordinatesM.indices) {
            val index = row * xCoordinatesM.size + column
            val sample = gridSample(WorldPosition(xCoordinatesM[column], yCoordinatesM[row]))
            elevationsOutM[index] = sample.elevationM
            statusesOut[index] = sample.status
        }
    }

    /** Status precedence matches the scalar queries: out of bounds (2) wins over restricted (1). */
    private fun gridSample(p: WorldPosition): GridCellSample {
        val inBounds = snapshot.bounds.containsInclusive(p)
        val value = if (inBounds && sourceStatus == TerrainQueryStatus.AVAILABLE) interpolate(p) else null
        if (value == null) return GridCellSample(Double.NaN, if (!inBounds) 2 else 1)
        return GridCellSample(value + detail(p), 0)
    }

    private data class GridCellSample(val elevationM: Double, val status: Byte)

    override fun sampleNormal(position: WorldPosition): TerrainNormalResult {
        val center = sampleHeight(position)
        if (center.status != TerrainQueryStatus.AVAILABLE) return TerrainNormalResult(center.status, null, null, null, contentRevision, center.reason)
        val step = minOf(config.detailWavelengthM / 16.0, config.sourceCellSizeM / 16.0).coerceAtLeast(.25)
        val left = heightForDerivative(position.xMeters - step, position.yMeters)
        val right = heightForDerivative(position.xMeters + step, position.yMeters)
        val down = heightForDerivative(position.xMeters, position.yMeters - step)
        val up = heightForDerivative(position.xMeters, position.yMeters + step)
        if (listOf(left, right, down, up).any { it == null }) return TerrainNormalResult(TerrainQueryStatus.UNAVAILABLE, null, null, null, contentRevision, "Normal stencil crosses unavailable or restricted source")
        val dx = (right!! - left!!) / (2.0 * step); val dz = (up!! - down!!) / (2.0 * step)
        val length = sqrt(dx * dx + 1.0 + dz * dz)
        return TerrainNormalResult(TerrainQueryStatus.AVAILABLE, -dx / length, 1.0 / length, -dz / length, contentRevision)
    }

    override fun sampleSlope(position: WorldPosition): TerrainSlopeResult {
        val normal = sampleNormal(position)
        if (normal.status != TerrainQueryStatus.AVAILABLE) return TerrainSlopeResult(normal.status, null, contentRevision, normal.reason)
        return TerrainSlopeResult(TerrainQueryStatus.AVAILABLE, Math.toDegrees(acos(normal.y!!.coerceIn(-1.0, 1.0))), contentRevision)
    }

    override fun intersectVertical(position: WorldPosition, rayOriginElevationM: Double): TerrainGroundIntersection {
        require(rayOriginElevationM.isFinite())
        val height = sampleHeight(position)
        if (height.status != TerrainQueryStatus.AVAILABLE) return TerrainGroundIntersection(height.status, null, null, contentRevision, height.reason)
        if (rayOriginElevationM < height.elevationM!!) return TerrainGroundIntersection(TerrainQueryStatus.UNAVAILABLE, null, null, contentRevision, "Ray origin is below surface")
        return TerrainGroundIntersection(TerrainQueryStatus.AVAILABLE, WorldPosition(position.xMeters, position.yMeters), height.elevationM, contentRevision)
    }

    override fun classifyWater(position: WorldPosition): TerrainWaterClassification {
        if (!snapshot.bounds.containsInclusive(position)) return TerrainWaterClassification(TerrainWaterClass.UNKNOWN, emptyList(), "Outside materialized chunk")
        val features = snapshot.waterFeatures.filter { feature ->
            feature.clippedBounds?.containsInclusive(position) == true || feature.bounds?.containsInclusive(position) == true || feature.position == position || feature.geometry.any { it == position }
        }
        if (features.isEmpty()) return TerrainWaterClassification(TerrainWaterClass.UNKNOWN, emptyList(), "L1 land-water classification is not available")
        return TerrainWaterClassification(TerrainWaterClass.RESTRICTED, features.map { it.id },
            features.firstNotNullOfOrNull { it.qualificationReason } ?: "Water feature geometry is not qualified for classification")
    }

    private fun heightForDerivative(x: Double, y: Double): Double? {
        val point = WorldPosition(x, y)
        val value = interpolate(point) ?: return null
        return value + detail(point)
    }

    private fun interpolate(p: WorldPosition): Double? {
        val raster = snapshot.sourceAnchorGrid
        if (raster != null) {
            val x = bracket(raster.xCount, p.xMeters, raster::xCenterAt); val y = bracket(raster.yCount, p.yMeters, raster::yCenterAt)
            fun sourceIndex(ix: Int, iy: Int) = iy * raster.xCount + ix
            val corners = intArrayOf(sourceIndex(x.first, y.first), sourceIndex(x.second, y.first), sourceIndex(x.first, y.second), sourceIndex(x.second, y.second))
            if (corners.any { raster.qualificationStatuses[it] != "PASS" }) return null
            val sourceRegions = corners.map { raster.sourceRegionAt(it) }.filterNotNull().distinct()
            if (sourceRegions.size > 1) return null
            fun at(ix: Int, iy: Int) = raster.conditionedAt(sourceIndex(ix, iy))
            val tx = if (x.first == x.second) 0.0 else ((p.xMeters - raster.xCenterAt(x.first)) / (raster.xCenterAt(x.second) - raster.xCenterAt(x.first))).coerceIn(0.0, 1.0)
            val ty = if (y.first == y.second) 0.0 else ((p.yMeters - raster.yCenterAt(y.first)) / (raster.yCenterAt(y.second) - raster.yCenterAt(y.first))).coerceIn(0.0, 1.0)
            val low = at(x.first, y.first) * (1.0 - tx) + at(x.second, y.first) * tx
            val high = at(x.first, y.second) * (1.0 - tx) + at(x.second, y.second) * tx
            return low * (1.0 - ty) + high * ty
        }
        val x = bracket(xs.size, p.xMeters) { xs[it] }; val y = bracket(ys.size, p.yMeters) { ys[it] }
        fun at(ix: Int, iy: Int) = heights[iy * snapshot.width + ix]
        val tx = if (x.first == x.second) 0.0 else (p.xMeters - xs[x.first]) / (xs[x.second] - xs[x.first])
        val ty = if (y.first == y.second) 0.0 else (p.yMeters - ys[y.first]) / (ys[y.second] - ys[y.first])
        val south = at(x.first, y.first) * (1.0 - tx) + at(x.second, y.first) * tx
        val north = at(x.first, y.second) * (1.0 - tx) + at(x.second, y.second) * tx
        return south * (1.0 - ty) + north * ty
    }

    private fun detail(p: WorldPosition): Double {
        if (config.maximumDetailM == 0.0) return 0.0
        // L1 raster values are cell-centered; the 250 m canonical cell centers remain exact.
        val cell = config.sourceCellSizeM
        // The separable squared-sine mask is zero on every source-cell grid line, not only at anchors.
        val wx = sin(Math.PI * (p.xMeters - cell / 2.0) / cell).pow(2)
        val wz = sin(Math.PI * (p.yMeters - cell / 2.0) / cell).pow(2)
        val latticeX = floor(p.xMeters / config.detailWavelengthM)
        val latticeY = floor(p.yMeters / config.detailWavelengthM)
        val tx = smooth(p.xMeters / config.detailWavelengthM - latticeX)
        val ty = smooth(p.yMeters / config.detailWavelengthM - latticeY)
        val n00 = noise(latticeX, latticeY); val n10 = noise(latticeX + 1, latticeY)
        val n01 = noise(latticeX, latticeY + 1); val n11 = noise(latticeX + 1, latticeY + 1)
        val a = n00 * (1 - tx) + n10 * tx; val b = n01 * (1 - tx) + n11 * tx
        val nearestProtectedDistance = protectedAnchors.minOfOrNull { hypot(p.xMeters - it.xMeters, p.yMeters - it.yMeters) }
        // This is a linear ramp from zero at a protected point to full detail at the radius.
        val anchorWeight = nearestProtectedDistance?.let { (it / config.featureAttenuationRadiusM).coerceIn(0.0, 1.0) } ?: 1.0
        return config.maximumDetailM * wx * wz * anchorWeight * (a * (1 - ty) + b * ty).coerceIn(-1.0, 1.0)
    }

    private fun noise(x: Double, y: Double): Double {
        var z = x.toLong() * -7046029254386353131L xor y.toLong() * -4658895280553007687L xor config.seed
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        z = z xor (z ushr 31)
        return (z ushr 11).toDouble() / (1L shl 53).toDouble() * 2.0 - 1.0
    }
    private fun smooth(t: Double) = t * t * (3.0 - 2.0 * t)
    private fun bracket(size: Int, value: Double, at: (Int) -> Double): Pair<Int, Int> {
        val v = value.coerceIn(at(0), at(size - 1))
        var low = 0
        var high = size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val candidate = at(mid)
            if (candidate < v) low = mid + 1 else if (candidate > v) high = mid - 1 else return mid to mid
        }
        val upper = low.coerceIn(1, size - 1)
        return upper - 1 to upper
    }
    private fun SpatialBounds.containsInclusive(p: WorldPosition) = p.xMeters in minX..maxX && p.yMeters in minY..maxY
    private fun digest(value: String) = java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

}
