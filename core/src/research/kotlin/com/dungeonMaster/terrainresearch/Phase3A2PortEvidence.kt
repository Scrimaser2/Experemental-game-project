package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

/** Spatial port ledger rows: port identity, connector geometry, measured volume and route validity. */
internal fun ChosenRegionEvidence.appendSpatialPortLedger() {
    result.spatialFlowContract?.ports.orEmpty().distinctBy { it.crossingId }.forEach { port ->
        appendSpatialPortRow(port)
    }
}

private class PortGeometry(
    val regional: RegionalPhysicalBoundaryPort?,
    val child: Int?,
    val destination: Int?,
    val centerX: Double?,
    val centerY: Double?,
    val connectorLength: Double
)

private fun ChosenRegionEvidence.appendSpatialPortRow(port: SpatialBoundaryPort) {
    val geometry = portGeometry(port)
    val destination = geometry.destination
    val actual = result.actualBoundaryFlowByPort[port.crossingId]
    val contributing = contributingSources(port, destination)
    val sources = sourceLabel(port, contributing)
    val coarseStart = geometry.regional?.routingEntryChildCell ?: geometry.child
    val coarsePath = coarsePortPath(port, destination, contributing, coarseStart)
    val finePath = geometry.regional?.adaptiveConnectorPath.orEmpty()
    val path = portPath(finePath, coarseStart, coarsePath)
    val routeValid = coarsePath != "NO_RESOLVED_PATH" && coarsePath != "NOT_MEASURED" && fineRouteValid(port, finePath, coarseStart)
    appendSpatialPortLine(port, geometry, actual, sources, finePath, path, routeValid)
}

private fun portPath(finePath: List<RefinedCellId>, coarseStart: Int?, coarsePath: String): String =
    if (finePath.isNotEmpty()) "fine:${finePath.joinToString(";")};transition:${coarseStart ?: -1};coarse:$coarsePath" else coarsePath

private fun ChosenRegionEvidence.appendSpatialPortLine(
    port: SpatialBoundaryPort,
    geometry: PortGeometry,
    actual: Double?,
    sources: String,
    finePath: List<RefinedCellId>,
    path: String,
    routeValid: Boolean
) {
    val status = if (result.status == "PASS" && actual != null && routeValid) "PASS"
    else if (!routeValid) "FAIL_INVALID_ROUTE_GEOMETRY" else result.status
    outputs.spatialPortLedger.append("$seed,\"${chosen.id}\",${port.parentTransferId},${port.crossingSequenceIndex},${port.crossingId},\"${port.sourceRegion}\",\"${port.destinationRegion}\",${port.xM},${port.yM},${geometry.child ?: -1},${geometry.regional?.routingEntryChildCell ?: geometry.child ?: -1},\"${finePath.joinToString(";")}\",${geometry.centerX ?: "NOT_MEASURED"},${geometry.centerY ?: "NOT_MEASURED"},${geometry.connectorLength},${port.annualVolumeM3PerYear},${actual ?: "NOT_MEASURED"},\"$sources\",${geometry.destination ?: -1},\"$path\",$status\n")
}

private fun ChosenRegionEvidence.portGeometry(port: SpatialBoundaryPort): PortGeometry {
    val regional = result.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId }
    val child = regional?.adjacentChildCell
    val centerX = child?.let { result.bounds.minX + (it % result.width + .5) * result.cellSizeM }
    val centerY = child?.let { result.bounds.minY + (it / result.width + .5) * result.cellSizeM }
    val connectorLength = if (centerX != null && centerY != null) kotlin.math.hypot(centerX - port.xM, centerY - port.yM) else Double.NaN
    return PortGeometry(regional, child, regional?.drainageDestinationChildCell, centerX, centerY, connectorLength)
}

private fun ChosenRegionEvidence.sourceLabel(port: SpatialBoundaryPort, contributing: Map<Int, Collection<Int>>): String =
    if (contributing.isNotEmpty()) contributing.values.flatten().toSortedSet().joinToString(";")
    else if (port.sourceRegion != chosen.id) "UNAVAILABLE_UPSTREAM_SOURCE_PROVENANCE" else "NONE_MEASURED"

private fun ChosenRegionEvidence.downstreamPath(start: Int, target: Int): String {
    if (start !in result.drainage.downstream.indices || result.drainage.downstream.any { it < -1 }) return "NOT_MEASURED"
    val path = mutableListOf<Int>()
    val seen = hashSetOf<Int>()
    var at = start
    while (at in result.drainage.downstream.indices && seen.add(at)) {
        path += at
        if (at == target) return path.joinToString(";")
        val next = result.drainage.downstream[at]
        if (next < 0) break
        at = next
    }
    return "NO_RESOLVED_PATH"
}

private fun ChosenRegionEvidence.contributingSources(port: SpatialBoundaryPort, destination: Int?): Map<Int, Collection<Int>> =
    if (port.sourceRegion == chosen.id && result.status == "PASS" && destination != null) {
        result.physicalSourceParentsByChild.filter { (cell, _) -> reachesDestination(cell, destination) }
    } else emptyMap()

private fun ChosenRegionEvidence.reachesDestination(cell: Int, destination: Int): Boolean {
    var at = cell
    val seen = hashSetOf<Int>()
    while (at in result.drainage.downstream.indices && seen.add(at) && at != destination) {
        val next = result.drainage.downstream[at]
        if (next < 0) break
        at = next
    }
    return at == destination
}

private fun ChosenRegionEvidence.coarsePortPath(
    port: SpatialBoundaryPort,
    destination: Int?,
    contributing: Map<Int, Collection<Int>>,
    coarseStart: Int?
): String = when {
    destination == null -> "NOT_MEASURED"
    port.sourceRegion == chosen.id && contributing.isNotEmpty() -> {
        val representative = contributing.keys.maxWithOrNull(compareBy<Int> {
            result.drainage.accumulationM3PerYear.getOrElse(it) { 0.0 }
        }.thenByDescending { it })!!
        downstreamPath(representative, destination)
    }
    coarseStart != null -> downstreamPath(coarseStart, destination)
    else -> "NOT_MEASURED"
}

private fun ChosenRegionEvidence.fineRouteValid(port: SpatialBoundaryPort, finePath: List<RefinedCellId>, coarseStart: Int?): Boolean =
    finePath.isEmpty() ||
        result.typedAdaptiveConnectorRoutes.any {
            it.crossingId == port.crossingId && it.terminalChildCell == coarseStart && it.vertices.map { vertex -> vertex.id } == finePath
        } ||
        result.adaptiveFlowPaths.any { it.importedTransit && it.coarseTransitionChildCell == coarseStart && it.path == finePath }
