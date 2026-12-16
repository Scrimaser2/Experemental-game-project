package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/**
 * Measured flow, water-accounting and shoreline evidence for qualification and publication.
 * Shoreline geometry is constructed before flow measurement, and bathymetry reconciliation
 * is the final shoreline transformation, exactly as in the former generator body.
 */
internal data class RegionalFlowEvidenceBundle(
    val lakeShorelines: Map<String, RegionalLakeShorelineGeometry>,
    val terminalDiscrepancyM3PerYear: Double,
    val terminalDiscrepancyDetail: String,
    val lakeAccountingInM3PerYear: Double,
    val lakeAccountingOutM3PerYear: Double,
    val lakeNetPhysicalInputM3PerYear: Double,
    val routedLakeNodeInputM3PerYear: Double,
    val totalOutflowM3PerYear: Double,
    val residualM3PerYear: Double,
    val sourceDiscrepancyM3PerYear: Double,
    val destinationDiagnostic: String?,
    val actualFlowByPort: Map<String, Double>,
    val expectedFlowByPort: Map<String, Double>,
    val portDiscrepancyM3PerYear: Double,
    val portDiscrepancyDetail: String,
    val connectorElevationValid: Boolean,
    val lakeInflowByTerminalCellM3PerYear: Map<Int, Double>,
    val lakeInflowByLakeM3PerYear: Map<String, Double>,
    val resolvedWaterLedger: RegionalResolvedWaterLedger
)

internal class RegionalFlowEvidenceStage(
    private val request: RegionalTerrainGenerationRequest,
    private val prepared: RegionalPreparedRegion,
    private val destinations: RegionalPreparedDestinations,
    private val embedding: RegionalRoutingEmbedding,
    private val feedback: RegionalDrainageFeedback
) {
    private data class FlowMeasurement(
        val flowEvidence: RegionalLakeFlowEvidence,
        val balance: RegionalLakeWaterBalanceEvidence,
        val sourceDiscrepancyM3PerYear: Double,
        val destinationDiagnostic: String?
    )

    private data class PostDrainageDiagnostics(
        val connectorElevationValid: Boolean,
        val lakeInflows: RegionalLakeInflowAttribution,
        val auditedShorelines: Map<String, RegionalLakeShorelineGeometry>
    )

    fun evaluate(): RegionalFlowEvidenceBundle {
        val shorelines = constructShorelines()
        val measurement = measureFlowAndBalance()
        val ledger = accountWater(measurement)
        val diagnostics = evaluateDiagnostics(shorelines, measurement)
        val balance = measurement.balance
        val flowEvidence = measurement.flowEvidence
        return RegionalFlowEvidenceBundle(
            lakeShorelines = diagnostics.auditedShorelines,
            terminalDiscrepancyM3PerYear = flowEvidence.terminalDiscrepancyM3PerYear,
            terminalDiscrepancyDetail = flowEvidence.terminalDiscrepancyDetail,
            lakeAccountingInM3PerYear = balance.accountingInM3PerYear,
            lakeAccountingOutM3PerYear = balance.accountingOutM3PerYear,
            lakeNetPhysicalInputM3PerYear = balance.physicalNetInputM3PerYear,
            routedLakeNodeInputM3PerYear = balance.routedLakeNodeInputM3PerYear,
            totalOutflowM3PerYear = balance.totalOutflowM3PerYear,
            residualM3PerYear = balance.residualM3PerYear,
            sourceDiscrepancyM3PerYear = measurement.sourceDiscrepancyM3PerYear,
            destinationDiagnostic = measurement.destinationDiagnostic,
            actualFlowByPort = flowEvidence.actualByPort,
            expectedFlowByPort = flowEvidence.expectedByPort,
            portDiscrepancyM3PerYear = flowEvidence.portDiscrepancyM3PerYear,
            portDiscrepancyDetail = flowEvidence.portDiscrepancyDetail,
            connectorElevationValid = diagnostics.connectorElevationValid,
            lakeInflowByTerminalCellM3PerYear = diagnostics.lakeInflows.byTerminalCellM3PerYear,
            lakeInflowByLakeM3PerYear = diagnostics.lakeInflows.byLakeM3PerYear,
            resolvedWaterLedger = ledger
        )
    }

    private fun constructShorelines(): Map<String, RegionalLakeShorelineGeometry> {
        val geometry = prepared.lakeGeometry
        val hydrologyCorrectionByL1CellM = DoubleArray(prepared.count) { cell ->
            feedback.drainage.conditionedElevationM[cell] - prepared.originalElevationM[cell]
        }
        return RegionalLakeShorelineConstruction().construct(
            RegionalLakeShorelineConstructionInput(
                geometry.footprints, geometry.surfaceElevationByLake, request.bounds,
                prepared.width, prepared.height, geometry.refinement,
                geometry.fineWidth, geometry.fineHeight, geometry.fineCellSizeM, geometry.sampledTerrainM,
                hydrologyCorrectionByL1CellM, request.config.maxConditioningM
            ),
            request.metrics
        )
    }

    private fun measureFlowAndBalance(): FlowMeasurement {
        val routingResult = feedback.routingResult
        val flowEvidence = RegionalLakeFlowEvidenceBuilder().measure(
            RegionalLakeFlowMeasurementInput(
                feedback.drainage, routingResult, prepared.boundary.outgoingSpatialPorts,
                destinations.importedByPortM3PerYear, request.lakeCascadeTransfers,
                destinations.cascadeIndexes.segmentByParentTransferId,
                destinations.cascadeIndexes.firstParentTransferByCascadeId,
                destinations.lakeSpillwayOutletNodeByLake, destinations.lakeIdByTerminalChild,
                destinations.cascadeOutflowByCrossing
            )
        )
        val balance = RegionalLakeWaterBalance().evaluate(
            RegionalLakeWaterBalanceInput(
                routingResult, request.bounds.id, request.partition, request.physicalInventory,
                feedback.actualLakeSpillImports, flowEvidence.additionalCascadeOutflowByCrossing,
                feedback.drainage, feedback.spillwayLakeTerminalCells, flowEvidence.cascadeLakeInflowCells,
                flowEvidence.flowMeasured
            )
        )
        val sourceDiscrepancy = RegionalSourceBudgetEvidence.measure(
            request.graph, request.partition, request.physicalInventory, request.bounds.id
        )
        val destinationDiagnostic = RegionalDestinationMismatchDiagnostics.describe(
            RegionalDestinationMismatchInput(
                feedback.drainage, routingResult, prepared.count, request.physicalInventory,
                request.partition.ownership, prepared.childOwnership.parentToChild,
                request.graph, request.world, request.world.size, destinations.receiver,
                destinations.lakeIdByTerminalChild, prepared.boundary.spatialPorts,
                prepared.boundary.incomingTransfers, prepared.boundary.outgoingTransfers, request.bounds.id
            )
        )
        return FlowMeasurement(flowEvidence, balance, sourceDiscrepancy, destinationDiagnostic)
    }

    private fun accountWater(measurement: FlowMeasurement): RegionalResolvedWaterLedger {
        val started = request.metrics?.let { System.nanoTime() }
        val ledger = RegionalWaterAccounting().evaluate(
            RegionalWaterAccountingInput(
                region = request.bounds.id,
                precipitationM3PerYear = prepared.sources.precipitationM3PerYear,
                lossesM3PerYear = prepared.sources.lossesM3PerYear,
                physicalInventory = request.physicalInventory,
                ownership = request.partition.ownership,
                spatialPorts = prepared.boundary.spatialPorts,
                outgoingSpatialPorts = prepared.boundary.outgoingSpatialPorts,
                transitPorts = embedding.transitPorts,
                transitSegments = prepared.boundary.transitSegments,
                actualFlowByPort = measurement.flowEvidence.actualByPort,
                drainage = feedback.drainage,
                totalOutflowM3PerYear = measurement.balance.totalOutflowM3PerYear,
                lakeAccountingInM3PerYear = measurement.balance.accountingInM3PerYear,
                lakeAccountingOutM3PerYear = measurement.balance.accountingOutM3PerYear,
                externalLakeSpillwayInflowM3PerYear = destinations.externalLakeSpillwayInflowByLake.values.sum(),
                routedLakeNodeInputM3PerYear = measurement.balance.routedLakeNodeInputM3PerYear
            )
        )
        started?.let { request.metrics?.record("water_accounting", System.nanoTime() - it) }
        return ledger
    }

    private fun evaluateDiagnostics(
        shorelines: Map<String, RegionalLakeShorelineGeometry>,
        measurement: FlowMeasurement
    ): PostDrainageDiagnostics {
        val connectorElevationValid = RegionalConnectorElevationQualification.isValid(
            feedback.routingResult.typedAdaptiveConnectorRoutes, request.sharedBoundaryElevationByCrossing,
            feedback.drainage, request.config.maxConditioningM
        )
        val lakeInflows = RegionalLakeFlowEvidenceBuilder().attributeLakeInflows(
            destinations.lakeIdByTerminalChild, feedback.drainage.accumulationM3PerYear
        )
        val geometry = prepared.lakeGeometry
        val auditedShorelines = RegionalLakeBathymetryReconciliation().reconcile(
            RegionalLakeBathymetryInput(
                shorelines, geometry.footprints, prepared.width, geometry.fineHeight, geometry.fineCellSizeM,
                prepared.originalElevationM, feedback.drainage.conditionedElevationM, geometry.sampledTerrainM,
                request.config.maxConditioningM
            )
        )
        return PostDrainageDiagnostics(connectorElevationValid, lakeInflows, auditedShorelines)
    }
}
