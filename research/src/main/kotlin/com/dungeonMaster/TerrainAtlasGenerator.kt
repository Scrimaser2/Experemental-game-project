package com.dungeonMaster

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.utils.GdxNativesLoader
import java.io.File
import java.util.Random

/** Offline Kotlin tool that creates the reusable 32×32 terrain atlas PNG and metadata. */
object TerrainAtlasGenerator {
    private const val TILE = 32
    private const val LOGICAL_TILE = 16
    private const val PIXEL_SCALE = TILE / LOGICAL_TILE
    private const val COLUMNS = 16
    private const val ROWS = 27
    private lateinit var image: Pixmap
    private var clipLeft = 0
    private var clipTop = 0
    private var clipRight = 0
    private var clipBottom = 0

    private data class Rgb(val r: Int, val g: Int, val b: Int, val a: Int = 255) {
        fun packed(): Int = Color.rgba8888(r / 255f, g / 255f, b / 255f, a / 255f)
    }

    private data class RiverEdge(val bit: Int, val x: Int, val y: Int, val inwardX: Int, val inwardY: Int)

    @JvmStatic
    fun main(args: Array<String>) {
        GdxNativesLoader.load()
        image = Pixmap(COLUMNS * TILE, ROWS * TILE, Pixmap.Format.RGBA8888)
        clipRight = COLUMNS * LOGICAL_TILE
        clipBottom = ROWS * LOGICAL_TILE
        image.setColor(0f, 0f, 0f, 0f)
        image.fill()
        val output = FileHandle(File(args.firstOrNull() ?: "assets/sprites"))
        output.mkdirs()
        val atlasFile = output.child("terrain_atlas.png")
        val landWaterMaterials = Pixmap(output.child("terrain_materials_land_water.png"))
        val biomeMaterials = Pixmap(output.child("terrain_materials_biomes.png"))
        val forestCanopies = Pixmap(output.child("forest_canopy_clusters.png"))
        val aiGrass = output.child("../terrain/source/grass_base_ai.png").let { if (it.exists()) Pixmap(it) else null }
        val dryGrass = output.child("../terrain/source/grass_dry_ai.png").let { if (it.exists()) Pixmap(it) else null }
        val dirt = output.child("../terrain/source/dirt_base_ai.png").let { if (it.exists()) Pixmap(it) else null }
        try {
            generate(landWaterMaterials, biomeMaterials, forestCanopies, aiGrass, dryGrass, dirt)
            PixmapIO.writePNG(atlasFile, image)
            output.child("terrain_atlas.json").writeString(metadata(), false, "UTF-8")
            val terrainAtlasOutput = output.child("../terrain/atlas")
            terrainAtlasOutput.mkdirs()
            PixmapIO.writePNG(terrainAtlasOutput.child("terrain_atlas.png"), image)
            writeGrassPreviews(terrainAtlasOutput)
            val diagnosticOutput = output.child("../../research/build/artifacts/diagnostic/terrain-assets")
            diagnosticOutput.mkdirs()
            copyPng(terrainAtlasOutput.child("materials_contact_sheet.png"), diagnosticOutput.child("materials-contact-sheet.png"))
            copyPng(terrainAtlasOutput.child("grass_base_tiling_3x3.png"), diagnosticOutput.child("materials-tiling-preview.png"))
            val transitionSheet = Pixmap(COLUMNS * TILE, 9 * TILE, Pixmap.Format.RGBA8888)
            try {
                transitionSheet.drawPixmap(image, 0, 14 * TILE, COLUMNS * TILE, 9 * TILE, 0, 0, COLUMNS * TILE, 9 * TILE)
                PixmapIO.writePNG(diagnosticOutput.child("biome-transitions.png"), transitionSheet)
            } finally { transitionSheet.dispose() }
            println("Wrote ${atlasFile.file().absolutePath} (${image.width}x${image.height}, ${COLUMNS * ROWS} tiles)")
        } finally {
            landWaterMaterials.dispose()
            biomeMaterials.dispose()
            forestCanopies.dispose()
            aiGrass?.dispose()
            dryGrass?.dispose()
            dirt?.dispose()
            image.dispose()
        }
    }

    private fun copyPng(source: FileHandle, destination: FileHandle) {
        val pixmap = Pixmap(source)
        try { PixmapIO.writePNG(destination, pixmap) } finally { pixmap.dispose() }
    }

    private fun generate(landWaterMaterials: Pixmap, biomeMaterials: Pixmap, forestCanopies: Pixmap,
                         aiGrass: Pixmap?, dryGrass: Pixmap?, dirt: Pixmap?) {
        val biomes = listOf("deep_water", "shallow_water", "coast", "plains", "forest_floor", "desert", "mountain", "snow", "marsh", "taiga")
        biomes.forEachIndexed { row, name -> repeat(COLUMNS) { col -> baseTile(row, col, name) } }
        importPaintedBiome(landWaterMaterials, sourceRow = 0, targetRow = 0)
        importPaintedBiome(landWaterMaterials, sourceRow = 1, targetRow = 1)
        importPaintedBiome(biomeMaterials, sourceRow = 0, targetRow = 2)
        if (aiGrass != null) importAiGrass(aiGrass, targetRow = 3)
        else importPaintedBiome(landWaterMaterials, sourceRow = 2, targetRow = 3)
        dryGrass?.let { importAiGrass(it, targetRow = 25) }
        dirt?.let { importAiGrass(it, targetRow = 26) }
        importPaintedBiome(biomeMaterials, sourceRow = 1, targetRow = 4)
        importPaintedBiome(biomeMaterials, sourceRow = 2, targetRow = 5)
        importPaintedBiome(landWaterMaterials, sourceRow = 3, targetRow = 6)
        importPaintedBiome(biomeMaterials, sourceRow = 3, targetRow = 7)
        // Taiga reuses the forest material; its separate canopy and climate keep it distinct.
        importPaintedBiome(biomeMaterials, sourceRow = 1, targetRow = 9)

        val featureRows = linkedMapOf(
            "river" to 10, "forest_canopy" to 11, "mountain_chain" to 12, "snow_caps" to 13,
            "river_medium" to 23, "river_wide" to 24
        )
        featureRows.forEach { (name, row) ->
            val kind = when (name) {
                "forest_canopy" -> "forest"
                "mountain_chain" -> "mountain"
                "snow_caps" -> "snowcap"
                "river_medium" -> "river_medium"
                "river_wide" -> "river_wide"
                else -> name
            }
            repeat(COLUMNS) { mask -> featureTile(row, mask, kind) }
        }
        importCanopySprites(forestCanopies, targetRow = 11)

        val transitions = linkedMapOf(
            "shore" to (14 to listOf(Rgb(206, 181, 119), Rgb(218, 194, 132), Rgb(184, 162, 109))),
            "plains_desert" to (15 to listOf(Rgb(177, 143, 88), Rgb(196, 155, 91), Rgb(139, 133, 82))),
            "plains_forest" to (16 to listOf(Rgb(58, 103, 62), Rgb(73, 126, 69), Rgb(85, 137, 78))),
            "plains_marsh" to (17 to listOf(Rgb(55, 103, 81), Rgb(72, 119, 87), Rgb(62, 98, 91))),
            "forest_tundra" to (18 to listOf(Rgb(132, 157, 143), Rgb(178, 193, 178), Rgb(104, 137, 124))),
            "mountain_plains" to (19 to listOf(Rgb(100, 105, 91), Rgb(125, 124, 101), Rgb(83, 97, 83))),
            "mountain_snow" to (20 to listOf(Rgb(188, 205, 198), Rgb(222, 231, 219), Rgb(151, 182, 182))),
            "biome_blend" to (21 to listOf(Rgb(103, 121, 87), Rgb(139, 139, 96), Rgb(83, 119, 94))),
            "waterline_foam" to (22 to listOf(Rgb(204, 233, 219), Rgb(102, 177, 180), Rgb(226, 238, 214)))
        )
        transitions.forEach { (name, rowAndPalette) ->
            val (row, palette) = rowAndPalette
            val kind = when (name) { "shore" -> "shore"; "waterline_foam" -> "foam"; else -> "blend" }
            val width = when (kind) { "foam" -> 2; "shore" -> 4; else -> 3 }
            repeat(COLUMNS) { mask -> transitionTile(row, mask, palette, width, kind) }
        }
    }

    /** Deterministically samples 16 source patches, downsamples them with nearest-neighbor,
     * and periodicizes each crop by matching opposing 4px borders. */
    private fun importAiGrass(source: Pixmap, targetRow: Int) {
        require(source.width >= 256 && source.height >= 256) { "AI grass source must be at least 256x256" }
        for (column in 0 until COLUMNS) {
            val cropSize = minOf(source.width, source.height) / 4
            val cellX = column % 4
            val cellY = column / 4
            val sourceX = cellX * cropSize
            val sourceY = cellY * cropSize
            val targetX = column * TILE
            val targetY = targetRow * TILE
            image.drawPixmap(source, sourceX, sourceY, cropSize, cropSize, targetX, targetY, TILE, TILE)
            softenTileEdges(targetX, targetY)
        }
    }

    private fun writeGrassPreviews(output: FileHandle) {
        val variants = Pixmap(COLUMNS * TILE, TILE, Pixmap.Format.RGBA8888)
        val tiling = Pixmap(TILE * 3, TILE * 3, Pixmap.Format.RGBA8888)
        try {
            variants.drawPixmap(image, 0, 3 * TILE, COLUMNS * TILE, TILE, 0, 0, COLUMNS * TILE, TILE)
            for (y in 0 until 3) for (x in 0 until 3) {
                tiling.drawPixmap(image, 0, 3 * TILE, TILE, TILE, x * TILE, y * TILE, TILE, TILE)
            }
            PixmapIO.writePNG(output.child("grass_base_variants.png"), variants)
            PixmapIO.writePNG(output.child("grass_base_tiling_3x3.png"), tiling)
            val contact = Pixmap(COLUMNS * TILE, ROWS * TILE, Pixmap.Format.RGBA8888)
            try {
                for (row in 0 until ROWS) contact.drawPixmap(image, 0, row * TILE, COLUMNS * TILE, TILE,
                    0, row * TILE, COLUMNS * TILE, TILE)
                PixmapIO.writePNG(output.child("materials_contact_sheet.png"), contact)
            } finally { contact.dispose() }
        } finally { variants.dispose(); tiling.dispose() }
    }

    private fun importCanopySprites(source: Pixmap, targetRow: Int) {
        for (column in 0 until COLUMNS) {
            val sourceColumn = column % 4
            val sourceRow = column / 4
            val left = source.width * sourceColumn / 4
            val right = source.width * (sourceColumn + 1) / 4
            val top = source.height * sourceRow / 4
            val bottom = source.height * (sourceRow + 1) / 4
            // Skip the faint edge treatment from the generated sheet's transparent gutters.
            val insetX = (right - left) / 20
            val insetY = (bottom - top) / 20
            image.drawPixmap(source, left + insetX, top + insetY, right - left - insetX * 2,
                bottom - top - insetY * 2, column * TILE, targetRow * TILE, TILE, TILE)
        }
    }

    /** Samples the four hand-painted variants in one atlas row into the 16 runtime tile slots. */
    private fun importPaintedBiome(source: Pixmap, sourceRow: Int, targetRow: Int) {
        val rowTop = source.height * sourceRow / 4
        val rowBottom = source.height * (sourceRow + 1) / 4
        val cellHeight = rowBottom - rowTop
        for (column in 0 until COLUMNS) {
            val sourceColumn = column % 4
            val cellLeft = source.width * sourceColumn / 4
            val cellRight = source.width * (sourceColumn + 1) / 4
            val cellWidth = cellRight - cellLeft
            val cropWidth = (minOf(cellWidth, cellHeight) * 0.42f).toInt()
            val random = randomFor(targetRow, column)
            val marginX = (cellWidth - cropWidth).coerceAtLeast(0)
            val marginY = (cellHeight - cropWidth).coerceAtLeast(0)
            val sourceX = cellLeft + if (marginX == 0) 0 else random.nextInt(marginX + 1)
            val sourceY = rowTop + if (marginY == 0) 0 else random.nextInt(marginY + 1)
            val targetX = column * TILE
            val targetY = targetRow * TILE
            image.drawPixmap(source, sourceX, sourceY, cropWidth, cropWidth, targetX, targetY, TILE, TILE)
            softenTileEdges(targetX, targetY)
        }
    }

    /** Blends a narrow border across opposing edges so varied painted samples tile cleanly. */
    private fun softenTileEdges(x: Int, y: Int) {
        for (offset in 0 until 4) for (position in 0 until TILE) {
            val left = image.getPixel(x + offset, y + position)
            val right = image.getPixel(x + TILE - 1 - offset, y + position)
            val horizontal = averageColor(left, right)
            image.drawPixel(x + offset, y + position, horizontal)
            image.drawPixel(x + TILE - 1 - offset, y + position, horizontal)

            val top = image.getPixel(x + position, y + offset)
            val bottom = image.getPixel(x + position, y + TILE - 1 - offset)
            val vertical = averageColor(top, bottom)
            image.drawPixel(x + position, y + offset, vertical)
            image.drawPixel(x + position, y + TILE - 1 - offset, vertical)
        }
    }

    private fun averageColor(first: Int, second: Int): Int {
        val r = (((first ushr 24) and 255) + ((second ushr 24) and 255)) / 2
        val g = (((first ushr 16) and 255) + ((second ushr 16) and 255)) / 2
        val b = (((first ushr 8) and 255) + ((second ushr 8) and 255)) / 2
        val a = ((first and 255) + (second and 255)) / 2
        return (r shl 24) or (g shl 16) or (b shl 8) or a
    }

    private fun baseTile(row: Int, col: Int, name: String) {
        val palettes = mapOf(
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
        val palette = palettes.getValue(name)
        val random = randomFor(row, col)
        setClip(col, row)
        rect(col * LOGICAL_TILE, row * LOGICAL_TILE, LOGICAL_TILE, LOGICAL_TILE, palette[random.nextInt(palette.size)])
        val ox = col * LOGICAL_TILE
        val oy = row * LOGICAL_TILE
        addTerrainTexture(name, ox, oy, palette, random)
        if (name == "deep_water" || name == "shallow_water") {
            val waves = if (name == "shallow_water") {
                listOf(Rgb(31, 82, 91), Rgb(67, 133, 133), Rgb(102, 164, 157))
            } else listOf(Rgb(18, 44, 66), Rgb(36, 78, 100), Rgb(54, 112, 127))
            repeat(21) {
                val x = 1 + random.nextInt(14)
                val y = 1 + random.nextInt(14)
                val length = listOf(2, 3, 4, 5)[random.nextInt(4)]
                val wave = waves[random.nextInt(waves.size)]
                rect(ox + x, oy + y, minOf(length, 16 - x), 1, wave)
                if (length > 3 && y < 14 && random.nextFloat() < 0.45f) pixel(ox + x + length - 1, oy + y + 1, wave)
            }
            repeat(8) {
                val x = 1 + random.nextInt(14)
                val y = 1 + random.nextInt(14)
                pixel(ox + x, oy + y, if (random.nextFloat() > 0.45f) waves.last() else waves.first())
            }
        } else if (name in setOf("coast", "plains", "forest_floor", "desert", "snow", "marsh", "taiga")) {
            val detailCount = mapOf("plains" to 24, "forest_floor" to 19, "desert" to 17, "coast" to 13,
                "snow" to 12, "marsh" to 22, "taiga" to 17).getValue(name)
            repeat(detailCount) {
                val x = 1 + random.nextInt(14)
                val y = 1 + random.nextInt(14)
                val color = palette[1 + random.nextInt(palette.size - 1)]
                if (name in setOf("plains", "forest_floor", "marsh", "taiga")) {
                    val sizeX = if (random.nextInt(3) == 0) 2 else 1
                    val sizeY = if (random.nextInt(3) == 0) 2 else 1
                    rect(ox + x, oy + y, sizeX, sizeY, color)
                } else pixel(ox + x, oy + y, color)
            }
            when (name) {
                "plains" -> repeat(5) {
                    val x = 2 + random.nextInt(12)
                    val y = 2 + random.nextInt(12)
                    pixel(ox + x, oy + y, Rgb(48, 99, 57))
                    pixel(ox + x + 1, oy + y - 1, Rgb(122, 157, 82))
                }
                "coast" -> repeat(3) {
                    val x = 2 + random.nextInt(12)
                    val y = 2 + random.nextInt(12)
                    pixel(ox + x, oy + y, Rgb(225, 203, 149))
                    pixel(ox + x + 1, oy + y, Rgb(165, 143, 99))
                }
                "desert" -> repeat(2) {
                    val x = 2 + random.nextInt(9)
                    val y = 3 + random.nextInt(10)
                    val crack = Rgb(151, 111, 69)
                    line(ox + x, oy + y, ox + x + 2, oy + y, crack)
                    pixel(ox + x + 2, oy + y + 1, crack)
                }
                "marsh", "taiga" -> repeat(2) {
                    val x = 2 + random.nextInt(11)
                    val y = 2 + random.nextInt(11)
                    pixel(ox + x, oy + y, if (name == "marsh") Rgb(37, 78, 72) else Rgb(48, 89, 64))
                    pixel(ox + x + 1, oy + y, Rgb(102, 147, 101))
                }
            }
        } else if (name == "mountain") {
            // Quiet mountain floor; the map generator places sparse peak overlays.
            repeat(8) {
                val x = ox + 2 + random.nextInt(12)
                val y = oy + 2 + random.nextInt(12)
                val shade = if (random.nextBoolean()) Rgb(78, 84, 77) else Rgb(153, 145, 117)
                pixel(x, y, shade)
                if (random.nextBoolean()) pixel(x + 1, y, shade)
            }
        }
    }

    /** Dense, clustered pixel texture keeps every 16px tile visually rich without soft scaling. */
    private fun addTerrainTexture(name: String, ox: Int, oy: Int, palette: List<Rgb>, random: Random) {
        if (name == "deep_water" || name == "shallow_water") {
            val colors = if (name == "deep_water") listOf(Rgb(14, 39, 62), Rgb(42, 96, 116), Rgb(66, 128, 139))
                else listOf(Rgb(31, 73, 80), Rgb(72, 133, 127), Rgb(116, 173, 157))
            repeat(29) {
                val x = 1 + random.nextInt(13)
                val y = 1 + random.nextInt(14)
                val length = 1 + random.nextInt(4)
                val shade = colors[random.nextInt(colors.size)]
                rect(ox + x, oy + y, minOf(length, 15 - x), 1, shade)
                if (length >= 3 && random.nextBoolean()) pixel(ox + x + 1, oy + y + 1, colors.last())
            }
            return
        }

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
            val w = if (random.nextInt(4) == 0) 3 else if (random.nextBoolean()) 2 else 1
            val h = if (random.nextInt(3) == 0) 2 else 1
            rect(ox + x, oy + y, minOf(w, 16 - x), minOf(h, 16 - y), color)
            if (random.nextInt(4) == 0 && x + w < 16 && y > 1) pixel(ox + x + w, oy + y - 1, shade(color, 16))
        }
        // One-pixel accents survive at high zoom and break up the coarse 2x clusters.
        repeat(if (name == "mountain" || name == "plains" || name == "forest_floor") 44 else 32) {
            val x = 1 + random.nextInt(30)
            val y = 1 + random.nextInt(30)
            val source = palette[random.nextInt(palette.size)]
            val accent = shade(source, if (random.nextBoolean()) 26 else -26)
            microPixel(ox * PIXEL_SCALE + x, oy * PIXEL_SCALE + y, accent)
            if (random.nextInt(5) == 0 && x < 30) microPixel(ox * PIXEL_SCALE + x + 1, oy * PIXEL_SCALE + y, shade(accent, -10))
        }

        when (name) {
            "plains" -> repeat(8) {
                val x = 2 + random.nextInt(12); val y = 2 + random.nextInt(12)
                pixel(ox + x, oy + y, Rgb(42, 91, 52))
                pixel(ox + x + 1, oy + y - 1, Rgb(135, 166, 86))
                if (random.nextInt(5) == 0) pixel(ox + x, oy + y - 1, Rgb(220, 190, 113))
            }
            "desert" -> repeat(5) {
                val x = 1 + random.nextInt(11); val y = 2 + random.nextInt(12)
                val dune = if (random.nextBoolean()) Rgb(222, 180, 109) else Rgb(154, 116, 75)
                line(ox + x, oy + y, ox + x + 3, oy + y - 1, dune)
                pixel(ox + x + 2, oy + y + 1, Rgb(226, 190, 124))
            }
            "snow" -> repeat(7) {
                val x = 2 + random.nextInt(12); val y = 2 + random.nextInt(12)
                line(ox + x, oy + y, ox + x + 2, oy + y + 1, Rgb(139, 169, 170), 2)
                pixel(ox + x + 1, oy + y - 1, Rgb(240, 243, 226))
            }
            "mountain" -> repeat(7) {
                val x = 2 + random.nextInt(10); val y = 3 + random.nextInt(10)
                line(ox + x, oy + y, ox + x + 3, oy + y - 2, Rgb(70, 76, 73), 2)
                pixel(ox + x + 2, oy + y - 3, Rgb(177, 170, 143))
            }
            "marsh" -> repeat(4) {
                val x = 2 + random.nextInt(12); val y = 4 + random.nextInt(9)
                line(ox + x, oy + y, ox + x - 1, oy + y - 4, Rgb(37, 79, 63))
                pixel(ox + x - 2, oy + y - 3, Rgb(118, 151, 83))
            }
        }
    }

    private fun shade(color: Rgb, amount: Int): Rgb = Rgb(
        (color.r + amount).coerceIn(0, 255),
        (color.g + amount).coerceIn(0, 255),
        (color.b + amount).coerceIn(0, 255),
        color.a
    )

    private fun featureTile(row: Int, mask: Int, kind: String) {
        val ox = mask * LOGICAL_TILE
        val oy = row * LOGICAL_TILE
        val random = randomFor(row, mask)
        setClip(mask, row)
        when (kind) {
            "river", "river_medium", "river_wide" -> {
                val channelWidth = when (kind) { "river_medium" -> 5; "river_wide" -> 7; else -> 3 }
                val innerWidth = channelWidth + 2
                val bankWidth = channelWidth + 4
                val edges = listOf(
                    RiverEdge(1, 8, 0, 0, 1), RiverEdge(2, 15, 8, -1, 0),
                    RiverEdge(4, 8, 15, 0, -1), RiverEdge(8, 0, 8, 1, 0)
                ).filter { mask and it.bit != 0 }
                val paths = when {
                    edges.size == 2 && (edges[0].bit xor edges[1].bit) in setOf(5, 10) -> {
                        listOf(listOf(8 to 8, edges[0].x to edges[0].y), listOf(8 to 8, edges[1].x to edges[1].y))
                    }
                    edges.size == 2 -> listOf(curvedRiverPath(edges[0], edges[1]))
                    else -> edges.map { listOf(8 to 8, it.x to it.y) }
                }
                if (paths.isEmpty()) circle(ox + 8, oy + 8, 2, Rgb(43, 125, 146))
                for (path in paths) {
                    strokePath(path, ox, oy, Rgb(111, 97, 72), bankWidth)
                    strokePath(path, ox, oy, Rgb(47, 107, 117), innerWidth)
                    strokePath(path, ox, oy, Rgb(43, 125, 146), channelWidth)
                    path.filterIndexed { index, _ -> index % 3 == 1 }.forEach { (x, y) ->
                        pixel(ox + x, oy + y - 1, Rgb(116, 188, 188))
                    }
                }
                circle(ox + 8, oy + 8, 2, Rgb(43, 125, 146))
            }
            "forest" -> {
                val points = mutableListOf(Triple(4, 6, 0), Triple(12, 11, 1), Triple(9, 4, 2))
                if (mask and 1 != 0) points += Triple(8, 5, 2)
                if (mask and 2 != 0) points += Triple(11, 8, 0)
                if (mask and 4 != 0) points += Triple(8, 11, 1)
                if (mask and 8 != 0) points += Triple(5, 8, 2)
                points.forEach { (x, y, variant) -> pine(ox + x, oy + y, variant) }
            }
            "mountain" -> {
                val centers = mutableListOf(8 to 8)
                if (mask and 1 != 0) centers += 8 to 6
                if (mask and 2 != 0) centers += 10 to 8
                if (mask and 4 != 0) centers += 8 to 10
                if (mask and 8 != 0) centers += 6 to 8
                centers.forEachIndexed { index, (x, y) ->
                    line(ox + x - 5, oy + y + 4, ox + x, oy + y - 5, Rgb(57, 68, 68), 3)
                    line(ox + x, oy + y - 5, ox + x + 5, oy + y + 4, Rgb(144, 141, 118), 3)
                    line(ox + x - 2, oy + y - 1, ox + x, oy + y - 3, Rgb(219, 224, 210), 2)
                    line(ox + x + 1, oy + y, ox + x + 3, oy + y + 2, Rgb(171, 165, 137), 2)
                    if (index % 2 == 1) pixel(ox + x + 2, oy + y + 2, Rgb(172, 167, 140))
                }
            }
            "snowcap" -> {
                val centers = mutableListOf(8 to 7)
                if (mask and 1 != 0) centers += 4 to 12
                if (mask and 2 != 0) centers += 12 to 12
                centers.forEach { (x, y) ->
                    line(ox + x - 3, oy + y, ox + x, oy + y - 3, Rgb(231, 238, 221), 2)
                    line(ox + x, oy + y - 3, ox + x + 3, oy + y, Rgb(194, 215, 211), 2)
                }
            }
        }
    }

    private fun pine(x: Int, y: Int, variant: Int) {
        val dark = Rgb(28, 67, 48)
        val mid = Rgb(37 + variant * 2, 86 + variant * 2, 54)
        val light = Rgb(75, 127 + variant, 69)
        line(x, y - 5, x, y + 5, Rgb(82, 64, 43))
        line(x, y - 5, x - 4, y + 1, dark, 2)
        line(x, y - 5, x + 4, y + 1, dark, 2)
        line(x, y - 3, x - 3, y + 3, mid, 2)
        line(x, y - 3, x + 3, y + 3, mid, 2)
        line(x, y, x - 3, y + 4, light, 2)
        pixel(x - 1, y - 3, Rgb(95, 147, 77))
        pixel(x + 1, y + 1, Rgb(31, 75, 49))
    }

    private fun curvedRiverPath(from: RiverEdge, to: RiverEdge): List<Pair<Int, Int>> {
        val p0x = from.x.toFloat()
        val p0y = from.y.toFloat()
        val p1x = p0x + from.inwardX * 5f
        val p1y = p0y + from.inwardY * 5f
        val p3x = to.x.toFloat()
        val p3y = to.y.toFloat()
        val p2x = p3x + to.inwardX * 5f
        val p2y = p3y + to.inwardY * 5f
        return (0..16).map { step ->
            val t = step / 16f
            val inverse = 1f - t
            val x = inverse * inverse * inverse * p0x + 3f * inverse * inverse * t * p1x +
                3f * inverse * t * t * p2x + t * t * t * p3x
            val y = inverse * inverse * inverse * p0y + 3f * inverse * inverse * t * p1y +
                3f * inverse * t * t * p2y + t * t * t * p3y
            x.toInt() to y.toInt()
        }.distinct()
    }

    private fun strokePath(path: List<Pair<Int, Int>>, offsetX: Int, offsetY: Int, color: Rgb, width: Int) {
        path.zipWithNext().forEach { (from, to) ->
            line(offsetX + from.first, offsetY + from.second, offsetX + to.first, offsetY + to.second, color, width)
        }
    }

    private fun transitionTile(row: Int, mask: Int, colors: List<Rgb>, width: Int, kind: String) {
        val ox = mask * LOGICAL_TILE
        val oy = row * LOGICAL_TILE
        val random = randomFor(row, mask)
        setClip(mask, row)
        for (bit in intArrayOf(1, 2, 4, 8)) {
            if (mask and bit == 0) continue
            for (position in 0 until LOGICAL_TILE) {
                val depth = maxOf(
                    2,
                    width + (if ((position + mask) % 4 == 0) 1 else 0) - (if ((position + row) % 7 == 0) 1 else 0)
                )
                for (d in 0 until depth) {
                    val (baseX, baseY) = edgePoint(bit, position, ox, oy)
                    val (x, y) = offsetFromEdge(bit, d, baseX, baseY)
                    if (kind == "foam") {
                        val color = if (d == 0) colors.first() else colors[1 + (position + d) % (colors.size - 1)]
                        if (d == 0 || random.nextFloat() < 0.72f) pixel(x, y, color)
                    } else if (random.nextFloat() < if (d < width - 1) 0.96f else 0.78f) {
                        pixel(x, y, colors[(position + d / 2 + mask) % colors.size])
                    }
                }
                if (kind == "shore" && position % 3 == 0) {
                    val (baseX, baseY) = edgePoint(bit, position, ox, oy)
                    for (d in width until width + 2) {
                        val (x, y) = offsetFromEdge(bit, d, baseX, baseY)
                        pixel(x, y, Rgb(102, 91, 67))
                    }
                }
            }
        }
    }

    private fun edgePoint(bit: Int, position: Int, ox: Int, oy: Int): Pair<Int, Int> = when (bit) {
        1 -> ox + position to oy
        2 -> ox + 15 to oy + position
        4 -> ox + position to oy + 15
        else -> ox to oy + position
    }

    private fun offsetFromEdge(bit: Int, distance: Int, x: Int, y: Int): Pair<Int, Int> = when (bit) {
        1 -> x to y + distance
        2 -> x - distance to y
        4 -> x to y - distance
        else -> x + distance to y
    }

    private fun randomFor(row: Int, col: Int) = Random(0xE1D0L + row * 257L + col * 31L)

    private fun setClip(col: Int, row: Int) {
        clipLeft = col * LOGICAL_TILE
        clipTop = row * LOGICAL_TILE
        clipRight = clipLeft + LOGICAL_TILE
        clipBottom = clipTop + LOGICAL_TILE
    }

    private fun pixel(x: Int, y: Int, color: Rgb) {
        if (x in clipLeft until clipRight && y in clipTop until clipBottom) {
            image.setColor(color.packed())
            image.fillRectangle(x * PIXEL_SCALE, y * PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE)
        }
    }

    private fun microPixel(x: Int, y: Int, color: Rgb) {
        val left = clipLeft * PIXEL_SCALE; val top = clipTop * PIXEL_SCALE
        val right = clipRight * PIXEL_SCALE; val bottom = clipBottom * PIXEL_SCALE
        if (x in left until right && y in top until bottom) image.drawPixel(x, y, color.packed())
    }

    private fun rect(x: Int, y: Int, width: Int, height: Int, color: Rgb) {
        image.setColor(color.packed())
        for (py in y until y + height) for (px in x until x + width) pixel(px, py, color)
    }

    private fun circle(cx: Int, cy: Int, radius: Int, color: Rgb) {
        for (y in cy - radius..cy + radius) for (x in cx - radius..cx + radius) {
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) pixel(x, y, color)
        }
    }

    private fun line(x0: Int, y0: Int, x1: Int, y1: Int, color: Rgb, width: Int = 1) {
        var x = x0
        var y = y0
        val dx = kotlin.math.abs(x1 - x0)
        val dy = kotlin.math.abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var error = dx - dy
        while (true) {
            val half = width / 2
            rect(x - half, y - half, width, width, color)
            if (x == x1 && y == y1) break
            val twice = error * 2
            if (twice > -dy) { error -= dy; x += sx }
            if (twice < dx) { error += dx; y += sy }
        }
    }

    private fun metadata(): String = """
        {
          "tileSize": 32,
          "columns": 16,
          "rows": 27,
          "size": [512, 864],
          "maskBits": {"north": 1, "east": 2, "south": 4, "west": 8},
          "biomes": {"deep_water":{"row":0,"variants":16},"shallow_water":{"row":1,"variants":16},"coast":{"row":2,"variants":16},"plains":{"row":3,"variants":16},"forest_floor":{"row":4,"variants":16},"desert":{"row":5,"variants":16},"mountain":{"row":6,"variants":16},"snow":{"row":7,"variants":16},"marsh":{"row":8,"variants":16},"taiga":{"row":9,"variants":16}},
          "features": {"river_narrow":{"row":10,"variants":16},"forest_canopy":{"row":11,"variants":16},"mountain_chain":{"row":12,"variants":16},"snow_caps":{"row":13,"variants":16},"river_medium":{"row":23,"variants":16},"river_wide":{"row":24,"variants":16}},
          "transitions": {"shore":{"row":14,"variants":16},"plains_desert":{"row":15,"variants":16},"plains_forest":{"row":16,"variants":16},"plains_marsh":{"row":17,"variants":16},"forest_tundra":{"row":18,"variants":16},"mountain_plains":{"row":19,"variants":16},"mountain_snow":{"row":20,"variants":16},"biome_blend":{"row":21,"variants":16},"waterline_foam":{"row":22,"variants":16}},
          "materials": {"grass_dry":{"row":25,"variants":16},"dirt_base":{"row":26,"variants":16}}
        }
    """.trimIndent() + "\n"
}
