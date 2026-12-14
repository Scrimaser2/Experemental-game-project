package com.dungeonMaster.geography

/** Formats final qualification evidence without changing the order or wording of diagnostics. */
internal object RegionalFailureMessageAssembly {
    fun assemble(input: RegionalFailureMessageInput): String? {
        if (input.status == "PASS") return null
        return listOfNotNull(
            input.conflict,
            input.drainageMessage,
            input.destinationDiagnostic,
            input.lakeGraphIssues.takeIf { it.isNotEmpty() }?.joinToString("; "),
            if (!input.fractionalFootprintsValid) "Fractional flooded-area footprint exceeds the declared area contract" else null,
            input.shorelineFailure?.let { "Shoreline validation failed: $it" },
            if (input.duplicateOutputCell != null) "Distinct outgoing ports ${input.duplicateOutputCrossings} share L1 terminal cell ${input.duplicateOutputCell}" else null,
            if (!input.connectorElevationValid) "Adaptive connector elevation profile is invalid or exceeds its shared boundary constraint" else null,
            "Boundary discrepancy=${input.boundaryDiscrepancyM3PerYear} m³/year",
            input.terminalDiscrepancyDetail.takeIf { it.isNotEmpty() }?.let { "Boundary details=[$it]" },
            "Port discrepancy=${input.portDiscrepancyM3PerYear} m³/year",
            input.portDiscrepancyDetail.takeIf { it.isNotEmpty() }?.let { "Port details=[$it]" },
            "Regional residual=${input.regionalResidualM3PerYear} m³/year (landRunoff=${input.landRunoffM3PerYear},externalImports=${input.externalImportsM3PerYear},lakeNet=${input.lakeNetPhysicalInputM3PerYear},lakeAccountingIn=${input.lakeAccountingInM3PerYear},lakeAccountingOut=${input.lakeAccountingOutM3PerYear},terminalOut=${input.terminalOutflowM3PerYear},lakeTerminalAccumulation=${input.lakeTerminalAccumulationM3PerYear},internalSpillwayFlow=${input.internalSpillwayFlowM3PerYear})",
            "Physical source budget discrepancy=${input.physicalSourceBudgetDiscrepancyM3PerYear} m³/year"
        ).joinToString("; ")
    }
}

internal data class RegionalFailureMessageInput(
    val status: String,
    val conflict: String?,
    val drainageMessage: String?,
    val destinationDiagnostic: String?,
    val lakeGraphIssues: List<String>,
    val fractionalFootprintsValid: Boolean,
    val shorelineFailure: String?,
    val duplicateOutputCrossings: List<String>?,
    val duplicateOutputCell: Int?,
    val connectorElevationValid: Boolean,
    val boundaryDiscrepancyM3PerYear: Double,
    val terminalDiscrepancyDetail: String,
    val portDiscrepancyM3PerYear: Double,
    val portDiscrepancyDetail: String,
    val regionalResidualM3PerYear: Double,
    val landRunoffM3PerYear: Double,
    val externalImportsM3PerYear: Double,
    val lakeNetPhysicalInputM3PerYear: Double,
    val lakeAccountingInM3PerYear: Double,
    val lakeAccountingOutM3PerYear: Double,
    val terminalOutflowM3PerYear: Double,
    val lakeTerminalAccumulationM3PerYear: Double,
    val internalSpillwayFlowM3PerYear: Double,
    val physicalSourceBudgetDiscrepancyM3PerYear: Double
)
