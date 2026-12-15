package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalDrainageResolverTest {
    @Test
    fun `mandatory corridor cannot capture runoff owned by another outlet`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(5, 1, doubleArrayOf(0.0, 1.0, 2.0, 1.0, 0.0)), RegionalDrainageFlowSources(doubleArrayOf(0.0, 0.0, 10.0, 0.0, 0.0)), RegionalDrainageConstraints(setOf(0, 4), mapOf(2 to 3, 3 to 4), routingAnchorByCell = intArrayOf(0, 0, 0, 4, 4))))

        assertEquals("UNSATISFIED_CONSTRAINTS", result.status)
        assertTrue(result.message.orEmpty().contains("Child source 2 (anchor 0) drains to 4; expected 0"))
    }

    @Test
    fun `flat terrain drains every cell to an explicit outlet and conserves water`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 3, DoubleArray(9) { 10.0 }), RegionalDrainageFlowSources(DoubleArray(9)), RegionalDrainageConstraints(setOf(8))))
        assertEquals("PASS", result.status, result.message)
        assertTrue(result.downstream.all { it == -1 || it in 0..8 })
        assertEquals(0.0, result.regionalResidualM3PerYear)
        assertEquals(0.0, result.nodeResidualM3PerYear.maxOf { kotlin.math.abs(it) })
    }

    @Test
    fun `sloped fixture accumulates analytically known runoff`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, doubleArrayOf(3.0, 2.0, 1.0)), RegionalDrainageFlowSources(doubleArrayOf(2.0, 3.0, 5.0)), RegionalDrainageConstraints(setOf(2), mapOf(0 to 1, 1 to 2), 5.0)))
        assertEquals("PASS", result.status)
        assertEquals(10.0, result.accumulationM3PerYear[2])
        assertTrue(2 in result.riverCells)
    }

    @Test
    fun `imported water is injected exactly once and invalid cycles are rejected`() {
        val routed = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 2, DoubleArray(4) { 1.0 }), RegionalDrainageFlowSources(DoubleArray(4) { 1.0 }, mapOf(0 to 7.0)), RegionalDrainageConstraints(setOf(3))))
        assertEquals("PASS", routed.status)
        assertEquals(11.0, routed.accumulationM3PerYear[3])
        assertEquals(0.0, routed.regionalResidualM3PerYear)

        val impossible = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 1.0)), RegionalDrainageFlowSources(doubleArrayOf(0.0, 0.0)), RegionalDrainageConstraints(setOf(1), mapOf(0 to 1, 1 to 0))))
        assertEquals("UNSATISFIED_CONSTRAINTS", impossible.status)
    }

    @Test
    fun `incoming and outgoing river fixture preserves parent chain and adds local tributary`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 2, DoubleArray(6) { 4.0 }), RegionalDrainageFlowSources(doubleArrayOf(2.0, 3.0, 0.0, 1.0, 0.0, 0.0), mapOf(0 to 10.0)), RegionalDrainageConstraints(setOf(5), mapOf(0 to 1, 1 to 2, 2 to 5, 3 to 4, 4 to 5), 5.0)))
        assertEquals("PASS", result.status)
        assertEquals(16.0, result.accumulationM3PerYear[5])
        assertEquals(1, result.downstream[0])
        assertEquals(5, result.downstream[2])
    }

    @Test
    fun `multiple tributaries and independent drainage destinations balance per node`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(4, 3, DoubleArray(12) { 8.0 }), RegionalDrainageFlowSources(DoubleArray(12) { if (it in setOf(0, 1, 2, 3, 6, 7, 10, 11)) 1.0 else 0.0 }), RegionalDrainageConstraints(setOf(2, 11), mapOf(0 to 1, 1 to 2, 6 to 2, 3 to 7, 7 to 11, 10 to 11))))
        assertEquals("PASS", result.status, result.message)
        assertEquals(0.0, result.regionalResidualM3PerYear)
        assertTrue(result.nodeResidualM3PerYear.all { kotlin.math.abs(it) <= 1.0 })
        assertEquals(4.0, result.accumulationM3PerYear[2])
        assertEquals(4.0, result.accumulationM3PerYear[11])
    }

    @Test
    fun `diffuse and diagonal boundary crossings use the same conservative graph`() {
        val diagonal = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 3, DoubleArray(9) { 2.0 }), RegionalDrainageFlowSources(DoubleArray(9), mapOf(0 to 4.0)), RegionalDrainageConstraints(setOf(8), mapOf(0 to 4, 4 to 8), 5.0)))
        assertEquals("PASS", diagonal.status)
        assertTrue(0 !in diagonal.riverCells)
        assertTrue(8 !in diagonal.riverCells)
        assertEquals(4.0, diagonal.accumulationM3PerYear[8])
    }

    @Test
    fun `partial edge regions and independent generation order are deterministic`() {
        fun generate() = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 2, doubleArrayOf(5.0, 4.0, 3.0, 6.0, 4.0, 1.0)), RegionalDrainageFlowSources(DoubleArray(6) { (it + 1).toDouble() }), RegionalDrainageConstraints(setOf(2, 5))))
        val west = generate(); val east = generate()
        assertEquals("PASS", west.status)
        assertTrue(west.downstream.contentEquals(east.downstream))
        assertTrue(west.accumulationM3PerYear.contentEquals(east.accumulationM3PerYear))
        assertEquals(21.0, west.terminalCells.sumOf { west.accumulationM3PerYear[it] })
    }

    @Test
    fun `accounting-only lake volume is not a physical import`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 2, DoubleArray(4) { 1.0 }), RegionalDrainageFlowSources(doubleArrayOf(2.0, 0.0, 0.0, 0.0)), RegionalDrainageConstraints(setOf(3), riverThresholdM3PerYear = 1.0)))
        assertEquals("PASS", result.status)
        assertEquals(2.0, result.accumulationM3PerYear[3])
    }

    @Test
    fun `unmatched mandatory boundary receiver is explicitly unsupported`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, DoubleArray(3)), RegionalDrainageFlowSources(DoubleArray(3)), RegionalDrainageConstraints(setOf(2), mapOf(0 to 1))))
        assertEquals("UNSATISFIED_CONSTRAINTS", result.status)
    }

    @Test
    fun `conditioning limit violation stays unsatisfied and reports the raise`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(0.0, 200.0)), RegionalDrainageFlowSources(doubleArrayOf(1.0, 0.0)), RegionalDrainageConstraints(setOf(1), mapOf(0 to 1), maxConditioningM = 100.0)))
        assertEquals("UNSATISFIED_CONSTRAINTS", result.status)
        assertEquals(200.01, result.maximumConditioningM, 1e-9)
        assertTrue(result.message.orEmpty().contains("exceeds limit 100.0 m"))
    }

    @Test
    fun `bounded mixed breach preserves the routed D8 destination while sharing cut and fill`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(0.0, 150.0)), RegionalDrainageFlowSources(doubleArrayOf(9.0, 0.0)), RegionalDrainageConstraints(setOf(1), mapOf(0 to 1), maxConditioningM = 100.0)))
        assertEquals("PASS", result.status, result.message)
        assertEquals("BOUNDED_MIXED_BREACH", result.conditioningMode)
        assertTrue(result.maximumConditioningM <= 100.0)
        assertTrue(result.conditionedElevationM[0] > 0.0)
        assertTrue(result.conditionedElevationM[1] < 150.0)
        assertTrue(result.conditionedElevationM[0] > result.conditionedElevationM[1])
        assertEquals(9.0, result.accumulationM3PerYear[1])
        assertEquals(0.0, result.regionalResidualM3PerYear)
    }

    @Test
    fun `breach alternative rejects a cut that exceeds the same conditioning cap`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(0.0, 250.0)), RegionalDrainageFlowSources(doubleArrayOf(1.0, 0.0)), RegionalDrainageConstraints(setOf(1), mapOf(0 to 1), maxConditioningM = 100.0)))
        assertEquals("UNSATISFIED_CONSTRAINTS", result.status)
        assertTrue(result.message.orEmpty().contains("NOT_FEASIBLE_WITHIN_100.0m"))
    }

    @Test
    fun `river may originate inside a region from local precipitation runoff`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, doubleArrayOf(3.0, 2.0, 1.0)), RegionalDrainageFlowSources(doubleArrayOf(9.0, 0.0, 0.0)), RegionalDrainageConstraints(setOf(2), mapOf(0 to 1, 1 to 2), 8.0)))
        assertEquals("PASS", result.status, result.message)
        assertEquals(9.0, result.accumulationM3PerYear[2])
        assertTrue(0 in result.riverCells)
    }

    @Test
    fun `multiple incoming transfers and local runoff join once at the authoritative outlet`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 3, DoubleArray(9) { 5.0 }), RegionalDrainageFlowSources(doubleArrayOf(0.0, 2.0, 0.0, 0.0, 0.0, 0.0, 0.0, 3.0, 0.0), mapOf(0 to 7.0, 6 to 11.0)), RegionalDrainageConstraints(setOf(8), mapOf(0 to 1, 1 to 2, 2 to 5, 5 to 8, 6 to 7, 7 to 8))))
        assertEquals("PASS", result.status, result.message)
        assertEquals(23.0, result.accumulationM3PerYear[8])
    }

    @Test
    fun `two separate physical drainage destinations remain separate`() {
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(4, 1, doubleArrayOf(4.0, 3.0, 4.0, 3.0)), RegionalDrainageFlowSources(doubleArrayOf(5.0, 0.0, 7.0, 0.0)), RegionalDrainageConstraints(setOf(1, 3), mapOf(0 to 1, 2 to 3))))
        assertEquals("PASS", result.status, result.message)
        assertEquals(5.0, result.accumulationM3PerYear[1])
        assertEquals(7.0, result.accumulationM3PerYear[3])
    }

    @Test
    fun `redistributed parent runoff is represented exactly once across child cells`() {
        val sources = DoubleArray(64) { 125_000.0 }
        val result = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(8, 8, DoubleArray(64) { 10.0 }), RegionalDrainageFlowSources(sources), RegionalDrainageConstraints(setOf(63))))
        assertEquals("PASS", result.status, result.message)
        assertEquals(sources.sum(), result.terminalCells.sumOf { result.accumulationM3PerYear[it] })
    }
}
