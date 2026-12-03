package com.dungeonMaster.generation

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import org.junit.jupiter.api.Test
import java.awt.Color
import java.awt.BasicStroke
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Dev artifact export for visually inspecting each procedural generation stage. */
class WorldDiagnosticsTest {
    @Test fun `write diagnostic maps for reference seed`() {
        val world = WorldModelGenerator(175).generate(WorldSeed(0x5EED))
        val out = File("build/diagnostics/seed-${world.seed.value}").apply { deleteRecursively(); mkdirs() }
        val h = world.hydrology
        writeScalar(File(out, "01-height.png"), world.size) { i -> world.fields.height[i / world.size][i % world.size] }
        writeScalar(File(out, "02-drainage-surface.png"), world.size) { i -> h.filledHeight[i] }
        writeLabels(File(out, "03-watersheds.png"), h.watershedIds, world.size)
        writeLabels(File(out, "04-depressions.png"), h.depressionIds, world.size)
        writeScalar(File(out, "06-flow-accumulation.png"), world.size) { i ->
            kotlin.math.ln(1f + h.accumulation[i]) / kotlin.math.ln(1f + (h.accumulation.maxOrNull() ?: 1f))
        }
        writeFlowDirection(File(out, "flow-direction.png"), h, world.fields.landMask)
        writeLakeWaterMask(File(out, "water-coverage.png"), world)
        writeWaterMaterials(File(out, "water-materials.png"), world)
        writeCoastlineDebug(File(out, "coastline-debug.png"), world)
        writeScalar(File(out, "05-lake-depth.png"), world.size) { i ->
            val id = h.lakeIds[i]
            if (id < 0) 0f else (h.lakes[id].surfaceElevationMeters / 3500f - world.fields.height[i / world.size][i % world.size]).coerceAtLeast(0f)
        }
        writeBinary(File(out, "07-river-network.png"), h.riverMask, world.size, Color(36, 161, 213))
        writeBiomes(File(out, "08-biomes.png"), world)
        writeTerrain(File(out, "final-terrain.png"), world)
        writeLakeStatistics(File(out, "lake-statistics.csv"), world)
        writeHydrologyReport(File(out, "hydrology-report.csv"), world)
        val areas = h.lakes.map { it.areaCells }.sorted()
        val medianArea = areas.let { if (it.isEmpty()) 0.0 else if (it.size % 2 == 1) it[it.size / 2].toDouble() else (it[it.size / 2 - 1] + it[it.size / 2]) / 2.0 }
        val meanDepths = h.lakes.map { it.volumeM3 / (it.areaCells * h.cellSizeMeters * h.cellSizeMeters) }.sorted()
        val medianDepth = meanDepths.let { if (it.isEmpty()) 0.0 else it[it.size / 2] }
        val regionalCounts = IntArray(16)
        h.lakes.forEach { lake ->
            val cx = lake.cells.map { it % world.size }.average().toInt() * 4 / world.size
            val cy = lake.cells.map { it / world.size }.average().toInt() * 4 / world.size
            regionalCounts[cy.coerceIn(0, 3) * 4 + cx.coerceIn(0, 3)]++
        }
        println("DIAGNOSTICS basins=${h.basins.size}, lakes=${h.lakes.size}, lakeAreaMedian=$medianArea lakeAreaMax=${areas.maxOrNull() ?: 0}, lakeMeanDepthMedianM=$medianDepth lakeCells=${h.lakeIds.count { it >= 0 }}, regionalLakeCounts=${regionalCounts.joinToString("/")}, cascadeFlowLinks=${h.cascadeTransfers.size}, correctionEdges=${h.cascadeAdjustments.size}, riverPaths=${h.riverPaths.size}")
        println("DIAGNOSTIC_MAPS=${out.absolutePath}")
    }

    private fun writeWaterMaterials(file: File, world: GeneratedWorld) {
        val scale = 4
        val size = world.size * scale
        val depths = FloatArray(size * size)
        val lakeMask = LakeSurfaceMask.rasterize(world.fields, world.hydrology, scale, depths)
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (py in 0 until size) for (px in 0 until size) {
            val x = px / scale; val y = py / scale
            val lakeId = lakeMask[py * size + px]
            val color = when {
                lakeId >= 0 -> {
                    val depth = depths[py * size + px]
                    when { depth < 8f -> Color(208, 190, 129); depth < 80f -> Color(48, 163, 188); else -> Color(24, 84, 135) }
                }
                !world.fields.landMask[y][x] -> if (world.biomes[y][x] == Biome.SHALLOW_WATER) Color(48, 163, 188) else Color(24, 84, 135)
                world.biomes[y][x] == Biome.COAST -> Color(208, 190, 129)
                world.hydrology.riverMask[y * world.size + x] -> Color(50, 174, 214)
                else -> Color(50, 56, 58)
            }
            image.setRGB(px, py, color.rgb)
        }
        ImageIO.write(image, "png", file)
    }

    private fun writeCoastlineDebug(file: File, world: GeneratedWorld) {
        val scale = 4
        val size = world.size * scale
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (py in 0 until size) for (px in 0 until size) {
            val x = px / scale; val y = py / scale
            val landness = TileResolver.sampleLandness(world.fields.landness,
                x + (px % scale + 0.5f) / scale, y + (py % scale + 0.5f) / scale)
            val color = when {
                landness < -0.22f -> Color(20, 57, 95)
                landness < -0.07f -> Color(40, 133, 167)
                landness < 0.04f -> Color(207, 188, 134)
                world.hydrology.lakeIds[y * world.size + x] >= 0 -> Color(112, 67, 176)
                else -> Color(60, 142, 77)
            }
            image.setRGB(px, py, color.rgb)
        }
        ImageIO.write(image, "png", file)
    }

    private fun writeLakeStatistics(file: File, world: GeneratedWorld) {
        file.writeText(buildString {
            appendLine("lake_id,basin_id,area_cells,volume_m3,mean_depth_m,surface_m,inflow_m3_y,overflow_m3_y,endorheic")
            world.hydrology.lakes.forEach { lake ->
                val depth = lake.volumeM3 / (lake.areaCells * world.hydrology.cellSizeMeters * world.hydrology.cellSizeMeters)
                appendLine("${lake.id},${lake.basinId},${lake.areaCells},${lake.volumeM3},$depth,${lake.surfaceElevationMeters},${lake.inflowM3PerYear},${lake.overflowM3PerYear},${lake.endorheic}")
            }
        }, Charsets.UTF_8)
    }

    private fun writeFlowDirection(file: File, hydrology: Hydrology, land: Array<BooleanArray>) {
        val size = hydrology.gridSize
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val colors = intArrayOf(Color(225, 73, 73).rgb, Color(236, 158, 55).rgb, Color(224, 215, 72).rgb,
            Color(107, 193, 82).rgb, Color(57, 183, 172).rgb, Color(74, 131, 221).rgb,
            Color(163, 93, 211).rgb, Color(229, 95, 167).rgb)
        for (cell in hydrology.downstream.indices) {
            val next = hydrology.downstream[cell]
            val color = if (next < 0) {
                if (land[cell / size][cell % size]) Color.WHITE.rgb else Color(20, 37, 55).rgb
            } else {
                val dx = next % size - cell % size
                val dy = next / size - cell / size
                when (dx to dy) {
                    0 to -1 -> colors[0]; 1 to -1 -> colors[1]; 1 to 0 -> colors[2]; 1 to 1 -> colors[3]
                    0 to 1 -> colors[4]; -1 to 1 -> colors[5]; -1 to 0 -> colors[6]; else -> colors[7]
                }
            }
            image.setRGB(cell % size, cell / size, color)
        }
        ImageIO.write(image, "png", file)
    }

    private fun writeLakeWaterMask(file: File, world: GeneratedWorld) {
        val scale = 4
        val size = world.size * scale
        val lakeMask = LakeSurfaceMask.rasterize(world.fields, world.hydrology, scale)
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (py in 0 until size) for (px in 0 until size) {
            val i = py * size + px
            val x = px / scale; val y = py / scale
            val color = when {
                !world.fields.landMask[y][x] -> Color(22, 91, 139)
                lakeMask[i] >= 0 -> Color(48, 163, 188)
                else -> Color(20, 24, 30)
            }
            image.setRGB(px, py, color.rgb)
        }
        val g = image.createGraphics()
        g.scale(1.0 / 8.0, 1.0 / 8.0) // 4x map samples at 8 game pixels per subcell.
        h@ for (path in world.hydrology.riverPaths) {
            val points = RiverGeometryResolver.smooth(path, world.hydrology)
            if (points.size < 2) continue@h
            for (position in 0 until points.lastIndex) {
                val a = points[position]; val b = points[position + 1]
                val width = ((a.radius + b.radius)).coerceIn(2f, 16f)
                g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g.color = Color(50, 174, 214)
                g.drawLine(a.x.toInt(), a.y.toInt(), b.x.toInt(), b.y.toInt())
            }
        }
        g.dispose()
        ImageIO.write(image, "png", file)
    }

    private fun writeHydrologyReport(file: File, world: GeneratedWorld) {
        val h = world.hydrology
        val seaOutlets = h.riverPaths.count { path ->
            val end = path.lastOrNull() ?: return@count false
            val next = h.downstream[end]
            h.lakeIds[end] < 0 && (!world.fields.landMask[end / world.size][end % world.size] ||
                (next >= 0 && !world.fields.landMask[next / world.size][next % world.size]))
        }
        val lakeEndings = h.riverPaths.count { path -> path.lastOrNull()?.let { h.lakeIds[it] >= 0 } == true }
        val incomingRiverEdges = IntArray(h.downstream.size)
        h.riverMask.forEachIndexed { cell, onRiver ->
            val next = h.downstream[cell]
            if (onRiver && next >= 0 && h.riverMask[next]) incomingRiverEdges[next]++
        }
        val merges = h.riverPaths.count { path -> path.lastOrNull()?.let { incomingRiverEdges[it] > 1 } == true }
        val boundaryOutlets = h.riverPaths.count { path -> path.lastOrNull()?.let { end ->
            val x = end % world.size; val y = end / world.size
            h.lakeIds[end] < 0 && world.fields.landMask[y][x] && h.downstream[end] < 0 &&
                (x == 0 || y == 0 || x == world.size - 1 || y == world.size - 1)
        } == true }
        val unresolved = h.riverPaths.size - seaOutlets - lakeEndings - merges - boundaryOutlets
        val totalIn = h.lakes.sumOf { it.totalInflowM3PerYear }
        val evaporation = h.lakes.sumOf { it.evaporationLossM3PerYear }
        val infiltration = h.lakes.sumOf { it.infiltrationLossM3PerYear }
        val outflow = h.lakes.sumOf { it.overflowM3PerYear }
        val storageChange = h.lakes.sumOf { it.storageChangeM3PerYear }
        val lakeConservationError = h.lakes.sumOf { kotlin.math.abs(it.conservationErrorM3PerYear) }
        val transferConservationError = h.cascadeTransfers.sumOf { kotlin.math.abs(it.conservationErrorM3PerYear) }
        val landPrecipitation = h.localRunoffM3PerYear.indices.sumOf { index ->
            if (world.fields.landMask[index / world.size][index % world.size])
                world.fields.precipitationMmPerYear[index / world.size][index % world.size] * h.cellSizeMeters * h.cellSizeMeters / 1000.0
            else 0.0
        }
        val landEvaporation = h.landEvaporationM3PerYear.sum()
        val landInfiltration = h.landInfiltrationM3PerYear.sum()
        val landRunoff = h.localRunoffM3PerYear.sum()
        file.writeText(buildString {
            appendLine("metric,value,unit")
            appendLine("cell_size,${h.cellSizeMeters},m per tile")
            appendLine("cell_area,${h.cellSizeMeters * h.cellSizeMeters},m2")
            appendLine("heightmap_range,${h.elevationRangeMeters},m per normalized unit")
            appendLine("tile_scale,${h.cellSizeMeters / 1000.0},km per tile side")
            appendLine("cell_area_km2,${h.cellSizeMeters * h.cellSizeMeters / 1_000_000.0},km2")
            appendLine("lake_count,${h.lakes.size},count")
            appendLine("flowing_lakes,${h.lakes.count { !it.endorheic }},count")
            appendLine("endorheic_lakes,${h.lakes.count { it.endorheic }},count")
            appendLine("lake_overflow_links,${h.cascadeTransfers.size},count")
            appendLine("cascade_correction_edges,${h.cascadeAdjustments.size},count")
            appendLine("cascade_correction_sum_abs,${h.cascadeAdjustments.sumOf { kotlin.math.abs(it.adjustmentM3PerYear) }},m3/year")
            appendLine("river_sea_outlets,$seaOutlets,count")
            appendLine("river_map_boundary_outlets,$boundaryOutlets,count (not necessarily sea)")
            appendLine("river_lake_endings,$lakeEndings,count")
            appendLine("river_confluence_endings,$merges,count")
            appendLine("river_valid_endings,${seaOutlets + lakeEndings + merges + boundaryOutlets},count")
            appendLine("unexplained_river_endings,$unresolved,count")
            appendLine("lake_control_volume_total_inflow,$totalIn,m3/year (internal cascade inflows counted per lake)")
            appendLine("lake_control_volume_evaporation,$evaporation,m3/year")
            appendLine("lake_control_volume_infiltration,$infiltration,m3/year")
            appendLine("lake_control_volume_outflow,$outflow,m3/year")
            appendLine("lake_storage_change_estimate,$storageChange,m3/year")
            appendLine("lake_equilibrium_residual_abs_max,${h.lakes.maxOfOrNull { kotlin.math.abs(it.equilibriumResidualM3PerYear) } ?: 0.0},m3/year")
            appendLine("land_precipitation_input,$landPrecipitation,m3/year")
            appendLine("land_evaporation_loss,$landEvaporation,m3/year")
            appendLine("land_infiltration_loss,$landInfiltration,m3/year")
            appendLine("land_runoff_to_routing,$landRunoff,m3/year")
            appendLine("land_conservation_error_signed,${h.landConservationErrorM3PerYear},m3/year")
            appendLine("lake_conservation_error_abs_sum,$lakeConservationError,m3/year")
            appendLine("lake_transfer_conservation_error_abs_sum,$transferConservationError,m3/year")
            appendLine("cascade_correction_conservation_error_abs_sum,${h.cascadeAdjustments.sumOf { kotlin.math.abs(it.conservationErrorM3PerYear) }},m3/year")
            appendLine("conservation_error_abs_total,${kotlin.math.abs(h.landConservationErrorM3PerYear) + lakeConservationError + transferConservationError},m3/year")
        }, Charsets.UTF_8)
    }

    private fun writeScalar(file: File, size: Int, value: (Int) -> Float) {
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (i in 0 until size * size) {
            val v = value(i).coerceIn(0f, 1f)
            val c = (v * 255).toInt()
            image.setRGB(i % size, i / size, Color(c, c, c).rgb)
        }
        ImageIO.write(image, "png", file)
    }

    private fun writeLabels(file: File, values: IntArray, size: Int) {
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val colors = arrayOf(Color(26, 31, 40), Color(186, 89, 59), Color(70, 126, 167), Color(211, 177, 81), Color(121, 89, 165))
        values.forEachIndexed { i, id -> image.setRGB(i % size, i / size, if (id < 0) Color(20, 24, 30).rgb else colors[id % colors.size].rgb) }
        ImageIO.write(image, "png", file)
    }

    private fun writeBinary(file: File, mask: BooleanArray, size: Int, color: Color) {
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (i in mask.indices) image.setRGB(i % size, i / size, if (mask[i]) color.rgb else Color(20, 24, 30).rgb)
        ImageIO.write(image, "png", file)
    }

    private fun writeBiomes(file: File, world: GeneratedWorld) {
        val colors = arrayOf(Color(18, 48, 75), Color(30, 118, 154), Color(202, 192, 139), Color(119, 159, 83),
            Color(31, 100, 55), Color(205, 164, 95), Color(112, 111, 105), Color(224, 230, 224), Color(65, 128, 101), Color(60, 87, 76))
        val image = BufferedImage(world.size, world.size, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until world.size) for (x in 0 until world.size) image.setRGB(x, y, colors[world.biomes[y][x].atlasRow.coerceIn(0, colors.lastIndex)].rgb)
        ImageIO.write(image, "png", file)
    }

    private fun writeTerrain(file: File, world: GeneratedWorld) {
        val atlasFile = File("../assets/sprites/terrain_atlas.png").takeIf { it.exists() } ?: File("assets/sprites/terrain_atlas.png")
        if (!atlasFile.exists()) return
        val atlas = ImageIO.read(atlasFile)
        val tile = 32
        val lakeScale = 4
        val lakeMask = LakeSurfaceMask.rasterize(world.fields, world.hydrology, lakeScale)
        val image = BufferedImage(world.size * tile, world.size * tile, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        for (y in 0 until world.size) for (x in 0 until world.size) {
            val row = if (world.biomes[y][x] == Biome.LAKE) BiomeResolver.climateBiome(world.fields, x, y).atlasRow else world.biomes[y][x].atlasRow
            val col = ((x * 31 + y * 17 + world.seed.value.toInt()) and 0x7fffffff) % 16
            g.drawImage(atlas, x * tile, y * tile, (x + 1) * tile, (y + 1) * tile,
                col * tile, row * tile, (col + 1) * tile, (row + 1) * tile, null)
        }
        for (py in lakeMask.indices) {
            val lakeId = lakeMask[py]
            if (lakeId < 0) continue
            val sx = py % (world.size * lakeScale)
            val sy = py / (world.size * lakeScale)
            val x = sx / lakeScale; val y = sy / lakeScale
            val depth = (world.hydrology.lakes[lakeId].surfaceElevationMeters - world.fields.height[y][x] * world.hydrology.elevationRangeMeters).coerceAtLeast(0f)
            val row = when { depth < 8f -> 2; depth < 80f -> 1; else -> 0 }
            val subX = sx % lakeScale; val subY = sy % lakeScale
            val sx0 = ((x * 31 + y * 17 + world.seed.value.toInt()) and 0x7fffffff) % 16 * tile + subX * 8
            val sy0 = row * tile + subY * 8
            val dx0 = x * tile + subX * 8; val dy0 = y * tile + subY * 8
            g.drawImage(atlas, dx0, dy0, dx0 + 8, dy0 + 8, sx0, sy0, sx0 + 8, sy0 + 8, null)
        }
        for (path in world.hydrology.riverPaths) {
            val points = RiverGeometryResolver.smooth(path, world.hydrology, tile)
            for (i in 0 until points.lastIndex) {
                val a = points[i]; val b = points[i + 1]
                val width = ((a.radius + b.radius) * 0.5f * 2f).coerceIn(3f, 18f)
                g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g.color = Color(24, 112, 151, 220)
                g.drawLine(a.x.toInt(), a.y.toInt(), b.x.toInt(), b.y.toInt())
                g.stroke = BasicStroke((width * 0.58f).coerceAtLeast(2f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g.color = Color(43, 171, 207, 235)
                g.drawLine(a.x.toInt(), a.y.toInt(), b.x.toInt(), b.y.toInt())
            }
        }
        g.dispose()
        ImageIO.write(image, "png", file)
    }
}
