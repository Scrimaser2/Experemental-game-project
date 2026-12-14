package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*
import kotlin.math.abs

/** Generic terminal and physical-port observations after routing has published its result. */
internal data class RegionalFlowEvidence(
    val flowMeasured: Boolean,
    val terminalDiscrepancyM3PerYear: Double,
    val terminalDiscrepancyDetail: String,
    val actualByPort: Map<String, Double>,
    val expectedByPort: Map<String, Double>,
    val portDiscrepancyM3PerYear: Double,
    val portDiscrepancyDetail: String
)

internal data class RegionalFlowMeasurementInput(
    val drainage: RegionalDrainageResult,
    val routing: RegionalRoutingResult,
    val outgoingSpatialPorts: List<SpatialBoundaryPort>,
    val importedByPort: Map<String, Double>,
    val measuredOutflowByCrossing: Map<String, Double>,
    val additionalOutflowByChild: Map<Int, Double>
)

private data class RegionalPortFlowEvidence(
    val actualByPort: Map<String, Double>,
    val expectedByPort: Map<String, Double>,
    val discrepancyM3PerYear: Double,
    val detail: String
)

/** Reconstructs generic regional flow measurements from drainage and published routing outputs. */
internal class RegionalFlowEvidenceBuilder {
    fun measure(input: RegionalFlowMeasurementInput): RegionalFlowEvidence {
        val flowMeasured = input.drainage.regionalResidualM3PerYear.isFinite() &&
            input.drainage.downstream.all { it >= -1 }
        val terminal = terminalFlow(input, flowMeasured)
        val ports = portFlow(input)
        return RegionalFlowEvidence(
            flowMeasured, terminal.first, terminal.second, ports.actualByPort, ports.expectedByPort,
            ports.discrepancyM3PerYear, ports.detail
        )
    }

    private fun terminalFlow(input: RegionalFlowMeasurementInput, flowMeasured: Boolean): Pair<Double, String> {
        if (!flowMeasured) return Double.NaN to ""
        var discrepancy = 0.0
        val details = mutableListOf<String>()
        input.routing.expectedByTerminal.forEach { (cell, expected) ->
            val portsAtCell = input.outgoingSpatialPorts
                .filter { input.routing.crossingChild[it.crossingId] == cell }
            val actual = if (portsAtCell.isEmpty()) {
                input.drainage.accumulationM3PerYear.getOrElse(cell) { 0.0 } +
                    (input.additionalOutflowByChild[cell] ?: 0.0)
            } else {
                portsAtCell.sumOf { input.measuredOutflowByCrossing.getValue(it.crossingId) }
            }
            val difference = abs(actual - expected)
            discrepancy += difference
            if (difference > 1.0 && details.size < 5) {
                details += "cell:$cell expected=$expected actual=$actual discrepancy=$difference"
            }
        }
        return discrepancy to details.joinToString("|")
    }

    private fun portFlow(input: RegionalFlowMeasurementInput): RegionalPortFlowEvidence {
        val actualByPort = buildMap {
            if (input.drainage.status == "PASS") input.outgoingSpatialPorts.forEach { port ->
                put(port.crossingId, input.measuredOutflowByCrossing.getValue(port.crossingId))
            }
            input.importedByPort.forEach { (portId, volume) -> put(portId, volume) }
        }
        val expectedByPort = buildMap {
            input.outgoingSpatialPorts.forEach { put(it.crossingId, it.annualVolumeM3PerYear) }
            input.importedByPort.forEach { (portId, volume) -> put(portId, volume) }
        }
        if (input.drainage.status != "PASS") {
            return RegionalPortFlowEvidence(actualByPort, expectedByPort, Double.NaN, "")
        }
        var discrepancy = 0.0
        val details = mutableListOf<String>()
        expectedByPort.forEach { (id, expected) ->
            val actual = actualByPort[id]
            if (actual == null) {
                if (details.size < 5) details += "$id expected=$expected actual=MISSING"
            } else {
                val difference = abs(actual - expected)
                discrepancy = maxOf(discrepancy, difference)
                if (difference > 1.0 && details.size < 5) {
                    details += "$id expected=$expected actual=$actual discrepancy=$difference"
                }
            }
        }
        return RegionalPortFlowEvidence(actualByPort, expectedByPort, discrepancy, details.joinToString("|"))
    }
}
