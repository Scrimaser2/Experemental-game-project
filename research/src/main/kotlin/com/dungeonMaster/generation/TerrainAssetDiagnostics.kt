package com.dungeonMaster.generation

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.utils.GdxNativesLoader
import java.io.File
import java.nio.file.Files
import kotlin.system.measureNanoTime

/** CPU-rendered same-seed before/after images and representative water crops. */
object TerrainAssetDiagnostics {
    private const val CROP_SIDE = 512
    private const val TILE_PX = 32

    private class DiagnosticRun {
        var beforeRenderMs = 0.0
        var afterRenderMs = 0.0
        var stages = DoubleArray(4)
    }

    private class Checksum(var value: Int = 0)

    @JvmStatic fun main(args: Array<String>) {
        GdxNativesLoader.load()
        val root = File(args.firstOrNull() ?: ".")
        val out = FileHandle(File(root, "research/build/artifacts/diagnostic/terrain-assets")).apply { mkdirs() }
        val pipeline = WorldGenerationPipeline(5600, 32)
        val world = pipeline.generateWorld(WorldSeed(24301L))
        val beforeAtlas = Pixmap(FileHandle(File(root, "assets/terrain/atlas/terrain_atlas_before.png")))
        val afterAtlas = Pixmap(FileHandle(File(root, "assets/sprites/terrain_atlas.png")))
        val run = DiagnosticRun()
        try {
            run.beforeRenderMs = renderFrame(pipeline, beforeAtlas, world, out.child("terrain-before.png"))
            run.afterRenderMs = renderAfterFrame(pipeline, afterAtlas, world, out)
            writeMaterialDiagnostics(world, out)
            run.stages = measureMaterialStages(afterAtlas, world)
        } finally {
            beforeAtlas.dispose()
            afterAtlas.dispose()
        }
        println("CPU_RENDER_SEED=24301 SIZE=5600x5600 BEFORE_MS=${"%.1f".format(run.beforeRenderMs)} AFTER_MS=${"%.1f".format(run.afterRenderMs)} PIXMAP_BYTES=${5600L * 5600L * 4L} PATH=${out.file().absolutePath}")
        println("MATERIAL_STAGES_RESOLVER_MS=${"%.2f".format(run.stages[0])} SAMPLING_1M_MS=${"%.2f".format(run.stages[1])} BLENDING_1M_MS=${"%.2f".format(run.stages[2])} PIXMAP_ALLOC_CLEAR_5600_MS=${"%.2f".format(run.stages[3])}")
    }

    private fun renderFrame(pipeline: WorldGenerationPipeline, atlas: Pixmap, world: GeneratedWorld, target: FileHandle): Double {
        var rendered: Pixmap? = null
        val elapsed = measureNanoTime { rendered = pipeline.renderPixmap(atlas, world) } / 1_000_000.0
        val frame = rendered!!
        try {
            PixmapIO.writePNG(target, frame)
        } finally {
            frame.dispose()
        }
        return elapsed
    }

    private fun renderAfterFrame(pipeline: WorldGenerationPipeline, atlas: Pixmap, world: GeneratedWorld, out: FileHandle): Double {
        var rendered: Pixmap? = null
        val elapsed = measureNanoTime { rendered = pipeline.renderPixmap(atlas, world) } / 1_000_000.0
        val frame = rendered!!
        try {
            PixmapIO.writePNG(out.child("terrain-after.png"), frame)
            Files.copy(
                out.child("terrain-after.png").file().toPath(),
                out.child("terrain-final.png").file().toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
            writeRepresentativeCrops(frame, world, out)
        } finally {
            frame.dispose()
        }
        return elapsed
    }

    private fun writeRepresentativeCrops(frame: Pixmap, world: GeneratedWorld, out: FileHandle) {
        firstBiomeCell(world, Biome.DEEP_WATER)?.let { crop(frame, it % world.size, it / world.size, out.child("ocean-preview.png")) }
        world.hydrology.lakeIds.indexOfFirst { it >= 0 }.takeIf { it >= 0 }
            ?.let { crop(frame, it % world.size, it / world.size, out.child("lake-preview.png")) }
        world.hydrology.riverMask.indexOfFirst { it }.takeIf { it >= 0 }
            ?.let { crop(frame, it % world.size, it / world.size, out.child("river-preview.png")) }
        forestEdgeCell(world)?.let { crop(frame, it % world.size, it / world.size, out.child("forest-transition.png")) }
        dryEdgeCell(world)?.let { crop(frame, it % world.size, it / world.size, out.child("dry-grass-transition.png")) }
    }

    private fun firstBiomeCell(world: GeneratedWorld, biome: Biome): Int? {
        for (y in world.biomes.indices) for (x in world.biomes[y].indices) {
            if (world.biomes[y][x] == biome) return y * world.size + x
        }
        return null
    }

    private fun forestEdgeCell(world: GeneratedWorld): Int? {
        for (y in world.biomes.indices) for (x in world.biomes[y].indices) {
            if (world.biomes[y][x] == Biome.PLAINS && hasForestNeighbor(world, x, y)) return y * world.size + x
        }
        return null
    }

    private fun hasForestNeighbor(world: GeneratedWorld, x: Int, y: Int): Boolean =
        arrayOf(0 to -1, 1 to 0, 0 to 1, -1 to 0).any { (dx, dy) ->
            x + dx in world.biomes.indices && y + dy in world.biomes.indices && world.biomes[y + dy][x + dx] == Biome.FOREST
        }

    private fun dryEdgeCell(world: GeneratedWorld): Int? {
        for (y in world.biomes.indices) for (x in world.biomes[y].indices) {
            if (world.biomes[y][x] == Biome.PLAINS && hasDesertNeighbor(world, x, y)) return y * world.size + x
        }
        return null
    }

    private fun hasDesertNeighbor(world: GeneratedWorld, x: Int, y: Int): Boolean =
        (x > 0 && world.biomes[y][x - 1] == Biome.DESERT) || (x + 1 < world.size && world.biomes[y][x + 1] == Biome.DESERT)

    /** Isolated same-process timings for the four expensive material pipeline operations. */
    private fun measureMaterialStages(atlas: Pixmap, world: GeneratedWorld): DoubleArray {
        val timings = DoubleArray(4)
        val checksum = Checksum()
        timings[0] = measureResolverStage(world)
        timings[1] = measureAtlasSamplingStage(atlas, checksum)
        timings[2] = measureBlendingStage(checksum)
        timings[3] = measurePixmapAllocationStage()
        check(checksum.value != Int.MIN_VALUE)
        return timings
    }

    private fun measureResolverStage(world: GeneratedWorld): Double = measureNanoTime {
        for (y in 0 until world.size) for (x in 0 until world.size) {
            if (world.biomes[y][x] == Biome.PLAINS) TerrainMaterialResolver.resolve(world.fields, world.biomes, x, y, world.seed)
        }
    } / 1_000_000.0

    private fun measureAtlasSamplingStage(atlas: Pixmap, checksum: Checksum): Double {
        val side = 1024
        return measureNanoTime {
        for (y in 0 until side) for (x in 0 until side) {
            val px = x and 31
            val py = y and 31
            val variant = (x + y * 7) and 15
            checksum.value = checksum.value xor atlas.getPixel(variant * 32 + px, 3 * 32 + py)
            checksum.value = checksum.value xor atlas.getPixel(variant * 32 + px, 25 * 32 + py)
            checksum.value = checksum.value xor atlas.getPixel(variant * 32 + px, 26 * 32 + py)
            checksum.value = checksum.value xor atlas.getPixel(variant * 32 + px, 4 * 32 + py)
        }
    } / 1_000_000.0
    }

    private fun measureBlendingStage(checksum: Checksum): Double {
        val side = 1024
        val colorA = 0x55834BFF.toInt()
        val colorB = 0x777D4DFF.toInt()
        val colorC = 0x855B41FF.toInt()
        val colorD = 0x3B5B3CFF.toInt()
        return measureNanoTime {
            var acc = 0
            for (i in 0 until side * side) {
                val t = ((i and 255) / 255f)
                val wa = 0.7f * (1f - t)
                val wb = 0.2f * (1f - t)
                val wc = t * 0.7f
                val wd = 0.1f
                acc = acc xor blend(colorA, colorB, colorC, colorD, wa, wb, wc, wd)
            }
            checksum.value = checksum.value xor acc
        } / 1_000_000.0
    }

    private fun measurePixmapAllocationStage(): Double = measureNanoTime {
        val pixmap = Pixmap(5600, 5600, Pixmap.Format.RGBA8888)
        try {
            pixmap.setColor(0f, 0f, 0f, 1f)
            pixmap.fill()
        } finally {
            pixmap.dispose()
        }
    } / 1_000_000.0

    private fun blend(a: Int, b: Int, c: Int, d: Int, wa: Float, wb: Float, wc: Float, wd: Float): Int {
        val r = ((((a ushr 24) and 255) * wa + ((b ushr 24) and 255) * wb + ((c ushr 24) and 255) * wc + ((d ushr 24) and 255) * wd).toInt()).coerceIn(0, 255)
        val g = ((((a ushr 16) and 255) * wa + ((b ushr 16) and 255) * wb + ((c ushr 16) and 255) * wc + ((d ushr 16) and 255) * wd).toInt()).coerceIn(0, 255)
        val bChannel = ((((a ushr 8) and 255) * wa + ((b ushr 8) and 255) * wb + ((c ushr 8) and 255) * wc + ((d ushr 8) and 255) * wd).toInt()).coerceIn(0, 255)
        return (r shl 24) or (g shl 16) or (bChannel shl 8) or 255
    }

    private fun writeMaterialDiagnostics(world: GeneratedWorld, out: FileHandle) {
        val size = world.size
        val weightsImage = Pixmap(size, size, Pixmap.Format.RGBA8888)
        val macroImage = Pixmap(size, size, Pixmap.Format.RGBA8888)
        val mesoImage = Pixmap(size, size, Pixmap.Format.RGBA8888)
        try {
            for (y in 0 until size) for (x in 0 until size) {
                writeMaterialPixel(world, x, y, weightsImage, macroImage, mesoImage)
            }
            PixmapIO.writePNG(out.child("material-weights.png"), weightsImage)
            PixmapIO.writePNG(out.child("macro-materials.png"), macroImage)
            PixmapIO.writePNG(out.child("meso-materials.png"), mesoImage)
        } finally {
            weightsImage.dispose()
            macroImage.dispose()
            mesoImage.dispose()
        }
    }

    private fun writeMaterialPixel(world: GeneratedWorld, x: Int, y: Int, weightsImage: Pixmap, macroImage: Pixmap, mesoImage: Pixmap) {
        if (world.biomes[y][x] != Biome.PLAINS) {
            val color = nonPlainsColor(world.biomes[y][x])
            weightsImage.drawPixel(x, y, color)
            macroImage.drawPixel(x, y, color)
            mesoImage.drawPixel(x, y, color)
            return
        }
        val weights = TerrainMaterialResolver.resolve(world.fields, world.biomes, x, y, world.seed)
        val color = materialColor(weights.grass, weights.dryGrass, weights.dirt, weights.forestFloor)
        weightsImage.drawPixel(x, y, color)
        mesoImage.drawPixel(x, y, color)
        val climateDry = TerrainMaterialResolver.smoothstep(
            0.18f, 0.78f,
            (1f - world.fields.moisture[y][x]) * 0.76f + world.fields.temperature[y][x] * 0.22f
        )
        macroImage.drawPixel(x, y, materialColor(1f - climateDry * 0.62f, climateDry * 0.48f, climateDry * 0.14f, 0f))
    }

    private fun nonPlainsColor(biome: Biome): Int = when (biome) {
        Biome.FOREST, Biome.TAIGA -> 0x31533EFF.toInt()
        Biome.DESERT -> 0xB99A61FF.toInt()
        else -> 0x525D67FF.toInt()
    }

    private fun materialColor(grass: Float, dry: Float, dirt: Float, forest: Float): Int {
        val r = (89f * grass + 118f * dry + 133f * dirt + 59f * forest).toInt().coerceIn(0, 255)
        val g = (133f * grass + 125f * dry + 91f * dirt + 91f * forest).toInt().coerceIn(0, 255)
        val b = (75f * grass + 77f * dry + 65f * dirt + 60f * forest).toInt().coerceIn(0, 255)
        return (r shl 24) or (g shl 16) or (b shl 8) or 255
    }

    private fun crop(source: Pixmap, tileX: Int, tileY: Int, output: FileHandle) {
        val side = CROP_SIDE
        val x = (tileX * TILE_PX - side / 2).coerceIn(0, source.width - side)
        val y = (tileY * TILE_PX - side / 2).coerceIn(0, source.height - side)
        val preview = Pixmap(side, side, Pixmap.Format.RGBA8888)
        try {
            preview.drawPixmap(source, x, y, side, side, 0, 0, side, side)
            PixmapIO.writePNG(output, preview)
        } finally {
            preview.dispose()
        }
    }
}
