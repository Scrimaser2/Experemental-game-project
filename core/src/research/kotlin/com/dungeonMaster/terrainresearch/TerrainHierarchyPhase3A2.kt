package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.awt.BasicStroke
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
object TerrainHierarchyPhase3A2 {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
        val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250
        val regionSizeM = args.getOrNull(2)?.toDoubleOrNull() ?: 16_000.0
        val seeds = args.getOrNull(3)?.split(',')?.filter { it.isNotBlank() }?.map(String::toLong)
            ?: listOf(24301L, 31693L, 229668L, 871107L, 285101L)
        val includeLakeRegions = args.getOrNull(4)?.toBooleanStrictOrNull() ?: false
        val detail2KmAmplitudeM = args.getOrNull(5)?.toDoubleOrNull() ?: 12.0
        val detail1KmAmplitudeM = args.getOrNull(6)?.toDoubleOrNull() ?: 4.0
        require(cellSizeM == 125 || cellSizeM == 250)
        require(regionSizeM > 0.0 && seeds.isNotEmpty())
        val regionalConfig = RegionalTerrainConfig(detail2KmPeakAmplitudeM = detail2KmAmplitudeM,
            detail1KmPeakAmplitudeM = detail1KmAmplitudeM)
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val water = StringBuilder("seed,region,status,local_precipitation_m3_y,local_physical_losses_m3_y,net_local_runoff_m3_y,ownership_inflow_m3_y,ownership_outflow_m3_y,spatial_crossing_inflow_m3_y,spatial_crossing_outflow_m3_y,intermediate_transit_inflow_m3_y,intermediate_transit_outflow_m3_y,ocean_discharge_m3_y,world_boundary_discharge_m3_y,other_terminal_discharge_m3_y,reconstructed_residual_ownership_m3_y,reconstructed_residual_spatial_m3_y,routed_residual_m3_y,boundary_volume_discrepancy_m3_y,tolerance_m3_y\n")
        val ports = StringBuilder("seed,region,transfer_id,from_region,to_region,direction,from_cell,to_cell,x_m,y_m,child_port_cell,drainage_destination_cell,annual_volume_m3_y,resolved_volume_m3_y,discrepancy_m3_y,river_class\n")
        val spatialPortLedger = StringBuilder("seed,region,parent_transfer_id,crossing_index,crossing_id,from_region,to_region,x_m,y_m,port_child_cell,routing_entry_child_cell,adaptive_connector_path,port_child_center_x_m,port_child_center_y_m,connector_distance_m,expected_volume_m3_y,actual_volume_m3_y,contributing_sources,destination_child_cell,spatial_path,validation_status\n")
        val crossRegionElevation = StringBuilder("seed,crossing_id,x_m,y_m,upstream_region,downstream_region,original_upstream_crossing_m,original_downstream_crossing_m,conditioned_upstream_crossing_m,conditioned_downstream_crossing_m,upstream_connector_profile_m,downstream_connector_profile_m,max_elevation_discontinuity_m,flow_direction,upstream_conditioning_delta_m,downstream_conditioning_delta_m,validation_status\n")
        val incomingGroups = StringBuilder("seed,region,receiving_port_children,child_cell,expected_group_volume_m3_y,injected_group_volume_m3_y,discrepancy_m3_y\n")
        val transitAudit = StringBuilder("seed,transfer_id,from_region,to_region,intermediate_regions,crossing_sequence,geometry_status,annual_volume_m3_y\n")
        val outletSources = StringBuilder("seed,region,transfer_id,expected_flow_m3_y,actual_flow_m3_y,expected_parent_sources,actual_parent_sources,unexpected_sources,missing_sources,first_incompatible_child_edge,source_trace_status,local_source_contributions_parent_m3_y,imported_port_contributions_m3_y,actual_resolved_destination,actual_physical_flow_m3_y\n")
        val connectivity = StringBuilder("seed,region,threshold_m3_y,river_cells,river_edges,physical_river_length_m,connected_components,confluences,new_tributary_components,new_tributary_cells,new_tributary_length_m,preserved_connections,status\n")
        val tributaries = StringBuilder("seed,region,inherited_cells,threshold_m3_y,new_tributary_components,new_tributary_cells,new_tributary_length_m,inherited_threshold_m3_y,status\n")
        val conditioning = StringBuilder("seed,region,max_abs_conditioning_delta_m,rms_conditioning_delta_m,conditioning_mode,status\n")
        val conditioningPath = StringBuilder("seed,region,sequence,child_cell,conditioning_delta_m,original_parent_terrain_m,conditioned_parent_hydrology_m,refined_l1_m,conditioned_l1_m,downstream_cell,mandatory_edge,conditioning_is_game_terrain\n")
        val determinism = StringBuilder("seed,region,first_hash,second_hash,identical\n")
        val performance = StringBuilder("seed,region,generation_ms,estimated_array_bytes,cells,status\n")
        val regionScope = StringBuilder("seed,region,lake_bearing,routes_into_lake,outgoing_transfers,intermediate_transit_transfers\n")
        val failures = StringBuilder("seed,region,category,detail,status\n")
        val reports = mutableListOf<String>()
        for (seed in seeds) {
            val config = HydrologyConfig()
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
            val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
            val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
            val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
            val partition = ConservativeRegionPartitioner.partition(graph, inventory, regionSizeM, seed = seed)
            val parentReceivers = graph.routingReceivers
            val lakeCells = graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys
            val lakeRegions = (graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys)
                .map { partition.ownership.owner(it) }.toSet()
            val routeIntoLakeRegions = parentReceivers.indices.asSequence().filter { parent -> parentReceivers[parent] in lakeCells }
                .map { partition.ownership.owner(it) }.toSet()
            partition.ownership.bounds.forEach { candidate ->
                val outgoingCount = partition.physicalTransfers.count { it.fromRegion == candidate.id }
                val transitCount = partition.physicalTransfers.count { candidate.id in it.intermediateRegions }
                regionScope.append("$seed,\"${candidate.id}\",${candidate.id in lakeRegions},${candidate.id in routeIntoLakeRegions},$outgoingCount,$transitCount\n")
            }
            val candidates = partition.ownership.bounds.filter { region ->
                includeLakeRegions || region.id !in lakeRegions && region.id !in routeIntoLakeRegions
            }
            val regionsWithOutlet = candidates.filter { candidate ->
                partition.physicalTransfers.any { it.fromRegion == candidate.id }
            }.sortedByDescending { candidate ->
                partition.physicalTransfers.filter { it.fromRegion == candidate.id }.sumOf { it.annualVolumeM3 }
            }
            val region = regionsWithOutlet.firstOrNull()
            if (region == null) {
                failures.append("$seed,,UNSUPPORTED_NO_OUTLET,\"no eligible region with a physical outgoing boundary\",UNSUPPORTED\n")
                reports += "seed $seed: no eligible region with a physical outgoing boundary"
                continue
            }
            val adjacent = candidates.firstOrNull { candidate ->
                kotlin.math.abs(candidate.id.x - region.id.x) + kotlin.math.abs(candidate.id.y - region.id.y) == 1 &&
                    partition.physicalTransfers.any { (it.fromRegion == region.id && it.toRegion == candidate.id) ||
                        (it.fromRegion == candidate.id && it.toRegion == region.id) }
            }
            val chosenRegions = listOf(region) + listOfNotNull(adjacent)
            var firstForStitch: RegionalTerrainResult? = null
            var firstTributaryCells: Set<Int> = emptySet()
            var firstRiverThreshold: Double = world.hydrology.riverThreshold / 10.0
            if (adjacent == null) failures.append("$seed,\"${region.id}\",ADJACENT_PAIR_UNAVAILABLE,no adjacent eligible region,UNSUPPORTED\n")
            val preliminary = chosenRegions.associate { candidate ->
                candidate.id to RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, candidate, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig))
            }
            fun sampleForConstraint(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
                val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
                val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
                val x0 = gx.toInt(); val y0 = gy.toInt(); val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
                val fx = gx - x0; val fy = gy - y0
                val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
                val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
                return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
            }
            val sharedByRegion = linkedMapOf<RegionId, MutableMap<String, Double>>()
            preliminary.values.flatMap { it.spatialFlowContract?.ports.orEmpty() }.distinctBy { it.crossingId }
                .sortedBy { it.crossingId }.forEach { port ->
                    val upstream = preliminary[port.sourceRegion] ?: return@forEach
                    val downstream = preliminary[port.destinationRegion] ?: return@forEach
                    val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    fun portCenter(result: RegionalTerrainResult, cell: Int): Pair<Double, Double> =
                        result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                            result.bounds.minY + (cell / result.width + .5) * result.cellSizeM
                    val upCenter = portCenter(upstream, upPort.adjacentChildCell)
                    val downCenter = portCenter(downstream, downPort.routingEntryChildCell)
                    val upConditioned = sampleForConstraint(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
                    val downConditioned = sampleForConstraint(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
                    val grade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
                    val constraint = SharedBoundaryElevationResolver.resolve(port.crossingId, port.xM, port.yM,
                        sampleForConstraint(upstream, upstream.originalElevationM, port.xM, port.yM),
                        sampleForConstraint(downstream, downstream.originalElevationM, port.xM, port.yM), 100.0,
                        upConditioned + grade, downConditioned + grade)
                    if (constraint.withinConditioningLimit) {
                        sharedByRegion.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = constraint.sharedConditionedM
                        sharedByRegion.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = constraint.sharedConditionedM
                    }
                }
            for (chosen in chosenRegions) {
            val started = System.nanoTime()
            val sharedConstraints = sharedByRegion[chosen.id].orEmpty().toMap()
            val result = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, chosen, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig, sharedConstraints))
            val elapsed = (System.nanoTime() - started) / 1e6
            val contract = partition.contract(chosen.id, graph,
                DoubleArray(world.size * world.size) { i -> world.fields.height[i / world.size][i % world.size] * 3500.0 },
                world.hydrology.filledHeight.map { it.toDouble() * 3500.0 }.toDoubleArray(), inventory)
            val incoming = contract.physicalBoundaryConstraints.filter { it.toRegion == chosen.id }.sumOf { it.annualVolumeM3 }
            val outgoing = contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id }.sumOf { it.annualVolumeM3 }
            val runoff = result.localNetRunoffM3PerYear.sum()
            val residual = result.drainage.regionalResidualM3PerYear
            fun downstreamPath(start: Int, target: Int): String {
                if (start !in result.drainage.downstream.indices || result.drainage.downstream.any { it < -1 }) return "NOT_MEASURED"
                val path = mutableListOf<Int>(); val seen = hashSetOf<Int>(); var at = start
                while (at in result.drainage.downstream.indices && seen.add(at)) {
                    path += at
                    if (at == target) return path.joinToString(";")
                    val next = result.drainage.downstream[at]
                    if (next < 0) break
                    at = next
                }
                return "NO_RESOLVED_PATH"
            }
            result.spatialFlowContract?.ports.orEmpty().distinctBy { it.crossingId }.forEach { port ->
                val regional = result.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId }
                val child = regional?.adjacentChildCell
                val destination = regional?.drainageDestinationChildCell
                val centerX = child?.let { result.bounds.minX + (it % result.width + .5) * result.cellSizeM }
                val centerY = child?.let { result.bounds.minY + (it / result.width + .5) * result.cellSizeM }
                val connectorLength = if (centerX != null && centerY != null) kotlin.math.hypot(centerX - port.xM, centerY - port.yM) else Double.NaN
                val actual = result.actualBoundaryFlowByPort[port.crossingId]
                val contributing = if (port.sourceRegion == chosen.id && result.status == "PASS" && destination != null) {
                    result.physicalSourceParentsByChild.filter { (cell, _) ->
                        var at = cell; val seen = hashSetOf<Int>()
                        while (at in result.drainage.downstream.indices && seen.add(at) && at != destination) {
                            val next = result.drainage.downstream[at]; if (next < 0) break; at = next
                        }
                        at == destination
                    }
                } else emptyMap()
                val sources = if (contributing.isNotEmpty()) contributing.values.flatten().toSortedSet().joinToString(";")
                    else if (port.sourceRegion != chosen.id) "UNAVAILABLE_UPSTREAM_SOURCE_PROVENANCE" else "NONE_MEASURED"
                val coarseStart = regional?.routingEntryChildCell ?: child
                val coarsePath = when {
                    destination == null -> "NOT_MEASURED"
                    port.sourceRegion == chosen.id && contributing.isNotEmpty() -> {
                        val representative = contributing.keys.maxWithOrNull(compareBy<Int> {
                            result.drainage.accumulationM3PerYear.getOrElse(it) { 0.0 }
                        }.thenByDescending { it })!!
                        downstreamPath(representative, destination)
                    }
                    coarseStart != null -> downstreamPath(coarseStart, destination)
                    else -> "NOT_MEASURED"
                }
                val finePath = regional?.adaptiveConnectorPath.orEmpty()
                val path = if (finePath.isNotEmpty())
                    "fine:${finePath.joinToString(";")};transition:${coarseStart ?: -1};coarse:$coarsePath" else coarsePath
                val routeValid = coarsePath != "NO_RESOLVED_PATH" && coarsePath != "NOT_MEASURED" &&
                    (finePath.isEmpty() || result.typedAdaptiveConnectorRoutes.any { it.crossingId == port.crossingId &&
                        it.terminalChildCell == coarseStart && it.vertices.map { vertex -> vertex.id } == finePath } ||
                        result.adaptiveFlowPaths.any { it.importedTransit && it.coarseTransitionChildCell == coarseStart && it.path == finePath })
                spatialPortLedger.append("$seed,\"${chosen.id}\",${port.parentTransferId},${port.crossingSequenceIndex},${port.crossingId},\"${port.sourceRegion}\",\"${port.destinationRegion}\",${port.xM},${port.yM},${child ?: -1},${regional?.routingEntryChildCell ?: child ?: -1},\"${finePath.joinToString(";")}\",${centerX ?: "NOT_MEASURED"},${centerY ?: "NOT_MEASURED"},$connectorLength,${port.annualVolumeM3PerYear},${actual ?: "NOT_MEASURED"},\"$sources\",${destination ?: -1},\"$path\",${if (result.status == "PASS" && actual != null && routeValid) "PASS" else if (!routeValid) "FAIL_INVALID_ROUTE_GEOMETRY" else result.status}\n")
            }
            val ownershipIn = contract.physicalBoundaryConstraints.filter { it.toRegion == chosen.id }.sumOf { it.annualVolumeM3 }
            val ownershipOut = contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id }.sumOf { it.annualVolumeM3 }
            val spatialPortsForLedger = result.spatialFlowContract?.ports.orEmpty()
            val spatialIn = spatialPortsForLedger.filter { it.destinationRegion == chosen.id }.sumOf { it.annualVolumeM3PerYear }
            val spatialOut = spatialPortsForLedger.filter { it.sourceRegion == chosen.id }.sumOf { it.annualVolumeM3PerYear }
            val transitIn = result.spatialFlowContract?.transitSegments.orEmpty().sumOf { it.annualVolumeM3PerYear }
            val transitOut = transitIn
            val oceanDischarge = graph.edges.filter { it.type == "OCEAN_DISCHARGE" && it.parentCell != null &&
                partition.ownership.owner(it.parentCell!!) == chosen.id }.sumOf { it.annualVolumeM3 }
            val worldDischarge = graph.edges.filter { it.type == "WORLD_BOUNDARY_DISCHARGE" && it.parentCell != null &&
                partition.ownership.owner(it.parentCell!!) == chosen.id }.sumOf { it.annualVolumeM3 }
            val totalTerminalFlow = if (result.drainage.regionalResidualM3PerYear.isFinite())
                result.drainage.terminalCells.sumOf { result.drainage.accumulationM3PerYear.getOrElse(it) { 0.0 } } else Double.NaN
            val otherTerminal = totalTerminalFlow - spatialOut - oceanDischarge - worldDischarge
            val reconstructedOwnership = runoff + ownershipIn + transitIn - ownershipOut - transitOut - oceanDischarge - worldDischarge - otherTerminal
            val reconstructedSpatial = runoff + spatialIn - spatialOut - oceanDischarge - worldDischarge - otherTerminal
            water.append("$seed,\"${chosen.id}\",${result.status},${result.precipitationM3PerYear.sum()},${result.lossesM3PerYear.sum()},$runoff,$ownershipIn,$ownershipOut,$spatialIn,$spatialOut,$transitIn,$transitOut,$oceanDischarge,$worldDischarge,$otherTerminal,$reconstructedOwnership,$reconstructedSpatial,$residual,${result.boundaryVolumeDiscrepancyM3PerYear},1.0\n")
            contract.physicalBoundaryConstraints.sortedBy { it.id }.forEach { edge ->
                val kind = if (edge.annualVolumeM3 >= world.hydrology.riverThreshold) "INHERITED_RIVER" else "DIFFUSE"
                val parentCell = if (edge.fromRegion == chosen.id) edge.fromCell else edge.toCell
                val port = result.physicalBoundaryPorts.firstOrNull { it.transferId == edge.id }
                val child = port?.adjacentChildCell ?: result.parentCellToChild[parentCell]
                val incomingPort = edge.toRegion == chosen.id
                val flowMeasured = result.drainage.regionalResidualM3PerYear.isFinite() && result.drainage.downstream.all { it >= -1 }
                val actual: Any = if (incomingPort) result.importedBoundaryFlowByTransfer[edge.id] ?: 0.0
                    else if (flowMeasured) child?.let { result.actualBoundaryFlowByChild[it] } ?: 0.0 else "NOT_MEASURED"
                val portDiscrepancy: Any = if (actual is Double) kotlin.math.abs(edge.annualVolumeM3 - actual) else "NOT_MEASURED"
                val direction = if (incomingPort) "IN" else "OUT"
                ports.append("$seed,\"${chosen.id}\",${edge.id},\"${edge.fromRegion}\",\"${edge.toRegion}\",$direction,${edge.fromCell},${edge.toCell},${edge.crossingX_M},${edge.crossingY_M},${port?.adjacentChildCell ?: -1},${port?.drainageDestinationChildCell ?: -1},${edge.annualVolumeM3},$actual,$portDiscrepancy,$kind\n")
            }
            contract.physicalBoundaryConstraints.filter { it.toRegion == chosen.id }
                .groupBy { result.physicalBoundaryPorts.firstOrNull { port -> port.transferId == it.id }?.adjacentChildCell ?: -1 }
                .toSortedMap().forEach { (child, transfers) ->
                    val expected = transfers.sumOf { it.annualVolumeM3 }
                    val injected = result.importedBoundaryFlowByChild[child] ?: 0.0
                    val parents = transfers.map { it.toCell }.distinct().sorted().joinToString(";")
                    incomingGroups.append("$seed,\"${chosen.id}\",\"$parents\",$child,$expected,$injected,${kotlin.math.abs(expected - injected)}\n")
                }
            contract.physicalBoundaryConstraints.sortedBy { it.id }.forEach { transfer ->
                val sequence = transfer.crossings.joinToString(";") { crossing ->
                    "${crossing.crossingX_M}:${crossing.crossingY_M}:${crossing.fromRegion}>${crossing.toRegion}"
                }
                val geometryStatus = when {
                    transfer.intermediateRegions.isNotEmpty() -> "UNSUPPORTED_INTERMEDIATE_TRANSIT"
                    transfer.crossings.size == 1 && transfer.fromRegion.x != transfer.toRegion.x &&
                        transfer.fromRegion.y != transfer.toRegion.y -> "EXACT_CORNER_CROSSING"
                    else -> "DIRECT_BOUNDARY_CROSSING"
                }
                transitAudit.append("$seed,${transfer.id},\"${transfer.fromRegion}\",\"${transfer.toRegion}\",\"${transfer.intermediateRegions.joinToString(";")}\",\"$sequence\",$geometryStatus,${transfer.annualVolumeM3}\n")
            }
            for (transfer in contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id }.sortedBy { it.id }) {
                val outPort = result.physicalBoundaryPorts.firstOrNull { it.transferId == transfer.id && it.direction == "OUT" }
                val portChild = outPort?.adjacentChildCell ?: result.parentCellToChild[transfer.fromCell] ?: -1
                val expectedFlow = transfer.annualVolumeM3
                val actualFlow = outPort?.let { result.actualBoundaryFlowByPort[it.crossingId] }
                    ?: result.actualBoundaryFlowByChild[portChild]
                val topologyResolved = result.drainage.downstream.all { it >= -1 }
                val measured = result.status == "PASS" && result.drainage.regionalResidualM3PerYear.isFinite() &&
                    topologyResolved && actualFlow?.isFinite() == true
                fun terminal(start: Int): Int? {
                    if (!topologyResolved || start !in result.drainage.downstream.indices) return null
                    var at = start; var steps = 0
                    while (at in result.drainage.downstream.indices && steps++ <= result.drainage.downstream.size) {
                        val next = result.drainage.downstream[at]
                        if (next == -1) return at
                        if (next < 0) return null
                        at = next
                    }
                    return null
                }
                val localSources = contract.physicalTermsByParentCell.filter { it.netRunoffM3PerYear > 0.0 }
                val expectedSources = localSources.filter { source ->
                    val anchor = result.parentCellToChild[source.parentCell] ?: return@filter false
                    result.authoritativeDestinationByAnchor[anchor] == portChild
                }.map { it.parentCell }.toSet()
                val actualSources = localSources.filter { source ->
                    val anchor = result.parentCellToChild[source.parentCell]
                    anchor != null && terminal(anchor) == portChild
                }.map { it.parentCell }.toSet()
                val unexpected = actualSources - expectedSources
                val missing = expectedSources - actualSources
                val firstIncompatible = missing.asSequence().mapNotNull { source ->
                    var at = result.parentCellToChild[source] ?: return@mapNotNull null
                    val seen = hashSetOf<Int>()
                    while (at in result.drainage.downstream.indices && seen.add(at)) {
                        val to = result.drainage.downstream[at]
                        if (to < 0) break
                        if (result.authoritativeDestinationByAnchor[at] != result.authoritativeDestinationByAnchor[to])
                            return@mapNotNull "$at->$to"
                        at = to
                    }
                    null
                }.firstOrNull().orEmpty()
                val traceStatus = when {
                    measured -> "FLOW_AND_TOPOLOGY_MEASURED"
                    topologyResolved -> "TOPOLOGY_ONLY_FLOW_NOT_MEASURED"
                    else -> "NOT_MEASURED_SOLVER_ABORTED"
                }
                fun csvSet(values: Set<Int>): String = "\"${values.sorted().joinToString(";")}\""
                val localContributions = localSources.filter { it.parentCell in actualSources }
                    .sortedBy { it.parentCell }.joinToString(";") { "${it.parentCell}:${it.netRunoffM3PerYear}" }
                val importedContributions = result.physicalBoundaryPorts.asSequence()
                    .filter { it.direction == "IN" }
                    .mapNotNull { input ->
                        val inputVolume = result.importedBoundaryFlowByTransfer[input.transferId] ?: return@mapNotNull null
                        val inputTerminal = input.routingEntryChildCell?.let(::terminal)
                        if (inputTerminal == portChild) "${input.crossingId}:$inputVolume" else null
                    }.sorted().joinToString(";")
                val actualDestination = "${transfer.toRegion}:${transfer.toCell}"
                outletSources.append("$seed,\"${chosen.id}\",${transfer.id},$expectedFlow,${actualFlow ?: "NOT_MEASURED"},${csvSet(expectedSources)},${csvSet(actualSources)},${csvSet(unexpected)},${csvSet(missing)},${firstIncompatible.ifEmpty { "NONE" }},$traceStatus,\"$localContributions\",\"$importedContributions\",\"$actualDestination\",${actualFlow ?: "NOT_MEASURED"}\n")
            }
            val inherited = result.mandatoryConnectionCount
            val researchThresholds = listOf(world.hydrology.riverThreshold.toDouble(),
                world.hydrology.riverThreshold / 10.0, world.hydrology.riverThreshold / 100.0).distinct()
            val flowMeasured = result.drainage.regionalResidualM3PerYear.isFinite() && result.drainage.downstream.all { it >= -1 }
            val riverMetrics = if (flowMeasured) researchThresholds.associateWith { threshold ->
                RegionalRiverMetricsResolver.resolve(result.width, result.height, result.cellSizeM.toDouble(),
                    result.drainage.downstream, result.drainage.accumulationM3PerYear,
                    result.inheritedRiverCells, threshold)
            } else emptyMap()
            researchThresholds.forEach { threshold ->
                val metrics = riverMetrics[threshold]
                val fields = metrics?.let { listOf(it.riverCells, it.riverEdges, it.physicalRiverLengthM,
                    it.connectedComponents, it.confluences, it.newTributaryComponents, it.newTributaryCells, it.newTributaryLengthM) }
                    ?: List(8) { "NOT_MEASURED" }
                connectivity.append("$seed,\"${chosen.id}\",$threshold,${fields.joinToString(",")},$inherited,${result.status}\n")
                tributaries.append("$seed,\"${chosen.id}\",${result.inheritedRiverCells.size},$threshold,${fields[5]},${fields[6]},${fields[7]},${world.hydrology.riverThreshold},${result.status}\n")
            }
            val conditioningDeltas = result.conditionedElevationM.indices.map { result.conditionedElevationM[it] - result.originalElevationM[it] }
            val maxAbsoluteDelta = conditioningDeltas.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0
            conditioning.append("$seed,\"${chosen.id}\",$maxAbsoluteDelta,${kotlin.math.sqrt(conditioningDeltas.sumOf { it * it } / conditioningDeltas.size)},${result.drainage.conditioningMode},${result.status}\n")
            val largestConditionedCell = conditioningDeltas.indices.maxByOrNull { kotlin.math.abs(conditioningDeltas[it]) }
            if (largestConditionedCell != null && conditioningDeltas[largestConditionedCell] != 0.0 && result.drainage.downstream.all { it >= -1 }) {
                fun conditionedParentAt(child: Int): Double {
                    val wx = result.bounds.minX + (child % result.width + .5) * result.cellSizeM
                    val wy = result.bounds.minY + (child / result.width + .5) * result.cellSizeM
                    val n = world.size; val spacing = 350_000.0 / (n - 1)
                    val gx = (wx / spacing).coerceIn(0.0, (n - 1).toDouble())
                    val gy = (wy / spacing).coerceIn(0.0, (n - 1).toDouble())
                    val x0 = gx.toInt().coerceAtMost(n - 2); val y0 = gy.toInt().coerceAtMost(n - 2)
                    val fx = gx - x0; val fy = gy - y0
                    val values = world.hydrology.filledHeight
                    val a = values[y0 * n + x0].toDouble(); val b = values[y0 * n + x0 + 1].toDouble()
                    val c = values[(y0 + 1) * n + x0].toDouble(); val d = values[(y0 + 1) * n + x0 + 1].toDouble()
                    return ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy) * 3500.0
                }
                var at = largestConditionedCell!!
                var sequence = 0; val seenPath = hashSetOf<Int>()
                while (at in result.drainage.downstream.indices && seenPath.add(at)) {
                    val next = result.drainage.downstream[at]
                    conditioningPath.append("$seed,\"${chosen.id}\",$sequence,$at,${conditioningDeltas[at]},${result.parentElevationM[at]},${conditionedParentAt(at)},${result.originalElevationM[at]},${result.conditionedElevationM[at]},$next,${next >= 0 && result.mandatoryDownstream[at] == next},false\n")
                    sequence++
                    if (next < 0) break
                    at = next
                }
            }
            val repeat = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, chosen, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig, sharedConstraints))
            val hashA = result.drainage.downstream.contentHashCode().toString() + result.drainage.accumulationM3PerYear.contentHashCode()
            val hashB = repeat.drainage.downstream.contentHashCode().toString() + repeat.drainage.accumulationM3PerYear.contentHashCode()
            determinism.append("$seed,\"${chosen.id}\",$hashA,$hashB,${hashA == hashB}\n")
            performance.append("$seed,\"${chosen.id}\",$elapsed,${result.width * result.height * 8L * 8L},${result.width * result.height},${result.status}\n")
            if (result.status != "PASS") {
                val failureCategory = when {
                    result.status == "UNSUPPORTED_LAKE_CASE" -> "UNSUPPORTED_LAKE_REFINEMENT"
                    result.status == "UNSUPPORTED_PHYSICAL_PORTS" -> "UNSUPPORTED_PHYSICAL_PORT_GEOMETRY"
                    result.status == "UNSUPPORTED_TOPOLOGY_EMBEDDING" -> "UNSUPPORTED_RASTER_TOPOLOGY"
                    result.status == "SEARCH_BUDGET_EXHAUSTED" -> "SEARCH_BUDGET_EXHAUSTED"
                    result.drainage.message.orEmpty().contains("exceeds limit") -> "TERRAIN_CONDITIONING_LIMIT_EXCEEDED"
                    else -> "OTHER_REGIONAL_CONSTRAINT"
                }
                failures.append("$seed,${csv(chosen.id.toString())},${csv(failureCategory)},${csv(result.message.orEmpty())},${csv(result.status)}\n")
            }
            reports += "seed=$seed region=${chosen.id}: ${result.status}, residual=${result.drainage.regionalResidualM3PerYear} m³/year"
            val tributaryResearchThreshold = world.hydrology.riverThreshold / 10.0
            val researchTributaries = riverMetrics[tributaryResearchThreshold]?.newTributaryCellIds.orEmpty()
            render(result, File(out, "diagnostics/final/seed-$seed-region-${chosen.id}"),
                contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id || it.toRegion == chosen.id },
                tributaryResearchThreshold, researchTributaries)
            if (firstForStitch == null) {
                firstForStitch = result
                firstTributaryCells = researchTributaries
            } else {
                val pairedResults = listOf(firstForStitch!!, result)
                val contractsByRegion = pairedResults.associateBy { it.region }
                val crossingPairs = pairedResults.flatMap { it.spatialFlowContract?.ports.orEmpty() }
                    .distinctBy { it.crossingId }.sortedBy { it.crossingId }
                crossingPairs.forEach { port ->
                    val upstream = contractsByRegion[port.sourceRegion] ?: return@forEach
                    val downstream = contractsByRegion[port.destinationRegion] ?: return@forEach
                    val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
                        val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
                        val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
                        val x0 = gx.toInt(); val y0 = gy.toInt()
                        val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
                        val fx = gx - x0; val fy = gy - y0
                        val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
                        val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
                        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
                    }
                    fun connectorProfile(result: RegionalTerrainResult, portCell: Int, values: DoubleArray): String {
                        val typed = result.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
                        if (typed != null && values === result.conditionedElevationM) return buildString {
                            append("${typed.crossingX_M}:${typed.crossingY_M}:${result.sharedBoundaryElevationByCrossing[port.crossingId] ?: typed.crossingConditionedElevationM}")
                            typed.vertices.forEach { append(";${it.xM}:${it.yM}:${it.conditionedElevationM}") }
                            append(";terminal:${typed.terminalChildCell}:${result.conditionedElevationM[typed.terminalChildCell]}")
                        }
                        val cx = result.bounds.minX + (portCell % result.width + .5) * result.cellSizeM
                        val cy = result.bounds.minY + (portCell / result.width + .5) * result.cellSizeM
                        return "${result.sharedBoundaryElevationByCrossing[port.crossingId] ?: sample(result, values, port.xM, port.yM)};${sample(result, values, cx, cy)}"
                    }
                    val upOriginal = sample(upstream, upstream.originalElevationM, port.xM, port.yM)
                    val downOriginal = sample(downstream, downstream.originalElevationM, port.xM, port.yM)
                    val shared = upstream.sharedBoundaryElevationByCrossing[port.crossingId]
                    val upConditioned = shared ?: sample(upstream, upstream.conditionedElevationM, port.xM, port.yM)
                    val downConditioned = downstream.sharedBoundaryElevationByCrossing[port.crossingId]
                        ?: sample(downstream, downstream.conditionedElevationM, port.xM, port.yM)
                    val discontinuity = kotlin.math.abs(downConditioned - upConditioned)
                    val upstreamCenter = sample(upstream, upstream.conditionedElevationM,
                        upstream.bounds.minX + (upPort.adjacentChildCell % upstream.width + .5) * upstream.cellSizeM,
                        upstream.bounds.minY + (upPort.adjacentChildCell / upstream.width + .5) * upstream.cellSizeM)
                    val downstreamEntry = downstream.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
                        ?.vertices?.firstOrNull()?.conditionedElevationM ?: sample(downstream, downstream.conditionedElevationM,
                        downstream.bounds.minX + (downPort.routingEntryChildCell % downstream.width + .5) * downstream.cellSizeM,
                        downstream.bounds.minY + (downPort.routingEntryChildCell / downstream.width + .5) * downstream.cellSizeM)
                    val condition = if (upstream.status == "PASS" && downstream.status == "PASS" && shared != null &&
                        upstreamCenter >= shared && downstreamEntry <= shared && discontinuity <= .01 &&
                        kotlin.math.abs(shared - upOriginal) <= 100.0 && kotlin.math.abs(shared - downOriginal) <= 100.0) "PASS" else "FAIL"
                    crossRegionElevation.append("$seed,${port.crossingId},${port.xM},${port.yM},\"${port.sourceRegion}\",\"${port.destinationRegion}\",$upOriginal,$downOriginal,$upConditioned,$downConditioned,\"${connectorProfile(upstream, upPort.adjacentChildCell, upstream.conditionedElevationM)}\",\"${connectorProfile(downstream, downPort.adjacentChildCell, downstream.conditionedElevationM)}\",$discontinuity,UPSTREAM_TO_DOWNSTREAM,${upConditioned - upOriginal},${downConditioned - downOriginal},$condition\n")
                }
                val ordered = pairedResults.sortedBy { it.region }
                val orderedTributaries = if (ordered.first().region == firstForStitch!!.region)
                    listOf(firstTributaryCells, researchTributaries) else listOf(researchTributaries, firstTributaryCells)
                renderStitched(ordered[0], orderedTributaries[0], ordered[1], orderedTributaries[1],
                    firstRiverThreshold, File(out, "diagnostics/final/seed-$seed-adjacent-regions-connected-rivers.png"))
            }
            }
        }
        File(out, "regional-water-ledger.csv").writeText(water.toString())
            File(out, "boundary-port-validation.csv").writeText(ports.toString())
        File(out, "spatial-port-ledger.csv").writeText(spatialPortLedger.toString())
        File(out, "cross-region-elevation.csv").writeText(crossRegionElevation.toString())
        File(out, "incoming-port-group-validation.csv").writeText(incomingGroups.toString())
        File(out, "diagonal-transit-audit.csv").writeText(transitAudit.toString())
        File(out, "outgoing-source-provenance.csv").writeText(outletSources.toString())
        File(out, "river-connectivity.csv").writeText(connectivity.toString())
        File(out, "tributary-metrics.csv").writeText(tributaries.toString())
        File(out, "terrain-conditioning.csv").writeText(conditioning.toString())
        File(out, "terrain-conditioning-path.csv").writeText(conditioningPath.toString())
        File(out, "determinism.csv").writeText(determinism.toString())
        File(out, "performance.csv").writeText(performance.toString())
        File(out, "regional-scope.csv").writeText(regionScope.toString())
        File(out, "failure-inventory.csv").writeText(failures.toString())
        File(out, "qualification-report.md").writeText("# Phase 3A.2 pilot\n\n" + reports.joinToString("\n") +
            "\n\nOnly explicit PASS rows are accepted. This run uses cellSizeM=$cellSizeM and regionSizeM=$regionSizeM; includeLakeRegions=$includeLakeRegions; detail2KmPeakAmplitudeM=$detail2KmAmplitudeM; detail1KmPeakAmplitudeM=$detail1KmAmplitudeM. Lake cases and transfers that transit an intermediate region are reported explicitly. Physical boundary ports are projected to exact crossing coordinates and connected boundary-adjacent child cells; port-level and grouped injection checks are reported separately. Terrain conditioning is a hydrological numerical surface only; it is not the game terrain. A topology-only or mass-balanced replay does not override other acceptance gates. Production remains on the legacy 175×175 resolver until every acceptance gate passes.\n")
        File(out, "regional-contract-spec.md").writeText("""# L0 → L1 contract

The contract binds seed, generator version, canonical physical region bounds and effective global graph identity. Parent cells use the legacy endpoint convention (`worldExtent/(N-1)`). Parent physical precipitation and losses are separately assigned once to a child cell; net runoff is their difference. Boundary transfers expose stable raster-edge identity, exact crossing coordinates, direction, volume, boundary-adjacent child connection and drainage destination. Incoming paths start at the boundary child and outgoing paths end there. Lake-accounting transfers remain separate from physical ports. Parent topology, destinations, elevations, flooded fractions, lake identities and spillway transitions are exposed by `RegionalHydrologyContract`.

Only lake-free regions are qualified by this pilot. Regional absolute water tolerance is 1 m³/year.
""")
    }

    private fun render(
        result: RegionalTerrainResult,
        directory: File,
        transfers: List<PhysicalBoundaryTransfer>,
        tributaryThresholdM3PerYear: Double,
        newTributaryCells: Set<Int>
    ) {
        directory.mkdirs()
        map(result.parentElevationM, result.width, result.height, File(directory, "parent-terrain.png"))
        map(DoubleArray(result.drainage.downstream.size) { i -> result.drainage.downstream[i].toDouble() },
            result.width, result.height, File(directory, "parent-drainage-structure.png"))
        map(result.originalElevationM, result.width, result.height, File(directory, "refined-height.png"))
        map(result.conditionedElevationM, result.width, result.height, File(directory, "conditioned-height.png"))
        map(DoubleArray(result.originalElevationM.size) { result.conditionedElevationM[it] - result.originalElevationM[it] },
            result.width, result.height, File(directory, "terrain-conditioning.png"))
        map(result.drainage.accumulationM3PerYear, result.width, result.height, File(directory, "regional-flow-accumulation.png"))
        map(DoubleArray(result.drainage.downstream.size) { i -> if (i in result.inheritedRiverCells) 1.0 else 0.0 },
            result.width, result.height, File(directory, "inherited-rivers.png"))
        map(DoubleArray(result.drainage.downstream.size) { i -> if (i in newTributaryCells) 1.0 else 0.0 },
            result.width, result.height, File(directory, "new-tributaries.png"))
        val riverGeometry = baseMap(result.originalElevationM, result.width, result.height)
        val graphics = riverGeometry.createGraphics()
        for (from in result.drainage.downstream.indices) {
            val to = result.drainage.downstream[from]
            if (to < 0 || result.drainage.accumulationM3PerYear[from] < tributaryThresholdM3PerYear ||
                result.drainage.accumulationM3PerYear[to] < tributaryThresholdM3PerYear) continue
            graphics.color = if (from in newTributaryCells || to in newTributaryCells) Color(255, 80, 40) else Color(40, 220, 240)
            graphics.stroke = if (from in newTributaryCells || to in newTributaryCells) BasicStroke(2.0f) else BasicStroke(1.0f)
            graphics.drawLine(from % result.width, result.height - from / result.width - 1,
                to % result.width, result.height - to / result.width - 1)
        }
        graphics.dispose()
        ImageIO.write(riverGeometry, "png", File(directory, "connected-river-geometry-${tributaryThresholdM3PerYear.toLong()}.png"))
        val outletIds = IntArray(result.drainage.downstream.size) { -1 }
        for (cell in outletIds.indices) {
            var at = cell; var steps = 0
            while (result.drainage.downstream[at] >= 0 && steps++ < outletIds.size) at = result.drainage.downstream[at]
            if (steps <= outletIds.size) outletIds[cell] = at
        }
        map(DoubleArray(outletIds.size) { outletIds[it].toDouble() }, result.width, result.height,
            File(directory, "drainage-catchments.png"))
        val portImage = baseMap(result.originalElevationM, result.width, result.height)
        transfers.forEach { transfer ->
            val port = result.physicalBoundaryPorts.firstOrNull { it.transferId == transfer.id } ?: return@forEach
            val x = port.adjacentChildCell % result.width
            val y = port.adjacentChildCell / result.width
            portImage.setRGB(x, result.height - y - 1, if (port.direction == "IN") Color.GREEN.rgb else Color.RED.rgb)
        }
        ImageIO.write(portImage, "png", File(directory, "boundary-ports.png"))

        fun refinedMap(name: String, draw: (java.awt.Graphics2D) -> Unit) {
            val image = BufferedImage(result.width * 4, result.height * 4, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            g.drawImage(baseMap(result.originalElevationM, result.width, result.height), 0, 0, image.width, image.height, null)
            g.scale(4.0, 4.0)
            draw(g)
            g.dispose()
            ImageIO.write(image, "png", File(directory, name))
        }
        fun finePoint(id: RefinedCellId): java.awt.geom.Point2D.Double {
            val refined = result.adaptiveRefinementPatches.flatMap { it.nodes }.firstOrNull { it.id == id }
            if (refined != null) return java.awt.geom.Point2D.Double((refined.xM - result.bounds.minX) / result.cellSizeM,
                result.height - (refined.yM - result.bounds.minY) / result.cellSizeM)
            val connector = result.typedAdaptiveConnectorRoutes.flatMap { it.vertices }.first { it.id == id }
            return java.awt.geom.Point2D.Double((connector.xM - result.bounds.minX) / result.cellSizeM,
                result.height - (connector.yM - result.bounds.minY) / result.cellSizeM)
        }
        refinedMap("adaptive-refinement-patches.png") { g ->
            result.adaptiveRefinementPatches.forEach { patch ->
                patch.nodes.forEach { node ->
                    val x = (node.xM - result.bounds.minX) / result.cellSizeM
                    val y = result.height - (node.yM - result.bounds.minY) / result.cellSizeM
                    val side = 1 shl node.id.level
                    g.color = if (node.conditionedElevationM - node.elevationM > 1e-6) Color(255, 145, 40) else Color(70, 205, 230)
                    g.fillRect((x * 4).toInt(), (y * 4).toInt(), (4.0 / side).toInt().coerceAtLeast(1), (4.0 / side).toInt().coerceAtLeast(1))
                }
            }
            result.typedAdaptiveConnectorRoutes.flatMap { it.vertices }.forEach { vertex ->
                val x = (vertex.xM - result.bounds.minX) / result.cellSizeM
                val y = result.height - (vertex.yM - result.bounds.minY) / result.cellSizeM
                g.color = Color.MAGENTA
                g.fillRect((x * 4).toInt(), (y * 4).toInt(), 1, 1)
            }
        }
        refinedMap("physical-connector-geometry.png") { g ->
            g.stroke = BasicStroke(.35f)
            result.physicalBoundaryPorts.forEach { port ->
                val crossingX = (port.crossingX_M - result.bounds.minX) / result.cellSizeM
                val crossingY = result.height - (port.crossingY_M - result.bounds.minY) / result.cellSizeM
                val points = port.adaptiveConnectorPath.map(::finePoint)
                val routeX = result.bounds.minX + (port.routingEntryChildCell % result.width + .5) * result.cellSizeM
                val routeY = result.bounds.minY + (port.routingEntryChildCell / result.width + .5) * result.cellSizeM
                val endX = (routeX - result.bounds.minX) / result.cellSizeM
                val endY = result.height - (routeY - result.bounds.minY) / result.cellSizeM
                val xy = listOf(java.awt.geom.Point2D.Double(crossingX, crossingY)) + points +
                    listOf(java.awt.geom.Point2D.Double(endX, endY))
                g.color = if (port.direction == "IN") Color.MAGENTA else Color.YELLOW
                xy.zipWithNext().forEach { (a, b) -> g.draw(java.awt.geom.Line2D.Double(a, b)) }
            }
        }
        refinedMap("effective-drainage-graph.png") { g ->
            g.stroke = BasicStroke(.28f)
            result.typedAdaptiveConnectorRoutes.forEach { route ->
                val crossing = java.awt.geom.Point2D.Double(
                    (route.crossingX_M - result.bounds.minX) / result.cellSizeM,
                    result.height - (route.crossingY_M - result.bounds.minY) / result.cellSizeM)
                val vertices = route.vertices.map { finePoint(it.id) }
                val terminal = java.awt.geom.Point2D.Double(route.terminalChildCell % result.width + .5,
                    result.height - route.terminalChildCell / result.width - .5)
                val points = listOf(crossing) + vertices + listOf(terminal)
                g.color = Color.MAGENTA
                points.zipWithNext().forEach { (a, b) -> g.draw(java.awt.geom.Line2D.Double(a, b)) }
            }
            result.adaptiveFlowPaths.forEach { flow ->
                val refinedPoints = flow.path.map(::finePoint)
                val coarsePoints = flow.coarseContinuationChildCells.map { cell ->
                    java.awt.geom.Point2D.Double(cell % result.width + .5, result.height - cell / result.width - .5)
                }
                val transition = flow.coarseTransitionChildCell?.let { cell ->
                    java.awt.geom.Point2D.Double(cell % result.width + .5, result.height - cell / result.width - .5)
                }
                val points = refinedPoints + listOfNotNull(transition) + coarsePoints
                g.color = if (flow.importedTransit) Color.MAGENTA else Color(255, 110, 45)
                points.zipWithNext().forEach { (a, b) -> g.draw(java.awt.geom.Line2D.Double(a, b)) }
            }
            g.color = Color.CYAN
            result.drainage.downstream.indices.forEach { from ->
                val to = result.drainage.downstream[from]
                if (to >= 0) g.drawLine(from % result.width, result.height - from / result.width - 1,
                    to % result.width, result.height - to / result.width - 1)
            }
        }
    }

    private fun baseMap(values: DoubleArray, width: Int, height: Int): BufferedImage {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val low = values.minOrNull() ?: 0.0; val high = values.maxOrNull() ?: 1.0
        for (y in 0 until height) for (x in 0 until width) {
            val v = ((values[y * width + x] - low) / (high - low).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
            image.setRGB(x, height - y - 1, Color((35 + v * 190).toInt(), (50 + v * 160).toInt(), (45 + v * 130).toInt()).rgb)
        }
        return image
    }

    private fun renderStitched(
        left: RegionalTerrainResult,
        leftNewTributaries: Set<Int>,
        right: RegionalTerrainResult,
        rightNewTributaries: Set<Int>,
        thresholdM3PerYear: Double,
        file: File
    ) {
        val vertical = left.region.x == right.region.x
        val width = if (vertical) maxOf(left.width, right.width) else left.width + right.width
        val height = if (vertical) left.height + right.height else maxOf(left.height, right.height)
        val all = left.parentElevationM + right.parentElevationM
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val low = all.minOrNull() ?: 0.0; val high = all.maxOrNull() ?: 1.0
        for (y in 0 until height) for (x in 0 until width) {
            val source = if (!vertical) {
                if (x < left.width) left.parentElevationM.getOrElse(y * left.width + x) { low }
                else right.parentElevationM.getOrElse(y * right.width + x - left.width) { low }
            } else if (y < left.height) left.parentElevationM.getOrElse(y * left.width + x) { low }
                else right.parentElevationM.getOrElse((y - left.height) * right.width + x) { low }
            val v = ((source - low) / (high - low).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
            image.setRGB(x, height - y - 1, Color((35 + v * 190).toInt(), (50 + v * 160).toInt(), (45 + v * 130).toInt()).rgb)
        }
        val graphics = image.createGraphics()
        fun drawNetwork(result: RegionalTerrainResult, offsetX: Int, offsetY: Int, newCells: Set<Int>) {
            for (from in result.drainage.downstream.indices) {
                val to = result.drainage.downstream[from]
                if (to < 0 || result.drainage.accumulationM3PerYear[from] < thresholdM3PerYear ||
                    result.drainage.accumulationM3PerYear[to] < thresholdM3PerYear) continue
                val isNew = from in newCells || to in newCells
                graphics.color = if (isNew) Color(255, 80, 40) else Color(40, 220, 240)
                graphics.stroke = if (isNew) BasicStroke(2.0f) else BasicStroke(1.0f)
                val x0 = offsetX + from % result.width
                val x1 = offsetX + to % result.width
                val y0 = height - (offsetY + from / result.width) - 1
                val y1 = height - (offsetY + to / result.width) - 1
                graphics.drawLine(x0, y0, x1, y1)
            }
        }
        val leftOffsetX = 0
        val rightOffsetX = if (vertical) 0 else left.width
        val leftOffsetY = 0
        val rightOffsetY = if (vertical) left.height else 0
        drawNetwork(left, leftOffsetX, leftOffsetY, leftNewTributaries)
        drawNetwork(right, rightOffsetX, rightOffsetY, rightNewTributaries)
        val leftPorts = left.physicalBoundaryPorts.associateBy { it.crossingId }
        val rightPorts = right.physicalBoundaryPorts.associateBy { it.crossingId }
        (leftPorts.keys intersect rightPorts.keys).sorted().forEach { id ->
            val lp = leftPorts.getValue(id); val rp = rightPorts.getValue(id)
            if (setOf(lp.direction, rp.direction) != setOf("IN", "OUT")) return@forEach
            if (lp.annualVolumeM3PerYear < thresholdM3PerYear) return@forEach
            if (kotlin.math.abs(lp.crossingX_M - rp.crossingX_M) > 1e-6 ||
                kotlin.math.abs(lp.crossingY_M - rp.crossingY_M) > 1e-6) return@forEach
            val minX = minOf(left.bounds.minX, right.bounds.minX)
            val minY = minOf(left.bounds.minY, right.bounds.minY)
            val toPixel = { x: Double, y: Double -> java.awt.geom.Point2D.Double(
                (x - minX) / left.cellSizeM,
                height - (y - minY) / left.cellSizeM) }
            val lx = left.bounds.minX + (lp.adjacentChildCell % left.width + .5) * left.cellSizeM
            val ly = left.bounds.minY + (lp.adjacentChildCell / left.width + .5) * left.cellSizeM
            val rx = right.bounds.minX + (rp.adjacentChildCell % right.width + .5) * right.cellSizeM
            val ry = right.bounds.minY + (rp.adjacentChildCell / right.width + .5) * right.cellSizeM
            val points = listOf(toPixel(lx, ly), toPixel(lp.crossingX_M, lp.crossingY_M), toPixel(rx, ry))
            graphics.color = Color(255, 80, 40)
            graphics.stroke = BasicStroke(2.0f)
            points.zipWithNext().forEach { (a, b) -> graphics.draw(java.awt.geom.Line2D.Double(a, b)) }
        }
        graphics.dispose()
        ImageIO.write(image, "png", file)
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ")}\""

    private fun map(values: DoubleArray, width: Int, height: Int, file: File) {
        ImageIO.write(baseMap(values, width, height), "png", file)
    }
}
