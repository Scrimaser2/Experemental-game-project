package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TerrainNoiseResearchTest {
    @Test fun `rms calibration is deterministic and handles zero variance explicitly`() {
        assertEquals(1.0, NoiseCalibrator.coefficient(listOf(floatArrayOf(-1f, 1f))), 1e-12)
        assertEquals(0.5, NoiseCalibrator.coefficient(listOf(floatArrayOf(-2f, 2f)), 1.0), 1e-12)
        assertThrows(IllegalArgumentException::class.java) { NoiseCalibrator.coefficient(listOf(floatArrayOf(3f, 3f))) }
        assertEquals(NoiseCalibrator.coefficient(listOf(floatArrayOf(-1f, 1f))), NoiseCalibrator.coefficient(listOf(floatArrayOf(-1f, 1f))))
    }

    @Test fun `factorial noise configs are deterministic and preserve production A`() {
        val seed = WorldSeed(24301L)
        val production = NoiseFields.generate(32, seed)
        val factorA = NoiseFields.generate(32, seed, TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.COUPLED)
        assertEquals(production, factorA)
        assertTrue(production.noiseContribution.isEmpty())
        assertTrue(NoiseFields.generate(32, seed, TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.COUPLED, captureNoiseContribution = true).noiseContribution.isNotEmpty())
        for (config in TerrainNoiseConfig.entries) {
            val first = NoiseFields.generate(32, seed, config, TerrainClimateMode.CONTROLLED, 0.8f)
            val second = NoiseFields.generate(32, seed, config, TerrainClimateMode.CONTROLLED, 0.8f)
            assertEquals(first, second)
        }
        val b = NoiseFields.generate(32, seed, TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE, TerrainClimateMode.CONTROLLED)
        val d = NoiseFields.generate(32, seed, TerrainNoiseConfig.SIMPLEX_FBM5, TerrainClimateMode.CONTROLLED)
        assertFalse(b.height.contentDeepEquals(d.height))
    }
    @Test fun `research baseline is exactly production and repeatable`() {
        val seed = WorldSeed(24301L)
        val production = NoiseFields.generate(48, seed)
        val research = NoiseFields.generate(48, seed, TerrainNoiseVariant.VALUE_BASELINE, TerrainClimateMode.COUPLED)
        assertEquals(production, research)
        assertEquals(research, NoiseFields.generate(48, seed, TerrainNoiseVariant.VALUE_BASELINE, TerrainClimateMode.COUPLED))
    }

    @Test fun `controlled alternatives share land climate and independent deterministic fields`() {
        val seed = WorldSeed(127L)
        val a = NoiseFields.generate(48, seed, TerrainNoiseVariant.VALUE_BASELINE, TerrainClimateMode.CONTROLLED)
        val b = NoiseFields.generate(48, seed, TerrainNoiseVariant.OPENSIMPLEX2, TerrainClimateMode.CONTROLLED)
        val c = NoiseFields.generate(48, seed, TerrainNoiseVariant.OPENSIMPLEX2_RIDGED, TerrainClimateMode.CONTROLLED)
        assertTrue(a.landMask.contentDeepEquals(b.landMask))
        assertTrue(a.temperature.contentDeepEquals(b.temperature))
        assertTrue(a.moisture.contentDeepEquals(b.moisture))
        assertTrue(a.precipitationMmPerYear.contentDeepEquals(b.precipitationMmPerYear))
        assertTrue(b.height.contentDeepEquals(NoiseFields.generate(48, seed, TerrainNoiseVariant.OPENSIMPLEX2, TerrainClimateMode.CONTROLLED).height))
        assertFalse(a.height.contentDeepEquals(b.height))
        assertFalse(b.height.contentDeepEquals(c.height))
        assertTrue(c.height.all { row -> row.all { it.isFinite() && it in 0f..1f } })
    }
}
