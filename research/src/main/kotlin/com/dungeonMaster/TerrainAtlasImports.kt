package com.dungeonMaster

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO

/** Imports painted material sheets, AI grass sources and canopy sprites into the atlas grid. */
internal object TerrainAtlasImports {
    /** Deterministically samples 16 source patches, downsamples them with nearest-neighbor,
     * and periodicizes each crop by matching opposing 4px borders. */
    fun importAiGrass(canvas: AtlasCanvas, source: Pixmap, targetRow: Int) {
        require(source.width >= 256 && source.height >= 256) { "AI grass source must be at least 256x256" }
        for (column in 0 until COLUMNS) {
            val cropSize = minOf(source.width, source.height) / 4
            val cellX = column % 4
            val cellY = column / 4
            val sourceX = cellX * cropSize
            val sourceY = cellY * cropSize
            val targetX = column * TILE
            val targetY = targetRow * TILE
            canvas.image.drawPixmap(source, sourceX, sourceY, cropSize, cropSize, targetX, targetY, TILE, TILE)
            canvas.softenTileEdges(targetX, targetY)
        }
    }

    /** Samples the four hand-painted variants in one atlas row into the 16 runtime tile slots. */
    fun importPaintedBiome(canvas: AtlasCanvas, source: Pixmap, sourceRow: Int, targetRow: Int) {
        val rowTop = source.height * sourceRow / 4
        val rowBottom = source.height * (sourceRow + 1) / 4
        val cellHeight = rowBottom - rowTop
        for (column in 0 until COLUMNS) {
            val sourceColumn = column % 4
            val cellLeft = source.width * sourceColumn / 4
            val cellRight = source.width * (sourceColumn + 1) / 4
            val cellWidth = cellRight - cellLeft
            val cropWidth = (minOf(cellWidth, cellHeight) * 0.42f).toInt()
            val random = atlasRandomFor(targetRow, column)
            val marginX = (cellWidth - cropWidth).coerceAtLeast(0)
            val marginY = (cellHeight - cropWidth).coerceAtLeast(0)
            val sourceX = cellLeft + if (marginX == 0) 0 else random.nextInt(marginX + 1)
            val sourceY = rowTop + if (marginY == 0) 0 else random.nextInt(marginY + 1)
            val targetX = column * TILE
            val targetY = targetRow * TILE
            canvas.image.drawPixmap(source, sourceX, sourceY, cropWidth, cropWidth, targetX, targetY, TILE, TILE)
            canvas.softenTileEdges(targetX, targetY)
        }
    }

    fun importCanopySprites(canvas: AtlasCanvas, source: Pixmap, targetRow: Int) {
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
            canvas.image.drawPixmap(
                source, left + insetX, top + insetY, right - left - insetX * 2,
                bottom - top - insetY * 2, column * TILE, targetRow * TILE, TILE, TILE
            )
        }
    }

    fun writeGrassPreviews(canvas: AtlasCanvas, output: FileHandle) {
        val variants = Pixmap(COLUMNS * TILE, TILE, Pixmap.Format.RGBA8888)
        val tiling = Pixmap(TILE * 3, TILE * 3, Pixmap.Format.RGBA8888)
        try {
            variants.drawPixmap(canvas.image, 0, 3 * TILE, COLUMNS * TILE, TILE, 0, 0, COLUMNS * TILE, TILE)
            for (y in 0 until 3) for (x in 0 until 3) {
                tiling.drawPixmap(canvas.image, 0, 3 * TILE, TILE, TILE, x * TILE, y * TILE, TILE, TILE)
            }
            PixmapIO.writePNG(output.child("grass_base_variants.png"), variants)
            PixmapIO.writePNG(output.child("grass_base_tiling_3x3.png"), tiling)
            writeContactSheet(canvas, output)
        } finally {
            variants.dispose()
            tiling.dispose()
        }
    }

    private fun writeContactSheet(canvas: AtlasCanvas, output: FileHandle) {
        val contact = Pixmap(COLUMNS * TILE, ROWS * TILE, Pixmap.Format.RGBA8888)
        try {
            for (row in 0 until ROWS) contact.drawPixmap(canvas.image, 0, row * TILE, COLUMNS * TILE, TILE,
                0, row * TILE, COLUMNS * TILE, TILE)
            PixmapIO.writePNG(output.child("materials_contact_sheet.png"), contact)
        } finally {
            contact.dispose()
        }
    }
}
