package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class Phase2FSpatialTest {
    @Test fun identicalFieldsAndLegacyEndpoints() {
        val g = Phase2FSpatial.Grid(3, 3, 1000.0, 1000.0)
        assertEquals(500.0, g.sample(1, 1).x)
        val f = arrayOf(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1.0, 2.0, 3.0), doubleArrayOf(2.0, 3.0, 4.0))
        assertEquals(2.0, Phase2FSpatial.bilinear(f, g, Phase2FSpatial.Point(500.0, 500.0)))
        assertEquals(0.0, Phase2FSpatial.errorStats(doubleArrayOf(1.0, 2.0), doubleArrayOf(1.0, 2.0)).rmse)
    }
    @Test fun shiftedRiverDistanceIsPhysical() {
        val river = listOf(Phase2FSpatial.Point(100.0, 0.0), Phase2FSpatial.Point(100.0, 100.0))
        assertEquals(50.0, Phase2FSpatial.nearestPolylineDistance(Phase2FSpatial.Point(150.0, 50.0), river))
    }
    @Test fun areaResamplingAndTopologyEvents() {
        val src = Phase2FSpatial.Raster(Phase2FSpatial.Grid(2, 2, 2.0, 2.0), arrayOf(arrayOf(1, 1), arrayOf(2, 2)))
        val down = Phase2FSpatial.areaMajority(src, Phase2FSpatial.Grid(1 + 1, 1 + 1, 2.0, 2.0))
        assertEquals(1, down[0][0]); assertEquals(1, down[0][1]); assertEquals(2, down[1][0])
        val events = Phase2FSpatial.objectOverlaps(listOf(setOf(1, 2, 3, 4)), listOf(setOf(1, 2), setOf(3, 4)))
        assertEquals(2, events.size) // one-to-many split preserved
    }
    @Test fun samePhysicalLakeAtDifferentRasterResolutionsHasFullCoverageAgreement() {
        val fineGrid = Phase2FSpatial.Grid(4, 4, 4000.0, 4000.0)
        val fine = Phase2FSpatial.Raster(fineGrid, Array(4) { Array(4) { true } })
        val coarse = Phase2FSpatial.areaMajority(fine, Phase2FSpatial.Grid(2, 2, 4000.0, 4000.0))
        val coarseMask = Array(2) { y -> BooleanArray(2) { x -> coarse[y][x] } }
        assertEquals(1.0, Phase2FSpatial.maskOverlap(coarseMask, Array(2) { BooleanArray(2) { true } }).iou)
    }
    @Test fun unreachableAndPhysicalRouteCost() {
        val costs = arrayOf(doubleArrayOf(0.0, 5.0, Double.POSITIVE_INFINITY), doubleArrayOf(5.0, 0.0, Double.POSITIVE_INFINITY), doubleArrayOf(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0))
        assertEquals(5.0, Phase2FSpatial.shortestPath(costs, 0, 1))
        assertNull(Phase2FSpatial.shortestPath(costs, 0, 2))
        val coarseRoute = Phase2FSpatial.shortestPath(arrayOf(doubleArrayOf(0.0, 1000.0), doubleArrayOf(1000.0, 0.0)), 0, 1)
        val fineRoute = Phase2FSpatial.shortestPath(arrayOf(doubleArrayOf(0.0, 500.0, Double.POSITIVE_INFINITY), doubleArrayOf(500.0, 0.0, 500.0), doubleArrayOf(Double.POSITIVE_INFINITY, 500.0, 0.0)), 0, 2)
        assertEquals(coarseRoute, fineRoute)
    }
    @Test fun lakeSplitMergeAndCatchmentOverlapRemainManyToMany() {
        val oneToTwo = Phase2FSpatial.objectOverlaps(listOf(setOf(0, 1, 2, 3)), listOf(setOf(0, 1), setOf(2, 3)))
        val twoToOne = Phase2FSpatial.objectOverlaps(listOf(setOf(0, 1), setOf(2, 3)), listOf(setOf(0, 1, 2, 3)))
        assertEquals(2, oneToTwo.size); assertEquals(2, twoToOne.size)
        assertEquals(0.5, Phase2FSpatial.objectOverlaps(listOf(setOf(0, 1, 2)), listOf(setOf(1, 2, 3))).single().third)
    }
    @Test fun crossingCandidatesAndIslandPreservation() {
        assertTrue(Phase2FSpatial.segmentsIntersect(Phase2FSpatial.Point(0.0, 5.0), Phase2FSpatial.Point(10.0, 5.0), Phase2FSpatial.Point(5.0, 0.0), Phase2FSpatial.Point(5.0, 10.0)))
        val components = Phase2FSpatial.components(arrayOf(booleanArrayOf(true, true, false), booleanArrayOf(false, false, false), booleanArrayOf(true, false, true)))
        assertEquals(3, components.count); assertEquals(listOf(2, 1, 1), components.sizes)
    }
    @Test fun physicalTraversalReportsBarrierAndRiverCrossing() {
        val land = BooleanArray(9) { true }; val river = BooleanArray(9) { it % 3 == 1 }
        val height = DoubleArray(9); val biome = IntArray(9)
        val profile = Phase2FSpatial.MovementProfile("synthetic", 0.0, 500.0, 45.0)
        val route = Phase2FSpatial.traverse(MovementGrid(3, 3, 1000.0, height, land, river, biome), MovementEndpoints(3, 5), profile)
        assertTrue(route.reachable); assertEquals(1, route.riverCrossings); assertTrue(route.movementCostMeters >= 2000.0)
        land[5] = false
        assertFalse(Phase2FSpatial.traverse(MovementGrid(3, 3, 1000.0, height, land, river, biome), MovementEndpoints(3, 5), profile).reachable)
    }
}
