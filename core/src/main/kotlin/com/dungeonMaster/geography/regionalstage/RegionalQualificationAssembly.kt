package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Qualification status/message, assembled lake graph and published physical ports for snapshot assembly. */
internal data class RegionalQualificationOutcome(
    val status: String,
    val message: String?,
    val regionalLakeGraph: RegionalLakeGraph,
    val regionalPhysicalPorts: List<RegionalPhysicalBoundaryPort>
)

/**
 * Assembles lake-graph/shoreline qualification evidence, evaluates the regional qualification,
 * formats the failure message only for non-PASS outcomes, records the validation metric and
 * publishes physical boundary ports in the established order.
 */
internal class RegionalQualificationAssembly(
    private val request: RegionalTerrainGenerationRequest,
    private val prepared: RegionalPreparedRegion,
    private val destinations: RegionalPreparedDestinations,
    private val embedding: RegionalRoutingEmbedding,
    private val feedback: RegionalDrainageFeedback,
    private val evidence: RegionalFlowEvidenceBundle
) {
    fun evaluate(): RegionalQualificationOutcome {
        val validationStarted = request.metrics?.let { System.nanoTime() }
        val lakeGraphEvidence = RegionalLakeGraphIntegration().assemble(
            RegionalLakeGraphIntegrationInput(
                feedback.drainage, feedback.routingResult, request.bounds.id, prepared.boundary.spatialPorts,
                destinations.importedByPortM3PerYear, evidence.actualFlowByPort,
                destinations.cascadeOutflowByCrossing, destinations.lakeIdByTerminalChild,
                evidence.lakeInflowByTerminalCellM3PerYear,
                destinations.lakeSpillwayOutflowM3PerYear, destinations.lakeSpillwayOutletChildByLake,
                request.lakeCascadeTransfers, destinations.lakeSpillwayOutletNodeByLake
            )
        )
        val shorelineQualification = RegionalLakeShorelineQualificationEvidence().evaluate(
            prepared.lakeGeometry.footprints, evidence.lakeShorelines,
            prepared.lakeGeometry.surfaceElevationByLake,
            request.bounds, request.cellSizeM, request.config.maxConditioningM
        )
        val qualification = RegionalQualification().evaluate(
            RegionalQualificationEvidence(
                routingConflict = feedback.conflict != null,
                drainageStatus = feedback.drainage.status,
                boundaryDiscrepancyM3PerYear = evidence.terminalDiscrepancyM3PerYear,
                portDiscrepancyM3PerYear = evidence.portDiscrepancyM3PerYear,
                waterResidualM3PerYear = evidence.residualM3PerYear,
                sourceDiscrepancyM3PerYear = evidence.sourceDiscrepancyM3PerYear,
                hasDuplicateOutputCell = feedback.duplicateOutputCell != null,
                adaptiveConnectorElevationValid = evidence.connectorElevationValid,
                ledgerResidualM3PerYear = evidence.resolvedWaterLedger.residualM3PerYear,
                lakeGraphValid = lakeGraphEvidence.validation.valid,
                fractionalFootprintsValid = shorelineQualification.fractionalFootprintsValid,
                shorelineQualified = shorelineQualification.shorelineQualified
            )
        )
        val status = qualification.status
        val message = if (status == "PASS") null else buildFailureMessage(status, lakeGraphEvidence, shorelineQualification)
        validationStarted?.let { request.metrics?.record("runtime_validation", System.nanoTime() - it) }
        val regionalPhysicalPorts = RegionalPhysicalPortPublication.publish(
            prepared.boundary.outgoingTransfers, prepared.boundary.incomingTransfers, prepared.boundary,
            feedback.routingResult, embedding.transitPorts
        )
        return RegionalQualificationOutcome(status, message, lakeGraphEvidence.graph, regionalPhysicalPorts)
    }

    private fun buildFailureMessage(
        status: String,
        lakeGraphEvidence: RegionalLakeGraphEvidence,
        shorelineQualification: RegionalLakeShorelineQualification
    ): String? {
        val routingResult = feedback.routingResult
        val drainage = feedback.drainage
        val duplicate = feedback.duplicateOutputCell
        return RegionalFailureMessageAssembly.assemble(
            RegionalFailureMessageInput(
                status = status,
                conflict = feedback.conflict,
                drainageMessage = drainage.message,
                destinationDiagnostic = evidence.destinationDiagnostic,
                lakeGraphIssues = lakeGraphEvidence.validation.issues,
                fractionalFootprintsValid = shorelineQualification.fractionalFootprintsValid,
                shorelineFailure = shorelineQualification.failure,
                duplicateOutputCrossings = duplicate?.crossingIds,
                duplicateOutputCell = duplicate?.rasterCell,
                connectorElevationValid = evidence.connectorElevationValid,
                boundaryDiscrepancyM3PerYear = evidence.terminalDiscrepancyM3PerYear,
                terminalDiscrepancyDetail = evidence.terminalDiscrepancyDetail,
                portDiscrepancyM3PerYear = evidence.portDiscrepancyM3PerYear,
                portDiscrepancyDetail = evidence.portDiscrepancyDetail,
                regionalResidualM3PerYear = evidence.residualM3PerYear,
                landRunoffM3PerYear = routingResult.localRunoff.sum(),
                externalImportsM3PerYear = routingResult.imported.values.sum() - feedback.actualLakeSpillImports.values.sum(),
                lakeNetPhysicalInputM3PerYear = evidence.lakeNetPhysicalInputM3PerYear,
                lakeAccountingInM3PerYear = evidence.lakeAccountingInM3PerYear,
                lakeAccountingOutM3PerYear = evidence.lakeAccountingOutM3PerYear,
                terminalOutflowM3PerYear = evidence.totalOutflowM3PerYear,
                lakeTerminalAccumulationM3PerYear = feedback.spillwayLakeTerminalCells.sumOf {
                    drainage.accumulationM3PerYear.getOrElse(it) { 0.0 }
                },
                internalSpillwayFlowM3PerYear = feedback.actualLakeSpillImports.values.sum(),
                physicalSourceBudgetDiscrepancyM3PerYear = evidence.sourceDiscrepancyM3PerYear
            )
        )
    }
}
