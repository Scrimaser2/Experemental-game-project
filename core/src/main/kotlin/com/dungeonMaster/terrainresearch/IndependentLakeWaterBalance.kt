package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

/** Independently collected terms for one logical lake within a declared dependency closure. */
data class IndependentLakeWaterBalanceEvidence(
    val expectedInflowM3PerYear: Double,
    val measuredLocalTerrestrialInflowM3PerYear: Double,
    val measuredPhysicalPortInflowM3PerYear: Double,
    val expectedUpstreamLakeInflowM3PerYear: Double,
    val measuredUpstreamLakeInflowM3PerYear: Double?,
    val expectedLakePrecipitationM3PerYear: Double,
    val measuredLakePrecipitationM3PerYear: Double,
    val expectedLakeLossesM3PerYear: Double,
    val measuredLakeLossesM3PerYear: Double,
    val expectedOutflowM3PerYear: Double,
    val supportedStorageChangeM3PerYear: Double = 0.0,
    val terminalLake: Boolean = false,
    val dependencyClosureComplete: Boolean,
    val outletDestinationResolved: Boolean,
    val outgoingEdgeCount: Int,
    val measuredOutletDischargeM3PerYear: Double? = null
)

/** Measured lake balance with expected graph quantities kept as a separate comparison channel. */
data class IndependentLakeWaterBalanceResult(
    val expectedInflowM3PerYear: Double,
    val measuredInflowM3PerYear: Double?,
    val inflowDiscrepancyM3PerYear: Double?,
    val expectedOutflowM3PerYear: Double,
    val measuredOutflowM3PerYear: Double?,
    val outflowDiscrepancyM3PerYear: Double?,
    val balanceResidualM3PerYear: Double?,
    val measurementCompleteness: String,
    val passed: Boolean
)

/** Reconstructs actual logical outflow from independent inputs; never seeds it with expected graph flow. */
object IndependentLakeWaterBalanceReconstructor {
    fun reconstruct(evidence: IndependentLakeWaterBalanceEvidence, toleranceM3PerYear: Double = 1.0): IndependentLakeWaterBalanceResult {
        validateEvidence(evidence, toleranceM3PerYear)
        val measuredInflow = evidence.measuredUpstreamLakeInflowM3PerYear?.let {
            evidence.measuredLocalTerrestrialInflowM3PerYear + evidence.measuredPhysicalPortInflowM3PerYear + it
        }
        if (!evidence.dependencyClosureComplete || measuredInflow == null) {
            return IndependentLakeWaterBalanceResult(
                evidence.expectedInflowM3PerYear, measuredInflow, null,
                evidence.expectedOutflowM3PerYear, null, null, null,
                "INCOMPLETE_MEASUREMENT_SCOPE", false
            )
        }
        val inflowDiscrepancy = measuredInflow - evidence.expectedInflowM3PerYear
        val measuredOutflow = reconstructOutflow(evidence, measuredInflow)
        if (measuredOutflow == null) {
            return IndependentLakeWaterBalanceResult(
                evidence.expectedInflowM3PerYear, measuredInflow, inflowDiscrepancy,
                evidence.expectedOutflowM3PerYear, null, null, null,
                "UNRESOLVED_OR_NONCANONICAL_OUTLET", false
            )
        }
        if (measuredOutflow < -toleranceM3PerYear) {
            return IndependentLakeWaterBalanceResult(
                evidence.expectedInflowM3PerYear, measuredInflow, inflowDiscrepancy,
                evidence.expectedOutflowM3PerYear, measuredOutflow, null, null,
                "FAIL_NEGATIVE_RECONSTRUCTED_OUTFLOW", false
            )
        }
        val nonnegativeOutflow = measuredOutflow.coerceAtLeast(0.0)
        val residual = measuredInflow + evidence.measuredLakePrecipitationM3PerYear -
            evidence.measuredLakeLossesM3PerYear - nonnegativeOutflow - evidence.supportedStorageChangeM3PerYear
        val actualOutlet = if (evidence.terminalLake) nonnegativeOutflow else evidence.measuredOutletDischargeM3PerYear
        if (actualOutlet == null) return IndependentLakeWaterBalanceResult(
            evidence.expectedInflowM3PerYear, measuredInflow, inflowDiscrepancy,
            evidence.expectedOutflowM3PerYear, null, null, residual,
            "UNQUALIFIED_ACTUAL_OUTLET_DISCHARGE_MISSING", false
        )
        val outflowDiscrepancy = actualOutlet - evidence.expectedOutflowM3PerYear
        val routeBalanceDiscrepancy = actualOutlet - nonnegativeOutflow
        val issues = collectDiscrepancies(evidence, toleranceM3PerYear, inflowDiscrepancy, outflowDiscrepancy, routeBalanceDiscrepancy, residual)
        return IndependentLakeWaterBalanceResult(
            evidence.expectedInflowM3PerYear, measuredInflow, inflowDiscrepancy,
            evidence.expectedOutflowM3PerYear, actualOutlet, outflowDiscrepancy,
            residual, if (issues.isEmpty()) "PASS_COMPLETE_INDEPENDENT_BALANCE" else "FAIL_${issues.joinToString("_")}",
            issues.isEmpty()
        )
    }

    private fun validateEvidence(evidence: IndependentLakeWaterBalanceEvidence, toleranceM3PerYear: Double) {
        val volumes = listOf(
            evidence.expectedInflowM3PerYear, evidence.measuredLocalTerrestrialInflowM3PerYear,
            evidence.measuredPhysicalPortInflowM3PerYear, evidence.expectedUpstreamLakeInflowM3PerYear,
            evidence.expectedLakePrecipitationM3PerYear, evidence.measuredLakePrecipitationM3PerYear,
            evidence.expectedLakeLossesM3PerYear, evidence.measuredLakeLossesM3PerYear,
            evidence.expectedOutflowM3PerYear, toleranceM3PerYear
        )
        require(volumes.all { it.isFinite() && it >= 0.0 } &&
            evidence.supportedStorageChangeM3PerYear.isFinite() && toleranceM3PerYear >= 0.0)
        require(evidence.measuredUpstreamLakeInflowM3PerYear?.let { it.isFinite() && it >= 0.0 } != false)
        require(evidence.measuredOutletDischargeM3PerYear?.let { it.isFinite() && it >= 0.0 } != false)
        require(evidence.outgoingEdgeCount >= 0)
    }

    private fun reconstructOutflow(evidence: IndependentLakeWaterBalanceEvidence, measuredInflow: Double): Double? = when {
        evidence.terminalLake && evidence.outgoingEdgeCount == 0 -> 0.0
        !evidence.terminalLake && evidence.outgoingEdgeCount == 1 && evidence.outletDestinationResolved ->
            measuredInflow + evidence.measuredLakePrecipitationM3PerYear -
                evidence.measuredLakeLossesM3PerYear - evidence.supportedStorageChangeM3PerYear
        else -> null
    }

    private fun collectDiscrepancies(
        evidence: IndependentLakeWaterBalanceEvidence,
        toleranceM3PerYear: Double,
        inflowDiscrepancy: Double,
        outflowDiscrepancy: Double,
        routeBalanceDiscrepancy: Double,
        residual: Double
    ): List<String> = buildList {
        if (kotlin.math.abs(inflowDiscrepancy) > toleranceM3PerYear) add("MEASURED_INFLOW_DISCREPANCY")
        if (kotlin.math.abs(evidence.measuredLakePrecipitationM3PerYear - evidence.expectedLakePrecipitationM3PerYear) > toleranceM3PerYear)
            add("MEASURED_LAKE_PRECIPITATION_DISCREPANCY")
        if (kotlin.math.abs(evidence.measuredLakeLossesM3PerYear - evidence.expectedLakeLossesM3PerYear) > toleranceM3PerYear)
            add("MEASURED_LAKE_LOSS_DISCREPANCY")
        if (kotlin.math.abs(outflowDiscrepancy) > toleranceM3PerYear) add("MEASURED_OUTFLOW_DISCREPANCY")
        if (kotlin.math.abs(routeBalanceDiscrepancy) > toleranceM3PerYear) add("ACTUAL_OUTLET_BALANCE_DISCREPANCY")
        if (kotlin.math.abs(residual) > toleranceM3PerYear) add("BALANCE_RESIDUAL")
    }
}
