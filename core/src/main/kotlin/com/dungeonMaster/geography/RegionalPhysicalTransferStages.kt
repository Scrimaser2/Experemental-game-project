package com.dungeonMaster.geography

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

internal data class RegionalPhysicalEdgeContribution(
    val from: Int,
    val to: Int,
    val edgeId: String,
    val volume: Double
)

internal data class RegionalGraphPathMeasurements(
    val lakeNetByRegion: MutableMap<Pair<String, RegionId>, Double>,
    val terminalDischargeM3ByRegion: MutableMap<RegionId, Double>,
    val contributions: List<RegionalPhysicalEdgeContribution>
)

/** Measures physical raster paths independently from their regional boundary representation. */
internal object RegionalGraphPathMeasurement {
    fun measure(
        graph: EffectiveHydrologyGraphV1,
        ownership: RegionOwnership,
        regionIds: List<RegionId>,
        initialLakeNetByRegion: MutableMap<Pair<String, RegionId>, Double>,
        size: Int,
        count: Int
    ): RegionalGraphPathMeasurements {
        val terminal = regionIds.associateWith { 0.0 }.toMutableMap()
        val contributions = mutableListOf<RegionalPhysicalEdgeContribution>()
        graph.edges.filter { it.annualVolumeM3 > 0.0 }.sortedBy { it.id }.forEach { edge ->
            require(edge.spatialStatus == "RECONSTRUCTED") { "Unsupported spatial path ${edge.id}: ${edge.spatialStatus}" }
            val path = edge.parentRasterPath
            if (edge.to.startsWith("lake-node:") && path.isNotEmpty()) {
                val lake = edge.to.removePrefix("lake-node:")
                val key = lake to ownership.owner(path.last())
                initialLakeNetByRegion[key] = (initialLakeNetByRegion[key] ?: 0.0) + edge.annualVolumeM3
            }
            if (edge.from.startsWith("lake-node:") && edge.type == "LAKE_OVERFLOW" && path.isNotEmpty()) {
                val key = edge.from.removePrefix("lake-node:") to ownership.owner(path.first())
                initialLakeNetByRegion[key] = (initialLakeNetByRegion[key] ?: 0.0) - edge.annualVolumeM3
            }
            val ocean = edge.to.startsWith("ocean:"); val boundary = edge.to.startsWith("boundary:")
            if (ocean || boundary) {
                val cell = if (ocean) path.getOrNull(path.lastIndex - 1) ?: path.lastOrNull() else path.lastOrNull()
                if (cell != null) terminal[ownership.owner(cell)] = terminal.getValue(ownership.owner(cell)) + edge.annualVolumeM3
            }
            var steps = path.zipWithNext()
            if (ocean && steps.isNotEmpty()) steps = steps.dropLast(1)
            if (boundary) steps = emptyList()
            steps.forEach { (from, to) ->
                require(from in 0 until count && to in 0 until count) { "Spatial path cell outside raster on ${edge.id}" }
                val dx = abs(from % size - to % size); val dy = abs(from / size - to / size)
                require(from != to && dx <= 1 && dy <= 1) { "Non-adjacent physical segment on ${edge.id}: $from->$to" }
                contributions += RegionalPhysicalEdgeContribution(from, to, edge.id, edge.annualVolumeM3)
            }
        }
        return RegionalGraphPathMeasurements(initialLakeNetByRegion, terminal, contributions)
    }
}

/** Aggregates graph path contributions and publishes canonical adjacent raster transfers. */
internal object RegionalPhysicalBoundaryTransferReconstruction {
    fun reconstruct(
        graph: EffectiveHydrologyGraphV1,
        ownership: RegionOwnership,
        contributions: List<RegionalPhysicalEdgeContribution>,
        size: Int,
        spacing: Double,
        regionSizeM: Double,
        worldExtentM: Double
    ): List<PhysicalBoundaryTransfer> {
        val edgeVolumes = contributions.groupBy { it.from to it.to }.mapValues { (_, values) ->
            values.sortedBy { it.edgeId }.fold(0.0) { sum, contribution -> sum + contribution.volume }
        }
        val transfers = edgeVolumes.entries.mapNotNull { (edge, volume) ->
            val fromRegion = ownership.owner(edge.first); val toRegion = ownership.owner(edge.second)
            if (fromRegion == toRegion) null else {
                val crossing = ConservativeRegionPartitioner.canonicalCrossing(
                    edge.first, edge.second, size, spacing, regionSizeM, worldExtentM, fromRegion, toRegion
                )
                PhysicalBoundaryTransfer("raster:${edge.first}:${edge.second}", edge.first, edge.second,
                    fromRegion, toRegion, volume, crossing.x, crossing.y, crossing.intermediateRegions, crossing.crossings)
            }
        }.sortedBy { it.id }
        val validation = ConservativeRegionPartitioner.validatePhysicalTransfers(graph, ownership, transfers)
        require(validation.valid) { validation.issues.joinToString { "${it.code}:${it.subject}:${it.detail}" } }
        return transfers
    }
}

/** Computes the established ordered geometric crossings for one adjacent parent-cell route. */
internal object CanonicalBoundaryCrossingGeometry {
    fun compute(
        from: Int,
        to: Int,
        size: Int,
        spacing: Double,
        regionSizeM: Double,
        worldExtentM: Double,
        fromRegion: RegionId,
        toRegion: RegionId
    ): ConservativeRegionPartitioner.BoundaryGeometry {
        val x0 = (from % size) * spacing; val y0 = (from / size) * spacing
        val x1 = (to % size) * spacing; val y1 = (to / size) * spacing
        val events = mutableListOf<Double>()
        if (x1 != x0) for (k in 1..ceil(worldExtentM / regionSizeM).toInt()) {
            val t = (k * regionSizeM - x0) / (x1 - x0)
            if (t > 1e-10 && t <= 1.0 + 1e-10) events += t.coerceAtMost(1.0)
        }
        if (y1 != y0) for (k in 1..ceil(worldExtentM / regionSizeM).toInt()) {
            val t = (k * regionSizeM - y0) / (y1 - y0)
            if (t > 1e-10 && t <= 1.0 + 1e-10) events += t.coerceAtMost(1.0)
        }
        val ordered = events.sorted().fold(mutableListOf<Double>()) { acc, t ->
            if (acc.isEmpty() || kotlin.math.abs(acc.last() - t) > 1e-9) acc += t
            acc
        }
        fun regionAt(t: Double): RegionId {
            val x = (x0 + t * (x1 - x0)).coerceIn(0.0, worldExtentM)
            val y = (y0 + t * (y1 - y0)).coerceIn(0.0, worldExtentM)
            val maxRegion = ceil(worldExtentM / regionSizeM).toInt() - 1
            val rx = if (x >= worldExtentM - 1e-9) maxRegion else floor(x / regionSizeM).toInt()
            val ry = if (y >= worldExtentM - 1e-9) maxRegion else floor(y / regionSizeM).toInt()
            return RegionId(rx, ry)
        }
        val crossings = ordered.mapIndexedNotNull { index, t ->
            val before = if (index == 0) fromRegion else regionAt((ordered[index - 1] + t) / 2.0)
            val after = if (t >= 1.0 - 1e-9) toRegion
                else regionAt((t + ordered.getOrElse(index + 1) { 1.0 }) / 2.0)
            if (before == after) null else PhysicalBoundaryCrossing(
                (x0 + t * (x1 - x0)).coerceIn(0.0, worldExtentM),
                (y0 + t * (y1 - y0)).coerceIn(0.0, worldExtentM), before, after)
        }
        val first = crossings.firstOrNull()
            ?: error("No physical boundary intersection for raster transfer $from->$to ($fromRegion->$toRegion)")
        val intermediate = crossings.map { it.toRegion }.filter { it != fromRegion && it != toRegion }.distinct()
        return ConservativeRegionPartitioner.BoundaryGeometry(first.crossingX_M, first.crossingY_M, intermediate, crossings)
    }
}
