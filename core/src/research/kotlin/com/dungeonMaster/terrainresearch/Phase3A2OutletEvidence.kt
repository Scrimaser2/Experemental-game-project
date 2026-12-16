package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

/** Outgoing source provenance: expected vs actual parent sources feeding each outgoing port. */
internal fun ChosenRegionEvidence.appendOutletSources() {
    for (transfer in contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id }.sortedBy { it.id }) {
        val outPort = result.physicalBoundaryPorts.firstOrNull { it.transferId == transfer.id && it.direction == "OUT" }
        val portChild = outPort?.adjacentChildCell ?: result.parentCellToChild[transfer.fromCell] ?: -1
        val expectedFlow = transfer.annualVolumeM3
        val actualFlow = outPort?.let { result.actualBoundaryFlowByPort[it.crossingId] }
            ?: result.actualBoundaryFlowByChild[portChild]
        val topologyResolved = result.drainage.downstream.all { it >= -1 }
        val measured = result.status == "PASS" && result.drainage.regionalResidualM3PerYear.isFinite() &&
            topologyResolved && actualFlow?.isFinite() == true
        val localSources = contract.physicalTermsByParentCell.filter { it.netRunoffM3PerYear > 0.0 }
        val expectedSources = expectedOutletSources(localSources, portChild)
        val actualSources = actualOutletSources(localSources, portChild, topologyResolved)
        val missing = expectedSources - actualSources
        val traceStatus = when {
            measured -> "FLOW_AND_TOPOLOGY_MEASURED"
            topologyResolved -> "TOPOLOGY_ONLY_FLOW_NOT_MEASURED"
            else -> "NOT_MEASURED_SOLVER_ABORTED"
        }
        outputs.outletSources.append("$seed,\"${chosen.id}\",${transfer.id},$expectedFlow,${actualFlow ?: "NOT_MEASURED"},${csvSet(expectedSources)},${csvSet(actualSources)},${csvSet(actualSources - expectedSources)},${csvSet(missing)},${firstIncompatible(missing).ifEmpty { "NONE" }},$traceStatus,\"${localContributions(localSources, actualSources)}\",\"${importedContributions(portChild, topologyResolved)}\",\"${transfer.toRegion}:${transfer.toCell}\",${actualFlow ?: "NOT_MEASURED"}\n")
    }
}

private fun ChosenRegionEvidence.terminal(start: Int, topologyResolved: Boolean): Int? {
    if (!topologyResolved || start !in result.drainage.downstream.indices) return null
    var at = start
    var steps = 0
    while (at in result.drainage.downstream.indices && steps++ <= result.drainage.downstream.size) {
        val next = result.drainage.downstream[at]
        if (next == -1) return at
        if (next < 0) return null
        at = next
    }
    return null
}

private fun ChosenRegionEvidence.expectedOutletSources(localSources: List<RegionalCellPhysicalTerms>, portChild: Int): Set<Int> =
    localSources.filter { source ->
        val anchor = result.parentCellToChild[source.parentCell] ?: return@filter false
        result.authoritativeDestinationByAnchor[anchor] == portChild
    }.map { it.parentCell }.toSet()

private fun ChosenRegionEvidence.actualOutletSources(localSources: List<RegionalCellPhysicalTerms>, portChild: Int, topologyResolved: Boolean): Set<Int> =
    localSources.filter { source ->
        val anchor = result.parentCellToChild[source.parentCell]
        anchor != null && terminal(anchor, topologyResolved) == portChild
    }.map { it.parentCell }.toSet()

private fun ChosenRegionEvidence.firstIncompatible(missing: Set<Int>): String =
    missing.asSequence().mapNotNull { source ->
        var at = result.parentCellToChild[source] ?: return@mapNotNull null
        val seen = hashSetOf<Int>()
        while (at in result.drainage.downstream.indices && seen.add(at)) {
            val to = result.drainage.downstream[at]
            if (to < 0) break
            if (result.authoritativeDestinationByAnchor[at] != result.authoritativeDestinationByAnchor[to]) return@mapNotNull "$at->$to"
            at = to
        }
        null
    }.firstOrNull().orEmpty()

private fun ChosenRegionEvidence.localContributions(localSources: List<RegionalCellPhysicalTerms>, actualSources: Set<Int>): String =
    localSources.filter { it.parentCell in actualSources }
        .sortedBy { it.parentCell }.joinToString(";") { "${it.parentCell}:${it.netRunoffM3PerYear}" }

private fun ChosenRegionEvidence.importedContributions(portChild: Int, topologyResolved: Boolean): String =
    result.physicalBoundaryPorts.asSequence()
        .filter { it.direction == "IN" }
        .mapNotNull { input ->
            val inputVolume = result.importedBoundaryFlowByTransfer[input.transferId] ?: return@mapNotNull null
            val inputTerminal = input.routingEntryChildCell?.let { terminal(it, topologyResolved) }
            if (inputTerminal == portChild) "${input.crossingId}:$inputVolume" else null
        }.sorted().joinToString(";")

private fun ChosenRegionEvidence.csvSet(values: Set<Int>): String = "\"${values.sorted().joinToString(";")}\""

/** River connectivity and tributary metrics at each research threshold; returns the metrics map. */
internal fun ChosenRegionEvidence.appendRiverConnectivity(): Map<Double, RegionalRiverMetrics> {
    val inherited = result.mandatoryConnectionCount
    val researchThresholds = listOf(
        world.hydrology.riverThreshold.toDouble(),
        world.hydrology.riverThreshold / 10.0,
        world.hydrology.riverThreshold / 100.0
    ).distinct()
    val flowMeasured = result.drainage.regionalResidualM3PerYear.isFinite() && result.drainage.downstream.all { it >= -1 }
    val metrics = if (flowMeasured) researchThresholds.associateWith { threshold ->
        RegionalRiverMetricsResolver.resolve(
            result.width, result.height, result.cellSizeM.toDouble(),
            result.drainage.downstream, result.drainage.accumulationM3PerYear,
            result.inheritedRiverCells, threshold
        )
    } else emptyMap()
    researchThresholds.forEach { threshold ->
        val row = metrics[threshold]
        val fields = row?.let {
            listOf(
                it.riverCells, it.riverEdges, it.physicalRiverLengthM,
                it.connectedComponents, it.confluences, it.newTributaryComponents, it.newTributaryCells, it.newTributaryLengthM
            )
        } ?: List(8) { "NOT_MEASURED" }
        outputs.connectivity.append("$seed,\"${chosen.id}\",$threshold,${fields.joinToString(",")},$inherited,${result.status}\n")
        outputs.tributaries.append("$seed,\"${chosen.id}\",${result.inheritedRiverCells.size},$threshold,${fields[5]},${fields[6]},${fields[7]},${world.hydrology.riverThreshold},${result.status}\n")
    }
    riverMetrics = metrics
    return metrics
}

/** Conditioning magnitude summary for the chosen region. */
internal fun ChosenRegionEvidence.appendConditioning() {
    val conditioningDeltas = conditioningDeltas()
    val maxAbsoluteDelta = conditioningDeltas.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0
    outputs.conditioning.append("$seed,\"${chosen.id}\",$maxAbsoluteDelta,${kotlin.math.sqrt(conditioningDeltas.sumOf { it * it } / conditioningDeltas.size)},${result.drainage.conditioningMode},${result.status}\n")
}

internal fun ChosenRegionEvidence.conditioningDeltas(): DoubleArray =
    DoubleArray(result.conditionedElevationM.size) { result.conditionedElevationM[it] - result.originalElevationM[it] }

/** Per-cell conditioning path from the largest conditioned cell down to a terminal. */
internal fun ChosenRegionEvidence.appendConditioningPath() {
    val conditioningDeltas = conditioningDeltas()
    val largestConditionedCell = conditioningDeltas.indices.maxByOrNull { kotlin.math.abs(conditioningDeltas[it]) }
    if (largestConditionedCell == null || conditioningDeltas[largestConditionedCell] == 0.0 || !result.drainage.downstream.all { it >= -1 }) return
    var at = largestConditionedCell!!
    var sequence = 0
    val seenPath = hashSetOf<Int>()
    while (at in result.drainage.downstream.indices && seenPath.add(at)) {
        val next = result.drainage.downstream[at]
        outputs.conditioningPath.append("$seed,\"${chosen.id}\",$sequence,$at,${conditioningDeltas[at]},${result.parentElevationM[at]},${conditionedParentAt(at)},${result.originalElevationM[at]},${result.conditionedElevationM[at]},$next,${next >= 0 && result.mandatoryDownstream[at] == next},false\n")
        sequence++
        if (next < 0) break
        at = next
    }
}

private fun ChosenRegionEvidence.conditionedParentAt(child: Int): Double {
    val wx = result.bounds.minX + (child % result.width + .5) * result.cellSizeM
    val wy = result.bounds.minY + (child / result.width + .5) * result.cellSizeM
    val n = world.size
    val spacing = 350_000.0 / (n - 1)
    val gx = (wx / spacing).coerceIn(0.0, (n - 1).toDouble())
    val gy = (wy / spacing).coerceIn(0.0, (n - 1).toDouble())
    val x0 = gx.toInt().coerceAtMost(n - 2)
    val y0 = gy.toInt().coerceAtMost(n - 2)
    val fx = gx - x0
    val fy = gy - y0
    val values = world.hydrology.filledHeight
    val a = values[y0 * n + x0].toDouble()
    val b = values[y0 * n + x0 + 1].toDouble()
    val c = values[(y0 + 1) * n + x0].toDouble()
    val d = values[(y0 + 1) * n + x0 + 1].toDouble()
    return ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy) * 3500.0
}

/** Repeat-generation determinism and per-region performance row. */
internal fun ChosenRegionEvidence.appendDeterminismAndPerformance() {
    val repeat = com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator.generate(
        RegionalTerrainGenerationRequest(world, chosen, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig, sharedConstraints)
    )
    val hashA = result.drainage.downstream.contentHashCode().toString() + result.drainage.accumulationM3PerYear.contentHashCode()
    val hashB = repeat.drainage.downstream.contentHashCode().toString() + repeat.drainage.accumulationM3PerYear.contentHashCode()
    outputs.determinism.append("$seed,\"${chosen.id}\",$hashA,$hashB,${hashA == hashB}\n")
    outputs.performance.append("$seed,\"${chosen.id}\",$elapsed,${result.width * result.height * 8L * 8L},${result.width * result.height},${result.status}\n")
}

/** Records unsupported or failed outcomes verbatim. */
internal fun ChosenRegionEvidence.appendFailure() {
    if (result.status == "PASS") return
    val failureCategory = when {
        result.status == "UNSUPPORTED_LAKE_CASE" -> "UNSUPPORTED_LAKE_REFINEMENT"
        result.status == "UNSUPPORTED_PHYSICAL_PORTS" -> "UNSUPPORTED_PHYSICAL_PORT_GEOMETRY"
        result.status == "UNSUPPORTED_TOPOLOGY_EMBEDDING" -> "UNSUPPORTED_RASTER_TOPOLOGY"
        result.status == "SEARCH_BUDGET_EXHAUSTED" -> "SEARCH_BUDGET_EXHAUSTED"
        result.drainage.message.orEmpty().contains("exceeds limit") -> "TERRAIN_CONDITIONING_LIMIT_EXCEEDED"
        else -> "OTHER_REGIONAL_CONSTRAINT"
    }
    outputs.failures.append("$seed,${phaseCsv(chosen.id.toString())},${phaseCsv(failureCategory)},${phaseCsv(result.message.orEmpty())},${phaseCsv(result.status)}\n")
}

internal fun ChosenRegionEvidence.appendReport() {
    outputs.reports += "seed=$seed region=${chosen.id}: ${result.status}, residual=${result.drainage.regionalResidualM3PerYear} m³/year"
}

internal fun ChosenRegionEvidence.renderDiagnostics() {
    val tributaryResearchThreshold = world.hydrology.riverThreshold / 10.0
    val researchTributaries = riverMetrics[tributaryResearchThreshold]?.newTributaryCellIds.orEmpty()
    Phase3A2Rendering.render(
        result, java.io.File(replay.out, "diagnostics/final/seed-$seed-region-${chosen.id}"),
        contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id || it.toRegion == chosen.id },
        tributaryResearchThreshold, researchTributaries
    )
}

internal fun phaseCsv(value: String): String =
    "\"${value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ")}\""
