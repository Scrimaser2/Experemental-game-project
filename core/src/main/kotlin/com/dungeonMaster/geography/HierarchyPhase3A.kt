package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.*
import java.io.File
import java.security.MessageDigest
import java.awt.Color
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.util.Collections
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** Research-only immutable L0 -> L1 contract. Coordinates are metres from the southwest world origin.
 * Parent raster nodes use the legacy endpoint convention (0..world extent inclusive); L1 nodes
 * use cell centres at bounds.min + (index + .5) * cellSize. */
data class RegionBounds(val minX: Double, val minY: Double, val width: Double, val height: Double) {
    init { require(width > 0 && height > 0 && minX >= 0 && minY >= 0) }
}
data class BoundaryRiverPort(val id: String, val riverId: String, val parentCell: Int, val x: Double, val y: Double,
                              val annualFlowM3: Double, val watershedId: Int, val downstreamDestination: String, val incoming: Boolean)
data class LakeConnection(val lakeId: String, val surfaceElevationM: Double, val endorheic: Boolean, val spillwayDestination: String?)
data class CatchmentConstraint(val parentCell: Int, val watershedId: Int, val destination: String)
data class WaterBudget(val incomingM3PerYear: Double, val regionalRunoffM3PerYear: Double, val outgoingM3PerYear: Double,
                       val lossesM3PerYear: Double = 0.0, val storageChangeM3PerYear: Double = 0.0) {
    val residual get() = incomingM3PerYear + regionalRunoffM3PerYear - outgoingM3PerYear - lossesM3PerYear - storageChangeM3PerYear
}
/** Shared identity of the L0 hydrology contract/snapshot. */
data class HydrologyContractIdentity(val version: Int, val generatorVersion: String, val seed: Long)

/** Defensively copied contents of a regional hydrology contract. */
data class RegionContractContents(
    val parentCellIds: Collection<Int>,
    val parentCatchments: Collection<CatchmentConstraint>,
    val ports: Collection<BoundaryRiverPort>,
    val lakes: Collection<LakeConnection>,
    val boundaryElevationsM: Map<String, Double>
)

class RegionHydrologyContract(identity: HydrologyContractIdentity, val bounds: RegionBounds,
    val parentSize: Int, contents: RegionContractContents) {
    val version: Int = identity.version
    val generatorVersion: String = identity.generatorVersion
    val seed: Long = identity.seed
    val parentCellIds:List<Int> = Collections.unmodifiableList(ArrayList(contents.parentCellIds))
    val parentCatchments:List<CatchmentConstraint> = Collections.unmodifiableList(ArrayList(contents.parentCatchments))
    val ports:List<BoundaryRiverPort> = Collections.unmodifiableList(ArrayList(contents.ports))
    val lakes:List<LakeConnection> = Collections.unmodifiableList(ArrayList(contents.lakes))
    val boundaryElevationsM:Map<String,Double> = Collections.unmodifiableMap(LinkedHashMap(contents.boundaryElevationsM))
}
/** Defensively copied authoritative L0 arrays (elevations in metres, flows in m³/year). */
data class SnapshotArrays(
    val elevationM: Collection<Double>,
    val downstream: Collection<Int>,
    val annualRunoffM3: Collection<Double>,
    val accumulatedAnnualFlowM3: Collection<Double>,
    val watershedIds: Collection<Int>,
    val riverCells: Collection<Int>,
    val lakeConnections: Collection<LakeConnection>
)

/** Immutable value snapshot of the authoritative L0 arrays. Elevations and flows use metres and m³/year. */
class GlobalHydrologySnapshot(identity: HydrologyContractIdentity, val size:Int, val worldExtentM:Double,
    val cellSizeM:Double, arrays: SnapshotArrays) {
    val version:Int = identity.version
    val generatorVersion:String = identity.generatorVersion
    val seed:Long = identity.seed
    val elevationM:List<Double> = Collections.unmodifiableList(ArrayList(arrays.elevationM))
    val downstream:List<Int> = Collections.unmodifiableList(ArrayList(arrays.downstream))
    val annualRunoffM3:List<Double> = Collections.unmodifiableList(ArrayList(arrays.annualRunoffM3))
    val accumulatedAnnualFlowM3:List<Double> = Collections.unmodifiableList(ArrayList(arrays.accumulatedAnnualFlowM3))
    val watershedIds:List<Int> = Collections.unmodifiableList(ArrayList(arrays.watershedIds))
    val riverCells:List<Int> = Collections.unmodifiableList(ArrayList(arrays.riverCells))
    val lakeConnections:List<LakeConnection> = Collections.unmodifiableList(ArrayList(arrays.lakeConnections))
}
data class RegionalHydrologyResult(val status: String, val contract: RegionHydrologyContract, val cellSizeM: Int,
    val widthCells: Int, val heightCells: Int, val elevationM: DoubleArray, val parentElevationM: DoubleArray,
    val unconditionedElevationM:DoubleArray,val downstream: IntArray, val riverIds: Array<String?>, val waterBudget: WaterBudget, val contentHash: String,
    val message: String,val routedConnections:Int=0,val routingFailures:Int=0,val maxConditioningM:Double=0.0)

object HierarchyPhase3A {
    const val CONTRACT_VERSION = 1
    const val GENERATOR_VERSION = "l0-production-value-noise-d8-v1"
    private const val WORLD_M = 350_000.0

    internal fun snapshot(world:GeneratedWorld):GlobalHydrologySnapshot {
        val size=world.size; val h=world.hydrology
        return GlobalHydrologySnapshot(HydrologyContractIdentity(CONTRACT_VERSION,GENERATOR_VERSION,world.seed.value),
            size,WORLD_M,h.cellSizeMeters.toDouble(),
            SnapshotArrays(
                (0 until size*size).map { i -> world.fields.height[i/size][i%size]*3500.0 },
                h.downstream.toList(),h.localRunoffM3PerYear.map { it.toDouble() },h.accumulation.map { it.toDouble() },
                h.watershedIds.toList(),h.riverMask.indices.filter { h.riverMask[it] },
                h.lakes.map { lake -> LakeConnection("lake-${world.seed.value}-${lake.cells.minOrNull() ?: -1}",
                    lake.surfaceElevationMeters.toDouble(), lake.endorheic,
                    if (lake.endorheic) null else "cell-${lake.outletCell}") }))
    }

    /** Extract a stable contract from the authoritative L0 graph; identifiers are coordinate/seed based. */
    internal fun contract(world: GeneratedWorld, bounds: RegionBounds): RegionHydrologyContract {
        require(bounds.minX + bounds.width <= WORLD_M && bounds.minY + bounds.height <= WORLD_M)
        return HierarchyContractExtractor(world, bounds, WORLD_M).extract()
    }

    internal fun sampleForRegion(world:GeneratedWorld,bounds:RegionBounds,x:Double,y:Double):Double {
        require(x>=bounds.minX-1e-9&&x<=bounds.minX+bounds.width+1e-9&&y>=bounds.minY-1e-9&&y<=bounds.minY+bounds.height+1e-9)
        return sampleTerrain(world,x,y)
    }

    internal fun sampleParentElevation(world:GeneratedWorld,x:Double,y:Double):Double {
        val n=world.size; val step=WORLD_M/(n-1); val gx=(x/step).coerceIn(0.0,(n-1).toDouble()); val gy=(y/step).coerceIn(0.0,(n-1).toDouble())
        val x0=gx.toInt().coerceAtMost(n-2); val y0=gy.toInt().coerceAtMost(n-2); val fx=gx-x0; val fy=gy-y0
        val a=world.fields.height[y0][x0].toDouble(); val b=world.fields.height[y0][x0+1].toDouble(); val d=world.fields.height[y0+1][x0].toDouble(); val e=world.fields.height[y0+1][x0+1].toDouble()
        return ((a*(1-fx)+b*fx)*(1-fy)+(d*(1-fx)+e*fx)*fy)*3500.0
    }

    private fun smooth(t:Double)=t*t*(3-2*t)
    private fun lattice(world:GeneratedWorld,ix:Long,iy:Long):Double {
        var z=world.seed.derive(ix*0x9E3779B97F4A7C15UL.toLong() xor iy*0xC2B2AE3D27D4EB4FUL.toLong())
        z=(z xor (z ushr 30))*-4658895280553007687L; z=(z xor (z ushr 27))*-7723592293110705685L
        return ((z xor (z ushr 31)).ushr(11).toDouble()/9007199254740992.0)*2-1
    }
    private fun detailNoise(world:GeneratedWorld,x:Double,y:Double,wavelength:Double):Double {
        val gx=x/wavelength; val gy=y/wavelength; val ix=floor(gx).toLong(); val iy=floor(gy).toLong()
        val fx=smooth(gx-ix); val fy=smooth(gy-iy)
        val low=lattice(world,ix,iy)*(1-fx)+lattice(world,ix+1,iy)*fx
        val high=lattice(world,ix,iy+1)*(1-fy)+lattice(world,ix+1,iy+1)*fy
        return low*(1-fy)+high*fy
    }

    /** Shared edge definition: parent bilinear surface plus global-coordinate smooth detail. */
    internal fun sampleTerrain(world:GeneratedWorld,x:Double,y:Double,detail2KmPeakM:Double=12.0,detail1KmPeakM:Double=4.0):Double {
        val parent=sampleParentElevation(world,x,y)
        return parent+detail2KmPeakM*detailNoise(world,x,y,2000.0)+detail1KmPeakM*detailNoise(world,x,y,1000.0)
    }

    /** Bilinear parent interpolation plus globally anchored deterministic detail. Detail wavelengths
     * and peak amplitudes are 2 km / 12 m and 1 km / 4 m. L1 uses cell-centre samples. */
    internal fun refine(world: GeneratedWorld, bounds: RegionBounds, cellSizeM: Int): RegionalHydrologyResult {
        require(cellSizeM == 250 || cellSizeM == 125)
        val c = contract(world,bounds); val w=floor(bounds.width/cellSizeM).toInt(); val h=floor(bounds.height/cellSizeM).toInt()
        require(w > 1 && h > 1)
        val (parent, elev) = sampleRefinedGrid(world, bounds, w, h, cellSizeM)
        val ids=arrayOfNulls<String>(w*h)
        val ports=c.ports
        // Boundary records are transfers, not evidence that a regional path can be routed. Until
        // parent-edge traversal is used to produce a region subgraph, routing stays unsupported.
        val connections=ArrayList<RequiredRegionalConnection>(); val unmatched=ports.size
        val routed=ConstrainedRegionalRouter.route(w,h,elev,connections)
        val flowsIn=ports.filter{it.incoming}.sumOf{it.annualFlowM3}; val flowsOut=ports.filter{!it.incoming}.sumOf{it.annualFlowM3}
        val budget=WaterBudget(flowsIn,regionalRunoff(world,bounds),flowsOut)
        val residualLimit=max(1.0,1e-9*(flowsIn+budget.regionalRunoffM3PerYear))
        val waterValid=kotlin.math.abs(budget.residual)<=residualLimit
        val routesValid=routed.satisfied && unmatched==0
        val allConstraintsValid=routesValid&&waterValid&&c.lakes.isEmpty()
        val status=when { ports.isEmpty()->"NO_VISIBLE_RIVER_PORTS"; allConstraintsValid->"ROUTED_PARTIAL"; else->"UNSUPPORTED_ROUTING" }
        for ((id,path) in routed.paths) for (node in path) ids[node]=id
        val canonical=canonicalRefinementText(world.seed.value, bounds, cellSizeM, routed, ids, budget, c)
        val hash=MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray()).joinToString("") { "%02x".format(it) }
        return RegionalHydrologyResult(status,c,cellSizeM,w,h,routed.conditionedHeightM,parent,elev.copyOf(),routed.downstream,ids,budget,hash,
            refinementMessage(routesValid, waterValid, unmatched, budget, residualLimit, c),
            routed.paths.size,if(routed.satisfied)0 else 1,routed.maxRaiseM)
    }

    /** L1 cell-centre parent and detailed elevation samples, row-major; the inline detail expression is
     * intentionally not shared with sampleTerrain's association order. */
    private fun sampleRefinedGrid(world: GeneratedWorld, bounds: RegionBounds, w: Int, h: Int, cellSizeM: Int): Pair<DoubleArray, DoubleArray> {
        val parent=DoubleArray(w*h); val elev=DoubleArray(w*h)
        var k=0
        for(y in 0 until h) for(x in 0 until w) {
            val px=bounds.minX+(x+.5)*cellSizeM; val py=bounds.minY+(y+.5)*cellSizeM
            val base=sampleParentElevation(world,px,py); parent[k]=base
            val detail=12.0*detailNoise(world,px,py,2000.0)+4.0*detailNoise(world,px,py,1000.0)
            elev[k]=base+detail; k++
        }
        return parent to elev
    }

    /** Sequential runoff sum over parent cells inside the half-open region rectangle. */
    private fun regionalRunoff(world: GeneratedWorld, bounds: RegionBounds): Double {
        val n=world.size; var regionalRunoff=0.0
        for(py in 0 until n) for(px in 0 until n) {
            val wx=px*WORLD_M/(n-1); val wy=py*WORLD_M/(n-1)
            if(wx>=bounds.minX&&wx<bounds.minX+bounds.width&&wy>=bounds.minY&&wy<bounds.minY+bounds.height)
                regionalRunoff+=world.hydrology.localRunoffM3PerYear[py*n+px].toDouble()
        }
        return regionalRunoff
    }

    /** Canonical hash payload; append order is the published identity contract. */
    private fun canonicalRefinementText(seed: Long, bounds: RegionBounds, cellSizeM: Int, routed: ConstrainedRouteSolution,
                                        ids: Array<String?>, budget: WaterBudget, c: RegionHydrologyContract): String = buildString {
        append(seed).append('|').append(bounds).append('|').append(cellSizeM).append('|')
        routed.conditionedHeightM.forEach { append(java.lang.Double.toHexString(it)).append(',') }
        append('|'); routed.downstream.forEach { append(it).append(',') }
        append('|'); ids.forEach { append(it ?: "-").append(',') }
        append('|').append(java.lang.Double.toHexString(budget.incomingM3PerYear))
            .append('|').append(java.lang.Double.toHexString(budget.regionalRunoffM3PerYear))
            .append('|').append(java.lang.Double.toHexString(budget.outgoingM3PerYear))
        c.parentCellIds.sorted().forEach { append("|cell:").append(it) }
        c.parentCatchments.sortedWith(compareBy<CatchmentConstraint> { it.parentCell }.thenBy { it.watershedId }).forEach {
            append("|catchment:").append(it.parentCell).append(':').append(it.watershedId).append(':').append(it.destination)
        }
        c.ports.sortedBy { it.id }.forEach { append("|port:").append(it.id).append(':').append(it.riverId).append(':')
            .append(it.parentCell).append(':').append(java.lang.Double.toHexString(it.x)).append(':').append(java.lang.Double.toHexString(it.y))
            .append(':').append(java.lang.Double.toHexString(it.annualFlowM3)).append(':').append(it.watershedId).append(':')
            .append(it.downstreamDestination).append(':').append(it.incoming) }
        c.lakes.sortedBy { it.lakeId }.forEach { append("|lake:").append(it.lakeId).append(':')
            .append(java.lang.Double.toHexString(it.surfaceElevationM)).append(':').append(it.endorheic).append(':').append(it.spillwayDestination) }
        c.boundaryElevationsM.toSortedMap().forEach { (edge, elevation) -> append("|boundary:").append(edge).append(':').append(java.lang.Double.toHexString(elevation)) }
    }

    /** First matching diagnostic in the established precedence order. */
    private fun refinementMessage(routesValid: Boolean, waterValid: Boolean, unmatched: Int, budget: WaterBudget,
                                  residualLimit: Double, c: RegionHydrologyContract): String =
        when {
            !routesValid->"Parent-graph traversal is not implemented; $unmatched visible ports were not paired or routed"
            !waterValid->"Regional water residual ${budget.residual} exceeds tolerance $residualLimit; no normalization applied"
            c.lakes.isNotEmpty()->"Parent lake is present; child lake routing is unsupported"
            else->"Mandatory rivers routed, but local tributary network and lake model are not implemented; result is not accepted."
        }
}

/**
 * Single-use L0 -> L1 contract extractor. Owns the derived lattice spacing,
 * the terminal memo and the boundary-port accumulation for one contract
 * call; publishes only the immutable [RegionHydrologyContract].
 */
private class HierarchyContractExtractor(
    private val world: GeneratedWorld,
    private val bounds: RegionBounds,
    private val worldExtentM: Double
) {
    private val h = world.hydrology
    private val n = world.size
    private val dx = worldExtentM / (n - 1)

    fun extract(): RegionHydrologyContract {
        val cells = h.riverMask.indices.filter { cellInside(it) }
        val riverCells = h.riverMask.indices.filter { h.riverMask[it] }
        val outletByCell = terminalByRiverCell(riverCells)
        val segmentByCell = segmentByCell()
        val ports = boundaryPorts(riverCells, outletByCell, segmentByCell)
        val lakes = h.lakes.filter { lake -> lake.cells.any { cellInside(it) } }
            .map { lake -> lakeConnection(lake) }
        val boundsElev = boundaryElevations()
        val constraints = catchmentConstraints(cells, outletByCell)
        return RegionHydrologyContract(
            HydrologyContractIdentity(HierarchyPhase3A.CONTRACT_VERSION, HierarchyPhase3A.GENERATOR_VERSION, world.seed.value),
            bounds, n, RegionContractContents(cells, constraints, ports.sortedBy { it.id }, lakes.sortedBy { it.lakeId }, boundsElev))
    }

    /** Inclusive endpoint-lattice containment used by contract extraction. */
    private fun cellInside(i: Int): Boolean {
        val x = (i % n) * dx; val y = (i / n) * dx
        return x >= bounds.minX && x <= bounds.minX + bounds.width && y >= bounds.minY && y <= bounds.minY + bounds.height
    }

    // D8 is acyclic in the accepted L0 contract. Memoize terminal identity for stable river IDs.
    private fun terminalByRiverCell(riverCells: List<Int>): IntArray {
        val outletByCell = IntArray(n*n) { -1 }
        for (start in riverCells) if (outletByCell[start] < 0) {
            val chain = ArrayList<Int>(); var at=start
            while (at >= 0 && outletByCell[at] < 0 && h.downstream[at] >= 0) { chain += at; at=h.downstream[at] }
            val terminal = if (at >= 0 && outletByCell[at] >= 0) outletByCell[at] else at
            chain.forEach { outletByCell[it]=terminal }
        }
        return outletByCell
    }

    private fun segmentByCell(): HashMap<Int, Int> {
        val segmentByCell = HashMap<Int, Int>()
        h.riverPaths.forEachIndexed { segment, path -> path.forEach { segmentByCell.putIfAbsent(it, segment) } }
        return segmentByCell
    }

    private fun boundaryPorts(riverCells: List<Int>, outletByCell: IntArray, segmentByCell: Map<Int, Int>): ArrayList<BoundaryRiverPort> {
        val ports = ArrayList<BoundaryRiverPort>()
        for (i in riverCells) {
            val d = h.downstream[i]
            if (d < 0 || cellInside(i) == cellInside(d)) continue
            val upstreamInside = cellInside(i)
            val aX=(i%n)*dx; val aY=(i/n)*dx; val bX=(d%n)*dx; val bY=(d/n)*dx
            val (px,py)=boundaryIntersection(aX,aY,bX,bY) ?: continue
            // River branch identity is independent of its shared drainage destination.
            val segment = segmentByCell[i] ?: -1
            val riverId=if (segment >= 0) "segment-${world.seed.value}-$segment" else "segment-${world.seed.value}-cell-$i"
            val portId="port-$riverId-${minOf(i,d)}-${maxOf(i,d)}"
            val flow=h.accumulation[i]
            ports += BoundaryRiverPort(portId,riverId,if(upstreamInside)i else d,px,py,flow.toDouble(),
                if(upstreamInside) h.watershedIds[i] else h.watershedIds[d],
                outletByCell[i].takeIf { it >= 0 }?.let { "cell-$it" } ?: "UNASSIGNED_TERMINAL",!upstreamInside)
        }
        return ports
    }

    /** Exact intersection with the rectangular physical region boundary; X edges are tested before Y edges. */
    private fun boundaryIntersection(aX: Double, aY: Double, bX: Double, bY: Double): Pair<Double, Double>? {
        val candidates=ArrayList<Pair<Double,Double>>()
        if (bX != aX) for (edgeX in listOf(bounds.minX,bounds.minX+bounds.width)) {
            val t=(edgeX-aX)/(bX-aX); val y=aY+t*(bY-aY)
            if(t in 0.0..1.0 && y>=bounds.minY-1e-8 && y<=bounds.minY+bounds.height+1e-8) candidates+=edgeX to y
        }
        if (bY != aY) for (edgeY in listOf(bounds.minY,bounds.minY+bounds.height)) {
            val t=(edgeY-aY)/(bY-aY); val x=aX+t*(bX-aX)
            if(t in 0.0..1.0 && x>=bounds.minX-1e-8 && x<=bounds.minX+bounds.width+1e-8) candidates+=x to edgeY
        }
        return candidates.firstOrNull()
    }

    /** Boundary elevations at edge midpoints in the established west, east, south, north order. */
    private fun boundaryElevations(): Map<String, Double> {
        fun boundaryHeight(xM:Double,yM:Double):Double {
            val gx=(xM/dx).toInt().coerceIn(0,n-1); val gy=(yM/dx).toInt().coerceIn(0,n-1)
            return h.filledHeight[gy*n+gx].toDouble()*3500.0
        }
        val midX=bounds.minX+bounds.width/2; val midY=bounds.minY+bounds.height/2
        return linkedMapOf("west" to boundaryHeight(bounds.minX,midY), "east" to boundaryHeight(bounds.minX+bounds.width,midY),
            "south" to boundaryHeight(midX,bounds.minY), "north" to boundaryHeight(midX,bounds.minY+bounds.height))
    }

    private fun catchmentConstraints(cells: List<Int>, outletByCell: IntArray): List<CatchmentConstraint> = cells.map { cell ->
        val end = outletByCell[cell].takeIf { it >= 0 } ?: terminal(h.downstream, cell)
        CatchmentConstraint(cell, h.watershedIds[cell], "cell-$end")
    }

    private fun lakeConnection(lake: Lake): LakeConnection =
        LakeConnection("lake-${world.seed.value}-${lake.cells.minOrNull() ?: -1}", lake.surfaceElevationMeters.toDouble(), lake.endorheic,
            if (lake.endorheic) null else "cell-${lake.outletCell}")

    private fun terminal(d: IntArray, start: Int): Int { var i=start; var steps=0
        while (d[i] >= 0 && steps++ < d.size) i=d[i]
        return i
    }
}
