package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.terrainresearch.flow.DInfinityFlowRouter
import com.dungeonMaster.terrainresearch.flow.FractionalFlow
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DInfinityFlowRouterTest {
    private fun dem(size: Int = 5, f: (Int, Int) -> Float): FloatArray = FloatArray(size * size) { i -> f(i % size, i / size) }
    private fun route(z: FloatArray, size: Int = 5) = DInfinityFlowRouter.route(size, z, BooleanArray(size * size) { true }, IntArray(size * size), 2_000.0, 3_500.0)

    @Test fun eastAndSouthPlanarSlopesHaveAnalyticDirections() {
        val east = route(dem { x, _ -> 1f - x * .1f })
        assertEquals(0.0, east.byCell[12]!!.directionRadians!!, 1e-9)
        assertNull(east.byCell[12]!!.receiverB)
        assertEquals(1.0, east.byCell[12]!!.weightA, 0.0)
        val south = route(dem { _, y -> 1f - y * .1f })
        assertEquals(3 * Math.PI / 2, south.byCell[12]!!.directionRadians!!, 1e-9)
        val north = route(dem { _, y -> .5f + y * .1f })
        assertEquals(Math.PI / 2, north.byCell[12]!!.directionRadians!!, 1e-9)
    }

    @Test fun analyticPlanesCoverAllOctantsAndSectorBoundaries() {
        for (octant in 0 until 8) {
            val angle = octant * Math.PI / 4.0 + Math.PI / 8.0
            val z = dem { x, y -> (0.5 - 0.1 * (x * kotlin.math.cos(angle) - y * kotlin.math.sin(angle))).toFloat() }
            val actual = route(z).byCell[12]!!.directionRadians!!
            val error = kotlin.math.abs(((actual - angle + 3 * Math.PI) % (2 * Math.PI)) - Math.PI)
            assertTrue(error < 2e-5, "octant=$octant expected=$angle actual=$actual")
        }
        for (degrees in listOf(22.5, 67.5, 112.5)) {
            val angle = Math.toRadians(degrees)
            val z = dem { x, y -> (0.5 - 0.1 * (x * kotlin.math.cos(angle) - y * kotlin.math.sin(angle))).toFloat() }
            val actual = route(z).byCell[12]!!.directionRadians!!
            val error = kotlin.math.abs(((actual - angle + 3 * Math.PI) % (2 * Math.PI)) - Math.PI)
            assertTrue(error < 2e-5, "boundary=$degrees actual=$actual")
        }
    }

    @Test fun primitiveFacetSelectionMatchesObjectReferenceAcrossDeterministicDemSamples() {
        val random = kotlin.random.Random(24301)
        repeat(100) {
            val size = 5
            val z = FloatArray(size * size) { random.nextFloat() }
            z[12] = 1f // ensure the center has a positive downslope candidate
            val graph = route(z, size)
            assertEquals(referenceCenter(z, size), graph.byCell[12], "sample=$it")
        }
    }

    @Test fun rotationsAndReflectionsTransformTheAnalyticDirection() {
        val size = 5; val theta = Math.toRadians(31.0)
        val source = dem { x, y -> (0.5 - .1 * ((x - 2) * kotlin.math.cos(theta) - (y - 2) * kotlin.math.sin(theta))).toFloat() }
        val base = route(source, size).byCell[12]!!.directionRadians!!
        val rotated = FloatArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val nx = 2 + (y - 2); val ny = 2 - (x - 2)
            rotated[ny * size + nx] = source[y * size + x]
        }
        val rotatedAngle = route(rotated, size).byCell[12]!!.directionRadians!!
        assertEquals((base + Math.PI / 2) % (2 * Math.PI), rotatedAngle, 2e-5)
        val reflected = FloatArray(size * size)
        for (y in 0 until size) for (x in 0 until size) reflected[y * size + (4 - x)] = source[y * size + x]
        val reflectedAngle = route(reflected, size).byCell[12]!!.directionRadians!!
        assertEquals(Math.PI - base, reflectedAngle, 2e-5)
    }

    @Test fun graphRejectsInvalidIndicesAndWeights() {
        assertThrows(IllegalArgumentException::class.java) {
            com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph(2, listOf(FractionalFlow(1, 4, null, 1.0, 0.0, 0.0, 1.0)))
        }
        assertThrows(IllegalArgumentException::class.java) { FractionalFlow(0, 1, null, .7, 0.0, 0.0, 1.0) }
        assertThrows(IllegalArgumentException::class.java) { FractionalFlow(0, 1, 1, .5, .5, 0.0, 1.0) }
    }

    @Test fun repeatedRoutingAndAccumulationAreBitwiseDeterministic() {
        val z = dem { x, y -> (0.5 + .03 * x + .07 * y + .01 * x * y).toFloat() }
        val first = route(z); val second = route(z.copyOf())
        assertEquals(first.flows, second.flows)
        val runoff = DoubleArray(25) { it * 13.25 }
        val a = DInfinityFlowRouter.accumulate(first, runoff)
        val b = DInfinityFlowRouter.accumulate(second, runoff.copyOf())
        assertTrue(a.accumulation.contentEquals(b.accumulation))
        assertEquals(a.flowBalance, b.flowBalance)
    }

    /** Direct transcription of the pre-optimization facet selection for independent differential checking. */
    private fun referenceCenter(z: FloatArray, size: Int): FractionalFlow {
        data class D(val dx: Int, val dy: Int, val angle: Double)
        val dirs = listOf(D(1,0,0.0),D(1,-1,Math.PI/4),D(0,-1,Math.PI/2),D(-1,-1,3*Math.PI/4),
            D(-1,0,Math.PI),D(-1,1,5*Math.PI/4),D(0,1,3*Math.PI/2),D(1,1,7*Math.PI/4))
        fun norm(a: Double): Double { val v=a%(2*Math.PI); return if(v<0)v+2*Math.PI else v }
        fun make(a:D,b:D,angle:Double,slope:Double): FractionalFlow {
            val i=12; val x=2; val y=2; val ia=(y+a.dy)*size+x+a.dx; val ib=(y+b.dy)*size+x+b.dx
            val width=norm(b.angle-a.angle); val t=if(a==b)0.0 else (norm(angle-a.angle)/width).coerceIn(0.0,1.0)
            val wa=if(a==b)1.0 else 1.0-t
            return when {
                wa<=1e-12 -> FractionalFlow(i,ib,null,1.0,0.0,angle,slope)
                1.0-wa<=1e-12 -> FractionalFlow(i,ia,null,1.0,0.0,angle,slope)
                else -> FractionalFlow(i,ia,if(a==b)null else ib,wa,1.0-wa,angle,slope)
            }
        }
        var bestSlope=0.0; var best:FractionalFlow?=null
        for(k in dirs.indices) {
            val a=dirs[k]; val b=dirs[(k+1)%dirs.size]; val ia=(2+a.dy)*size+2+a.dx; val ib=(2+b.dy)*size+2+b.dx
            val ax=a.dx*2000.0; val ay=-a.dy*2000.0; val bx=b.dx*2000.0; val by=-b.dy*2000.0
            val za=(z[ia]-z[12])*3500.0; val zb=(z[ib]-z[12])*3500.0; val det=ax*by-ay*bx
            val gx=(za*by-ay*zb)/det; val gy=(ax*zb-za*bx)/det
            val angle=norm(kotlin.math.atan2(-gy,-gx)); val relative=norm(angle-a.angle); val width=Math.PI/4
            val facetAngle=relative.coerceIn(0.0,width); val vx=kotlin.math.cos(a.angle+facetAngle); val vy=kotlin.math.sin(a.angle+facetAngle)
            val slope=kotlin.math.max(0.0,-(gx*vx+gy*vy)); val used=norm(a.angle+facetAngle)
            val chosen=if(relative<=width && slope>bestSlope) make(a,b,used,slope) else {
                val sa=kotlin.math.max(0.0,-(gx*kotlin.math.cos(a.angle)+gy*kotlin.math.sin(a.angle)))
                val sb=kotlin.math.max(0.0,-(gx*kotlin.math.cos(b.angle)+gy*kotlin.math.sin(b.angle)))
                if(sa>=sb)make(a,a,a.angle,sa) else make(b,b,b.angle,sb)
            }
            if(chosen.slope>bestSlope){bestSlope=chosen.slope;best=chosen}
        }
        return best!!
    }

    @Test fun diagonalAndIntermediateFacetSplitConservatively() {
        val diagonal = route(dem { x, y -> 1f - (x + y) * .1f }).byCell[12]!!
        assertEquals(7 * Math.PI / 4, diagonal.directionRadians!!, 1e-8)
        assertNull(diagonal.receiverB)
        assertEquals(1.0, diagonal.weightA + diagonal.weightB, 1e-12)
        val between = route(dem { x, y -> 1f - (x * .1f + y * .04f) }).byCell[12]!!
        assertNotNull(between.receiverB)
        assertTrue(between.weightA in 0.0..1.0 && between.weightB in 0.0..1.0)
        val expected = (2 * Math.PI - kotlin.math.atan2(.04, .1) + 2 * Math.PI) % (2 * Math.PI)
        assertEquals(expected, between.directionRadians!!, 1e-6)
        val withinSouthEastFacet = expected - 7 * Math.PI / 4
        assertEquals(1.0 - withinSouthEastFacet / (Math.PI / 4), between.weightA, 1e-6)
        assertEquals(withinSouthEastFacet / (Math.PI / 4), between.weightB, 1e-6)
    }

    @Test fun directionNormalizationCrossesZeroAndTwoPi() {
        for (degrees in listOf(1.0, 359.0)) {
            val theta = Math.toRadians(degrees)
            val z = dem { x, y -> (0.5 - .1 * (x * kotlin.math.cos(theta) - y * kotlin.math.sin(theta))).toFloat() }
            val actual = route(z).byCell[12]!!.directionRadians!!
            val error = kotlin.math.abs(((actual - theta + 3 * Math.PI) % (2 * Math.PI)) - Math.PI)
            assertTrue(error < 2e-5, "direction=$degrees actual=$actual")
        }
    }

    @Test fun flatRankProducesAcyclicConservativeRoutingAndBoundaryExit() {
        val n = 5; val z = FloatArray(n * n) { 0.5f }
        val rank = IntArray(n * n) { i -> n - 1 - i % n }
        val graph = DInfinityFlowRouter.route(n, z, BooleanArray(n * n) { true }, rank, 2_000.0, 3_500.0)
        assertEquals(13, graph.byCell[12]!!.receiverA)
        val runoff = DoubleArray(n * n); runoff[12] = 100.0
        val result = DInfinityFlowRouter.accumulate(graph, runoff)
        assertTrue(result.outletVolume >= 100.0 - 1e-10)
    }

    @Test fun accumulationMergesFractionalContributionsAndDetectsCycles() {
        val graph = com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph(3, listOf(
            FractionalFlow(3, 4, 5, .4, .6, 0.2, 1.0),
            FractionalFlow(4, 6, null, 1.0, 0.0, 0.0, 1.0),
            FractionalFlow(5, 6, null, 1.0, 0.0, 0.0, 1.0),
            FractionalFlow(6, null, null, 0.0, 0.0, null, 0.0, FractionalFlow.Terminal.MAP_EXIT)
        ))
        val input = DoubleArray(9); input[3] = 100.0
        val accumulated = DInfinityFlowRouter.accumulate(graph, input)
        assertEquals(100.0, accumulated.accumulation[6], 1e-10)
        assertEquals(100.0, accumulated.outletVolume, 1e-10)
        val cycle = com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph(2, listOf(
            FractionalFlow(0, 1, null, 1.0, 0.0, 0.0, 1.0), FractionalFlow(1, 0, null, 1.0, 0.0, 0.0, 1.0)
        ))
        assertThrows(IllegalStateException::class.java) { DInfinityFlowRouter.accumulate(cycle, DoubleArray(4)) }
    }

    @Test fun localExtremaAndMapCornerHaveExplicitStates() {
        val high = dem { x, y -> if (x == 2 && y == 2) 1f else .5f }
        assertNotNull(route(high).byCell[12]!!.receiverA)
        val low = dem { x, y -> if (x == 2 && y == 2) 0f else .5f }
        assertEquals(FractionalFlow.Terminal.CLOSED_SINK, route(low).byCell[12]!!.terminal)
        assertEquals(FractionalFlow.Terminal.MAP_EXIT, route(low).byCell[0]!!.terminal)
    }

    @Test fun symmetricAndAsymmetricPeaksAndSaddleHaveAcyclicOutcomes() {
        val symmetricPeak = dem { x, y -> if (x == 2 && y == 2) 1f else .5f }
        val peakFlow = route(symmetricPeak).byCell[12]!!
        assertNotNull(peakFlow.receiverA)
        assertTrue(peakFlow.slope > 0.0)
        val asymmetricPeak = dem { x, y -> when {
            x == 2 && y == 2 -> 1f
            x == 3 && y == 2 -> .1f
            else -> .7f
        } }
        val asymmetric = route(asymmetricPeak).byCell[12]!!
        assertEquals(13, asymmetric.receiverA)
        val saddle = dem { x, y -> (.5 + .1 * (x - 2) * (y - 2)).toFloat() }
        val saddleGraph = route(saddle)
        assertTrue(saddleGraph.byCell[12]!!.terminal == null || saddleGraph.byCell[12]!!.terminal == FractionalFlow.Terminal.CLOSED_SINK)
        assertDoesNotThrow { DInfinityFlowRouter.accumulate(saddleGraph, DoubleArray(25)) }
    }

    @Test fun accumulationPreservesVeryLargeAndVerySmallVolumes() {
        val graph = com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph(3, listOf(
            FractionalFlow(0, 1, null, 1.0, 0.0, 0.0, 1.0),
            FractionalFlow(1, null, null, 0.0, 0.0, null, 0.0, FractionalFlow.Terminal.MAP_EXIT),
            FractionalFlow(6, 7, null, 1.0, 0.0, 0.0, 1.0),
            FractionalFlow(7, null, null, 0.0, 0.0, null, 0.0, FractionalFlow.Terminal.MAP_EXIT)
        ))
        val input = DoubleArray(9); input[0] = 1e250; input[6] = 1e-250
        val result = DInfinityFlowRouter.accumulate(graph, input)
        assertEquals(1e250, result.accumulation[1], 1e235)
        assertEquals(1e-250, result.accumulation[7], 1e-265)
        assertEquals(1e250, result.outletVolume, 1e235)
        assertThrows(IllegalArgumentException::class.java) { DInfinityFlowRouter.accumulate(graph, DoubleArray(9) { if (it == 0) Double.NaN else 0.0 }) }
    }

    @Test fun balanceReportsMapExitAndClosedSinkSeparately() {
        val graph = com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph(3, listOf(
            FractionalFlow(0, null, null, 0.0, 0.0, null, 0.0, FractionalFlow.Terminal.MAP_EXIT),
            FractionalFlow(1, null, null, 0.0, 0.0, null, 0.0, FractionalFlow.Terminal.CLOSED_SINK)
        ))
        val runoff = DoubleArray(9); runoff[0] = 7.0; runoff[1] = 3.0
        val balance = DInfinityFlowRouter.accumulate(graph, runoff).flowBalance
        assertEquals(10.0, balance.totalLocalRunoffM3PerYear, 0.0)
        assertEquals(7.0, balance.mapExitM3PerYear, 0.0)
        assertEquals(3.0, balance.closedSinkM3PerYear, 0.0)
        assertEquals(0.0, balance.conservationResidualM3PerYear, 0.0)
    }
}
