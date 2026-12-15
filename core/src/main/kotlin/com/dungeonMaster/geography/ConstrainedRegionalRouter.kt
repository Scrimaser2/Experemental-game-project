package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

internal data class RequiredRegionalConnection(val id:String,val source:Int,val outlet:Int)
internal data class ConstrainedRouteSolution(val satisfied:Boolean,val downstream:IntArray,val conditionedHeightM:DoubleArray,
    val paths:Map<String,IntArray>,val maxRaiseM:Double,val cycleCount:Int,val failure:String?)

/** Research-only D8 corridor router. It finds a low-cost path, conditions only by raising upstream
 * cells enough to make the path strictly descending, and rejects conflicts/cycles rather than hiding them. */
internal object ConstrainedRegionalRouter {
    private data class Node(val cell:Int,val cost:Double):Comparable<Node>{override fun compareTo(other:Node)=cost.compareTo(other.cost)}
    private val dirs=arrayOf(-1 to -1,0 to -1,1 to -1,-1 to 0,1 to 0,-1 to 1,0 to 1,1 to 1)

    fun route(width:Int,height:Int,elevationM:DoubleArray,connections:List<RequiredRegionalConnection>,maxAllowedRaiseM:Double=100.0):ConstrainedRouteSolution {
        require(width>0&&height>0&&elevationM.size==width*height)
        val z=elevationM.copyOf(); val down=IntArray(z.size){-1}; val paths=linkedMapOf<String,IntArray>(); var maxRaise=0.0
        for(c in connections.sortedBy{it.id}) {
            if(c.source !in z.indices || c.outlet !in z.indices) return fail(z,down,paths,maxRaise,"port index outside regional raster")
            if(c.source==c.outlet) return fail(z,down,paths,maxRaise,"connection source equals outlet: ${c.id}")
            val path=findPath(width,height,z,c.source,c.outlet) ?: return fail(z,down,paths,maxRaise,"no D8 path for ${c.id}")
            // Conditioning mutates z in reverse path order and may fail after
            // partial mutation; the failure carries the raise at the failing cell.
            when(val outcome=applyConditionedPath(z,elevationM,down,path,c.id,maxRaise,maxAllowedRaiseM)) {
                is PathConditioningOutcome.Failed -> return fail(z,down,paths,outcome.maxRaise,outcome.reason)
                is PathConditioningOutcome.Applied -> maxRaise=outcome.maxRaise
            }
            paths[c.id]=path
        }
        val cycles=countCycles(down)
        if(cycles>0) return fail(z,down,paths,maxRaise,"$cycles routing cycle(s)")
        return ConstrainedRouteSolution(true,down,z,paths,maxRaise,0,null)
    }

    private sealed interface PathConditioningOutcome {
        data class Applied(val maxRaise:Double):PathConditioningOutcome
        data class Failed(val maxRaise:Double,val reason:String):PathConditioningOutcome
    }

    /**
     * Raises each path cell (in reverse order) to at least the already
     * conditioned downstream height plus 0.01, tracking the maximum raise
     * against the original elevation. Mutation order and failure points are
     * part of the partial-mutation contract: z[cell] is written before the
     * limit/conflict checks for that cell.
     */
    private fun applyConditionedPath(z:DoubleArray,originalElevationM:DoubleArray,down:IntArray,path:IntArray,connectionId:String,currentMaxRaise:Double,maxAllowedRaiseM:Double):PathConditioningOutcome {
        var maxRaise=currentMaxRaise
        for(k in path.size-2 downTo 0) {
            val cell=path[k]; val next=path[k+1]
            val conditioned=max(z[cell],z[next]+0.01)
            maxRaise=max(maxRaise,conditioned-originalElevationM[cell]); z[cell]=conditioned
            if(maxRaise>maxAllowedRaiseM) return PathConditioningOutcome.Failed(maxRaise,"conditioning limit exceeded for $connectionId")
            if(down[cell]>=0 && down[cell]!=next) return PathConditioningOutcome.Failed(maxRaise,"conflicting mandatory routes at cell $cell")
            down[cell]=next
        }
        return PathConditioningOutcome.Applied(maxRaise)
    }

    private fun findPath(w:Int,h:Int,z:DoubleArray,start:Int,target:Int):IntArray? {
        val search=PathSearch(z,w,h,dirs)
        search.dist[start]=0.0; search.queue+=Node(start,search.heuristic(start,target))
        while(search.queue.isNotEmpty()) {
            val u=search.queue.remove().cell; if(search.closed[u])continue; if(u==target)break; search.closed[u]=true
            search.expand(u,target)
        }
        return reconstructPath(search.prev,start,target)
    }

    /**
     * Single-use A* search workspace for one findPath call. The priority
     * queue ordering is cost-only (no cell tiebreak), preserving the
     * established deterministic path selection.
     */
    private class PathSearch(
        private val z:DoubleArray,
        private val width:Int,
        private val height:Int,
        private val dirs:Array<Pair<Int,Int>>
    ) {
        val dist=DoubleArray(z.size){Double.POSITIVE_INFINITY}
        val prev=IntArray(z.size){-1}
        val closed=BooleanArray(z.size)
        val queue=PriorityQueue<Node>()

        fun heuristic(a:Int,b:Int):Double {val dx=abs(a%width-b%width);val dy=abs(a/width-b/width);return max(dx,dy).toDouble()}

        fun expand(u:Int,target:Int) {
            val ux=u%width; val uy=u/width
            for((dx,dy) in dirs) {
                val x=ux+dx; val y=uy+dy
                if(x !in 0 until width||y !in 0 until height) continue
                val v=y*width+x; if(closed[v]) continue
                val distance=if(dx!=0&&dy!=0)sqrt(2.0) else 1.0
                val uphill=max(0.0,z[v]-z[u]); val step=distance+uphill*0.025+abs(z[v]-z[u])*0.0001
                val nd=dist[u]+step
                if(nd<dist[v]) {dist[v]=nd; prev[v]=u; queue+=Node(v,nd+heuristic(v,target))}
            }
        }
    }

    private fun reconstructPath(prev:IntArray,start:Int,target:Int):IntArray? {
        if(prev[target]<0) return null
        val reversed=ArrayList<Int>(); var at=target; reversed+=at
        while(at!=start) {at=prev[at]; if(at<0) return null; reversed+=at}
        return reversed.asReversed().toIntArray()
    }
    private fun countCycles(down:IntArray):Int {
        val state=ByteArray(down.size); var cycles=0
        for(s in down.indices) if(state[s]==0.toByte()){var at=s;val chain=ArrayList<Int>()
            while(at>=0&&state[at]==0.toByte()){state[at]=1;chain+=at;at=down[at]}
            if(at>=0&&state[at]==1.toByte())cycles++
            chain.forEach{state[it]=2}
        }
        return cycles
    }
    fun auditCycles(downstream:IntArray):Int=countCycles(downstream)
    private fun fail(z:DoubleArray,down:IntArray,paths:Map<String,IntArray>,raise:Double,reason:String)=
        ConstrainedRouteSolution(false,down,z,paths,raise,countCycles(down),reason)
}
