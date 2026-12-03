package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RegionalRiverMetricsTest {
    @Test
    fun `isolated terminal cells have no physical length and are not tributaries`() {
        val metrics = RegionalRiverMetricsResolver.resolve(
            width = 2, height = 1, cellSizeM = 250.0,
            downstream = intArrayOf(-1, 0), accumulationM3PerYear = doubleArrayOf(10.0, 0.0),
            inheritedRiverCells = emptySet(), thresholdM3PerYear = 5.0
        )

        assertEquals(1, metrics.riverCells)
        assertEquals(0, metrics.riverEdges)
        assertEquals(0.0, metrics.physicalRiverLengthM)
        assertEquals(1, metrics.connectedComponents)
        assertEquals(0, metrics.newTributaryComponents)
        assertEquals(0.0, metrics.newTributaryLengthM)
    }

    @Test
    fun `connected new segment joins inherited river and counts diagonal length`() {
        val metrics = RegionalRiverMetricsResolver.resolve(
            width = 3, height = 2, cellSizeM = 100.0,
            downstream = intArrayOf(4, -1, -1, 4, 5, -1),
            accumulationM3PerYear = DoubleArray(6) { 20.0 },
            inheritedRiverCells = setOf(4, 5), thresholdM3PerYear = 10.0
        )

        assertEquals(3, metrics.riverEdges)
        assertEquals(100.0 * (kotlin.math.sqrt(2.0) + 2.0), metrics.physicalRiverLengthM, 1e-9)
        assertEquals(2, metrics.newTributaryComponents)
        assertEquals(2, metrics.newTributaryCells)
        assertEquals(100.0 * (kotlin.math.sqrt(2.0) + 1.0), metrics.newTributaryLengthM, 1e-9)
    }

    @Test
    fun `confluence is counted and smaller research threshold reveals a connected tributary`() {
        val downstream = intArrayOf(4, 4, -1, -1, 5, -1)
        val accumulation = doubleArrayOf(2.0, 2.0, 0.0, 0.0, 4.0, 4.0)
        val inherited = setOf(5)

        val global = RegionalRiverMetricsResolver.resolve(3, 2, 250.0, downstream, accumulation, inherited, 5.0)
        val research = RegionalRiverMetricsResolver.resolve(3, 2, 250.0, downstream, accumulation, inherited, 1.0)

        assertEquals(0, global.newTributaryComponents)
        assertEquals(1, research.confluences)
        assertEquals(1, research.newTributaryComponents)
        assertEquals(3, research.newTributaryCells)
        assertEquals(250.0 * (kotlin.math.sqrt(2.0) + 2.0), research.newTributaryLengthM, 1e-9)
    }
}
