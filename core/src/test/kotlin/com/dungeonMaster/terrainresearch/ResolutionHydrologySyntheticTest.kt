package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.HydrologyResolver
import com.dungeonMaster.generation.Lake
import com.dungeonMaster.generation.NoiseFields
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.hypot

class ResolutionHydrologySyntheticTest {
    private val extent = 350_000.0

    @Test fun `physical annual runoff is conserved when flat world is refined`() {
        val totals = listOf(175,350,700).map { n ->
            val fields = fields(n) { _,_->0.5f }
            val result = HydrologyResolver.resolve(fields,config(n))
            assertNoFlowCycles(result.downstream)
            assertTrue(result.localRunoffM3PerYear.all { it >= 0f && it.isFinite() })
            assertTrue(result.accumulation.all { it >= 0f && it.isFinite() })
            assertTrue(result.lakes.all { it.volumeM3 >= 0.0 })
            val outletFlow = result.downstream.indices.filter { result.downstream[it] < 0 }.sumOf { result.accumulation[it].toDouble() }
            assertEquals(0.0,(outletFlow-result.localRunoffM3PerYear.sumOf { it.toDouble() }) / outletFlow.coerceAtLeast(1.0),1e-5)
            result.localRunoffM3PerYear.sumOf { it.toDouble() }
        }
        assertEquals(totals.first(),totals[1],totals.first()*1e-5)
        assertEquals(totals.first(),totals[2],totals.first()*1e-5)
    }

    @Test fun `closed analytic bowl has physical positive depression volume at all resolutions`() {
        val potentials = listOf(175,350,700).map { n ->
            val fields=fields(n) { x,y ->
                val meters=extent/n
                val radius=hypot((x+0.5-n/2.0)*meters,(y+0.5-n/2.0)*meters)
                when {
                    radius<=5_000.0 -> 0.40f + (0.35f*(radius/5_000.0)).toFloat()
                    radius<=10_000.0 -> 0.75f - (0.15f*((radius-5_000.0)/5_000.0)).toFloat()
                    else -> 0.60f - (0.10f*((radius-10_000.0)/(extent/2.0-10_000.0)).coerceIn(0.0,1.0)).toFloat()
                }
            }
            val result=HydrologyResolver.resolve(fields,config(n))
            assertTrue(result.basins.isNotEmpty(),"expected an enclosed bowl at ${n}x$n")
            assertTrue(result.basins.all { it.maximumVolumeM3 > 0.0 })
            result.basins.sumOf { it.maximumVolumeM3 }
        }
        assertTrue(potentials.all { it > 0.0 })
        assertTrue(potentials.max()/potentials.min()<1.8,"bowl volume should remain comparable in physical units: $potentials")
    }

    @Test fun `a downstream cell in a modeled lake is classified by lake spill state`() {
        val downstream = intArrayOf(-1, 2, -1, -1)
        val lakeIds = intArrayOf(-1, 7, -1, -1)
        val spilling = lake(id = 7, outlet = 2, endorheic = false, overflow = 25.0)
        val endorheic = lake(id = 7, outlet = 2, endorheic = true, overflow = 0.0)

        assertEquals(ModeledLakeEndpoint.LAKE_INLET,
            RiverEndpointClassification.modeledLakeEndpoint(1, downstream, lakeIds, listOf(spilling)))
        assertEquals(ModeledLakeEndpoint.ENDORHEIC_SINK,
            RiverEndpointClassification.modeledLakeEndpoint(1, downstream, lakeIds, listOf(endorheic)))
        assertEquals(ModeledLakeEndpoint.INVALID_LAKE_CONNECTION,
            RiverEndpointClassification.modeledLakeEndpoint(1, downstream, lakeIds, emptyList()))
        assertEquals(ModeledLakeEndpoint.INVALID_LAKE_CONNECTION,
            RiverEndpointClassification.modeledLakeEndpoint(1, downstream, lakeIds,
                listOf(lake(id = 7, outlet = 1, endorheic = false, overflow = 25.0))))
    }

    @Test fun `D8 audit accepts outlet chains and detects invalid receivers and cycles`() {
        val outletChain = D8GraphAudit.inspect(intArrayOf(1, 2, 3, -1, 2))
        assertEquals(0, outletChain.invalidReferenceCount)
        assertEquals(0, outletChain.cycleCount)

        val defective = D8GraphAudit.inspect(intArrayOf(1, 2, 1, 8, -2))
        assertEquals(2, defective.invalidReferenceCount)
        assertEquals(1, defective.cycleCount)
    }

    private fun lake(id: Int, outlet: Int, endorheic: Boolean, overflow: Double) = Lake(
        id = id, basinId = 0, cells = intArrayOf(1), surfaceElevationMeters = 100f,
        volumeM3 = 1_000.0, areaCells = 1, inflowM3PerYear = 100.0,
        precipitationM3PerYear = 20.0, evaporationLossM3PerYear = 30.0,
        infiltrationLossM3PerYear = 10.0, overflowM3PerYear = overflow,
        outletCell = outlet, endorheic = endorheic, equilibriumResidualM3PerYear = 0.0
    )

    private fun fields(size:Int,height:(Int,Int)->Float):NoiseFields {
        val h=Array(size) { y->FloatArray(size) { x->height(x,y) } }
        val scalar=Array(size) { FloatArray(size) { 0.5f } }
        val precip=Array(size) { FloatArray(size) { 1_000f } }
        val evap=Array(size) { FloatArray(size) { 200f } }
        val infiltration=Array(size) { FloatArray(size) { 100f } }
        val landness=Array(size) { FloatArray(size) { 1f } }
        val land=Array(size) { BooleanArray(size) { true } }
        return NoiseFields(h,scalar,scalar,precip,evap,infiltration,landness,land)
    }

    private fun config(size:Int):HydrologyConfig {
        val cell=(extent/size).toFloat()
        return HydrologyConfig(cellSizeMeters=cell,minimumLakeAreaCells=ResolutionResearchMath.minimumLakeAreaCells(3,2_000.0,cell.toDouble()))
    }

    private fun assertNoFlowCycles(downstream:IntArray) {
        for(start in downstream.indices) {
            var current=start;var steps=0
            while(current>=0) { current=downstream[current];steps++;assertTrue(steps<=downstream.size,"cycle from cell $start") }
        }
    }
}
