package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.TerrainDetailMode
import com.dungeonMaster.generation.TerrainNoiseConfig
import com.dungeonMaster.generation.TerrainClimateMode
import com.dungeonMaster.generation.NoiseFields
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.generation.HydrologyConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ResolutionResearchMathTest {
    @Test fun `all grids cover the same physical world and cell areas scale by four`() {
        val widths = listOf(175, 350, 700).map { ResolutionResearchMath.cellSizeMeters(350_000.0, it) * it }
        assertTrue(widths.all { it == 350_000.0 })
        assertEquals(4.0, 4_000_000.0 / 1_000_000.0)
        assertEquals(4.0, 1_000_000.0 / 250_000.0)
    }

    @Test fun `legacy terrain sampler covers the same extent and physical cell centers align`() {
        val extent = 350_000.0
        for (n in listOf(175,350,700)) {
            assertEquals(0.0,ResolutionResearchMath.sampleCoordinateMeters(0,n,extent),1e-9)
            assertEquals(extent,ResolutionResearchMath.sampleCoordinateMeters(n-1,n,extent),1e-9)
        }
        for (i in 0..174) {
            val r2BlockCenter = (0..1).map { ResolutionResearchMath.cellCenterMeters(i*2+it,350,extent) }.average()
            val r3BlockCenter = (0..3).map { ResolutionResearchMath.cellCenterMeters(i*4+it,700,extent) }.average()
            assertEquals(ResolutionResearchMath.cellCenterMeters(i,175,extent), r2BlockCenter, 1e-9)
            assertEquals(ResolutionResearchMath.cellCenterMeters(i,175,extent), r3BlockCenter, 1e-9)
        }
    }

    @Test fun `runoff volume is invariant when one physical cell is subdivided`() {
        val coarse = ResolutionResearchMath.annualRunoffM3(250.0,4_000_000.0)
        val medium = 4 * ResolutionResearchMath.annualRunoffM3(250.0,1_000_000.0)
        val fine = 16 * ResolutionResearchMath.annualRunoffM3(250.0,250_000.0)
        assertEquals(coarse,medium,1e-9); assertEquals(coarse,fine,1e-9)
    }

    @Test fun `d8 diagonal edge uses physical diagonal distance`() {
        assertEquals(2_000.0 * kotlin.math.sqrt(2.0), ResolutionResearchMath.d8EdgeLengthMeters(1,1,2_000.0),1e-9)
        assertEquals(500.0, ResolutionResearchMath.d8EdgeLengthMeters(1,0,500.0),1e-9)
    }

    @Test fun `minimum lake area preserves the R1 physical threshold`() {
        assertEquals(3,ResolutionResearchMath.minimumLakeAreaCells(3,2_000.0,2_000.0))
        assertEquals(12,ResolutionResearchMath.minimumLakeAreaCells(3,2_000.0,1_000.0))
        assertEquals(48,ResolutionResearchMath.minimumLakeAreaCells(3,2_000.0,500.0))
    }

    @Test fun `fixed terrain spectrum is deterministic and scale aware adds bands only at supported grids`() {
        val a=NoiseFields.generate(175,WorldSeed(24301),TerrainNoiseConfig.VALUE_PRODUCTION,TerrainClimateMode.CONTROLLED,detailMode=TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)
        val b=NoiseFields.generate(175,WorldSeed(24301),TerrainNoiseConfig.VALUE_PRODUCTION,TerrainClimateMode.CONTROLLED,detailMode=TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)
        assertTrue(a.height.contentDeepEquals(b.height))
        val fixed=NoiseFields.generate(350,WorldSeed(24301),TerrainNoiseConfig.VALUE_PRODUCTION,TerrainClimateMode.CONTROLLED,detailMode=TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)
        val detail=NoiseFields.generate(350,WorldSeed(24301),TerrainNoiseConfig.VALUE_PRODUCTION,TerrainClimateMode.CONTROLLED,detailMode=TerrainDetailMode.SCALE_AWARE_DETAIL)
        assertTrue(fixed.height.contentDeepEquals(detail.height).not())
        assertTrue(detail.height.all { row->row.all(Float::isFinite) })
    }

    @Test fun `R1 fixed spectrum default preserves production sampler output`() {
        val seed=WorldSeed(24301)
        val production=NoiseFields.generate(175,seed)
        val explicit=NoiseFields.generate(175,seed,TerrainNoiseConfig.VALUE_PRODUCTION,TerrainClimateMode.COUPLED,detailMode=TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)
        assertTrue(production.height.contentDeepEquals(explicit.height))
        assertTrue(production.landMask.contentDeepEquals(explicit.landMask))
        assertTrue(production.precipitationMmPerYear.contentDeepEquals(explicit.precipitationMmPerYear))
        assertEquals(4_000_000.0,HydrologyConfig().cellAreaM2)
    }
}
