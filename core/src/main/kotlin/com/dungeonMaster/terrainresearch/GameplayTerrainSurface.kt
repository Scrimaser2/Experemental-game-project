package com.dungeonMaster.terrainresearch

import kotlin.math.*

/** Sampling density for materialized gameplay surfaces; this never changes physical chunk identity. */
data class TerrainResolutionProfile(val id: String, val sampleSpacingM: Int, val maximumSamples: Int = 1_000_000) {
    init { require(id.isNotBlank() && sampleSpacingM > 0 && maximumSamples > 0) }
    fun chunkConfig(chunkSizeM: Int = 250, algorithmVersion: String = "gameplay-surface-v1") =
        ChunkConfig(chunkSizeM, sampleSpacingM, algorithmVersion, maximumSamples)
    companion object {
        val PROFILES = listOf(1, 2, 5, 10, 25).associate { spacing ->
            val intervals = ceil(250.0 / spacing).toInt()
            "${spacing}m" to TerrainResolutionProfile("${spacing}m", spacing, (intervals + 1) * (intervals + 1))
        }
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

/** Absolute camera elevation derived from terrain ground level and an explicitly chosen mode. */
fun cameraWorldElevation(groundElevationM: Double?, altitudeAboveGroundM: Double, absoluteElevationMode: Boolean = false,
                         absoluteElevationM: Double = altitudeAboveGroundM): Double? {
    require(altitudeAboveGroundM.isFinite() && absoluteElevationM.isFinite())
    if (absoluteElevationMode) return absoluteElevationM
    val ground = groundElevationM ?: return null
    require(ground.isFinite())
    return ground + altitudeAboveGroundM
}

/**
 * Continuous bilinear reconstruction over the chunk's canonical samples with bounded, world-anchored
 * detail. Input samples and qualification are preserved; the procedural field is a gameplay-only layer.
 */
class ReconstructedGameplayTerrainSurface(
    private val snapshot: ExperimentalChunkSnapshot,
    private val maximumDetailM: Double = 3.0,
    private val detailWavelengthM: Double = 32.0,
    private val seed: Long = 24301L
) : GameplayTerrainSurface {
    override val identity: ChunkSpatialIdentity get() = snapshot.identity
    override val contentRevision: String = digest("gameplay-surface-v1|${snapshot.identity.stableId}|${surfaceSourceRevision()}|$maximumDetailM|$detailWavelengthM|$seed")
    private val xs = snapshot.sampleXCoordinatesM
    private val ys = snapshot.sampleYCoordinatesM
    private val heights = snapshot.conditionedElevationM()
    private val sourceStatus = if (snapshot.gameplaySuitability == SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY) TerrainQueryStatus.AVAILABLE else TerrainQueryStatus.RESTRICTED
    private val protectedAnchors = buildList {
        snapshot.adaptiveNodes.forEach { add(it.position) }
        snapshot.adaptiveRouteVertices.forEach { add(it.position) }
        snapshot.waterFeatures.forEach { feature -> addAll(feature.geometry); feature.position?.let(::add) }
    }

    init {
        require(maximumDetailM.isFinite() && maximumDetailM >= 0.0 && detailWavelengthM.isFinite() && detailWavelengthM > 0.0)
        require(xs.size == snapshot.width && ys.size == snapshot.height && heights.size == snapshot.width * snapshot.height)
    }

    private fun surfaceSourceRevision(): String = snapshot.sourceAnchorGrid?.let { raster ->
        digest("${raster.fingerprint}|${snapshot.contentRevision.sourceRevisions.sorted().joinToString("|")}")
    } ?: snapshot.contentRevision.fingerprint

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
            val p = WorldPosition(xCoordinatesM[column], yCoordinatesM[row])
            val inBounds = snapshot.bounds.containsInclusive(p)
            val value = if (inBounds && sourceStatus == TerrainQueryStatus.AVAILABLE) interpolate(p) else null
            if (value == null) {
                elevationsOutM[index] = Double.NaN
                statusesOut[index] = if (!inBounds) 2 else 1
            } else {
                elevationsOutM[index] = value + detail(p)
                statusesOut[index] = 0
            }
        }
    }

    override fun sampleNormal(position: WorldPosition): TerrainNormalResult {
        val center = sampleHeight(position)
        if (center.status != TerrainQueryStatus.AVAILABLE) return TerrainNormalResult(center.status, null, null, null, contentRevision, center.reason)
        val step = minOf(detailWavelengthM / 16.0, snapshot.sampleSpacingM.toDouble() / 4.0).coerceAtLeast(.25)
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
            val rasterXs = raster.xCentersM; val rasterYs = raster.yCentersM
            val x = bracket(rasterXs, p.xMeters); val y = bracket(rasterYs, p.yMeters)
            fun sourceIndex(ix: Int, iy: Int) = iy * rasterXs.size + ix
            val corners = intArrayOf(sourceIndex(x.first, y.first), sourceIndex(x.second, y.first), sourceIndex(x.first, y.second), sourceIndex(x.second, y.second))
            if (corners.any { raster.qualificationStatuses[it] != "PASS" }) return null
            fun at(ix: Int, iy: Int) = raster.conditionedAt(sourceIndex(ix, iy))
            val tx = if (x.first == x.second) 0.0 else ((p.xMeters - rasterXs[x.first]) / (rasterXs[x.second] - rasterXs[x.first])).coerceIn(0.0, 1.0)
            val ty = if (y.first == y.second) 0.0 else ((p.yMeters - rasterYs[y.first]) / (rasterYs[y.second] - rasterYs[y.first])).coerceIn(0.0, 1.0)
            val low = at(x.first, y.first) * (1.0 - tx) + at(x.second, y.first) * tx
            val high = at(x.first, y.second) * (1.0 - tx) + at(x.second, y.second) * tx
            return low * (1.0 - ty) + high * ty
        }
        val x = bracket(xs, p.xMeters); val y = bracket(ys, p.yMeters)
        fun at(ix: Int, iy: Int) = heights[iy * snapshot.width + ix]
        val tx = if (x.first == x.second) 0.0 else (p.xMeters - xs[x.first]) / (xs[x.second] - xs[x.first])
        val ty = if (y.first == y.second) 0.0 else (p.yMeters - ys[y.first]) / (ys[y.second] - ys[y.first])
        val south = at(x.first, y.first) * (1.0 - tx) + at(x.second, y.first) * tx
        val north = at(x.first, y.second) * (1.0 - tx) + at(x.second, y.second) * tx
        return south * (1.0 - ty) + north * ty
    }

    private fun detail(p: WorldPosition): Double {
        if (maximumDetailM == 0.0) return 0.0
        // L1 raster values are cell-centered; the 250 m canonical cell centers remain exact.
        val cell = SOURCE_CELL_SIZE_M
        val wx = sin(Math.PI * (p.xMeters - cell / 2.0) / cell).pow(2)
        val wz = sin(Math.PI * (p.yMeters - cell / 2.0) / cell).pow(2)
        val latticeX = floor(p.xMeters / detailWavelengthM)
        val latticeY = floor(p.yMeters / detailWavelengthM)
        val tx = smooth(p.xMeters / detailWavelengthM - latticeX)
        val ty = smooth(p.yMeters / detailWavelengthM - latticeY)
        val n00 = noise(latticeX, latticeY); val n10 = noise(latticeX + 1, latticeY)
        val n01 = noise(latticeX, latticeY + 1); val n11 = noise(latticeX + 1, latticeY + 1)
        val a = n00 * (1 - tx) + n10 * tx; val b = n01 * (1 - tx) + n11 * tx
        val nearestProtectedDistance = protectedAnchors.minOfOrNull { hypot(p.xMeters - it.xMeters, p.yMeters - it.yMeters) }
        val anchorWeight = nearestProtectedDistance?.let { (it / 25.0).coerceIn(0.0, 1.0) } ?: 1.0
        return maximumDetailM * wx * wz * anchorWeight * (a * (1 - ty) + b * ty).coerceIn(-1.0, 1.0)
    }

    private fun noise(x: Double, y: Double): Double {
        var z = x.toLong() * -7046029254386353131L xor y.toLong() * -4658895280553007687L xor seed
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        z = z xor (z ushr 31)
        return (z ushr 11).toDouble() / (1L shl 53).toDouble() * 2.0 - 1.0
    }
    private fun smooth(t: Double) = t * t * (3.0 - 2.0 * t)
    private fun bracket(axis: DoubleArray, value: Double): Pair<Int, Int> {
        val v = value.coerceIn(axis.first(), axis.last())
        val found = axis.binarySearch(v)
        if (found >= 0) return found to found
        val upper = (-found - 1).coerceIn(1, axis.lastIndex)
        return upper - 1 to upper
    }
    private fun SpatialBounds.containsInclusive(p: WorldPosition) = p.xMeters in minX..maxX && p.yMeters in minY..maxY
    private fun digest(value: String) = java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object { private const val SOURCE_CELL_SIZE_M = 250.0 }
}
