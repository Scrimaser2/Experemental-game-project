package com.dungeonMaster.geography

/** Formats final qualification evidence without changing the order or wording of diagnostics. */
internal object RegionalFailureMessageAssembly {
    fun assemble(
        status: String,
        conflict: String?,
        drainageMessage: String?,
        destinationDiagnostic: String?,
        lakeGraphIssues: List<String>,
        fractionalFootprintsValid: Boolean,
        shorelineFailure: String?,
        duplicateOutputCrossings: List<String>?,
        duplicateOutputCell: Int?,
        connectorElevationValid: Boolean,
        boundaryDiscrepancyM3PerYear: Double,
        terminalDiscrepancyDetail: String,
        portDiscrepancyM3PerYear: Double,
        portDiscrepancyDetail: String,
        regionalResidualM3PerYear: Double,
        landRunoffM3PerYear: Double,
        externalImportsM3PerYear: Double,
        lakeNetPhysicalInputM3PerYear: Double,
        lakeAccountingInM3PerYear: Double,
        lakeAccountingOutM3PerYear: Double,
        terminalOutflowM3PerYear: Double,
        lakeTerminalAccumulationM3PerYear: Double,
        internalSpillwayFlowM3PerYear: Double,
        physicalSourceBudgetDiscrepancyM3PerYear: Double
    ): String? {
        if (status == "PASS") return null
        return listOfNotNull(
            conflict,
            drainageMessage,
            destinationDiagnostic,
            lakeGraphIssues.takeIf { it.isNotEmpty() }?.joinToString("; "),
            if (!fractionalFootprintsValid) "Fractional flooded-area footprint exceeds the declared area contract" else null,
            shorelineFailure?.let { "Shoreline validation failed: $it" },
            if (duplicateOutputCell != null) "Distinct outgoing ports $duplicateOutputCrossings share L1 terminal cell $duplicateOutputCell" else null,
            if (!connectorElevationValid) "Adaptive connector elevation profile is invalid or exceeds its shared boundary constraint" else null,
            "Boundary discrepancy=$boundaryDiscrepancyM3PerYear m³/year",
            terminalDiscrepancyDetail.takeIf { it.isNotEmpty() }?.let { "Boundary details=[$it]" },
            "Port discrepancy=$portDiscrepancyM3PerYear m³/year",
            portDiscrepancyDetail.takeIf { it.isNotEmpty() }?.let { "Port details=[$it]" },
            "Regional residual=$regionalResidualM3PerYear m³/year (landRunoff=$landRunoffM3PerYear,externalImports=$externalImportsM3PerYear,lakeNet=$lakeNetPhysicalInputM3PerYear,lakeAccountingIn=$lakeAccountingInM3PerYear,lakeAccountingOut=$lakeAccountingOutM3PerYear,terminalOut=$terminalOutflowM3PerYear,lakeTerminalAccumulation=$lakeTerminalAccumulationM3PerYear,internalSpillwayFlow=$internalSpillwayFlowM3PerYear)",
            "Physical source budget discrepancy=$physicalSourceBudgetDiscrepancyM3PerYear m³/year"
        ).joinToString("; ")
    }
}
