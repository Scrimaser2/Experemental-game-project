package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.io.File
import kotlin.math.max

/** Run a bounded, synthetic-first Phase 3A pilot and write isolated artifacts. */
object TerrainHierarchyPhase3A {
    private val syntheticCases = listOf("straight-crossing", "diagonal-crossing", "boundary-confluence", "multiple-incoming",
        "local-tributary", "cross-boundary-lake", "spillway", "endorheic-basin", "flat-with-outlet",
        "competing-drainage", "river-free", "impossible-constraint", "reverse-order")

    private class PilotOutputs {
        val contracts=StringBuilder()
        val boundary=StringBuilder("case,cell_m,seed,status,ports,shared_edge_sample_discrepancy_m\n")
        val connectivity=StringBuilder("case,cell_m,seed,visible_ports,route_attempts,routed_connections,routing_failures,invalid_downstream_references,routing_cycles,unexplained_sinks,global_destination_preserved,added_tributary_length_m,status\n")
        val water=StringBuilder("case,cell_m,seed,incoming_m3_y,regional_runoff_m3_y,outgoing_m3_y,losses_m3_y,storage_change_m3_y,residual_m3_y,status\n")
        val conditioning=StringBuilder("case,cell_m,seed,max_detail_m,rms_detail_m,max_conditioning_m,rms_conditioning_m,status\n")
        val lakes=StringBuilder("case,cell_m,seed,parent_lakes,referenced_lakes,validated_continuous_lakes,status\n")
        val determinism=StringBuilder("case,cell_m,seed,hash_a,hash_b,match\n")
        val performance=StringBuilder("case,cell_m,seed,generation_ms,allocation_bytes_approx,cells\n")
        val failures=StringBuilder("case,cell_m,seed,category,count,detail\n")
        val fixtures=StringBuilder("fixture,expected_behavior,prototype_outcome\n")
        var pilotCount=0
        var firstResult: RegionalHydrologyResult?=null
        var firstWorld: GeneratedWorld?=null
        var firstBounds: RegionBounds?=null
    }

    @JvmStatic fun main(args: Array<String>) {
        val out=File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a")
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output must be new or empty: $out" }; out.mkdirs()
        val seeds=listOf(24301L,871107L,285101L,31693L,229668L)
        val outputs=PilotOutputs()
        syntheticCases.forEach { outputs.fixtures.append("$it,hydrological invariant,NOT_EXECUTED_BY_PHASE3A_RUNNER\n") }
        for (seed in seeds) {
            val world=WorldModelGenerator(175).generate(WorldSeed(seed))
            for ((label,size,cell) in listOf(Triple("region-16km",16_000,250),Triple("region-32km",32_000,125))) {
                runPilotCase(outputs,world,seed,label,size,cell)
            }
        }
        writeOutputs(out,seeds,outputs)
        writeReport(out)
        writeDiagnostics(out,outputs)
    }

    private fun runPilotCase(outputs:PilotOutputs,world:GeneratedWorld,seed:Long,label:String,size:Int,cell:Int) {
        val slots=350_000/size
        val sx=Math.floorMod(WorldSeed(seed).derive(size.toLong()).toInt(),slots)
        val sy=Math.floorMod(WorldSeed(seed).derive(size.toLong()+1).toInt(),slots)
        val bounds=RegionBounds((sx*size).toDouble(),(sy*size).toDouble(),size.toDouble(),size.toDouble())
        val start=System.nanoTime(); val result=HierarchyPhase3A.refine(world,bounds,cell); val elapsed=(System.nanoTime()-start)/1e6
        if(outputs.firstResult==null){outputs.firstResult=result;outputs.firstWorld=world;outputs.firstBounds=bounds}; outputs.pilotCount++
        val key="$label-$seed"; outputs.contracts.append(TerrainHierarchyPhase3ARendering.contractJson(result.contract)).append('\n')
        val portCount=result.contract.ports.size
        val incoming=result.contract.ports.filter{it.incoming}.sumOf{it.annualFlowM3}
        val outgoing=result.contract.ports.filter{!it.incoming}.sumOf{it.annualFlowM3}
        val eastBounds=RegionBounds(bounds.minX+bounds.width,bounds.minY,bounds.width,bounds.height)
        val edgeError=if(eastBounds.minX+eastBounds.width<=350_000) (0..8).maxOf { j ->
            val y=bounds.minY+bounds.height*j/8.0
            kotlin.math.abs(HierarchyPhase3A.sampleForRegion(world,bounds,bounds.minX+bounds.width,y)-HierarchyPhase3A.sampleForRegion(world,eastBounds,eastBounds.minX,y))
        }.toString() else "not_tested_at_eastern_world_edge"
        outputs.boundary.append("$label,$cell,$seed,${result.status},$portCount,$edgeError\n")
        val invalid="NOT_VALIDATED_PARENT_GRAPH"
        val cycles="NOT_VALIDATED_PARENT_GRAPH"
        val sinks="NOT_VALIDATED_PARENT_GRAPH"
        val destinationPreserved="NOT_VALIDATED_PARENT_GRAPH"
        outputs.connectivity.append("$label,$cell,$seed,$portCount,0,${result.routedConnections},${result.routingFailures},$invalid,$cycles,$sinks,$destinationPreserved,0.0,${result.status}\n")
        outputs.water.append("$label,$cell,$seed,$incoming,${result.waterBudget.regionalRunoffM3PerYear},$outgoing,${result.waterBudget.lossesM3PerYear},${result.waterBudget.storageChangeM3PerYear},${result.waterBudget.residual},${result.status}\n")
        var maxDiff=0.0; var sumSq=0.0; var maxRaise=0.0; var raiseSq=0.0
        for(i in result.elevationM.indices){val d=result.unconditionedElevationM[i]-result.parentElevationM[i];maxDiff=max(maxDiff,kotlin.math.abs(d));sumSq+=d*d
            val raise=result.elevationM[i]-result.unconditionedElevationM[i];maxRaise=max(maxRaise,raise);raiseSq+=raise*raise}
        outputs.conditioning.append("$label,$cell,$seed,$maxDiff,${kotlin.math.sqrt(sumSq/result.elevationM.size)},$maxRaise,${kotlin.math.sqrt(raiseSq/result.elevationM.size)},${result.status}\n")
        outputs.lakes.append("$label,$cell,$seed,${result.contract.lakes.size},${result.contract.lakes.size},0,NOT_VALIDATED\n")
        val again=HierarchyPhase3A.refine(world,bounds,cell)
        outputs.determinism.append("$label,$cell,$seed,${result.contentHash},${again.contentHash},${result.contentHash==again.contentHash}\n")
        outputs.performance.append("$label,$cell,$seed,$elapsed,${result.elevationM.size*32L},${result.elevationM.size}\n")
        if(result.status=="UNSUPPORTED_ROUTING")
            outputs.failures.append("$label,$cell,$seed,unsupported-routing,$portCount,${result.message.replace(',',';')}\n")
        else if(result.status!="ROUTED_PARTIAL" && result.status!="NO_VISIBLE_RIVER_PORTS")
            outputs.failures.append("$label,$cell,$seed,regional-constraint-failure,${result.routingFailures},${result.message.replace(',',';')}\n")
        else outputs.failures.append("$label,$cell,$seed,partial-model-limit,1,local_tributaries_and_full_water_balance_not_yet_accepted\n")
    }

    private fun writeOutputs(out:File,seeds:List<Long>,outputs:PilotOutputs) {
        File(out,"manifest.json").writeText("""{"schemaVersion":1,"phase":"3A","status":"CONDITIONAL","seeds":$seeds,"productionResolution":175,"syntheticFixtureCases":${syntheticCases.size},"syntheticCasesExecuted":0,"pilotRegions":${outputs.pilotCount},"detailWavelengthsMeters":[2000,1000],"detailPeakAmplitudesMeters":[12,4],"routingStatus":"UNSUPPORTED_PENDING_PARENT_GRAPH_TRAVERSAL","destinationValidation":"NOT_VALIDATED_PARENT_GRAPH"}""")
        File(out,"architecture.md").writeText("""# Phase 3A architecture\n\nL0 remains `NoiseFields` + `HydrologyResolver` at R1 (175², 2 km cells). `GlobalHydrologySnapshot` captures immutable value lists for terrain, D8, annual runoff, accumulated flow, watersheds, river cells and lakes. Bounds use southwest-origin metres; parent interpolation uses endpoint nodes and L1 samples cell centres.\n\nTerrain uses bilinear parent elevation plus globally anchored smooth detail (2 km/12 m and 1 km/4 m peak). Regional routing is unsupported because this runner has not built a parent-derived regional subgraph. Route counts do not validate destination preservation. Sink and destination diagnostics are marked `NOT_VALIDATED_PARENT_GRAPH`; an empty visible river-port set is `NO_VISIBLE_RIVER_PORTS`, independently of runoff. Synthetic fixture rows from this runner are `NOT_EXECUTED`. Visible-river ports remain a subset of hydrological transfers. Production code/defaults are untouched.\n""")
        File(out,"boundary-consistency.csv").writeText(outputs.boundary.toString())
        File(out,"river-connectivity.csv").writeText(outputs.connectivity.toString())
        File(out,"water-balance.csv").writeText(outputs.water.toString())
        File(out,"terrain-conditioning.csv").writeText(outputs.conditioning.toString())
        File(out,"lake-continuity.csv").writeText(outputs.lakes.toString())
        File(out,"determinism.csv").writeText(outputs.determinism.toString())
        File(out,"performance.csv").writeText(outputs.performance.toString())
        File(out,"failure-inventory.csv").writeText(outputs.failures.toString())
        File(out,"synthetic-fixtures.csv").writeText(outputs.fixtures.toString())
        File(out,"region-contracts.jsonl").writeText(outputs.contracts.toString())
    }

    private fun writeReport(out:File) {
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
    }

    private fun writeDiagnostics(out:File,outputs:PilotOutputs) {
        val diagnostics=File(out,"diagnostics"); diagnostics.mkdirs()
        outputs.firstResult?.let { result ->
            TerrainHierarchyPhase3ARendering.renderDiagnostic(result.parentElevationM,result.widthCells,result.heightCells,File(diagnostics,"parent-interpolated-elevation.png"))
            TerrainHierarchyPhase3ARendering.renderDiagnostic(DoubleArray(result.elevationM.size){result.unconditionedElevationM[it]-result.parentElevationM[it]},result.widthCells,result.heightCells,File(diagnostics,"added-detail.png"))
            TerrainHierarchyPhase3ARendering.renderDiagnostic(result.elevationM,result.widthCells,result.heightCells,File(diagnostics,"regional-terrain.png"))
            TerrainHierarchyPhase3ARendering.renderDiagnostic(DoubleArray(result.elevationM.size){result.elevationM[it]-result.unconditionedElevationM[it]},result.widthCells,result.heightCells,File(diagnostics,"conditioning-difference.png"))
            TerrainHierarchyPhase3ARendering.renderRivers(result,File(diagnostics,"regional-river-ports-and-routed-corridors.png"))
        }
        if(outputs.firstWorld!=null && outputs.firstBounds!=null) TerrainHierarchyPhase3ARendering.renderGlobal(outputs.firstWorld!!,outputs.firstBounds!!,File(diagnostics,"global-parent-rivers-and-region.png"))
        if(outputs.firstWorld!=null && outputs.firstBounds!=null && outputs.firstResult!=null && outputs.firstBounds!!.minX+2*outputs.firstBounds!!.width<=350_000) {
            val neighborBounds=RegionBounds(outputs.firstBounds!!.minX+outputs.firstBounds!!.width,outputs.firstBounds!!.minY,outputs.firstBounds!!.width,outputs.firstBounds!!.height)
            val neighbor=HierarchyPhase3A.refine(outputs.firstWorld!!,neighborBounds,outputs.firstResult!!.cellSizeM)
            TerrainHierarchyPhase3ARendering.renderStitched(outputs.firstResult!!,neighbor,File(diagnostics,"stitched-adjacent-regions.png"))
        }
    }
}
