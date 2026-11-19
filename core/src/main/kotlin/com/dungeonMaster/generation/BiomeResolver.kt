package com.dungeonMaster.generation

internal enum class Biome(val atlasRow: Int, val water: Boolean = false) {
    DEEP_WATER(0, true), SHALLOW_WATER(1, true), LAKE(1, true), COAST(2), PLAINS(3), FOREST(4), DESERT(5),
    MOUNTAIN(6), SNOW(7), MARSH(8), TAIGA(9)
}

/** Turns climate fields into biome IDs and applies a narrow coast shelf. */
internal object BiomeResolver {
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
        val directions = arrayOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
        for (y in 0 until size) for (x in 0 until size) {
            if (!fields.landMask[y][x]) {
                if (directions.any { (dx, dy) -> x + dx in 0 until size && y + dy in 0 until size && fields.landMask[y + dy][x + dx] }) {
                    result[y][x] = Biome.SHALLOW_WATER
                }
            } else if (directions.any { (dx, dy) -> x + dx in 0 until size && y + dy in 0 until size && !fields.landMask[y + dy][x + dx] }) {
                result[y][x] = Biome.COAST
            }
        }
        if (hydrology != null) {
            val distance = IntArray(size * size) { Int.MAX_VALUE }
            val queue = java.util.ArrayDeque<Int>()
            for (index in hydrology.lakeIds.indices) if (hydrology.lakeIds[index] >= 0) {
                distance[index] = 0
                result[index / size][index % size] = Biome.LAKE
                queue.addLast(index)
            }
            hydrology.riverMask.forEachIndexed { index, isRiver -> if (isRiver && distance[index] > 0) {
                distance[index] = 0
                queue.addLast(index)
            } }
            while (queue.isNotEmpty()) {
                val index = queue.removeFirst()
                val d = distance[index]
                if (d >= 2) continue
                val x = index % size; val y = index / size
                for ((dx, dy) in arrayOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)) {
                    val nx = x + dx; val ny = y + dy
                    if (nx !in 0 until size || ny !in 0 until size || !fields.landMask[ny][nx]) continue
                    val next = ny * size + nx
                    if (distance[next] > d + 1) {
                        distance[next] = d + 1
                        queue.addLast(next)
                        if (d == 0 && result[ny][nx] == Biome.PLAINS) result[ny][nx] = Biome.MARSH
                    }
                }
            }
        }
        return result
    }
}
