package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.awt.BasicStroke
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Diagnostic map rendering for hierarchy pilot results; draw order and colors preserved. */
internal object Phase3A2Rendering {
    fun render(
        result: RegionalTerrainResult,
        directory: File,
        transfers: List<PhysicalBoundaryTransfer>,
        tributaryThresholdM3PerYear: Double,
        newTributaryCells: Set<Int>
    ) {
        directory.mkdirs()
        map(result.parentElevationM, result.width, result.height, File(directory, "parent-terrain.png"))
        map(
            DoubleArray(result.drainage.downstream.size) { i -> result.drainage.downstream[i].toDouble() },
            result.width, result.height, File(directory, "parent-drainage-structure.png")
        )
        map(result.originalElevationM, result.width, result.height, File(directory, "refined-height.png"))
        map(result.conditionedElevationM, result.width, result.height, File(directory, "conditioned-height.png"))
        map(
            DoubleArray(result.originalElevationM.size) { result.conditionedElevationM[it] - result.originalElevationM[it] },
            result.width, result.height, File(directory, "terrain-conditioning.png")
        )
        map(result.drainage.accumulationM3PerYear, result.width, result.height, File(directory, "regional-flow-accumulation.png"))
        map(
            DoubleArray(result.drainage.downstream.size) { i -> if (i in result.inheritedRiverCells) 1.0 else 0.0 },
            result.width, result.height, File(directory, "inherited-rivers.png")
        )
        map(
            DoubleArray(result.drainage.downstream.size) { i -> if (i in newTributaryCells) 1.0 else 0.0 },
            result.width, result.height, File(directory, "new-tributaries.png")
        )
        renderRiverGeometry(result, directory, tributaryThresholdM3PerYear, newTributaryCells)
        renderDrainageCatchments(result, directory)
        renderBoundaryPorts(result, directory, transfers)
        renderRefinedMaps(result, directory)
    }

    private fun renderRiverGeometry(result: RegionalTerrainResult, directory: File, threshold: Double, newTributaryCells: Set<Int>) {
        val riverGeometry = baseMap(result.originalElevationM, result.width, result.height)
        valleyGeometry(riverGeometry.createGraphics(), result, threshold, newTributaryCells)
        ImageIO.write(riverGeometry, "png", File(directory, "connected-river-geometry-${threshold.toLong()}.png"))
    }

    private fun valleyGeometry(graphics: java.awt.Graphics2D, result: RegionalTerrainResult, threshold: Double, newTributaryCells: Set<Int>) {
        for (from in result.drainage.downstream.indices) {
            val to = result.drainage.downstream[from]
            if (to < 0 || result.drainage.accumulationM3PerYear[from] < threshold ||
                result.drainage.accumulationM3PerYear[to] < threshold
            ) continue
            val isNew = from in newTributaryCells || to in newTributaryCells
            graphics.color = if (isNew) Color(255, 80, 40) else Color(40, 220, 240)
            graphics.stroke = if (isNew) BasicStroke(2.0f) else BasicStroke(1.0f)
            graphics.drawLine(
                from % result.width, result.height - from / result.width - 1,
                to % result.width, result.height - to / result.width - 1
            )
        }
        graphics.dispose()
    }

    private fun renderDrainageCatchments(result: RegionalTerrainResult, directory: File) {
        val outletIds = IntArray(result.drainage.downstream.size) { -1 }
        for (cell in outletIds.indices) {
            var at = cell
            var steps = 0
            while (result.drainage.downstream[at] >= 0 && steps++ < outletIds.size) at = result.drainage.downstream[at]
            if (steps <= outletIds.size) outletIds[cell] = at
        }
        map(DoubleArray(outletIds.size) { outletIds[it].toDouble() }, result.width, result.height, File(directory, "drainage-catchments.png"))
    }

    private fun renderBoundaryPorts(result: RegionalTerrainResult, directory: File, transfers: List<PhysicalBoundaryTransfer>) {
        val portImage = baseMap(result.originalElevationM, result.width, result.height)
        transfers.forEach { transfer ->
            val port = result.physicalBoundaryPorts.firstOrNull { it.transferId == transfer.id } ?: return@forEach
            val x = port.adjacentChildCell % result.width
            val y = port.adjacentChildCell / result.width
            portImage.setRGB(x, result.height - y - 1, if (port.direction == "IN") Color.GREEN.rgb else Color.RED.rgb)
        }
        ImageIO.write(portImage, "png", File(directory, "boundary-ports.png"))
    }

    private fun renderRefinedMaps(result: RegionalTerrainResult, directory: File) {
        fun refinedMap(name: String, draw: (java.awt.Graphics2D) -> Unit) {
            val image = BufferedImage(result.width * 4, result.height * 4, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            g.drawImage(baseMap(result.originalElevationM, result.width, result.height), 0, 0, image.width, image.height, null)
            g.scale(4.0, 4.0)
            draw(g)
            g.dispose()
            ImageIO.write(image, "png", File(directory, name))
        }
        refinedMap("adaptive-refinement-patches.png") { g -> drawRefinementPatches(g, result) }
        refinedMap("physical-connector-geometry.png") { g -> drawPhysicalConnectors(g, result) }
        refinedMap("effective-drainage-graph.png") { g -> drawEffectiveDrainage(g, result) }
    }

    private fun finePoint(result: RegionalTerrainResult, id: RefinedCellId): java.awt.geom.Point2D.Double {
        val refined = result.adaptiveRefinementPatches.flatMap { it.nodes }.firstOrNull { it.id == id }
        if (refined != null) return java.awt.geom.Point2D.Double(
            (refined.xM - result.bounds.minX) / result.cellSizeM,
            result.height - (refined.yM - result.bounds.minY) / result.cellSizeM
        )
        val connector = result.typedAdaptiveConnectorRoutes.flatMap { it.vertices }.first { it.id == id }
        return java.awt.geom.Point2D.Double(
            (connector.xM - result.bounds.minX) / result.cellSizeM,
            result.height - (connector.yM - result.bounds.minY) / result.cellSizeM
        )
    }

    private fun drawRefinementPatches(g: java.awt.Graphics2D, result: RegionalTerrainResult) {
        result.adaptiveRefinementPatches.forEach { patch ->
            patch.nodes.forEach { node ->
                val x = (node.xM - result.bounds.minX) / result.cellSizeM
                val y = result.height - (node.yM - result.bounds.minY) / result.cellSizeM
                val side = 1 shl node.id.level
                g.color = if (node.conditionedElevationM - node.elevationM > 1e-6) Color(255, 145, 40) else Color(70, 205, 230)
                g.fillRect((x * 4).toInt(), (y * 4).toInt(), (4.0 / side).toInt().coerceAtLeast(1), (4.0 / side).toInt().coerceAtLeast(1))
            }
        }
        result.typedAdaptiveConnectorRoutes.flatMap { it.vertices }.forEach { vertex ->
            val x = (vertex.xM - result.bounds.minX) / result.cellSizeM
            val y = result.height - (vertex.yM - result.bounds.minY) / result.cellSizeM
            g.color = Color.MAGENTA
            g.fillRect((x * 4).toInt(), (y * 4).toInt(), 1, 1)
        }
    }

    private fun drawPhysicalConnectors(g: java.awt.Graphics2D, result: RegionalTerrainResult) {
        g.stroke = BasicStroke(.35f)
        result.physicalBoundaryPorts.forEach { port ->
            val crossingX = (port.crossingX_M - result.bounds.minX) / result.cellSizeM
            val crossingY = result.height - (port.crossingY_M - result.bounds.minY) / result.cellSizeM
            val points = port.adaptiveConnectorPath.map { finePoint(result, it) }
            val routeX = result.bounds.minX + (port.routingEntryChildCell % result.width + .5) * result.cellSizeM
            val routeY = result.bounds.minY + (port.routingEntryChildCell / result.width + .5) * result.cellSizeM
            val endX = (routeX - result.bounds.minX) / result.cellSizeM
            val endY = result.height - (routeY - result.bounds.minY) / result.cellSizeM
            val xy = listOf(java.awt.geom.Point2D.Double(crossingX, crossingY)) + points +
                listOf(java.awt.geom.Point2D.Double(endX, endY))
            g.color = if (port.direction == "IN") Color.MAGENTA else Color.YELLOW
            xy.zipWithNext().forEach { (a, b) -> g.draw(java.awt.geom.Line2D.Double(a, b)) }
        }
    }

    private fun drawEffectiveDrainage(g: java.awt.Graphics2D, result: RegionalTerrainResult) {
        g.stroke = BasicStroke(.28f)
        result.typedAdaptiveConnectorRoutes.forEach { route ->
            val crossing = java.awt.geom.Point2D.Double(
                (route.crossingX_M - result.bounds.minX) / result.cellSizeM,
                result.height - (route.crossingY_M - result.bounds.minY) / result.cellSizeM
            )
            val vertices = route.vertices.map { finePoint(result, it.id) }
            val terminal = java.awt.geom.Point2D.Double(
                route.terminalChildCell % result.width + .5,
                result.height - route.terminalChildCell / result.width - .5
            )
            val points = listOf(crossing) + vertices + listOf(terminal)
            g.color = Color.MAGENTA
            points.zipWithNext().forEach { (a, b) -> g.draw(java.awt.geom.Line2D.Double(a, b)) }
        }
        result.adaptiveFlowPaths.forEach { flow ->
            val refinedPoints = flow.path.map { finePoint(result, it) }
            val coarsePoints = flow.coarseContinuationChildCells.map { cell ->
                java.awt.geom.Point2D.Double(cell % result.width + .5, result.height - cell / result.width - .5)
            }
            val transition = flow.coarseTransitionChildCell?.let { cell ->
                java.awt.geom.Point2D.Double(cell % result.width + .5, result.height - cell / result.width - .5)
            }
            val points = refinedPoints + listOfNotNull(transition) + coarsePoints
            g.color = if (flow.importedTransit) Color.MAGENTA else Color(255, 110, 45)
            points.zipWithNext().forEach { (a, b) -> g.draw(java.awt.geom.Line2D.Double(a, b)) }
        }
        g.color = Color.CYAN
        result.drainage.downstream.indices.forEach { from ->
            val to = result.drainage.downstream[from]
            if (to >= 0) g.drawLine(
                from % result.width, result.height - from / result.width - 1,
                to % result.width, result.height - to / result.width - 1
            )
        }
    }

    fun baseMap(values: DoubleArray, width: Int, height: Int): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val low = values.minOrNull() ?: 0.0
        val high = values.maxOrNull() ?: 1.0
        for (y in 0 until height) for (x in 0 until width) {
            val v = ((values[y * width + x] - low) / (high - low).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
            image.setRGB(x, height - y - 1, Color((35 + v * 190).toInt(), (50 + v * 160).toInt(), (45 + v * 130).toInt()).rgb)
        }
        return image
    }

    fun map(values: DoubleArray, width: Int, height: Int, file: File) {
        ImageIO.write(baseMap(values, width, height), "png", file)
    }

    fun renderStitched(
        left: RegionalTerrainResult,
        leftNewTributaries: Set<Int>,
        right: RegionalTerrainResult,
        rightNewTributaries: Set<Int>,
        thresholdM3PerYear: Double,
        file: File
    ) {
        val vertical = left.region.x == right.region.x
        val width = if (vertical) maxOf(left.width, right.width) else left.width + right.width
        val height = if (vertical) left.height + right.height else maxOf(left.height, right.height)
        val all = left.parentElevationM + right.parentElevationM
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val low = all.minOrNull() ?: 0.0
        val high = all.maxOrNull() ?: 1.0
        for (y in 0 until height) for (x in 0 until width) {
            val source = stitchedSource(left, right, vertical, x, y, low)
            val v = ((source - low) / (high - low).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
            image.setRGB(x, height - y - 1, Color((35 + v * 190).toInt(), (50 + v * 160).toInt(), (45 + v * 130).toInt()).rgb)
        }
        val graphics = image.createGraphics()
        val leftOffsetX = 0
        val rightOffsetX = if (vertical) 0 else left.width
        val leftOffsetY = 0
        val rightOffsetY = if (vertical) left.height else 0
        drawStitchedNetwork(graphics, left, leftOffsetX, leftOffsetY, leftNewTributaries, thresholdM3PerYear, height)
        drawStitchedNetwork(graphics, right, rightOffsetX, rightOffsetY, rightNewTributaries, thresholdM3PerYear, height)
        drawStitchedPortLinks(graphics, left, right, height, thresholdM3PerYear)
        graphics.dispose()
        ImageIO.write(image, "png", file)
    }

    private fun stitchedSource(left: RegionalTerrainResult, right: RegionalTerrainResult, vertical: Boolean, x: Int, y: Int, low: Double): Double =
        if (!vertical) {
            if (x < left.width) left.parentElevationM.getOrElse(y * left.width + x) { low }
            else right.parentElevationM.getOrElse(y * right.width + x - left.width) { low }
        } else if (y < left.height) left.parentElevationM.getOrElse(y * left.width + x) { low }
        else right.parentElevationM.getOrElse((y - left.height) * right.width + x) { low }

    private fun drawStitchedNetwork(
        graphics: java.awt.Graphics2D,
        result: RegionalTerrainResult,
        offsetX: Int,
        offsetY: Int,
        newCells: Set<Int>,
        threshold: Double,
        height: Int
    ) {
        for (from in result.drainage.downstream.indices) {
            val to = result.drainage.downstream[from]
            if (to < 0 || result.drainage.accumulationM3PerYear[from] < threshold ||
                result.drainage.accumulationM3PerYear[to] < threshold
            ) continue
            val isNew = from in newCells || to in newCells
            graphics.color = if (isNew) Color(255, 80, 40) else Color(40, 220, 240)
            graphics.stroke = if (isNew) BasicStroke(2.0f) else BasicStroke(1.0f)
            val x0 = offsetX + from % result.width
            val x1 = offsetX + to % result.width
            val y0 = height - (offsetY + from / result.width) - 1
            val y1 = height - (offsetY + to / result.width) - 1
            graphics.drawLine(x0, y0, x1, y1)
        }
    }

    private fun drawStitchedPortLinks(graphics: java.awt.Graphics2D, left: RegionalTerrainResult, right: RegionalTerrainResult, height: Int, threshold: Double) {
        val leftPorts = left.physicalBoundaryPorts.associateBy { it.crossingId }
        val rightPorts = right.physicalBoundaryPorts.associateBy { it.crossingId }
        (leftPorts.keys intersect rightPorts.keys).sorted().forEach { id ->
            val lp = leftPorts.getValue(id)
            val rp = rightPorts.getValue(id)
            if (!portLinkDrawable(lp, rp, threshold)) return@forEach
            drawPortLink(graphics, left, right, lp, rp, height)
        }
    }

    private fun portLinkDrawable(lp: RegionalPhysicalBoundaryPort, rp: RegionalPhysicalBoundaryPort, threshold: Double): Boolean =
        setOf(lp.direction, rp.direction) == setOf("IN", "OUT") &&
            lp.annualVolumeM3PerYear >= threshold &&
            kotlin.math.abs(lp.crossingX_M - rp.crossingX_M) <= 1e-6 &&
            kotlin.math.abs(lp.crossingY_M - rp.crossingY_M) <= 1e-6

    private fun drawPortLink(
        graphics: java.awt.Graphics2D,
        left: RegionalTerrainResult,
        right: RegionalTerrainResult,
        lp: RegionalPhysicalBoundaryPort,
        rp: RegionalPhysicalBoundaryPort,
        height: Int
    ) {
        val minX = minOf(left.bounds.minX, right.bounds.minX)
        val minY = minOf(left.bounds.minY, right.bounds.minY)
        fun toPixel(x: Double, y: Double) = java.awt.geom.Point2D.Double(
            (x - minX) / left.cellSizeM,
            height - (y - minY) / left.cellSizeM
        )
        val lx = left.bounds.minX + (lp.adjacentChildCell % left.width + .5) * left.cellSizeM
        val ly = left.bounds.minY + (lp.adjacentChildCell / left.width + .5) * left.cellSizeM
        val rx = right.bounds.minX + (rp.adjacentChildCell % right.width + .5) * right.cellSizeM
        val ry = right.bounds.minY + (rp.adjacentChildCell / right.width + .5) * right.cellSizeM
        val points = listOf(toPixel(lx, ly), toPixel(lp.crossingX_M, lp.crossingY_M), toPixel(rx, ry))
        graphics.color = Color(255, 80, 40)
        graphics.stroke = BasicStroke(2.0f)
        points.zipWithNext().forEach { (a, b) -> graphics.draw(java.awt.geom.Line2D.Double(a, b)) }
    }
}
