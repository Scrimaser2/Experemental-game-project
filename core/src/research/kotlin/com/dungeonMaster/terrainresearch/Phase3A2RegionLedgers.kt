package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

/** Owned-water ledger row combining ownership and spatial boundary accounting. */
internal fun ChosenRegionEvidence.appendWaterLedger() {
    val ownershipIn = contract.physicalBoundaryConstraints.filter { it.toRegion == chosen.id }.sumOf { it.annualVolumeM3 }
    val ownershipOut = contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id }.sumOf { it.annualVolumeM3 }
    val spatialPortsForLedger = result.spatialFlowContract?.ports.orEmpty()
    val spatialIn = spatialPortsForLedger.filter { it.destinationRegion == chosen.id }.sumOf { it.annualVolumeM3PerYear }
    val spatialOut = spatialPortsForLedger.filter { it.sourceRegion == chosen.id }.sumOf { it.annualVolumeM3PerYear }
    val transitIn = result.spatialFlowContract?.transitSegments.orEmpty().sumOf { it.annualVolumeM3PerYear }
    val transitOut = transitIn
    val oceanDischarge = graph.edges.filter { it.type == "OCEAN_DISCHARGE" && it.parentCell != null &&
        partition.ownership.owner(it.parentCell!!) == chosen.id }.sumOf { it.annualVolumeM3 }
    val worldDischarge = graph.edges.filter { it.type == "WORLD_BOUNDARY_DISCHARGE" && it.parentCell != null &&
        partition.ownership.owner(it.parentCell!!) == chosen.id }.sumOf { it.annualVolumeM3 }
    val totalTerminalFlow = if (result.drainage.regionalResidualM3PerYear.isFinite())
        result.drainage.terminalCells.sumOf { result.drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } } else Double.NaN
    val otherTerminal = totalTerminalFlow - spatialOut - oceanDischarge - worldDischarge
    val reconstructedOwnership = runoff + ownershipIn + transitIn - ownershipOut - transitOut - oceanDischarge - worldDischarge - otherTerminal
    val reconstructedSpatial = runoff + spatialIn - spatialOut - oceanDischarge - worldDischarge - otherTerminal
    outputs.water.append("$seed,\"${chosen.id}\",${result.status},${result.precipitationM3PerYear.sum()},${result.lossesM3PerYear.sum()},$runoff,$ownershipIn,$ownershipOut,$spatialIn,$spatialOut,$transitIn,$transitOut,$oceanDischarge,$worldDischarge,$otherTerminal,$reconstructedOwnership,$reconstructedSpatial,$residual,${result.boundaryVolumeDiscrepancyM3PerYear},1.0\n")
}

/** Physical boundary-port validation rows, one per inherited contract edge. */
internal fun ChosenRegionEvidence.appendPorts() {
    contract.physicalBoundaryConstraints.sortedBy { it.id }.forEach { edge ->
        appendPortRow(edge)
    }
}

private fun ChosenRegionEvidence.appendPortRow(edge: PhysicalBoundaryTransfer) {
    val kind = if (edge.annualVolumeM3 >= world.hydrology.riverThreshold) "INHERITED_RIVER" else "DIFFUSE"
    val parentCell = if (edge.fromRegion == chosen.id) edge.fromCell else edge.toCell
    val port = result.physicalBoundaryPorts.firstOrNull { it.transferId == edge.id }
    val child = port?.adjacentChildCell ?: result.parentCellToChild[parentCell]
    val incomingPort = edge.toRegion == chosen.id
    val actual: Any = measuredPortVolume(edge, child, incomingPort)
    val portDiscrepancy: Any = if (actual is Double) kotlin.math.abs(edge.annualVolumeM3 - actual) else "NOT_MEASURED"
    val direction = if (incomingPort) "IN" else "OUT"
    outputs.ports.append("$seed,\"${chosen.id}\",${edge.id},\"${edge.fromRegion}\",\"${edge.toRegion}\",$direction,${edge.fromCell},${edge.toCell},${edge.crossingX_M},${edge.crossingY_M},${port?.adjacentChildCell ?: -1},${port?.drainageDestinationChildCell ?: -1},${edge.annualVolumeM3},$actual,$portDiscrepancy,$kind\n")
}

private fun ChosenRegionEvidence.measuredPortVolume(edge: PhysicalBoundaryTransfer, child: Int?, incomingPort: Boolean): Any {
    if (incomingPort) return result.importedBoundaryFlowByTransfer[edge.id] ?: 0.0
    val flowMeasured = result.drainage.regionalResidualM3PerYear.isFinite() && result.drainage.downstream.all { it >= -1 }
    return if (flowMeasured) child?.let { result.actualBoundaryFlowByChild[it] } ?: 0.0 else "NOT_MEASURED"
}

/** Grouped incoming injection checks keyed by receiving child cell. */
internal fun ChosenRegionEvidence.appendIncomingGroups() {
    contract.physicalBoundaryConstraints.filter { it.toRegion == chosen.id }
        .groupBy { result.physicalBoundaryPorts.firstOrNull { port -> port.transferId == it.id }?.adjacentChildCell ?: -1 }
        .toSortedMap().forEach { (child, transfers) ->
            val expected = transfers.sumOf { it.annualVolumeM3 }
            val injected = result.importedBoundaryFlowByChild[child] ?: 0.0
            val parents = transfers.map { it.toCell }.distinct().sorted().joinToString(";")
            outputs.incomingGroups.append("$seed,\"${chosen.id}\",\"$parents\",$child,$expected,$injected,${kotlin.math.abs(expected - injected)}\n")
        }
}

/** Diagonal transit geometry classification for each inherited transfer. */
internal fun ChosenRegionEvidence.appendTransitAudit() {
    contract.physicalBoundaryConstraints.sortedBy { it.id }.forEach { transfer ->
        val sequence = transfer.crossings.joinToString(";") { crossing ->
            "${crossing.crossingX_M}:${crossing.crossingY_M}:${crossing.fromRegion}>${crossing.toRegion}"
        }
        val geometryStatus = when {
            transfer.intermediateRegions.isNotEmpty() -> "UNSUPPORTED_INTERMEDIATE_TRANSIT"
            transfer.crossings.size == 1 && transfer.fromRegion.x != transfer.toRegion.x &&
                transfer.fromRegion.y != transfer.toRegion.y -> "EXACT_CORNER_CROSSING"
            else -> "DIRECT_BOUNDARY_CROSSING"
        }
        outputs.transitAudit.append("$seed,${transfer.id},\"${transfer.fromRegion}\",\"${transfer.toRegion}\",\"${transfer.intermediateRegions.joinToString(";")}\",\"$sequence\",$geometryStatus,${transfer.annualVolumeM3}\n")
    }
}
