package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class RegionalLakeContractTest {
    @Test fun `one logical lake may describe regional fragments without owning a new level`() {
        val lake = RegionalLakeContract(
            lakeId = "lake-17",
            authoritativeSurfaceElevationM = 143.25,
            parentCellFloodedFractions = mapOf(10 to .25, 11 to 1.0),
            physicalParentCells = setOf(10, 11, 12),
            parentCellOwnership = mapOf(10 to RegionId(0, 0), 11 to RegionId(0, 0), 12 to RegionId(0, 0)),
            lakePrecipitationM3PerYear = 12.0,
            lakeLossesM3PerYear = 5.0,
            incomingLakeEdges = emptyList(), outgoingLakeEdges = emptyList(),
            spillwayParentCells = 11 to 12,
            terminal = false,
            upstreamLakeIds = emptySet(), downstreamLakeIds = emptySet()
        )

        assertEquals("lake-17", lake.lakeId)
        assertEquals(143.25, lake.authoritativeSurfaceElevationM)
        assertEquals(.25, lake.parentCellFloodedFractions.getValue(10))
        assertEquals(12.0, lake.lakePrecipitationM3PerYear)
    }

    @Test fun `regional lake contract rejects invalid flooded fractions`() {
        assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeContract("lake-17", 143.25, mapOf(10 to 1.01), setOf(10),
                mapOf(10 to RegionId(0, 0)), 0.0, 0.0, emptyList(), emptyList(), null,
                terminal = true, upstreamLakeIds = emptySet(), downstreamLakeIds = emptySet())
        }
    }
}
