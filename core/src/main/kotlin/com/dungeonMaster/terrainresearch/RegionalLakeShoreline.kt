package com.dungeonMaster.terrainresearch

/** One canonical world-coordinate shoreline segment on the L1 raster cell boundary. */
data class RegionalShorelineSegment(val x1M: Double, val y1M: Double, val x2M: Double, val y2M: Double)

data class RegionalLakeShorelineGeometry(
    val lakeId: String,
    val waterSurfaceElevationM: Double,
    val wetL1Cells: Set<Int>,
    val shorelineSegments: List<RegionalShorelineSegment>,
    val floodedAreaM2: Double,
    val shorelineLengthM: Double,
    val connectedComponents: Int,
    val regionBoundaryIntersections: Int,
    val candidateSubcellCount: Int = 0,
    val minimumCandidateTerrainM: Double? = null,
    val maximumCandidateTerrainM: Double? = null
)

/** Extracts a deterministic cell-edge contour from a canonical L1 wet-cell mask. */
object RegionalLakeShorelineRasterizer {
    fun rasterize(
        lakeId: String,
        surfaceElevationM: Double,
        wetCells: Set<Int>,
        bounds: OwnedRegionBounds,
        width: Int,
        height: Int,
        cellSizeM: Double
    ): RegionalLakeShorelineGeometry {
        require(lakeId.isNotBlank() && surfaceElevationM.isFinite())
        require(width > 0 && height > 0 && cellSizeM > 0)
        require(cellSizeM.isFinite() && cellSizeM > 0.0)
        require(kotlin.math.abs(bounds.maxX - bounds.minX - width * cellSizeM) <= 1e-6)
        require(kotlin.math.abs(bounds.maxY - bounds.minY - height * cellSizeM) <= 1e-6)
        require(wetCells.all { it in 0 until width * height })
        val segments = mutableListOf<RegionalShorelineSegment>()
        var perimeterEdges = 0
        var boundaryIntersections = 0
        fun wet(x: Int, y: Int) = x in 0 until width && y in 0 until height && y * width + x in wetCells
        wetCells.sorted().forEach { cell ->
            val x = cell % width; val y = cell / width
            val x0 = bounds.minX + x * cellSizeM
            val x1 = x0 + cellSizeM
            val y0 = bounds.minY + y * cellSizeM
            val y1 = y0 + cellSizeM
            if (!wet(x, y - 1)) { segments += RegionalShorelineSegment(x0, y0, x1, y0); perimeterEdges++ }
            if (!wet(x + 1, y)) { segments += RegionalShorelineSegment(x1, y0, x1, y1); perimeterEdges++ }
            if (!wet(x, y + 1)) { segments += RegionalShorelineSegment(x1, y1, x0, y1); perimeterEdges++ }
            if (!wet(x - 1, y)) { segments += RegionalShorelineSegment(x0, y1, x0, y0); perimeterEdges++ }
            if ((x == 0 && wetCells.contains(cell)) || (x == width - 1 && wetCells.contains(cell)) ||
                (y == 0 && wetCells.contains(cell)) || (y == height - 1 && wetCells.contains(cell))) boundaryIntersections++
        }
        val remaining = wetCells.toMutableSet()
        var components = 0
        while (remaining.isNotEmpty()) {
            components++
            val queue = ArrayDeque<Int>()
            queue += remaining.first().also(remaining::remove)
            while (queue.isNotEmpty()) {
                val c = queue.removeFirst(); val x = c % width; val y = c / width
                listOfNotNull((x - 1).takeIf { it >= 0 }?.let { y * width + it },
                    (x + 1).takeIf { it < width }?.let { y * width + it },
                    (y - 1).takeIf { it >= 0 }?.let { it * width + x },
                    (y + 1).takeIf { it < height }?.let { it * width + x })
                    .filter { remaining.remove(it) }.forEach(queue::addLast)
            }
        }
        return RegionalLakeShorelineGeometry(lakeId, surfaceElevationM, wetCells.toSortedSet(), segments,
            wetCells.size * cellSizeM * cellSizeM, perimeterEdges * cellSizeM,
            components, boundaryIntersections)
    }
}
