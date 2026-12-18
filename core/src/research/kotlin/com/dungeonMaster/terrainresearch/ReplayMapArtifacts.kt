package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.PhysicalBoundaryTransfer
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalSpatialFlowContract
import com.dungeonMaster.geography.RegionalTerrainResult
import java.awt.BasicStroke
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Diagnostic stitched map and L1 layer raster/CSV publication for one transfer. */
internal object ReplayMapArtifacts {
    fun writeStitchedMap(
        file: File,
        transfer: PhysicalBoundaryTransfer,
        contracts: Map<RegionId, RegionalSpatialFlowContract>,
        results: Map<RegionId, RegionalTerrainResult>,
        cellSizeM: Int
    ) {
        val mapRegions = (contracts.keys + results.keys).toSet()
        val minX = mapRegions.minOf { it.x }; val minY = mapRegions.minOf { it.y }
        val maxX = mapRegions.maxOf { it.x }; val maxY = mapRegions.maxOf { it.y }
        val width = contracts.keys.maxOf { region -> results[region]?.width ?: 64 }
        val height = contracts.keys.maxOf { region -> results[region]?.height ?: 64 }
        val image = BufferedImage((maxX - minX + 1) * width, (maxY - minY + 1) * height, BufferedImage.TYPE_INT_ARGB)
        val canvas = StitchedMapCanvas(image, width, height, mapRegions.associateWith { region ->
            ((region.x - minX) * width) to ((maxY - region.y) * height)
        })
        val g = canvas.graphics
        g.color = Color(248, 248, 244); g.fillRect(0, 0, image.width, image.height)
        g.stroke = BasicStroke(1f)
        canvas.drawMandatoryConnections(results)
        canvas.drawPortCrossings(contracts, results, cellSizeM)
        g.dispose()
        ImageIO.write(image, "png", file)
        L1LayerCanvas(results, minX, minY, maxX, maxY, width, height).render(file)
    }

    private class StitchedMapCanvas(
        image: BufferedImage,
        private val width: Int,
        private val height: Int,
        private val originByRegion: Map<RegionId, Pair<Int, Int>>
    ) {
        val graphics = image.createGraphics()

        fun drawMandatoryConnections(results: Map<RegionId, RegionalTerrainResult>) {
            results.forEach { (region, result) ->
                val (ox, oy) = originByRegion.getValue(region)
                graphics.color = Color(220, 224, 218); graphics.drawRect(ox, oy, width - 1, height - 1)
                if (result.drainage.downstream.size != result.width * result.height) return@forEach
                graphics.color = Color(48, 106, 180)
                for ((from, to) in result.mandatoryDownstream) {
                    if (to < 0 || to !in result.drainage.downstream.indices) continue
                    val x1 = ox + from % result.width; val y1 = oy + (height - 1 - from / result.width)
                    val x2 = ox + to % result.width; val y2 = oy + (height - 1 - to / result.width)
                    graphics.drawLine(x1, y1, x2, y2)
                }
            }
        }

        // Draw each physical crossing across both adjacent regional port cells.
        fun drawPortCrossings(
            contracts: Map<RegionId, RegionalSpatialFlowContract>,
            results: Map<RegionId, RegionalTerrainResult>,
            cellSizeM: Int
        ) {
            contracts.values.flatMap { it.ports }.distinctBy { it.crossingId }
                .sortedBy { it.crossingSequenceIndex }.forEach { port ->
                    val sourceResult = results[port.sourceRegion] ?: return@forEach
                    val destinationResult = results[port.destinationRegion] ?: return@forEach
                    val (sx, sy) = originByRegion.getValue(port.sourceRegion)
                    val (dx, dy) = originByRegion.getValue(port.destinationRegion)
                    fun xy(regionResult: RegionalTerrainResult, origin: Pair<Int, Int>): Pair<Int, Int> {
                        val cx = port.xM.coerceIn(
                            regionResult.bounds.minX + cellSizeM / 2.0,
                            regionResult.bounds.maxX - cellSizeM / 2.0
                        )
                        val cy = port.yM.coerceIn(
                            regionResult.bounds.minY + cellSizeM / 2.0,
                            regionResult.bounds.maxY - cellSizeM / 2.0
                        )
                        val x = kotlin.math.round((cx - regionResult.bounds.minX) / cellSizeM - 0.5).toInt()
                            .coerceIn(0, regionResult.width - 1)
                        val y = kotlin.math.round((cy - regionResult.bounds.minY) / cellSizeM - 0.5).toInt()
                            .coerceIn(0, regionResult.height - 1)
                        return (origin.first + x) to (origin.second + height - 1 - y)
                    }
                    val s = xy(sourceResult, sx to sy)
                    val d = xy(destinationResult, dx to dy)
                    graphics.color = Color(220, 48, 40)
                    graphics.stroke = BasicStroke(2f)
                    graphics.drawLine(s.first, s.second, d.first, d.second)
                }
        }
    }

    /** Canonical stitched rasters and per-cell values for later terrain/gameplay consumers. */
    private class L1LayerCanvas(
        private val results: Map<RegionId, RegionalTerrainResult>,
        private val minRegionX: Int,
        private val minRegionY: Int,
        private val maxRegionX: Int,
        private val maxRegionY: Int,
        private val tileWidth: Int,
        private val tileHeight: Int
    ) {
        private val stitchedWidth = (maxRegionX - minRegionX + 1) * tileWidth
        private val stitchedHeight = (maxRegionY - minRegionY + 1) * tileHeight
        private val regions = results.keys.sorted()
        private val minTerrain = regions.minOf { r -> results.getValue(r).originalElevationM.minOrNull() ?: 0.0 }
        private val maxTerrain = regions.maxOf { r -> results.getValue(r).originalElevationM.maxOrNull() ?: 1.0 }
        private val minConditioned = regions.minOf { r -> results.getValue(r).conditionedElevationM.minOrNull() ?: 0.0 }
        private val maxConditioned = regions.maxOf { r -> results.getValue(r).conditionedElevationM.maxOrNull() ?: 1.0 }
        private val maxDelta = regions.maxOf { r ->
            results.getValue(r).conditionedElevationM.indices.maxOfOrNull { i ->
                kotlin.math.abs(
                    results.getValue(r).conditionedElevationM[i] - results.getValue(r).originalElevationM[i]
                )
            } ?: 0.0
        }.coerceAtLeast(1e-9)
        private val maxFlowLog = regions.maxOf { r ->
            results.getValue(r).drainage.accumulationM3PerYear.maxOrNull()?.let { kotlin.math.ln1p(it) } ?: 0.0
        }.coerceAtLeast(1e-9)
        private val lakeIds = regions.flatMap { results.getValue(it).refinedLakeFootprints.keys }.distinct().sorted()
        private val lakeColor = lakeIds.mapIndexed { index, id ->
            id to Color.getHSBColor(index.toFloat() / lakeIds.size.coerceAtLeast(1), .8f, .9f)
        }.toMap()
        private val original = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val conditioned = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val conditioning = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val lakes = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val parentLakes = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val adaptivePatches = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val riverFlow = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val bedCorrection = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val lakeRouting = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        private val shorelinePolygons =
            BufferedImage(stitchedWidth * 4, stitchedHeight * 4, BufferedImage.TYPE_INT_RGB)
        private val fineCellSizeM = results.values.firstOrNull()?.cellSizeM?.div(4.0) ?: 1.0

        init {
            listOf(parentLakes, adaptivePatches).forEach { layer ->
                for (y in 0 until stitchedHeight) for (x in 0 until stitchedWidth) layer.setRGB(x, y, Color.WHITE.rgb)
            }
            for (y in 0 until shorelinePolygons.height) for (x in 0 until shorelinePolygons.width)
                shorelinePolygons.setRGB(x, y, Color.WHITE.rgb)
        }

        fun render(file: File) {
            drawShorelinePolygons()
            val csv = StringBuilder(
                "region,l1_cell,x_m,y_m,original_terrain_m,conditioned_hydrology_m,conditioning_delta_m," +
                    "downstream_cell,accumulated_flow_m3_y,river_cell,lake_id_area_fractions\n"
            )
            regions.forEach { region -> renderRegion(region, csv) }
            drawLakeRouting()
            saveLayers(file)
            File(file.parentFile, "${file.nameWithoutExtension}-l1-terrain-and-flow.csv").writeText(csv.toString())
        }

        private fun drawShorelinePolygons() {
            val shorelineGraphics = shorelinePolygons.createGraphics()
            shorelineGraphics.stroke = BasicStroke(1f)
            regions.forEach { region ->
                val result = results.getValue(region)
                val ox = (region.x - minRegionX) * tileWidth * 4
                val oy = (maxRegionY - region.y) * tileHeight * 4
                result.lakeShorelines.toSortedMap().forEach { (lakeId, geometry) ->
                    val color = lakeColor[lakeId] ?: Color.BLUE
                    geometry.fractionalCellPolygons.toSortedMap().values.forEach { polygon ->
                        if (polygon.size >= 3) {
                            val path = java.awt.geom.Path2D.Double()
                            polygon.forEachIndexed { index, point ->
                                val px = ox + kotlin.math.round((point.xM - result.bounds.minX) / fineCellSizeM).toInt()
                                val py = oy + tileHeight * 4 - 1 -
                                    kotlin.math.round((point.yM - result.bounds.minY) / fineCellSizeM).toInt()
                                if (index == 0) path.moveTo(px.toDouble(), py.toDouble())
                                else path.lineTo(px.toDouble(), py.toDouble())
                            }
                            path.closePath()
                            shorelineGraphics.color = color
                            shorelineGraphics.fill(path)
                        }
                    }
                    shorelineGraphics.color = Color.BLACK
                    geometry.shorelineSegments.forEach { segment ->
                        val x1 = ox + kotlin.math.round((segment.x1M - result.bounds.minX) / fineCellSizeM).toInt()
                        val y1 = oy + tileHeight * 4 - 1 -
                            kotlin.math.round((segment.y1M - result.bounds.minY) / fineCellSizeM).toInt()
                        val x2 = ox + kotlin.math.round((segment.x2M - result.bounds.minX) / fineCellSizeM).toInt()
                        val y2 = oy + tileHeight * 4 - 1 -
                            kotlin.math.round((segment.y2M - result.bounds.minY) / fineCellSizeM).toInt()
                        shorelineGraphics.drawLine(x1, y1, x2, y2)
                    }
                }
            }
            shorelineGraphics.dispose()
        }

        private fun renderRegion(region: RegionId, csv: StringBuilder) {
            val result = results.getValue(region)
            val ox = (region.x - minRegionX) * tileWidth
            val oy = (maxRegionY - region.y) * tileHeight
            val lakeFractionAtCell = collectLakeFractions(result, ox, oy)
            val correctionByCoarseCell = collectBedCorrections(result)
            renderCellsAndCsv(region, result, ox, oy, lakeFractionAtCell, correctionByCoarseCell, csv)
            renderAdaptivePatchNodes(result, ox, oy)
        }

        private fun collectLakeFractions(
            result: RegionalTerrainResult,
            ox: Int,
            oy: Int
        ): Map<Int, MutableList<Pair<String, Double>>> {
            val lakeFractionAtCell = linkedMapOf<Int, MutableList<Pair<String, Double>>>()
            result.refinedLakeFootprints.toSortedMap().forEach { (id, footprint) ->
                footprint.floodedCoverageByL1Cell.forEach { (cell, fraction) ->
                    lakeFractionAtCell.getOrPut(cell) { mutableListOf() } += id to fraction
                }
                footprint.authoritativeParentFractions.forEach { (parent, fraction) ->
                    blendParentFraction(parentLakes, result, id, parent, fraction, ox, oy)
                }
            }
            return lakeFractionAtCell
        }

        private fun blendParentFraction(
            parentLakes: BufferedImage,
            result: RegionalTerrainResult,
            lakeId: String,
            parent: Int,
            fraction: Double,
            ox: Int,
            oy: Int
        ) {
            val parentSpacingM = 350_000.0 / 174.0
            val px0 = kotlin.math.floor((parent % 175 * parentSpacingM - result.bounds.minX) / result.cellSizeM).toInt()
            val px1 = kotlin.math.ceil(((parent % 175 + 1) * parentSpacingM - result.bounds.minX) / result.cellSizeM).toInt()
            val py0 = kotlin.math.floor((parent / 175 * parentSpacingM - result.bounds.minY) / result.cellSizeM).toInt()
            val py1 = kotlin.math.ceil(((parent / 175 + 1) * parentSpacingM - result.bounds.minY) / result.cellSizeM).toInt()
            val color = lakeColor.getValue(lakeId)
            for (ly in py0 until py1) for (lx in px0 until px1) {
                if (lx !in 0 until result.width || ly !in 0 until result.height) continue
                val px = ox + lx
                val py = oy + tileHeight - 1 - ly
                val old = Color(parentLakes.getRGB(px, py))
                parentLakes.setRGB(px, py, Color(
                    (old.red * (1.0 - fraction) + color.red * fraction).toInt(),
                    (old.green * (1.0 - fraction) + color.green * fraction).toInt(),
                    (old.blue * (1.0 - fraction) + color.blue * fraction).toInt()).rgb)
            }
        }

        private fun collectBedCorrections(result: RegionalTerrainResult): DoubleArray {
            val correctionByCoarseCell = DoubleArray(result.width * result.height)
            result.lakeShorelines.values.forEach { shoreline ->
                shoreline.bedCorrectionBySubcellM.forEach { (fineCell, correction) ->
                    val fineWidth = result.width * 4
                    val coarse = (fineCell / fineWidth / 4) * result.width + (fineCell % fineWidth / 4)
                    correctionByCoarseCell[coarse] = maxOf(correctionByCoarseCell[coarse], correction)
                }
            }
            return correctionByCoarseCell
        }

        private fun renderCellsAndCsv(
            region: RegionId,
            result: RegionalTerrainResult,
            ox: Int,
            oy: Int,
            lakeFractionAtCell: Map<Int, MutableList<Pair<String, Double>>>,
            correctionByCoarseCell: DoubleArray,
            csv: StringBuilder
        ) {
            for (cell in 0 until result.width * result.height) {
                val x = cell % result.width
                val y = cell / result.width
                val px = ox + x
                val py = oy + tileHeight - 1 - y
                val elev = result.originalElevationM[cell]
                val cond = result.conditionedElevationM[cell]
                val delta = cond - elev
                val flow = result.drainage.accumulationM3PerYear[cell].coerceAtLeast(0.0)
                original.setRGB(px, py, grayscale((elev - minTerrain) / (maxTerrain - minTerrain).coerceAtLeast(1e-9)))
                conditioned.setRGB(px, py,
                    grayscale((cond - minConditioned) / (maxConditioned - minConditioned).coerceAtLeast(1e-9)))
                val dn = (delta / maxDelta).coerceIn(-1.0, 1.0)
                conditioning.setRGB(px, py, Color((255 * dn.coerceAtLeast(0.0)).toInt(), 0,
                    (255 * -dn.coerceAtMost(0.0)).toInt()).rgb)
                val lakeParts = lakeFractionAtCell[cell].orEmpty()
                if (lakeParts.isEmpty()) lakes.setRGB(px, py, Color.WHITE.rgb) else {
                    val (id, fraction) = lakeParts.maxBy { it.second }
                    val color = lakeColor.getValue(id)
                    lakes.setRGB(px, py, Color((color.red * fraction).toInt(), (color.green * fraction).toInt(),
                        (color.blue * fraction).toInt()).rgb)
                }
                val flowIntensity = (255.0 * (kotlin.math.ln1p(flow) / maxFlowLog).coerceIn(0.0, 1.0)).toInt()
                riverFlow.setRGB(px, py,
                    if (flow > 0.0) Color(0, flowIntensity / 2, flowIntensity).rgb else Color.WHITE.rgb)
                val corr = correctionByCoarseCell[cell]
                bedCorrection.setRGB(px, py,
                    if (corr > 0.0) Color(255, (255.0 * (1.0 - (corr / 100.0).coerceIn(0.0, 1.0))).toInt(), 0).rgb
                    else Color.WHITE.rgb)
                val parts = lakeParts.sortedBy { it.first }.joinToString("|") { "${it.first}:${it.second}" }
                csv.append("\"$region\",$cell,${result.bounds.minX + (x + .5) * result.cellSizeM},")
                    .append("${result.bounds.minY + (y + .5) * result.cellSizeM},")
                    .append("$elev,$cond,$delta,${result.drainage.downstream[cell]},$flow,")
                    .append("${cell in result.drainage.riverCells},\"$parts\"\n")
            }
        }

        private fun renderAdaptivePatchNodes(result: RegionalTerrainResult, ox: Int, oy: Int) {
            result.adaptiveRefinementPatches.forEach { patch ->
                patch.nodes.forEach { node ->
                    val px = ox + kotlin.math.floor((node.xM - result.bounds.minX) / result.cellSizeM).toInt()
                    val py = oy + tileHeight - 1 - kotlin.math.floor((node.yM - result.bounds.minY) / result.cellSizeM).toInt()
                    if (px in 0 until stitchedWidth && py in 0 until stitchedHeight) {
                        adaptivePatches.setRGB(px, py, Color(154, 74, 190).rgb)
                    }
                }
            }
        }

        private fun drawLakeRouting() {
            val routingGraphics = lakeRouting.createGraphics()
            routingGraphics.drawImage(lakes, 0, 0, null)
            regions.forEach { region ->
                val result = results.getValue(region)
                val ox = (region.x - minRegionX) * tileWidth
                val oy = (maxRegionY - region.y) * tileHeight
                result.lakeInflowByTerminalCellM3PerYear.keys.forEach { cell ->
                    val px = ox + cell % result.width
                    val py = oy + tileHeight - 1 - cell / result.width
                    routingGraphics.color = Color(20, 170, 50)
                    routingGraphics.fillOval(px - 2, py - 2, 5, 5)
                }
                result.lakeSpillwayOutletChildByLake.values.forEach { cell ->
                    val px = ox + cell % result.width
                    val py = oy + tileHeight - 1 - cell / result.width
                    routingGraphics.color = Color(220, 40, 35)
                    routingGraphics.fillRect(px - 2, py - 2, 5, 5)
                }
            }
            routingGraphics.dispose()
        }

        private fun saveLayers(file: File) {
            val stem = file.nameWithoutExtension
            fun save(layer: BufferedImage, suffix: String) =
                ImageIO.write(layer, "png", File(file.parentFile, "$stem-$suffix.png"))
            save(original, "original-l1-terrain")
            save(conditioned, "conditioned-l1-hydrology")
            save(conditioning, "conditioning-difference")
            save(lakes, "refined-lake-footprint")
            save(parentLakes, "authoritative-parent-lake-footprint")
            save(adaptivePatches, "adaptive-refinement-patches")
            save(riverFlow, "effective-flow")
            save(bedCorrection, "lake-bed-correction")
            save(lakeRouting, "lake-inflow-spillway-routes")
            save(shorelinePolygons, "fractional-shoreline-polygons")
        }

        private fun grayscale(value: Double): Int {
            val channel = (value.coerceIn(0.0, 1.0) * 255.0).toInt()
            return Color(channel, channel, channel).rgb
        }
    }
}
