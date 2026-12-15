package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.io.File
import java.lang.management.ManagementFactory
import java.security.MessageDigest
import java.awt.Color
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.util.Locale
import kotlin.math.*

/** Runs the common-coordinate terrain/object comparison using the unchanged production generator. */
object TerrainPhase2FResearch {
    private const val EXTENT = 350_000.0
    private const val COMMON = 350
    private val sizes = listOf(175, 350, 700)
    private data class Layer(val world: GeneratedWorld, val biomes: Array<Array<Biome>>)
    private data class LabeledObjects(val ids: List<Int>, val cells: List<Set<Int>>) 
    private data class RouteGrid(val elevation:DoubleArray,val land:BooleanArray,val river:BooleanArray,val biome:IntArray)

    @JvmStatic fun main(args: Array<String>) {
        val opts = args.mapNotNull { it.removePrefix("--").takeIf { s -> s.contains('=') } }.associate { it.substringBefore('=') to it.substringAfter('=') }
        opts["report-from"]?.let { reportFrom(File(it).canonicalFile); qualifyDecision(File(it).canonicalFile); return }
        opts["diagnostics-from"]?.let { representativeDiagnostics(File(it).canonicalFile); return }
        val out = File(opts["out"] ?: "research/build/artifacts/qualification-phase-2f").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        val sourceSeeds = File(opts["seed-file"] ?: "research/build/artifacts/resolution-phase-2d/seeds.csv")
        val seeds = opts["seeds"]?.split(',')?.map(String::toLong) ?: sourceSeeds.readLines().drop(1).filter(String::isNotBlank).map { it.substringAfter(',').toLong() }
        val selected = opts["count"]?.toInt()?.let { seeds.take(it) } ?: seeds
        require(selected.isNotEmpty() && selected.distinct().size == selected.size)
        val terrain = mutableListOf<String>(); val lakes = mutableListOf<String>(); val catchments = mutableListOf<String>(); val rivers = mutableListOf<String>()
        val traversal = mutableListOf<String>(); val crossingCandidates=mutableListOf<String>(); val settlement=mutableListOf<String>()
        val timings = mutableListOf<String>()
        val detailModes = listOf(TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, TerrainDetailMode.SCALE_AWARE_DETAIL)
        val pairs = listOf(175 to 350, 350 to 700)
        // A fixed-spectrum R1 untimed JVM warm-up, excluded from reported observations.
        generateLayer(selected.first(), 175, TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)
        var completedModes=0
        for (seed in selected) for (detail in detailModes) {
            val worlds = linkedMapOf<Int, Layer>()
            for (n in sizes) {
                val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
                val allocatedBefore = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.let { if (!it.isThreadAllocatedMemoryEnabled) it.isThreadAllocatedMemoryEnabled = true; it.getThreadAllocatedBytes(Thread.currentThread().id) } ?: -1L
                val usedBefore = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
                val t = System.nanoTime(); worlds[n] = generateLayer(seed, n, detail); val elapsed = System.nanoTime() - t
                val allocatedAfter = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(Thread.currentThread().id) ?: -1L
                timings += "$seed,${detail.name},$n,$elapsed,${allocatedAfter-allocatedBefore},${(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory())-usedBefore}"
            }
            var sharedAnchors:Pair<Phase2FSpatial.Point,Phase2FSpatial.Point>?=null
            for ((a, b) in pairs) {
                val x = worlds.getValue(a).world; val y = worlds.getValue(b).world
                val gridA = Phase2FSpatial.Grid(a, a, EXTENT, EXTENT); val gridB = Phase2FSpatial.Grid(b, b, EXTENT, EXTENT)
                val targetGrid = Phase2FSpatial.Grid(COMMON, COMMON, EXTENT, EXTENT)
                val landA = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridA, Array(a) { yy -> Array(a) { xx -> x.fields.landMask[yy][xx] } }), targetGrid)
                val landB = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridB, Array(b) { yy -> Array(b) { xx -> y.fields.landMask[yy][xx] } }), targetGrid)
                val biomeMapA = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridA, x.biomes), targetGrid)
                val biomeMapB = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridB, y.biomes), targetGrid)
                val heightA = Array(a) { yy -> DoubleArray(a) { xx -> x.fields.height[yy][xx].toDouble() * 3500.0 } }
                val heightB = Array(b) { yy -> DoubleArray(b) { xx -> y.fields.height[yy][xx].toDouble() * 3500.0 } }
                val masksA = Array(COMMON) { BooleanArray(COMMON) }; val masksB = Array(COMMON) { BooleanArray(COMMON) }
                val elevationsA = DoubleArray(COMMON * COMMON); val elevationsB = DoubleArray(COMMON * COMMON)
                var biomesAgree = 0L; var landAgree = 0L; val biomeA = IntArray(11); val biomeB = IntArray(11)
                for (cy in 0 until COMMON) for (cx in 0 until COMMON) {
                    val p = Phase2FSpatial.Point((cx + 0.5) * EXTENT / COMMON, (cy + 0.5) * EXTENT / COMMON)
                    val i = cy * COMMON + cx
                    masksA[cy][cx] = landA[cy][cx]; masksB[cy][cx] = landB[cy][cx]
                    elevationsA[i] = Phase2FSpatial.bilinear(heightA, gridA, p); elevationsB[i] = Phase2FSpatial.bilinear(heightB, gridB, p)
                    val ba = biomeMapA[cy][cx].ordinal; val bb = biomeMapB[cy][cx].ordinal
                    biomeA[ba]++; biomeB[bb]++; if (ba == bb) biomesAgree++; if (masksA[cy][cx] == masksB[cy][cx]) landAgree++
                }
                val overlap = Phase2FSpatial.maskOverlap(masksA, masksB); val err = Phase2FSpatial.errorStats(elevationsA, elevationsB)
                val ca = Phase2FSpatial.components(masksA); val cb = Phase2FSpatial.components(masksB)
                val elevQ = quantiles(elevationsA, elevationsB); val slopeQ = slopeQuantiles(elevationsA, elevationsB)
                val coastA = boundary(masksA); val coastB = boundary(masksB)
                val coastDistanceA = distanceTransform(coastA); val coastDistanceB = distanceTransform(coastB)
                val coastStats = symmetricDistances(coastA, coastB, coastDistanceA, coastDistanceB)
                val lA = labelObjects(x.hydrology.lakeIds, a); val lB = labelObjects(y.hydrology.lakeIds, b)
                val lOv = Phase2FSpatial.objectOverlaps(lA.cells, lB.cells)
                val cA = labelObjects(x.hydrology.watershedIds, a); val cB = labelObjects(y.hydrology.watershedIds, b)
                val cOv = Phase2FSpatial.objectOverlaps(cA.cells, cB.cells)
                val rA = rasterize(boolToSet(x.hydrology.riverMask, a)); val rB = rasterize(boolToSet(y.hydrology.riverMask, b))
                val riverTol = toleranceStats(rA, rB)
                terrain += "$seed,${detail.name},R$a,R$b,${overlap.iou},${landAgree.toDouble() / (COMMON * COMMON)},${err.mae},${err.rmse},${biomesAgree.toDouble() / (COMMON * COMMON)},${ca.count},${cb.count},${ca.sizes.firstOrNull() ?: 0},${cb.sizes.firstOrNull() ?: 0},${ca.sizes.count{it<=12}},${cb.sizes.count{it<=12}},${ca.sizes.filter{it<=12}.sum()},${cb.sizes.filter{it<=12}.sum()},${elevQ.joinToString(",")},${slopeQ.joinToString(",")},${coastStats.joinToString(",")},${Biome.values().indices.joinToString(",") { ((biomeB[it]-biomeA[it])*1_000_000.0).toString() }}"
                val degreeA = lOv.groupingBy { it.first }.eachCount(); val degreeB = lOv.groupingBy { it.second }.eachCount()
                for ((u, v, iou) in lOv) {
                    val lakeA = x.hydrology.lakes.firstOrNull { it.id == lA.ids[u] }; val lakeB = y.hydrology.lakes.firstOrNull { it.id == lB.ids[v] }
                    val centerA = centroid(lA.cells[u]); val centerB = centroid(lB.cells[v]); val spillA = lakeA?.outletCell?.let { cellPoint(it, a) }; val spillB = lakeB?.outletCell?.let { cellPoint(it, b) }
                    val kind = when { degreeA.getValue(u) > 1 && degreeB.getValue(v) > 1 -> "complex"; degreeA.getValue(u) > 1 -> "split"; degreeB.getValue(v) > 1 -> "merge"; else -> "one_to_one" }
                    lakes += "$seed,${detail.name},R$a,R$b,$kind,${lA.ids[u]},${lB.ids[v]},$iou,${hypot(centerA.x-centerB.x,centerA.y-centerB.y)},${lakeA?.surfaceElevationMeters?.let { lakeB?.surfaceElevationMeters?.minus(it) } ?: ""},${(lB.cells[v].size-lA.cells[u].size)*1_000_000.0},${lakeA?.let { lakeB?.volumeM3?.minus(it.volumeM3) } ?: ""},${if(spillA!=null&&spillB!=null) hypot(spillA.x-spillB.x,spillA.y-spillB.y) else ""},${if(lakeA!=null&&lakeB!=null) lakeA.endorheic==lakeB.endorheic else ""},${lakeA?.volumeM3 ?: ""},${lakeB?.volumeM3 ?: ""},${lakeAreaClass(lA.cells[u].size)},${lakeAreaClass(lB.cells[v].size)}"
                }
                lA.ids.indices.filter { it !in degreeA }.forEach { i -> lakes += listOf(seed,detail.name,"R$a","R$b","disappeared",lA.ids[i],"","","","","","","","",x.hydrology.lakes.firstOrNull { it.id==lA.ids[i] }?.volumeM3 ?: "","",lakeAreaClass(lA.cells[i].size),"").joinToString(",") }
                lB.ids.indices.filter { it !in degreeB }.forEach { i -> lakes += listOf(seed,detail.name,"R$a","R$b","new","",lB.ids[i],"","","","","","","","","", "",lakeAreaClass(lB.cells[i].size)).joinToString(",") }
                val lakeCoverageA=lA.cells.flattenToSet(); val lakeCoverageB=lB.cells.flattenToSet(); val lakeCoverageIou=coverageIou(lakeCoverageA,lakeCoverageB)
                val bestLakeA=lOv.groupBy{it.first}.mapValues{(_,links)->links.maxOf{it.third}}
                val bestLakeB=lOv.groupBy{it.second}.mapValues{(_,links)->links.maxOf{it.third}}
                val lakeObjectIou=(lA.ids.indices.sumOf{bestLakeA[it]?:0.0}+lB.ids.indices.sumOf{bestLakeB[it]?:0.0})/(lA.ids.size+lB.ids.size).coerceAtLeast(1)
                lakes += listOf(seed,detail.name,"R$a","R$b","area_weighted_summary","","",lakeCoverageIou,"","",(lakeCoverageB.size-lakeCoverageA.size)*1_000_000.0,"","","",x.hydrology.lakes.sumOf { it.volumeM3 },y.hydrology.lakes.sumOf { it.volumeM3 },"","").joinToString(",")
                lakes += listOf(seed,detail.name,"R$a","R$b","object_weighted_summary","","",lakeObjectIou,"","","","","","","","","","").joinToString(",")
                val cDegreeA=cOv.groupingBy{it.first}.eachCount();val cDegreeB=cOv.groupingBy{it.second}.eachCount()
                for ((u, v, iou) in cOv){val event=when{cDegreeA.getValue(u)>1&&cDegreeB.getValue(v)>1->"complex";cDegreeA.getValue(u)>1->"split";cDegreeB.getValue(v)>1->"merge";else->"one_to_one"};catchments+="$seed,${detail.name},R$a,R$b,$event,${cA.ids[u]},${cB.ids[v]},$iou,${cA.cells[u].size*1_000_000.0},${cB.cells[v].size*1_000_000.0},${catchmentAreaClass(cA.cells[u].size)},${catchmentAreaClass(cB.cells[v].size)}"}
                cA.ids.indices.filter{it !in cDegreeA}.forEach{i->catchments+="$seed,${detail.name},R$a,R$b,disappeared,${cA.ids[i]},,,,,${catchmentAreaClass(cA.cells[i].size)},"}
                cB.ids.indices.filter{it !in cDegreeB}.forEach{i->catchments+="$seed,${detail.name},R$a,R$b,new,,${cB.ids[i]},,,,,${catchmentAreaClass(cB.cells[i].size)}"}
                val catchCoverageIou=coverageIou(cA.cells.flattenToSet(),cB.cells.flattenToSet())
                catchments += "$seed,${detail.name},R$a,R$b,area_weighted_summary,,,${catchCoverageIou},${cA.cells.sumOf { it.size }*1_000_000.0},${cB.cells.sumOf { it.size }*1_000_000.0},,"
                rivers += "$seed,${detail.name},R$a,R$b,${count(rA)},${count(rB)},${riverTol.joinToString(",")},${x.hydrology.riverPaths.size},${y.hydrology.riverPaths.size}"
                val routeA=routeGrid(masksA,elevationsA,rA,biomeMapA,lA.cells)
                val routeB=routeGrid(masksB,elevationsB,rB,biomeMapB,lB.cells)
                val anchorPair=sharedAnchors?:chooseAnchors(routeA.land).also{sharedAnchors=it}
                val profiles=listOf(
                    Phase2FSpatial.MovementProfile("foot",2.0,5_000.0,35.0,mapOf(Biome.FOREST.ordinal to .15,Biome.MOUNTAIN.ordinal to .8,Biome.DESERT.ordinal to .2)),
                    Phase2FSpatial.MovementProfile("pack",5.0,12_000.0,25.0,mapOf(Biome.FOREST.ordinal to .3,Biome.MOUNTAIN.ordinal to 1.2,Biome.MARSH.ordinal to .6)),
                    Phase2FSpatial.MovementProfile("strenuous",.8,2_000.0,45.0,mapOf(Biome.MOUNTAIN.ordinal to .4))
                )
                val start=coarseId(anchorPair.first);val goal=coarseId(anchorPair.second)
                for(profile in profiles){
                    val pathA=Phase2FSpatial.traverse(MovementGrid(70,70,5_000.0,routeA.elevation,routeA.land,routeA.river,routeA.biome),MovementEndpoints(start,goal),profile)
                    val pathB=Phase2FSpatial.traverse(MovementGrid(70,70,5_000.0,routeB.elevation,routeB.land,routeB.river,routeB.biome),MovementEndpoints(start,goal),profile)
                    val deviation=if(pathA.reachable&&pathB.reachable)routeDeviation(pathA.path,pathB.path)else listOf(Double.NaN,Double.NaN)
                    traversal+="$seed,${detail.name},R$a,R$b,${profile.name},${anchorPair.first.x},${anchorPair.first.y},${anchorPair.second.x},${anchorPair.second.y},${pathA.reachable},${pathB.reachable},${pathA.physicalLengthMeters},${pathB.physicalLengthMeters},${pathA.movementCostMeters},${pathB.movementCostMeters},${deviation[0]},${deviation[1]},${pathA.riverCrossings},${pathB.riverCrossings}"
                    if(pathA.reachable)for(id in pathA.path)if(routeA.river[id]){val p=Phase2FSpatial.Point(((id%70)+.5)*5_000.0,((id/70)+.5)*5_000.0);crossingCandidates+="$seed,${detail.name},R$a,${profile.name},${p.x},${p.y}"}
                    if(pathB.reachable)for(id in pathB.path)if(routeB.river[id]){val p=Phase2FSpatial.Point(((id%70)+.5)*5_000.0,((id/70)+.5)*5_000.0);crossingCandidates+="$seed,${detail.name},R$b,${profile.name},${p.x},${p.y}"}
                    if((seed==24301L || (24301L !in selected && seed==selected.first()))&&profile.name=="foot")writeRouteMap(out,seed,detail,a,b,pathA.path,pathB.path,routeA.river,routeB.river)
                }
                val freshA=mergeMasks(rA,rasterize(lA.cells.flattenToSet()));val freshB=mergeMasks(rB,rasterize(lB.cells.flattenToSet()))
                val freshDistA=distanceTransform(freshA);val freshDistB=distanceTransform(freshB)
                val slopeA=slopeField(elevationsA);val slopeB=slopeField(elevationsB)
                for(maxSlope in listOf(5.0,10.0))for(maxRelief in listOf(100.0,250.0))for(maxWater in listOf(3_000.0,5_000.0)){
                    val setA=settlementMask(masksA,slopeA,elevationsA,freshDistA,maxSlope,maxRelief,maxWater)
                    val setB=settlementMask(masksB,slopeB,elevationsB,freshDistB,maxSlope,maxRelief,maxWater)
                    val ov=Phase2FSpatial.maskOverlap(setA,setB);settlement+="$seed,${detail.name},R$a,R$b,$maxSlope,$maxRelief,$maxWater,${count(setA)},${count(setB)},${ov.iou},${count(setA)*1_000_000.0},${count(setB)*1_000_000.0}"
                }
                if(seed==24301L || (24301L !in selected && seed==selected.first())) writeDiagnostics(out,seed,detail,a,b,masksA,masksB,elevationsA,elevationsB,biomeMapA,biomeMapB,lA.cells,lB.cells,cA.cells,cB.cells,rA,rB,slopeA,slopeB,freshDistA,freshDistB)
            }
            completedModes++
            File(out,"progress.txt").writeText("completedSeedDetailRuns=$completedModes/${selected.size*detailModes.size}\nlastSeed=$seed\nlastMode=${detail.name}\n")
        }
        val biomeCols=Biome.values().joinToString(",") { "biome_area_delta_${it.name}_m2" }
        write(out, "terrain-spatial-stability.csv", "seed,detail_mode,resolution_a,resolution_b,land_iou,land_cell_agreement,elevation_mae_m,elevation_rmse_m,biome_agreement,components_a,components_b,largest_land_component_a_cells,largest_land_component_b_cells,island_components_le_12km2_a,island_components_le_12km2_b,island_area_le_12km2_a_cells,island_area_le_12km2_b_cells,elevation_a_p5_m,elevation_a_p50_m,elevation_a_p95_m,elevation_b_p5_m,elevation_b_p50_m,elevation_b_p95_m,slope_a_p50,slope_a_p95,slope_b_p50,slope_b_p95,coastline_median_displacement_m,coastline_p95_displacement_m,$biomeCols", terrain)
        write(out, "lake-correspondence.csv", "seed,detail_mode,resolution_a,resolution_b,event,lake_a,lake_b,overlap_iou,centroid_displacement_m,surface_elevation_delta_m,physical_area_delta_m2,volume_delta_m3,spillway_displacement_m,endorheic_stable,volume_a_m3,volume_b_m3,lake_area_class_a,lake_area_class_b", lakes)
        write(out, "catchment-correspondence.csv", "seed,detail_mode,resolution_a,resolution_b,event,catchment_a,catchment_b,overlap_iou,physical_area_a_m2,physical_area_b_m2,area_class_a,area_class_b", catchments)
        write(out, "river-spatial-stability.csv", "seed,detail_mode,resolution_a,resolution_b,river_cells_a,river_cells_b,overlap_within_1km,overlap_within_2km,overlap_within_4km,symmetric_median_displacement_m,symmetric_p95_displacement_m,paths_a,paths_b", rivers)
        val perfSummaries = timings.map { it.split(',') }.groupBy { it[1] to it[2] }.map { (key, rows) ->
            fun q(col: Int, p: Double): Long { val values=rows.map { it[col].toLong() }.sorted(); return values[((values.size-1)*p).roundToInt()] }
            "${key.first},${key.second},${rows.size},${q(3,.5)},${q(3,.95)},${q(4,.5)},${q(4,.95)},${q(5,.5)},${q(5,.95)}"
        }
        write(out, "performance-summary.csv", "detail_mode,resolution,seed_count,median_pipeline_nanos,p95_seed_pipeline_nanos,median_thread_allocated_bytes,p95_thread_allocated_bytes,median_heap_delta_bytes,p95_heap_delta_bytes", perfSummaries)
        write(out, "performance-raw.csv", "seed,detail_mode,resolution,pipeline_nanos,thread_allocated_bytes,used_heap_delta_bytes", timings)
        write(out, "traversal-comparison.csv", "seed,detail_mode,resolution_a,resolution_b,profile,start_x_m,start_y_m,goal_x_m,goal_y_m,reachable_a,reachable_b,path_length_a_m,path_length_b_m,path_cost_a_m,path_cost_b_m,route_deviation_median_m,route_deviation_p95_m,river_crossings_a,river_crossings_b", traversal)
        write(out, "crossing-candidates.csv", "seed,detail_mode,resolution,profile,x_m,y_m", crossingCandidates)
        write(out, "settlement-suitability.csv", "seed,detail_mode,resolution_a,resolution_b,max_slope_deg,max_local_relief_m,max_freshwater_distance_m,candidates_a,candidates_b,candidate_iou,candidate_area_a_m2,candidate_area_b_m2", settlement)
        write(out, "paired-comparisons.csv", "status,reason", listOf("PENDING,bootstrap requires full paired rows"))
        reportFrom(out)
        File(out, "diagnostics").mkdirs()
        File(out, "manifest.json").writeText("""{
  "schemaVersion": 1,
  "experiment": "terrain-research-phase-2f-spatial-qualification",
  "status": "PARTIAL_QUALIFICATION",
  "seedFile": "${sourceSeeds.path}",
  "seeds": [${selected.joinToString(",")}],
  "plannedSeedCount": ${seeds.size},
  "completedSeedCount": ${selected.size},
  "completedConfigurations": ${selected.size*6},
  "representativeMapCases": "control seed 24301 only; run --diagnostics-from after the full paired export for typical/unfavorable/favorable cases",
  "resolutions": [175,350,700],
  "worldExtentMeters": [$EXTENT,$EXTENT],
  "commonComparisonGrid": [$COMMON,$COMMON],
  "coordinateConvention": "legacy raster samples at index/(size-1)*extent; comparisons use physical common-grid cell centers",
  "modes": ["FIXED_TERRAIN_SPECTRUM","SCALE_AWARE_DETAIL"],
  "generator": "production Value Noise, D8, Priority-Flood, lakes, rivers, biomes; no parameter changes",
  "jvm": "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}",
  "maxHeapBytes": ${Runtime.getRuntime().maxMemory()},
  "experimentConfigHash": "${sha256("$EXTENT|$COMMON|$sizes|$detailModes|$selected|bootstrap=2000:24301|thresholds=0.98,25,50,0.90,2000,5000,0.80,0.75,2.0")}",
  "decision": "CONDITIONAL",
  "productionResolution": 175,
  "bootstrap": {"resamples": 2000, "seed": 24301, "metrics": ["land_iou", "elevation_mae_m", "elevation_rmse_m", "biome_agreement"]},
  "predeclaredThresholds": {"land_iou_min": 0.98, "elevation_mae_m_max": 25, "elevation_rmse_m_max": 50, "biome_agreement_min": 0.90, "coast_median_displacement_m_max": 2000, "coast_p95_displacement_m_max": 5000, "river_overlap_4km_min": 0.80, "settlement_candidate_iou_min": 0.75, "generation_time_ratio_max": 2.0},
  "limitations": ["Common-grid cell width is 1 km; coast and river distances use an 8-neighbour chamfer approximation. Traversal uses a 5 km research grid and one paired physical origin-destination per seed.", "Catchment terminal outlet identity, drainage destination consistency, basin-boundary displacement, discharge-weighted river stability, and short-segment-filter sensitivity are not yet measured.", "Diagnostic maps cover control seed 24301 (or the first requested seed in a pilot), not selected typical/favorable/unfavorable cases. Performance stage-level timings are not separated. Paired bootstrap applies only to land IoU, elevation MAE/RMSE, and biome agreement."],
  "sourceSha256": "${sourceHash()}"
}
""")
        File(out, "qualification-phase-2f-report.md").writeText("""# Terrain Research — Phase 2F

Status: **CONDITIONAL — ${selected.size} of ${seeds.size} paired seeds analyzed**.

Predeclared per-metric R2-vs-R1 gates (no composite score): land-mask IoU ≥ 0.98; elevation MAE ≤ 25 m and RMSE ≤ 50 m; biome agreement ≥ 0.90; median coastline displacement ≤ 2 km and P95 ≤ 5 km; river overlap within 4 km ≥ 0.80; settlement-candidate IoU ≥ 0.75; and generation-time ratio R2/R1 ≤ 2.0. These thresholds are recorded before the full paired run. Bootstrap gates use the per-seed CI as well as the listed distribution; no aggregate quality score is calculated.

This run computes common-coordinate land-mask IoU, elevation error and percentiles, slope percentiles, biome agreement/area deltas, land components, coastline displacement, area-projected many-to-many lake/catchment overlaps, river overlap tolerances and displacement, terrain traversal, route crossing candidates, threshold-sensitive settlement candidates, plus generation timing observations for ${selected.size} paired seeds and both terrain-detail modes. One untimed fixed-spectrum R1 JVM warm-up was excluded. Performance P95 is across paired-seed observations, not repeated per-seed latency. Terrain paired comparisons use 2,000 bootstrap resamples with seed 24301. Production defaults are unchanged (R1 = 175²).

Traversal profiles on the 5 km research grid are: foot (slope weight 2, 35° max, 5 km river-entry penalty), pack (weight 5, 25° max, 12 km penalty), and strenuous (weight 0.8, 45° max, 2 km penalty). Route cost is physical edge length multiplied by slope/biome factors plus river-entry penalty; ocean/lakes and over-threshold edges are blocked. Settlement candidates report a threshold grid of 5°/10° slope, 100/250 m 5×5-cell local relief, and 3/5 km freshwater distance; a 13-of-25 contiguous-land neighborhood rule is applied. These are descriptive research profiles, not gameplay rules.

Decision: **CONDITIONAL**. Remaining gaps are map cases beyond control seed 24301, catchment outlet identity/boundary shifts, discharge-weighted river results, sensitivity to the existing short-segment export filter, and stage-level performance latency. River/coast distance is approximate at 1 km sampling; traversal is 5 km and tests one paired origin-destination per seed. Production remains R1.
""")
        File(out,"progress.txt").delete()
        qualifyDecision(out)
        println("Wrote Phase 2F spatial export for ${selected.size} seeds to $out")
    }

    private fun sampleIndex(meters: Double, n: Int) = (meters / EXTENT * (n - 1)).roundToInt().coerceIn(0, n - 1)
    private fun generateLayer(seed: Long, n: Int, detail: TerrainDetailMode): Layer {
        val cell = EXTENT / n
        val fields = NoiseFields.generate(n, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, detailMode = detail)
        val hydro = HydrologyResolver.resolve(fields, HydrologyConfig(cellSizeMeters = cell.toFloat(), elevationRangeMeters = 3500f,
            minimumLakeAreaCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2000.0, cell)))
        val biomes = BiomeResolver.resolve(fields, hydro)
        return Layer(GeneratedWorld(WorldSeed(seed), fields, hydro, biomes), biomes)
    }
    private fun chooseAnchors(mask:BooleanArray):Pair<Phase2FSpatial.Point,Phase2FSpatial.Point>{
        val ids=largestLandComponent(mask);if(ids.size<2)return Phase2FSpatial.Point(75_000.0,175_000.0) to Phase2FSpatial.Point(275_000.0,175_000.0)
        val start=ids.minBy{hypot((it%70+.5)*5_000.0-75_000.0,(it/70+.5)*5_000.0-175_000.0)}
        val goal=ids.maxBy{hypot((it%70+.5)*5_000.0-(start%70+.5)*5_000.0,(it/70+.5)*5_000.0-(start/70+.5)*5_000.0)}
        return Phase2FSpatial.Point((start%70+.5)*5_000.0,(start/70+.5)*5_000.0) to Phase2FSpatial.Point((goal%70+.5)*5_000.0,(goal/70+.5)*5_000.0)
    }
    private fun largestLandComponent(mask:BooleanArray):List<Int>{val seen=BooleanArray(4900);var best=emptyList<Int>();val dx=intArrayOf(-1,1,0,0);val dy=intArrayOf(0,0,-1,1);for(i in mask.indices)if(mask[i]&&!seen[i]){val group=mutableListOf<Int>();val q=ArrayDeque<Int>();q+=i;seen[i]=true;while(q.isNotEmpty()){val u=q.removeFirst();group+=u;val x=u%70;val y=u/70;for(k in 0..3){val nx=x+dx[k];val ny=y+dy[k];if(nx in 0..69&&ny in 0..69){val v=ny*70+nx;if(mask[v]&&!seen[v]){seen[v]=true;q+=v}}}};if(group.size>best.size)best=group};return best}
    private fun coarseId(p:Phase2FSpatial.Point):Int { val x=(p.x/5_000).toInt().coerceIn(0,69);val y=(p.y/5_000).toInt().coerceIn(0,69);return y*70+x }
    private fun routeGrid(land:Array<BooleanArray>,elev:DoubleArray,river:Array<BooleanArray>,biome:List<List<Biome>>,lakeCells:List<Set<Int>>):RouteGrid {
        val lakes=rasterize(lakeCells.flattenToSet());val z=DoubleArray(70*70);val l=BooleanArray(70*70);val r=BooleanArray(70*70);val b=IntArray(70*70)
        for(cy in 0 until 70)for(cx in 0 until 70){val id=cy*70+cx;val biomeCounts=IntArray(Biome.values().size);var landCount=0;var riverAny=false;var sum=0.0
            for(dy in 0 until 5)for(dx in 0 until 5){val y=cy*5+dy;val x=cx*5+dx;val i=y*COMMON+x;if(land[y][x])landCount++;if(river[y][x])riverAny=true;sum+=elev[i];biomeCounts[biome[y][x].ordinal]++}
            z[id]=sum/25;l[id]=landCount>=13&&!((cy*5 until cy*5+5).any { yy -> (cx*5 until cx*5+5).any { xx -> lakes[yy][xx] } });r[id]=riverAny;b[id]=biomeCounts.indices.maxBy { biomeCounts[it] }
        }
        return RouteGrid(z,l,r,b)
    }
    private fun routeDeviation(a:List<Int>,b:List<Int>):List<Double> {
        fun points(path:List<Int>) = path.map { Phase2FSpatial.Point(((it%70)+.5)*5_000.0,((it/70)+.5)*5_000.0) }
        val pa=points(a);val pb=points(b)
        val d=(pa.map{Phase2FSpatial.nearestPolylineDistance(it,pb)}+pb.map{Phase2FSpatial.nearestPolylineDistance(it,pa)}).sorted()
        return listOf(d[d.size/2],d[((d.size-1)*.95).roundToInt()])
    }
    private fun mergeMasks(a:Array<BooleanArray>,b:Array<BooleanArray>)=Array(COMMON){y->BooleanArray(COMMON){x->a[y][x]||b[y][x]}}
    private fun slopeField(elev:DoubleArray):DoubleArray{val s=DoubleArray(COMMON*COMMON){Double.POSITIVE_INFINITY};for(y in 1 until COMMON-1)for(x in 1 until COMMON-1){val gx=(elev[y*COMMON+x+1]-elev[y*COMMON+x-1])/2000.0;val gy=(elev[(y+1)*COMMON+x]-elev[(y-1)*COMMON+x])/2000.0;s[y*COMMON+x]=atan(hypot(gx,gy))*180/PI};return s}
    private fun settlementMask(land:Array<BooleanArray>,slope:DoubleArray,elev:DoubleArray,fresh: Array<DoubleArray>,maxSlope:Double,maxRelief:Double,maxWater:Double):Array<BooleanArray>{
        val out=Array(COMMON){BooleanArray(COMMON)}
        for(y in 2 until COMMON-2)for(x in 2 until COMMON-2){val id=y*COMMON+x;if(!land[y][x]||slope[id]>maxSlope||fresh[y][x]>maxWater)continue
            var lo=Double.POSITIVE_INFINITY;var hi=Double.NEGATIVE_INFINITY;var landNeighbors=0
            for(dy in -2..2)for(dx in -2..2){val j=(y+dy)*COMMON+x+dx;lo=min(lo,elev[j]);hi=max(hi,elev[j]);if(land[y+dy][x+dx])landNeighbors++}
            out[y][x]=hi-lo<=maxRelief&&landNeighbors>=13
        }
        return out
    }
    private fun writeDiagnostics(out:File,seed:Long,detail:TerrainDetailMode,a:Int,b:Int,landA:Array<BooleanArray>,landB:Array<BooleanArray>,elevA:DoubleArray,elevB:DoubleArray,biomeA:List<List<Biome>>,biomeB:List<List<Biome>>,lakeA:List<Set<Int>>,lakeB:List<Set<Int>>,catchA:List<Set<Int>>,catchB:List<Set<Int>>,riverA:Array<BooleanArray>,riverB:Array<BooleanArray>,slopeA:DoubleArray,slopeB:DoubleArray,freshA:Array<DoubleArray>,freshB:Array<DoubleArray>){
        val dir=File(out,"diagnostics/seed-$seed/${detail.name.lowercase()}/r$a-r$b").apply{mkdirs()}
        fun image(name:String,pixel:(Int,Int)->Int){val img=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB);for(y in 0 until COMMON)for(x in 0 until COMMON)img.setRGB(x,y,pixel(x,y));ImageIO.write(img,"png",File(dir,"$name.png"))}
        val palette=intArrayOf(0x17324D,0x3D6C82,0xA6C7B1,0xD6C49A,0x74A95C,0x2F704E,0xD3B44E,0x777D83,0xE8F0F2,0x648A7A,0xA09A69)
        val coastA=boundary(landA);val coastB=boundary(landB);val lakesA=rasterize(lakeA.flattenToSet());val lakesB=rasterize(lakeB.flattenToSet());val riversBoth=mergeMasks(riverA,riverB)
        image("elevation-a"){x,y->elevationColor(elevA[y*COMMON+x])};image("elevation-b"){x,y->elevationColor(elevB[y*COMMON+x])}
        image("elevation-difference"){x,y->differenceColor(elevB[y*COMMON+x]-elevA[y*COMMON+x],50.0)}
        image("land-mask-overlay"){x,y->when{landA[y][x]&&landB[y][x]->Color.WHITE.rgb;landA[y][x]->Color(220,70,60).rgb;landB[y][x]->Color(40,150,220).rgb;else->Color(20,35,55).rgb}}
        image("coastline-overlay"){x,y->when{coastA[y][x]&&coastB[y][x]->Color.WHITE.rgb;coastA[y][x]->Color.RED.rgb;coastB[y][x]->Color.CYAN.rgb;else->Color(22,38,50).rgb}}
        image("biome-agreement"){x,y->if(biomeA[y][x]==biomeB[y][x])palette[biomeA[y][x].ordinal] or (0xFF shl 24) else Color.MAGENTA.rgb}
        image("lakes-overlay"){x,y->when{lakesA[y][x]&&lakesB[y][x]->Color.WHITE.rgb;lakesA[y][x]->Color(30,120,240).rgb;lakesB[y][x]->Color(245,145,25).rgb;else->Color(18,30,44).rgb}}
        val catchLabelsA=labelRaster(catchA);val catchLabelsB=labelRaster(catchB)
        image("catchments-a"){x,y->labelColor(catchLabelsA[y*COMMON+x])};image("catchments-b"){x,y->labelColor(catchLabelsB[y*COMMON+x])}
        image("rivers-overlay"){x,y->when{riverA[y][x]&&riverB[y][x]->Color.WHITE.rgb;riverA[y][x]->Color(245,70,40).rgb;riverB[y][x]->Color(40,170,255).rgb;else->Color(18,30,44).rgb}}
        val rdA=distanceTransform(riverA);val rdB=distanceTransform(riverB)
        image("river-network-displacement"){x,y->differenceColor(rdB[y][x]-rdA[y][x],4_000.0)}
        image("walkability"){x,y->val i=y*COMMON+x;val aa=landA[y][x]&&slopeA[i]<=25;val bb=landB[y][x]&&slopeB[i]<=25;when{aa&&bb->Color(90,210,110).rgb;aa->Color(230,155,40).rgb;bb->Color(45,150,220).rgb;else->Color(25,35,44).rgb}}
        val settleA=settlementMask(landA,slopeA,elevA,freshA,5.0,100.0,3_000.0);val settleB=settlementMask(landB,slopeB,elevB,freshB,5.0,100.0,3_000.0)
        image("settlement-candidates"){x,y->when{settleA[y][x]&&settleB[y][x]->Color.WHITE.rgb;settleA[y][x]->Color(30,190,110).rgb;settleB[y][x]->Color(40,130,240).rgb;else->Color(20,32,44).rgb}}
        cropImage(File(dir,"local-elevation-difference.png"),135,135,80,80){x,y->differenceColor(elevB[(y+135)*COMMON+x+135]-elevA[(y+135)*COMMON+x+135],50.0)}
        cropImage(File(dir,"local-rivers-overlay.png"),135,135,80,80){x,y->val xx=x+135;val yy=y+135;when{riverA[yy][xx]&&riverB[yy][xx]->Color.WHITE.rgb;riverA[yy][xx]->Color.RED.rgb;riverB[yy][xx]->Color.CYAN.rgb;else->Color(18,30,44).rgb}}
    }
    private fun writeRouteMap(out:File,seed:Long,detail:TerrainDetailMode,a:Int,b:Int,pathA:List<Int>,pathB:List<Int>,riverA:BooleanArray,riverB:BooleanArray){
        val dir=File(out,"diagnostics/seed-$seed/${detail.name.lowercase()}/r$a-r$b").apply{mkdirs()};val img=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB);val crossings=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB)
        for(y in 0 until COMMON)for(x in 0 until COMMON)img.setRGB(x,y,Color(18,30,44).rgb)
        for(y in 0 until COMMON)for(x in 0 until COMMON)crossings.setRGB(x,y,Color(18,30,44).rgb)
        fun paint(path:List<Int>,color:Color,river:BooleanArray){for(id in path){val cx=id%70;val cy=id/70;for(y in cy*5 until cy*5+5)for(x in cx*5 until cx*5+5)img.setRGB(x,y,if(river[id])Color.WHITE.rgb else color.rgb)}}
        fun paintCrossings(path:List<Int>,color:Color,river:BooleanArray){for(id in path)if(river[id]){val cx=id%70;val cy=id/70;for(y in cy*5 until cy*5+5)for(x in cx*5 until cx*5+5)crossings.setRGB(x,y,color.rgb)}}
        paint(pathA,Color(240,75,55),riverA);paint(pathB,Color(45,155,245),riverB);ImageIO.write(img,"png",File(dir,"traversal-routes.png"))
        paintCrossings(pathA,Color(245,130,35),riverA);paintCrossings(pathB,Color(35,180,245),riverB);ImageIO.write(crossings,"png",File(dir,"potential-river-crossings.png"))
    }
    private fun representativeDiagnostics(out:File){
        val table=File(out,"terrain-spatial-stability.csv");require(table.isFile){"Missing $table"};val lines=table.readLines().filter(String::isNotBlank);val h=lines.first().split(',').withIndex().associate{it.value to it.index}
        val candidates=lines.drop(1).map{it.split(',')}.filter{it[h.getValue("detail_mode")] == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM.name&&it[h.getValue("resolution_a")] == "R175"&&it[h.getValue("resolution_b")] == "R350"}
        require(candidates.isNotEmpty()){"No fixed-spectrum R1/R2 comparisons found"};val sorted=candidates.sortedBy{it[h.getValue("land_iou")].toDouble()};val selected=listOf("unfavorable" to sorted.first(),"typical" to sorted[sorted.size/2],"favorable" to sorted.last()).distinctBy{it.second[h.getValue("seed")]}
        val manifest=mutableListOf("case,seed,land_iou");val mode=TerrainDetailMode.FIXED_TERRAIN_SPECTRUM
        for((case,row)in selected){val seed=row[h.getValue("seed")].toLong();manifest+="$case,$seed,${row[h.getValue("land_iou")]}";val l1=generateLayer(seed,175,mode);val l2=generateLayer(seed,350,mode)
            fun common(layer:Layer,n:Int):Triple<Array<BooleanArray>,Array<DoubleArray>,List<List<Biome>>>{val grid=Phase2FSpatial.Grid(n,n,EXTENT,EXTENT);val target=Phase2FSpatial.Grid(COMMON,COMMON,EXTENT,EXTENT);val w=layer.world;val land=Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(grid,Array(n){y->Array(n){x->w.fields.landMask[y][x]}}),target).map{r->BooleanArray(COMMON){r[it]}}.toTypedArray();val biomes=Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(grid,layer.biomes),target);val hgt=Array(n){y->DoubleArray(n){x->w.fields.height[y][x].toDouble()*3500}};val elev=Array(COMMON){y->DoubleArray(COMMON){x->Phase2FSpatial.bilinear(hgt,grid,Phase2FSpatial.Point((x+.5)*1000.0,(y+.5)*1000.0))}};return Triple(land,elev,biomes)}
            val (m1,e1,b1)=common(l1,175);val (m2,e2,b2)=common(l2,350);val ids1=labelObjects(l1.world.hydrology.lakeIds,175);val ids2=labelObjects(l2.world.hydrology.lakeIds,350);val c1=labelObjects(l1.world.hydrology.watershedIds,175);val c2=labelObjects(l2.world.hydrology.watershedIds,350)
            val r1=rasterize(boolToSet(l1.world.hydrology.riverMask,175));val r2=rasterize(boolToSet(l2.world.hydrology.riverMask,350));val s1=slopeField(e1.flatMap{it.toList()}.toDoubleArray());val s2=slopeField(e2.flatMap{it.toList()}.toDoubleArray());val f1=distanceTransform(mergeMasks(r1,rasterize(ids1.cells.flattenToSet())));val f2=distanceTransform(mergeMasks(r2,rasterize(ids2.cells.flattenToSet())))
            writeDiagnostics(out,seed,mode,175,350,m1,m2,e1.flatMap{it.toList()}.toDoubleArray(),e2.flatMap{it.toList()}.toDoubleArray(),b1,b2,ids1.cells,ids2.cells,c1.cells,c2.cells,r1,r2,s1,s2,f1,f2)
            val ra=routeGrid(m1,e1.flatMap{it.toList()}.toDoubleArray(),r1,b1,ids1.cells);val rb=routeGrid(m2,e2.flatMap{it.toList()}.toDoubleArray(),r2,b2,ids2.cells);val points=chooseAnchors(ra.land);val start=coarseId(points.first);val goal=coarseId(points.second);val p=Phase2FSpatial.MovementProfile("foot",2.0,5000.0,35.0,mapOf(Biome.FOREST.ordinal to .15,Biome.MOUNTAIN.ordinal to .8,Biome.DESERT.ordinal to .2));val pa=Phase2FSpatial.traverse(MovementGrid(70,70,5000.0,ra.elevation,ra.land,ra.river,ra.biome),MovementEndpoints(start,goal),p);val pb=Phase2FSpatial.traverse(MovementGrid(70,70,5000.0,rb.elevation,rb.land,rb.river,rb.biome),MovementEndpoints(start,goal),p);writeRouteMap(out,seed,mode,175,350,pa.path,pb.path,ra.river,rb.river)
        }
        write(File(out,"diagnostics"),"representative-map-cases.csv",manifest.first(),manifest.drop(1))
        File(out,"manifest.json").takeIf{it.isFile}?.let{f->f.writeText(f.readText().replace("control seed 24301 only; run --diagnostics-from after the full paired export for typical/unfavorable/favorable cases","control seed 24301 plus selected typical/unfavorable/favorable fixed-spectrum seeds"))}
        File(out,"qualification-phase-2f-report.md").takeIf{it.isFile}?.appendText("\n\nRepresentative typical, favorable and unfavorable maps were selected by the minimum, median and maximum R1/R2 fixed-spectrum land-mask IoU. See `diagnostics/representative-map-cases.csv`.\n")
        println("Generated representative typical/favorable/unfavorable maps under ${File(out,"diagnostics")}")
    }
    private fun labelRaster(objects:List<Set<Int>>):IntArray{val result=IntArray(COMMON*COMMON){-1};objects.forEachIndexed{label,cells->cells.forEach{result[it]=label}};return result}
    private fun labelColor(label:Int):Int=if(label<0)Color(18,30,44).rgb else Color((label*73+75)%230,(label*131+95)%230,(label*191+110)%230).rgb
    private fun elevationColor(m:Double):Int{val t=(m/3500).coerceIn(0.0,1.0);return Color((40+190*t).toInt(),(85+120*t).toInt(),(150-105*t).toInt()).rgb}
    private fun differenceColor(v:Double,scale:Double):Int{val t=(abs(v)/scale).coerceIn(0.0,1.0);return if(v>=0)Color(255,(255*(1-t)).toInt(),(255*(1-t)).toInt()).rgb else Color((255*(1-t)).toInt(),(255*(1-t)).toInt(),255).rgb}
    private fun cropImage(file:File,x0:Int,y0:Int,w:Int,h:Int,pixel:(Int,Int)->Int){val img=BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);for(y in 0 until h)for(x in 0 until w)img.setRGB(x,y,pixel(x,y));ImageIO.write(img,"png",file)}
    private fun boolToSet(mask: BooleanArray, n: Int): Set<Int> {
        val result = HashSet<Int>()
        for (i in mask.indices) if (mask[i]) { val x = i % n; val y = i / n; val cx = sampleIndex((x.toDouble() / (n - 1)) * EXTENT, COMMON); val cy = sampleIndex((y.toDouble() / (n - 1)) * EXTENT, COMMON); result += cy * COMMON + cx }
        return result
    }
    private fun rasterize(cells:Set<Int>)=Array(COMMON){y->BooleanArray(COMMON){x->y*COMMON+x in cells}}
    private fun count(mask:Array<BooleanArray>)=mask.sumOf { row -> row.count { it } }
    private fun labelObjects(labels: IntArray, n: Int): LabeledObjects {
        val target = Phase2FSpatial.Grid(COMMON, COMMON, EXTENT, EXTENT)
        val raster = Array(n) { y -> Array(n) { x -> labels[y*n+x] } }
        val projected = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(Phase2FSpatial.Grid(n,n,EXTENT,EXTENT),raster),target)
        val objects = HashMap<Int, MutableSet<Int>>()
        for (y in 0 until COMMON) for (x in 0 until COMMON) { val id=projected[y][x]; if(id>=0) objects.getOrPut(id){HashSet()} += y*COMMON+x }
        val ids=objects.keys.sorted()
        return LabeledObjects(ids,ids.map { objects.getValue(it).toSet() })
    }
    private fun centroid(cells:Set<Int>):Phase2FSpatial.Point = Phase2FSpatial.Point(cells.sumOf { (it%COMMON+0.5)*EXTENT/COMMON }/cells.size,cells.sumOf { (it/COMMON+0.5)*EXTENT/COMMON }/cells.size)
    private fun cellPoint(index:Int,n:Int):Phase2FSpatial.Point = Phase2FSpatial.Point((index % n).toDouble()/(n-1)*EXTENT,(index / n).toDouble()/(n-1)*EXTENT)
    private fun toleranceStats(a:Array<BooleanArray>,b:Array<BooleanArray>):List<Double> {
        val da=distanceTransform(a);val db=distanceTransform(b);val n=count(a);val m=count(b)
        if(n==0&&m==0)return listOf(1.0,1.0,1.0,0.0,0.0)
        fun coverage(mask:Array<BooleanArray>,dist:Array<DoubleArray>,radius:Double):Double { val total=count(mask); if(total==0)return 0.0; var hit=0
            for(y in 0 until COMMON)for(x in 0 until COMMON)if(mask[y][x]&&dist[y][x]<=radius)hit++
            return hit.toDouble()/total
        }
        val values=mutableListOf<Double>();for(y in 0 until COMMON)for(x in 0 until COMMON){if(a[y][x])values+=db[y][x];if(b[y][x])values+=da[y][x]}
        val valid=values.filter(Double::isFinite).sorted();fun q(p:Double)=valid.getOrNull(((valid.size-1)*p).roundToInt())?:Double.NaN
        return listOf(1_000.0,2_000.0,4_000.0).map { (coverage(a,db,it)+coverage(b,da,it))/2.0 }+listOf(q(.5),q(.95))
    }
    /** Two-pass 8-neighbour chamfer distance with physical 1km cell spacing. */
    private fun distanceTransform(feature:Array<BooleanArray>):Array<DoubleArray> {
        val d=Array(COMMON){y->DoubleArray(COMMON){x->if(feature[y][x])0.0 else Double.POSITIVE_INFINITY}};val diag=1000.0*sqrt(2.0)
        for(y in 0 until COMMON)for(x in 0 until COMMON){var v=d[y][x];if(x>0)v=min(v,d[y][x-1]+1000);if(y>0)v=min(v,d[y-1][x]+1000);if(x>0&&y>0)v=min(v,d[y-1][x-1]+diag);if(x+1<COMMON&&y>0)v=min(v,d[y-1][x+1]+diag);d[y][x]=v}
        for(y in COMMON-1 downTo 0)for(x in COMMON-1 downTo 0){var v=d[y][x];if(x+1<COMMON)v=min(v,d[y][x+1]+1000);if(y+1<COMMON)v=min(v,d[y+1][x]+1000);if(x+1<COMMON&&y+1<COMMON)v=min(v,d[y+1][x+1]+diag);if(x>0&&y+1<COMMON)v=min(v,d[y+1][x-1]+diag);d[y][x]=v}
        return d
    }
    private fun boundary(mask:Array<BooleanArray>):Array<BooleanArray> = Array(COMMON){y->BooleanArray(COMMON){x->mask[y][x]&&((x==0||!mask[y][x-1])||(x==COMMON-1||!mask[y][x+1])||(y==0||!mask[y-1][x])||(y==COMMON-1||!mask[y+1][x]))}}
    private fun symmetricDistances(a:Array<BooleanArray>,b:Array<BooleanArray>,da:Array<DoubleArray>,db:Array<DoubleArray>):List<Double>{val v=mutableListOf<Double>();for(y in 0 until COMMON)for(x in 0 until COMMON){if(a[y][x])v+=db[y][x];if(b[y][x])v+=da[y][x]};val z=v.filter(Double::isFinite).sorted();return listOf(z.getOrNull((z.size*.5).toInt())?:Double.NaN,z.getOrNull((z.size*.95).toInt())?:Double.NaN)}
    private fun quantiles(a:DoubleArray,b:DoubleArray):List<Double> {
        fun q(v:DoubleArray,p:Double):Double { val sorted=v.sortedArray(); return sorted[((sorted.size-1)*p).roundToInt()] }
        return listOf(q(a,.05),q(a,.5),q(a,.95),q(b,.05),q(b,.5),q(b,.95))
    }
    private fun slopeQuantiles(a:DoubleArray,b:DoubleArray):List<Double>{fun slopes(v:DoubleArray):DoubleArray {val result=DoubleArray(COMMON*COMMON){Double.NaN};for(y in 1 until COMMON-1)for(x in 1 until COMMON-1){val gx=(v[y*COMMON+x+1]-v[y*COMMON+x-1])/2000.0;val gy=(v[(y+1)*COMMON+x]-v[(y-1)*COMMON+x])/2000.0;result[y*COMMON+x]=atan(hypot(gx,gy))*180/PI};return result.filter(Double::isFinite).toDoubleArray()};return quantiles(slopes(a),slopes(b)).let{listOf(it[1],it[2],it[4],it[5])}}
    private fun List<Set<Int>>.flattenToSet():Set<Int> = buildSet { this@flattenToSet.forEach { addAll(it) } }
    private fun coverageIou(a:Set<Int>,b:Set<Int>):Double { val intersection=a.intersect(b).size; val union=a.size+b.size-intersection; return if(union==0)1.0 else intersection.toDouble()/union }
    private fun lakeAreaClass(commonCells:Int):String { val km2=commonCells.toDouble();return when{km2<12.0->"below_12km2";km2<=24.0->"near_minimum_12_to_24km2";km2>=1000.0->"large_ge_1000km2";else->"intermediate"} }
    private fun catchmentAreaClass(commonCells:Int):String { val km2=commonCells.toDouble();return when{km2<1_000.0->"local_lt_1000km2";km2<10_000.0->"regional_1000_to_10000km2";else->"continental_ge_10000km2"} }
    private fun write(dir: File, name: String, header: String, rows: List<String>) = File(dir, name).writeText(header + "\n" + rows.joinToString("\n") + if (rows.isEmpty()) "" else "\n")
    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun sourceHash():String {
        val paths=listOf("src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt","src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt","src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt","src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt","src/main/kotlin/com/dungeonMaster/generation/BiomeResolver.kt")
        return sha256(paths.joinToString("\n") { p -> "$p\n${File(p).takeIf{it.isFile}?.readText().orEmpty()}" })
    }

    /** Rebuilds paired seed-level bootstrap intervals from completed spatial rows, without generation. */
    private fun reportFrom(dir: File) {
        val file = File(dir, "terrain-spatial-stability.csv"); require(file.isFile) { "Missing $file" }
        val lines = file.readLines().filter(String::isNotBlank); require(lines.size > 1) { "No paired measurements in $file" }
        val header = lines.first().split(',').withIndex().associate { it.value to it.index }
        val records = lines.drop(1).map { it.split(',') }
        val metrics = listOf("land_iou", "elevation_mae_m", "elevation_rmse_m", "biome_agreement")
        val metricIndex = mapOf("land_iou" to 4, "elevation_mae_m" to 6, "elevation_rmse_m" to 7, "biome_agreement" to 8)
        val output = mutableListOf<String>(); val rng = java.util.Random(24301L)
        fun quantile(values: List<Double>, p: Double) = values.sorted().let { it[((it.size - 1) * p).roundToInt()] }
        for (mode in records.map { it[header.getValue("detail_mode")] }.distinct()) for (pair in listOf("R175-R350", "R350-R700")) for (metric in metrics) {
            val (ra, rb) = pair.split('-'); val differences = records.filter { it[header.getValue("detail_mode")] == mode && it[header.getValue("resolution_a")] == ra && it[header.getValue("resolution_b")] == rb }
                .mapNotNull { it.getOrNull(metricIndex.getValue(metric))?.toDoubleOrNull() }.filter(Double::isFinite)
            if (differences.isEmpty()) continue
            val boot = List(2000) { (0 until differences.size).sumOf { differences[rng.nextInt(differences.size)] } / differences.size }
            val mean = differences.average(); val median = quantile(differences, .5)
            val threshold=when(metric){"land_iou"->.98;"elevation_mae_m"->25.0;"elevation_rmse_m"->50.0;else->.90}
            val meets=differences.count { if(metric=="elevation_mae_m"||metric=="elevation_rmse_m")it<=threshold else it>=threshold }
            val ciLow=quantile(boot,.025);val ciHigh=quantile(boot,.975);val ciPass=if(metric=="elevation_mae_m"||metric=="elevation_rmse_m")ciHigh<=threshold else ciLow>=threshold
            output += "1,$mode,$pair,$metric,${differences.size},$mean,$median,${quantile(differences,.05)},${quantile(differences,.95)},$ciLow,$ciHigh,$threshold,$meets,${differences.size-meets},$ciPass"
        }
        write(dir, "paired-comparisons.csv", "schema_version,detail_mode,comparison,metric,paired_seeds,mean,median,p5,p95,bootstrap_95_ci_low,bootstrap_95_ci_high,predeclared_threshold,seeds_meeting_threshold,seeds_outside_threshold,ci_gate_pass", output)
        println("Wrote ${output.size} paired bootstrap summaries to ${File(dir,"paired-comparisons.csv")}")
    }
    private fun qualifyDecision(dir:File){
        val terrain=readCsv(File(dir,"terrain-spatial-stability.csv"));val rows=terrain.first;val ti=terrain.second
        val base=rows.filter{it[ti.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[ti.getValue("resolution_a")] == "R175"&&it[ti.getValue("resolution_b")] == "R350"}
        if(base.isEmpty())return
        fun values(source:List<List<String>>,idx:Map<String,Int>,metric:String)=source.mapNotNull{it.getOrNull(idx.getValue(metric))?.toDoubleOrNull()?.takeIf(Double::isFinite)}.sorted()
        fun median(v:List<Double>)=if(v.size%2==0)(v[v.size/2-1]+v[v.size/2])/2 else v[v.size/2]
        val paired=readCsv(File(dir,"paired-comparisons.csv"));val pRows=paired.first;val pi=paired.second
        fun ciPass(metric:String)=pRows.firstOrNull{it[pi.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[pi.getValue("comparison")] == "R175-R350"&&it[pi.getValue("metric")] == metric}?.get(pi.getValue("ci_gate_pass")) == "true"
        val coastMedian=median(values(base,ti,"coastline_median_displacement_m"));val coastP95=median(values(base,ti,"coastline_p95_displacement_m"))
        val river=readCsv(File(dir,"river-spatial-stability.csv"));val rr=river.first.filter{it[river.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[river.second.getValue("resolution_a")] == "R175"&&it[river.second.getValue("resolution_b")] == "R350"}.map{it[river.second.getValue("overlap_within_4km")].toDouble()}.sorted()
        val settlement=readCsv(File(dir,"settlement-suitability.csv"));val sr=settlement.first.filter{it[settlement.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[settlement.second.getValue("resolution_a")] == "R175"&&it[settlement.second.getValue("resolution_b")] == "R350"&&it[settlement.second.getValue("max_slope_deg")] == "5.0"&&it[settlement.second.getValue("max_local_relief_m")] == "100.0"&&it[settlement.second.getValue("max_freshwater_distance_m")] == "3000.0"}.map{it[settlement.second.getValue("candidate_iou")].toDouble()}.sorted()
        val perf=readCsv(File(dir,"performance-summary.csv"));val pr=perf.first.filter{it[perf.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"}.associate{it[perf.second.getValue("resolution")] .toInt() to it[perf.second.getValue("median_pipeline_nanos")].toDouble()};val timeRatio=pr[350]!!/pr[175]!!
        val gates=listOf(
            "land IoU 95% CI lower >= 0.98" to ciPass("land_iou"),
            "elevation MAE 95% CI upper <= 25 m" to ciPass("elevation_mae_m"),
            "elevation RMSE 95% CI upper <= 50 m" to ciPass("elevation_rmse_m"),
            "biome agreement 95% CI lower >= 0.90" to ciPass("biome_agreement"),
            "median coastline displacement <= 2 km" to (coastMedian<=2000.0),
            "median seed P95 coastline displacement <= 5 km" to (coastP95<=5000.0),
            "median river overlap within 4 km >= 0.80" to (median(rr)>=.80),
            "median settlement candidate IoU >= 0.75" to (median(sr)>=.75),
            "median pipeline time ratio R2/R1 <= 2.0" to (timeRatio<=2.0)
        )
        val decision=if(gates.all{it.second})"CONDITIONAL" else "KEEP_R1"
        fun metricSummary(metric:String):String {val r=pRows.first{it[pi.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[pi.getValue("comparison")] == "R175-R350"&&it[pi.getValue("metric")] == metric};return String.format(Locale.US,"%s mean %.3f, median %.3f, P5/P95 %.3f/%.3f, 95%% CI %.3f–%.3f",metric,r[pi.getValue("mean")].toDouble(),r[pi.getValue("median")].toDouble(),r[pi.getValue("p5")].toDouble(),r[pi.getValue("p95")].toDouble(),r[pi.getValue("bootstrap_95_ci_low")].toDouble(),r[pi.getValue("bootstrap_95_ci_high")].toDouble())}
        val worstLand=base.minBy{it[ti.getValue("land_iou")].toDouble()};val worstElevation=base.maxBy{it[ti.getValue("elevation_mae_m")].toDouble()}
        val worstRiver=river.first.filter{it[river.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[river.second.getValue("resolution_a")] == "R175"&&it[river.second.getValue("resolution_b")] == "R350"}.minBy{it[river.second.getValue("overlap_within_4km")].toDouble()}
        val worstSettlement=settlement.first.filter{it[settlement.second.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[settlement.second.getValue("resolution_a")] == "R175"&&it[settlement.second.getValue("resolution_b")] == "R350"&&it[settlement.second.getValue("max_slope_deg")] == "5.0"&&it[settlement.second.getValue("max_local_relief_m")] == "100.0"&&it[settlement.second.getValue("max_freshwater_distance_m")] == "3000.0"}.minBy{it[settlement.second.getValue("candidate_iou")].toDouble()}
        val manifestFile=File(dir,"manifest.json")
        var plannedCount=200
        if(manifestFile.isFile){var s=manifestFile.readText().replace("\"decision\": \"CONDITIONAL\"","\"decision\": \"$decision\"");plannedCount=Regex("\"plannedSeedCount\": (\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull()?:0;val complete=Regex("\"completedSeedCount\": (\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull()?:0;s=s.replace("\"status\": \"PARTIAL_QUALIFICATION\"", "\"status\": \"${if(complete>=plannedCount&&plannedCount==200)"FULL_PAIRED_DATASET_EVALUATED" else "PILOT_EVALUATED"}\"");s=s.replace(Regex("\"sourceSha256\": \"[0-9a-f]+\""),"\"sourceSha256\": \"${sourceHash()}\"");manifestFile.writeText(s)}
        val report=File(dir,"qualification-phase-2f-report.md");if(report.isFile){var s=report.readText();s=s.replace(Regex("Status: \\*\\*CONDITIONAL.*\\*\\*."),"Status: **$decision — $plannedCount paired seeds evaluated**.").replace("Decision: **CONDITIONAL**.","Decision: **$decision**.")
            val section=buildString{append("\n\n## Paired spatial results and decision gates\n\n");append("Fixed-spectrum R2/R1: ${metricSummary("land_iou")}; ${metricSummary("elevation_mae_m")}; ${metricSummary("elevation_rmse_m")}; ${metricSummary("biome_agreement")}.\n\n");append(String.format(Locale.US,"Coast median %.0f m, median seed P95 %.0f m; river overlap within 4 km median %.3f; settlement-candidate IoU median %.3f; pipeline time ratio %.2f×.",coastMedian,coastP95,median(rr),median(sr),timeRatio));append("\n\nWorst-case seeds: land IoU ${worstLand[ti.getValue("seed")]} (${worstLand[ti.getValue("land_iou")]}); elevation MAE ${worstElevation[ti.getValue("seed")]} (${worstElevation[ti.getValue("elevation_mae_m")]} m); river overlap ${worstRiver[river.second.getValue("seed")]} (${worstRiver[river.second.getValue("overlap_within_4km")]}); settlement-candidate IoU ${worstSettlement[settlement.second.getValue("seed")]} (${worstSettlement[settlement.second.getValue("candidate_iou")]}).\n\n");gates.forEach{(label,pass)->append("- ${if(pass)"PASS" else "FAIL"}: $label\n")};append("\nDecision follows the independent predeclared gates; no aggregate quality score is used.\n")}
            s=s.substringBefore("\n## Predeclared decision gates").trimEnd()+section;report.writeText(s)
        }
        println("Phase 2F decision: $decision; failed gates: ${gates.count{!it.second}}/${gates.size}")
    }
    private fun readCsv(file:File):Pair<List<List<String>>,Map<String,Int>>{val lines=file.readLines().filter(String::isNotBlank);val h=lines.first().split(',').withIndex().associate{it.value to it.index};return lines.drop(1).map{it.split(',')} to h}
}
