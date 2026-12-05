package com.dungeonMaster.rendering.terrain

import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.rendering.terrain.*

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.*

import kotlin.math.sqrt

enum class RenderLod(val stride: Int) {
    NEAR(1), MEDIUM(2), FAR(5);
    fun nominalSpacingM(surfaceSampleSpacingM: Int) = surfaceSampleSpacingM * stride
}

/** Primitive, graphics-independent indexed surface data in chunk-local X/Z and elevation Y coordinates. */
data class TerrainMeshData(
    val identity: ChunkSpatialIdentity,
    val contentFingerprint: String,
    val lod: RenderLod,
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: FloatArray,
    val indices: ShortArray,
    val bounds: SpatialBounds,
    val minElevationM: Double,
    val maxElevationM: Double,
    val restricted: Boolean
) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = indices.size / 3
    val estimatedBytes: Long get() = positions.size * 4L + normals.size * 4L + colors.size * 4L + indices.size * 2L
}

/** Reconstructs a visual triangulated surface from the existing conditioned raster without changing it. */
object TerrainMeshBuilder {
    fun build(snapshot: ExperimentalChunkSnapshot, lod: RenderLod,
              surface: GameplayTerrainSurface = ReconstructedGameplayTerrainSurface(snapshot)): TerrainMeshData {
        require(snapshot.width >= 2 && snapshot.height >= 2) { "Terrain mesh requires at least a 2x2 source grid" }
        val xs = snapshot.sampleXCoordinatesM
        val ys = snapshot.sampleYCoordinatesM
        val sourceElevations = snapshot.conditionedElevationM()
        val refined = DoubleArray(sourceElevations.size)
        val statuses = ByteArray(sourceElevations.size)
        val experimental = snapshot.gameplaySuitability == SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY
        if (experimental) surface.sampleHeightGrid(xs, ys, refined, statuses)
        val elevations = resolveElevations(sourceElevations, refined, statuses, experimental)
        validateInputs(snapshot, xs, ys, elevations)
        val restricted = snapshot.gameplaySuitability != SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY || statuses.any { it != 0.toByte() }
        val assembly = TerrainMeshAssembly(snapshot, lod, xs, ys, elevations)
        assembly.buildTopology()
        val positions = assembly.positions.toFloatArray()
        val indices = ShortArray(assembly.indices.size) { assembly.indices[it].toShort() }
        val normals = FloatArray(positions.size)
        accumulateNormals(positions, indices, normals)
        return TerrainMeshData(snapshot.identity, surface.contentRevision, lod, positions, normals, assembly.colors.toFloatArray(),
            indices, snapshot.bounds, assembly.minElevation, assembly.maxElevation, restricted)
    }

    private fun resolveElevations(source: DoubleArray, refined: DoubleArray, statuses: ByteArray, experimental: Boolean): DoubleArray =
        if (experimental) DoubleArray(source.size) { i -> if (statuses[i] == 0.toByte()) refined[i] else source[i] } else source

    private fun validateInputs(snapshot: ExperimentalChunkSnapshot, xs: DoubleArray, ys: DoubleArray, elevations: DoubleArray) {
        require(xs.size == snapshot.width && ys.size == snapshot.height && elevations.size == snapshot.width * snapshot.height)
        require(xs.all { it.isFinite() } && ys.all { it.isFinite() } && elevations.all { it.isFinite() })
        require(xs.asList().zipWithNext().all { it.first < it.second } && ys.asList().zipWithNext().all { it.first < it.second })
    }

    private fun accumulateNormals(positions: FloatArray, indices: ShortArray, normals: FloatArray) {
        for (i in indices.indices step 3) {
            val ia = (indices[i].toInt() and 0xffff) * 3
            val ib = (indices[i + 1].toInt() and 0xffff) * 3
            val ic = (indices[i + 2].toInt() and 0xffff) * 3
            val abx = positions[ib] - positions[ia]; val aby = positions[ib + 1] - positions[ia + 1]; val abz = positions[ib + 2] - positions[ia + 2]
            val acx = positions[ic] - positions[ia]; val acy = positions[ic + 1] - positions[ia + 1]; val acz = positions[ic + 2] - positions[ia + 2]
            val nx = aby * acz - abz * acy; val ny = abz * acx - abx * acz; val nz = abx * acy - aby * acx
            normals[ia] += nx; normals[ia + 1] += ny; normals[ia + 2] += nz
            normals[ib] += nx; normals[ib + 1] += ny; normals[ib + 2] += nz
            normals[ic] += nx; normals[ic + 1] += ny; normals[ic + 2] += nz
        }
        for (i in normals.indices step 3) {
            val length = sqrt(normals[i] * normals[i] + normals[i + 1] * normals[i + 1] + normals[i + 2] * normals[i + 2])
            if (length > 0f) { normals[i] /= length; normals[i + 1] /= length; normals[i + 2] /= length }
            else normals[i + 1] = 1f
        }
    }
}


private fun selectTerrainMeshIndices(coordinates: DoubleArray, stride: Int): IntArray {
    val selected = (coordinates.indices step stride).toMutableList()
    if (selected.last() != coordinates.lastIndex) selected += coordinates.lastIndex
    return selected.toIntArray()
}

private class TerrainMeshAssembly(
    private val snapshot: ExperimentalChunkSnapshot,
    private val lod: RenderLod,
    private val xs: DoubleArray,
    private val ys: DoubleArray,
    private val elevations: DoubleArray
) {
    private val selectedX = selectTerrainMeshIndices(xs, lod.stride)
    private val selectedY = selectTerrainMeshIndices(ys, lod.stride)
    val positions = ArrayList<Float>()
    val colors = ArrayList<Float>()
    val indices = ArrayList<Int>()
    private val sourceVertices = HashMap<Long, Int>()
    var minElevation = Double.POSITIVE_INFINITY
        private set
    var maxElevation = Double.NEGATIVE_INFINITY
        private set

    fun buildTopology() {
        if (lod == RenderLod.NEAR || selectedX.size < 3 || selectedY.size < 3) buildNearTopology()
        else buildCoarseTopology()
    }

    private fun buildNearTopology() {
        for (row in 0 until snapshot.height - 1) for (column in 0 until snapshot.width - 1) {
            cell(column, row, column + 1, row + 1)
        }
    }

    private fun buildCoarseTopology() {
        for (row in 1 until selectedY.lastIndex - 1) for (column in 1 until selectedX.lastIndex - 1) {
            cell(selectedX[column], selectedY[row], selectedX[column + 1], selectedY[row + 1])
        }
        buildEdgeStrips()
        buildCornerFans()
    }

    private fun buildEdgeStrips() {
        for (column in 1 until selectedX.lastIndex - 1) {
            val x0 = selectedX[column]; val x1 = selectedX[column + 1]
            val bottom = (x0..x1).map { vertex(it, 0) }
            fan(vertex(x0, selectedY[1]), bottom + vertex(x1, selectedY[1]))
            val topY = snapshot.height - 1
            val top = (x0..x1).map { vertex(it, topY) }
            fan(vertex(x0, selectedY[selectedY.lastIndex - 1]), top + vertex(x1, selectedY[selectedY.lastIndex - 1]))
        }
        for (row in 1 until selectedY.lastIndex - 1) {
            val y0 = selectedY[row]; val y1 = selectedY[row + 1]
            val west = (y0..y1).map { vertex(0, it) }
            fan(vertex(selectedX[1], y0), west + vertex(selectedX[1], y1))
            val eastX = snapshot.width - 1
            val east = (y0..y1).map { vertex(eastX, it) }
            fan(vertex(selectedX[selectedX.lastIndex - 1], y0), east + vertex(selectedX[selectedX.lastIndex - 1], y1))
        }
    }

    private fun buildCornerFans() {
        val west0 = selectedX.first(); val west1 = selectedX[1]
        val east0 = selectedX[selectedX.lastIndex - 1]; val east1 = selectedX.last()
        val south0 = selectedY.first(); val south1 = selectedY[1]
        val north0 = selectedY[selectedY.lastIndex - 1]; val north1 = selectedY.last()
        fan(vertex(west1, south1), (south0..south1).toList().asReversed().map { vertex(west0, it) } +
            (west0 + 1..west1).map { vertex(it, south0) })
        fan(vertex(east0, south1), (east0..east1).map { vertex(it, south0) } +
            (south0 + 1..south1).map { vertex(east1, it) })
        fan(vertex(west1, north0), (north0..north1).map { vertex(west0, it) } +
            (west0 + 1..west1).map { vertex(it, north1) })
        fan(vertex(east0, north0), (east0..east1).map { vertex(it, north1) } +
            (north0 until north1).toList().asReversed().map { vertex(east1, it) })
    }

    private fun vertex(xIndex: Int, yIndex: Int): Int {
        val sourceKey = yIndex.toLong() * snapshot.width + xIndex
        sourceVertices[sourceKey]?.let { return it }
        val source = sourceKey.toInt()
        val index = positions.size / 3
        require(index < 65_535) { "Selected Render LOD exceeds unsigned-short index range" }
        positions += (xs[xIndex] - snapshot.bounds.minX).toFloat()
        positions += elevations[source].toFloat()
        positions += (ys[yIndex] - snapshot.bounds.minY).toFloat()
        val t = ((elevations[source] + 500.0) / 4_000.0).coerceIn(0.0, 1.0).toFloat()
        colors += 0.12f + t * 0.42f; colors += 0.24f + t * 0.55f; colors += 0.10f + t * 0.35f
        minElevation = minOf(minElevation, elevations[source]); maxElevation = maxOf(maxElevation, elevations[source])
        sourceVertices[sourceKey] = index
        return index
    }

    private fun triangle(a: Int, b: Int, c: Int) {
        val ax = positions[a * 3]; val az = positions[a * 3 + 2]
        val bx = positions[b * 3]; val bz = positions[b * 3 + 2]
        val cx = positions[c * 3]; val cz = positions[c * 3 + 2]
        val area = (bx - ax) * (cz - az) - (bz - az) * (cx - ax)
        if (area <= 0f) { indices += a; indices += b; indices += c }
        else { indices += a; indices += c; indices += b }
    }

    private fun cell(x0: Int, y0: Int, x1: Int, y1: Int) {
        val sw = vertex(x0, y0); val se = vertex(x1, y0); val nw = vertex(x0, y1); val ne = vertex(x1, y1)
        triangle(sw, nw, se); triangle(se, nw, ne)
    }

    private fun fan(center: Int, chain: List<Int>) {
        for (i in 0 until chain.lastIndex) triangle(center, chain[i], chain[i + 1])
    }
}

/** Selects distance LOD with a simple 10% hysteresis band. */
class RenderLodSelector(private val mediumDistanceM: Double = 900.0, private val farDistanceM: Double = 2_500.0) {
    init { require(mediumDistanceM > 0 && farDistanceM > mediumDistanceM) }
    fun select(distanceM: Double, previous: RenderLod? = null): RenderLod {
        require(distanceM.isFinite() && distanceM >= 0)
        val medium = mediumDistanceM * if (previous == RenderLod.NEAR) 1.1 else 0.9
        val far = farDistanceM * if (previous == RenderLod.MEDIUM) 1.1 else 0.9
        return when { distanceM < medium -> RenderLod.NEAR; distanceM < far -> RenderLod.MEDIUM; else -> RenderLod.FAR }
    }
}

/** Converts canonical Double world positions into camera-relative renderer floats. */
fun cameraRelativePosition(world: WorldPosition, camera: WorldPosition, elevationM: Double): FloatArray {
    require(elevationM.isFinite())
    return floatArrayOf((world.xMeters - camera.xMeters).toFloat(), elevationM.toFloat(), (world.yMeters - camera.yMeters).toFloat())
}
