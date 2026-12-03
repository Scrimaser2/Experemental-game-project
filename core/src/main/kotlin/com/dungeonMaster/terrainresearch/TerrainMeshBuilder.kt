package com.dungeonMaster.terrainresearch

import kotlin.math.sqrt

enum class RenderLod(val nominalSpacingM: Int, val stride: Int) { NEAR(25, 1), MEDIUM(50, 2), FAR(125, 5) }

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
    fun build(snapshot: ExperimentalChunkSnapshot, lod: RenderLod): TerrainMeshData {
        require(snapshot.width >= 2 && snapshot.height >= 2) { "Terrain mesh requires at least a 2x2 source grid" }
        val xs = snapshot.sampleXCoordinatesM
        val ys = snapshot.sampleYCoordinatesM
        val elevations = snapshot.conditionedElevationM()
        require(xs.size == snapshot.width && ys.size == snapshot.height && elevations.size == snapshot.width * snapshot.height)
        require(xs.all { it.isFinite() } && ys.all { it.isFinite() } && elevations.all { it.isFinite() })
        require(xs.asList().zipWithNext().all { it.first < it.second } && ys.asList().zipWithNext().all { it.first < it.second })

        val selectedX = selectIndices(xs, lod.stride)
        val selectedY = selectIndices(ys, lod.stride)
        val positions = ArrayList<Float>()
        val normals: FloatArray
        val colors = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val sourceVertices = HashMap<Long, Int>()
        var minElevation = Double.POSITIVE_INFINITY
        var maxElevation = Double.NEGATIVE_INFINITY
        fun vertex(xIndex: Int, yIndex: Int): Int {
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
        fun triangle(a: Int, b: Int, c: Int) {
            val ax = positions[a * 3]; val az = positions[a * 3 + 2]
            val bx = positions[b * 3]; val bz = positions[b * 3 + 2]
            val cx = positions[c * 3]; val cz = positions[c * 3 + 2]
            val area = (bx - ax) * (cz - az) - (bz - az) * (cx - ax)
            if (area <= 0f) { indices += a; indices += b; indices += c }
            else { indices += a; indices += c; indices += b }
        }
        fun cell(x0: Int, y0: Int, x1: Int, y1: Int) {
            val sw = vertex(x0, y0); val se = vertex(x1, y0); val nw = vertex(x0, y1); val ne = vertex(x1, y1)
            triangle(sw, nw, se); triangle(se, nw, ne)
        }
        fun fan(center: Int, chain: List<Int>) {
            for (i in 0 until chain.lastIndex) triangle(center, chain[i], chain[i + 1])
        }
        if (lod == RenderLod.NEAR) {
            for (row in 0 until snapshot.height - 1) for (column in 0 until snapshot.width - 1) {
                cell(column, row, column + 1, row + 1)
            }
        } else {
            // Coarse interior grid.
            for (row in 1 until selectedY.lastIndex - 1) for (column in 1 until selectedX.lastIndex - 1) {
                cell(selectedX[column], selectedY[row], selectedX[column + 1], selectedY[row + 1])
            }
            // Boundary strips retain every canonical source edge sample. Their polyline is therefore
            // identical at all Render LODs, while the interior uses the coarser selected lattice.
            for (column in 0 until selectedX.lastIndex) {
                if (column != 0 && column != selectedX.lastIndex - 1) {
                    val x0 = selectedX[column]; val x1 = selectedX[column + 1]
                    val innerLeft = vertex(x0, selectedY[1]); val innerRight = vertex(x1, selectedY[1])
                    val bottom = (x0..x1).map { vertex(it, 0) }
                    bottom.zipWithNext().forEach { (a, b) -> triangle(innerLeft, a, b) }
                    triangle(innerLeft, bottom.last(), innerRight)
                    val topY = snapshot.height - 1
                    val innerTopLeft = vertex(x0, selectedY[selectedY.lastIndex - 1])
                    val innerTopRight = vertex(x1, selectedY[selectedY.lastIndex - 1])
                    val top = (x0..x1).map { vertex(it, topY) }
                    top.zipWithNext().forEach { (a, b) -> triangle(innerTopLeft, a, b) }
                    triangle(innerTopLeft, top.last(), innerTopRight)
                }
            }
            for (row in 0 until selectedY.lastIndex) {
                if (row != 0 && row != selectedY.lastIndex - 1) {
                    val y0 = selectedY[row]; val y1 = selectedY[row + 1]
                    val innerBottom = vertex(selectedX[1], y0); val innerTop = vertex(selectedX[1], y1)
                    val west = (y0..y1).map { vertex(0, it) }
                    west.zipWithNext().forEach { (a, b) -> triangle(innerBottom, a, b) }
                    triangle(innerBottom, west.last(), innerTop)
                    val eastX = snapshot.width - 1
                    val innerRightBottom = vertex(selectedX[selectedX.lastIndex - 1], y0)
                    val innerRightTop = vertex(selectedX[selectedX.lastIndex - 1], y1)
                    val east = (y0..y1).map { vertex(eastX, it) }
                    east.zipWithNext().forEach { (a, b) -> triangle(innerRightBottom, a, b) }
                    triangle(innerRightBottom, east.last(), innerRightTop)
                }
            }
            // Four corner fans connect the two full-resolution edge chains to the first coarse interior vertex.
            val xLo = selectedX[0]; val xHi = selectedX[1]; val xFarLo = selectedX[selectedX.lastIndex - 1]; val xFarHi = selectedX.last()
            val yLo = selectedY[0]; val yHi = selectedY[1]; val yFarLo = selectedY[selectedY.lastIndex - 1]; val yFarHi = selectedY.last()
            fan(vertex(xHi, yHi), (xLo..xHi).map { vertex(it, yLo) } + (yLo..yHi).drop(1).map { vertex(xLo, it) }.asReversed())
            fan(vertex(xFarLo, yHi), (xFarLo..xFarHi).map { vertex(it, yLo) } + (yLo..yHi).drop(1).map { vertex(xFarHi, it) })
            fan(vertex(xHi, yFarLo), (xLo..xHi).map { vertex(it, yFarHi) }.asReversed() + (yFarLo until yFarHi).map { vertex(xLo, it) })
            fan(vertex(xFarLo, yFarLo), (xFarLo..xFarHi).map { vertex(it, yFarHi) } + (yFarLo until yFarHi).map { vertex(xFarHi, it) }.asReversed())
        }
        val positionArray = positions.toFloatArray()
        val indexArray = ShortArray(indices.size) { indices[it].toShort() }
        val normalArray = FloatArray(positionArray.size)
        accumulateNormals(positionArray, indexArray, normalArray)
        return TerrainMeshData(snapshot.identity, snapshot.contentRevision.fingerprint, lod, positionArray, normalArray, colors.toFloatArray(),
            indexArray, snapshot.bounds, minElevation, maxElevation, snapshot.gameplaySuitability != SpatialGameplaySuitability.EXPERIMENTAL_BASELINE_ONLY)
    }

    private fun selectIndices(coordinates: DoubleArray, stride: Int): IntArray {
        val selected = (coordinates.indices step stride).toMutableList()
        if (selected.last() != coordinates.lastIndex) selected += coordinates.lastIndex
        return selected.toIntArray()
    }

    private fun accumulateNormals(positions: FloatArray, indices: ShortArray, normals: FloatArray) {
        for (i in indices.indices step 3) {
            val ia = (indices[i].toInt() and 0xffff) * 3
            val ib = (indices[i + 1].toInt() and 0xffff) * 3
            val ic = (indices[i + 2].toInt() and 0xffff) * 3
            val abx = positions[ib] - positions[ia]; val aby = positions[ib + 1] - positions[ia + 1]; val abz = positions[ib + 2] - positions[ia + 2]
            val acx = positions[ic] - positions[ia]; val acy = positions[ic + 1] - positions[ia + 1]; val acz = positions[ic + 2] - positions[ia + 2]
            val nx = aby * acz - abz * acy; val ny = abz * acx - abx * acz; val nz = abx * acy - aby * acx
            for (vertex in intArrayOf(ia, ib, ic)) { normals[vertex] += nx; normals[vertex + 1] += ny; normals[vertex + 2] += nz }
        }
        for (i in normals.indices step 3) {
            val length = sqrt(normals[i] * normals[i] + normals[i + 1] * normals[i + 1] + normals[i + 2] * normals[i + 2])
            if (length > 0f) { normals[i] /= length; normals[i + 1] /= length; normals[i + 2] /= length }
            else normals[i + 1] = 1f
        }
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
