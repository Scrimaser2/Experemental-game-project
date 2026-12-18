package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalLakeShorelineGeometry
import com.dungeonMaster.geography.RegionalShorelineSegment
import com.dungeonMaster.geography.RegionalTerrainResult

internal data class StitchedLakeShoreline(
    val segments: List<RegionalShorelineSegment>,
    val wetSubcellCount: Int,
    val connectedComponents: Int,
    val openOutlineVertices: Int,
    val sourceFragments: Int
)

/**
 * Unions the canonical world-coordinate fine wet-cell masks before extracting a regional-join contour.
 *
 * Traversal order (y-major sorted wet cells, linked insertion sets, BFS queue order) determines the
 * emitted segment sequence and component count, so it is preserved exactly.
 */
internal object ReplayShorelineStitcher {
    fun stitchLakeShoreline(
        results: List<RegionalTerrainResult>,
        lakeId: String,
        terrainThreshold: Boolean = false
    ): StitchedLakeShoreline? {
        val fragments = fragmentsFor(results, lakeId, terrainThreshold) ?: return null
        val fineCellSize = fragments.first().first.cellSizeM / 4.0
        val wet = unionWetCells(fragments, terrainThreshold)
        val segments = extractSegments(wet, fineCellSize)
        val components = countComponents(wet)
        return StitchedLakeShoreline(segments, wet.size, components, countOpenVertices(segments), fragments.size)
    }

    private fun fragmentsFor(
        results: List<RegionalTerrainResult>,
        lakeId: String,
        terrainThreshold: Boolean
    ): List<Pair<RegionalTerrainResult, RegionalLakeShorelineGeometry>>? {
        if (terrainThreshold && results.any { result ->
                result.lakeShorelines.containsKey(lakeId) && result.lakeShorelines[lakeId]?.terrainFloodMeasurement == null
            }) return null
        val fragments = results.mapNotNull { result -> result.lakeShorelines[lakeId]?.let { result to it } }
        return fragments.ifEmpty { null }
    }

    private fun unionWetCells(
        fragments: List<Pair<RegionalTerrainResult, RegionalLakeShorelineGeometry>>,
        terrainThreshold: Boolean
    ): LinkedHashSet<Pair<Int, Int>> {
        val fineCellSize = fragments.first().first.cellSizeM / 4.0
        val wet = linkedSetOf<Pair<Int, Int>>()
        fragments.forEach { (result, geometry) ->
            val localFineWidth = result.width * 4
            val originX = kotlin.math.round(result.bounds.minX / fineCellSize).toInt()
            val originY = kotlin.math.round(result.bounds.minY / fineCellSize).toInt()
            val localMask = if (terrainThreshold) geometry.terrainFloodMeasurement!!.floodedCells else geometry.wetL1Cells
            localMask.forEach { cell ->
                wet += (originX + cell % localFineWidth) to (originY + cell / localFineWidth)
            }
        }
        return wet
    }

    private fun extractSegments(
        wet: Set<Pair<Int, Int>>,
        fineCellSize: Double
    ): List<RegionalShorelineSegment> {
        val segments = mutableListOf<RegionalShorelineSegment>()
        wet.sortedWith(compareBy<Pair<Int, Int>>({ it.second }, { it.first })).forEach { (x, y) ->
            val x0 = x * fineCellSize; val x1 = x0 + fineCellSize
            val y0 = y * fineCellSize; val y1 = y0 + fineCellSize
            if ((x to (y - 1)) !in wet) segments += RegionalShorelineSegment(x0, y0, x1, y0)
            if (((x + 1) to y) !in wet) segments += RegionalShorelineSegment(x1, y0, x1, y1)
            if ((x to (y + 1)) !in wet) segments += RegionalShorelineSegment(x1, y1, x0, y1)
            if (((x - 1) to y) !in wet) segments += RegionalShorelineSegment(x0, y1, x0, y0)
        }
        return segments
    }

    private fun countComponents(wet: Set<Pair<Int, Int>>): Int {
        val directions = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
        val remaining = wet.toMutableSet()
        var components = 0
        while (remaining.isNotEmpty()) {
            components++
            val queue = ArrayDeque<Pair<Int, Int>>()
            queue += remaining.first().also(remaining::remove)
            while (queue.isNotEmpty()) {
                val (x, y) = queue.removeFirst()
                directions.map { (dx, dy) -> (x + dx) to (y + dy) }
                    .filter { remaining.remove(it) }.forEach(queue::addLast)
            }
        }
        return components
    }

    private fun countOpenVertices(segments: List<RegionalShorelineSegment>): Int {
        val vertexDegree = linkedMapOf<Pair<Double, Double>, Int>()
        segments.forEach { segment ->
            val a = segment.x1M to segment.y1M; val b = segment.x2M to segment.y2M
            vertexDegree[a] = (vertexDegree[a] ?: 0) + 1
            vertexDegree[b] = (vertexDegree[b] ?: 0) + 1
        }
        return vertexDegree.values.count { it % 2 != 0 }
    }
}
