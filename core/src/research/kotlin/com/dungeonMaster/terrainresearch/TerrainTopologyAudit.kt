package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.io.File
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10

/** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
object TerrainTopologyAudit {
    @JvmStatic fun main(args: Array<String>) {
        val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        val source = File(options["source"] ?: "research/build/artifacts/resolution-phase-2d")
        val out = File(options["out"] ?: "research/build/artifacts/topology-phase-2e").canonicalFile
        require(source.isDirectory) { "Phase 2D directory not found: $source" }
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        var configs = source.resolve("configurations.csv").readLines().drop(1).filter(String::isNotBlank)
            .map { it.split(',') }.filter { it.size >= 5 }
        options["seeds"]?.split(',')?.map(String::toLong)?.toSet()?.let { selected -> configs = configs.filter { it[1].toLong() in selected } }
        options["resolutions"]?.split(',')?.map(String::toInt)?.toSet()?.let { selected -> configs = configs.filter { it[2].toInt() in selected } }
        options["details"]?.split(',')?.toSet()?.let { selected -> configs = configs.filter { it[4] in selected } }
        val inv = mutableListOf("seed,resolution,detail_mode,path_id,path_length,endpoint_index,x,y,elevation_m,filled_elevation_m,accumulation_m3_year,endpoint_river,downstream_index,downstream_x,downstream_y,downstream_land,downstream_river,downstream_lake_id,lake_endorheic,lake_overflow_m3_year,lake_outlet_cell,endpoint_class,termination_reason,trace_length,trace_last_index,trace_cycle,invalid_reference,d8_distance_to_terminal_m,lake_transit_links")
        val traces = mutableListOf("seed,resolution,detail_mode,path_id,trace_branch,step,index,x,y,elevation_m,filled_elevation_m,accumulation_m3_year,downstream_index,downstream_x,downstream_y,downstream_weight,land,river,lake_id,depression_id,basin_id,spillway_cell")
        val invariants = mutableListOf("seed,resolution,detail_mode,cells,invalid_downstream_refs,cycles,nonfinite_accumulation,negative_accumulation,river_path_edge_mismatches,nonriver_nonlake_path_cells,path_ocean_outlet_cells,path_land_unmasked_cells,river_cells_unrepresented,unrepresented_join_within_3_steps,unrepresented_sink_within_3_steps,unrepresented_long_fragments,lake_outlet_invalid_refs,nonfinite_lake_balances,nonfinite_cascade_errors,active_paths,terminal_paths,unexplained_terminal_paths,land_balance_error_m3_year")
        var done = 0
        val diagnosticGroups = HashSet<String>()
        for (c in configs) {
            val seed = c[1].toLong(); val n = c[2].toInt(); val detail = TerrainDetailMode.valueOf(c[4])
            val cell = 350_000f / n
            val fields = NoiseFields.generate(n, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, detailMode = detail)
            val h = HydrologyResolver.resolve(fields, HydrologyConfig(cellSizeMeters = cell,
                elevationRangeMeters = 3500f, minimumLakeAreaCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2000.0, cell.toDouble()),
                minimumRiverDischargeM3PerYear = 18_000_000f))
            val terminalPaths = h.riverPaths.mapIndexedNotNull { id, path ->
                if (path.isEmpty()) return@mapIndexedNotNull null
                val last = path.last(); val next = h.downstream[last]
                val border = last % n == 0 || last % n == n - 1 || last / n == 0 || last / n == n - 1
                val confluence = next in h.riverMask.indices && h.riverMask[next]
                val downstreamWater = next in h.riverMask.indices && !fields.landMask[next / n][next % n]
                val unresolved = h.lakeIds[last] < 0 && fields.landMask[last / n][last % n] && !border && !confluence && !downstreamWater
                if (unresolved) id to path else null
            }
            var diagnostic: Array<Any>? = null
            val graphAudit = D8GraphAudit.inspect(h.downstream)
            val cycles = graphAudit.cycleCount
            val invalid = graphAudit.invalidReferenceCount
            terminalPaths.forEach { (pathId, path) ->
                val endpoint = path.last(); val first = endpoint
                val visited = HashSet<Int>(); val traceCells = ArrayList<Int>(); var at = first; var reason = "outlet"; var step = 0; var branch = "inlet"
                var cycle = false; var invalidRef = false
                var endpointLakeClass: String? = null
                var d8DistanceMeters = 0.0
                var lakeTransitLinks = 0
                while (true) {
                    if (at !in h.downstream.indices) { reason = "invalid_downstream_reference"; invalidRef = true; break }
                    if (!visited.add(at)) { reason = "routing_cycle"; cycle = true; break }
                    traceCells += at
                    val next = h.downstream[at]; val x = at % n; val y = at / n
                    val nn = if (next in h.downstream.indices) next else -1
                    traces += listOf(seed,n,detail,pathId,branch,step,at,x,y,
                        fields.height[y][x] * h.elevationRangeMeters,h.filledHeight[at] * h.elevationRangeMeters,
                        h.accumulation[at],next,if(nn>=0)nn%n else "",if(nn>=0)nn/n else "",1.0,
                        fields.landMask[y][x],h.riverMask[at],h.lakeIds[at],h.depressionIds[at],h.watershedIds[at],
                        h.basins.firstOrNull { it.spillCell==at }?.id ?: "").joinToString(",")
                    if (h.lakeIds[at] >= 0) {
                        val lake = h.lakes.firstOrNull { it.id == h.lakeIds[at] }
                        when {
                            lake == null -> { reason = "lake_membership_without_model"; endpointLakeClass = endpointLakeClass ?: "lake_connectivity_defect"; break }
                            lake.endorheic -> { reason = "endorheic_basin_sink"; endpointLakeClass = endpointLakeClass ?: "explicitly_modeled_endorheic_basin"; break }
                            lake.overflowM3PerYear <= 0.0 || lake.outletCell !in h.downstream.indices -> {
                                reason = "lake_spillway_connectivity_defect"; endpointLakeClass = endpointLakeClass ?: "lake_spillway_connectivity_defect"; break
                            }
                            h.lakeIds[lake.outletCell] == lake.id -> {
                                reason = "spillway_outlet_inside_source_lake"; endpointLakeClass = endpointLakeClass ?: "lake_spillway_connectivity_defect"; break
                            }
                            else -> {
                                reason = "spilling_lake_inlet"
                                endpointLakeClass = "lake_inlet"
                                branch = "spillway"
                                at = lake.outletCell
                                lakeTransitLinks++
                                step++
                                continue
                            }
                        }
                    }
                    if (x==0 || y==0 || x==n-1 || y==n-1) { reason="world_boundary"; break }
                    if (!fields.landMask[y][x]) { reason="ocean"; break }
                    if (next == -1) { reason="missing_downstream_routing"; break }
                    if (next !in h.downstream.indices) { reason="invalid_downstream_reference"; invalidRef=true; break }
                    val dx = next % n - x; val dy = next / n - y
                    if (kotlin.math.abs(dx) <= 1 && kotlin.math.abs(dy) <= 1) {
                        d8DistanceMeters += h.cellSizeMeters * if (dx != 0 && dy != 0) 1.4142135623730951 else 1.0
                    }
                    if (h.filledHeight[next] >= h.filledHeight[at]) reason="flat_routing_discontinuity"
                    at=next; step++
                }
                val endX=endpoint%n; val endY=endpoint/n; val dn=h.downstream[endpoint]
                val endpointLakeId = if (dn in h.downstream.indices) h.lakeIds[dn] else -1
                val endpointLake = h.lakes.firstOrNull { it.id == endpointLakeId }
                val clazz = endpointLakeClass ?: when {
                    reason=="routing_cycle" -> "routing_cycle"
                    reason=="invalid_downstream_reference" -> "invalid_downstream_reference"
                    reason.startsWith("lake_") || reason.startsWith("spillway_") -> "lake_connectivity_defect"
                    reason=="ocean" -> "ocean_outlet"
                    reason=="world_boundary" -> "valid_world_boundary_outlet"
                    reason=="missing_downstream_routing" -> "missing_downstream_routing"
                    else -> "extraction_or_segmentation_discontinuity"
                }
                inv += listOf(seed,n,detail,pathId,path.size,endpoint,endX,endY,fields.height[endY][endX]*h.elevationRangeMeters,
                    h.filledHeight[endpoint]*h.elevationRangeMeters,h.accumulation[endpoint],h.riverMask[endpoint],dn,
                    if(dn in h.downstream.indices)dn%n else "",if(dn in h.downstream.indices)dn/n else "",
                    dn in h.downstream.indices && fields.landMask[dn/n][dn%n],dn in h.riverMask.indices && h.riverMask[dn],endpointLakeId,
                    endpointLake?.endorheic ?: "",endpointLake?.overflowM3PerYear ?: "",endpointLake?.outletCell ?: "",
                    clazz,reason,visited.size,at,cycle,invalidRef,d8DistanceMeters,lakeTransitLinks).joinToString(",")
                if (diagnostic == null) diagnostic = arrayOf(path, endpoint, traceCells.toIntArray(), clazz)
            }
            val representedRiverCells = BooleanArray(h.riverMask.size)
            var pathEdgeMismatches = 0
            var nonRiverNonLakePathCells = 0
            var pathOceanOutletCells = 0
            var pathLandUnmaskedCells = 0
            h.riverPaths.forEach { path ->
                path.forEach { cell ->
                    if (cell in representedRiverCells.indices) {
                        representedRiverCells[cell] = true
                        if (!h.riverMask[cell] && h.lakeIds[cell] < 0) {
                            nonRiverNonLakePathCells++
                            if (!fields.landMask[cell / n][cell % n]) pathOceanOutletCells++ else pathLandUnmaskedCells++
                        }
                    }
                }
                for (j in 0 until path.lastIndex) {
                    val a = path[j]; val b = path[j+1]
                    if (a !in h.downstream.indices || b !in h.downstream.indices ||
                        (h.lakeIds[a] < 0 && h.lakeIds[b] < 0 && h.downstream[a] != b)) pathEdgeMismatches++
                }
            }
            val unrepresentedRiverCells = h.riverMask.indices.count { h.riverMask[it] && !representedRiverCells[it] }
            var unrepresentedJoinWithin3 = 0
            var unrepresentedSinkWithin3 = 0
            var unrepresentedLongFragments = 0
            h.riverMask.indices.filter { h.riverMask[it] && !representedRiverCells[it] }.forEach { start ->
                var at = start; var hops = 0; var outcome: String? = null
                val seen = HashSet<Int>()
                while (hops < 4 && at in h.downstream.indices && seen.add(at)) {
                    val next = h.downstream[at]
                    if (next == -1) { outcome = "sink"; break }
                    if (next !in h.downstream.indices) break
                    hops++
                    val x = next % n; val y = next / n
                    if (representedRiverCells[next]) { outcome = "join"; break }
                    if (h.lakeIds[next] >= 0 || !fields.landMask[y][x] || x == 0 || y == 0 || x == n-1 || y == n-1) {
                        outcome = "sink"; break
                    }
                    at = next
                }
                when {
                    hops > 3 -> unrepresentedLongFragments++
                    outcome == "join" -> unrepresentedJoinWithin3++
                    outcome == "sink" -> unrepresentedSinkWithin3++
                    else -> unrepresentedLongFragments++
                }
            }
            val invalidLakeOutlets = h.lakes.count { lake -> !lake.endorheic && lake.overflowM3PerYear > 0.0 &&
                (lake.outletCell !in h.downstream.indices || h.lakeIds[lake.outletCell] == lake.id) }
            val nonfiniteLakeBalances = h.lakes.count { !it.conservationErrorM3PerYear.isFinite() || !it.equilibriumResidualM3PerYear.isFinite() }
            val nonfiniteCascadeErrors = h.cascadeTransfers.count { !it.conservationErrorM3PerYear.isFinite() } +
                h.cascadeAdjustments.count { !it.conservationErrorM3PerYear.isFinite() }
            invariants += listOf(seed,n,detail,h.downstream.size,invalid,cycles,
                h.accumulation.count { !it.isFinite() },h.accumulation.count { it<0f },pathEdgeMismatches,
                nonRiverNonLakePathCells,pathOceanOutletCells,pathLandUnmaskedCells,unrepresentedRiverCells,unrepresentedJoinWithin3,unrepresentedSinkWithin3,
                unrepresentedLongFragments,invalidLakeOutlets,nonfiniteLakeBalances,nonfiniteCascadeErrors,
                h.riverPaths.size,terminalPaths.size,terminalPaths.size,h.landConservationErrorM3PerYear).joinToString(",")
            val groupKey = "$n|$detail"
            if (diagnostic != null && diagnosticGroups.add(groupKey)) {
                @Suppress("UNCHECKED_CAST")
                renderDiagnostics(out, seed, n, detail, fields, h,
                    diagnostic[0] as IntArray, diagnostic[1] as Int,
                    diagnostic[2] as IntArray, diagnostic[3] as String)
            }
            done++
            if(done%40==0) println("replayed $done/${configs.size}")
        }
        out.resolve("endpoint-inventory.csv").writeText(inv.joinToString("\n")+"\n")
        val classificationRows = inv.drop(1).map { row ->
            val p=row.split(','); listOf(p[0],p[1],p[2],p[3],p[21],p[22],p[23],p[24],p[25],p[26]).joinToString(",")
        }
        out.resolve("endpoint-classification.csv").writeText(
            "seed,resolution,detail_mode,path_id,endpoint_class,termination_reason,trace_length,trace_last_index,trace_cycle,invalid_reference\n" +
                classificationRows.joinToString("\n") + "\n"
        )
        out.resolve("downstream-traces.csv").writeText(traces.joinToString("\n")+"\n")
        out.resolve("topology-invariants.csv").writeText(invariants.joinToString("\n")+"\n")
        out.resolve("manifest.json").writeText("""{"schemaVersion":1,"experimentId":"terrain-topology-phase-2e","source":"${source.name}","replayedConfigurations":$done,"endpointRows":${inv.size-1},"classification":"D8 downstream independently followed; distributed branches not applicable because production uses single-receiver D8","status":"RESEARCH_AUDIT"}""")
        println("Topology replay wrote $out ($done configurations, ${inv.size-1} endpoints)")
    }

    private fun renderDiagnostics(
        out: File,
        seed: Long,
        size: Int,
        detail: TerrainDetailMode,
        fields: NoiseFields,
        h: Hydrology,
        riverPath: IntArray,
        endpoint: Int,
        downstreamTrace: IntArray,
        endpointClass: String
    ) {
        val diagnosticDir = File(out, "diagnostics").apply { mkdirs() }
        val key = "seed-$seed-r$size-${detail.name.lowercase()}"
        val map = BufferedImage(1120, 1120, BufferedImage.TYPE_INT_RGB)
        val g = map.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(20, 24, 30); g.fillRect(0, 0, map.width, map.height)
        val panels = listOf("Original elevation", "Priority-Flood filled elevation", "Log flow accumulation", "Endpoint neighborhood (25 × 25 cells)")
        val panelX = intArrayOf(24, 568, 24, 568)
        val panelY = intArrayOf(54, 54, 598, 598)
        val panelSize = 520
        for (p in 0..3) {
            g.color = Color.WHITE; g.font = Font("SansSerif", Font.BOLD, 16); g.drawString(panels[p], panelX[p], panelY[p]-12)
            drawDiagnosticPanel(g, panelX[p], panelY[p], panelSize, p, size, fields, h, riverPath, endpoint, downstreamTrace)
        }
        g.dispose()
        ImageIO.write(map, "png", File(diagnosticDir, "$key-topology.png"))

        val comparison = BufferedImage(1120, 590, BufferedImage.TYPE_INT_RGB)
        val cg = comparison.createGraphics()
        cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        cg.color = Color(20, 24, 30); cg.fillRect(0, 0, comparison.width, comparison.height)
        cg.color = Color.WHITE; cg.font = Font("SansSerif", Font.BOLD, 18)
        cg.drawString("Phase 2D diagnostic label: terminal", 24, 34)
        cg.drawString("Phase 2E evidence-based label: $endpointClass", 568, 34)
        drawDiagnosticPanel(cg, 24, 52, 520, 3, size, fields, h, riverPath, endpoint, downstreamTrace, beforeFix = true)
        drawDiagnosticPanel(cg, 568, 52, 520, 3, size, fields, h, riverPath, endpoint, downstreamTrace, beforeFix = false)
        cg.dispose()
        ImageIO.write(comparison, "png", File(diagnosticDir, "$key-before-after.png"))
    }

    private fun drawDiagnosticPanel(
        g: Graphics2D,
        ox: Int,
        oy: Int,
        extent: Int,
        panel: Int,
        size: Int,
        fields: NoiseFields,
        h: Hydrology,
        riverPath: IntArray,
        endpoint: Int,
        downstreamTrace: IntArray,
        beforeFix: Boolean = false
    ) {
        val px = endpoint % size; val py = endpoint / size
        val zoom = panel == 3
        val radius = 12
        val cellPx = if (zoom) extent.toDouble() / (radius * 2 + 1) else extent.toDouble() / size
        val minX = if (zoom) (px-radius).coerceAtLeast(0) else 0
        val maxX = if (zoom) (px+radius).coerceAtMost(size-1) else size-1
        val minY = if (zoom) (py-radius).coerceAtLeast(0) else 0
        val maxY = if (zoom) (py+radius).coerceAtMost(size-1) else size-1
        fun screenX(x: Int) = if (zoom) ox + ((x - minX) * cellPx).toInt() else ox + (x * cellPx).toInt()
        fun screenY(y: Int) = if (zoom) oy + ((y - minY) * cellPx).toInt() else oy + (y * cellPx).toInt()
        val logMax = log10((h.accumulation.maxOrNull() ?: 1f).toDouble().coerceAtLeast(1.0))
        for (y in minY..maxY) for (x in minX..maxX) {
            val i = y*size+x
            val height = when(panel) {
                0,3 -> fields.height[y][x].toDouble()
                1 -> h.filledHeight[i].toDouble()
                else -> log10(h.accumulation[i].toDouble().coerceAtLeast(1.0)) / logMax
            }.coerceIn(0.0,1.0)
            g.color = if (!fields.landMask[y][x]) Color(24, 52, 100) else when(panel) {
                2 -> Color((20+220*height).toInt(), (10+80*height).toInt(), (30+30*(1-height)).toInt())
                else -> Color((55+150*height).toInt(), (75+105*height).toInt(), (42+70*height).toInt())
            }
            val x0=screenX(x); val y0=screenY(y); val x1=screenX(x+1); val y1=screenY(y+1)
            g.fillRect(x0,y0,(x1-x0+1).coerceAtLeast(1),(y1-y0+1).coerceAtLeast(1))
            if (h.lakeIds[i]>=0 && (x==0 || y==0 || x==size-1 || y==size-1 ||
                    h.lakeIds[i-1]!=h.lakeIds[i] || h.lakeIds[i+1]!=h.lakeIds[i] || h.lakeIds[i-size]!=h.lakeIds[i] || h.lakeIds[i+size]!=h.lakeIds[i])) {
                g.color=Color(35,220,230); g.drawRect(x0,y0,(x1-x0).coerceAtLeast(1),(y1-y0).coerceAtLeast(1))
            }
            if (h.riverMask[i]) { g.color=Color(25,100,255); g.fillRect(x0,y0,(x1-x0+1).coerceAtLeast(1),(y1-y0+1).coerceAtLeast(1)) }
        }
        g.color=Color.WHITE; g.stroke=java.awt.BasicStroke(if(zoom) 3f else 1.5f)
        for (j in 0 until riverPath.lastIndex) {
            val a=riverPath[j]; val b=riverPath[j+1]
            if (a%size !in minX..maxX || a/size !in minY..maxY || b%size !in minX..maxX || b/size !in minY..maxY) continue
            g.drawLine((screenX(a%size)+cellPx/2).toInt(),(screenY(a/size)+cellPx/2).toInt(),(screenX(b%size)+cellPx/2).toInt(),(screenY(b/size)+cellPx/2).toInt())
        }
        g.color=Color.YELLOW; g.stroke=java.awt.BasicStroke(if(zoom) 3f else 2f)
        for (j in 0 until downstreamTrace.lastIndex) {
            val a=downstreamTrace[j]; val b=downstreamTrace[j+1]
            if (a%size !in minX..maxX || a/size !in minY..maxY || b%size !in minX..maxX || b/size !in minY..maxY) continue
            g.drawLine((screenX(a%size)+cellPx/2).toInt(),(screenY(a/size)+cellPx/2).toInt(),(screenX(b%size)+cellPx/2).toInt(),(screenY(b/size)+cellPx/2).toInt())
        }
        val lakeId = h.lakeIds.getOrNull(h.downstream[endpoint].takeIf { it in h.lakeIds.indices } ?: -1) ?: -1
        val lake = h.lakes.firstOrNull { it.id==lakeId }
        val spill = lake?.outletCell ?: -1
        if (spill in h.downstream.indices && spill%size in minX..maxX && spill/size in minY..maxY) {
            g.color=Color.MAGENTA; val sx=screenX(spill%size); val sy=screenY(spill/size)
            g.fillOval(sx,sy,(cellPx*1.5).toInt().coerceAtLeast(5),(cellPx*1.5).toInt().coerceAtLeast(5))
        }
        if (endpoint%size in minX..maxX && endpoint/size in minY..maxY) {
            g.color=if(beforeFix) Color.RED else Color.GREEN
            val x=screenX(endpoint%size); val y=screenY(endpoint/size); val d=(cellPx*2.2).toInt().coerceAtLeast(9)
            g.drawOval(x-d/2,y-d/2,d,d)
        }
        g.color=Color.WHITE; g.stroke=java.awt.BasicStroke(1f); g.drawRect(ox,oy,extent,extent)
        if (zoom) {
            g.font=Font("SansSerif",Font.PLAIN,12)
            g.drawString("river (blue/white) • trace (yellow) • lake edge (cyan) • outlet (magenta)",ox,oy+extent+18)
        }
    }
}
