package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.awt.BasicStroke
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.security.MessageDigest
import javax.imageio.ImageIO

/** Bounded spatial-transit qualification and conflict replay. */
object TerrainHierarchyPhase3A2bReplay {
    private class CsvRowStream(file: File, header: String) : AutoCloseable {
        private val writer = file.bufferedWriter()
        private var rowsWritten = 0

        init {
            writer.append(header)
            writer.newLine()
        }

        operator fun plusAssign(row: String) {
            writer.append(row)
            writer.newLine()
            if (++rowsWritten % 8192 == 0) writer.flush()
        }

        override fun close() = writer.close()
    }

    private fun graphHasPath(graph: RegionalLakeGraph, startNode: String, targetNode: String): Boolean {
        if (startNode == targetNode) return true
        val outgoing = graph.edges.groupBy { it.fromNode }
        val seen = hashSetOf(startNode)
        val queue = ArrayDeque<String>()
        queue += startNode
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            for (edge in outgoing[node].orEmpty()) {
                if (edge.toNode == targetNode) return true
                if (seen.add(edge.toNode)) queue += edge.toNode
            }
        }
        return false
    }

    private fun graphHasPathAcrossRegions(
        results: Collection<RegionalTerrainResult>, startNode: String, targetNode: String
    ): Boolean {
        if (startNode == targetNode) return true
        val outgoing = results.flatMap { result ->
            result.regionalLakeGraph?.edges.orEmpty()
                .filter { it.kind != RegionalLakeEdgeKind.LAKE_CASCADE }
                .map { edge ->
                    fun qualify(node: String) = if (node.startsWith("cell:")) "${result.region}:$node" else node
                    qualify(edge.fromNode) to qualify(edge.toNode)
                }
        }.groupBy({ it.first }, { it.second })
        val seen = hashSetOf(startNode)
        val queue = ArrayDeque<String>()
        queue += startNode
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            for (next in outgoing[node].orEmpty()) {
                if (next == targetNode) return true
                if (seen.add(next)) queue += next
            }
        }
        return false
    }

    private val cases = listOf(
        24301L to "raster:27905:28079", 24301L to "raster:26505:26679",
        24301L to "raster:25279:25105",
        31693L to "raster:2896:2720",
        31693L to "raster:1504:1328", 229668L to "raster:22567:22393",
        229668L to "raster:22560:22734", 229668L to "raster:22735:22734",
        229668L to "raster:22385:22559", 871107L to "raster:16760:16936",
        871107L to "raster:15360:15536", 871107L to "raster:16768:16944",
        285101L to "raster:22495:22321", 285101L to "raster:22487:22313"
    )

    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "build/terrain-research/hierarchy-phase-3a2b-transit")
        val caseFilter = args.getOrNull(1)?.split(',')?.mapNotNull { value ->
            val (seed, id) = value.split(':', limit = 2).let { if (it.size == 2) it[0].toLongOrNull() to it[1] else null to null }
            if (seed == null || id == null) null else seed to "raster:$id"
        }?.toSet()
        val selectedCases = caseFilter?.let { wanted -> cases.filter { it in wanted } } ?: cases
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val rows = mutableListOf("seed,transfer_id,region,role,status,annual_volume_m3_y,actual_port_discrepancy_m3_y,regional_residual_m3_y,conditioning_m,conditioning_mode,fill_conditioning_m,breach_candidate_m,conditioning_max_cell,mandatory_connections,transit_path_cells,adaptive_connector_vertex_count,adaptive_connector_path,adaptive_connector_conditioning_m,ablation_no_mandatory_m,ablation_no_anchors_m,conditioning_origin,contract_hash,route_hash,deterministic_three_orders,isolated_route_hash,message,adaptive_local_source_route_count,adaptive_local_source_route_volumes_m3_y,adaptive_local_source_route_paths")
        val crossElevationRows = mutableListOf("seed,transfer_id,crossing_id,x_m,y_m,upstream_region,downstream_region,original_upstream_crossing_m,original_downstream_crossing_m,conditioned_upstream_crossing_m,conditioned_downstream_crossing_m,upstream_connector_profile_m,downstream_connector_profile_m,max_elevation_discontinuity_m,flow_direction,conditioning_delta_upstream_m,conditioning_delta_downstream_m,connector_geometry_status,stitched_validation_status")
        val lakeContractRows = mutableListOf("seed,transfer_id,region,role,regional_status,failure_reason,lake_id,surface_elevation_m,terminal,spillway_from_parent,spillway_to_parent,spillway_destination_parent,flooded_parent_cells,accounting_parent_cells,authoritative_flooded_area_m2,lake_precipitation_m3_y,lake_losses_m3_y,imported_accounting_in_m3_y,routed_parent_source_cells,routed_land_precipitation_m3_y,routed_land_losses_m3_y,routed_land_net_runoff_m3_y,accounting_transfers,physical_inflow_crossings,physical_outflow_crossings,incoming_edges,outgoing_edges,upstream_lake_ids,downstream_lake_ids")
        val lakeFragmentRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cells,flooded_parent_cells,local_lake_precipitation_m3_y,local_lake_losses_m3_y,accounting_in_m3_y,accounting_out_m3_y,authoritative_accounting_residual_m3_y,measured_local_routed_inflow_m3_y,measured_spillway_outflow_m3_y,authoritative_fragment_balance_residual_m3_y,physical_inflow_m3_y,physical_outflow_m3_y,authoritative_surface_m")
        val lakeProvenanceRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cell,owner,flooded_fraction,physical_area_m2,lake_precipitation_m3_y,lake_losses_m3_y,land_precipitation_m3_y,land_losses_m3_y")
        val lakeFootprintRows = mutableListOf("seed,transfer_id,region,lake_id,authoritative_flooded_area_m2,refined_flooded_area_m2,absolute_area_discrepancy_m2,relative_area_discrepancy,connected_components,fractional_shoreline_cells,region_boundary_intersections,geometry_valid")
        val shorelineRows = mutableListOf("seed,transfer_id,region,lake_id,shoreline_lookup_found,shoreline_result_ids,authoritative_area_m2,measured_area_m2,absolute_area_discrepancy_m2,relative_area_discrepancy,shoreline_area_error_bound_m2,shoreline_length_m,connected_components,fractional_shoreline_cells,region_boundary_intersections,segment_count,footprint_candidate_subcells,min_candidate_terrain_m,max_candidate_terrain_m,max_wet_terrain_m,water_surface_m,validation_status")
        val lakeBoundaryRows = mutableListOf("seed,transfer_id,lake_id,region,neighbor_region,shared_boundary,authoritative_surface_m,neighbor_surface_m,surface_discontinuity_m,shared_edge_wet_overlap_subcells,shared_edge_wet_symmetric_difference_subcells,shoreline_join_status")
        val shorelineSegmentHeader = "seed,transfer_id,region,lake_id,x1_m,y1_m,x2_m,y2_m"
        val shorelineCoverageHeader = "seed,transfer_id,region,lake_id,subcell_id,area_fraction"
        val lakeConditioningHeader = "seed,transfer_id,region,lake_id,subcell_id,water_surface_m,original_bed_m,refined_bed_m,bed_correction_m,wet_area_fraction,maximum_correction_m"
        val shorelineSegmentRows = CsvRowStream(File(out, "lake-shoreline-segments.csv"), shorelineSegmentHeader)
        val shorelineCoverageRows = CsvRowStream(File(out, "shoreline-subcell-coverage.csv"), shorelineCoverageHeader)
        val lakeConditioningRows = CsvRowStream(File(out, "lake-conditioning.csv"), lakeConditioningHeader)
        val auxiliaryRegionRows = mutableListOf("seed,transfer_id,region,reason,status,lake_ids,regional_residual_m3_y,conditioning_m,message")
        val auxiliaryDeterminismRows = mutableListOf("seed,transfer_id,region,normal_route_hash,reversed_route_hash,randomized_route_hash,isolated_route_hash,deterministic")
        val spillwayReconstructionRows = mutableListOf("seed,transfer_id,lake_id,spillway_edge_id,downstream_node,outlet_parent_cell,outlet_owner,authoritative_incoming_edge_volume_m3_y,authoritative_lake_precipitation_m3_y,authoritative_lake_losses_m3_y,graph_derived_outflow_m3_y,authoritative_outflow_m3_y,graph_balance_residual_m3_y,measurement_status")
        val stitchedShorelineRows = mutableListOf("seed,transfer_id,lake_id,x1_m,y1_m,x2_m,y2_m")
        val stitchedGeometryRows = mutableListOf("seed,transfer_id,lake_id,source_fragments,stitched_wet_subcells,authoritative_area_m2,refined_area_m2,absolute_area_discrepancy_m2,area_error_bound_m2,outline_segments,connected_components,open_outline_vertices,validation_status")
        val lakeInflowRows = mutableListOf("seed,transfer_id,region,lake_id,measured_local_routed_inflow_m3_y,logical_node,inflow_cells,regional_graph_valid")
        val spillwayRows = mutableListOf("seed,transfer_id,region,lake_id,spillway_from_parent,spillway_to_parent,destination_parent,destination_l1_child,authoritative_outflow_m3_y,measured_regional_outflow_m3_y,validation_status,local_spillway_edge_valid,logical_cascade_edge_valid,physical_cascade_handoff_valid,remote_spillway_edge_valid,spillway_outlet_node")
        val lakeConnectivityRows = mutableListOf("seed,transfer_id,region,lake_id,physical_fragment_cells,logical_node,measured_inflow_m3_y,authoritative_outgoing_edges,upstream_lake_ids,downstream_lake_ids,connectivity_status")
        val lakeParentChildRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cell,parent_owner,flooded_fraction,parent_to_l1_child,route_anchor,physical_lake_child,expected_terminal,typed_destination,parent_receiver")
        val regionalRoutingContextRows = mutableListOf("seed,transfer_id,region,record_type,lake_id,parent_cell,parent_receiver,receiver_owner,receiver_lake_node,parent_to_l1_child,route_anchor,expected_terminal,typed_destination,crossing_id,port_cell,routing_entry,destination_cell,port_x_m,port_y_m,annual_volume_m3_y,parent_from_cell,parent_to_cell,parent_drainage_destination")
        val resolvedWaterLedgerRows = mutableListOf("seed,transfer_id,region,land_precipitation_m3_y,lake_precipitation_m3_y,land_losses_m3_y,lake_losses_m3_y,physical_boundary_inflow_m3_y,transit_inflow_m3_y,lake_spillway_inflow_m3_y,lake_accounting_inflow_m3_y,physical_boundary_outflow_m3_y,transit_outflow_m3_y,lake_accounting_outflow_m3_y,terminal_discharge_m3_y,residual_m3_y")
        val lakeLedgerRowsBySeedAndLake = linkedMapOf<Pair<Long, String>, String>()
        selectedCases.groupBy({ it.first }, { it.second }).toSortedMap().forEach { (seed, transferIds) ->
            val hydrologyConfig = HydrologyConfig()
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), hydrologyConfig)
            val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, hydrologyConfig)
            val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
            val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, hydrologyConfig)
            val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
            val transferById = partition.physicalTransfers.associateBy { it.id }
            transferIds.forEach { transferId ->
                val transfer = transferById[transferId]
                if (transfer == null) {
                    rows += listOf(seed, transferId, "", "MISSING_TRANSFER", "UNSUPPORTED", "", "", "", "", "", "", "", "", "", "", "0", "", "0", "NOT_COMPARABLE", "NOT_COMPARABLE", "", "", "", "false", "transfer absent from authoritative partition", "0", "", "").joinToString(",") { csv(it.toString()) }
                    return@forEach
                }
                val projected = SpatialTransferProjector.project(listOf(transfer))
                val projectionHash = SpatialTransferProjector.canonicalHash(projected)
                val originalRegions = projected.keys.toSortedSet()
                val lakeDestinationByParentCell = ParentRouteLakeDestinationResolver.resolveAll(
                    graph.routingReceivers.toIntArray(), graph.floodedLakeByCell)
                val lakeIdsTouchingTransfer = (partition.lakeRegionResidualsM3.keys.filter { it.second in originalRegions }.map { it.first } +
                    inventory.filter { it.lakeId != null && partition.ownership.owner(it.cell) in originalRegions }.mapNotNull { it.lakeId } +
                    lakeDestinationByParentCell.indices.asSequence()
                        .filter { partition.ownership.owner(it) in originalRegions }
                        .mapNotNull { lakeDestinationByParentCell[it] }.toList())
                    .toSortedSet()
                val lakeParents = inventory.filter { item -> item.lakeId?.let(lakeIdsTouchingTransfer::contains) == true }.map { item ->
                    val x = item.cell % world.size
                    val y = item.cell / world.size
                    val parentSpacing = 350_000.0 / (world.size - 1)
                    AuthoritativeLakeParentFraction(item.lakeId!!, item.cell, item.floodedFraction,
                        parentSpacing * parentSpacing,
                        x * parentSpacing, y * parentSpacing,
                        partition.ownership.owner(item.cell))
                }
                val lakeFragmentRegionsById = lakeIdsTouchingTransfer.associateWith { lakeId ->
                    partition.ownership.bounds.filter { regionBounds ->
                        val width = kotlin.math.round((regionBounds.maxX - regionBounds.minX) / 250.0).toInt()
                        val height = kotlin.math.round((regionBounds.maxY - regionBounds.minY) / 250.0).toInt()
                        RegionalLakeFootprintRefiner.refine(lakeParents.filter { it.lakeId == lakeId },
                            regionBounds, width, height, 250).containsKey(lakeId)
                    }.mapTo(linkedSetOf()) { it.id }
                }
                val lakeNeighborhoodRegions = lakeFragmentRegionsById.values.flatten().toSet()
                val outletRegions = linkedSetOf<RegionId>()
                val pendingLakeIds = lakeIdsTouchingTransfer.toMutableSet()
                val visitedLakeIds = linkedSetOf<String>()
                while (pendingLakeIds.isNotEmpty()) {
                    val lakeId = pendingLakeIds.minOrNull()!!
                    pendingLakeIds.remove(lakeId)
                    if (!visitedLakeIds.add(lakeId)) continue
                    graph.edges.filter { it.to == "lake-node:$lakeId" }.forEach { edge ->
                        if (edge.from.startsWith("lake-node:")) {
                            pendingLakeIds += edge.from.removePrefix("lake-node:")
                        }
                    }
                    graph.edges.filter { it.from == "lake-node:$lakeId" }.forEach { edge ->
                        when {
                            edge.to.startsWith("lake-node:") -> pendingLakeIds += edge.to.removePrefix("lake-node:")
                            edge.to.startsWith("cell:") || edge.to.startsWith("ocean:") || edge.to.startsWith("boundary:") ->
                                edge.to.substringAfter(':').toIntOrNull()?.let { cell ->
                                if (cell in partition.ownership.byCell.indices) outletRegions += partition.ownership.owner(cell)
                            }
                        }
                    }
                }
                val reconstructedLakeOutflows = visitedLakeIds.sorted().mapNotNull { lakeId ->
                    val overflow = graph.edges.singleOrNull { it.from == "lake-node:$lakeId" && it.type == "LAKE_OVERFLOW" }
                        ?: return@mapNotNull null
                    val lakeNode = "lake-node:$lakeId"
                    // This is an authoritative graph sum, not a regional routing measurement.
                    val authoritativeInflow = graph.edges.filter { it.to == lakeNode }.sumOf { it.annualVolumeM3 }
                    val lakePrecipitation = graph.sources.filter { it.nodeId == lakeNode }.sumOf { it.annualVolumeM3 }
                    val lakeLosses = graph.losses.filter { it.nodeId == lakeNode }.sumOf { it.annualVolumeM3 }
                    val reconstructed = authoritativeInflow + lakePrecipitation - lakeLosses
                    val residual = reconstructed - overflow.annualVolumeM3
                    val outletCell = overflow.to.takeIf { it.startsWith("cell:") || it.startsWith("ocean:") ||
                        it.startsWith("boundary:") }?.substringAfter(':')?.toIntOrNull()
                    val owner = outletCell?.takeIf { it in partition.ownership.byCell.indices }
                        ?.let(partition.ownership::owner)?.toString() ?: "LOGICAL_LAKE_NODE"
                    val status = when {
                        reconstructed < 0.0 || kotlin.math.abs(residual) > 1.0 -> "FAIL_AUTHORITATIVE_GRAPH_BALANCE"
                        overflow.to.startsWith("lake-node:") -> "AUTHORITATIVE_CASCADE_CONSISTENCY_UNQUALIFIED"
                        outletCell != null && outletCell in partition.ownership.byCell.indices -> "AUTHORITATIVE_SPATIAL_OUTLET_CONSISTENCY_UNQUALIFIED"
                        else -> "UNSUPPORTED_OUTLET_NODE_UNQUALIFIED"
                    }
                    spillwayReconstructionRows += listOf(seed, transferId, lakeId, overflow.id, overflow.to,
                        outletCell ?: "", owner,
                        authoritativeInflow, lakePrecipitation, lakeLosses, reconstructed, overflow.annualVolumeM3,
                        residual, status)
                        .joinToString(",") { csv(it.toString()) }
                    if (reconstructed < 0.0 || kotlin.math.abs(residual) > 1.0) return@mapNotNull null
                    when {
                        overflow.to.startsWith("lake-node:") -> RegionalLakeCascadeTransfer(
                            overflow.id, lakeId, overflow.to.removePrefix("lake-node:"), reconstructed,
                            overflow.parentRasterPath.firstOrNull(), overflow.parentRasterPath.getOrNull(1),
                            overflow.parentRasterPath)
                        outletCell != null && outletCell in partition.ownership.byCell.indices -> {
                            outletRegions += partition.ownership.owner(outletCell)
                            RegionalLakeSpillwayImport(lakeId, overflow.id, outletCell, overflow.to, reconstructed)
                        }
                        else -> null
                    }
                }
                val measuredSpillwayImports = reconstructedLakeOutflows.filterIsInstance<RegionalLakeSpillwayImport>()
                val measuredLakeCascades = reconstructedLakeOutflows.filterIsInstance<RegionalLakeCascadeTransfer>()
                val spillwayImportsByRegion = measuredSpillwayImports.groupBy { partition.ownership.owner(it.outletParentCell) }
                val spillwayPathLakeIds = lakeIdsTouchingTransfer.toMutableSet()
                val pendingDownstreamLakeIds = lakeIdsTouchingTransfer.toMutableSet()
                while (pendingDownstreamLakeIds.isNotEmpty()) {
                    val lakeId = pendingDownstreamLakeIds.minOrNull()!!
                    pendingDownstreamLakeIds.remove(lakeId)
                    graph.edges.asSequence()
                        .filter { it.from == "lake-node:$lakeId" && it.to.startsWith("lake-node:") }
                        .map { it.to.removePrefix("lake-node:") }
                        .forEach { downstream ->
                            if (spillwayPathLakeIds.add(downstream)) pendingDownstreamLakeIds += downstream
                        }
                }
                val lakePathRegions = graph.edges.asSequence()
                    .filter { it.from.startsWith("lake-node:") && it.from.removePrefix("lake-node:") in spillwayPathLakeIds }
                    .flatMap { it.parentRasterPath.asSequence() }
                    .filter { it in partition.ownership.byCell.indices }
                    .map(partition.ownership::owner)
                    .toSet()
                val supportRegions = (originalRegions + lakeNeighborhoodRegions + outletRegions + lakePathRegions)
                val normalOrder = supportRegions.sorted()
                val reverseOrder = normalOrder.reversed()
                val randomizedOrder = normalOrder.sortedBy { (it.x.toLong() * 73856093L) xor (it.y.toLong() * 19349663L) }
                fun generateInOrder(order: List<RegionId>, constraints: Map<RegionId, Map<String, Double>> = emptyMap()): Map<RegionId, RegionalTerrainResult> = buildMap {
                    order.forEach { region ->
                        val bounds = partition.ownership.bounds.single { it.id == region }
                        put(region, RegionalTerrainGenerator.generate(world, bounds, 16_000.0, 250, graph, partition, inventory,
                            sharedBoundaryElevationByCrossing = constraints[region].orEmpty(),
                            lakeSpillwayImports = spillwayImportsByRegion[region].orEmpty(),
                            lakeCascadeTransfers = measuredLakeCascades))
                    }
                }
                val crossingPorts = projected.values.flatMap { it.ports }.distinctBy { it.crossingId }.sortedBy { it.crossingId }
                var preliminaryResults = generateInOrder(normalOrder)
                fun sampleAt(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
                    val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
                    val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
                    val x0 = gx.toInt(); val y0 = gy.toInt(); val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
                    val fx = gx - x0; val fy = gy - y0
                    val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
                    val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
                    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
                }
                val sharedConstraints = linkedMapOf<RegionId, MutableMap<String, Double>>()
                crossingPorts.forEach { port ->
                    val upstream = preliminaryResults[port.sourceRegion] ?: return@forEach
                    val downstream = preliminaryResults[port.destinationRegion] ?: return@forEach
                    val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    fun cellCenter(result: RegionalTerrainResult, cell: Int): Pair<Double, Double> =
                        result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                            result.bounds.minY + (cell / result.width + .5) * result.cellSizeM
                    val upCenter = cellCenter(upstream, upPort.adjacentChildCell)
                    val downCenter = cellCenter(downstream, downPort.routingEntryChildCell)
                    val upConditioned = sampleAt(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
                    val downConditioned = sampleAt(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
                    // Leave a small, deterministic head drop from the shared surface into the
                    // downstream port cell. Keep the shared value below the upstream cell.
                    val connectorGrade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
                    val shared = SharedBoundaryElevationResolver.resolve(port.crossingId, port.xM, port.yM,
                        sampleAt(upstream, upstream.originalElevationM, port.xM, port.yM),
                        sampleAt(downstream, downstream.originalElevationM, port.xM, port.yM), 100.0,
                        upConditioned + connectorGrade, downConditioned + connectorGrade)
                    if (shared.withinConditioningLimit) {
                        sharedConstraints.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
                        sharedConstraints.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
                    }
                }
                val constraintMap = sharedConstraints.mapValues { it.value.toMap() }
                preliminaryResults = emptyMap()
                val results = generateInOrder(normalOrder, constraintMap)
                val reverseRouteHashes = generateInOrder(reverseOrder, constraintMap).mapValues { (_, result) -> hashResult(result) }
                val randomizedRouteHashes = generateInOrder(randomizedOrder, constraintMap).mapValues { (_, result) -> hashResult(result) }
                val isolatedRouteHashes = supportRegions.sorted().associateWith { region ->
                    hashResult(generateInOrder(listOf(region), constraintMap).getValue(region))
                }
                results.values.filter { it.region !in originalRegions }.sortedBy { it.region }.forEach { auxiliary ->
                    val lakesHere = auxiliary.refinedLakeFootprints.keys.intersect(lakeIdsTouchingTransfer).sorted()
                    val reason = buildList {
                        if (auxiliary.region in lakeNeighborhoodRegions) add("LAKE_FOOTPRINT_NEIGHBOR")
                        if (auxiliary.region in outletRegions) add("AUTHORITATIVE_LAKE_EDGE_OWNER")
                    }.joinToString("|")
                    auxiliaryRegionRows += listOf(seed, transferId, auxiliary.region, reason, auxiliary.status,
                        lakesHere.joinToString("|"), auxiliary.drainage.regionalResidualM3PerYear,
                        auxiliary.drainage.maximumConditioningM, auxiliary.message.orEmpty()).joinToString(",") { csv(it.toString()) }
                    val normalHash = hashResult(auxiliary)
                    val reversedHash = reverseRouteHashes[auxiliary.region] ?: "MISSING"
                    val randomizedHash = randomizedRouteHashes[auxiliary.region] ?: "MISSING"
                    val isolatedHash = isolatedRouteHashes[auxiliary.region] ?: "MISSING"
                    auxiliaryDeterminismRows += listOf(seed, transferId, auxiliary.region, normalHash,
                        reversedHash, randomizedHash, isolatedHash,
                        normalHash == reversedHash && normalHash == randomizedHash && normalHash == isolatedHash)
                        .joinToString(",") { csv(it.toString()) }
                }
                lakeIdsTouchingTransfer.sorted().forEach { lakeId ->
                    val stitched = stitchLakeShoreline(results.values.toList(), lakeId)
                    if (stitched != null) {
                        val authoritativeArea = results.values.sumOf { it.refinedLakeFootprints[lakeId]?.authoritativeFloodedAreaM2 ?: 0.0 }
                        val refinedArea = results.values.sumOf { result ->
                            result.lakeShorelines[lakeId]?.wetSubcellCoverage?.values?.sumOf { it * (result.cellSizeM / 4.0) * (result.cellSizeM / 4.0) } ?: 0.0
                        }
                        val discrepancy = kotlin.math.abs(authoritativeArea - refinedArea)
                        val errorBound = results.values.sumOf { it.lakeShorelines[lakeId]?.rasterizationAreaErrorBoundM2 ?: 0.0 }
                        val validation = stitched.openOutlineVertices == 0 && discrepancy <= errorBound + 1e-9
                        stitchedGeometryRows += listOf(seed, transferId, lakeId, stitched.sourceFragments,
                            stitched.wetSubcellCount, authoritativeArea, refinedArea, discrepancy, errorBound,
                            stitched.segments.size, stitched.connectedComponents, stitched.openOutlineVertices,
                            if (validation) "PASS_STITCHED_CANONICAL_MASK" else "FAIL_STITCHED_GEOMETRY")
                            .joinToString(",") { csv(it.toString()) }
                        stitched.segments.forEach { segment ->
                            stitchedShorelineRows += listOf(seed, transferId, lakeId, segment.x1M, segment.y1M,
                                segment.x2M, segment.y2M).joinToString(",") { csv(it.toString()) }
                        }
                    }
                }
                fun sharedBoundary(a: RegionalTerrainResult, b: RegionalTerrainResult): String? = when {
                    kotlin.math.abs(a.bounds.maxX - b.bounds.minX) <= 1e-6 &&
                        minOf(a.bounds.maxY, b.bounds.maxY) > maxOf(a.bounds.minY, b.bounds.minY) -> "EAST_WEST"
                    kotlin.math.abs(b.bounds.maxX - a.bounds.minX) <= 1e-6 &&
                        minOf(a.bounds.maxY, b.bounds.maxY) > maxOf(a.bounds.minY, b.bounds.minY) -> "WEST_EAST"
                    kotlin.math.abs(a.bounds.maxY - b.bounds.minY) <= 1e-6 &&
                        minOf(a.bounds.maxX, b.bounds.maxX) > maxOf(a.bounds.minX, b.bounds.minX) -> "NORTH_SOUTH"
                    kotlin.math.abs(b.bounds.maxY - a.bounds.minY) <= 1e-6 &&
                        minOf(a.bounds.maxX, b.bounds.maxX) > maxOf(a.bounds.minX, b.bounds.minX) -> "SOUTH_NORTH"
                    else -> null
                }
                results.values.sortedBy { it.region }.forEach { result ->
                    result.lakeShorelines.toSortedMap().forEach { (lakeId, shoreline) ->
                        val neighbors = results.values.filter { other -> other.region != result.region &&
                            sharedBoundary(result, other) != null && other.lakeShorelines.containsKey(lakeId) }
                        if (neighbors.isEmpty()) {
                            val adjacentLakeFragmentExists = lakeFragmentRegionsById[lakeId].orEmpty().any { neighborId ->
                                neighborId != result.region && partition.ownership.bounds.any { bounds ->
                                    bounds.id == neighborId && sharedBoundary(result, results[neighborId] ?: return@any false) != null
                                }
                            }
                            lakeBoundaryRows += listOf(seed, transferId, lakeId, result.region,
                                "", "", shoreline.waterSurfaceElevationM, "", "", "", "",
                                if (adjacentLakeFragmentExists) "NOT_CHECKED_NEIGHBOR_NOT_GENERATED"
                                else "PASS_NO_ADJACENT_LAKE_FRAGMENT")
                            .joinToString(",") { csv(it.toString()) }
                        }
                        neighbors.forEach { neighbor ->
                            val other = neighbor.lakeShorelines.getValue(lakeId)
                            val delta = kotlin.math.abs(shoreline.waterSurfaceElevationM - other.waterSurfaceElevationM)
                            val join = RegionalLakeBoundaryValidator.validate(result.bounds, shoreline,
                                neighbor.bounds, other, result.width, result.height, result.cellSizeM.toDouble(), refinement = 4)
                            lakeBoundaryRows += listOf(seed, transferId, lakeId, result.region, neighbor.region,
                                sharedBoundary(result, neighbor), shoreline.waterSurfaceElevationM,
                                other.waterSurfaceElevationM, delta, join.sharedEdgeWetCellOverlapCount,
                                join.sharedEdgeWetCellSymmetricDifferenceCount,
                                when {
                                    !join.valid -> "FAIL_SHARED_BOUNDARY_GEOMETRY:${join.issues.joinToString("|")}"
                                    delta > 1e-9 -> "FAIL_SURFACE_DISCONTINUITY"
                                    else -> "PASS_IDENTITY_SURFACE_AND_CANONICAL_GRID_EDGE"
                                })
                                .joinToString(",") { csv(it.toString()) }
                        }
                    }
                }
                crossingPorts.forEach { port ->
                    val upstream = results[port.sourceRegion] ?: return@forEach
                    val downstream = results[port.destinationRegion] ?: return@forEach
                    val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                    fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
                        val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
                        val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
                        val x0 = gx.toInt(); val y0 = gy.toInt(); val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
                        val fx = gx - x0; val fy = gy - y0
                        val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
                        val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
                        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
                    }
                    fun profile(result: RegionalTerrainResult, portCell: Int, values: DoubleArray): String {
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
                    val sharedElevation = upstream.sharedBoundaryElevationByCrossing[port.crossingId]
                    val upConditioned = sharedElevation ?: sample(upstream, upstream.conditionedElevationM, port.xM, port.yM)
                    val downConditioned = downstream.sharedBoundaryElevationByCrossing[port.crossingId]
                        ?: sample(downstream, downstream.conditionedElevationM, port.xM, port.yM)
                    val delta = kotlin.math.abs(upConditioned - downConditioned)
                    val upCenter = sample(upstream, upstream.conditionedElevationM,
                        upstream.bounds.minX + (upPort.adjacentChildCell % upstream.width + .5) * upstream.cellSizeM,
                        upstream.bounds.minY + (upPort.adjacentChildCell / upstream.width + .5) * upstream.cellSizeM)
                    val downEntry = downstream.typedAdaptiveConnectorRoutes.firstOrNull { it.crossingId == port.crossingId }
                        ?.vertices?.firstOrNull()?.conditionedElevationM ?: sample(downstream, downstream.conditionedElevationM,
                        downstream.bounds.minX + (downPort.routingEntryChildCell % downstream.width + .5) * downstream.cellSizeM,
                        downstream.bounds.minY + (downPort.routingEntryChildCell / downstream.width + .5) * downstream.cellSizeM)
                    fun geometryValid(result: RegionalTerrainResult, sidePort: RegionalPhysicalBoundaryPort): Boolean {
                        val inside = port.xM >= result.bounds.minX && port.xM <= result.bounds.maxX &&
                            port.yM >= result.bounds.minY && port.yM <= result.bounds.maxY &&
                            sidePort.adjacentChildCell in 0 until result.width * result.height
                        val finePathValid = sidePort.adaptiveConnectorPath.all { cell ->
                            result.adaptiveRefinementPatches.any { patch -> patch.nodes.any { it.id == cell } } ||
                                result.typedAdaptiveConnectorRoutes.any { route -> route.vertices.any { it.id == cell } }
                        }
                        return inside && finePathValid && sidePort.crossingX_M == port.xM && sidePort.crossingY_M == port.yM
                    }
                    val geometry = if (geometryValid(upstream, upPort) && geometryValid(downstream, downPort)) "PASS" else "FAIL"
                    val status = if (upstream.status == "PASS" && downstream.status == "PASS" &&
                        sharedElevation != null && upCenter + 1e-9 >= sharedElevation &&
                        downEntry <= sharedElevation + 1e-9 && delta <= .01 &&
                        kotlin.math.abs(sharedElevation - upOriginal) <= 100.0 &&
                        kotlin.math.abs(sharedElevation - downOriginal) <= 100.0 && geometry == "PASS") "PASS" else "FAIL"
                    crossElevationRows += listOf(seed, transferId, port.crossingId, port.xM, port.yM,
                        port.sourceRegion, port.destinationRegion, upOriginal, downOriginal, upConditioned, downConditioned,
                        profile(upstream, upPort.adjacentChildCell, upstream.conditionedElevationM),
                        profile(downstream, downPort.adjacentChildCell, downstream.conditionedElevationM), delta,
                        "UPSTREAM_TO_DOWNSTREAM", upConditioned - upOriginal, downConditioned - downOriginal,
                        geometry, status).joinToString(",") { csv(it.toString()) }
                }
                val originalParent = DoubleArray(world.size * world.size) { i ->
                    world.fields.height[i / world.size][i % world.size] * 3500.0
                }
                val conditionedParent = world.hydrology.filledHeight.map { it.toDouble() * 3500.0 }.toDoubleArray()
                results.keys.sorted().forEach { region ->
                    val result = results.getValue(region)
                    val regionalContract = partition.contract(region, graph, originalParent, conditionedParent, inventory)
                    val role = when {
                        region !in originalRegions -> "AUXILIARY"
                        region == transfer.fromRegion -> "SOURCE_OWNERSHIP"
                        region == transfer.toRegion -> "DESTINATION_OWNERSHIP"
                        else -> "TRANSIT"
                    }
                    val inventoryByCell = inventory.associateBy { it.cell }
                    val resolvedLedger = result.resolvedWaterLedger
                    resolvedWaterLedgerRows += listOf(seed, transferId, region,
                        resolvedLedger?.landPrecipitationM3PerYear ?: "",
                        resolvedLedger?.lakePrecipitationM3PerYear ?: "",
                        resolvedLedger?.landLossesM3PerYear ?: "",
                        resolvedLedger?.lakeLossesM3PerYear ?: "",
                        resolvedLedger?.physicalBoundaryInflowM3PerYear ?: "",
                        resolvedLedger?.transitInflowM3PerYear ?: "",
                        resolvedLedger?.lakeSpillwayInflowM3PerYear ?: "",
                        resolvedLedger?.lakeAccountingInflowM3PerYear ?: "",
                        resolvedLedger?.physicalBoundaryOutflowM3PerYear ?: "",
                        resolvedLedger?.transitOutflowM3PerYear ?: "",
                        resolvedLedger?.lakeAccountingOutflowM3PerYear ?: "",
                        resolvedLedger?.terminalDischargeM3PerYear ?: "",
                        resolvedLedger?.residualM3PerYear ?: "")
                        .joinToString(",") { csv(it.toString()) }
                    regionalContract.regionalLakes.toSortedMap().forEach { (lakeId, lake) ->
                        val lakeNode = "lake-node:$lakeId"
                        val authoritativeSources = graph.sources.filter { it.nodeId == lakeNode }
                        val authoritativeLosses = graph.losses.filter { it.nodeId == lakeNode }
                        val incoming = graph.edges.filter { it.to == lakeNode }
                        val outgoing = graph.edges.filter { it.from == lakeNode }
                        val lakeIn = incoming.sumOf { it.annualVolumeM3 }
                        val lakeOut = outgoing.sumOf { it.annualVolumeM3 }
                        val lakeP = authoritativeSources.sumOf { it.annualVolumeM3 }
                        val lakeLoss = authoritativeLosses.sumOf { it.annualVolumeM3 }
                        val lakeResidual = lakeIn + lakeP - lakeLoss - lakeOut
                        lakeLedgerRowsBySeedAndLake.putIfAbsent(seed to lakeId,
                            listOf(seed, lakeId, lake.authoritativeSurfaceElevationM, lakeP, lakeLoss, lakeIn, lakeOut,
                                0.0, lakeResidual, incoming.joinToString("|") { "${it.id}:${it.annualVolumeM3}" },
                                outgoing.joinToString("|") { "${it.id}:${it.annualVolumeM3}" },
                                "AUTHORITATIVE_GRAPH_TERMS_ONLY_REGIONAL_MEASUREMENT_INCOMPLETE")
                                .joinToString(",") { csv(it.toString()) })
                        val floodedArea = lake.parentCellFloodedFractions.entries.sumOf { (cell, fraction) ->
                            (inventoryByCell[cell]?.physicalAreaM2 ?: 0.0) * fraction
                        }
                        val accountingIn = lake.importedLakeInflows.sumOf { it.annualVolumeM3 }
                        val accountingOut = lake.lakeAccountingTransfers.filter { it.fromRegion == region }.sumOf { it.annualVolumeM3 }
                        val physicalIn = lake.physicalInflowCrossings.sumOf { it.annualVolumeM3 }
                        val physicalOut = lake.physicalOutflowCrossings.sumOf { it.annualVolumeM3 }
                        val measuredLakeInflow = result.lakeInflowByLakeM3PerYear[lakeId] ?: 0.0
                        val directlyRoutedOutflow = result.lakeSpillwayOutflowM3PerYear[lakeId]
                        // When the lake's authoritative spillway is owned by another region,
                        // reconstruct this fragment's actual discharge from measured routed
                        // inflow, local lake P−loss, accounting inflow/outflow and physical
                        // crossings. This is a source balance, not the authoritative expected
                        // edge volume copied into a measurement column.
                        val reconstructedFragmentOutflow = measuredLakeInflow + lake.lakePrecipitationM3PerYear -
                            lake.lakeLossesM3PerYear + accountingIn - accountingOut - physicalOut
                        val hasLocalLakeTerms = measuredLakeInflow > 1.0 ||
                            lake.lakePrecipitationM3PerYear > 1.0 || lake.lakeLossesM3PerYear > 1.0 ||
                            accountingIn > 1.0 || accountingOut > 1.0 || physicalIn > 1.0 || physicalOut > 1.0
                        val measuredOutflow = if (hasLocalLakeTerms) directlyRoutedOutflow
                            ?: reconstructedFragmentOutflow.takeIf {
                                !lake.terminal && lake.outgoingLakeEdges.isNotEmpty() && it > 1.0
                            } else null
                        // The authoritative regional residual already includes graph inlet
                        // and spillway terms. Local routed-flow measurements below are an
                        // independent route check, so including them in this balance would
                        // count the same authoritative graph edge twice.
                        val measuredFragmentResidual = lake.accountingResidualM3PerYear + accountingIn - accountingOut
                        val regionalLakeGraphValid = result.regionalLakeGraph?.let { RegionalLakeGraphValidator.validate(it).valid } ?: false
                        lakeInflowRows += listOf(seed, transferId, region, lakeId, measuredLakeInflow,
                            "lake-node:$lakeId", lake.parentCellsRoutingToLake.size, regionalLakeGraphValid)
                            .joinToString(",") { csv(it.toString()) }
                        val authoritativeOutflow = lake.outgoingLakeEdges.sumOf { it.annualVolumeM3 }
                        val outletChild = result.lakeSpillwayOutletChildByLake[lakeId]
                        val spillwayEdgeValid = outletChild != null && result.regionalLakeGraph?.edges?.any { edge ->
                            edge.kind == RegionalLakeEdgeKind.SPILLWAY_OUTFLOW && edge.fromNode == "lake-node:$lakeId" &&
                                edge.toNode == "cell:$outletChild" && measuredOutflow != null &&
                                kotlin.math.abs(edge.annualVolumeM3PerYear - measuredOutflow) <= 1.0
                        } == true
                        val logicalCascadeEdges = lake.outgoingLakeEdges.filter { it.to.startsWith("lake-node:") }
                        val logicalCascadeValid = logicalCascadeEdges.isNotEmpty() && logicalCascadeEdges.all { authoritative ->
                            result.regionalLakeGraph?.edges?.any { regional ->
                                regional.id == authoritative.id && regional.kind == RegionalLakeEdgeKind.LAKE_CASCADE &&
                                    regional.fromNode == "lake-node:$lakeId" && regional.toNode == authoritative.to &&
                                    kotlin.math.abs(regional.annualVolumeM3PerYear - authoritative.annualVolumeM3) <= 1.0
                            } == true
                        }
                        val physicalCascadeHandoffValid = logicalCascadeEdges.isNotEmpty() &&
                            result.lakeSpillwayOutletNodeByLake[lakeId]?.startsWith("port:") == true &&
                            logicalCascadeEdges.all { authoritative ->
                                val portNode = result.lakeSpillwayOutletNodeByLake.getValue(lakeId)
                                val crossingId = portNode.removePrefix("port:")
                                val sourceEdge = result.regionalLakeGraph?.edges?.singleOrNull { edge ->
                                    edge.fromNode == "lake-node:$lakeId" && edge.toNode == portNode &&
                                        edge.kind == RegionalLakeEdgeKind.SPILLWAY_OUTFLOW
                                }
                                val destinationResult = results.values.firstOrNull { candidate ->
                                    candidate.physicalBoundaryPorts.any { it.crossingId == crossingId && it.direction == "IN" }
                                }
                                val targetEdge = destinationResult?.regionalLakeGraph?.edges?.singleOrNull { edge ->
                                    edge.fromNode == portNode && edge.kind == RegionalLakeEdgeKind.PHYSICAL_PORT
                                }
                                sourceEdge != null && targetEdge != null && destinationResult?.status == "PASS" &&
                                    kotlin.math.abs(sourceEdge.annualVolumeM3PerYear - authoritative.annualVolumeM3) <= 1.0 &&
                                    targetEdge.annualVolumeM3PerYear + 1.0 >= authoritative.annualVolumeM3 &&
                                    graphHasPathAcrossRegions(results.values,
                                        "${destinationResult.region}:${targetEdge.toNode}", authoritative.to)
                            }
                        val spatialOutlet = lake.outgoingLakeEdges.singleOrNull { edge ->
                            edge.to.startsWith("cell:") || edge.to.startsWith("ocean:") || edge.to.startsWith("boundary:")
                        }
                        val remoteOutletParent = spatialOutlet?.to?.substringAfter(':')?.toIntOrNull()
                        val remoteOutletRegion = remoteOutletParent?.takeIf { it in partition.ownership.byCell.indices }
                            ?.let(partition.ownership::owner)
                        val remoteOutletResult = remoteOutletRegion?.let(results::get)
                        val remoteOutletChild = remoteOutletParent?.let { remoteOutletResult?.parentCellToChild?.get(it) }
                        val remoteMeasuredOutflow = remoteOutletResult?.lakeSpillwayOutflowM3PerYear?.get(lakeId)
                        val remoteSpillwayEdgeValid = remoteOutletResult?.status == "PASS" && remoteOutletChild != null &&
                            remoteOutletResult.regionalLakeGraph?.edges?.any { edge ->
                                edge.kind == RegionalLakeEdgeKind.SPILLWAY_OUTFLOW && edge.fromNode == "lake-node:$lakeId" &&
                                    edge.toNode == "cell:$remoteOutletChild" && remoteMeasuredOutflow != null &&
                                    kotlin.math.abs(edge.annualVolumeM3PerYear - remoteMeasuredOutflow) <= 1.0
                            } == true && remoteMeasuredOutflow != null &&
                            kotlin.math.abs(remoteMeasuredOutflow - authoritativeOutflow) <= 1.0
                        val spillwayStatus = when {
                            lake.physicalParentCells.isEmpty() -> "NO_LOCAL_LAKE_FRAGMENT"
                            lake.terminal && lake.spillwayParentCells == null -> "PASS_TERMINAL_LAKE"
                            spillwayEdgeValid && measuredOutflow != null &&
                                kotlin.math.abs(measuredOutflow - authoritativeOutflow) <= 1.0 -> "PASS"
                            logicalCascadeValid -> "PASS_LOGICAL_LAKE_CASCADE"
                            physicalCascadeHandoffValid -> "PASS_CROSS_REGION_LAKE_CASCADE"
                            remoteSpillwayEdgeValid -> "PASS_REMOTE_OUTLET_REGION"
                            lake.spillwayDestinationParentCell?.let { partition.ownership.owner(it) != region } == true -> "OUTLET_NOT_LOCAL"
                            else -> "FAIL_SPILLWAY_ROUTE"
                        }
                        spillwayRows += listOf(seed, transferId, region, lakeId, lake.spillwayParentCells?.first ?: "",
                            lake.spillwayParentCells?.second ?: "", lake.spillwayDestinationParentCell ?: "",
                            outletChild ?: "", authoritativeOutflow, measuredOutflow ?: "", spillwayStatus,
                            spillwayEdgeValid, logicalCascadeValid, physicalCascadeHandoffValid, remoteSpillwayEdgeValid,
                            result.lakeSpillwayOutletNodeByLake[lakeId].orEmpty())
                            .joinToString(",") { csv(it.toString()) }
                        lakeConnectivityRows += listOf(seed, transferId, region, lakeId, lake.physicalParentCells.size,
                            "lake-node:$lakeId", measuredLakeInflow,
                            lake.outgoingLakeEdges.joinToString("|") { "${it.id}:${it.to}->${it.annualVolumeM3}" },
                            lake.upstreamLakeIds.sorted().joinToString("|"), lake.downstreamLakeIds.sorted().joinToString("|"),
                            when {
                                !regionalLakeGraphValid -> "INVALID_REGIONAL_LAKE_GRAPH"
                                lake.physicalParentCells.isEmpty() -> "NO_LOCAL_LAKE_FRAGMENT"
                                lake.terminal -> "TERMINAL_LAKE_VALID"
                                spillwayEdgeValid -> "SPILLWAY_ROUTE_VALID"
                                logicalCascadeValid -> "LOGICAL_LAKE_CASCADE_VALID"
                                physicalCascadeHandoffValid -> "CROSS_REGION_LAKE_CASCADE_VALID"
                                remoteSpillwayEdgeValid -> "REMOTE_SPILLWAY_ROUTE_VALID"
                                else -> "SPILLWAY_ROUTE_UNRESOLVED"
                            })
                            .joinToString(",") { csv(it.toString()) }
                        val spillway = lake.spillwayParentCells
                        val footprint = regionalContract.refinedLakeFootprints[lakeId]
                        if (footprint != null) {
                            lakeFootprintRows += listOf(seed, transferId, region, lakeId,
                                footprint.authoritativeFloodedAreaM2, footprint.refinedFloodedAreaM2,
                                footprint.absoluteAreaDiscrepancyM2, footprint.relativeAreaDiscrepancy,
                                footprint.connectedComponents, footprint.fractionalShorelineCellCount,
                                footprint.regionBoundaryIntersectionCount, footprint.geometryValid)
                                .joinToString(",") { csv(it.toString()) }
                            val shoreline = result.lakeShorelines[lakeId]
                            val measuredArea = shoreline?.floodedAreaM2
                            val areaDelta = measuredArea?.let { kotlin.math.abs(it - footprint.authoritativeFloodedAreaM2) }
                            val relativeAreaDelta = areaDelta?.div(footprint.authoritativeFloodedAreaM2.coerceAtLeast(1.0))
                            val shorelineValid = shoreline != null && shoreline.lakeId == lakeId &&
                                kotlin.math.abs(shoreline.waterSurfaceElevationM - lake.authoritativeSurfaceElevationM) <= 1e-9 &&
                                shoreline.candidateSubcellCount > 0 && shoreline.wetL1Cells.isNotEmpty() &&
                                shoreline.connectedComponents > 0 && shoreline.shorelineLengthM > 0.0 &&
                                shoreline.maximumWetTerrainM?.let { it <= lake.authoritativeSurfaceElevationM + 1e-9 } == true &&
                                shoreline.shorelineSegments.isNotEmpty() &&
                                shoreline.shorelineSegments.all { segment ->
                                    segment.x1M.isFinite() && segment.y1M.isFinite() && segment.x2M.isFinite() && segment.y2M.isFinite() &&
                                        segment.x1M in result.bounds.minX..result.bounds.maxX &&
                                        segment.x2M in result.bounds.minX..result.bounds.maxX &&
                                        segment.y1M in result.bounds.minY..result.bounds.maxY &&
                                        segment.y2M in result.bounds.minY..result.bounds.maxY
                                } && areaDelta != null && areaDelta <= shoreline.rasterizationAreaErrorBoundM2 + 1e-9
                            shorelineRows += listOf(seed, transferId, region, lakeId, shoreline != null,
                                result.lakeShorelines.keys.sorted().joinToString("|"),
                                footprint.authoritativeFloodedAreaM2, measuredArea ?: "", areaDelta ?: "", relativeAreaDelta ?: "",
                                shoreline?.rasterizationAreaErrorBoundM2 ?: "",
                                shoreline?.shorelineLengthM ?: "", shoreline?.connectedComponents ?: "",
                                footprint.fractionalShorelineCellCount, shoreline?.regionBoundaryIntersections ?: "",
                                shoreline?.shorelineSegments?.size ?: "", shoreline?.candidateSubcellCount ?: "",
                                shoreline?.minimumCandidateTerrainM ?: "", shoreline?.maximumCandidateTerrainM ?: "",
                                shoreline?.maximumWetTerrainM ?: "",
                                shoreline?.waterSurfaceElevationM ?: "",
                                if (shoreline == null) "NOT_GENERATED_REGION_FAILURE:${result.status}"
                                else if (shoreline.maximumWetTerrainM?.let { it > lake.authoritativeSurfaceElevationM + 1e-9 } == true)
                                    "FAIL_WET_TERRAIN_ABOVE_SURFACE"
                                else if (areaDelta != null && areaDelta > shoreline.rasterizationAreaErrorBoundM2 + 1e-9)
                                    "FAIL_AREA_TOLERANCE"
                                else if (shorelineValid) "PASS_WITH_RASTERIZATION_TOLERANCE" else "FAIL_SHORELINE_GEOMETRY")
                                .joinToString(",") { csv(it.toString()) }
                            shoreline?.shorelineSegments.orEmpty().forEach { segment ->
                                shorelineSegmentRows += listOf(seed, transferId, region, lakeId,
                                    segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                                    .joinToString(",") { csv(it.toString()) }
                            }
                            shoreline?.wetSubcellCoverage.orEmpty().forEach { (cell, coverage) ->
                                shorelineCoverageRows += listOf(seed, transferId, region, lakeId, cell, coverage)
                                    .joinToString(",") { csv(it.toString()) }
                                val bed = shoreline?.submergedBedElevationM?.get(cell) ?: Double.NaN
                                val correction = shoreline?.bedCorrectionBySubcellM?.get(cell) ?: 0.0
                                val originalBed = bed + correction
                                lakeConditioningRows += listOf(seed, transferId, region, lakeId, cell,
                                    shoreline?.waterSurfaceElevationM ?: Double.NaN, originalBed, bed, correction, coverage,
                                    shoreline?.maximumBedCorrectionM ?: Double.NaN).joinToString(",") { csv(it.toString()) }
                            }
                        }
                        val lakeRouteSourceCells = lake.parentCellsRoutingToLake.sorted()
                        val lakeRouteSources = lakeRouteSourceCells.mapNotNull(inventoryByCell::get)
                            .map(PhysicalWaterTermSplitter::split)
                        lakeContractRows += listOf(seed, transferId, region, role, result.status, result.message.orEmpty(), lakeId,
                            lake.authoritativeSurfaceElevationM, lake.terminal, spillway?.first ?: "", spillway?.second ?: "",
                            lake.spillwayDestinationParentCell ?: "", lake.parentCellFloodedFractions.size,
                            lake.accountingParentCells.size, floodedArea,
                            lake.lakePrecipitationM3PerYear, lake.lakeLossesM3PerYear, accountingIn,
                            lakeRouteSourceCells.joinToString("|"), lakeRouteSources.sumOf { it.landPrecipitationM3PerYear },
                            lakeRouteSources.sumOf { it.landLossesM3PerYear }, lakeRouteSources.sumOf { it.landNetRunoffM3PerYear },
                            lake.lakeAccountingTransfers.joinToString("|") { "${it.id}:${it.fromRegion}>${it.toRegion}:${it.annualVolumeM3}" },
                            lake.physicalInflowCrossings.joinToString("|") { "${it.id}:${it.fromCell}>${it.toCell}:${it.annualVolumeM3}" },
                            lake.physicalOutflowCrossings.joinToString("|") { "${it.id}:${it.fromCell}>${it.toCell}:${it.annualVolumeM3}" },
                            incoming.joinToString("|") { "${it.id}:${it.from}->${it.to}:${it.annualVolumeM3}" },
                            outgoing.joinToString("|") { "${it.id}:${it.from}->${it.to}:${it.annualVolumeM3}" },
                            lake.upstreamLakeIds.sorted().joinToString("|"), lake.downstreamLakeIds.sorted().joinToString("|"))
                            .joinToString(",") { csv(it.toString()) }
                        lakeFragmentRows += listOf(seed, transferId, region, lakeId, lake.physicalParentCells.size,
                            lake.parentCellFloodedFractions.size, lake.lakePrecipitationM3PerYear, lake.lakeLossesM3PerYear,
                            accountingIn, accountingOut, lake.accountingResidualM3PerYear,
                            measuredLakeInflow, measuredOutflow ?: "", measuredFragmentResidual,
                            physicalIn, physicalOut, lake.authoritativeSurfaceElevationM).joinToString(",") { csv(it.toString()) }
                        lake.accountingParentCells.sorted().forEach lakeCell@ { cell ->
                            val item = inventoryByCell[cell] ?: return@lakeCell
                            lakeProvenanceRows += listOf(seed, transferId, region, lakeId, cell, region,
                                item.floodedFraction, item.physicalAreaM2, item.lakePrecipitationM3PerYear,
                                item.lakeLossesM3PerYear, item.precipitationM3PerYear - item.lakePrecipitationM3PerYear,
                                item.lossesM3PerYear - item.lakeLossesM3PerYear).joinToString(",") { csv(it.toString()) }
                        }
                        lake.parentCellFloodedFractions.toSortedMap().forEach { (cell, fraction) ->
                            val child = result.parentCellToChild[cell]
                            val anchor = child?.let { result.routingAnchorByChild?.getOrNull(it) }
                            val physicalLakeChild = cell.takeIf { graph.floodedLakeByCell[it] == "lake-node:$lakeId" }
                                ?.let { result.parentCellToChild[it] }
                            val expectedTerminal = child?.let { result.expectedTerminalByChild?.getOrNull(it) }
                            lakeParentChildRows += listOf(seed, transferId, region, lakeId, cell,
                                partition.ownership.owner(cell), fraction, child ?: "", anchor ?: "", physicalLakeChild ?: "",
                                expectedTerminal ?: "", anchor?.let { result.logicalDestinationByAnchor[it] } ?: "",
                                graph.routingReceivers.getOrNull(cell) ?: -1)
                                .joinToString(",") { csv(it.toString()) }
                        }
                    }
                    regionalContract.regionalLakes.toSortedMap().forEach { (lakeId, lake) ->
                        lake.parentCellsRoutingToLake.sorted().forEach { parentCell ->
                            val next = graph.routingReceivers.getOrNull(parentCell)
                                ?: world.hydrology.downstream.getOrNull(parentCell) ?: -1
                            val child = result.parentCellToChild[parentCell]
                            val anchor = child?.let { result.routingAnchorByChild?.getOrNull(it) }
                            val terminal = child?.let { result.expectedTerminalByChild?.getOrNull(it) }
                            regionalRoutingContextRows += listOf(seed, transferId, region, "LAKE_SOURCE_PARENT", lakeId,
                                parentCell, next, next.takeIf { it in partition.ownership.byCell.indices }
                                    ?.let { partition.ownership.owner(it) } ?: "",
                                graph.floodedLakeByCell[next] ?: "", child ?: "", anchor ?: "", terminal ?: "",
                                anchor?.let { result.logicalDestinationByAnchor[it] } ?: "", "", "", "", "", "", "",
                                parentCell, next, next)
                                .joinToString(",") { csv(it.toString()) }
                        }
                    }
                    result.physicalBoundaryPorts.sortedBy { it.crossingId }.forEach { port ->
                        regionalRoutingContextRows += listOf(seed, transferId, region, "PHYSICAL_PORT", "", "", "", "", "",
                            "", "", "", "", port.crossingId, port.adjacentChildCell, port.routingEntryChildCell,
                            port.drainageDestinationChildCell, port.crossingX_M, port.crossingY_M,
                            port.annualVolumeM3PerYear, port.fromCell, port.toCell, "")
                            .joinToString(",") { csv(it.toString()) }
                    }
                    result.spatialFlowContract?.ports.orEmpty().sortedBy { it.crossingId }.forEach { port ->
                        regionalRoutingContextRows += listOf(seed, transferId, region, "AUTHORITATIVE_SPATIAL_PORT", "", "", "", "", "",
                            "", "", "", "", port.crossingId, "", "", "", port.xM, port.yM,
                            port.annualVolumeM3PerYear, port.parentFromCell, port.parentToCell,
                            port.parentDrainageDestination)
                            .joinToString(",") { csv(it.toString()) }
                    }
                    val flowIds = result.physicalBoundaryPorts.filter { it.transferId == transferId }
                    val expected = flowIds.maxOfOrNull { it.annualVolumeM3PerYear } ?: transfer.annualVolumeM3
                    val discrepancy = flowIds.mapNotNull { result.actualBoundaryFlowByPort[it.crossingId]?.let { actual -> kotlin.math.abs(actual - it.annualVolumeM3PerYear) } }.maxOrNull()
                    val routeHash = hashResult(result)
                    val adaptiveRoutes = result.typedAdaptiveConnectorRoutes.filter { it.crossingId.startsWith("$transferId#crossing:") }
                    val adaptiveVertices = adaptiveRoutes.sumOf { it.vertices.size }
                    val adaptivePath = adaptiveRoutes.joinToString("|") { route ->
                        "${route.crossingId}:" + route.vertices.joinToString(";") { "${it.id.coarseCell}/${it.id.level}/${it.id.subcell}" }
                    }
                    val adaptiveConditioning = adaptiveRoutes.flatMap { route ->
                        route.vertices.map { kotlin.math.abs(it.conditionedElevationM - it.originalElevationM) } +
                            kotlin.math.abs(route.crossingConditionedElevationM - route.crossingOriginalElevationM)
                    }.maxOrNull() ?: 0.0
                    val localSourceRoutes = result.typedAdaptiveConnectorRoutes
                        .filter { it.crossingId.startsWith("local-source:") }
                        .sortedBy { it.crossingId }
                    val localSourceRouteVolumes = localSourceRoutes.joinToString("|") {
                        "${it.crossingId}:${it.volumeM3PerYear}"
                    }
                    val localSourceRoutePaths = localSourceRoutes.joinToString("|") { route ->
                        "${route.crossingId}:" + route.vertices.joinToString(";") {
                            "${it.id.coarseCell}/${it.id.level}/${it.id.subcell}"
                        } + "->${route.terminalChildCell}"
                    }
                    val isolatedHash = isolatedRouteHashes.getValue(region)
                    val deterministic = routeHash == reverseRouteHashes.getValue(region) &&
                        routeHash == randomizedRouteHashes.getValue(region) && routeHash == isolatedHash
                    val maximumRaiseCell = result.conditionedElevationM.indices.maxByOrNull {
                        result.conditionedElevationM[it] - result.originalElevationM[it]
                    } ?: -1
                    fun ablationConditioning(useMandatory: Boolean, useAnchors: Boolean): Double? {
                        if (result.drainage.fillMaximumConditioningM <= 100.0 ||
                            result.routingAnchorByChild == null || result.expectedTerminalByChild == null) return null
                        val ablated = RegionalDrainageResolver.resolve(
                            width = result.width, height = result.height,
                            elevationM = result.originalElevationM,
                            localNetRunoffM3PerYear = result.localNetRunoffM3PerYear,
                            terminalCells = result.drainage.terminalCells,
                            mandatoryDownstream = if (useMandatory) result.mandatoryDownstream else emptyMap(),
                            importedFlowM3PerYear = result.importedBoundaryFlowByChild,
                            riverThresholdM3PerYear = 0.0,
                            toleranceM3PerYear = 1.0,
                            maxConditioningM = Double.MAX_VALUE,
                            routingAnchorByCell = result.routingAnchorByChild.takeIf { useAnchors },
                            expectedTerminalByCell = result.expectedTerminalByChild.takeIf { useAnchors })
                        return ablated.maximumConditioningM.takeIf { it > 0.0 && it.isFinite() }
                    }
                    val noMandatoryConditioning = ablationConditioning(useMandatory = false, useAnchors = true)
                    val noAnchorsConditioning = ablationConditioning(useMandatory = true, useAnchors = false)
                    val conditioningOrigin = when {
                        result.drainage.conditioningMode == "BOUNDED_MIXED_BREACH" -> "BOUNDED_MIXED_BREACH"
                        !result.drainage.maximumConditioningM.isFinite() || result.drainage.maximumConditioningM <= 100.0 -> "WITHIN_LIMIT"
                        maximumRaiseCell in result.transitPathCells -> "TRANSIT_EMBEDDED_ROUTE"
                        noMandatoryConditioning != null && noMandatoryConditioning <= 100.0 -> "MANDATORY_CORRIDORS_CAUSAL_IN_ABLATION"
                        noAnchorsConditioning != null && noAnchorsConditioning <= 100.0 -> "LOCAL_CATCHMENT_ANCHORS_CAUSAL_IN_ABLATION"
                        noMandatoryConditioning != null && noAnchorsConditioning != null -> "COMBINED_MANDATORY_AND_ANCHOR_EFFECTS; BOTH_ABLATIONS_REMAIN_OVER_LIMIT"
                        else -> "ORDINARY_PRIORITY_FLOOD_OR_UNRESOLVED_ABLATION"
                    }
                    if (region in originalRegions) {
                        rows += listOf(seed.toString(), transferId, region.toString(), role, result.status, expected.toString(),
                            discrepancy?.toString() ?: "", result.drainage.regionalResidualM3PerYear.toString(),
                            result.drainage.maximumConditioningM.toString(), result.drainage.conditioningMode,
                            result.drainage.fillMaximumConditioningM.toString(), result.drainage.breachMaximumConditioningM.toString(),
                            maximumRaiseCell.toString(), result.mandatoryConnectionCount.toString(),
                            result.transitPathCells.size.toString(),
                            adaptiveVertices.toString(), adaptivePath, adaptiveConditioning.toString(),
                            noMandatoryConditioning?.toString() ?: "NOT_COMPARABLE", noAnchorsConditioning?.toString() ?: "NOT_COMPARABLE",
                            conditioningOrigin, hashContract(regionalContract, projectionHash), routeHash,
                            deterministic.toString(), isolatedHash,
                            result.message.orEmpty(), localSourceRoutes.size.toString(), localSourceRouteVolumes,
                            localSourceRoutePaths).joinToString(",") { csv(it) }
                    }
                }
                writeStitchedMap(File(out, "seed-$seed-${transferId.replace(':', '-')}-stitched.png"), transfer, projected, results, 250)
            }
        }
        File(out, "transit-replay.csv").writeText(rows.joinToString("\n") + "\n")
        File(out, "cross-region-elevation.csv").writeText(crossElevationRows.joinToString("\n") + "\n")
        File(out, "lake-contracts.csv").writeText(lakeContractRows.joinToString("\n") + "\n")
        File(out, "regional-lake-fragment-ledger.csv").writeText(lakeFragmentRows.joinToString("\n") + "\n")
        File(out, "lake-source-provenance.csv").writeText(lakeProvenanceRows.joinToString("\n") + "\n")
        File(out, "lake-footprint-validation.csv").writeText(lakeFootprintRows.joinToString("\n") + "\n")
        File(out, "shoreline-geometry-validation.csv").writeText(shorelineRows.joinToString("\n") + "\n")
        File(out, "lake-boundary-validation.csv").writeText(lakeBoundaryRows.joinToString("\n") + "\n")
        shorelineSegmentRows.close()
        shorelineCoverageRows.close()
        lakeConditioningRows.close()
        File(out, "lake-auxiliary-regions.csv").writeText(auxiliaryRegionRows.joinToString("\n") + "\n")
        File(out, "lake-auxiliary-determinism.csv").writeText(auxiliaryDeterminismRows.joinToString("\n") + "\n")
        File(out, "lake-spillway-source-reconstruction.csv").writeText(spillwayReconstructionRows.joinToString("\n") + "\n")
        File(out, "lake-stitched-shoreline-segments.csv").writeText(stitchedShorelineRows.joinToString("\n") + "\n")
        File(out, "lake-stitched-geometry-validation.csv").writeText(stitchedGeometryRows.joinToString("\n") + "\n")
        File(out, "lake-inflow-validation.csv").writeText(lakeInflowRows.joinToString("\n") + "\n")
        File(out, "spillway-validation.csv").writeText(spillwayRows.joinToString("\n") + "\n")
        File(out, "lake-connectivity.csv").writeText(lakeConnectivityRows.joinToString("\n") + "\n")
        File(out, "lake-parent-l1-destinations.csv").writeText(lakeParentChildRows.joinToString("\n") + "\n")
        File(out, "regional-routing-context.csv").writeText(regionalRoutingContextRows.joinToString("\n") + "\n")
        File(out, "regional-water-ledger.csv").writeText(resolvedWaterLedgerRows.joinToString("\n") + "\n")
        File(out, "lake-water-ledger.csv").writeText(listOf(
            "seed,lake_id,surface_elevation_m,lake_precipitation_m3_y,lake_losses_m3_y,authoritative_graph_inflow_m3_y,authoritative_graph_outflow_m3_y,storage_change_m3_y,authoritative_graph_balance_residual_m3_y,incoming_edges,outgoing_edges,measurement_status",
            *lakeLedgerRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.toTypedArray()
        ).joinToString("\n") + "\n")
        File(out, "README.md").writeText("""# Phase 3A.3 replay export

This replay evaluates the selected Phase 3A.2d transfer set at 16 km / 250 m with the existing terrain detail configuration. `transit-replay.csv` and `failure-inventory.csv` retain the original transfer rows; `lake-auxiliary-regions.csv` reports additional regions generated for lake footprints and authoritative lake graph edges separately. Ownership transfers remain accounting edges; physical ports come from ordered spatial crossings. `contract_hash` covers canonical hydrology/spatial contracts, while `route_hash` covers routing, source allocation, conditioned elevation, resolved flow, connectors, and lake contracts. Both original and auxiliary generation orders are checked in their determinism CSVs.

`lake-boundary-validation.csv` reports authoritative identity/surface and canonical edge-grid comparisons. `lake-stitched-geometry-validation.csv` and `lake-stitched-shoreline-segments.csv` describe contours reconstructed from the union of generated regional fine masks. Stitched PNGs include original and conditioned terrain, conditioning differences, authoritative parent and refined lake footprints, adaptive patches, effective flow, bed corrections, and lake inflow/spillway locations. Per-cell CSVs retain terrain, flow, and lake fractions.

Lake balances remain incomplete where actual regional inflow/outflow routes are unavailable. A passing original transfer row does not qualify every auxiliary region or the full lake catchment. Spillway, regional lake fragment, and auxiliary-region failures must be treated as acceptance blockers, not as diagnostic-only PASS. Replay elapsed time and peak memory are not instrumented.
""")
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private data class StitchedLakeShoreline(
        val segments: List<RegionalShorelineSegment>,
        val wetSubcellCount: Int,
        val connectedComponents: Int,
        val openOutlineVertices: Int,
        val sourceFragments: Int
    )

    /** Unions the canonical world-coordinate fine wet-cell masks before extracting a regional-join contour. */
    private fun stitchLakeShoreline(
        results: List<RegionalTerrainResult>,
        lakeId: String
    ): StitchedLakeShoreline? {
        val fragments = results.mapNotNull { result -> result.lakeShorelines[lakeId]?.let { result to it } }
        if (fragments.isEmpty()) return null
        val wet = linkedSetOf<Pair<Int, Int>>()
        val fineCellSize = fragments.first().first.cellSizeM / 4.0
        fragments.forEach { (result, geometry) ->
            val localFineWidth = result.width * 4
            val originX = kotlin.math.round(result.bounds.minX / fineCellSize).toInt()
            val originY = kotlin.math.round(result.bounds.minY / fineCellSize).toInt()
            geometry.wetL1Cells.forEach { cell ->
                wet += (originX + cell % localFineWidth) to (originY + cell / localFineWidth)
            }
        }
        val directions = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
        val segments = mutableListOf<RegionalShorelineSegment>()
        wet.sortedWith(compareBy<Pair<Int, Int>>({ it.second }, { it.first })).forEach { (x, y) ->
            val x0 = x * fineCellSize; val x1 = x0 + fineCellSize
            val y0 = y * fineCellSize; val y1 = y0 + fineCellSize
            if ((x to (y - 1)) !in wet) segments += RegionalShorelineSegment(x0, y0, x1, y0)
            if (((x + 1) to y) !in wet) segments += RegionalShorelineSegment(x1, y0, x1, y1)
            if ((x to (y + 1)) !in wet) segments += RegionalShorelineSegment(x1, y1, x0, y1)
            if (((x - 1) to y) !in wet) segments += RegionalShorelineSegment(x0, y1, x0, y0)
        }
        val remaining = wet.toMutableSet()
        var components = 0
        while (remaining.isNotEmpty()) {
            components++
            val queue = ArrayDeque<Pair<Int, Int>>()
            queue += remaining.first().also(remaining::remove)
            while (queue.isNotEmpty()) {
                val (x, y) = queue.removeFirst()
                directions.map { (dx, dy) -> (x + dx) to (y + dy) }
                    .filter { remaining.remove(it) }.forEach(queue::addLast)
            }
        }
        val vertexDegree = linkedMapOf<Pair<Double, Double>, Int>()
        segments.forEach { segment ->
            val a = segment.x1M to segment.y1M; val b = segment.x2M to segment.y2M
            vertexDegree[a] = (vertexDegree[a] ?: 0) + 1
            vertexDegree[b] = (vertexDegree[b] ?: 0) + 1
        }
        return StitchedLakeShoreline(segments, wet.size, components,
            vertexDegree.values.count { it % 2 != 0 }, fragments.size)
    }

    private fun hashResult(result: RegionalTerrainResult): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun doubles(values: DoubleArray) = values.forEach { digest.update(java.nio.ByteBuffer.allocate(8).putLong(it.toBits()).array()) }
        result.drainage.downstream.forEach { digest.update(java.nio.ByteBuffer.allocate(4).putInt(it).array()) }
        doubles(result.precipitationM3PerYear); doubles(result.lossesM3PerYear); doubles(result.localNetRunoffM3PerYear)
        result.physicalSourceParentsByChild.toSortedMap().forEach { (cell, parents) ->
            digest.update("S|$cell|${parents.sorted().joinToString(",")}\n".toByteArray())
        }
        doubles(result.conditionedElevationM); doubles(result.drainage.accumulationM3PerYear)
        result.drainage.nodeResidualM3PerYear.forEach { digest.update(java.nio.ByteBuffer.allocate(8).putLong(it.toBits()).array()) }
        result.actualBoundaryFlowByPort.toSortedMap().forEach { (id, flow) -> digest.update("FA|$id|${flow.toBits()}\n".toByteArray()) }
        result.expectedBoundaryFlowByPort.toSortedMap().forEach { (id, flow) -> digest.update("FE|$id|${flow.toBits()}\n".toByteArray()) }
        result.drainage.terminalCells.sorted().forEach { digest.update("T|$it\n".toByteArray()) }
        result.drainage.riverCells.sorted().forEach { digest.update("V|$it\n".toByteArray()) }
        result.physicalBoundaryPorts.sortedWith(compareBy({ it.crossingId }, { it.direction })).forEach { p ->
            digest.update("P|${p.crossingId}|${p.crossingSequenceIndex}|${p.crossingX_M.toBits()}|${p.crossingY_M.toBits()}|${p.direction}|${p.annualVolumeM3PerYear.toBits()}\n".toByteArray())
        }
        result.transitPathCells.sorted().forEach { digest.update("TP|$it\n".toByteArray()) }
        result.typedAdaptiveConnectorRoutes.sortedBy { it.crossingId }.forEach { route ->
            digest.update("AC|${route.crossingId}|${route.terminalChildCell}|${route.volumeM3PerYear.toBits()}|${route.crossingConditionedElevationM.toBits()}\n".toByteArray())
            route.vertices.forEach { v -> digest.update("AV|${v.id}|${v.xM.toBits()}|${v.yM.toBits()}|${v.originalElevationM.toBits()}|${v.conditionedElevationM.toBits()}\n".toByteArray()) }
        }
        result.sharedBoundaryElevationByCrossing.toSortedMap().forEach { (id, elevation) ->
            digest.update("SH|$id|${elevation.toBits()}\n".toByteArray())
        }
        result.logicalDestinationByAnchor.toSortedMap().forEach { (anchor, destination) ->
            digest.update("LD|$anchor|$destination\n".toByteArray())
        }
        result.lakeShorelines.toSortedMap().forEach { (lakeId, geometry) ->
            digest.update("LS|$lakeId|${geometry.waterSurfaceElevationM.toBits()}|${geometry.floodedAreaM2.toBits()}|${geometry.shorelineLengthM.toBits()}|${geometry.connectedComponents}\n".toByteArray())
            geometry.wetL1Cells.sorted().forEach { digest.update("LW|$lakeId|$it\n".toByteArray()) }
            geometry.shorelineSegments.forEach { segment ->
                digest.update("LE|$lakeId|${segment.x1M.toBits()}|${segment.y1M.toBits()}|${segment.x2M.toBits()}|${segment.y2M.toBits()}\n".toByteArray())
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hashContract(contract: RegionalHydrologyContract, spatialHash: String): String {
        val payload = buildString {
            append("$spatialHash|${contract.region}|${contract.seed}|${contract.generatorVersion}|${contract.authoritativeGraphIdentity}|")
            append("${contract.localPhysicalSourceBudgetM3.toBits()}|${contract.localNetRunoffBudgetM3PerYear.toBits()}\n")
            contract.physicalBoundaryConstraints.sortedBy { it.id }.forEach { t ->
                append("X|${t.id}|${t.fromCell}|${t.toCell}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}|${t.crossingX_M.toBits()}|${t.crossingY_M.toBits()}|")
                t.crossings.forEachIndexed { i, c -> append("$i:${c.fromRegion}>${c.toRegion}@${c.crossingX_M.toBits()},${c.crossingY_M.toBits()};") }
                append("\n")
            }
            contract.parentCellIds.sorted().forEach { cell ->
                append("C|$cell|${contract.parentOwnership[cell]}|${contract.originalParentElevationsM[cell]?.toBits()}|")
                append("${contract.conditionedParentElevationsM[cell]?.toBits()}|${contract.internalEffectiveDrainageTopology[cell]}|")
                append("${contract.authoritativeLakeDestinationByParentCell[cell]}|")
                append("${contract.parentDrainageDestinations[cell]}\n")
            }
            contract.physicalTermsByParentCell.sortedBy { it.parentCell }.forEach { t ->
                append("S|${t.parentCell}|${t.precipitationM3PerYear.toBits()}|${t.lossesM3PerYear.toBits()}|${t.netRunoffM3PerYear.toBits()}|")
                append("${t.floodedFraction.toBits()}|${t.lakeId}|${t.landPrecipitationM3PerYear.toBits()}|")
                append("${t.landLossesM3PerYear.toBits()}|${t.lakePrecipitationM3PerYear.toBits()}|${t.lakeLossesM3PerYear.toBits()}\n")
            }
            contract.authoritativeLakeSurfaceElevationM.toSortedMap().forEach { (lake, elevation) -> append("L|$lake|${elevation.toBits()}\n") }
            contract.spillwayGeometry.toSortedMap().forEach { (lake, edge) -> append("W|$lake|${edge.first}|${edge.second}\n") }
            contract.accountingOnlyTransfers.sortedBy { it.id }.forEach { t -> append("A|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n") }
            contract.regionalLakes.toSortedMap().forEach { (id, lake) ->
                append("RL|$id|${lake.authoritativeSurfaceElevationM.toBits()}|${lake.lakePrecipitationM3PerYear.toBits()}|")
                append("${lake.lakeLossesM3PerYear.toBits()}|${lake.accountingResidualM3PerYear.toBits()}|")
                append("${lake.terminal}|${lake.spillwayParentCells}|${lake.spillwayDestinationParentCell}\n")
                lake.parentCellFloodedFractions.toSortedMap().forEach { (cell, fraction) -> append("RF|$cell|${fraction.toBits()}\n") }
                lake.physicalParentCells.sorted().forEach { cell -> append("RP|$cell|${lake.parentCellOwnership[cell]}\n") }
                lake.accountingParentCells.sorted().forEach { cell -> append("RAC|$cell\n") }
                lake.parentCellsRoutingToLake.sorted().forEach { cell -> append("RROUTE|$cell\n") }
                lake.importedLakeInflows.sortedBy { it.id }.forEach { t -> append("RI|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n") }
                lake.lakeAccountingTransfers.sortedBy { it.id }.forEach { t -> append("RA|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n") }
                lake.physicalInflowCrossings.sortedBy { it.id }.forEach { t -> append("RCI|${t.id}|${t.fromCell}|${t.toCell}|${t.annualVolumeM3.toBits()}\n") }
                lake.physicalOutflowCrossings.sortedBy { it.id }.forEach { t -> append("RCO|${t.id}|${t.fromCell}|${t.toCell}|${t.annualVolumeM3.toBits()}\n") }
                lake.incomingLakeEdges.sortedBy { it.id }.forEach { e -> append("REI|${e.id}|${e.from}|${e.to}|${e.annualVolumeM3.toBits()}|${e.type}\n") }
                lake.outgoingLakeEdges.sortedBy { it.id }.forEach { e -> append("REO|${e.id}|${e.from}|${e.to}|${e.annualVolumeM3.toBits()}|${e.type}\n") }
                lake.upstreamLakeIds.sorted().forEach { append("RU|$it\n") }
                lake.downstreamLakeIds.sorted().forEach { append("RD|$it\n") }
            }
            contract.refinedLakeFootprints.toSortedMap().forEach { (id, footprint) ->
                append("FP|$id|${footprint.authoritativeFloodedAreaM2.toBits()}|${footprint.refinedFloodedAreaM2.toBits()}|")
                append("${footprint.absoluteAreaDiscrepancyM2.toBits()}|${footprint.connectedComponents}|")
                append("${footprint.fractionalShorelineCellCount}|${footprint.regionBoundaryIntersectionCount}|${footprint.geometryValid}\n")
                footprint.authoritativeParentFractions.toSortedMap().forEach { (cell, fraction) -> append("FPA|$cell|${fraction.toBits()}\n") }
                footprint.parentCellOwnership.toSortedMap().forEach { (cell, owner) -> append("FPO|$cell|$owner\n") }
                footprint.floodedCoverageByL1Cell.toSortedMap().forEach { (cell, fraction) -> append("FPL1|$cell|${fraction.toBits()}\n") }
            }
        }
        return MessageDigest.getInstance("SHA-256").digest(payload.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun writeStitchedMap(
        file: File,
        transfer: PhysicalBoundaryTransfer,
        contracts: Map<RegionId, RegionalSpatialFlowContract>,
        results: Map<RegionId, RegionalTerrainResult>,
        cellSizeM: Int
    ) {
        val mapRegions = (contracts.keys + results.keys).toSet()
        val minX = mapRegions.minOf { it.x }; val minY = mapRegions.minOf { it.y }
        val maxX = mapRegions.maxOf { it.x }; val maxY = mapRegions.maxOf { it.y }
        val cell = cellSizeM
        val width = contracts.keys.maxOf { region -> results[region]?.width ?: 64 }
        val height = contracts.keys.maxOf { region -> results[region]?.height ?: 64 }
        val image = BufferedImage((maxX - minX + 1) * width, (maxY - minY + 1) * height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.color = Color(248, 248, 244); g.fillRect(0, 0, image.width, image.height)
        g.stroke = BasicStroke(1f)
        val originByRegion = mapRegions.associateWith { region ->
            ((region.x - minX) * width) to ((maxY - region.y) * height)
        }
        results.forEach { (region, result) ->
            val (ox, oy) = originByRegion.getValue(region)
            g.color = Color(220, 224, 218); g.drawRect(ox, oy, width - 1, height - 1)
            if (result.drainage.downstream.size != result.width * result.height) return@forEach
            g.color = Color(48, 106, 180)
            for ((from, to) in result.mandatoryDownstream) {
                if (to < 0 || to !in result.drainage.downstream.indices) continue
                val x1 = ox + from % result.width; val y1 = oy + (height - 1 - from / result.width)
                val x2 = ox + to % result.width; val y2 = oy + (height - 1 - to / result.width)
                g.drawLine(x1, y1, x2, y2)
            }
        }
        // Draw each physical crossing across both adjacent regional port cells.
        contracts.values.flatMap { it.ports }.distinctBy { it.crossingId }.sortedBy { it.crossingSequenceIndex }.forEach { port ->
            val sourceResult = results[port.sourceRegion] ?: return@forEach
            val destinationResult = results[port.destinationRegion] ?: return@forEach
            val (sx, sy) = originByRegion.getValue(port.sourceRegion); val (dx, dy) = originByRegion.getValue(port.destinationRegion)
            fun xy(regionResult: RegionalTerrainResult, origin: Pair<Int, Int>): Pair<Int, Int> {
                val cx = port.xM.coerceIn(regionResult.bounds.minX + cellSizeM / 2.0, regionResult.bounds.maxX - cellSizeM / 2.0)
                val cy = port.yM.coerceIn(regionResult.bounds.minY + cellSizeM / 2.0, regionResult.bounds.maxY - cellSizeM / 2.0)
                val x = kotlin.math.round((cx - regionResult.bounds.minX) / cellSizeM - 0.5).toInt().coerceIn(0, regionResult.width - 1)
                val y = kotlin.math.round((cy - regionResult.bounds.minY) / cellSizeM - 0.5).toInt().coerceIn(0, regionResult.height - 1)
                return (origin.first + x) to (origin.second + height - 1 - y)
            }
            val s = xy(sourceResult, sx to sy)
            val d = xy(destinationResult, dx to dy)
            g.color = Color(220, 48, 40); g.stroke = BasicStroke(2f); g.drawLine(s.first, s.second, d.first, d.second)
        }
        g.dispose()
        ImageIO.write(image, "png", file)
        writeL1LayerArtifacts(file, results, minX, minY, maxX, maxY, width, height)
    }

    /** Canonical stitched rasters and per-cell values for later terrain/gameplay consumers. */
    private fun writeL1LayerArtifacts(
        file: File,
        results: Map<RegionId, RegionalTerrainResult>,
        minRegionX: Int,
        minRegionY: Int,
        maxRegionX: Int,
        maxRegionY: Int,
        tileWidth: Int,
        tileHeight: Int
    ) {
        val stitchedWidth = (maxRegionX - minRegionX + 1) * tileWidth
        val stitchedHeight = (maxRegionY - minRegionY + 1) * tileHeight
        val regions = results.keys.sorted()
        val minTerrain = regions.minOf { r -> results.getValue(r).originalElevationM.minOrNull() ?: 0.0 }
        val maxTerrain = regions.maxOf { r -> results.getValue(r).originalElevationM.maxOrNull() ?: 1.0 }
        val minConditioned = regions.minOf { r -> results.getValue(r).conditionedElevationM.minOrNull() ?: 0.0 }
        val maxConditioned = regions.maxOf { r -> results.getValue(r).conditionedElevationM.maxOrNull() ?: 1.0 }
        val maxDelta = regions.maxOf { r -> results.getValue(r).conditionedElevationM.indices.maxOfOrNull { i ->
            kotlin.math.abs(results.getValue(r).conditionedElevationM[i] - results.getValue(r).originalElevationM[i])
        } ?: 0.0 }.coerceAtLeast(1e-9)
        val maxFlowLog = regions.maxOf { r -> results.getValue(r).drainage.accumulationM3PerYear.maxOrNull()
            ?.let { kotlin.math.ln1p(it) } ?: 0.0 }.coerceAtLeast(1e-9)
        val lakeIds = regions.flatMap { results.getValue(it).refinedLakeFootprints.keys }.distinct().sorted()
        val lakeColor = lakeIds.mapIndexed { index, id -> id to Color.getHSBColor(index.toFloat() / lakeIds.size.coerceAtLeast(1), .8f, .9f) }.toMap()
        val original = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val conditioned = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val conditioning = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val lakes = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val parentLakes = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val adaptivePatches = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val riverFlow = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val bedCorrection = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        val lakeRouting = BufferedImage(stitchedWidth, stitchedHeight, BufferedImage.TYPE_INT_RGB)
        listOf(parentLakes, adaptivePatches).forEach { layer ->
            for (y in 0 until stitchedHeight) for (x in 0 until stitchedWidth) layer.setRGB(x, y, Color.WHITE.rgb)
        }
        val csv = StringBuilder("region,l1_cell,x_m,y_m,original_terrain_m,conditioned_hydrology_m,conditioning_delta_m,downstream_cell,accumulated_flow_m3_y,river_cell,lake_id_area_fractions\n")
        regions.forEach { region ->
            val result = results.getValue(region)
            val ox = (region.x - minRegionX) * tileWidth
            val oy = (maxRegionY - region.y) * tileHeight
            val lakeFractionAtCell = linkedMapOf<Int, MutableList<Pair<String, Double>>>()
            result.refinedLakeFootprints.toSortedMap().forEach { (id, footprint) ->
                footprint.floodedCoverageByL1Cell.forEach { (cell, fraction) ->
                    lakeFractionAtCell.getOrPut(cell) { mutableListOf() } += id to fraction
                }
                val parentSpacingM = 350_000.0 / 174.0
                footprint.authoritativeParentFractions.forEach { (parent, fraction) ->
                    val px0 = kotlin.math.floor((parent % 175 * parentSpacingM - result.bounds.minX) / result.cellSizeM).toInt()
                    val px1 = kotlin.math.ceil(((parent % 175 + 1) * parentSpacingM - result.bounds.minX) / result.cellSizeM).toInt()
                    val py0 = kotlin.math.floor((parent / 175 * parentSpacingM - result.bounds.minY) / result.cellSizeM).toInt()
                    val py1 = kotlin.math.ceil(((parent / 175 + 1) * parentSpacingM - result.bounds.minY) / result.cellSizeM).toInt()
                    val color = lakeColor.getValue(id)
                    for (ly in py0 until py1) for (lx in px0 until px1) {
                        if (lx !in 0 until result.width || ly !in 0 until result.height) continue
                        val px = ox + lx
                        val py = oy + tileHeight - 1 - ly
                        val old = Color(parentLakes.getRGB(px, py))
                        parentLakes.setRGB(px, py, Color(
                            (old.red * (1.0 - fraction) + color.red * fraction).toInt(),
                            (old.green * (1.0 - fraction) + color.green * fraction).toInt(),
                            (old.blue * (1.0 - fraction) + color.blue * fraction).toInt()).rgb)
                    }
                }
            }
            val correctionByCoarseCell = DoubleArray(result.width * result.height)
            result.lakeShorelines.values.forEach { shoreline ->
                shoreline.bedCorrectionBySubcellM.forEach { (fineCell, correction) ->
                    val fineWidth = result.width * 4
                    val coarse = (fineCell / fineWidth / 4) * result.width + (fineCell % fineWidth / 4)
                    correctionByCoarseCell[coarse] = maxOf(correctionByCoarseCell[coarse], correction)
                }
            }
            for (cell in 0 until result.width * result.height) {
                val x = cell % result.width
                val y = cell / result.width
                val px = ox + x
                val py = oy + tileHeight - 1 - y
                val elev = result.originalElevationM[cell]
                val cond = result.conditionedElevationM[cell]
                val delta = cond - elev
                val flow = result.drainage.accumulationM3PerYear[cell].coerceAtLeast(0.0)
                original.setRGB(px, py, grayscale((elev - minTerrain) / (maxTerrain - minTerrain).coerceAtLeast(1e-9)))
                conditioned.setRGB(px, py, grayscale((cond - minConditioned) / (maxConditioned - minConditioned).coerceAtLeast(1e-9)))
                val dn = (delta / maxDelta).coerceIn(-1.0, 1.0)
                conditioning.setRGB(px, py, Color((255 * dn.coerceAtLeast(0.0)).toInt(), 0,
                    (255 * -dn.coerceAtMost(0.0)).toInt()).rgb)
                val lakeParts = lakeFractionAtCell[cell].orEmpty()
                if (lakeParts.isEmpty()) lakes.setRGB(px, py, Color.WHITE.rgb) else {
                    val (id, fraction) = lakeParts.maxBy { it.second }
                    val color = lakeColor.getValue(id)
                    lakes.setRGB(px, py, Color((color.red * fraction).toInt(), (color.green * fraction).toInt(),
                        (color.blue * fraction).toInt()).rgb)
                }
                val flowIntensity = (255.0 * (kotlin.math.ln1p(flow) / maxFlowLog).coerceIn(0.0, 1.0)).toInt()
                riverFlow.setRGB(px, py, if (flow > 0.0) Color(0, flowIntensity / 2, flowIntensity).rgb else Color.WHITE.rgb)
                val corr = correctionByCoarseCell[cell]
                bedCorrection.setRGB(px, py, if (corr > 0.0) Color(255, (255.0 * (1.0 - (corr / 100.0).coerceIn(0.0, 1.0))).toInt(), 0).rgb else Color.WHITE.rgb)
                val parts = lakeParts.sortedBy { it.first }.joinToString("|") { "${it.first}:${it.second}" }
                csv.append("\"$region\",$cell,${result.bounds.minX + (x + .5) * result.cellSizeM},${result.bounds.minY + (y + .5) * result.cellSizeM},")
                    .append("$elev,$cond,$delta,${result.drainage.downstream[cell]},$flow,${cell in result.drainage.riverCells},\"$parts\"\n")
            }
            result.adaptiveRefinementPatches.forEach { patch ->
                patch.nodes.forEach { node ->
                    val px = ox + kotlin.math.floor((node.xM - result.bounds.minX) / result.cellSizeM).toInt()
                    val py = oy + tileHeight - 1 - kotlin.math.floor((node.yM - result.bounds.minY) / result.cellSizeM).toInt()
                    if (px in 0 until stitchedWidth && py in 0 until stitchedHeight) adaptivePatches.setRGB(px, py, Color(154, 74, 190).rgb)
                }
            }
        }
        val routingGraphics = lakeRouting.createGraphics()
        routingGraphics.drawImage(lakes, 0, 0, null)
        regions.forEach { region ->
            val result = results.getValue(region)
            val ox = (region.x - minRegionX) * tileWidth
            val oy = (maxRegionY - region.y) * tileHeight
            result.lakeInflowByTerminalCellM3PerYear.keys.forEach { cell ->
                val px = ox + cell % result.width
                val py = oy + tileHeight - 1 - cell / result.width
                routingGraphics.color = Color(20, 170, 50)
                routingGraphics.fillOval(px - 2, py - 2, 5, 5)
            }
            result.lakeSpillwayOutletChildByLake.values.forEach { cell ->
                val px = ox + cell % result.width
                val py = oy + tileHeight - 1 - cell / result.width
                routingGraphics.color = Color(220, 40, 35)
                routingGraphics.fillRect(px - 2, py - 2, 5, 5)
            }
        }
        routingGraphics.dispose()
        val stem = file.nameWithoutExtension
        fun save(layer: BufferedImage, suffix: String) = ImageIO.write(layer, "png", File(file.parentFile, "$stem-$suffix.png"))
        save(original, "original-l1-terrain")
        save(conditioned, "conditioned-l1-hydrology")
        save(conditioning, "conditioning-difference")
        save(lakes, "refined-lake-footprint")
        save(parentLakes, "authoritative-parent-lake-footprint")
        save(adaptivePatches, "adaptive-refinement-patches")
        save(riverFlow, "effective-flow")
        save(bedCorrection, "lake-bed-correction")
        save(lakeRouting, "lake-inflow-spillway-routes")
        File(file.parentFile, "$stem-l1-terrain-and-flow.csv").writeText(csv.toString())
    }

    private fun grayscale(value: Double): Int {
        val channel = (value.coerceIn(0.0, 1.0) * 255.0).toInt()
        return Color(channel, channel, channel).rgb
    }
}
