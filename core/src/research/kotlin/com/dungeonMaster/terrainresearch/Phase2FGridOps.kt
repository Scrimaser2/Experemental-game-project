package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.roundToInt

internal object Phase2FGridOps {
    fun sampleIndex(meters: Double, n: Int): Int =
        (meters / PHASE2F_EXTENT * (n - 1)).roundToInt().coerceIn(0, n - 1)

    fun generateLayer(seed: Long, n: Int, detail: TerrainDetailMode): Phase2FLayer {
        val cell = PHASE2F_EXTENT / n
        val fields = NoiseFields.generate(n, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, detailMode = detail)
        val hydro = HydrologyResolver.resolve(
            fields,
            HydrologyConfig(
                cellSizeMeters = cell.toFloat(),
                elevationRangeMeters = 3500f,
                minimumLakeAreaCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2000.0, cell)
            )
        )
        val biomes = BiomeResolver.resolve(fields, hydro)
        return Phase2FLayer(GeneratedWorld(WorldSeed(seed), fields, hydro, biomes), biomes)
    }

    fun boolToSet(mask: BooleanArray, n: Int): Set<Int> {
        val result = HashSet<Int>()
        for (i in mask.indices) if (mask[i]) {
            val x = i % n
            val y = i / n
            val cx = sampleIndex((x.toDouble() / (n - 1)) * PHASE2F_EXTENT, PHASE2F_COMMON)
            val cy = sampleIndex((y.toDouble() / (n - 1)) * PHASE2F_EXTENT, PHASE2F_COMMON)
            result += cy * PHASE2F_COMMON + cx
        }
        return result
    }

    fun rasterize(cells: Set<Int>): Array<BooleanArray> =
        Array(PHASE2F_COMMON) { y -> BooleanArray(PHASE2F_COMMON) { x -> y * PHASE2F_COMMON + x in cells } }

    fun count(mask: Array<BooleanArray>): Int = mask.sumOf { row -> row.count { it } }

    fun mergeMasks(a: Array<BooleanArray>, b: Array<BooleanArray>): Array<BooleanArray> =
        Array(PHASE2F_COMMON) { y -> BooleanArray(PHASE2F_COMMON) { x -> a[y][x] || b[y][x] } }

    fun labelObjects(labels: IntArray, n: Int): Phase2FLabeledObjects {
        val target = Phase2FSpatial.Grid(PHASE2F_COMMON, PHASE2F_COMMON, PHASE2F_EXTENT, PHASE2F_EXTENT)
        val raster = Array(n) { y -> Array(n) { x -> labels[y * n + x] } }
        val projected = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(Phase2FSpatial.Grid(n, n, PHASE2F_EXTENT, PHASE2F_EXTENT), raster), target)
        val objects = HashMap<Int, MutableSet<Int>>()
        for (y in 0 until PHASE2F_COMMON) for (x in 0 until PHASE2F_COMMON) {
            val id = projected[y][x]
            if (id >= 0) objects.getOrPut(id) { HashSet() } += y * PHASE2F_COMMON + x
        }
        val ids = objects.keys.sorted()
        return Phase2FLabeledObjects(ids, ids.map { objects.getValue(it).toSet() })
    }

    fun List<Set<Int>>.flattenToSet(): Set<Int> = buildSet { this@flattenToSet.forEach { addAll(it) } }

    fun coverageIou(a: Set<Int>, b: Set<Int>): Double {
        val intersection = a.intersect(b).size
        val union = a.size + b.size - intersection
        return if (union == 0) 1.0 else intersection.toDouble() / union
    }

    fun lakeAreaClass(commonCells: Int): String {
        val km2 = commonCells.toDouble()
        return when {
            km2 < 12.0 -> "below_12km2"
            km2 <= 24.0 -> "near_minimum_12_to_24km2"
            km2 >= 1000.0 -> "large_ge_1000km2"
            else -> "intermediate"
        }
    }

    fun catchmentAreaClass(commonCells: Int): String {
        val km2 = commonCells.toDouble()
        return when {
            km2 < 1_000.0 -> "local_lt_1000km2"
            km2 < 10_000.0 -> "regional_1000_to_10000km2"
            else -> "continental_ge_10000km2"
        }
    }

    fun centroid(cells: Set<Int>): Phase2FSpatial.Point = Phase2FSpatial.Point(
        cells.sumOf { (it % PHASE2F_COMMON + 0.5) * PHASE2F_EXTENT / PHASE2F_COMMON } / cells.size,
        cells.sumOf { (it / PHASE2F_COMMON + 0.5) * PHASE2F_EXTENT / PHASE2F_COMMON } / cells.size
    )

    fun cellPoint(index: Int, n: Int): Phase2FSpatial.Point = Phase2FSpatial.Point(
        (index % n).toDouble() / (n - 1) * PHASE2F_EXTENT,
        (index / n).toDouble() / (n - 1) * PHASE2F_EXTENT
    )
}
