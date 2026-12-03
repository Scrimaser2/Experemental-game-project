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

    fun route(size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
        cellSizeMeters: Double, elevationRangeMeters: Double): FractionalFlowGraph {
        val out=ArrayList<FractionalFlow>(size*size)
        for(i in 0 until size*size) {
            if(!land[i]) { out+=terminal(i,FractionalFlow.Terminal.MAP_EXIT); continue }
            val x=i%size; val y=i/size
            if(x==0||y==0||x==size-1||y==size-1) { out+=terminal(i,FractionalFlow.Terminal.MAP_EXIT); continue }
            val z0=normalizedHeight[i].toDouble()*elevationRangeMeters
            var bestSlope=0.0; var best:FractionalFlow?=null
            for(k in dirs.indices) {
                val a=dirs[k]; val b=dirs[(k+1)%dirs.size]; val ia=(y+a.dy)*size+x+a.dx; val ib=(y+b.dy)*size+x+b.dx
                val ax=a.dx*cellSizeMeters; val ay=-a.dy*cellSizeMeters; val bx=b.dx*cellSizeMeters; val by=-b.dy*cellSizeMeters
                val za=normalizedHeight[ia].toDouble()*elevationRangeMeters-z0; val zb=normalizedHeight[ib].toDouble()*elevationRangeMeters-z0
                val det=ax*by-ay*bx; if(kotlin.math.abs(det)<1e-9)continue
                val gx=(za*by-ay*zb)/det; val gy=(ax*zb-za*bx)/det
                val angle=normalize(atan2(-gy,-gx)); val relative=normalize(angle-a.angle); val width=PI/4
                val facetAngle=relative.coerceIn(0.0,width); val vx=kotlin.math.cos(a.angle+facetAngle); val vy=kotlin.math.sin(a.angle+facetAngle)
                val slope=max(0.0,-(gx*vx+gy*vy)); val used=normalize(a.angle+facetAngle)
                val chosen=if(relative<=width&&slope>bestSlope) split(i,size,x,y,a,b,used,slope) else {
                    val sa=max(0.0,-(gx*kotlin.math.cos(a.angle)+gy*kotlin.math.sin(a.angle)))
                    val sb=max(0.0,-(gx*kotlin.math.cos(b.angle)+gy*kotlin.math.sin(b.angle)))
                    if(sa>=sb)split(i,size,x,y,a,a,a.angle,sa) else split(i,size,x,y,b,b,b.angle,sb)
                }
                if(chosen!=null&&chosen.slope>bestSlope){bestSlope=chosen.slope;best=chosen}
            }
            if(best!=null&&bestSlope>1e-12)out+=best else {
                var lower=-1; var lowerRank=Int.MAX_VALUE
                for(d in dirs){val nx=x+d.dx;val ny=y+d.dy;if(nx !in 0 until size||ny !in 0 until size)continue
                    val j=ny*size+nx
                    if(land[j]&&normalizedHeight[j]==normalizedHeight[i]&&flatRank[j]<flatRank[i]&&flatRank[j]<lowerRank){lower=j;lowerRank=flatRank[j]}}
                out+=if(lower>=0)FractionalFlow(i,lower,null,1.0,0.0,null,0.0)
                else if(dirs.any{d->!land[(y+d.dy)*size+x+d.dx]})terminal(i,FractionalFlow.Terminal.MAP_EXIT)
                else terminal(i,FractionalFlow.Terminal.CLOSED_SINK)
            }
        }
        return FractionalFlowGraph(size,out)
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
