package com.dungeonMaster.terrainresearch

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
class RegionHydrologyContract(val version: Int, val generatorVersion: String, val seed: Long, val bounds: RegionBounds,
    val parentSize: Int, parentCellIds: Collection<Int>, parentCatchments: Collection<CatchmentConstraint>,
    ports: Collection<BoundaryRiverPort>, lakes: Collection<LakeConnection>, boundaryElevationsM: Map<String, Double>) {
    val parentCellIds:List<Int> = Collections.unmodifiableList(ArrayList(parentCellIds))
    val parentCatchments:List<CatchmentConstraint> = Collections.unmodifiableList(ArrayList(parentCatchments))
    val ports:List<BoundaryRiverPort> = Collections.unmodifiableList(ArrayList(ports))
    val lakes:List<LakeConnection> = Collections.unmodifiableList(ArrayList(lakes))
    val boundaryElevationsM:Map<String,Double> = Collections.unmodifiableMap(LinkedHashMap(boundaryElevationsM))
}
/** Immutable value snapshot of the authoritative L0 arrays. Elevations and flows use metres and m³/year. */
class GlobalHydrologySnapshot(val version:Int,val generatorVersion:String,val seed:Long,val size:Int,val worldExtentM:Double,
    val cellSizeM:Double,elevationM:Collection<Double>,downstream:Collection<Int>,annualRunoffM3:Collection<Double>,
    accumulatedAnnualFlowM3:Collection<Double>,watershedIds:Collection<Int>,riverCells:Collection<Int>,lakeConnections:Collection<LakeConnection>) {
    val elevationM:List<Double> = Collections.unmodifiableList(ArrayList(elevationM))
    val downstream:List<Int> = Collections.unmodifiableList(ArrayList(downstream))
    val annualRunoffM3:List<Double> = Collections.unmodifiableList(ArrayList(annualRunoffM3))
    val accumulatedAnnualFlowM3:List<Double> = Collections.unmodifiableList(ArrayList(accumulatedAnnualFlowM3))
    val watershedIds:List<Int> = Collections.unmodifiableList(ArrayList(watershedIds))
    val riverCells:List<Int> = Collections.unmodifiableList(ArrayList(riverCells))
    val lakeConnections:List<LakeConnection> = Collections.unmodifiableList(ArrayList(lakeConnections))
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
        return GlobalHydrologySnapshot(CONTRACT_VERSION,GENERATOR_VERSION,world.seed.value,size,WORLD_M,h.cellSizeMeters.toDouble(),
            (0 until size*size).map { i -> world.fields.height[i/size][i%size]*3500.0 },
            h.downstream.toList(),h.localRunoffM3PerYear.map { it.toDouble() },h.accumulation.map { it.toDouble() },
            h.watershedIds.toList(),h.riverMask.indices.filter { h.riverMask[it] },
            h.lakes.map { lake -> LakeConnection("lake-${world.seed.value}-${lake.cells.minOrNull() ?: -1}",lake.surfaceElevationMeters.toDouble(),lake.endorheic,if(lake.endorheic)null else "cell-${lake.outletCell}") })
    }

    /** Extract a stable contract from the authoritative L0 graph; identifiers are coordinate/seed based. */
    internal fun contract(world: GeneratedWorld, bounds: RegionBounds): RegionHydrologyContract {
        require(bounds.minX + bounds.width <= WORLD_M && bounds.minY + bounds.height <= WORLD_M)
        val h = world.hydrology; val n = world.size; val dx = WORLD_M / (n - 1)
        fun inside(i: Int): Boolean { val x = (i % n) * dx; val y = (i / n) * dx
            return x >= bounds.minX && x <= bounds.minX + bounds.width && y >= bounds.minY && y <= bounds.minY + bounds.height }
        val cells = h.riverMask.indices.filter(::inside)
        val ports = ArrayList<BoundaryRiverPort>()
        val riverCells = h.riverMask.indices.filter { h.riverMask[it] }
        val outletByCell = IntArray(n*n) { -1 }
        val segmentByCell = HashMap<Int, Int>()
        h.riverPaths.forEachIndexed { segment, path -> path.forEach { segmentByCell.putIfAbsent(it, segment) } }
        // D8 is acyclic in the accepted L0 contract. Memoize terminal identity for stable river IDs.
        for (start in riverCells) if (outletByCell[start] < 0) {
            val chain = ArrayList<Int>(); var at=start
            while (at >= 0 && outletByCell[at] < 0 && h.downstream[at] >= 0) { chain += at; at=h.downstream[at] }
            val terminal = if (at >= 0 && outletByCell[at] >= 0) outletByCell[at] else at
            chain.forEach { outletByCell[it]=terminal }
        }
        for (i in riverCells) {
            val d = h.downstream[i]
            if (d < 0 || inside(i) == inside(d)) continue
            val upstreamInside = inside(i)
            val aX=(i%n)*dx; val aY=(i/n)*dx; val bX=(d%n)*dx; val bY=(d/n)*dx
            // Exact intersection with the rectangular physical region boundary.
            val candidates=ArrayList<Pair<Double,Double>>()
            if (bX != aX) for (edgeX in listOf(bounds.minX,bounds.minX+bounds.width)) {
                val t=(edgeX-aX)/(bX-aX); val y=aY+t*(bY-aY)
                if(t in 0.0..1.0 && y>=bounds.minY-1e-8 && y<=bounds.minY+bounds.height+1e-8) candidates+=edgeX to y
            }
            if (bY != aY) for (edgeY in listOf(bounds.minY,bounds.minY+bounds.height)) {
                val t=(edgeY-aY)/(bY-aY); val x=aX+t*(bX-aX)
                if(t in 0.0..1.0 && x>=bounds.minX-1e-8 && x<=bounds.minX+bounds.width+1e-8) candidates+=x to edgeY
            }
            val (px,py)=candidates.firstOrNull() ?: continue
            // River branch identity is independent of its shared drainage destination.
            val segment = segmentByCell[i] ?: -1
            val riverId=if (segment >= 0) "segment-${world.seed.value}-$segment" else "segment-${world.seed.value}-cell-$i"
            val portId="port-$riverId-${minOf(i,d)}-${maxOf(i,d)}"
            val flow=h.accumulation[i]
            ports += BoundaryRiverPort(portId,riverId,if(upstreamInside)i else d,px,py,flow.toDouble(),
                if(upstreamInside) h.watershedIds[i] else h.watershedIds[d],
                outletByCell[i].takeIf { it >= 0 }?.let { "cell-$it" } ?: "UNASSIGNED_TERMINAL",!upstreamInside)
        }
        val lakes = h.lakes.filter { lake -> lake.cells.any(::inside) }.map { lake ->
            LakeConnection("lake-${world.seed.value}-${lake.cells.minOrNull() ?: -1}", lake.surfaceElevationMeters.toDouble(), lake.endorheic,
                if (lake.endorheic) null else "cell-${lake.outletCell}") }
        fun boundaryHeight(xM:Double,yM:Double):Double {
            val gx=(xM/dx).toInt().coerceIn(0,n-1); val gy=(yM/dx).toInt().coerceIn(0,n-1)
            return h.filledHeight[gy*n+gx].toDouble()*3500.0
        }
        val midX=bounds.minX+bounds.width/2; val midY=bounds.minY+bounds.height/2
        val boundsElev = linkedMapOf("west" to boundaryHeight(bounds.minX,midY), "east" to boundaryHeight(bounds.minX+bounds.width,midY),
            "south" to boundaryHeight(midX,bounds.minY), "north" to boundaryHeight(midX,bounds.minY+bounds.height))
        val constraints = cells.map { cell ->
            val end = outletByCell[cell].takeIf { it >= 0 } ?: terminal(h.downstream, cell)
            CatchmentConstraint(cell, h.watershedIds[cell], "cell-$end")
        }
        return RegionHydrologyContract(CONTRACT_VERSION, GENERATOR_VERSION, world.seed.value, bounds, n,
            cells, constraints, ports.sortedBy { it.id }, lakes.sortedBy { it.lakeId }, boundsElev)
    }

    private fun terminal(d: IntArray, start: Int): Int { var i=start; var steps=0
        while (d[i] >= 0 && steps++ < d.size) i=d[i]
        return i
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
        val n=world.size; val count=w*h
        val parent=DoubleArray(count); val elev=DoubleArray(count); val downs=IntArray(count){-1}; val ids=arrayOfNulls<String>(count)
        var k=0
        for(y in 0 until h) for(x in 0 until w) { val px=bounds.minX+(x+.5)*cellSizeM; val py=bounds.minY+(y+.5)*cellSizeM
            val base=sampleParentElevation(world,px,py); parent[k]=base
            val detail=12.0*detailNoise(world,px,py,2000.0)+4.0*detailNoise(world,px,py,1000.0)
            elev[k]=base+detail; k++ }
        val ports=c.ports
        // Boundary records are transfers, not evidence that a regional path can be routed. Until
        // parent-edge traversal is used to produce a region subgraph, routing stays unsupported.
        val connections=ArrayList<RequiredRegionalConnection>(); val unmatched=ports.size
        val routed=ConstrainedRegionalRouter.route(w,h,elev,connections)
        val flowsIn=ports.filter{it.incoming}.sumOf{it.annualFlowM3}; val flowsOut=ports.filter{!it.incoming}.sumOf{it.annualFlowM3}
        var regionalRunoff=0.0
        for(py in 0 until n) for(px in 0 until n) {
            val wx=px*WORLD_M/(n-1); val wy=py*WORLD_M/(n-1)
            if(wx>=bounds.minX&&wx<bounds.minX+bounds.width&&wy>=bounds.minY&&wy<bounds.minY+bounds.height)
                regionalRunoff+=world.hydrology.localRunoffM3PerYear[py*n+px].toDouble()
        }
        val budget=WaterBudget(flowsIn,regionalRunoff,flowsOut)
        val residualLimit=max(1.0,1e-9*(flowsIn+regionalRunoff))
        val waterValid=kotlin.math.abs(budget.residual)<=residualLimit
        val routesValid=routed.satisfied && unmatched==0
        val allConstraintsValid=routesValid&&waterValid&&c.lakes.isEmpty()
        val status=when { ports.isEmpty()->"NO_VISIBLE_RIVER_PORTS"; allConstraintsValid->"ROUTED_PARTIAL"; else->"UNSUPPORTED_ROUTING" }
        for ((id,path) in routed.paths) for (node in path) ids[node]=id
        val canonical=buildString {
            append(world.seed.value).append('|').append(bounds).append('|').append(cellSizeM).append('|')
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
        val hash=MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray()).joinToString("") { "%02x".format(it) }
        return RegionalHydrologyResult(status,c,cellSizeM,w,h,routed.conditionedHeightM,parent,elev.copyOf(),routed.downstream,ids,budget,hash,
            when { !routesValid->"Parent-graph traversal is not implemented; $unmatched visible ports were not paired or routed"; !waterValid->"Regional water residual ${budget.residual} exceeds tolerance $residualLimit; no normalization applied"; c.lakes.isNotEmpty()->"Parent lake is present; child lake routing is unsupported"; else->"Mandatory rivers routed, but local tributary network and lake model are not implemented; result is not accepted." },
            routed.paths.size,if(routed.satisfied)0 else 1,routed.maxRaiseM)
    }
}

/** Run a bounded, synthetic-first Phase 3A pilot and write isolated artifacts. */
object TerrainHierarchyPhase3A {
    private val syntheticCases = listOf("straight-crossing", "diagonal-crossing", "boundary-confluence", "multiple-incoming",
        "local-tributary", "cross-boundary-lake", "spillway", "endorheic-basin", "flat-with-outlet",
        "competing-drainage", "river-free", "impossible-constraint", "reverse-order")

    @JvmStatic fun main(args: Array<String>) {
        val out=File(args.firstOrNull() ?: "build/terrain-research/hierarchy-phase-3a")
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output must be new or empty: $out" }; out.mkdirs()
        val seeds=listOf(24301L,871107L,285101L,31693L,229668L)
        val contracts=StringBuilder(); val boundary=StringBuilder("case,cell_m,seed,status,ports,shared_edge_sample_discrepancy_m\n")
        val connectivity=StringBuilder("case,cell_m,seed,visible_ports,route_attempts,routed_connections,routing_failures,invalid_downstream_references,routing_cycles,unexplained_sinks,global_destination_preserved,added_tributary_length_m,status\n")
        val water=StringBuilder("case,cell_m,seed,incoming_m3_y,regional_runoff_m3_y,outgoing_m3_y,losses_m3_y,storage_change_m3_y,residual_m3_y,status\n")
        val conditioning=StringBuilder("case,cell_m,seed,max_detail_m,rms_detail_m,max_conditioning_m,rms_conditioning_m,status\n")
        val lakes=StringBuilder("case,cell_m,seed,parent_lakes,referenced_lakes,validated_continuous_lakes,status\n")
        val determinism=StringBuilder("case,cell_m,seed,hash_a,hash_b,match\n")
        val performance=StringBuilder("case,cell_m,seed,generation_ms,allocation_bytes_approx,cells\n")
        val failures=StringBuilder("case,cell_m,seed,category,count,detail\n")
        val fixtures=StringBuilder("fixture,expected_behavior,prototype_outcome\n")
        syntheticCases.forEach { fixtures.append("$it,hydrological invariant,NOT_EXECUTED_BY_PHASE3A_RUNNER\n") }
        var pilotCount=0
        var firstResult: RegionalHydrologyResult?=null
        var firstWorld: GeneratedWorld?=null
        var firstBounds: RegionBounds?=null
        for (seed in seeds) {
            val world=WorldModelGenerator(175).generate(WorldSeed(seed))
            for ((label,size,cell) in listOf(Triple("region-16km",16_000,250),Triple("region-32km",32_000,125))) {
                val slots=350_000/size
                val sx=Math.floorMod(WorldSeed(seed).derive(size.toLong()).toInt(),slots)
                val sy=Math.floorMod(WorldSeed(seed).derive(size.toLong()+1).toInt(),slots)
                val bounds=RegionBounds((sx*size).toDouble(),(sy*size).toDouble(),size.toDouble(),size.toDouble())
                val start=System.nanoTime(); val result=HierarchyPhase3A.refine(world,bounds,cell); val elapsed=(System.nanoTime()-start)/1e6
                if(firstResult==null){firstResult=result;firstWorld=world;firstBounds=bounds}; pilotCount++
                val key="$label-$seed"; contracts.append(contractJson(result.contract)).append('\n')
                val portCount=result.contract.ports.size
                val incoming=result.contract.ports.filter{it.incoming}.sumOf{it.annualFlowM3}
                val outgoing=result.contract.ports.filter{!it.incoming}.sumOf{it.annualFlowM3}
                val eastBounds=RegionBounds(bounds.minX+bounds.width,bounds.minY,bounds.width,bounds.height)
                val edgeError=if(eastBounds.minX+eastBounds.width<=350_000) (0..8).maxOf { j ->
                    val y=bounds.minY+bounds.height*j/8.0
                    kotlin.math.abs(HierarchyPhase3A.sampleForRegion(world,bounds,bounds.minX+bounds.width,y)-HierarchyPhase3A.sampleForRegion(world,eastBounds,eastBounds.minX,y))
                }.toString() else "not_tested_at_eastern_world_edge"
                boundary.append("$label,$cell,$seed,${result.status},$portCount,$edgeError\n")
                val invalid="NOT_VALIDATED_PARENT_GRAPH"
                val cycles="NOT_VALIDATED_PARENT_GRAPH"
                val sinks="NOT_VALIDATED_PARENT_GRAPH"
                val destinationPreserved="NOT_VALIDATED_PARENT_GRAPH"
                connectivity.append("$label,$cell,$seed,$portCount,0,${result.routedConnections},${result.routingFailures},$invalid,$cycles,$sinks,$destinationPreserved,0.0,${result.status}\n")
                water.append("$label,$cell,$seed,$incoming,${result.waterBudget.regionalRunoffM3PerYear},$outgoing,${result.waterBudget.lossesM3PerYear},${result.waterBudget.storageChangeM3PerYear},${result.waterBudget.residual},${result.status}\n")
                var maxDiff=0.0; var sumSq=0.0; var maxRaise=0.0; var raiseSq=0.0
                for(i in result.elevationM.indices){val d=result.unconditionedElevationM[i]-result.parentElevationM[i];maxDiff=max(maxDiff,kotlin.math.abs(d));sumSq+=d*d
                    val raise=result.elevationM[i]-result.unconditionedElevationM[i];maxRaise=max(maxRaise,raise);raiseSq+=raise*raise}
                conditioning.append("$label,$cell,$seed,$maxDiff,${kotlin.math.sqrt(sumSq/result.elevationM.size)},$maxRaise,${kotlin.math.sqrt(raiseSq/result.elevationM.size)},${result.status}\n")
                lakes.append("$label,$cell,$seed,${result.contract.lakes.size},${result.contract.lakes.size},0,NOT_VALIDATED\n")
                val again=HierarchyPhase3A.refine(world,bounds,cell)
                determinism.append("$label,$cell,$seed,${result.contentHash},${again.contentHash},${result.contentHash==again.contentHash}\n")
                performance.append("$label,$cell,$seed,$elapsed,${result.elevationM.size*32L},${result.elevationM.size}\n")
                if(result.status=="UNSUPPORTED_ROUTING")
                    failures.append("$label,$cell,$seed,unsupported-routing,$portCount,${result.message.replace(',',';')}\n")
                else if(result.status!="ROUTED_PARTIAL" && result.status!="NO_VISIBLE_RIVER_PORTS")
                    failures.append("$label,$cell,$seed,regional-constraint-failure,${result.routingFailures},${result.message.replace(',',';')}\n")
                else failures.append("$label,$cell,$seed,partial-model-limit,1,local_tributaries_and_full_water_balance_not_yet_accepted\n")
            }
        }
        File(out,"manifest.json").writeText("""{"schemaVersion":1,"phase":"3A","status":"CONDITIONAL","seeds":$seeds,"productionResolution":175,"syntheticFixtureCases":${syntheticCases.size},"syntheticCasesExecuted":0,"pilotRegions":$pilotCount,"detailWavelengthsMeters":[2000,1000],"detailPeakAmplitudesMeters":[12,4],"routingStatus":"UNSUPPORTED_PENDING_PARENT_GRAPH_TRAVERSAL","destinationValidation":"NOT_VALIDATED_PARENT_GRAPH"}""")
        File(out,"architecture.md").writeText("""# Phase 3A architecture\n\nL0 remains `NoiseFields` + `HydrologyResolver` at R1 (175², 2 km cells). `GlobalHydrologySnapshot` captures immutable value lists for terrain, D8, annual runoff, accumulated flow, watersheds, river cells and lakes. Bounds use southwest-origin metres; parent interpolation uses endpoint nodes and L1 samples cell centres.\n\nTerrain uses bilinear parent elevation plus globally anchored smooth detail (2 km/12 m and 1 km/4 m peak). Regional routing is unsupported because this runner has not built a parent-derived regional subgraph. Route counts do not validate destination preservation. Sink and destination diagnostics are marked `NOT_VALIDATED_PARENT_GRAPH`; an empty visible river-port set is `NO_VISIBLE_RIVER_PORTS`, independently of runoff. Synthetic fixture rows from this runner are `NOT_EXECUTED`. Visible-river ports remain a subset of hydrological transfers. Production code/defaults are untouched.\n""")
        File(out,"boundary-consistency.csv").writeText(boundary.toString())
        File(out,"river-connectivity.csv").writeText(connectivity.toString())
        File(out,"water-balance.csv").writeText(water.toString())
        File(out,"terrain-conditioning.csv").writeText(conditioning.toString())
        File(out,"lake-continuity.csv").writeText(lakes.toString())
        File(out,"determinism.csv").writeText(determinism.toString())
        File(out,"performance.csv").writeText(performance.toString())
        File(out,"failure-inventory.csv").writeText(failures.toString())
        File(out,"synthetic-fixtures.csv").writeText(fixtures.toString())
        File(out,"region-contracts.jsonl").writeText(contracts.toString())
        File(out,"hierarchy-phase-3a-report.md").writeText("""# Terrain Research — Phase 3A

**Decision: CONDITIONAL.** The pilot ran five prescribed seeds at 16 km / 250 m and 32 km / 125 m (10 region cases). Regional routing is unsupported until mandatory connections are derived by traversal of the parent hydrology graph. No regional hydrology result qualifies as accepted because local tributaries, complete catchment routing, full runoff reconciliation and cross-region lake routing are incomplete. The 20-seed expansion was not started because the full topology and water gates are not met.

## Predeclared tolerances

- Deterministic same-input content hash: exact match.
- Parent interpolation repeatability: IEEE-754 exact. L1 samples are cell centres; nine shared edge points are compared by evaluating each side's inclusive region contract at identical global coordinates.
- Boundary port position: exact physical edge intersection; flow serialization tolerance 1e-6 m³/year.
- Water residual: max(1 m³/year, 1e-9 × total inflow).
- Accepted topology: zero invalid references, cycles and unexplained sinks; all mandatory connections retained.
- A route requiring over 100 m of upstream conditioning is unsatisfied. Any unresolved mandatory port makes the region UNSATISFIED.

## Measurements and scope

Terrain detail uses globally anchored smooth value noise at 2 km / 12 m peak and 1 km / 4 m peak. Fixture rows emitted by this Phase 3A runner are explicitly marked NOT_EXECUTED; executed synthetic results are recorded by the Phase 3A.1 test suite. Connectivity destination preservation and regional sink checks are NOT_VALIDATED_PARENT_GRAPH. A no-port result is `NO_VISIBLE_RIVER_PORTS` and does not imply zero local runoff. Neighbor raster seams visualize unconditioned sample agreement only; they do not prove conditioned terrain continuity. Regional routing remains unsupported, lake continuity is not validated, and the 20-seed and 200-seed benchmarks were not run. Production remains 175².
""")
        File(out,"README.md").writeText("# Hierarchy Phase 3A\n\nIsolated L0-to-L1 prototype. See report and architecture. Not integrated into gameplay or production generation.\n")
        val diagnostics=File(out,"diagnostics"); diagnostics.mkdirs()
        firstResult?.let { result ->
            renderDiagnostic(result.parentElevationM,result.widthCells,result.heightCells,File(diagnostics,"parent-interpolated-elevation.png"))
            renderDiagnostic(DoubleArray(result.elevationM.size){result.unconditionedElevationM[it]-result.parentElevationM[it]},result.widthCells,result.heightCells,File(diagnostics,"added-detail.png"))
            renderDiagnostic(result.elevationM,result.widthCells,result.heightCells,File(diagnostics,"regional-terrain.png"))
            renderDiagnostic(DoubleArray(result.elevationM.size){result.elevationM[it]-result.unconditionedElevationM[it]},result.widthCells,result.heightCells,File(diagnostics,"conditioning-difference.png"))
            renderRivers(result,File(diagnostics,"regional-river-ports-and-routed-corridors.png"))
        }
        if(firstWorld!=null && firstBounds!=null) renderGlobal(firstWorld!!,firstBounds!!,File(diagnostics,"global-parent-rivers-and-region.png"))
        if(firstWorld!=null && firstBounds!=null && firstResult!=null && firstBounds!!.minX+2*firstBounds!!.width<=350_000) {
            val neighborBounds=RegionBounds(firstBounds!!.minX+firstBounds!!.width,firstBounds!!.minY,firstBounds!!.width,firstBounds!!.height)
            val neighbor=HierarchyPhase3A.refine(firstWorld!!,neighborBounds,firstResult!!.cellSizeM)
            renderStitched(firstResult!!,neighbor,File(diagnostics,"stitched-adjacent-regions.png"))
        }
    }

    private fun contractJson(c: RegionHydrologyContract): String = buildString {
        append("{\"version\":${c.version},\"generatorVersion\":\"${c.generatorVersion}\",\"seed\":${c.seed},")
        append("\"bounds\":{\"minX\":${c.bounds.minX},\"minY\":${c.bounds.minY},\"width\":${c.bounds.width},\"height\":${c.bounds.height}},")
        append("\"parentSize\":${c.parentSize},\"parentCellIds\":[${c.parentCellIds.joinToString()}],\"ports\":[")
        append(c.ports.joinToString(",") { "{\"id\":\"${it.id}\",\"riverId\":\"${it.riverId}\",\"parentCell\":${it.parentCell},\"x\":${it.x},\"y\":${it.y},\"annualFlowM3\":${it.annualFlowM3},\"watershedId\":${it.watershedId},\"destination\":\"${it.downstreamDestination}\",\"incoming\":${it.incoming}}" })
        append("],\"catchments\":[${c.parentCatchments.joinToString(",") { "{\"parentCell\":${it.parentCell},\"watershedId\":${it.watershedId},\"destination\":\"${it.destination}\"}" }}],")
        append("\"boundaryElevationsM\":{${c.boundaryElevationsM.entries.joinToString(",") { "\"${it.key}\":${it.value}" }}},")
        append("\"lakes\":[${c.lakes.joinToString(",") { "{\"id\":\"${it.lakeId}\",\"surfaceElevationM\":${it.surfaceElevationM},\"endorheic\":${it.endorheic},\"spillwayDestination\":${it.spillwayDestination?.let { d -> "\"$d\"" } ?: "null"}}" }}]}")
    }

    private fun renderDiagnostic(values:DoubleArray,w:Int,h:Int,file:File) {
        val image=BufferedImage(w,h,BufferedImage.TYPE_INT_RGB)
        val lo=values.minOrNull()?:0.0; val hi=values.maxOrNull()?:1.0
        for(y in 0 until h) for(x in 0 until w) { val v=((values[y*w+x]-lo)/(hi-lo).coerceAtLeast(1e-9)).coerceIn(0.0,1.0)
            image.setRGB(x,h-1-y,Color((45+180*v).toInt(),(55+155*v).toInt(),(65+100*v).toInt()).rgb) }
        ImageIO.write(image,"png",file)
    }

    private fun renderRivers(result:RegionalHydrologyResult,file:File) {
        val w=result.widthCells; val h=result.heightCells
        val image=BufferedImage(w,h,BufferedImage.TYPE_INT_RGB)
        val lo=result.elevationM.minOrNull()?:0.0; val hi=result.elevationM.maxOrNull()?:1.0
        for(y in 0 until h) for(x in 0 until w) {
            val v=((result.elevationM[y*w+x]-lo)/(hi-lo).coerceAtLeast(1e-9)).coerceIn(0.0,1.0)
            image.setRGB(x,h-1-y,Color((35+115*v).toInt(),(50+105*v).toInt(),(35+65*v).toInt()).rgb)
        }
        for(i in result.downstream.indices) { val d=result.downstream[i]
            if(d>=0&&result.riverIds[i]!=null){image.setRGB(i%w,h-1-i/w,Color(20,105,220).rgb);image.setRGB(d%w,h-1-d/w,Color(20,105,220).rgb)}
        }
        for(port in result.contract.ports) {
            val x=(((port.x-result.contract.bounds.minX)/result.cellSizeM)-0.5).toInt().coerceIn(0,w-1)
            val y=(((port.y-result.contract.bounds.minY)/result.cellSizeM)-0.5).toInt().coerceIn(0,h-1)
            image.setRGB(x,h-1-y,if(port.incoming)Color.GREEN.rgb else Color.RED.rgb)
        }
        ImageIO.write(image,"png",file)
    }

    private fun renderGlobal(world:GeneratedWorld,bounds:RegionBounds,file:File) {
        val n=world.size; val image=BufferedImage(n,n,BufferedImage.TYPE_INT_RGB)
        val values=world.fields.height.flatMap{it.asIterable()}; val lo=values.minOrNull()?:0f; val hi=values.maxOrNull()?:1f
        for(y in 0 until n) for(x in 0 until n) {
            val v=((world.fields.height[y][x]-lo)/(hi-lo).coerceAtLeast(1e-6f)).coerceIn(0f,1f)
            image.setRGB(x,n-1-y,if(world.hydrology.riverMask[y*n+x]) Color(20,115,210).rgb else Color((40+170*v).toInt(),(55+155*v).toInt(),(70+105*v).toInt()).rgb)
        }
        val scale=(n-1)/350_000.0; val x0=(bounds.minX*scale).toInt(); val x1=((bounds.minX+bounds.width)*scale).toInt(); val y0=(bounds.minY*scale).toInt(); val y1=((bounds.minY+bounds.height)*scale).toInt()
        for(x in x0..x1){image.setRGB(x,n-1-y0,Color.RED.rgb);image.setRGB(x,n-1-y1,Color.RED.rgb)}
        for(y in y0..y1){image.setRGB(x0,n-1-y,Color.RED.rgb);image.setRGB(x1,n-1-y,Color.RED.rgb)}
        ImageIO.write(image,"png",file)
    }

    private fun renderStitched(left:RegionalHydrologyResult,right:RegionalHydrologyResult,file:File) {
        require(left.widthCells==right.widthCells && left.heightCells==right.heightCells && left.cellSizeM==right.cellSizeM)
        val lo=minOf(left.elevationM.minOrNull()?:0.0,right.elevationM.minOrNull()?:0.0)
        val hi=maxOf(left.elevationM.maxOrNull()?:1.0,right.elevationM.maxOrNull()?:1.0)
        val image=BufferedImage(left.widthCells*2,left.heightCells,BufferedImage.TYPE_INT_RGB)
        for(y in 0 until left.heightCells) for(x in 0 until left.widthCells*2) {
            val source=if(x<left.widthCells) left.elevationM[y*left.widthCells+x] else right.elevationM[y*right.widthCells+x-left.widthCells]
            val v=((source-lo)/(hi-lo).coerceAtLeast(1e-9)).coerceIn(0.0,1.0)
            image.setRGB(x,left.heightCells-1-y,Color((45+180*v).toInt(),(55+155*v).toInt(),(65+100*v).toInt()).rgb)
        }
        ImageIO.write(image,"png",file)
    }
}
