package com.dungeonMaster

import java.util.Random

/** Paints the ten base biome rows plus their dense texture accents. */
internal object TerrainAtlasBaseTiles {
    private val PALETTES = mapOf(
        "deep_water" to listOf(Rgb(20, 49, 67), Rgb(24, 59, 75), Rgb(34, 76, 89)),
        "shallow_water" to listOf(Rgb(38, 83, 91), Rgb(48, 101, 100), Rgb(65, 119, 107)),
        "coast" to listOf(Rgb(194, 170, 112), Rgb(211, 185, 122), Rgb(177, 153, 101)),
        "plains" to listOf(Rgb(74, 119, 67), Rgb(84, 132, 72), Rgb(96, 142, 77)),
        "forest_floor" to listOf(Rgb(47, 91, 60), Rgb(56, 103, 63), Rgb(65, 111, 67)),
        "desert" to listOf(Rgb(180, 135, 78), Rgb(195, 150, 83), Rgb(210, 164, 96)),
        "mountain" to listOf(Rgb(104, 105, 91), Rgb(120, 119, 99), Rgb(87, 93, 86)),
        "snow" to listOf(Rgb(186, 199, 194), Rgb(211, 219, 210), Rgb(163, 184, 184)),
        "marsh" to listOf(Rgb(57, 101, 78), Rgb(69, 116, 83), Rgb(79, 126, 90)),
        "taiga" to listOf(Rgb(74, 112, 83), Rgb(87, 127, 91), Rgb(103, 138, 98))
    )
    private val LAND_BIOMES = setOf("coast", "plains", "forest_floor", "desert", "snow", "marsh", "taiga")
    private val DETAIL_COUNTS = mapOf(
        "plains" to 24, "forest_floor" to 19, "desert" to 17, "coast" to 13,
        "snow" to 12, "marsh" to 22, "taiga" to 17
    )

    fun baseTile(canvas: AtlasCanvas, row: Int, col: Int, name: String) {
        val palette = PALETTES.getValue(name)
        val random = atlasRandomFor(row, col)
        canvas.setClip(col, row)
        canvas.rect(col * LOGICAL_TILE, row * LOGICAL_TILE, LOGICAL_TILE, LOGICAL_TILE, palette[random.nextInt(palette.size)])
        val ox = col * LOGICAL_TILE
        val oy = row * LOGICAL_TILE
        addTerrainTexture(canvas, name, ox, oy, palette, random)
        when {
            name == "deep_water" || name == "shallow_water" -> paintWaterWaves(canvas, name, ox, oy, random)
            name in LAND_BIOMES -> paintLandDetail(canvas, name, ox, oy, palette, random)
            name == "mountain" -> paintMountainFloor(canvas, ox, oy, random)
        }
    }

    private fun paintWaterWaves(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, random: Random) {
        val waves = if (name == "shallow_water") {
            listOf(Rgb(31, 82, 91), Rgb(67, 133, 133), Rgb(102, 164, 157))
        } else listOf(Rgb(18, 44, 66), Rgb(36, 78, 100), Rgb(54, 112, 127))
        repeat(21) {
            val x = 1 + random.nextInt(14)
            val y = 1 + random.nextInt(14)
            val length = listOf(2, 3, 4, 5)[random.nextInt(4)]
            val wave = waves[random.nextInt(waves.size)]
            canvas.rect(ox + x, oy + y, minOf(length, 16 - x), 1, wave)
            if (length > 3 && y < 14 && random.nextFloat() < 0.45f) canvas.pixel(ox + x + length - 1, oy + y + 1, wave)
        }
        repeat(8) {
            val x = 1 + random.nextInt(14)
            val y = 1 + random.nextInt(14)
            canvas.pixel(ox + x, oy + y, if (random.nextFloat() > 0.45f) waves.last() else waves.first())
        }
    }

    private fun paintLandDetail(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, palette: List<Rgb>, random: Random) {
        val detailCount = DETAIL_COUNTS.getValue(name)
        repeat(detailCount) {
            val x = 1 + random.nextInt(14)
            val y = 1 + random.nextInt(14)
            val color = palette[1 + random.nextInt(palette.size - 1)]
            if (name in setOf("plains", "forest_floor", "marsh", "taiga")) {
                val sizeX = if (random.nextInt(3) == 0) 2 else 1
                val sizeY = if (random.nextInt(3) == 0) 2 else 1
                canvas.rect(ox + x, oy + y, sizeX, sizeY, color)
            } else canvas.pixel(ox + x, oy + y, color)
        }
        paintNamedDetail(canvas, name, ox, oy, random)
    }

    private fun paintNamedDetail(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, random: Random) {
        when (name) {
            "plains" -> repeat(5) {
                val x = 2 + random.nextInt(12)
                val y = 2 + random.nextInt(12)
                canvas.pixel(ox + x, oy + y, Rgb(48, 99, 57))
                canvas.pixel(ox + x + 1, oy + y - 1, Rgb(122, 157, 82))
            }
            "coast" -> repeat(3) {
                val x = 2 + random.nextInt(12)
                val y = 2 + random.nextInt(12)
                canvas.pixel(ox + x, oy + y, Rgb(225, 203, 149))
                canvas.pixel(ox + x + 1, oy + y, Rgb(165, 143, 99))
            }
            "desert" -> repeat(2) {
                val x = 2 + random.nextInt(9)
                val y = 3 + random.nextInt(10)
                val crack = Rgb(151, 111, 69)
                canvas.line(ox + x, oy + y, ox + x + 2, oy + y, crack)
                canvas.pixel(ox + x + 2, oy + y + 1, crack)
            }
            "marsh", "taiga" -> repeat(2) {
                val x = 2 + random.nextInt(11)
                val y = 2 + random.nextInt(11)
                canvas.pixel(ox + x, oy + y, if (name == "marsh") Rgb(37, 78, 72) else Rgb(48, 89, 64))
                canvas.pixel(ox + x + 1, oy + y, Rgb(102, 147, 101))
            }
        }
    }

    private fun paintMountainFloor(canvas: AtlasCanvas, ox: Int, oy: Int, random: Random) {
        // Quiet mountain floor; the map generator places sparse peak overlays.
        repeat(8) {
            val x = ox + 2 + random.nextInt(12)
            val y = oy + 2 + random.nextInt(12)
            val shade = if (random.nextBoolean()) Rgb(78, 84, 77) else Rgb(153, 145, 117)
            canvas.pixel(x, y, shade)
            if (random.nextBoolean()) canvas.pixel(x + 1, y, shade)
        }
    }

    /** Dense, clustered pixel texture keeps every 16px tile visually rich without soft scaling. */
    private fun addTerrainTexture(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, palette: List<Rgb>, random: Random) {
        if (name == "deep_water" || name == "shallow_water") {
            paintWaterTexture(canvas, name, ox, oy, random)
            return
        }
        paintClusters(canvas, name, ox, oy, palette, random)
        // One-pixel accents survive at high zoom and break up the coarse 2x clusters.
        paintAccents(canvas, name, ox, oy, palette, random)
        paintLandAccents(canvas, name, ox, oy, random)
    }

    private fun paintWaterTexture(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, random: Random) {
        val colors = if (name == "deep_water") listOf(Rgb(14, 39, 62), Rgb(42, 96, 116), Rgb(66, 128, 139))
        else listOf(Rgb(31, 73, 80), Rgb(72, 133, 127), Rgb(116, 173, 157))
        repeat(29) {
            val x = 1 + random.nextInt(13)
            val y = 1 + random.nextInt(14)
            val length = 1 + random.nextInt(4)
            val shade = colors[random.nextInt(colors.size)]
            canvas.rect(ox + x, oy + y, minOf(length, 15 - x), 1, shade)
            if (length >= 3 && random.nextBoolean()) canvas.pixel(ox + x + 1, oy + y + 1, colors.last())
        }
    }

    private fun paintClusters(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, palette: List<Rgb>, random: Random) {
        val clusters = when (name) {
            "mountain" -> 58; "plains" -> 52; "forest_floor" -> 48; "desert" -> 45
            "coast" -> 38; "snow" -> 42; "marsh" -> 50; else -> 42
        }
        repeat(clusters) {
            val x = 1 + random.nextInt(14)
            val y = 1 + random.nextInt(14)
            val source = palette[random.nextInt(palette.size)]
            val delta = if (random.nextBoolean()) 18 else -20
            val color = shade(source, delta)
            val w = clusterWidth(random)
            val h = if (random.nextInt(3) == 0) 2 else 1
            canvas.rect(ox + x, oy + y, minOf(w, 16 - x), minOf(h, 16 - y), color)
            if (random.nextInt(4) == 0 && x + w < 16 && y > 1) canvas.pixel(ox + x + w, oy + y - 1, shade(color, 16))
        }
    }

    private fun clusterWidth(random: Random): Int = if (random.nextInt(4) == 0) 3 else if (random.nextBoolean()) 2 else 1

    private fun paintAccents(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, palette: List<Rgb>, random: Random) {
        repeat(if (name == "mountain" || name == "plains" || name == "forest_floor") 44 else 32) {
            val x = 1 + random.nextInt(30)
            val y = 1 + random.nextInt(30)
            val source = palette[random.nextInt(palette.size)]
            val accent = shade(source, if (random.nextBoolean()) 26 else -26)
            canvas.microPixel(ox * PIXEL_SCALE + x, oy * PIXEL_SCALE + y, accent)
            if (random.nextInt(5) == 0 && x < 30) canvas.microPixel(ox * PIXEL_SCALE + x + 1, oy * PIXEL_SCALE + y, shade(accent, -10))
        }
    }

    private fun paintLandAccents(canvas: AtlasCanvas, name: String, ox: Int, oy: Int, random: Random) {
        when (name) {
            "plains" -> repeat(8) {
                val x = 2 + random.nextInt(12); val y = 2 + random.nextInt(12)
                canvas.pixel(ox + x, oy + y, Rgb(42, 91, 52))
                canvas.pixel(ox + x + 1, oy + y - 1, Rgb(135, 166, 86))
                if (random.nextInt(5) == 0) canvas.pixel(ox + x, oy + y - 1, Rgb(220, 190, 113))
            }
            "desert" -> repeat(5) {
                val x = 1 + random.nextInt(11); val y = 2 + random.nextInt(12)
                val dune = if (random.nextBoolean()) Rgb(222, 180, 109) else Rgb(154, 116, 75)
                canvas.line(ox + x, oy + y, ox + x + 3, oy + y - 1, dune)
                canvas.pixel(ox + x + 2, oy + y + 1, Rgb(226, 190, 124))
            }
            "snow" -> repeat(7) {
                val x = 2 + random.nextInt(12); val y = 2 + random.nextInt(12)
                canvas.line(ox + x, oy + y, ox + x + 2, oy + y + 1, Rgb(139, 169, 170), 2)
                canvas.pixel(ox + x + 1, oy + y - 1, Rgb(240, 243, 226))
            }
            "mountain" -> repeat(7) {
                val x = 2 + random.nextInt(10); val y = 3 + random.nextInt(10)
                canvas.line(ox + x, oy + y, ox + x + 3, oy + y - 2, Rgb(70, 76, 73), 2)
                canvas.pixel(ox + x + 2, oy + y - 3, Rgb(177, 170, 143))
            }
            "marsh" -> repeat(4) {
                val x = 2 + random.nextInt(12); val y = 4 + random.nextInt(9)
                canvas.line(ox + x, oy + y, ox + x - 1, oy + y - 4, Rgb(37, 79, 63))
                canvas.pixel(ox + x - 2, oy + y - 3, Rgb(118, 151, 83))
            }
        }
    }

    private fun shade(color: Rgb, amount: Int): Rgb = Rgb(
        (color.r + amount).coerceIn(0, 255),
        (color.g + amount).coerceIn(0, 255),
        (color.b + amount).coerceIn(0, 255),
        color.a
    )
}
