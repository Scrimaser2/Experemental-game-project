package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalSourceAllocationTest {
    @Test
    fun `allocates land terms over footprint overlap and preserves parent provenance`() {
        val region = RegionId(0, 0)
        val ownership = RegionOwnership(2, listOf(region, region, region, region), emptyList())
        val parentToChild = IntArray(4) { -1 }
        val result = RegionalSourceAllocation().allocate(
            RegionalSourceAllocationInput(
                count = 4,
                physicalInventory = listOf(
                    PhysicalCellInventory(
                        cell = 1,
                        precipitationM3PerYear = 100.0,
                        lossesM3PerYear = 20.0,
                        lakeId = "lake:fixture",
                        lakePrecipitationM3PerYear = 20.0,
                        lakeLossesM3PerYear = 4.0,
                        physicalAreaM2 = 250_000.0
                    )
                ),
                ownership = ownership,
                region = region,
                parentToChild = parentToChild,
                childCellsByAnchor = mapOf(1 to listOf(0, 1)),
                grid = RegionalSourceGrid(
                    OwnedRegionBounds(region, 0.0, 0.0, 500.0, 500.0),
                    width = 2,
                    height = 2,
                    childSizeM = 250,
                    parentSpacingM = 250.0,
                    parentSize = 2
                )
            )
        )

        assertEquals(1, parentToChild[1])
        assertArrayEquals(doubleArrayOf(40.0, 40.0, 0.0, 0.0), result.precipitationM3PerYear)
        assertArrayEquals(doubleArrayOf(8.0, 8.0, 0.0, 0.0), result.lossesM3PerYear)
        assertArrayEquals(doubleArrayOf(32.0, 32.0, 0.0, 0.0), result.localNetRunoffM3PerYear)
        assertEquals(setOf(1), result.physicalSourceParentsByChild[0])
        assertEquals(setOf(1), result.physicalSourceParentsByChild[1])
        assertEquals(40.0, result.physicalTermsByChildParent[0].getValue(1)[0])
        assertEquals(8.0, result.physicalTermsByChildParent[1].getValue(1)[1])
        assertTrue(result.physicalSourceParentsByChild[2].isEmpty())
    }
}
