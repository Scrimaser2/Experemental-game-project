package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.GeneratedWorld
import java.security.MessageDigest
import java.util.PriorityQueue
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

data class RegionalPhysicalBoundaryPort(
    val transferId: String,
    val crossingX_M: Double,
    val crossingY_M: Double,
    val direction: String,
    val annualVolumeM3PerYear: Double,
    val fromCell: Int,
    val toCell: Int,
    val adjacentChildCell: Int,
    val drainageDestinationChildCell: Int,
    val intermediateRegions: List<RegionId>
)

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
    val importedBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val importedBoundaryFlowByTransfer: Map<String, Double> = emptyMap(),
    val authoritativeDestinationByAnchor: Map<Int, Int> = emptyMap(),
    val mandatoryDownstream: Map<Int, Int> = emptyMap(),
    val physicalSourceParentsByChild: Map<Int, Set<Int>> = emptyMap(),
    val physicalBoundaryPorts: List<RegionalPhysicalBoundaryPort> = emptyList()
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
        val physicalSourceParentsByChild = Array(count) { linkedSetOf<Int>() }
        val size = world.size
        val parentSpacing = WORLD_EXTENT_M / (size - 1)
        val parentToChild = IntArray(size * size) { -1 }
        val parentCellByAnchor = IntArray(count) { -1 }
        fun childFor(parentCell: Int): Int {
            val px = parentCell % size
            val py = parentCell / size
            val wx = px * parentSpacing
            val wy = py * parentSpacing
            val x = floor((wx - bounds.minX) / cellSizeM).toInt().coerceIn(0, width - 1)
            val y = floor((wy - bounds.minY) / cellSizeM).toInt().coerceIn(0, height - 1)
            return y * width + x
        }
        val outgoingTransfers = partition.physicalTransfers.filter { it.fromRegion == bounds.id }
        val incomingTransfers = partition.physicalTransfers.filter { it.toRegion == bounds.id }
        fun boundaryChild(transfer: PhysicalBoundaryTransfer): Int {
            val cx = transfer.crossingX_M.coerceIn(bounds.minX + cellSizeM / 2.0, bounds.maxX - cellSizeM / 2.0)
            val cy = transfer.crossingY_M.coerceIn(bounds.minY + cellSizeM / 2.0, bounds.maxY - cellSizeM / 2.0)
            val x = kotlin.math.round((cx - bounds.minX) / cellSizeM - 0.5).toInt().coerceIn(0, width - 1)
            val y = kotlin.math.round((cy - bounds.minY) / cellSizeM - 0.5).toInt().coerceIn(0, height - 1)
            return y * width + x
        }
        val portChildByTransferId = (outgoingTransfers + incomingTransfers).associate { it.id to boundaryChild(it) }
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
            val anchor = childFor(nearest)
            zoneAnchorByChild[y * width + x] = anchor
            parentCellByAnchor[anchor] = nearest
        }
        // Child cells are source-owned by one L0 parent footprint, with an anchored continuation on its graph route.
        for (parentCell in regionParentCells) {
            val anchor = childFor(parentCell)
            zoneAnchorByChild[anchor] = anchor
            parentCellByAnchor[anchor] = parentCell
            parentToChild[parentCell] = anchor
        }
        (outgoingTransfers + incomingTransfers).forEach { transfer ->
            val port = portChildByTransferId.getValue(transfer.id)
            val parent = if (transfer.fromRegion == bounds.id) transfer.fromCell else transfer.toCell
            val anchor = childFor(parent)
            if (port == anchor || zoneAnchorByChild[port] != port) zoneAnchorByChild[port] = anchor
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
                if (source > 0.0 && weight > 0.0) physicalSourceParentsByChild[childCell] += item.cell
            }
        }

        val unsupportedTransit = (outgoingTransfers + incomingTransfers).firstOrNull { it.intermediateRegions.isNotEmpty() }
        val terminals = linkedSetOf<Int>()
        val expectedByTerminal = linkedMapOf<Int, Double>()
        outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val child = portChildByTransferId.getValue(transfer.id)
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
            val child = portChildByTransferId.getValue(transfer.id)
            imported[child] = (imported[child] ?: 0.0) + transfer.annualVolumeM3
        }

        val receiver = graph.routingReceivers.takeIf { it.size == size * size }?.toIntArray() ?: world.hydrology.downstream
        for (parentCell in regionParentCells) {
            val child = childFor(parentCell)
            val next = receiver[parentCell]
            if ((!world.fields.landMask[parentCell / size][parentCell % size] || next !in receiver.indices ||
                partition.ownership.owner(next) != bounds.id || !world.fields.landMask[next / size][next % size]) &&
                outgoingTransfers.none { it.fromCell == parentCell }) terminals += child
        }
        val expectedTerminalByAnchor = linkedMapOf<Int, Int>()
        for (anchor in zoneAnchorByChild.distinct()) {
            val parentStart = parentCellByAnchor[anchor]
            if (parentStart !in receiver.indices) continue
            var parent = parentStart
            val seen = hashSetOf<Int>()
            while (parent in receiver.indices && seen.add(parent)) {
                val next = receiver[parent]
                if (!world.fields.landMask[parent / size][parent % size] || next !in receiver.indices ||
                    partition.ownership.owner(next) != bounds.id || !world.fields.landMask[next / size][next % size]) {
                    val exit = outgoingTransfers.firstOrNull { it.fromCell == parent }
                    val destination = exit?.let { portChildByTransferId[it.id] }
                        ?: parentToChild[parent].takeIf { it >= 0 && it in terminals }
                    if (destination != null) expectedTerminalByAnchor[anchor] = destination
                    break
                }
                parent = next
            }
        }
        val expectedTerminalByChild = IntArray(count) { child -> expectedTerminalByAnchor[zoneAnchorByChild[child]] ?: -1 }
        if (expectedTerminalByChild.any { it < 0 }) {
            val message = "Authoritative L0 destination is unavailable for one or more L1 catchments"
            val failure = RegionalDrainageResult("UNSATISFIED_CONSTRAINTS", IntArray(count) { -2 }, originalElevation.copyOf(),
                DoubleArray(count), terminals, emptySet(), 0.0, DoubleArray(count), Double.NaN, message)
            return RegionalTerrainResult("UNSATISFIED_CONSTRAINTS", bounds.id, bounds, cellSizeM, width, height,
                parentElevation, originalElevation, originalElevation.copyOf(), precipitation, losses, localRunoff,
                failure, 0, Double.NaN, graphIdentity(graph), message)
        }

        // Embed parent routes only through child cells with the same final parent destination.
        val mandatory = linkedMapOf<Int, Int>()
        val inheritedRiverCells = linkedSetOf<Int>()
        val boundaryPathDestination = IntArray(count) { -1 }
        var conflict: String? = null
        fun connectPath(start: Int, end: Int, destination: Int, label: String) {
            if (start == end) return
            if (expectedTerminalByChild[end] != destination ||
                (expectedTerminalByChild[start] != destination &&
                    (zoneAnchorByChild[start] == start || physicalSourceParentsByChild[start].isNotEmpty()))) {
                conflict = "Boundary connector $label crosses authoritative destination zones"
                return
            }
            val direct = childLine(start, end, width)
            var path = if (direct.all { expectedTerminalByChild[it] == destination }) direct
                else constrainedPath(start, end, width, height, destination, expectedTerminalByChild, originalElevation, terminals)
            if (path == null) {
                val relaxedDestinations = expectedTerminalByChild.copyOf()
                for (cell in relaxedDestinations.indices) {
                    val canHostTransit = cell != zoneAnchorByChild[cell] && physicalSourceParentsByChild[cell].isEmpty() &&
                        localRunoff[cell] == 0.0 && imported[cell] == null &&
                        (boundaryPathDestination[cell] < 0 || boundaryPathDestination[cell] == destination)
                    if (canHostTransit) relaxedDestinations[cell] = destination
                }
                if (expectedTerminalByChild[start] != destination && start != zoneAnchorByChild[start] &&
                    physicalSourceParentsByChild[start].isEmpty() && localRunoff[start] == 0.0) relaxedDestinations[start] = destination
                path = constrainedPath(start, end, width, height, destination, relaxedDestinations, originalElevation, terminals)
                if (path != null) {
                    val routeAnchor = listOf(start, end).map { zoneAnchorByChild[it] }
                        .firstOrNull { expectedTerminalByAnchor[it] == destination }
                    if (routeAnchor == null) {
                        conflict = "No source-owned anchor for boundary connector $label"
                        return
                    }
                    path.forEach { cell ->
                        if (cell != zoneAnchorByChild[cell] && physicalSourceParentsByChild[cell].isEmpty() &&
                            localRunoff[cell] == 0.0 && imported[cell] == null &&
                            (boundaryPathDestination[cell] < 0 || boundaryPathDestination[cell] == destination)) {
                            zoneAnchorByChild[cell] = routeAnchor
                            expectedTerminalByChild[cell] = destination
                            boundaryPathDestination[cell] = destination
                        }
                    }
                }
            }
            if (path == null) {
                conflict = "No destination-preserving path for boundary port $label"
                return
            }
            for ((from, to) in path.asList().zipWithNext()) {
                val existing = mandatory.putIfAbsent(from, to)
                if (existing != null && existing != to && expectedTerminalByChild[existing] != destination)
                    conflict = "Boundary port $label conflicts at L1 cell $from"
            }
        }
        incomingTransfers.sortedBy { it.id }.forEach { transfer ->
            val port = portChildByTransferId.getValue(transfer.id)
            val receiverChild = childFor(transfer.toCell)
            connectPath(port, receiverChild, expectedTerminalByChild[receiverChild], transfer.id)
        }
        outgoingTransfers.sortedBy { it.id }.forEach { transfer ->
            val sourceChild = childFor(transfer.fromCell)
            val port = portChildByTransferId.getValue(transfer.id)
            connectPath(sourceChild, port, expectedTerminalByChild[sourceChild], transfer.id)
        }
        val effectiveFlowByParent = graph.edges.asSequence().filter { it.parentCell != null }
            .groupBy { it.parentCell!! }.mapValues { (_, edges) -> edges.maxOfOrNull { it.annualVolumeM3 } ?: 0.0 }
        for (parentCell in regionParentCells) {
            val fromChild = childFor(parentCell)
            fun markTerminal() {
                if (outgoingTransfers.none { it.fromCell == parentCell }) terminals += fromChild
            }
            if (!world.fields.landMask[parentCell / size][parentCell % size]) {
                markTerminal()
                continue
            }
            val nextParent = receiver[parentCell]
            if (nextParent !in receiver.indices) {
                markTerminal()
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
                markTerminal()
                continue
            }
            val toChild = childFor(nextParent)
            if (fromChild != toChild) {
                val destination = expectedTerminalByChild[fromChild]
                if (destination != expectedTerminalByChild[toChild]) {
                    conflict = "Parent edge $parentCell->$nextParent changes authoritative terminal destination"
                    continue
                }
                val direct = childLine(fromChild, toChild, width)
                val path = if (direct.all { expectedTerminalByChild[it] == destination }) direct
                    else constrainedPath(fromChild, toChild, width, height, destination, expectedTerminalByChild, originalElevation, terminals)
                if (path == null) {
                    conflict = "No destination-preserving child path for parent edge $parentCell->$nextParent"
                    continue
                }
                for (pair in path.asList().zipWithNext()) {
                    val previous = mandatory.putIfAbsent(pair.first, pair.second)
                    if (previous != null && previous != pair.second && expectedTerminalByChild[previous] != destination)
                        conflict = "Incompatible mandatory corridor at L1 cell ${pair.first}"
                    if ((effectiveFlowByParent[parentCell] ?: 0.0) >= config.riverThresholdM3PerYear) {
                        inheritedRiverCells += pair.first
                        inheritedRiverCells += pair.second
                    }
                }
            }
        }
        // A child anchor can represent several consecutive L0 cells that collapse to
        // the same L1 index. Ensure the collapsed anchor still has a receiver.
        for (anchor in zoneAnchorByChild.distinct()) {
            if (anchor in terminals || mandatory.containsKey(anchor)) continue
            var parent = parentCellByAnchor[anchor]
            if (parent !in receiver.indices) continue
            val seen = hashSetOf<Int>()
            var targetChild: Int? = null
            while (parent in receiver.indices && seen.add(parent)) {
                val next = receiver[parent]
                if (!world.fields.landMask[parent / size][parent % size] || next !in receiver.indices ||
                    partition.ownership.owner(next) != bounds.id || !world.fields.landMask[next / size][next % size]) {
                    val transfer = outgoingTransfers.firstOrNull { it.fromCell == parent }
                    targetChild = transfer?.let { portChildByTransferId[it.id] }
                        ?: parentToChild[parent].takeIf { it in terminals }
                    break
                }
                val nextChild = childFor(next)
                if (nextChild != anchor) { targetChild = nextChild; break }
                parent = next
            }
            val target = targetChild ?: continue
            val destination = expectedTerminalByChild[anchor]
            val line = childLine(anchor, target, width)
            val path = if (line.all { expectedTerminalByChild[it] == destination }) line
                else constrainedPath(anchor, target, width, height, destination, expectedTerminalByChild, originalElevation, terminals)
            if (path == null) {
                conflict = "Collapsed L0 receiver chain from anchor $anchor has no destination-preserving L1 path"
                continue
            }
            path.asList().zipWithNext().forEach { (from, to) -> mandatory.putIfAbsent(from, to) }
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
            zoneAnchorByChild, expectedTerminalByChild)
        val flowMeasured = drainage.regionalResidualM3PerYear.isFinite() && drainage.downstream.all { it >= -1 }
        val discrepancy = if (flowMeasured) expectedByTerminal.entries.sumOf { (cell, expected) ->
            kotlin.math.abs(drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 } - expected)
        } else Double.NaN
        val totalIncoming = imported.values.sum()
        val totalOut = terminals.sumOf { drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } }
        val residual = if (flowMeasured) totalIncoming + localRunoff.sum() - totalOut else Double.NaN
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
        val destinationDiagnostic = if (drainage.status == "PASS") null else {
            fun terminal(start: Int): Int? {
                if (start !in drainage.downstream.indices || drainage.downstream.any { it < -1 }) return null
                var at = start; var steps = 0
                while (at in drainage.downstream.indices && steps++ <= count) {
                    val next = drainage.downstream[at]
                    if (next == -1) return at
                    if (next < 0) return null
                    at = next
                }
                return null
            }
            val mismatch = (0 until count).firstOrNull { cell ->
                terminal(cell) != expectedTerminalByChild[cell]
            }
            mismatch?.let { cell ->
                val expectedTerminal = expectedTerminalByChild[cell]
                val actualTerminal = terminal(cell)
                val expectedParents = physicalInventory.filter { item ->
                    partition.ownership.owner(item.cell) == bounds.id && item.precipitationM3PerYear > item.lossesM3PerYear &&
                        expectedTerminalByAnchor[parentToChild[item.cell]] == expectedTerminal
                }.map { it.cell }.toSet()
                val actualParents = physicalInventory.filter { item ->
                    partition.ownership.owner(item.cell) == bounds.id && item.precipitationM3PerYear > item.lossesM3PerYear &&
                        actualTerminal != null && terminal(parentToChild[item.cell]) == actualTerminal
                }.map { it.cell }.toSet()
                var at = cell
                var incompatible: String? = null
                val seen = hashSetOf<Int>()
                while (at in drainage.downstream.indices && seen.add(at)) {
                    val to = drainage.downstream[at]
                    if (to < 0) break
                    if (expectedTerminalByChild[at] != expectedTerminalByChild[to]) { incompatible = "$at->$to"; break }
                    at = to
                }
                "Destination mismatch child=$cell expectedTerminal=$expectedTerminal actualTerminal=$actualTerminal " +
                    "expectedParentSources=${expectedParents.sorted()} actualParentSources=${actualParents.sorted()} " +
                    "unexpectedParentSources=${(actualParents - expectedParents).sorted()} " +
                    "missingParentSources=${(expectedParents - actualParents).sorted()} firstIncompatibleChildEdge=${incompatible ?: "NONE"}"
            }
        }
        val accepted = drainage.status == "PASS" && discrepancy <= 1.0 && kotlin.math.abs(residual) <= 1.0 && sourceDiscrepancy <= 1.0
        val status = when {
            unsupportedTransit != null -> "UNSUPPORTED_TOPOLOGY_EMBEDDING"
            accepted -> "PASS"
            else -> "UNSATISFIED_CONSTRAINTS"
        }
        val message = if (status == "PASS") null else listOfNotNull(drainage.message,
            destinationDiagnostic,
            unsupportedTransit?.let { "Physical transfer ${it.id} crosses intermediate region(s) ${it.intermediateRegions}; spatial transit ports are unsupported" },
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
            regionParentCells.associateWith { parentToChild[it] }, imported.toMap(),
            incomingTransfers.associate { it.id to it.annualVolumeM3 }, expectedTerminalByAnchor.toMap(), fixed.toMap(),
            physicalSourceParentsByChild.indices.filter { physicalSourceParentsByChild[it].isNotEmpty() }
                .associateWith { physicalSourceParentsByChild[it].toSet() },
            (outgoingTransfers.map { it to "OUT" } + incomingTransfers.map { it to "IN" }).map { (transfer, direction) ->
                val port = portChildByTransferId.getValue(transfer.id)
                RegionalPhysicalBoundaryPort(transfer.id, transfer.crossingX_M, transfer.crossingY_M, direction,
                    transfer.annualVolumeM3, transfer.fromCell, transfer.toCell, port,
                    if (direction == "OUT") port else expectedTerminalByChild[port], transfer.intermediateRegions)
            })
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

    private data class PathCell(val cell: Int, val cost: Double, val estimate: Double) : Comparable<PathCell> {
        override fun compareTo(other: PathCell): Int = compareValuesBy(this, other, PathCell::estimate, PathCell::cell)
    }

    /** Deterministic terrain-aware D8 path that cannot cross a different L0 destination zone. */
    internal fun constrainedPath(
        start: Int, end: Int, width: Int, height: Int, destination: Int,
        destinationByChild: IntArray, elevation: DoubleArray, terminals: Set<Int>
    ): IntArray? {
        if (destinationByChild[start] != destination || destinationByChild[end] != destination) return null
        val best = DoubleArray(width * height) { Double.POSITIVE_INFINITY }
        val previous = IntArray(width * height) { -1 }
        val open = PriorityQueue<PathCell>()
        fun heuristic(cell: Int): Double = maxOf(kotlin.math.abs(cell % width - end % width), kotlin.math.abs(cell / width - end / width)).toDouble()
        best[start] = 0.0
        open += PathCell(start, 0.0, heuristic(start))
        while (open.isNotEmpty()) {
            val current = open.remove()
            if (current.cost != best[current.cell]) continue
            if (current.cell == end) break
            val x = current.cell % width; val y = current.cell / width
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx; val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                val next = ny * width + nx
                if (destinationByChild[next] != destination || (next in terminals && next != end)) continue
                val uphill = (elevation[next] - elevation[current.cell]).coerceAtLeast(0.0)
                val terrainPenalty = uphill * 0.05 + kotlin.math.abs(elevation[next] - elevation[current.cell]) * 0.001
                val candidate = current.cost + (if (dx != 0 && dy != 0) kotlin.math.sqrt(2.0) else 1.0) + terrainPenalty
                if (candidate + 1e-12 < best[next]) {
                    best[next] = candidate
                    previous[next] = current.cell
                    open += PathCell(next, candidate, candidate + heuristic(next))
                }
            }
        }
        if (!best[end].isFinite()) return null
        val path = mutableListOf<Int>()
        var at = end
        while (at >= 0) {
            path += at
            if (at == start) break
            at = previous[at]
        }
        if (path.last() != start) return null
        return path.asReversed().toIntArray()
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
