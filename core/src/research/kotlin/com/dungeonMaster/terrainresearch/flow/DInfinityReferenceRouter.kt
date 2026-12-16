package com.dungeonMaster.terrainresearch.flow

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max

/** Research benchmark reference: object-per-facet implementation retained for same-input comparison. */
object DInfinityReferenceRouter {
    private data class Dir(val dx: Int, val dy: Int, val angle: Double)
    private val dirs = listOf(Dir(1,0,0.0),Dir(1,-1,PI/4),Dir(0,-1,PI/2),Dir(-1,-1,3*PI/4),Dir(-1,0,PI),Dir(-1,1,5*PI/4),Dir(0,1,3*PI/2),Dir(1,1,7*PI/4))

    private class RouteContext(
        val size: Int,
        val normalizedHeight: FloatArray,
        val land: BooleanArray,
        val flatRank: IntArray,
        val cellSizeMeters: Double,
        val elevationRangeMeters: Double
    )

    fun route(size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
        cellSizeMeters: Double, elevationRangeMeters: Double): FractionalFlowGraph {
        val context = RouteContext(size, normalizedHeight, land, flatRank, cellSizeMeters, elevationRangeMeters)
        val out = ArrayList<FractionalFlow>(size * size)
        for (i in 0 until size * size) {
            out += routeCell(context, i)
        }
        return FractionalFlowGraph(size, out)
    }

    private fun routeCell(context: RouteContext, i: Int): FractionalFlow {
        if (!context.land[i]) return terminal(i, FractionalFlow.Terminal.MAP_EXIT)
        val x = i % context.size; val y = i / context.size
        if (isBorderCell(x, y, context.size)) return terminal(i, FractionalFlow.Terminal.MAP_EXIT)
        val z0 = context.normalizedHeight[i].toDouble() * context.elevationRangeMeters
        var bestSlope = 0.0; var best: FractionalFlow? = null
        for (k in dirs.indices) {
            val chosen = evaluateFacet(context, i, x, y, z0, k, bestSlope)
            if (chosen != null && chosen.slope > bestSlope) { bestSlope = chosen.slope; best = chosen }
        }
        if (best != null && bestSlope > 1e-12) return best
        return flatFallback(context, i, x, y)
    }

    private fun evaluateFacet(
        context: RouteContext, i: Int, x: Int, y: Int, z0: Double, k: Int, bestSlope: Double
    ): FractionalFlow? {
        val a = dirs[k]; val b = dirs[(k + 1) % dirs.size]
        val ia = (y + a.dy) * context.size + x + a.dx; val ib = (y + b.dy) * context.size + x + b.dx
        val ax = a.dx * context.cellSizeMeters; val ay = -a.dy * context.cellSizeMeters
        val bx = b.dx * context.cellSizeMeters; val by = -b.dy * context.cellSizeMeters
        val za = context.normalizedHeight[ia].toDouble() * context.elevationRangeMeters - z0
        val zb = context.normalizedHeight[ib].toDouble() * context.elevationRangeMeters - z0
        val det = ax * by - ay * bx; if (kotlin.math.abs(det) < 1e-9) return null
        val gx = (za * by - ay * zb) / det; val gy = (ax * zb - za * bx) / det
        val angle = normalize(atan2(-gy, -gx)); val relative = normalize(angle - a.angle); val width = PI / 4
        val facetAngle = relative.coerceIn(0.0, width)
        val vx = kotlin.math.cos(a.angle + facetAngle); val vy = kotlin.math.sin(a.angle + facetAngle)
        val slope = max(0.0, -(gx * vx + gy * vy)); val used = normalize(a.angle + facetAngle)
        return if (relative <= width && slope > bestSlope) {
            split(i, context.size, x, y, a, b, used, slope)
        } else {
            boundaryCandidate(context, i, x, y, a, b, gx, gy)
        }
    }

    private fun boundaryCandidate(
        context: RouteContext, i: Int, x: Int, y: Int, a: Dir, b: Dir, gx: Double, gy: Double
    ): FractionalFlow {
        val sa = max(0.0, -(gx * kotlin.math.cos(a.angle) + gy * kotlin.math.sin(a.angle)))
        val sb = max(0.0, -(gx * kotlin.math.cos(b.angle) + gy * kotlin.math.sin(b.angle)))
        return if (sa >= sb) split(i, context.size, x, y, a, a, a.angle, sa)
            else split(i, context.size, x, y, b, b, b.angle, sb)
    }

    private fun flatFallback(context: RouteContext, i: Int, x: Int, y: Int): FractionalFlow {
        var lower = -1; var lowerRank = Int.MAX_VALUE
        for (d in dirs) {
            val nx = x + d.dx; val ny = y + d.dy
            if (nx !in 0 until context.size || ny !in 0 until context.size) continue
            val j = ny * context.size + nx
            if (isLowerFlatNeighbor(context, i, j, lowerRank)) { lower = j; lowerRank = context.flatRank[j] }
        }
        if (lower >= 0) return FractionalFlow(i, lower, null, 1.0, 0.0, null, 0.0)
        if (hasNonLandNeighbor(context, x, y)) return terminal(i, FractionalFlow.Terminal.MAP_EXIT)
        return terminal(i, FractionalFlow.Terminal.CLOSED_SINK)
    }

    private fun isLowerFlatNeighbor(context: RouteContext, i: Int, j: Int, lowerRank: Int): Boolean {
        return context.land[j] && context.normalizedHeight[j] == context.normalizedHeight[i] &&
            context.flatRank[j] < context.flatRank[i] && context.flatRank[j] < lowerRank
    }

    private fun hasNonLandNeighbor(context: RouteContext, x: Int, y: Int): Boolean {
        return dirs.any { d -> !context.land[(y + d.dy) * context.size + x + d.dx] }
    }

    private fun isBorderCell(x: Int, y: Int, size: Int): Boolean {
        return x == 0 || y == 0 || x == size - 1 || y == size - 1
    }

    private fun split(i:Int,size:Int,x:Int,y:Int,a:Dir,b:Dir,angle:Double,slope:Double):FractionalFlow {
        val ia=(y+a.dy)*size+x+a.dx; val ib=(y+b.dy)*size+x+b.dx; val width=normalize(b.angle-a.angle)
        val t=if(a==b)0.0 else (normalize(angle-a.angle)/width).coerceIn(0.0,1.0); val wa=if(a==b)1.0 else 1.0-t
        if(wa<=1e-12)return FractionalFlow(i,ib,null,1.0,0.0,angle,slope)
        if(1.0-wa<=1e-12)return FractionalFlow(i,ia,null,1.0,0.0,angle,slope)
        return FractionalFlow(i,ia,if(a==b)null else ib,wa,1.0-wa,angle,slope)
    }
    private fun terminal(i:Int,t:FractionalFlow.Terminal)=FractionalFlow(i,null,null,0.0,0.0,null,0.0,t)
    private fun normalize(a:Double):Double { val v=a%(2*PI);return if(v<0)v+2*PI else v }
}
