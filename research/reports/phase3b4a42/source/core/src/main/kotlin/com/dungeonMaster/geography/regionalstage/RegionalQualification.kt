package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Facts needed to decide whether regional physical constraints are satisfied. */
internal data class RegionalQualificationEvidence(
    val routingConflict: Boolean,
    val drainageStatus: String,
    val boundaryDiscrepancyM3PerYear: Double,
    val portDiscrepancyM3PerYear: Double,
    val waterResidualM3PerYear: Double,
    val sourceDiscrepancyM3PerYear: Double,
    val hasDuplicateOutputCell: Boolean,
    val adaptiveConnectorElevationValid: Boolean,
    val ledgerResidualM3PerYear: Double,
    val lakeGraphValid: Boolean,
    val fractionalFootprintsValid: Boolean,
    val shorelineQualified: Boolean
)

internal data class RegionalQualificationDecision(val accepted: Boolean, val status: String)

/** Applies the existing regional qualification thresholds and status precedence. */
internal class RegionalQualification {
    fun evaluate(evidence: RegionalQualificationEvidence): RegionalQualificationDecision {
        val accepted = !evidence.routingConflict && evidence.drainageStatus == "PASS" &&
            balancesPass(evidence) && structurePass(evidence)
        val status = when {
            accepted -> "PASS"
            evidence.routingConflict -> "UNSATISFIED_CONSTRAINTS"
            evidence.drainageStatus != "PASS" -> evidence.drainageStatus
            !evidence.fractionalFootprintsValid -> "UNSATISFIED_LAKE_FOOTPRINT"
            !evidence.shorelineQualified -> "UNSUPPORTED_LAKE_SHORELINE"
            evidence.hasDuplicateOutputCell -> "UNSUPPORTED_PHYSICAL_PORTS"
            else -> "UNSATISFIED_CONSTRAINTS"
        }
        return RegionalQualificationDecision(accepted, status)
    }

    private fun balancesPass(evidence: RegionalQualificationEvidence): Boolean =
        evidence.boundaryDiscrepancyM3PerYear <= 1.0 && evidence.portDiscrepancyM3PerYear <= 1.0 &&
            kotlin.math.abs(evidence.waterResidualM3PerYear) <= 1.0 &&
            evidence.sourceDiscrepancyM3PerYear <= 1.0 &&
            kotlin.math.abs(evidence.ledgerResidualM3PerYear) <= 1.0

    private fun structurePass(evidence: RegionalQualificationEvidence): Boolean =
        !evidence.hasDuplicateOutputCell && evidence.adaptiveConnectorElevationValid && evidence.lakeGraphValid &&
            evidence.fractionalFootprintsValid && evidence.shorelineQualified
}
