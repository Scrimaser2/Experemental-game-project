package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.GeneratedWorld
import java.security.MessageDigest
import kotlin.math.floor

data class RegionalTerrainConfig(
    val detail2KmPeakAmplitudeM: Double = 12.0,
    val detail1KmPeakAmplitudeM: Double = 4.0,
    val maxConditioningM: Double = 100.0,
    val riverThresholdM3PerYear: Double = 18_000_000.0
) {
    init {
        require(detail2KmPeakAmplitudeM >= 0.0 && detail1KmPeakAmplitudeM >= 0.0)
        require(maxConditioningM >= 0.0 && riverThresholdM3PerYear >= 0.0)
    }
}

/** One generated, research-only L1 region and its separately retained physical inventory. */
data class RegionalTerrainResult(
    val status: String,
    val region: RegionId,
    val bounds: OwnedRegionBounds,
    val cellSizeM: Int,
    val width: Int,
    val height: Int,
    val parentElevationM: DoubleArray,
    val originalElevationM: DoubleArray,
    val conditionedElevationM: DoubleArray,
    val precipitationM3PerYear: DoubleArray,
    val lossesM3PerYear: DoubleArray,
    val localNetRunoffM3PerYear: DoubleArray,
    val drainage: RegionalDrainageResult,
    val mandatoryConnectionCount: Int,
    val boundaryVolumeDiscrepancyM3PerYear: Double,
    val graphIdentity: String,
    val message: String? = null,
    val inheritedRiverCells: Set<Int> = emptySet(),
    val actualBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val expectedBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val parentCellToChild: Map<Int, Int> = emptyMap(),
    val importedBoundaryFlowByChild: Map<Int, Double> = emptyMap()
)

/** Builds 250 m L1 terrain and conservative land-water inputs from one authoritative L0 solution. */
object RegionalTerrainGenerator {
    private const val WORLD_EXTENT_M = 350_000.0

    /** Parent endpoint cells are assigned once by canonical ownership; each source then lands on one child cell. */
    internal fun generate(
        world: GeneratedWorld,
        bounds: OwnedRegionBounds,
        regionSizeM: Double,
        cellSizeM: Int,
        graph: EffectiveHydrologyGraphV1,
        partition: RegionalPartitionResult,
        physicalInventory: List<PhysicalCellInventory>,
        config: RegionalTerrainConfig = RegionalTerrainConfig()
    ): RegionalTerrainResult {
        require(cellSizeM == 250 || cellSizeM == 125)
        require(regionSizeM > 0.0 && bounds.maxX > bounds.minX && bounds.maxY > bounds.minY)
        val width = floor((bounds.maxX - bounds.minX) / cellSizeM).toInt()
        val height = floor((bounds.maxY - bounds.minY) / cellSizeM).toInt()
        require(width > 1 && height > 1)
        val count = width * height
        val parentElevation = DoubleArray(count)
        val originalElevation = DoubleArray(count)
        var index = 0
        for (y in 0 until height) for (x in 0 until width) {
            val wx = bounds.minX + (x + .5) * cellSizeM
            val wy = bounds.minY + (y + .5) * cellSizeM
            parentElevation[index] = HierarchyPhase3A.sampleParentElevation(world, wx, wy)
            originalElevation[index] = HierarchyPhase3A.sampleTerrain(world, wx, wy,
                config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM)
            index++
        }

        val precipitation = DoubleArray(count)
        val losses = DoubleArray(count)
        val localRunoff = DoubleArray(count)
        val size = world.size
        val parentSpacing = WORLD_EXTENT_M / (size - 1)
        val parentToChild = IntArray(size * size) { -1 }
        fun childFor(parentCell: Int): Int {
            val px = parentCell % size
            val py = parentCell / size
            val wx = px * parentSpacing
            val wy = py * parentSpacing
            val x = floor((wx - bounds.minX) / cellSizeM).toInt().coerceIn(0, width - 1)
            val y = floor((wy - bounds.minY) / cellSizeM).toInt().coerceIn(0, height - 1)
            return y * width + x
        }
        val regionParentCells = partition.ownership.byCell.indices.filter { partition.ownership.owner(it) == bounds.id }
        if (regionParentCells.isEmpty()) error("Region ${bounds.id} owns no parent cells")
        val zoneAnchorByChild = IntArray(count)
        for (y in 0 until height) for (x in 0 until width) {
            val wx = bounds.minX + (x + .5) * cellSizeM
            val wy = bounds.minY + (y + .5) * cellSizeM
            val nearest = regionParentCells.minBy { parentCell ->
                val dx = parentCell % size * parentSpacing - wx
                val dy = parentCell / size * parentSpacing - wy
                dx * dx + dy * dy
            }
            zoneAnchorByChild[y * width + x] = childFor(nearest)
        }
        // Child cells are source-owned by one L0 parent footprint, with an anchored continuation on its graph route.
        for (parentCell in regionParentCells) {
            val anchor = childFor(parentCell)
            zoneAnchorByChild[anchor] = anchor
            parentToChild[parentCell] = anchor
        }
        val childCellsByAnchor = zoneAnchorByChild.indices.groupBy { zoneAnchorByChild[it] }
        for (item in physicalInventory) {
            if (partition.ownership.owner(item.cell) != bounds.id) continue
            parentToChild[item.cell] = childFor(item.cell)
            if (item.lakeId != null || item.floodedFraction > 0.0 || item.lakePrecipitationM3PerYear > 0.0) {
                val empty = RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                    DoubleArray(count), emptySet(), emptySet(), 0.0, DoubleArray(count), Double.NaN,
                    "Regional lake refinement is not qualified in Phase 3A.2")
                return RegionalTerrainResult("UNSUPPORTED_LAKE_CASE", bounds.id, bounds, cellSizeM, width, height,
                    parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                    empty, 0, Double.NaN, graphIdentity(graph), "Lake ownership intersects this region")
            }
            val child = parentToChild[item.cell]
            val source = (item.precipitationM3PerYear - item.lakePrecipitationM3PerYear).coerceAtLeast(0.0)
            val loss = (item.lossesM3PerYear - item.lakeLossesM3PerYear).coerceAtLeast(0.0)
            val ownedChildren = childCellsByAnchor[child].orEmpty()
            val weights = footprintWeights(item, child, ownedChildren, bounds, width, height, cellSizeM, parentSpacing, size)
            weights.forEach { (childCell, weight) ->
                precipitation[childCell] += source * weight
                losses[childCell] += loss * weight
                localRunoff[childCell] += (source - loss) * weight
            }
        }

        val outgoingTransfers = partition.physicalTransfers.filter { it.fromRegion == bounds.id }
        val incomingTransfers = partition.physicalTransfers.filter { it.toRegion == bounds.id }
        val terminals = linkedSetOf<Int>()
        val expectedByTerminal = linkedMapOf<Int, Double>()
        outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = parentToChild[transfer.fromCell].takeIf { it >= 0 } ?: childFor(transfer.fromCell)
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + transfer.annualVolumeM3
        }
        // Existing effective terminal graph nodes are valid outlets for world/ocean edges with no region crossing.
        graph.edges.filter { edge ->
            edge.type in setOf("OCEAN_DISCHARGE", "WORLD_BOUNDARY_DISCHARGE") && edge.parentCell != null &&
                edge.parentCell in parentToChild.indices && partition.ownership.owner(edge.parentCell) == bounds.id && edge.annualVolumeM3 > 0.0
        }.forEach { edge ->
            val child = childFor(edge.parentCell!!)
            terminals += child
            expectedByTerminal[child] = (expectedByTerminal[child] ?: 0.0) + edge.annualVolumeM3
        }
        val imported = linkedMapOf<Int, Double>()
        incomingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = childFor(transfer.toCell)
            imported[child] = (imported[child] ?: 0.0) + transfer.annualVolumeM3
        }

        // Keep the complete authoritative parent receiver topology; flow thresholds classify river trunks only.
        val mandatory = linkedMapOf<Int, Int>()
        val inheritedRiverCells = linkedSetOf<Int>()
        var conflict: String? = null
        val receiver = graph.routingReceivers.takeIf { it.size == size * size }?.toIntArray() ?: world.hydrology.downstream
        val effectiveFlowByParent = graph.edges.asSequence().filter { it.parentCell != null }
            .groupBy { it.parentCell!! }.mapValues { (_, edges) -> edges.maxOfOrNull { it.annualVolumeM3 } ?: 0.0 }
        for (parentCell in regionParentCells) {
            val fromChild = childFor(parentCell)
            if (!world.fields.landMask[parentCell / size][parentCell % size]) {
                terminals += fromChild
                continue
            }
            val nextParent = receiver[parentCell]
            if (nextParent !in receiver.indices) {
                terminals += fromChild
                continue
            }
            if (graph.floodedLakeByCell.containsKey(nextParent) || graph.lakeOwnershipByCell.containsKey(nextParent)) {
                val failure = RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                    DoubleArray(count), terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN,
                    "Parent route enters an unsupported lake at cell $nextParent")
                return RegionalTerrainResult("UNSUPPORTED_LAKE_CASE", bounds.id, bounds, cellSizeM, width, height,
                    parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                    failure, 0, Double.NaN, graphIdentity(graph), failure.message)
            }
            if (partition.ownership.owner(nextParent) != bounds.id || !world.fields.landMask[nextParent / size][nextParent % size]) {
                terminals += fromChild
                continue
            }
            val toChild = childFor(nextParent)
            if (fromChild != toChild) {
                val path = childLine(fromChild, toChild, width)
                for (pair in path.asList().zipWithNext()) {
                    val previous = mandatory.putIfAbsent(pair.first, pair.second)
                    if (previous != null && previous != pair.second) conflict = "Conflicting effective drainage links at L1 cell ${pair.first}"
                    if ((effectiveFlowByParent[parentCell] ?: 0.0) >= config.riverThresholdM3PerYear) {
                        inheritedRiverCells += pair.first
                        inheritedRiverCells += pair.second
                    }
                }
            }
        }
        if (conflict != null) {
            val failure = RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                DoubleArray(count), terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN, conflict)
            return RegionalTerrainResult("UNSATISFIED_CONSTRAINTS", bounds.id, bounds, cellSizeM, width, height,
                parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                failure, mandatory.size, Double.NaN, graphIdentity(graph), conflict)
        }
        // Boundary outflow cells remain terminal even if a high-flow parent edge is represented as a river trunk.
        val fixed = mandatory.filterKeys { it !in terminals }
        val drainage = RegionalDrainageResolver.resolve(width, height, originalElevation, localRunoff, terminals,
            fixed, imported, config.riverThresholdM3PerYear, 1.0, config.maxConditioningM,
            zoneAnchorByChild)
        val discrepancy = expectedByTerminal.entries.sumOf { (cell, expected) ->
            kotlin.math.abs(drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 } - expected)
        }
        val totalIncoming = imported.values.sum()
        val totalOut = terminals.sumOf { drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } }
        val residual = totalIncoming + localRunoff.sum() - totalOut
        val graphSourcesByCell = graph.sources.filter { it.physicalCellId != null }
            .filter { partition.ownership.owner(it.physicalCellId!!) == bounds.id }
            .groupBy { it.physicalCellId!! }.mapValues { (_, terms) -> terms.sumOf { it.annualVolumeM3 } }
        val graphLossesByCell = graph.losses.filter { it.nodeId.startsWith("cell:") }
            .mapNotNull { loss -> loss.nodeId.substringAfter(':').toIntOrNull()?.let { it to loss.annualVolumeM3 } }
            .filter { (cell, _) -> partition.ownership.owner(cell) == bounds.id }
            .groupBy({ it.first }, { it.second }).mapValues { (_, terms) -> terms.sum() }
        val sourceDiscrepancy = physicalInventory.asSequence().filter { partition.ownership.owner(it.cell) == bounds.id }
            .sumOf { item ->
                val expected = (graphSourcesByCell[item.cell] ?: 0.0) - (graphLossesByCell[item.cell] ?: 0.0)
                val actual = (item.precipitationM3PerYear - item.lakePrecipitationM3PerYear) -
                    (item.lossesM3PerYear - item.lakeLossesM3PerYear)
                kotlin.math.abs(actual - expected)
            }
        val accepted = drainage.status == "PASS" && discrepancy <= 1.0 && kotlin.math.abs(residual) <= 1.0 && sourceDiscrepancy <= 1.0
        val status = if (accepted) "PASS" else "UNSATISFIED_CONSTRAINTS"
        val message = if (accepted) null else listOfNotNull(drainage.message,
            "Boundary discrepancy=$discrepancy m³/year", "Regional residual=$residual m³/year",
            "Physical source budget discrepancy=$sourceDiscrepancy m³/year")
            .joinToString("; ")
        return RegionalTerrainResult(status, bounds.id, bounds, cellSizeM, width, height, parentElevation, originalElevation,
            drainage.conditionedElevationM, precipitation, losses, localRunoff, drainage, mandatory.size, discrepancy,
            graphIdentity(graph), message, inheritedRiverCells,
            buildMap {
                expectedByTerminal.keys.forEach { cell -> put(cell, drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 }) }
            },
            buildMap {
                expectedByTerminal.forEach { (cell, flow) -> put(cell, flow) }
            },
            regionParentCells.associateWith { parentToChild[it] }, imported.toMap())
    }

    private fun childLine(start: Int, end: Int, width: Int): IntArray {
        var x = start % width; var y = start / width
        val x1 = end % width; val y1 = end / width
        val dx = kotlin.math.abs(x1 - x); val sx = if (x < x1) 1 else -1
        val dy = -kotlin.math.abs(y1 - y); val sy = if (y < y1) 1 else -1
        var error = dx + dy
        val path = mutableListOf(start)
        while (x != x1 || y != y1) {
            val twice = 2 * error
            if (twice >= dy) { error += dy; x += sx }
            if (twice <= dx) { error += dx; y += sy }
            path += y * width + x
        }
        return path.toIntArray()
    }

    /** Conservative overlap of a nominal parent physical footprint with child-cell rectangles. */
    private fun footprintWeights(
        item: PhysicalCellInventory, fallbackChild: Int, allowedChildren: List<Int>, bounds: OwnedRegionBounds,
        width: Int, height: Int, childSizeM: Int, parentSpacingM: Double, parentSize: Int
    ): List<Pair<Int, Double>> {
        val side = kotlin.math.sqrt(item.physicalAreaM2).takeIf { it.isFinite() && it > 0.0 } ?: parentSpacingM
        val centerX = item.cell % parentSize * parentSpacingM
        val centerY = item.cell / parentSize * parentSpacingM
        val minX = maxOf(bounds.minX, centerX - side / 2.0)
        val maxX = minOf(bounds.maxX, centerX + side / 2.0)
        val minY = maxOf(bounds.minY, centerY - side / 2.0)
        val maxY = minOf(bounds.maxY, centerY + side / 2.0)
        if (maxX <= minX || maxY <= minY) return listOf(fallbackChild to 1.0)
        val startX = floor((minX - bounds.minX) / childSizeM).toInt().coerceIn(0, width - 1)
        val endX = floor(((maxX - bounds.minX - 1e-9) / childSizeM)).toInt().coerceIn(0, width - 1)
        val startY = floor((minY - bounds.minY) / childSizeM).toInt().coerceIn(0, height - 1)
        val endY = floor(((maxY - bounds.minY - 1e-9) / childSizeM)).toInt().coerceIn(0, height - 1)
        val overlaps = mutableListOf<Pair<Int, Double>>()
        for (y in startY..endY) for (x in startX..endX) {
            val overlapX = (minOf(maxX, bounds.minX + (x + 1) * childSizeM) - maxOf(minX, bounds.minX + x * childSizeM)).coerceAtLeast(0.0)
            val overlapY = (minOf(maxY, bounds.minY + (y + 1) * childSizeM) - maxOf(minY, bounds.minY + y * childSizeM)).coerceAtLeast(0.0)
            val area = overlapX * overlapY
            val child = y * width + x
            if (area > 0.0 && child in allowedChildren) overlaps += child to area
        }
        val total = overlaps.sumOf { it.second }
        if (total <= 0.0) {
            if (allowedChildren.isEmpty()) return listOf(fallbackChild to 1.0)
            val equalWeight = 1.0 / allowedChildren.size
            return allowedChildren.map { it to equalWeight }
        }
        return overlaps.map { it.first to (it.second / total) }
    }

    internal fun graphIdentity(graph: EffectiveHydrologyGraphV1): String {
        val canonical = buildString {
            graph.nodes.sortedBy { it.id }.forEach { append("N|").append(it.id).append('|').append(it.kind).append('\n') }
            graph.edges.sortedBy { it.id }.forEach { append("E|").append(it.id).append('|').append(it.from).append('|')
                .append(it.to).append('|').append(java.lang.Double.toHexString(it.annualVolumeM3)).append('|').append(it.type).append('\n') }
            graph.sources.sortedBy { it.id }.forEach { append("S|").append(it.id).append('|').append(java.lang.Double.toHexString(it.annualVolumeM3)).append('\n') }
        }
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
