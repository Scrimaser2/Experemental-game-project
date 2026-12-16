package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.WorldSeed
import java.io.File
import kotlin.math.abs

internal class Phase3A1Outputs {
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
}

internal class Phase3A1GlobalBudget(
    val ledgerAvailable: Boolean,
    val gamma: Double,
    val globalResidual: Double,
    val globalBudgetStatus: String
)

internal fun writeOutputs(out: File, outputs: Phase3A1Outputs) {
    File(out, "global-graph-validation.csv").writeText(outputs.global.toString())
    File(out, "global-partition-conservation.csv").writeText(outputs.partition.toString())
    File(out, "boundary-transfers.csv").writeText(outputs.transfers.toString())
    File(out, "region-graph-connectivity.csv").writeText(outputs.connectivity.toString())
    File(out, "performance.csv").writeText(outputs.performance.toString())
    File(out, "region-water-ledger.csv").writeText(outputs.water.toString())
    File(out, "legacy-failure-reconciliation.csv").writeText(outputs.reconciliation.toString())
    File(out, "lake-accounting-audit.csv").writeText(outputs.lakeAudit.toString())
    File(out, "determinism.csv").writeText(outputs.determinism.toString())
    File(out, "region-contracts.jsonl").writeText(outputs.contracts.toString())
    File(out, "failure-inventory.csv").writeText(outputs.failures.toString())
}

/** Independent per-lake accounting audit; appends one row per modeled lake in source order. */
internal fun appendLakeAudit(audit: StringBuilder, world: GeneratedWorld, seed: Long) {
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
            (abs(lake.inflowM3PerYear) + abs(lake.overflowM3PerYear) + abs(lakeNet)))
        val status = if (abs(inflowResidual) <= lakeTolerance && abs(lakeResidual) <= lakeTolerance) "MODEL_IDENTITIES_PASS_FLOAT32_TOLERANCE" else "MODEL_IDENTITY_FAIL"
        audit.append("$seed,${lake.id},${lake.basinId},$baselineOutflow,$basinRunoff,$incomingAdjustment,${lake.inflowM3PerYear},${lake.overflowM3PerYear},$lakeNet,$inflowResidual,$lakeResidual,$lakeTolerance,$status\n")
    }
}

/** Legacy accounting reconciliation components for each candidate region size (16/32 km). */
internal fun appendReconciliation(reconciliation: StringBuilder, world: GeneratedWorld, seed: Long) {
    val n = world.size
    val extent = 350_000.0
    val spacing = extent / (n - 1)
    for (regionSizeKm in listOf(16, 32)) {
        val regionSize = regionSizeKm * 1000.0
        val slots = (extent / regionSize).toInt()
        val sx = Math.floorMod(WorldSeed(seed).derive(regionSize.toLong()).toInt(), slots)
        val sy = Math.floorMod(WorldSeed(seed).derive(regionSize.toLong() + 1).toInt(), slots)
        val minX = sx * regionSize
        val minY = sy * regionSize
        fun inside(cell: Int): Boolean {
            val x = cell % n * spacing
            val y = cell / n * spacing
            return x >= minX && x < minX + regionSize && y >= minY && y < minY + regionSize
        }
        val boundary = boundaryFlowComponents(world, n, ::inside)
        val legacyGross = boundary.legacyGross
        val omittedSigned = boundary.omittedSigned
        val identityFixes = boundary.identityFixes
        val lakeNet = lakeNetForRegion(world, sx, sy, regionSize, extent, spacing)
        val ownershipDiscrepancies = (0 until n * n).count { cell ->
            val p = RegionGraphPartitioner.owner((cell % n) * spacing, (cell / n) * spacing, extent, regionSize)
            inside(cell) != (p == (sx to sy))
        }
        reconciliation.append("$seed,$regionSizeKm,$legacyGross,$omittedSigned,${lakeNet.net},${lakeNet.endorheic},$ownershipDiscrepancies,$identityFixes,,UNRECONCILED,PARTIAL_COMPONENTS_MEASURED\n")
    }
}

private class BoundaryFlowComponents(val legacyGross: Double, val omittedSigned: Double, val identityFixes: Int)

private fun boundaryFlowComponents(world: GeneratedWorld, n: Int, inside: (Int) -> Boolean): BoundaryFlowComponents {
    var legacyGross = 0.0
    var omittedSigned = 0.0
    var identityFixes = 0
    for (cell in 0 until n * n) {
        val to = world.hydrology.downstream[cell]
        if (to < 0) continue
        val fromOwned = inside(cell)
        val toOwned = inside(to)
        if (fromOwned == toOwned) continue
        val flow = world.hydrology.accumulation[cell].toDouble()
        if (world.hydrology.riverMask[cell]) {
            legacyGross += flow
            identityFixes += terminalIdentityFix(world, cell, to)
        } else omittedSigned += if (toOwned) flow else -flow
    }
    return BoundaryFlowComponents(legacyGross, omittedSigned, identityFixes)
}

private fun terminalIdentityFix(world: GeneratedWorld, cell: Int, to: Int): Int {
    val terminal = GlobalHydrologyGraphAdapter.resolveTerminal(world.hydrology.downstream, cell) ?: return 0
    return if (terminal.coerceAtLeast(cell) != terminal || terminal.coerceAtLeast(to) != terminal) 1 else 0
}

private class RegionLakeNet(val net: Double, val endorheic: Int)

private fun lakeNetForRegion(world: GeneratedWorld, sx: Int, sy: Int, regionSize: Double, extent: Double, spacing: Double): RegionLakeNet {
    var lakeNet = 0.0
    var endorheic = 0
    val n = world.size
    world.hydrology.lakes.forEach { lake ->
        val outlet = lake.outletCell.takeIf { it in 0 until n * n } ?: lake.cells.minOrNull() ?: return@forEach
        val xy = RegionGraphPartitioner.owner((outlet % n) * spacing, (outlet / n) * spacing, extent, regionSize)
        if (xy == (sx to sy)) {
            lakeNet += lake.precipitationM3PerYear - lake.evaporationLossM3PerYear - lake.infiltrationLossM3PerYear - lake.storageChangeM3PerYear
            lakeNet += world.hydrology.cascadeTransfers.filter { it.fromBasinId == lake.basinId }.sumOf { it.adjustmentM3PerYear }
            if (lake.endorheic) endorheic++
        }
    }
    return RegionLakeNet(lakeNet, endorheic)
}

/** Global water-budget availability and float32 accumulation tolerance for the current world. */
internal fun globalBudget(world: GeneratedWorld, graph: GlobalHydrologyGraph, d8: List<DirectedFlowEdge>): Phase3A1GlobalBudget {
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
    val globalBudgetStatus = if (ledgerAvailable && abs(globalResidual) <= globalTolerance) "PASS" else if (ledgerAvailable) "FAIL" else "UNAVAILABLE_EFFECTIVE_LAKE_CASCADE_EDGE_FLUX"
    return Phase3A1GlobalBudget(ledgerAvailable, gamma, globalResidual, globalBudgetStatus)
}

internal fun appendGlobalRow(global: StringBuilder, seed: Long, graph: GlobalHydrologyGraph, validation: GraphValidation, d8: List<DirectedFlowEdge>) {
    val missingTerminal = graph.nodes.values.count { it.terminalReceiverId == null || it.terminalReceiverId.startsWith("unassigned:") }
    val unavailable = d8.count { it.fluxM3PerYear == null }
    global.append("$seed,${graph.nodes.size},${d8.size},${validation.issues.count { it.code.contains("REFERENCE") || it.code.contains("DOWNSTREAM") }},${validation.issues.count { it.code == "CYCLE" }},$missingTerminal,$unavailable,${if (validation.valid) "PASS" else "FAIL"}\n")
}

internal fun appendRegionSize(
    outputs: Phase3A1Outputs,
    seed: Long,
    world: GeneratedWorld,
    graph: GlobalHydrologyGraph,
    regionSize: Double,
    budget: Phase3A1GlobalBudget
) {
    val partitionStart = System.nanoTime()
    val regions = RegionGraphPartitioner.partitions(graph, regionSize)
    appendDeterminism(outputs.determinism, seed, graph, regionSize, regions)
    val ownership = RegionGraphPartitioner.validateOwnership(graph, regions)
    val cross = regions.flatMap { it.incomingEdges + it.outgoingEdges }.groupBy { it.id }
    appendPartitionRow(outputs.partition, seed, world, regionSize, regions, ownership, cross, budget)
    appendTransferRows(outputs.transfers, seed, regionSize, cross)
    regions.forEach { r -> outputs.contracts.append(contractRow(seed, regionSize, r, ownership)) }
    regions.forEach { r -> appendWaterRow(outputs.water, seed, world, graph, regionSize, r, budget) }
    appendConnectivityRows(outputs.connectivity, seed, graph, regionSize, regions)
    val elapsed = (System.nanoTime() - partitionStart) / 1e6
    outputs.performance.append("$seed,${regionSize.toInt()},${graph.nodes.size},${graph.edges.size},${regions.size},$elapsed,${graph.nodes.size * 112L + graph.edges.size * 96L},MEASURED_GRAPH_PARTITION_ONLY\n")
}

internal fun appendDeterminism(
    determinism: StringBuilder,
    seed: Long,
    graph: GlobalHydrologyGraph,
    regionSize: Double,
    regions: List<RegionPartition>
) {
    val permuted = graph.copy(nodes = graph.nodes.entries.reversed().associate { it.toPair() }, edges = graph.edges.reversed())
    val permutedRegions = RegionGraphPartitioner.partitions(permuted, regionSize)
    val hashA = GlobalHydrologyGraphAdapter.canonicalHash(graph)
    val hashB = GlobalHydrologyGraphAdapter.canonicalHash(permuted)
    determinism.append("$seed,${regionSize.toInt()},$hashA,$hashB,${regions == permutedRegions},${hashA == hashB},${if (regions == permutedRegions && hashA == hashB) "PASS" else "FAIL"}\n")
}

internal fun appendPartitionRow(
    partition: StringBuilder,
    seed: Long,
    world: GeneratedWorld,
    regionSize: Double,
    regions: List<RegionPartition>,
    ownership: GraphValidation,
    cross: Map<String, List<DirectedFlowEdge>>,
    budget: Phase3A1GlobalBudget
) {
    val counts = regions.flatMap { it.ownedParentCells }.groupingBy { it }.eachCount()
    val duplicate = counts.count { it.value > 1 }
    val missing = world.size * world.size - counts.size
    val unmatched = cross.count { (_, occurrences) ->
        occurrences.size != 2 || occurrences.map { it.from to it.to }.distinct().size != 1 ||
            occurrences.map { it.fluxM3PerYear }.distinct().size != 1 || occurrences.map { it.fluxStatus }.distinct().size != 1
    }
    val status = if (ownership.valid && duplicate == 0 && missing == 0 && unmatched == 0) "PASS" else "FAIL"
    val globalResidual = if (budget.globalResidual.isNaN()) "" else budget.globalResidual
    val waterStatus = if (budget.globalBudgetStatus == "PASS") "PASS" else budget.globalBudgetStatus
    partition.append("$seed,${regionSize.toInt()},${counts.size},$duplicate,$missing,${cross.size},$unmatched,$status,,$globalResidual,$waterStatus\n")
}

internal fun appendTransferRows(transfers: StringBuilder, seed: Long, regionSize: Double, cross: Map<String, List<DirectedFlowEdge>>) {
    cross.toSortedMap().forEach { (id, refs) ->
        val e = refs.first()
        val mirrored = refs.size == 2 && refs.map { it.from to it.to }.distinct().size == 1 &&
            refs.map { it.fluxM3PerYear }.distinct().size == 1 && refs.map { it.fluxStatus }.distinct().size == 1
        transfers.append("$seed,${regionSize.toInt()},$id,${e.from},${e.to},${e.fluxM3PerYear ?: ""},${e.fluxStatus},${refs.size},${if (mirrored) "PASS" else "FAIL"},${if (mirrored && e.fluxM3PerYear != null) "AVAILABLE_MATCH" else "UNAVAILABLE"}\n")
    }
}

internal fun contractRow(seed: Long, regionSize: Double, r: RegionPartition, ownership: GraphValidation): String =
    "{\"seed\":$seed,\"regionSizeM\":${regionSize.toInt()},\"region\":\"${r.id}\",\"ownedCells\":${r.ownedParentCells.size},\"internalEdges\":${r.internalEdges.size},\"incomingEdges\":${r.incomingEdges.size},\"outgoingEdges\":${r.outgoingEdges.size},\"sources\":${r.internalSources.size},\"terminalReceivers\":${r.internalTerminalReceivers.size},\"lakes\":${r.lakeIds.size},\"catchments\":${r.catchmentIds.size},\"status\":\"${if (ownership.valid) "GRAPH_PARTITIONED_LEDGER_UNAVAILABLE" else "FAIL"}\"}\n"

internal fun appendWaterRow(
    water: StringBuilder,
    seed: Long,
    world: GeneratedWorld,
    graph: GlobalHydrologyGraph,
    regionSize: Double,
    r: RegionPartition,
    budget: Phase3A1GlobalBudget
) {
    if (!budget.ledgerAvailable) {
        water.append("$seed,${regionSize.toInt()},\"${r.id}\",,,,,,,,,,,UNAVAILABLE_EFFECTIVE_LAKE_CASCADE_EDGE_FLUX\n")
        return
    }
    val ownedCells = r.ownedParentCells
    val incoming = r.incomingEdges.filter { it.id.startsWith("d8:") }.sumOf { it.fluxM3PerYear!! }
    val outgoing = r.outgoingEdges.filter { it.id.startsWith("d8:") }.sumOf { it.fluxM3PerYear!! }
    val local = ownedCells.sumOf { graph.nodes.getValue("cell:$it").localRunoffM3PerYear }
    val discharge = ownedCells.filter { cell ->
        world.hydrology.downstream[cell] < 0 && graph.nodes.getValue("cell:$cell").kind in
            setOf(HydrologyNode.Kind.OCEAN_OUTLET, HydrologyNode.Kind.WORLD_BOUNDARY_OUTLET)
    }.sumOf { world.hydrology.accumulation[it].toDouble() }
    val residual = incoming + local - outgoing - discharge
    val tolerance = maxOf(1.0, budget.gamma * (incoming + local + outgoing + discharge))
    val ledgerStatus = if (abs(residual) <= tolerance) "PASS" else "FAIL"
    water.append("$seed,${regionSize.toInt()},\"${r.id}\",$incoming,$local,$outgoing,$discharge,0,0,0,0,$residual,$tolerance,$ledgerStatus\n")
}

internal fun appendConnectivityRows(
    connectivity: StringBuilder,
    seed: Long,
    graph: GlobalHydrologyGraph,
    regionSize: Double,
    regions: List<RegionPartition>
) {
    val edgeByFrom = graph.edges.filter { it.id.startsWith("d8:") || it.id.startsWith("lake-sink:") }.groupBy { it.from }
    regions.forEach { region ->
        val sourceIds = region.internalSources
        val verified = sourceIds.count { source ->
            var at = source
            val seen = HashSet<String>()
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
}
