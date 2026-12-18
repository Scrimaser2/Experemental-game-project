package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalPhysicalBoundaryPort
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.geography.SpatialBoundaryPort

/** Cross-region elevation and connector-geometry validation rows. */
internal class ReplayCrossElevationExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val crossingPorts: List<SpatialBoundaryPort>,
    private val results: Map<com.dungeonMaster.geography.RegionId, RegionalTerrainResult>,
    private val artifacts: ReplayArtifacts
) {
    fun export() {
        crossingPorts.forEach { port -> exportPort(port) }
    }

    private fun exportPort(port: SpatialBoundaryPort) {
        val upstream = results[port.sourceRegion] ?: return
        val downstream = results[port.destinationRegion] ?: return
        val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return
        val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return
        val upOriginal = sample(upstream, upstream.originalElevationM, port.xM, port.yM)
        val downOriginal = sample(downstream, downstream.originalElevationM, port.xM, port.yM)
        val sharedElevation = upstream.sharedBoundaryElevationByCrossing[port.crossingId]
        val upConditioned = sharedElevation ?: sample(upstream, upstream.conditionedElevationM, port.xM, port.yM)
        val downConditioned = downstream.sharedBoundaryElevationByCrossing[port.crossingId]
            ?: sample(downstream, downstream.conditionedElevationM, port.xM, port.yM)
        val delta = kotlin.math.abs(upConditioned - downConditioned)
        val upCenter = sample(upstream, upstream.conditionedElevationM,
            upstream.bounds.minX + (upPort.adjacentChildCell % upstream.width + .5) * upstream.cellSizeM,
            upstream.bounds.minY + (upPort.adjacentChildCell / upstream.width + .5) * upstream.cellSizeM)
        val downEntry = downstream.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
            ?.vertices?.firstOrNull()?.conditionedElevationM ?: sample(downstream, downstream.conditionedElevationM,
            downstream.bounds.minX + (downPort.routingEntryChildCell % downstream.width + .5) * downstream.cellSizeM,
            downstream.bounds.minY + (downPort.routingEntryChildCell / downstream.width + .5) * downstream.cellSizeM)
        val geometry = if (geometryValid(upstream, upPort, port) && geometryValid(downstream, downPort, port)) "PASS" else "FAIL"
        val status = qualificationStatus(ElevationStatusInput(upstream.status, downstream.status, sharedElevation,
            upCenter, downEntry, delta, upOriginal, downOriginal, geometry))
        artifacts.crossElevationRows += listOf(seedContext.seed, transferId, port.crossingId, port.xM, port.yM,
            port.sourceRegion, port.destinationRegion, upOriginal, downOriginal, upConditioned, downConditioned,
            profile(upstream, upPort.adjacentChildCell, upstream.conditionedElevationM, port),
            profile(downstream, downPort.adjacentChildCell, downstream.conditionedElevationM, port), delta,
            "UPSTREAM_TO_DOWNSTREAM", upConditioned - upOriginal, downConditioned - downOriginal,
            geometry, status).joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private data class ElevationStatusInput(
        val upstreamStatus: String,
        val downstreamStatus: String,
        val sharedElevation: Double?,
        val upCenter: Double,
        val downEntry: Double,
        val delta: Double,
        val upOriginal: Double,
        val downOriginal: Double,
        val geometry: String
    )

    private fun qualificationStatus(input: ElevationStatusInput): String =
        if (input.upstreamStatus == "PASS" && input.downstreamStatus == "PASS" &&
            input.sharedElevation != null && input.upCenter + 1e-9 >= input.sharedElevation &&
            input.downEntry <= input.sharedElevation + 1e-9 && input.delta <= .01 &&
            kotlin.math.abs(input.sharedElevation - input.upOriginal) <= 100.0 &&
            kotlin.math.abs(input.sharedElevation - input.downOriginal) <= 100.0 && input.geometry == "PASS") "PASS" else "FAIL"

    private fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
        val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
        val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
        val x0 = gx.toInt(); val y0 = gy.toInt()
        val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
        val fx = gx - x0; val fy = gy - y0
        val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
        val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
    }

    private fun profile(
        result: RegionalTerrainResult,
        portCell: Int,
        values: DoubleArray,
        port: SpatialBoundaryPort
    ): String {
        val typed = result.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
        if (typed != null && values === result.conditionedElevationM) return buildString {
            append("${typed.crossingX_M}:${typed.crossingY_M}:${result.sharedBoundaryElevationByCrossing[port.crossingId] ?: typed.crossingConditionedElevationM}")
            typed.vertices.forEach { append(";${it.xM}:${it.yM}:${it.conditionedElevationM}") }
            append(";terminal:${typed.terminalChildCell}:${result.conditionedElevationM[typed.terminalChildCell]}")
        }
        val cx = result.bounds.minX + (portCell % result.width + .5) * result.cellSizeM
        val cy = result.bounds.minY + (portCell / result.width + .5) * result.cellSizeM
        return "${result.sharedBoundaryElevationByCrossing[port.crossingId] ?: sample(result, values, port.xM, port.yM)};${sample(result, values, cx, cy)}"
    }

    private fun geometryValid(
        result: RegionalTerrainResult,
        sidePort: RegionalPhysicalBoundaryPort,
        port: SpatialBoundaryPort
    ): Boolean {
        val inside = port.xM >= result.bounds.minX && port.xM <= result.bounds.maxX &&
            port.yM >= result.bounds.minY && port.yM <= result.bounds.maxY &&
            sidePort.adjacentChildCell in 0 until result.width * result.height
        val finePathValid = sidePort.adaptiveConnectorPath.all { cell ->
            result.adaptiveRefinementPatches.any { patch -> patch.nodes.any { it.id == cell } } ||
                result.typedAdaptiveConnectorRoutes.any { route -> route.vertices.any { it.id == cell } }
        }
        return inside && finePathValid && sidePort.crossingX_M == port.xM && sidePort.crossingY_M == port.yM
    }
}
