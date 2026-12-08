package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalQualificationTest {
    private fun passingEvidence() = RegionalQualificationEvidence(
        routingConflict = false,
        drainageStatus = "PASS",
        boundaryDiscrepancyM3PerYear = 1.0,
        portDiscrepancyM3PerYear = 1.0,
        waterResidualM3PerYear = -1.0,
        sourceDiscrepancyM3PerYear = 1.0,
        hasDuplicateOutputCell = false,
        adaptiveConnectorElevationValid = true,
        ledgerResidualM3PerYear = 1.0,
        lakeGraphValid = true,
        fractionalFootprintsValid = true,
        shorelineQualified = true
    )

    @Test
    fun `preserves inclusive physical thresholds and pass qualification`() {
        val result = RegionalQualification().evaluate(passingEvidence())
        assertTrue(result.accepted)
        assertEquals("PASS", result.status)
    }

    @Test
    fun `preserves restricted status precedence and does not qualify unsatisfied drainage`() {
        val drainageFailure = RegionalQualification().evaluate(passingEvidence().copy(drainageStatus = "UNSUPPORTED_TOPOLOGY_EMBEDDING"))
        assertFalse(drainageFailure.accepted)
        assertEquals("UNSUPPORTED_TOPOLOGY_EMBEDDING", drainageFailure.status)

        val routingConflict = RegionalQualification().evaluate(
            passingEvidence().copy(routingConflict = true, drainageStatus = "UNSUPPORTED_TOPOLOGY_EMBEDDING")
        )
        assertEquals("UNSATISFIED_CONSTRAINTS", routingConflict.status)

        val physicalPortRestriction = RegionalQualification().evaluate(
            passingEvidence().copy(hasDuplicateOutputCell = true)
        )
        assertEquals("UNSUPPORTED_PHYSICAL_PORTS", physicalPortRestriction.status)
    }
}
