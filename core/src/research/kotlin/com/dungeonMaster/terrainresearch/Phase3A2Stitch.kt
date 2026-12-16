package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** Adjacent-region stitching: cross-region elevation evidence and the combined river render. */
internal fun ChosenRegionEvidence.stitchAdjacent() {
    val stitch = replay.stitch
    val first = stitch.firstForStitch
    if (first == null) {
        stitch.firstForStitch = result
        stitch.firstTributaryCells = researchTributaries()
        return
    }
    val pairedResults = listOf(first, result)
    appendCrossRegionElevation(pairedResults)
    val ordered = pairedResults.sortedBy { it.region }
    val orderedTributaries = if (ordered.first().region == first.region)
        listOf(stitch.firstTributaryCells, researchTributaries()) else listOf(researchTributaries(), stitch.firstTributaryCells)
    Phase3A2Rendering.renderStitched(
        ordered[0], orderedTributaries[0], ordered[1], orderedTributaries[1],
        stitch.firstRiverThreshold, File(replay.out, "diagnostics/final/seed-$seed-adjacent-regions-connected-rivers.png")
    )
}

private fun ChosenRegionEvidence.researchTributaries(): Set<Int> =
    riverMetrics[world.hydrology.riverThreshold / 10.0]?.newTributaryCellIds.orEmpty()

private fun ChosenRegionEvidence.appendCrossRegionElevation(pairedResults: List<RegionalTerrainResult>) {
    val contractsByRegion = pairedResults.associateBy { it.region }
    val crossingPairs = pairedResults.flatMap { it.spatialFlowContract?.ports.orEmpty() }
        .distinctBy { it.crossingId }.sortedBy { it.crossingId }
    crossingPairs.forEach { port ->
        val upstream = contractsByRegion[port.sourceRegion] ?: return@forEach
        val downstream = contractsByRegion[port.destinationRegion] ?: return@forEach
        val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
        val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
        appendCrossRegionRow(upstream, downstream, upPort, downPort, port)
    }
}

private fun ChosenRegionEvidence.appendCrossRegionRow(
    upstream: RegionalTerrainResult,
    downstream: RegionalTerrainResult,
    upPort: RegionalPhysicalBoundaryPort,
    downPort: RegionalPhysicalBoundaryPort,
    port: SpatialBoundaryPort
) {
    val upOriginal = replay.sample(upstream, upstream.originalElevationM, port.xM, port.yM)
    val downOriginal = replay.sample(downstream, downstream.originalElevationM, port.xM, port.yM)
    val shared = upstream.sharedBoundaryElevationByCrossing[port.crossingId]
    val upConditioned = shared ?: replay.sample(upstream, upstream.conditionedElevationM, port.xM, port.yM)
    val downConditioned = downstream.sharedBoundaryElevationByCrossing[port.crossingId]
        ?: replay.sample(downstream, downstream.conditionedElevationM, port.xM, port.yM)
    val discontinuity = kotlin.math.abs(downConditioned - upConditioned)
    val upstreamCenter = replay.sample(
        upstream, upstream.conditionedElevationM,
        upstream.bounds.minX + (upPort.adjacentChildCell % upstream.width + .5) * upstream.cellSizeM,
        upstream.bounds.minY + (upPort.adjacentChildCell / upstream.width + .5) * upstream.cellSizeM
    )
    val downstreamEntry = downstream.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
        ?.vertices?.firstOrNull()?.conditionedElevationM ?: replay.sample(
        downstream, downstream.conditionedElevationM,
        downstream.bounds.minX + (downPort.routingEntryChildCell % downstream.width + .5) * downstream.cellSizeM,
        downstream.bounds.minY + (downPort.routingEntryChildCell / downstream.width + .5) * downstream.cellSizeM
    )
    val condition = if (upstream.status == "PASS" && downstream.status == "PASS" && shared != null &&
        upstreamCenter >= shared && downstreamEntry <= shared && discontinuity <= .01 &&
        kotlin.math.abs(shared - upOriginal) <= 100.0 && kotlin.math.abs(shared - downOriginal) <= 100.0
    ) "PASS" else "FAIL"
    outputs.crossRegionElevation.append("$seed,${port.crossingId},${port.xM},${port.yM},\"${port.sourceRegion}\",\"${port.destinationRegion}\",$upOriginal,$downOriginal,$upConditioned,$downConditioned,\"${connectorProfile(upstream, upPort.adjacentChildCell, upstream.conditionedElevationM, port)}\",\"${connectorProfile(downstream, downPort.adjacentChildCell, downstream.conditionedElevationM, port)}\",$discontinuity,UPSTREAM_TO_DOWNSTREAM,${upConditioned - upOriginal},${downConditioned - downOriginal},$condition\n")
}

private fun ChosenRegionEvidence.connectorProfile(
    region: RegionalTerrainResult,
    portCell: Int,
    values: DoubleArray,
    port: SpatialBoundaryPort
): String {
    val typed = region.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
    if (typed != null && values === region.conditionedElevationM) return buildString {
        append("${typed.crossingX_M}:${typed.crossingY_M}:${region.sharedBoundaryElevationByCrossing[port.crossingId] ?: typed.crossingConditionedElevationM}")
        typed.vertices.forEach { append(";${it.xM}:${it.yM}:${it.conditionedElevationM}") }
        append(";terminal:${typed.terminalChildCell}:${region.conditionedElevationM[typed.terminalChildCell]}")
    }
    val cx = region.bounds.minX + (portCell % region.width + .5) * region.cellSizeM
    val cy = region.bounds.minY + (portCell / region.width + .5) * region.cellSizeM
    return "${region.sharedBoundaryElevationByCrossing[port.crossingId] ?: replay.sample(region, values, port.xM, port.yM)};${replay.sample(region, values, cx, cy)}"
}
