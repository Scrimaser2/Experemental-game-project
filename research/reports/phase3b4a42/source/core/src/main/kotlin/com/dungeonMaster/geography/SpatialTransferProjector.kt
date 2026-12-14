package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

/** One physical side of an authoritative parent raster edge. Ownership edges remain accounting-only. */
data class SpatialBoundaryPort(
    val parentTransferId: String,
    val crossingSequenceIndex: Int,
    val crossingId: String,
    val xM: Double,
    val yM: Double,
    val sourceRegion: RegionId,
    val destinationRegion: RegionId,
    val annualVolumeM3PerYear: Double,
    val parentFromCell: Int,
    val parentToCell: Int,
    val parentDrainageDestination: Int
)

data class RegionalTransitSegment(
    val parentTransferId: String,
    val fromPortId: String,
    val toPortId: String,
    val region: RegionId,
    val annualVolumeM3PerYear: Double,
    val parentDrainageDestination: Int
)

data class RegionalSpatialFlowContract(
    val region: RegionId,
    val ports: List<SpatialBoundaryPort>,
    val transitSegments: List<RegionalTransitSegment>,
    val ownershipTransfers: List<PhysicalBoundaryTransfer>
)

data class SpatialPortCellConflict(val rasterCell: Int, val crossingIds: List<String>)

/** Deterministic projection; never creates a second active transfer for an ownership edge. */
object SpatialTransferProjector {
    /** Assign distinct boundary-adjacent raster cells to physical outgoing crossings when a snap collides. */
    fun assignDistinctBoundaryCells(
        ports: List<SpatialBoundaryPort>, bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int,
        excludedCells: Set<Int> = emptySet(), maximumDistanceInCells: Double = 1.5
    ): Map<String, Int>? {
        if (ports.isEmpty()) return emptyMap()
        val candidates = ports.sortedBy { it.crossingId }.associate { port ->
            port.crossingId to boundaryCellCandidates(port, bounds, width, height, cellSizeM, excludedCells, maximumDistanceInCells)
        }
        if (candidates.values.any { it.isEmpty() }) return null
        val cellOwner = mutableMapOf<Int, String>()
        fun claim(id: String, seen: MutableSet<Int>): Boolean {
            for (cell in candidates.getValue(id)) {
                if (!seen.add(cell)) continue
                val previous = cellOwner[cell]
                if (previous == null || claim(previous, seen)) { cellOwner[cell] = id; return true }
            }
            return false
        }
        for (id in candidates.keys) if (!claim(id, mutableSetOf())) return null
        return cellOwner.entries.associate { it.value to it.key }
    }

    fun boundaryCellCandidates(port: SpatialBoundaryPort, bounds: OwnedRegionBounds, width: Int, height: Int,
                               cellSizeM: Int, excludedCells: Set<Int> = emptySet(),
                               maximumDistanceInCells: Double = 1.5): List<Int> {
        require(maximumDistanceInCells.isFinite() && maximumDistanceInCells > 0.0)
        val sideAllowance = cellSizeM * maximumDistanceInCells
        val px = port.xM.coerceIn(bounds.minX, bounds.maxX)
        val py = port.yM.coerceIn(bounds.minY, bounds.maxY)
        val sides = buildList {
            if (kotlin.math.abs(px - bounds.minX) <= sideAllowance) add("L")
            if (kotlin.math.abs(px - bounds.maxX) <= sideAllowance) add("R")
            if (kotlin.math.abs(py - bounds.minY) <= sideAllowance) add("B")
            if (kotlin.math.abs(py - bounds.maxY) <= sideAllowance) add("T")
        }
        return (0 until width * height).filter { cell ->
            val x = cell % width; val y = cell / width
            val nearSide = sides.any { side -> when (side) {
                "L" -> x <= 1; "R" -> x >= width - 2; "B" -> y <= 1; else -> y >= height - 2
            } }
            val cx = bounds.minX + (x + .5) * cellSizeM
            val cy = bounds.minY + (y + .5) * cellSizeM
            nearSide && cell !in excludedCells && kotlin.math.hypot(cx - px, cy - py) <= sideAllowance
        }.sortedWith(compareBy<Int> {
            val cx = bounds.minX + (it % width + .5) * cellSizeM
            val cy = bounds.minY + (it / width + .5) * cellSizeM
            kotlin.math.hypot(cx - px, cy - py)
        }.thenBy { it })
    }

    fun project(partition: RegionalPartitionResult, regionOrder: List<RegionId> = emptyList()): Map<RegionId, RegionalSpatialFlowContract> =
        project(partition.physicalTransfers, regionOrder)

    fun project(transfers: List<PhysicalBoundaryTransfer>, regionOrder: List<RegionId> = emptyList()): Map<RegionId, RegionalSpatialFlowContract> {
        require(transfers.map { it.id }.distinct().size == transfers.size) { "Duplicate ownership transfer ID" }
        val involved = transfers.flatMap { listOf(it.fromRegion, it.toRegion) + it.intermediateRegions }
            .plus(transfers.flatMap { it.crossings.flatMap { c -> listOf(c.fromRegion, c.toRegion) } }).toSet()
        val orderedRegions = (regionOrder.filter { it in involved } + (involved - regionOrder.toSet()).sorted()).distinct()
        val ports = mutableMapOf<RegionId, MutableList<SpatialBoundaryPort>>()
        val segments = mutableMapOf<RegionId, MutableList<RegionalTransitSegment>>()
        val ownership = transfers.associateBy { it.id }
        transfers.sortedBy { it.id }.forEach { transfer ->
            val crossings = transfer.crossings.ifEmpty {
                listOf(PhysicalBoundaryCrossing(transfer.crossingX_M, transfer.crossingY_M, transfer.fromRegion, transfer.toRegion))
            }
            require(crossings.isNotEmpty()) { "Transfer ${transfer.id} has no crossings" }
            require(transfer.annualVolumeM3.isFinite() && transfer.annualVolumeM3 >= 0.0) { "Invalid annual volume for ${transfer.id}" }
            require(crossings.first().fromRegion == transfer.fromRegion && crossings.last().toRegion == transfer.toRegion) {
                "Crossing sequence endpoints disagree with ownership transfer ${transfer.id}"
            }
            crossings.forEachIndexed { index, crossing ->
                require(crossing.crossingX_M.isFinite() && crossing.crossingY_M.isFinite()) {
                    "Non-finite crossing coordinate for ${transfer.id} at $index"
                }
                if (index > 0) require(crossings[index - 1].toRegion == crossing.fromRegion) {
                    "Incorrect crossing sequence for ${transfer.id} at $index"
                }
                val id = "${transfer.id}#crossing:$index"
                val port = SpatialBoundaryPort(transfer.id, index, id, crossing.crossingX_M, crossing.crossingY_M,
                    crossing.fromRegion, crossing.toRegion, transfer.annualVolumeM3, transfer.fromCell, transfer.toCell, transfer.toCell)
                ports.getOrPut(crossing.fromRegion) { mutableListOf() } += port
                ports.getOrPut(crossing.toRegion) { mutableListOf() } += port
                if (index > 0) {
                    val previous = crossings[index - 1]
                    val region = crossing.fromRegion
                    segments.getOrPut(region) { mutableListOf() } += RegionalTransitSegment(transfer.id,
                        "${transfer.id}#crossing:${index - 1}", id, region, transfer.annualVolumeM3, transfer.toCell)
                }
            }
            val projectedIntermediate = crossings.map { it.toRegion }
                .dropLast(1).filter { it != transfer.fromRegion && it != transfer.toRegion }.distinct()
            require(projectedIntermediate == transfer.intermediateRegions) {
                "Intermediate-region list disagrees with physical crossings for ${transfer.id}"
            }
        }
        return orderedRegions.associateWith { region ->
            RegionalSpatialFlowContract(region,
                ports[region].orEmpty().sortedWith(compareBy({ it.parentTransferId }, { it.crossingSequenceIndex })),
                segments[region].orEmpty().sortedBy { it.parentTransferId },
                ownership.values.filter { it.fromRegion == region || it.toRegion == region }.sortedBy { it.id })
        }
    }

    /** A raster terminal cannot claim separate physical port volumes as if each were independently resolved. */
    fun validateDistinctOutgoingPortCells(assignments: List<Pair<SpatialBoundaryPort, Int>>): List<SpatialPortCellConflict> =
        assignments.groupBy { it.second }.mapNotNull { (cell, rows) ->
            val ids = rows.map { it.first.crossingId }.distinct().sorted()
            if (ids.size > 1) SpatialPortCellConflict(cell, ids) else null
        }.sortedBy { it.rasterCell }

    fun canonicalHash(contracts: Map<RegionId, RegionalSpatialFlowContract>): String {
        val payload = buildString {
            contracts.toSortedMap().forEach { (region, contract) ->
                append("R|$region\n")
                contract.ports.sortedWith(compareBy({ it.parentTransferId }, { it.crossingSequenceIndex })).forEach { p ->
                    append("P|${p.parentTransferId}|${p.crossingSequenceIndex}|${p.crossingId}|${p.xM.toBits()}|${p.yM.toBits()}|${p.sourceRegion}|${p.destinationRegion}|${p.annualVolumeM3PerYear.toBits()}|${p.parentFromCell}|${p.parentToCell}|${p.parentDrainageDestination}\n")
                }
                contract.transitSegments.sortedBy { it.parentTransferId }.forEach { s ->
                    append("T|${s.parentTransferId}|${s.fromPortId}|${s.toPortId}|${s.region}|${s.annualVolumeM3PerYear.toBits()}|${s.parentDrainageDestination}\n")
                }
                contract.ownershipTransfers.sortedBy { it.id }.forEach { t ->
                    append("O|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n")
                }
            }
        }
        return java.security.MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
