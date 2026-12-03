package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HierarchyPhase3ATest {
    @Test fun regionBoundsAndWaterBudgetUsePhysicalUnits() {
        val b = RegionBounds(16_000.0, 32_000.0, 16_000.0, 16_000.0)
        assertEquals(32_000.0, b.minX + b.width)
        assertEquals(7.0, WaterBudget(10.0, 5.0, 8.0).residual)
        assertEquals(0.0, WaterBudget(10.0, 5.0, 15.0).residual)
    }

    @Test fun neighboringRegionCoordinatesShareTheSameCellBoundary() {
        val left = RegionBounds(0.0, 0.0, 16_000.0, 16_000.0)
        val right = RegionBounds(16_000.0, 0.0, 16_000.0, 16_000.0)
        assertEquals(left.minX + left.width, right.minX, 0.0)
        assertEquals(64, (left.width / 250).toInt())
        assertEquals(128, (left.width / 125).toInt())
    }

    @Test fun parentElevationInterpolationAndDetailAreRepeatable() {
        val world = WorldModelGenerator(175).generate(WorldSeed(24301L))
        val bounds = RegionBounds(16_000.0, 16_000.0, 16_000.0, 16_000.0)
        val a = HierarchyPhase3A.refine(world, bounds, 250)
        val b = HierarchyPhase3A.refine(world, bounds, 250)
        assertEquals(a.contentHash, b.contentHash)
        assertArrayEquals(a.elevationM, b.elevationM)
        assertEquals(64, a.widthCells)
        assertEquals("NO_VISIBLE_RIVER_PORTS", a.status)
        val west=RegionBounds(16_000.0,16_000.0,16_000.0,16_000.0)
        val east=RegionBounds(32_000.0,16_000.0,16_000.0,16_000.0)
        for (i in 0..8) {
            val y=west.minY+west.height*i/8.0
            assertEquals(HierarchyPhase3A.sampleForRegion(world,west,32_000.0,y),
                HierarchyPhase3A.sampleForRegion(world,east,32_000.0,y),0.0)
        }
        val eastGeneratedFirst=HierarchyPhase3A.refine(world,east,250)
        val westGeneratedAfter=HierarchyPhase3A.refine(world,west,250)
        val eastGeneratedAfter=HierarchyPhase3A.refine(world,east,250)
        assertEquals(a.contentHash,westGeneratedAfter.contentHash)
        assertEquals(eastGeneratedFirst.contentHash,eastGeneratedAfter.contentHash)
    }

    @Test fun resolutionVariantsPreserveParentSampleSeparatelyFromDetail() {
        val world = WorldModelGenerator(175).generate(WorldSeed(24301L))
        val bounds = RegionBounds(0.0, 0.0, 16_000.0, 16_000.0)
        val fine = HierarchyPhase3A.refine(world, bounds, 125)
        assertTrue(fine.elevationM.indices.all { kotlin.math.abs(fine.elevationM[it] - fine.parentElevationM[it]) <= 16.0 })
        assertEquals(128, fine.widthCells)
    }

    @Test fun straightAndDiagonalMandatoryConnectionsRouteAcrossSyntheticRaster() {
        for ((source,target) in listOf(12 to 15, 0 to 15)) {
            val z=DoubleArray(16){(it%4+it/4).toDouble()}
            val route=ConstrainedRegionalRouter.route(4,4,z,listOf(RequiredRegionalConnection("r$source",source,target)))
            assertTrue(route.satisfied,route.failure)
            assertEquals(0,route.cycleCount)
            assertEquals(target,route.paths.getValue("r$source").last())
        }
    }

    @Test fun multipleInflowsCanJoinOneMandatoryOutletWithoutCycles() {
        val z=DoubleArray(25){(it%5).toDouble()}
        val route=ConstrainedRegionalRouter.route(5,5,z,listOf(
            RequiredRegionalConnection("north",2,22),RequiredRegionalConnection("west",10,22)))
        assertTrue(route.satisfied,route.failure)
        assertEquals(2,route.paths.size)
        assertEquals(0,route.cycleCount)
    }

    @Test fun flatTerrainIsConditionedExplicitlyAndImpossibleRoutesFail() {
        val flat=DoubleArray(36){100.0}
        val route=ConstrainedRegionalRouter.route(6,6,flat,listOf(RequiredRegionalConnection("flat",0,35)))
        assertTrue(route.satisfied,route.failure)
        assertTrue(route.maxRaiseM>0)
        assertTrue(route.paths.getValue("flat").toList().zipWithNext().all { (a,b)->route.conditionedHeightM[a]>route.conditionedHeightM[b] })
        val impossible=ConstrainedRegionalRouter.route(6,6,flat,listOf(RequiredRegionalConnection("outside",0,36)))
        assertFalse(impossible.satisfied)
        assertTrue(impossible.failure!!.contains("outside"))
    }

    @Test fun versionedSnapshotsAndRegionContractsDefensivelyFreezeCollections() {
        val world=WorldModelGenerator(175).generate(WorldSeed(24301L))
        val snapshot=HierarchyPhase3A.snapshot(world)
        assertEquals(1,snapshot.version)
        assertEquals(175*175,snapshot.downstream.size)
        assertThrows(UnsupportedOperationException::class.java) { (snapshot.downstream as MutableList<Int>).add(-1) }
        val contract=HierarchyPhase3A.contract(world,RegionBounds(16_000.0,16_000.0,16_000.0,16_000.0))
        assertEquals(1,contract.version)
        assertThrows(UnsupportedOperationException::class.java) { (contract.parentCellIds as MutableList<Int>).add(-1) }
    }

    @Test fun neighboringRegionContractsRepeatTheSameGlobalRiverPort() {
        val world=WorldModelGenerator(175).generate(WorldSeed(24301L))
        var match:Pair<BoundaryRiverPort,BoundaryRiverPort>?=null
        val width=16_000.0; val slots=(350_000/width).toInt()
        loop@ for(y in 0 until slots) for(x in 0 until slots-1) {
            val west=RegionBounds(x*width,y*width,width,width)
            val east=RegionBounds((x+1)*width,y*width,width,width)
            val a=HierarchyPhase3A.contract(world,west).ports.filter{!it.incoming}
            val b=HierarchyPhase3A.contract(world,east).ports.filter{it.incoming}.associateBy{it.id}
            val shared=a.firstNotNullOfOrNull{p->b[p.id]?.let{p to it}}
            if(shared!=null){match=shared;break@loop}
        }
        assertNotNull(match,"seed 24301 should contain an adjacent regional river crossing")
        val (outgoing,incoming)=match!!
        assertEquals(outgoing.id,incoming.id)
        assertEquals(outgoing.riverId,incoming.riverId)
        assertEquals(outgoing.x,incoming.x,0.0)
        assertEquals(outgoing.y,incoming.y,0.0)
        assertEquals(outgoing.annualFlowM3,incoming.annualFlowM3,0.0)
        assertEquals(outgoing.downstreamDestination,incoming.downstreamDestination)
        assertEquals(outgoing.watershedId,incoming.watershedId)
    }
}
