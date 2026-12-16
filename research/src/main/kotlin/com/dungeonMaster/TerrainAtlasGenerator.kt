package com.dungeonMaster

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.utils.GdxNativesLoader
import java.io.File

/** Offline Kotlin tool that creates the reusable 32×32 terrain atlas PNG and metadata. */
object TerrainAtlasGenerator {
    private val BIOMES = listOf("deep_water", "shallow_water", "coast", "plains", "forest_floor", "desert", "mountain", "snow", "marsh", "taiga")

    private class Materials(
        val landWater: Pixmap,
        val biomes: Pixmap,
        val forestCanopies: Pixmap,
        val aiGrass: Pixmap?,
        val dryGrass: Pixmap?,
        val dirt: Pixmap?
    ) {
        fun dispose() {
            landWater.dispose()
            biomes.dispose()
            forestCanopies.dispose()
            aiGrass?.dispose()
            dryGrass?.dispose()
            dirt?.dispose()
        }
    }

    @JvmStatic
    fun main(args: Array<String>) {
        GdxNativesLoader.load()
        val image = Pixmap(COLUMNS * TILE, ROWS * TILE, Pixmap.Format.RGBA8888)
        val canvas = AtlasCanvas(image)
        image.setColor(0f, 0f, 0f, 0f)
        image.fill()
        val output = FileHandle(File(args.firstOrNull() ?: "assets/sprites"))
        output.mkdirs()
        val atlasFile = output.child("terrain_atlas.png")
        val materials = Materials(
            Pixmap(output.child("terrain_materials_land_water.png")),
            Pixmap(output.child("terrain_materials_biomes.png")),
            Pixmap(output.child("forest_canopy_clusters.png")),
            output.child("../terrain/source/grass_base_ai.png").let { if (it.exists()) Pixmap(it) else null },
            output.child("../terrain/source/grass_dry_ai.png").let { if (it.exists()) Pixmap(it) else null },
            output.child("../terrain/source/dirt_base_ai.png").let { if (it.exists()) Pixmap(it) else null }
        )
        try {
            generate(canvas, materials)
            PixmapIO.writePNG(atlasFile, image)
            output.child("terrain_atlas.json").writeString(metadata(), false, "UTF-8")
            val terrainAtlasOutput = output.child("../terrain/atlas")
            terrainAtlasOutput.mkdirs()
            PixmapIO.writePNG(terrainAtlasOutput.child("terrain_atlas.png"), image)
            TerrainAtlasImports.writeGrassPreviews(canvas, terrainAtlasOutput)
            writeDiagnosticExports(image, output)
            println("Wrote ${atlasFile.file().absolutePath} (${image.width}x${image.height}, ${COLUMNS * ROWS} tiles)")
        } finally {
            materials.dispose()
            image.dispose()
        }
    }

    private fun writeDiagnosticExports(image: Pixmap, output: FileHandle) {
        val diagnosticOutput = output.child("../../research/build/artifacts/diagnostic/terrain-assets")
        diagnosticOutput.mkdirs()
        copyPng(output.child("../terrain/atlas/materials_contact_sheet.png"), diagnosticOutput.child("materials-contact-sheet.png"))
        copyPng(output.child("../terrain/atlas/grass_base_tiling_3x3.png"), diagnosticOutput.child("materials-tiling-preview.png"))
        val transitionSheet = Pixmap(COLUMNS * TILE, 9 * TILE, Pixmap.Format.RGBA8888)
        try {
            transitionSheet.drawPixmap(image, 0, 14 * TILE, COLUMNS * TILE, 9 * TILE, 0, 0, COLUMNS * TILE, 9 * TILE)
            PixmapIO.writePNG(diagnosticOutput.child("biome-transitions.png"), transitionSheet)
        } finally {
            transitionSheet.dispose()
        }
    }

    private fun copyPng(source: FileHandle, destination: FileHandle) {
        val pixmap = Pixmap(source)
        try {
            PixmapIO.writePNG(destination, pixmap)
        } finally {
            pixmap.dispose()
        }
    }

    private fun generate(canvas: AtlasCanvas, materials: Materials) {
        paintBaseBiomes(canvas)
        importBaseMaterials(canvas, materials)
        paintFeatures(canvas, materials.forestCanopies)
        paintTransitions(canvas)
    }

    private fun paintBaseBiomes(canvas: AtlasCanvas) {
        BIOMES.forEachIndexed { row, name -> repeat(COLUMNS) { col -> TerrainAtlasBaseTiles.baseTile(canvas, row, col, name) } }
    }

    private fun importBaseMaterials(canvas: AtlasCanvas, materials: Materials) {
        TerrainAtlasImports.importPaintedBiome(canvas, materials.landWater, sourceRow = 0, targetRow = 0)
        TerrainAtlasImports.importPaintedBiome(canvas, materials.landWater, sourceRow = 1, targetRow = 1)
        TerrainAtlasImports.importPaintedBiome(canvas, materials.biomes, sourceRow = 0, targetRow = 2)
        if (materials.aiGrass != null) TerrainAtlasImports.importAiGrass(canvas, materials.aiGrass, targetRow = 3)
        else TerrainAtlasImports.importPaintedBiome(canvas, materials.landWater, sourceRow = 2, targetRow = 3)
        materials.dryGrass?.let { TerrainAtlasImports.importAiGrass(canvas, it, targetRow = 25) }
        materials.dirt?.let { TerrainAtlasImports.importAiGrass(canvas, it, targetRow = 26) }
        TerrainAtlasImports.importPaintedBiome(canvas, materials.biomes, sourceRow = 1, targetRow = 4)
        TerrainAtlasImports.importPaintedBiome(canvas, materials.biomes, sourceRow = 2, targetRow = 5)
        TerrainAtlasImports.importPaintedBiome(canvas, materials.landWater, sourceRow = 3, targetRow = 6)
        TerrainAtlasImports.importPaintedBiome(canvas, materials.biomes, sourceRow = 3, targetRow = 7)
        // Taiga reuses the forest material; its separate canopy and climate keep it distinct.
        TerrainAtlasImports.importPaintedBiome(canvas, materials.biomes, sourceRow = 1, targetRow = 9)
    }

    private fun paintFeatures(canvas: AtlasCanvas, forestCanopies: Pixmap) {
        val featureRows = linkedMapOf(
            "river" to 10, "forest_canopy" to 11, "mountain_chain" to 12, "snow_caps" to 13,
            "river_medium" to 23, "river_wide" to 24
        )
        featureRows.forEach { (name, row) ->
            val kind = featureKind(name)
            repeat(COLUMNS) { mask -> TerrainAtlasFeatureTiles.featureTile(canvas, row, mask, kind) }
        }
        TerrainAtlasImports.importCanopySprites(canvas, forestCanopies, targetRow = 11)
    }

    private fun featureKind(name: String): String = when (name) {
        "forest_canopy" -> "forest"
        "mountain_chain" -> "mountain"
        "snow_caps" -> "snowcap"
        "river_medium" -> "river_medium"
        "river_wide" -> "river_wide"
        else -> name
    }

    private fun paintTransitions(canvas: AtlasCanvas) {
        TRANSITIONS.forEach { (name, rowAndPalette) ->
            val (row, palette) = rowAndPalette
            val kind = when (name) { "shore" -> "shore"; "waterline_foam" -> "foam"; else -> "blend" }
            val width = when (kind) { "foam" -> 2; "shore" -> 4; else -> 3 }
            repeat(COLUMNS) { mask -> TerrainAtlasTransitionTiles.transitionTile(canvas, row, mask, palette, width, kind) }
        }
    }

    private val TRANSITIONS = linkedMapOf(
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
