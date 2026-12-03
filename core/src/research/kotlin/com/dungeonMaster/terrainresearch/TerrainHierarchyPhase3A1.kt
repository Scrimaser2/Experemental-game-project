package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.io.File

/** Executes parent-graph validation and complete ownership/interface partition checks. */
object TerrainHierarchyPhase3A1 {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1")
        out.mkdirs()
        val seeds = listOf(24301L, 871107L, 285101L, 31693L, 229668L)
        val global = StringBuilder("seed,nodes,d8_edges,invalid_references,cycles,unassigned_destinations,flux_unavailable_edges,status\n")
        val partition = StringBuilder("seed,region_size_m,owned_cells,duplicate_cells,missing_cells,boundary_edges,asymmetric_or_unmatched_edges,ownership_status,internal_transfer_residual_m3_year,global_residual_m3_year,water_status\n")
        val transfers = StringBuilder("seed,region_size_m,edge_id,from,to,flux_m3_year,flux_status,regional_occurrences,identity_status,volume_status\n")
        val connectivity = StringBuilder("seed,region_size_m,region,local_sources,source_destinations_verified,visible_river_segments,boundary_river_edges,routing_status,graph_status\n")
        val performance = StringBuilder("seed,region_size_m,nodes,edges,partition_count,elapsed_ms,estimated_memory_bytes,status\n")
        val water = StringBuilder("seed,region_size_m,region,boundary_inflow_m3_year,owned_local_runoff_m3_year,boundary_outflow_m3_year,ocean_world_discharge_m3_year,lake_precipitation_m3_year,evaporation_m3_year,infiltration_m3_year,sink_storage_m3_year,residual_m3_year,tolerance_m3_year,status\n")
        val determinism = StringBuilder("seed,region_size_m,graph_hash_a,graph_hash_b,partitions_equal,content_hash_equal,status\n")
        val reconciliation = StringBuilder("seed,region_size_km,legacy_counted_boundary_flow_m3_year,omitted_nonriver_signed_baseline_accumulation_m3_year,lake_modeled_net_component_m3_year,internal_endorheic_lakes,ownership_discrepancies,corrected_terminal_identity_edges,legacy_residual_m3_year,remaining_unexplained_residual_m3_year,status\n")
        val lakeAudit = StringBuilder("seed,lake_id,basin_id,baseline_basin_outflow_m3_year,basin_local_runoff_m3_year,incoming_cascade_adjustment_m3_year,modeled_lake_inflow_m3_year,modeled_overflow_m3_year,lake_net_terms_m3_year,basin_inflow_identity_residual_m3_year,lake_balance_residual_m3_year,lake_balance_tolerance_m3_year,accounting_status\n")
        val contracts = StringBuilder()
        val failures = StringBuilder("seed,category,count,detail,status\n")
        for (seed in seeds) {
            System.err.println("[phase3a1] generating seed=$seed")
            val generationStart = System.nanoTime()
            val world = WorldModelGenerator(175).generate(WorldSeed(seed))
            System.err.println("[phase3a1] generated seed=$seed in ${(System.nanoTime() - generationStart) / 1e9}s")
            val graph = GlobalHydrologyGraphAdapter.from(world)
            val validation = RegionGraphPartitioner.validateGraph(graph)
            val d8 = graph.edges.filter { it.id.startsWith("d8:") }
            for (lake in world.hydrology.lakes) {
                val basin = world.hydrology.basins[lake.basinId]
                var baselineOutflow = 0.0
                var basinRunoff = 0.0
                basin.cells.forEach { cell ->
                    basinRunoff += world.hydrology.localRunoffM3PerYear[cell].toDouble()
                    val next = world.hydrology.downstream[cell]
                    if (next >= 0 && world.hydrology.depressionIds[next] != basin.id)
                        baselineOutflow += world.hydrology.accumulation[cell].toDouble()
                }
                val incomingAdjustment = world.hydrology.cascadeAdjustments
                    .filter { it.toBasinId == basin.id }.sumOf { it.appliedM3PerYear }
                val lakeNet = lake.precipitationM3PerYear - lake.evaporationLossM3PerYear -
                    lake.infiltrationLossM3PerYear - lake.storageChangeM3PerYear
                val expectedInflow = (baselineOutflow - basinRunoff + incomingAdjustment).coerceAtLeast(0.0)
                val inflowResidual = lake.inflowM3PerYear - expectedInflow
                val lakeResidual = lake.inflowM3PerYear + lakeNet - lake.overflowM3PerYear
                val lakeTolerance = maxOf(1.0, (1.0 / 8_388_608.0) *
                    (kotlin.math.abs(lake.inflowM3PerYear) + kotlin.math.abs(lake.overflowM3PerYear) + kotlin.math.abs(lakeNet)))
                lakeAudit.append("$seed,${lake.id},${lake.basinId},$baselineOutflow,$basinRunoff,$incomingAdjustment,${lake.inflowM3PerYear},${lake.overflowM3PerYear},$lakeNet,$inflowResidual,$lakeResidual,$lakeTolerance,${if (kotlin.math.abs(inflowResidual) <= lakeTolerance && kotlin.math.abs(lakeResidual) <= lakeTolerance) "MODEL_IDENTITIES_PASS_FLOAT32_TOLERANCE" else "MODEL_IDENTITY_FAIL"}\n")
            }
            val n = world.size; val extent = 350_000.0; val spacing = extent / (n - 1)
            for (regionSizeKm in listOf(16, 32)) {
                val regionSize = regionSizeKm * 1000.0; val slots = (extent / regionSize).toInt()
                val sx = Math.floorMod(WorldSeed(seed).derive(regionSize.toLong()).toInt(), slots)
                val sy = Math.floorMod(WorldSeed(seed).derive(regionSize.toLong() + 1).toInt(), slots)
                val minX = sx * regionSize; val minY = sy * regionSize
                fun inside(cell: Int): Boolean {
                    val x = cell % n * spacing; val y = cell / n * spacing
                    return x >= minX && x < minX + regionSize && y >= minY && y < minY + regionSize
                }
                var legacyGross = 0.0; var omittedSigned = 0.0; var identityFixes = 0
                for (cell in 0 until n * n) {
                    val to = world.hydrology.downstream[cell]
                    if (to < 0) continue
                    val fromOwned = inside(cell); val toOwned = inside(to)
                    if (fromOwned == toOwned) continue
                    val flow = world.hydrology.accumulation[cell].toDouble()
                    if (world.hydrology.riverMask[cell]) {
                        legacyGross += flow
                        val terminal = GlobalHydrologyGraphAdapter.resolveTerminal(world.hydrology.downstream, cell)
                        if (terminal != null && (terminal.coerceAtLeast(cell) != terminal || terminal.coerceAtLeast(to) != terminal)) identityFixes++
                    } else omittedSigned += if (toOwned) flow else -flow
                }
                var lakeNet = 0.0; var endorheic = 0
                world.hydrology.lakes.forEach { lake ->
                    val outlet = lake.outletCell.takeIf { it in 0 until n * n } ?: lake.cells.minOrNull() ?: continue
                    val xy = RegionGraphPartitioner.owner((outlet % n) * spacing, (outlet / n) * spacing, extent, regionSize)
                    if (xy == (sx to sy)) {
                        lakeNet += lake.precipitationM3PerYear - lake.evaporationLossM3PerYear - lake.infiltrationLossM3PerYear - lake.storageChangeM3PerYear
                        lakeNet += world.hydrology.cascadeTransfers.filter { it.fromBasinId == lake.basinId }.sumOf { it.adjustmentM3PerYear }
                        if (lake.endorheic) endorheic++
                    }
                }
                val ownershipDiscrepancies = (0 until n * n).count { cell ->
                    val p = RegionGraphPartitioner.owner((cell % n) * spacing, (cell / n) * spacing, extent, regionSize)
                    inside(cell) != (p == (sx to sy))
                }
                reconciliation.append("$seed,$regionSizeKm,$legacyGross,$omittedSigned,$lakeNet,$endorheic,$ownershipDiscrepancies,$identityFixes,,UNRECONCILED,PARTIAL_COMPONENTS_MEASURED\n")
            }
            val missingTerminal = graph.nodes.values.count { it.terminalReceiverId == null || it.terminalReceiverId.startsWith("unassigned:") }
            val unavailable = d8.count { it.fluxM3PerYear == null }
            global.append("$seed,${graph.nodes.size},${d8.size},${validation.issues.count { it.code.contains("REFERENCE") || it.code.contains("DOWNSTREAM") }},${validation.issues.count { it.code == "CYCLE" }},$missingTerminal,$unavailable,${if(validation.valid) "PASS" else "FAIL"}\n")
            validation.issues.forEach { failures.append("$seed,${it.code},1,${it.subject}:${it.detail.replace(',', ';')},FAIL\n") }
            val ledgerAvailable = graph.lakes.isEmpty() && d8.none { it.fluxM3PerYear == null }
            val totalRunoff = graph.nodes.values.sumOf { it.localRunoffM3PerYear }
            val globalDischarge = if (ledgerAvailable) graph.nodes.values.filter { n ->
                n.parentCell != null && world.hydrology.downstream[n.parentCell] < 0 &&
                    n.kind in setOf(HydrologyNode.Kind.OCEAN_OUTLET, HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET)
            }.sumOf { n -> world.hydrology.accumulation[n.parentCell!!].toDouble() } else Double.NaN
            val unitRoundoff = 1.0 / 8_388_608.0 // IEEE-754 binary32 unit roundoff
            val maxAdds = world.size * world.size.toDouble()
            val gamma = (unitRoundoff * maxAdds / (1.0 - unitRoundoff * maxAdds))
            val globalResidual = if (ledgerAvailable) totalRunoff - globalDischarge else Double.NaN
            val globalTolerance = if (ledgerAvailable) maxOf(1.0, gamma * (totalRunoff + globalDischarge)) else Double.NaN
            val globalBudgetStatus = if (ledgerAvailable && kotlin.math.abs(globalResidual) <= globalTolerance) "PASS" else if (ledgerAvailable) "FAIL" else "UNAVAILABLE_EFFECTIVE_LAKE_CASCADE_EDGE_FLUX"
            for (regionSize in listOf(16_000.0, 32_000.0)) {
                val partitionStart = System.nanoTime()
                val regions = RegionGraphPartitioner.partitions(graph, regionSize)
                val permuted = graph.copy(nodes = graph.nodes.entries.reversed().associate { it.toPair() }, edges = graph.edges.reversed())
                val permutedRegions = RegionGraphPartitioner.partitions(permuted, regionSize)
                val hashA = GlobalHydrologyGraphAdapter.canonicalHash(graph); val hashB = GlobalHydrologyGraphAdapter.canonicalHash(permuted)
                determinism.append("$seed,${regionSize.toInt()},$hashA,$hashB,${regions == permutedRegions},${hashA == hashB},${if (regions == permutedRegions && hashA == hashB) "PASS" else "FAIL"}\n")
                val ownership = RegionGraphPartitioner.validateOwnership(graph, regions)
                val counts = regions.flatMap { it.ownedParentCells }.groupingBy { it }.eachCount()
                val duplicate = counts.count { it.value > 1 }; val missing = world.size * world.size - counts.size
                val cross = regions.flatMap { it.incomingEdges + it.outgoingEdges }.groupBy { it.id }
                val unmatched = cross.count { (_, occurrences) ->
                    occurrences.size != 2 || occurrences.map { it.from to it.to }.distinct().size != 1 ||
                        occurrences.map { it.fluxM3PerYear }.distinct().size != 1 || occurrences.map { it.fluxStatus }.distinct().size != 1
                }
                val status = if (ownership.valid && duplicate == 0 && missing == 0 && unmatched == 0) "PASS" else "FAIL"
                partition.append("$seed,${regionSize.toInt()},${counts.size},$duplicate,$missing,${cross.size},$unmatched,$status,,${if(globalResidual.isNaN()) "" else globalResidual},${if(globalBudgetStatus=="PASS") "PASS" else globalBudgetStatus}\n")
                cross.toSortedMap().forEach { (id, refs) ->
                    val e = refs.first(); val mirrored = refs.size == 2 && refs.map { it.from to it.to }.distinct().size == 1 &&
                        refs.map { it.fluxM3PerYear }.distinct().size == 1 && refs.map { it.fluxStatus }.distinct().size == 1
                    transfers.append("$seed,${regionSize.toInt()},$id,${e.from},${e.to},${e.fluxM3PerYear ?: ""},${e.fluxStatus},${refs.size},${if (mirrored) "PASS" else "FAIL"},${if (mirrored && e.fluxM3PerYear != null) "AVAILABLE_MATCH" else "UNAVAILABLE"}\n")
                }
                regions.forEach { r -> contracts.append("{\"seed\":$seed,\"regionSizeM\":${regionSize.toInt()},\"region\":\"${r.id}\",\"ownedCells\":${r.ownedParentCells.size},\"internalEdges\":${r.internalEdges.size},\"incomingEdges\":${r.incomingEdges.size},\"outgoingEdges\":${r.outgoingEdges.size},\"sources\":${r.internalSources.size},\"terminalReceivers\":${r.internalTerminalReceivers.size},\"lakes\":${r.lakeIds.size},\"catchments\":${r.catchmentIds.size},\"status\":\"${if (ownership.valid) "GRAPH_PARTITIONED_LEDGER_UNAVAILABLE" else "FAIL"}\"}\n") }
                regions.forEach { r ->
                    if (!ledgerAvailable) water.append("$seed,${regionSize.toInt()},\"${r.id}\",,,,,,,,,,,UNAVAILABLE_EFFECTIVE_LAKE_CASCADE_EDGE_FLUX\n")
                    else {
                        val ownedCells = r.ownedParentCells
                        val incoming = r.incomingEdges.filter { it.id.startsWith("d8:") }.sumOf { it.fluxM3PerYear!! }
                        val outgoing = r.outgoingEdges.filter { it.id.startsWith("d8:") }.sumOf { it.fluxM3PerYear!! }
                        val local = ownedCells.sumOf { graph.nodes.getValue("cell:$it").localRunoffM3PerYear }
                        val discharge = ownedCells.filter { cell ->
                            world.hydrology.downstream[cell] < 0 && graph.nodes.getValue("cell:$cell").kind in
                                setOf(HydrologyNode.Kind.OCEAN_OUTLET, HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET)
                        }.sumOf { world.hydrology.accumulation[it].toDouble() }
                        val residual = incoming + local - outgoing - discharge
                        val tolerance = maxOf(1.0, gamma * (incoming + local + outgoing + discharge))
                        val ledgerStatus = if (kotlin.math.abs(residual) <= tolerance) "PASS" else "FAIL"
                        water.append("$seed,${regionSize.toInt()},\"${r.id}\",$incoming,$local,$outgoing,$discharge,0,0,0,0,$residual,$tolerance,$ledgerStatus\n")
                    }
                }
                val edgeByFrom = graph.edges.filter { it.id.startsWith("d8:") || it.id.startsWith("lake-sink:") }.groupBy { it.from }
                regions.forEach { region ->
                    val sourceIds = region.internalSources
                    val verified = sourceIds.count { source ->
                        var at = source; val seen = HashSet<String>()
                        while (seen.add(at)) {
                            val next = edgeByFrom[at]?.singleOrNull() ?: break
                            at = next.to
                        }
                        at == graph.nodes[source]?.terminalReceiverId
                    }
                    val riverSegments = graph.riverSegments.count { segment -> segment.cells.any { it in region.ownedParentCells } }
                    val riverBoundaryEdges = (region.incomingEdges + region.outgoingEdges).count { edge ->
                        graph.nodes[edge.from]?.riverSegmentId != null || graph.nodes[edge.to]?.riverSegmentId != null
                    }
                    val graphStatus = if (verified == sourceIds.size) "PASS" else "FAIL"
                    connectivity.append("$seed,${regionSize.toInt()},\"${region.id}\",${sourceIds.size},$verified,$riverSegments,$riverBoundaryEdges,UNSUPPORTED_HIGH_RES_ROUTING,$graphStatus\n")
                }
                val elapsed = (System.nanoTime() - partitionStart) / 1e6
                performance.append("$seed,${regionSize.toInt()},${graph.nodes.size},${graph.edges.size},${regions.size},$elapsed,${graph.nodes.size * 112L + graph.edges.size * 96L},MEASURED_GRAPH_PARTITION_ONLY\n")
            }
        }
        File(out, "global-graph-validation.csv").writeText(global.toString())
        File(out, "global-partition-conservation.csv").writeText(partition.toString())
        File(out, "boundary-transfers.csv").writeText(transfers.toString())
        File(out, "region-graph-connectivity.csv").writeText(connectivity.toString())
        File(out, "performance.csv").writeText(performance.toString())
        File(out, "region-water-ledger.csv").writeText(water.toString())
        File(out, "legacy-failure-reconciliation.csv").writeText(reconciliation.toString())
        File(out, "lake-accounting-audit.csv").writeText(lakeAudit.toString())
        File(out, "determinism.csv").writeText(determinism.toString())
        File(out, "region-contracts.jsonl").writeText(contracts.toString())
        File(out, "failure-inventory.csv").writeText(failures.toString())
    }
}
