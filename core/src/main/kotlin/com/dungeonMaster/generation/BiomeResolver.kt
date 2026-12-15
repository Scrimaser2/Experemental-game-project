package com.dungeonMaster.generation

enum class Biome(val atlasRow: Int, val water: Boolean = false) {
    DEEP_WATER(0, true), SHALLOW_WATER(1, true), LAKE(1, true), COAST(2), PLAINS(3), FOREST(4), DESERT(5),
    MOUNTAIN(6), SNOW(7), MARSH(8), TAIGA(9)
}

/** Turns climate fields into biome IDs and applies a narrow coast shelf. */
object BiomeResolver {
    fun climateBiome(fields: NoiseFields, x: Int, y: Int): Biome = when {
        fields.height[y][x] > 0.78f -> Biome.MOUNTAIN
        fields.temperature[y][x] < 0.16f -> Biome.SNOW
        fields.temperature[y][x] < 0.34f && fields.moisture[y][x] > 0.47f -> Biome.TAIGA
        fields.moisture[y][x] > 0.82f && fields.height[y][x] < 0.53f -> Biome.MARSH
        fields.temperature[y][x] > 0.28f && fields.moisture[y][x] < 0.22f -> Biome.DESERT
        fields.moisture[y][x] > 0.62f -> Biome.FOREST
        else -> Biome.PLAINS
    }

    fun resolve(fields: NoiseFields, hydrology: Hydrology? = null): Array<Array<Biome>> {
        val size = fields.size
        val result = Array(size) { y -> Array(size) { x ->
            when {
                !fields.landMask[y][x] -> Biome.DEEP_WATER
                else -> climateBiome(fields, x, y)
            }
        } }
        applyShoreline(result, fields)
        if (hydrology != null) {
            applyAquaticProximity(result, fields, hydrology)
        }
        return result
    }

    private fun applyShoreline(result: Array<Array<Biome>>, fields: NoiseFields) {
        val size = fields.size
        // Cardinal neighbor order: north, east, south, west.
        val directions = arrayOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
        for (y in 0 until size) for (x in 0 until size) {
            if (!fields.landMask[y][x]) {
                if (hasCardinalNeighbor(fields, directions, x, y, wantLand = true)) {
                    result[y][x] = Biome.SHALLOW_WATER
                }
            } else if (hasCardinalNeighbor(fields, directions, x, y, wantLand = false)) {
                result[y][x] = Biome.COAST
            }
        }
    }

    private fun hasCardinalNeighbor(fields: NoiseFields, directions: Array<Pair<Int, Int>>, x: Int, y: Int, wantLand: Boolean): Boolean {
        val size = fields.size
        return directions.any { (dx, dy) ->
            val nx = x + dx; val ny = y + dy
            nx in 0 until size && ny in 0 until size && fields.landMask[ny][nx] == wantLand
        }
    }

    private fun applyAquaticProximity(result: Array<Array<Biome>>, fields: NoiseFields, hydrology: Hydrology) {
        val distance = IntArray(fields.size * fields.size) { Int.MAX_VALUE }
        val search = AquaticProximitySearch(result, fields, distance, java.util.ArrayDeque())
        search.seedFrom(hydrology)
        search.propagate()
    }

    /**
     * Single-use BFS workspace for the aquatic proximity pass. Owns the
     * distance field and queue for one [applyAquaticProximity] call and
     * publishes nothing beyond the cell mutations it applies to `result`.
     */
    private class AquaticProximitySearch(
        private val result: Array<Array<Biome>>,
        private val fields: NoiseFields,
        private val distance: IntArray,
        private val queue: java.util.ArrayDeque<Int>,
    ) {
        fun seedFrom(hydrology: Hydrology) {
            val size = fields.size
            for (index in hydrology.lakeIds.indices) if (hydrology.lakeIds[index] >= 0) {
                distance[index] = 0
                result[index / size][index % size] = Biome.LAKE
                queue.addLast(index)
            }
            hydrology.riverMask.forEachIndexed { index, isRiver -> if (isRiver && distance[index] > 0) {
                distance[index] = 0
                queue.addLast(index)
            } }
        }

        fun propagate() {
            val size = fields.size
            val directions = arrayOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
            while (queue.isNotEmpty()) {
                val index = queue.removeFirst()
                val d = distance[index]
                if (d >= 2) continue
                val x = index % size; val y = index / size
                for ((dx, dy) in directions) relaxNeighbor(x, y, dx, dy, d)
            }
        }

        private fun relaxNeighbor(x: Int, y: Int, dx: Int, dy: Int, d: Int) {
            val size = fields.size
            val nx = x + dx; val ny = y + dy
            if (nx !in 0 until size || ny !in 0 until size || !fields.landMask[ny][nx]) return
            val next = ny * size + nx
            if (distance[next] > d + 1) {
                distance[next] = d + 1
                queue.addLast(next)
                if (d == 0 && result[ny][nx] == Biome.PLAINS) result[ny][nx] = Biome.MARSH
            }
        }
    }
}
