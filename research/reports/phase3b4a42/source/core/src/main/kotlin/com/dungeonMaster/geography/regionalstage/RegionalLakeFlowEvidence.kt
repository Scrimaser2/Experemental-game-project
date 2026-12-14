package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Cascade-adjusted port and terminal observations after the published routing result is available. */
internal data class RegionalLakeFlowEvidence(
    val flowMeasured: Boolean,
    val cascadeLakeIds: Set<String>,
    val cascadeLakeInflowCells: Set<Int>,
    val additionalCascadeOutflowByCrossing: Map<String, Double>,
    val additionalCascadeOutflowByChild: Map<Int, Double>,
    val terminalDiscrepancyM3PerYear: Double,
    val terminalDiscrepancyDetail: String,
    val actualByPort: Map<String, Double>,
    val expectedByPort: Map<String, Double>,
    val portDiscrepancyM3PerYear: Double,
    val portDiscrepancyDetail: String
)

internal data class RegionalLakeInflowAttribution(
    val byTerminalCellM3PerYear: Map<Int, Double>,
    val byLakeM3PerYear: Map<String, Double>
)

internal data class RegionalLakeFlowMeasurementInput(
    val drainage: RegionalDrainageResult,
    val routing: RegionalRoutingResult,
    val outgoingSpatialPorts: List<SpatialBoundaryPort>,
    val importedByPort: Map<String, Double>,
    val cascades: List<RegionalLakeCascadeTransfer>,
    val segmentByParentTransferId: Map<String, Triple<RegionalLakeCascadeTransfer, Int, Int>>,
    val firstParentTransferByCascadeId: Map<String, String>,
    val spillwayOutletNodeByLake: Map<String, String>,
    val lakeIdByTerminalChild: Map<Int, String>,
    val cascadeOutflowByCrossing: Map<String, Double>
)

private data class RegionalLakeCascadeFlowEvidence(
    val lakeIds: Set<String>,
    val inflowCells: Set<Int>,
    val additionalOutflowByCrossing: Map<String, Double>,
    val additionalOutflowByChild: Map<Int, Double>
)

internal class RegionalLakeFlowEvidenceBuilder {
    fun attributeLakeInflows(
        lakeIdByTerminalChild: Map<Int, String>,
        accumulationM3PerYear: DoubleArray
    ): RegionalLakeInflowAttribution {
        val byCell = lakeIdByTerminalChild.keys.sorted().associateWith { cell ->
            accumulationM3PerYear.getOrElse(cell) { 0.0 }
        }
        val byLake = lakeIdByTerminalChild.entries.groupBy({ it.value }, { it.key })
            .mapValues { (_, cells) -> cells.sumOf { byCell[it] ?: 0.0 } }
        return RegionalLakeInflowAttribution(byCell, byLake)
    }

    fun measure(input: RegionalLakeFlowMeasurementInput): RegionalLakeFlowEvidence {
        val cascadeFlows = cascadeFlows(input)
        val flowMeasured = input.drainage.regionalResidualM3PerYear.isFinite() &&
            input.drainage.downstream.all { it >= -1 }
        val measuredOutflowByCrossing = if (flowMeasured || input.drainage.status == "PASS") {
            input.outgoingSpatialPorts.associate { port ->
                port.crossingId to measuredPortOutflow(input, cascadeFlows, port)
            }
        } else {
            emptyMap()
        }
        val flowEvidence = RegionalFlowEvidenceBuilder().measure(
            RegionalFlowMeasurementInput(
                input.drainage, input.routing, input.outgoingSpatialPorts, input.importedByPort,
                measuredOutflowByCrossing, cascadeFlows.additionalOutflowByChild
            )
        )
        return RegionalLakeFlowEvidence(
            flowEvidence.flowMeasured, cascadeFlows.lakeIds, cascadeFlows.inflowCells,
            cascadeFlows.additionalOutflowByCrossing, cascadeFlows.additionalOutflowByChild,
            flowEvidence.terminalDiscrepancyM3PerYear, flowEvidence.terminalDiscrepancyDetail,
            flowEvidence.actualByPort, flowEvidence.expectedByPort,
            flowEvidence.portDiscrepancyM3PerYear, flowEvidence.portDiscrepancyDetail
        )
    }

    private fun cascadeFlows(input: RegionalLakeFlowMeasurementInput): RegionalLakeCascadeFlowEvidence {
        // Lake-node inflows that feed an immediate cascade are not separate D8 discharges.
        val lakeIds = input.cascades.asSequence()
            .filter { it.fromLakeId in input.spillwayOutletNodeByLake }
            .map { it.fromLakeId }.toSet()
        val inflowCells = input.lakeIdByTerminalChild.filterValues { it in lakeIds }.keys
        val additionalByCrossing = input.outgoingSpatialPorts.mapNotNull { port ->
            val cascade = input.cascadeOutflowByCrossing[port.crossingId] ?: return@mapNotNull null
            val child = input.routing.crossingChild.getValue(port.crossingId)
            val measured = input.drainage.accumulationM3PerYear.getOrElse(child) { 0.0 }
            if (kotlin.math.abs(measured - port.annualVolumeM3PerYear) <= 1.0) null
            else port.crossingId to cascade
        }.toMap()
        val additionalByChild = additionalByCrossing.entries.groupBy(
            { (portId, _) -> input.routing.crossingChild[portId] ?: error("Missing cascade crossing child $portId") },
            { it.value }
        ).mapValues { (_, volumes) -> volumes.sum() }
        return RegionalLakeCascadeFlowEvidence(lakeIds, inflowCells, additionalByCrossing, additionalByChild)
    }

    private fun measuredPortOutflow(
        input: RegionalLakeFlowMeasurementInput,
        cascades: RegionalLakeCascadeFlowEvidence,
        port: SpatialBoundaryPort
    ): Double {
        val child = input.routing.crossingChild.getValue(port.crossingId)
        val ordinary = input.drainage.accumulationM3PerYear.getOrElse(child) { 0.0 }
        val cascadeSegment = input.segmentByParentTransferId[port.parentTransferId]
        val sourceLakeOutflowAtLakeTerminal = cascadeSegment?.let { (cascade, pathIndex, _) ->
            pathIndex == 0 && input.firstParentTransferByCascadeId[cascade.id] == port.parentTransferId &&
                input.lakeIdByTerminalChild[child] == cascade.fromLakeId
        } == true
        return LakeCascadePortFlowResolver.measuredOutflow(
            ordinary,
            if (sourceLakeOutflowAtLakeTerminal) cascadeSegment!!.first.annualVolumeM3PerYear
            else cascades.additionalOutflowByCrossing[port.crossingId] ?: 0.0,
            sourceLakeOutflowAtLakeTerminal
        )
    }
}
