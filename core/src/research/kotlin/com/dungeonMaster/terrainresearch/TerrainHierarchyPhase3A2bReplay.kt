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
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import javax.imageio.ImageIO

internal fun canonicalLakeCascadeIdentity(
    edgeId: String,
    downstreamLakeId: String?,
    graphEdgeIdCount: Int,
    destinationNodeExists: Boolean
): String? = downstreamLakeId?.takeIf {
    edgeId.isNotBlank() && graphEdgeIdCount == 1 && destinationNodeExists
}?.let { edgeId }

/** Bounded spatial-transit qualification and conflict replay. */
object TerrainHierarchyPhase3A2bReplay {
    private class CsvRowStream(file: File, header: String) : AutoCloseable {
        private val writer = if (file.name.endsWith(".csv.gz"))
            OutputStreamWriter(GZIPOutputStream(file.outputStream().buffered()), Charsets.UTF_8).buffered()
        else file.bufferedWriter()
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
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2b-transit")
        val gzipLargeCsv = java.lang.Boolean.getBoolean("terrain.research.csv.gz")
        fun streamedCsv(name: String) = File(out, name + if (gzipLargeCsv) ".gz" else "")
        val caseFilter = args.getOrNull(1)?.split(',')?.mapNotNull { value ->
            val (seed, id) = value.split(':', limit = 2).let { if (it.size == 2) it[0].toLongOrNull() to it[1] else null to null }
            if (seed == null || id == null) null else seed to "raster:$id"
        }?.toSet()
        val selectedCases = caseFilter?.let { wanted -> cases.filter { it in wanted } } ?: cases
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val rows = mutableListOf("seed,transfer_id,region,role,status,annual_volume_m3_y,actual_port_discrepancy_m3_y,regional_residual_m3_y,conditioning_m,conditioning_mode,fill_conditioning_m,breach_candidate_m,conditioning_max_cell,mandatory_connections,transit_path_cells,adaptive_connector_vertex_count,adaptive_connector_path,adaptive_connector_conditioning_m,ablation_no_mandatory_m,ablation_no_anchors_m,conditioning_origin,contract_hash,route_hash,deterministic_three_orders,isolated_route_hash,message,adaptive_local_source_route_count,adaptive_local_source_route_volumes_m3_y,adaptive_local_source_route_paths")
        val failureRows = mutableListOf("seed,transfer_id,region,measurement_scope,gate,status,expected,measured,tolerance,notes")
        val crossElevationRows = mutableListOf("seed,transfer_id,crossing_id,x_m,y_m,upstream_region,downstream_region,original_upstream_crossing_m,original_downstream_crossing_m,conditioned_upstream_crossing_m,conditioned_downstream_crossing_m,upstream_connector_profile_m,downstream_connector_profile_m,max_elevation_discontinuity_m,flow_direction,conditioning_delta_upstream_m,conditioning_delta_downstream_m,connector_geometry_status,stitched_validation_status")
        val lakeContractRows = mutableListOf("seed,transfer_id,region,role,regional_status,failure_reason,lake_id,surface_elevation_m,terminal,spillway_from_parent,spillway_to_parent,spillway_destination_parent,flooded_parent_cells,accounting_parent_cells,authoritative_flooded_area_m2,lake_precipitation_m3_y,lake_losses_m3_y,imported_accounting_in_m3_y,routed_parent_source_cells,routed_land_precipitation_m3_y,routed_land_losses_m3_y,routed_land_net_runoff_m3_y,accounting_transfers,physical_inflow_crossings,physical_outflow_crossings,incoming_edges,outgoing_edges,upstream_lake_ids,downstream_lake_ids")
        val lakeFragmentRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cells,flooded_parent_cells,local_lake_precipitation_m3_y,local_lake_losses_m3_y,accounting_in_m3_y,accounting_out_m3_y,authoritative_accounting_residual_m3_y,measured_local_routed_inflow_m3_y,measured_spillway_outflow_m3_y,authoritative_fragment_balance_residual_m3_y,physical_inflow_m3_y,physical_outflow_m3_y,authoritative_surface_m")
        val lakeProvenanceRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cell,owner,flooded_fraction,physical_area_m2,lake_precipitation_m3_y,lake_losses_m3_y,land_precipitation_m3_y,land_losses_m3_y,measurement_scope,regional_generation_status,lake_measurement_completeness,external_unmeasured_region_count,failed_generated_dependency_region_count")
        val lakeFootprintRows = mutableListOf("seed,transfer_id,region,lake_id,authoritative_flooded_area_m2,refined_flooded_area_m2,absolute_area_discrepancy_m2,relative_area_discrepancy,connected_components,fractional_shoreline_cells,region_boundary_intersections,geometry_valid")
        val shorelineRows = mutableListOf("seed,transfer_id,region,lake_id,shoreline_lookup_found,shoreline_result_ids,authoritative_area_m2,measured_fractional_area_m2,fractional_area_discrepancy_m2,relative_area_discrepancy,contour_polygon_area_m2,accounting_vs_contour_area_discrepancy_m2,contour_geometry_area_valid,shoreline_area_error_bound_m2,shoreline_length_m,connected_components,fractional_shoreline_cells,region_boundary_intersections,segment_count,footprint_candidate_subcells,min_candidate_terrain_m,max_candidate_terrain_m,max_wet_terrain_m,water_surface_m,validation_status,independent_terrain_threshold_area_m2,terrain_area_discrepancy_m2,terrain_geometric_error_bound_m2,terrain_connected_wet_subcells,flooded_subcells_outside_authoritative_parent_support,flooded_boundary_subcells,minimum_uniform_raise_to_dry_leak_m")
        val lakeBoundaryRows = mutableListOf("seed,transfer_id,lake_id,region,neighbor_region,shared_boundary,authoritative_surface_m,neighbor_surface_m,surface_discontinuity_m,shared_edge_wet_overlap_subcells,shared_edge_wet_symmetric_difference_subcells,shoreline_join_status,terrain_threshold_edge_overlap_subcells,terrain_threshold_edge_symmetric_difference_subcells,terrain_threshold_edge_status,geometric_wet_interval_overlap_m,geometric_wet_interval_symmetric_difference_m")
        val shorelineSegmentHeader = "seed,transfer_id,region,lake_id,x1_m,y1_m,x2_m,y2_m"
        val shorelineCoverageHeader = "seed,transfer_id,region,lake_id,subcell_id,area_fraction"
        val shorelinePolygonHeader = "seed,transfer_id,region,lake_id,subcell_id,vertex_index,x_m,y_m"
        val lakeConditioningHeader = "seed,transfer_id,region,lake_id,subcell_id,water_surface_m,original_bed_m,refined_bed_m,bed_correction_m,wet_area_fraction,maximum_correction_m"
        val shorelineSegmentRows = CsvRowStream(streamedCsv("lake-shoreline-segments.csv"), shorelineSegmentHeader)
        val shorelineCoverageRows = CsvRowStream(streamedCsv("shoreline-subcell-coverage.csv"), shorelineCoverageHeader)
        val shorelinePolygonRows = CsvRowStream(streamedCsv("shoreline-subcell-polygons.csv"), shorelinePolygonHeader)
        val lakeConditioningRows = CsvRowStream(streamedCsv("lake-conditioning.csv"), lakeConditioningHeader)
        val terrainShorelineRows = CsvRowStream(streamedCsv("terrain-threshold-shoreline-segments.csv"), shorelineSegmentHeader)
        val bathymetryHeader = "seed,transfer_id,region,lake_id,subcell_id,original_elevation_m,conditioned_elevation_m,lake_bed_candidate_m,final_lake_bed_m,authoritative_water_surface_m,hydrological_correction_m,additional_bed_correction_m,total_effective_displacement_m,water_depth_m,qualification_status"
        val bathymetryRows = CsvRowStream(streamedCsv("lake-bathymetry-validation.csv"), bathymetryHeader)
        val displacementRows = CsvRowStream(streamedCsv("terrain-displacement-budget.csv"), bathymetryHeader)
        val reconciliationHeader = "seed,transfer_id,region,lake_id,subcell_id,is_wet_subcell,original_elevation_m,conditioned_hydrology_elevation_m,final_reconciled_elevation_m,water_surface_m,hydrological_correction_m,local_reconciliation_correction_m,total_effective_displacement_m,water_depth_m,qualification_status"
        val reconciliationRows = CsvRowStream(streamedCsv("lake-terrain-reconciliation.csv"), reconciliationHeader)
        val auxiliaryRegionRows = mutableListOf("seed,transfer_id,region,reason,status,lake_ids,regional_residual_m3_y,conditioning_m,message")
        val auxiliaryDeterminismRows = mutableListOf("seed,transfer_id,region,normal_route_hash,reversed_route_hash,randomized_route_hash,isolated_route_hash,deterministic")
        val spillwayReconstructionRows = mutableListOf("seed,transfer_id,lake_id,spillway_edge_id,downstream_node,outlet_parent_cell,outlet_owner,authoritative_incoming_edge_volume_m3_y,authoritative_lake_precipitation_m3_y,authoritative_lake_losses_m3_y,graph_derived_outflow_m3_y,authoritative_outflow_m3_y,graph_balance_residual_m3_y,measurement_status")
        val stitchedShorelineRows = mutableListOf("seed,transfer_id,lake_id,x1_m,y1_m,x2_m,y2_m")
        val stitchedGeometryRows = mutableListOf("seed,transfer_id,lake_id,source_fragments,stitched_wet_subcells,authoritative_area_m2,refined_area_m2,absolute_area_discrepancy_m2,area_error_bound_m2,outline_segments,connected_components,open_outline_vertices,validation_status")
        val terrainStitchedGeometryRows = mutableListOf("seed,transfer_id,lake_id,measurement_scope,source_fragments,terrain_threshold_wet_subcells,authoritative_area_m2,measured_terrain_area_m2,absolute_area_discrepancy_m2,geometric_error_bound_m2,outline_segments,connected_components,open_outline_vertices,validation_status")
        val terrainStitchedSegmentRows = CsvRowStream(streamedCsv("terrain-stitched-shoreline-segments.csv"), shorelineSegmentHeader)
        val lakeInflowRows = mutableListOf("seed,transfer_id,region,lake_id,measured_local_routed_inflow_m3_y,logical_node,inflow_cells,regional_graph_valid")
        val spillwayRows = mutableListOf("seed,transfer_id,region,lake_id,spillway_from_parent,spillway_to_parent,destination_parent,destination_l1_child,authoritative_outflow_m3_y,measured_regional_outflow_m3_y,validation_status,local_spillway_edge_valid,logical_cascade_edge_valid,physical_cascade_handoff_valid,remote_spillway_edge_valid,spillway_outlet_node,independently_reconstructed_outflow_m3_y,independent_outflow_discrepancy_m3_y,independent_measurement_status")
        val lakeConnectivityRows = mutableListOf("seed,transfer_id,region,lake_id,physical_fragment_cells,logical_node,measured_inflow_m3_y,authoritative_outgoing_edges,upstream_lake_ids,downstream_lake_ids,connectivity_status")
        val lakeParentChildRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cell,parent_owner,flooded_fraction,parent_to_l1_child,route_anchor,physical_lake_child,expected_terminal,typed_destination,parent_receiver")
        val regionalRoutingContextRows = mutableListOf("seed,transfer_id,region,record_type,lake_id,parent_cell,parent_receiver,receiver_owner,receiver_lake_node,parent_to_l1_child,route_anchor,expected_terminal,typed_destination,crossing_id,port_cell,routing_entry,destination_cell,port_x_m,port_y_m,annual_volume_m3_y,parent_from_cell,parent_to_cell,parent_drainage_destination")
        val resolvedWaterLedgerRows = mutableListOf("seed,transfer_id,region,land_precipitation_m3_y,lake_precipitation_m3_y,land_losses_m3_y,lake_losses_m3_y,physical_boundary_inflow_m3_y,transit_inflow_m3_y,lake_spillway_inflow_m3_y,lake_accounting_inflow_m3_y,physical_boundary_outflow_m3_y,transit_outflow_m3_y,lake_accounting_outflow_m3_y,terminal_discharge_m3_y,residual_m3_y")
        val lakeLedgerRowsBySeedAndLake = linkedMapOf<Pair<Long, String>, String>()
        val independentLakeLedgerRowsBySeedAndLake = linkedMapOf<Pair<Long, String>, String>()
        val lakeCompletenessRowsBySeedAndLake = linkedMapOf<Pair<Long, String>, String>()
        val lakeDependencyRowsBySeedAndLake = linkedMapOf<Pair<Long, String>, List<String>>()
        val lakeSourceRowsBySeedAndLake = linkedMapOf<Pair<Long, String>, List<String>>()
        val lakeMeasurementExported = linkedSetOf<Pair<Long, String>>()
        val effectiveGraphValidationRows = mutableListOf("seed,graph_valid,spatial_paths_valid,node_count,edge_count,source_count,loss_count,graph_issues,spatial_path_issues")
        val sharedBoundaryConstraintRows = mutableListOf("seed,transfer_id,crossing_id,source_region,destination_region,first_pass_constraint_m,independent_reverse_order_constraint_m,absolute_discrepancy_m,constraint_reproducible")
        val cascadeAccountingRowsBySeedAndEdge = linkedMapOf<Pair<Long, String>, String>()
        val transferIdentityRowsBySeedAndEdge = linkedMapOf<Pair<Long, String>, String>()
        val phasePerformanceRows = mutableListOf("seed,transfer_id,stage,execution_kind,elapsed_ms,region_count,unique_region_count,repeated_region_generations,heap_used_bytes,completion_status")
        val dependencyMetricRows = mutableListOf("seed,transfer_id,required_regions,unique_regions,generated_region_instances,auxiliary_regions,dependency_closure_ms")
        val stateFingerprintRows = mutableListOf("seed,transfer_id,region,generation_scope,full_state_sha256,deterministic_status")
        val stateComponentFingerprintRows = mutableListOf("seed,transfer_id,region,component,component_sha256")
        val determinismDifferenceRows = mutableListOf("seed,transfer_id,region,component,canonical_hash,comparison_hash,comparison,status")
        val stitchedLedgerRows = mutableListOf("seed,transfer_id,measurement_scope,generated_regions,land_precipitation_m3_y,lake_precipitation_m3_y,land_losses_m3_y,lake_losses_m3_y,physical_boundary_in_m3_y,physical_boundary_out_m3_y,transit_in_m3_y,transit_out_m3_y,lake_spillway_in_m3_y,lake_accounting_in_m3_y,lake_accounting_out_m3_y,terminal_discharge_m3_y,regional_residual_sum_m3_y,scope_note")
        val checkpointRows = mutableListOf("schema_version,source_revision,dirty_worktree_fingerprint,generation_config,seed,transfer_id,input_fingerprint,completion_status,resume_status")
        val sourceRevision = runCatching {
            ProcessBuilder("git", "rev-parse", "HEAD").directory(File(".")).start().inputStream.bufferedReader().readText().trim()
        }.getOrDefault("UNKNOWN_REVISION")
        val dirtyWorktreeFingerprint = MessageDigest.getInstance("SHA-256").let { digest ->
            listOf("core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalLakeShoreline.kt",
                "core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalTerrainGenerator.kt",
                "core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt",
                "core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt")
                .forEach { path ->
                    digest.update(path.toByteArray())
                    val file = File(path)
                    if (file.isFile) digest.update(file.readBytes())
                }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        selectedCases.groupBy({ it.first }, { it.second }).toSortedMap().forEach { (seed, transferIds) ->
            val contractStarted = System.nanoTime()
            val hydrologyConfig = HydrologyConfig()
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), hydrologyConfig)
            val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, hydrologyConfig)
            val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
            val effectiveGraphAudit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world)
            val spatialPathAudit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
            effectiveGraphValidationRows += listOf(
                seed, effectiveGraphAudit.valid, spatialPathAudit.valid, graph.nodes.size, graph.edges.size,
                graph.sources.size, graph.losses.size, effectiveGraphAudit.issues.joinToString("|"),
                spatialPathAudit.issues.joinToString("|")
            ).joinToString(",") { csv(it.toString()) }
            val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, hydrologyConfig)
            val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
            phasePerformanceRows.add(listOf(seed, "", "world_graph_partition_contract", "per_seed", (System.nanoTime() - contractStarted) / 1e6,
                0, 0, 0, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(), "COMPLETED").joinToString(","))
            val transferById = partition.physicalTransfers.associateBy { it.id }
            transferIds.forEach { transferId ->
                val transfer = transferById[transferId]
                if (transfer == null) {
                    val missingRow = listOf(seed, transferId, "", "MISSING_TRANSFER", "UNSUPPORTED", "", "", "", "", "", "", "", "", "", "", "0", "", "0", "NOT_COMPARABLE", "NOT_COMPARABLE", "", "", "", "false", "transfer absent from authoritative partition", "0", "", "").joinToString(",") { csv(it.toString()) }
                    rows += missingRow
                    failureRows += listOf(seed, transferId, "", "authoritative partition", "transfer_presence", "UNSUPPORTED", "one physical transfer", "missing", "exact identity", "transfer absent from authoritative partition").joinToString(",") { csv(it.toString()) }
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
                val parentSpacing = 350_000.0 / (world.size - 1)
                val physicalLakeInventoryById = inventory.asSequence()
                    .filter { it.lakeId != null && it.floodedFraction > 0.0 && it.physicalAreaM2 > 0.0 }
                    .groupBy { it.lakeId!! }
                fun physicalFragmentRegions(lakeId: String): Set<RegionId> = partition.ownership.bounds
                    .filter { regionBounds ->
                        physicalLakeInventoryById[lakeId].orEmpty().any { item ->
                            val x = item.cell % world.size
                            val y = item.cell / world.size
                            val halfSide = kotlin.math.sqrt(item.physicalAreaM2) / 2.0
                            val centerX = x * parentSpacing
                            val centerY = y * parentSpacing
                            centerX + halfSide > regionBounds.minX && centerX - halfSide < regionBounds.maxX &&
                                centerY + halfSide > regionBounds.minY && centerY - halfSide < regionBounds.maxY
                        }
                    }.mapTo(linkedSetOf()) { it.id }
                val lakeFragmentRegionsById = lakeIdsTouchingTransfer.associateWith(::physicalFragmentRegions).toMutableMap()
                var lakeNeighborhoodRegions = lakeFragmentRegionsById.values.flatten().toSet()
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
                val spillwayPathLakeIds = visitedLakeIds.toMutableSet()
                val pendingDownstreamLakeIds = visitedLakeIds.toMutableSet()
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
                // Upstream lakes discovered through cascades are part of the same measurement
                // closure, including their physical fragments. Their fragment-owner regions must
                // be generated before the balance code can call the closure complete.
                visitedLakeIds.filterNot { it in lakeFragmentRegionsById }.forEach { lakeId ->
                    lakeFragmentRegionsById[lakeId] = physicalFragmentRegions(lakeId)
                }
                lakeNeighborhoodRegions = lakeFragmentRegionsById.values.flatten().toSet()
                val reconstructedLakeOutflows = spillwayPathLakeIds.sorted().mapNotNull { lakeId ->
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
                // The independent balance scope also includes downstream lakes reached from an
                // observed lake. Register their physical fragments explicitly; route traces alone
                // do not prove that the downstream lake's physical owner regions were generated.
                spillwayPathLakeIds.sorted().forEach { lakeId ->
                    lakeFragmentRegionsById.putIfAbsent(lakeId, physicalFragmentRegions(lakeId))
                }
                lakeNeighborhoodRegions = lakeFragmentRegionsById.values.flatten().toSet()
                val lakePathRegions = graph.edges.asSequence()
                    .filter { it.from.startsWith("lake-node:") && it.from.removePrefix("lake-node:") in spillwayPathLakeIds }
                    .flatMap { it.parentRasterPath.asSequence() }
                    .filter { it in partition.ownership.byCell.indices }
                    .map(partition.ownership::owner)
                    .toSet()
                val lakeCatchmentSourceCells = graph.sources.asSequence().filter { source ->
                    source.physicalCellId?.let { cell ->
                        cell in lakeDestinationByParentCell.indices && lakeDestinationByParentCell[cell] in spillwayPathLakeIds &&
                            graph.floodedLakeByCell[cell] == null
                    } == true
                }.mapNotNull { it.physicalCellId }.toSet()
                val lakeCatchmentRegions = lakeCatchmentSourceCells.mapTo(linkedSetOf(), partition.ownership::owner)
                val lakeIncomingPathRegions = graph.edges.asSequence()
                    .filter { it.to.startsWith("lake-node:") && it.to.removePrefix("lake-node:") in spillwayPathLakeIds }
                    .flatMap { (it.parentRasterPath + listOfNotNull(it.parentCell)).asSequence() }
                    .filter { it in partition.ownership.byCell.indices }
                    .map(partition.ownership::owner)
                    .toSet()
                fun independentlyRequiredLakeRegions(lakeId: String): Set<RegionId> {
                    val nodeId = "lake-node:$lakeId"
                    val sourceRegions = graph.sources.asSequence().filter { source ->
                        source.annualVolumeM3 > 0.0 && source.nodeId.startsWith("cell:") &&
                            source.physicalCellId?.let { cell ->
                                cell in lakeDestinationByParentCell.indices && lakeDestinationByParentCell[cell] == lakeId &&
                                    graph.floodedLakeByCell[cell] == null
                            } == true
                    }.mapNotNull { it.physicalCellId }.map(partition.ownership::owner).toSet()
                    val routeRegions = graph.edges.asSequence().filter { it.from == nodeId || it.to == nodeId }
                        .flatMap { (it.parentRasterPath + listOfNotNull(it.parentCell)).asSequence() }
                        .filter { it in partition.ownership.byCell.indices }
                        .map(partition.ownership::owner).toSet()
                    return sourceRegions + routeRegions + lakeFragmentRegionsById[lakeId].orEmpty()
                }
                val independentLakeRequiredRegions = (spillwayPathLakeIds + lakeIdsTouchingTransfer)
                    .flatMapTo(linkedSetOf(), ::independentlyRequiredLakeRegions)
                val supportRegions = (originalRegions + lakeNeighborhoodRegions + outletRegions + lakePathRegions +
                    lakeCatchmentRegions + lakeIncomingPathRegions + independentLakeRequiredRegions)
                val normalOrder = supportRegions.sorted()
                val reverseOrder = normalOrder.reversed()
                val randomizedOrder = normalOrder.sortedBy { (it.x.toLong() * 73856093L) xor (it.y.toLong() * 19349663L) }
                val regionalConfig = RegionalTerrainConfig()
                var generatedRegionInstances = 0
                val generationCountByRegion = mutableMapOf<RegionId, Int>()
                fun generateInOrder(order: List<RegionId>, constraints: Map<RegionId, Map<String, Double>> = emptyMap()): Map<RegionId, RegionalTerrainResult> = buildMap {
                    order.forEach { region ->
                        val bounds = partition.ownership.bounds.single { it.id == region }
                        val started = System.nanoTime()
                        put(region, RegionalTerrainGenerator.generate(world, bounds, 16_000.0, 250, graph, partition, inventory,
                            config = regionalConfig,
                            sharedBoundaryElevationByCrossing = constraints[region].orEmpty(),
                            lakeSpillwayImports = spillwayImportsByRegion[region].orEmpty(),
                            lakeCascadeTransfers = measuredLakeCascades))
                        generatedRegionInstances++
                        val generationNumber = generationCountByRegion.merge(region, 1, Int::plus)!!
                        phasePerformanceRows.add(listOf(seed, transferId, "regional_terrain_generation",
                            if (generationNumber == 1) "first_generation" else "repeat_generation_no_cache_claim",
                            (System.nanoTime() - started) / 1e6, 1, 1, if (generationNumber > 1) 1 else 0,
                            Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(), "COMPLETED").joinToString(","))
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
                fun deriveSharedConstraints(inputs: Map<RegionId, RegionalTerrainResult>): Map<RegionId, Map<String, Double>> {
                    val constraints = linkedMapOf<RegionId, MutableMap<String, Double>>()
                    crossingPorts.forEach { port ->
                        val upstream = inputs[port.sourceRegion] ?: return@forEach
                        val downstream = inputs[port.destinationRegion] ?: return@forEach
                        val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                        val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
                        fun cellCenter(result: RegionalTerrainResult, cell: Int): Pair<Double, Double> =
                            result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                                result.bounds.minY + (cell / result.width + .5) * result.cellSizeM
                        val upCenter = cellCenter(upstream, upPort.adjacentChildCell)
                        val downCenter = cellCenter(downstream, downPort.routingEntryChildCell)
                        val upConditioned = sampleAt(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
                        val downConditioned = sampleAt(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
                        // Keep a deterministic head drop from the shared surface into the downstream port cell.
                        val grade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
                        val shared = SharedBoundaryElevationResolver.resolve(port.crossingId, port.xM, port.yM,
                            sampleAt(upstream, upstream.originalElevationM, port.xM, port.yM),
                            sampleAt(downstream, downstream.originalElevationM, port.xM, port.yM), 100.0,
                            upConditioned + grade, downConditioned + grade)
                        if (shared.withinConditioningLimit) {
                            constraints.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
                            constraints.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
                        }
                    }
                    return constraints.mapValues { it.value.toMap() }
                }
                fun canonicalConstraints(values: Map<RegionId, Map<String, Double>>) = values.toSortedMap().flatMap { (region, constraints) ->
                    constraints.toSortedMap().map { (crossingId, elevation) -> "$region|$crossingId|${elevation.toBits()}" }
                }
                val constraintMap = deriveSharedConstraints(preliminaryResults)
                preliminaryResults = emptyMap()
                var independentPreliminaryResults = generateInOrder(reverseOrder)
                val independentlyDerivedConstraints = deriveSharedConstraints(independentPreliminaryResults)
                independentPreliminaryResults = emptyMap()
                val sharedBoundaryConstraintsReproducible = canonicalConstraints(constraintMap) ==
                    canonicalConstraints(independentlyDerivedConstraints)
                crossingPorts.forEach { port ->
                    val expected = constraintMap[port.sourceRegion]?.get(port.crossingId)
                    val actual = independentlyDerivedConstraints[port.sourceRegion]?.get(port.crossingId)
                    val delta = if (expected == null && actual == null) 0.0 else
                        kotlin.math.abs((expected ?: Double.NaN) - (actual ?: Double.NaN))
                    sharedBoundaryConstraintRows += listOf(seed, transferId, port.crossingId,
                        port.sourceRegion, port.destinationRegion, expected ?: "", actual ?: "", delta,
                        expected?.toBits() == actual?.toBits())
                        .joinToString(",") { csv(it.toString()) }
                }
                val results = generateInOrder(normalOrder, constraintMap)
                fun fingerprintInOrder(order: List<RegionId>): Map<RegionId, RegionalStateFingerprint> = buildMap {
                    order.forEach { region ->
                        val singleResult = generateInOrder(listOf(region), constraintMap).getValue(region)
                        put(region, regionalStateFingerprint(singleResult, seed, hydrologyConfig, regionalConfig))
                    }
                }
                val reverseRouteHashes = fingerprintInOrder(reverseOrder)
                val randomizedRouteHashes = fingerprintInOrder(randomizedOrder)
                val isolatedRouteHashes = fingerprintInOrder(supportRegions.sorted())
                data class LakeScope(
                    val sourceCells: Set<Int>,
                    val requiredRegions: Set<RegionId>,
                    val generatedRegions: Set<RegionId>,
                    val externalRegions: Set<RegionId>,
                    val failedRegions: Set<RegionId>,
                    val upstreamLakeIds: Set<String>,
                    val externalSourcePrecipitation: Double,
                    val externalSourceLosses: Double,
                    val externalDirectInflow: Double,
                    val expectedDirectInflow: Double,
                    val expectedUpstreamInflow: Double,
                    val measuredLocalInflow: Double,
                    val measuredPortInflow: Double,
                    val expectedPrecipitation: Double,
                    val measuredPrecipitation: Double,
                    val expectedLosses: Double,
                    val measuredLosses: Double,
                    val expectedOutflow: Double
                )
                data class LakeMeasurement(
                    val scope: LakeScope,
                    val balance: IndependentLakeWaterBalanceResult,
                    val measuredUpstreamByLake: Map<String, Double>
                )
                val lakeScopeCache = mutableMapOf<String, LakeScope>()
                fun lakeScope(lakeId: String): LakeScope = lakeScopeCache.getOrPut(lakeId) {
                    val nodeId = "lake-node:$lakeId"
                    val sources = graph.sources.filter { source ->
                        source.annualVolumeM3 > 0.0 && source.nodeId.startsWith("cell:") &&
                            source.physicalCellId?.let { cell ->
                                cell in lakeDestinationByParentCell.indices && lakeDestinationByParentCell[cell] == lakeId &&
                                    graph.floodedLakeByCell[cell] == null
                            } == true
                    }
                    val sourceCells = sources.mapNotNull { it.physicalCellId }.toSet()
                    val incomingEdges = graph.edges.filter { it.to == nodeId }
                    val outgoingEdges = graph.edges.filter { it.from == nodeId }
                    val routeRegions = (incomingEdges + outgoingEdges).flatMap { edge ->
                        (edge.parentRasterPath + listOfNotNull(edge.parentCell))
                            .filter { it in partition.ownership.byCell.indices }.map(partition.ownership::owner)
                    }.toSet()
                    // A logical lake measurement must include its physical fragment owners as well
                    // as catchment/import paths and the resolved outlet route. Otherwise a region
                    // can contribute an outlet measurement without belonging to the declared scope.
                    val fragmentRegions = lakeFragmentRegionsById[lakeId].orEmpty()
                    val requiredRegions = sourceCells.map(partition.ownership::owner).toSet() + routeRegions + fragmentRegions
                    val externalRegions = requiredRegions - results.keys
                    val failedRegions = requiredRegions.intersect(results.keys)
                        .filterTo(linkedSetOf()) { results[it]?.status != "PASS" }
                    val externalSources = sources.filter { source ->
                        source.physicalCellId?.let { partition.ownership.owner(it) in externalRegions } == true
                    }
                    val externalSourceNodeIds = externalSources.mapNotNull { source ->
                        source.physicalCellId?.takeIf { partition.ownership.owner(it) in externalRegions }?.let { "cell:$it" }
                    }.toSet()
                    val externalDirectInflow = incomingEdges.filterNot { it.from.startsWith("lake-node:") }.filter { edge ->
                        val owners = (edge.parentRasterPath + listOfNotNull(edge.parentCell))
                            .filter { it in partition.ownership.byCell.indices }.map(partition.ownership::owner)
                        owners.any { it in externalRegions } || (owners.isEmpty() && edge.from.startsWith("cell:"))
                    }.sumOf { it.annualVolumeM3 }
                    val terms = inventory.asSequence().filter { it.lakeId == lakeId }
                        .map(PhysicalWaterTermSplitter::split).toList()
                    LakeScope(
                        sourceCells, requiredRegions, requiredRegions.intersect(results.keys), externalRegions, failedRegions,
                        incomingEdges.mapNotNull { it.from.removePrefix("lake-node:").takeIf { _ -> it.from.startsWith("lake-node:") } }.toSortedSet(),
                        externalSources.sumOf { it.annualVolumeM3 },
                        graph.losses.filter { it.nodeId in externalSourceNodeIds }.sumOf { it.annualVolumeM3 },
                        externalDirectInflow,
                        incomingEdges.filterNot { it.from.startsWith("lake-node:") }.sumOf { it.annualVolumeM3 },
                        incomingEdges.filter { it.from.startsWith("lake-node:") }.sumOf { it.annualVolumeM3 },
                        results.values.filter { it.region in requiredRegions }
                            .sumOf { localSourceRunoffRoutedToLake(it, lakeId) },
                        results.values.filter { it.region in requiredRegions }
                            .sumOf { incomingPortFlowsRoutedToLake(it, lakeId).first },
                        graph.sources.filter { it.nodeId == nodeId }.sumOf { it.annualVolumeM3 },
                        terms.sumOf { it.lakePrecipitationM3PerYear },
                        graph.losses.filter { it.nodeId == nodeId }.sumOf { it.annualVolumeM3 },
                        terms.sumOf { it.lakeLossesM3PerYear },
                        graph.edges.filter { it.from == nodeId }.sumOf { it.annualVolumeM3 }
                    )
                }
                val lakeMeasurementCache = mutableMapOf<String, LakeMeasurement>()
                val lakeMeasurementInProgress = linkedSetOf<String>()
                fun independentlyMeasureLake(lakeId: String): LakeMeasurement {
                    lakeMeasurementCache[lakeId]?.let { return it }
                    val scope = lakeScope(lakeId)
                    val nodeId = "lake-node:$lakeId"
                    if (!lakeMeasurementInProgress.add(lakeId)) {
                        val edges = graph.edges.filter { it.from == nodeId }
                        val incomplete = IndependentLakeWaterBalanceReconstructor.reconstruct(
                            IndependentLakeWaterBalanceEvidence(
                                scope.expectedDirectInflow + scope.expectedUpstreamInflow,
                                scope.measuredLocalInflow, scope.measuredPortInflow,
                                scope.expectedUpstreamInflow, null,
                                scope.expectedPrecipitation, scope.measuredPrecipitation,
                                scope.expectedLosses, scope.measuredLosses,
                                scope.expectedOutflow,
                                graph.nodes.single { it.id == nodeId }.storageChangeM3PerYear,
                                nodeId in graph.terminals, false,
                                edges.singleOrNull()?.to?.let { target -> graph.nodes.any { it.id == target } } == true,
                                edges.size
                            )
                        )
                        return LakeMeasurement(scope, incomplete, emptyMap())
                    }
                    val incomingLakeEdges = graph.edges.filter { it.to == nodeId && it.from.startsWith("lake-node:") }
                    val upstreamMeasurements = incomingLakeEdges.map { edge ->
                        edge to independentlyMeasureLake(edge.from.removePrefix("lake-node:"))
                    }
                    val upstreamMeasured = when {
                        incomingLakeEdges.isEmpty() -> 0.0
                        incomingLakeEdges.map { it.from }.toSet().size != incomingLakeEdges.size -> null
                        upstreamMeasurements.all { (_, measurement) -> measurement.balance.passed && measurement.balance.measuredOutflowM3PerYear != null } ->
                            upstreamMeasurements.sumOf { (_, measurement) -> measurement.balance.measuredOutflowM3PerYear!! }
                        else -> null
                    }
                    val measuredUpstreamByLake = if (upstreamMeasured != null) upstreamMeasurements.associate { (edge, measurement) ->
                        edge.from.removePrefix("lake-node:") to measurement.balance.measuredOutflowM3PerYear!!
                    } else emptyMap()
                    val outgoing = graph.edges.filter { it.from == nodeId }
                    val terminal = nodeId in graph.terminals
                    val actualOutletMeasurements = results.values.asSequence()
                        .filter { it.region in scope.requiredRegions }
                        .mapNotNull { it.lakeSpillwayOutflowM3PerYear[lakeId] }.distinct().toList()
                    val outletEdge = outgoing.singleOrNull()
                    val actualOutletRouteResolved = outletEdge != null && results.values.asSequence()
                        .filter { it.region in scope.requiredRegions }.any { result ->
                        result.regionalLakeGraph?.edges.orEmpty().any { edge ->
                            edge.id == outletEdge.id && edge.toNode == outletEdge.to &&
                                edge.kind in setOf(RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, RegionalLakeEdgeKind.LAKE_CASCADE)
                        }
                    }
                    val evidence = IndependentLakeWaterBalanceEvidence(
                        expectedInflowM3PerYear = scope.expectedDirectInflow + scope.expectedUpstreamInflow,
                        measuredLocalTerrestrialInflowM3PerYear = scope.measuredLocalInflow,
                        measuredPhysicalPortInflowM3PerYear = scope.measuredPortInflow,
                        expectedUpstreamLakeInflowM3PerYear = scope.expectedUpstreamInflow,
                        measuredUpstreamLakeInflowM3PerYear = upstreamMeasured,
                        expectedLakePrecipitationM3PerYear = scope.expectedPrecipitation,
                        measuredLakePrecipitationM3PerYear = scope.measuredPrecipitation,
                        expectedLakeLossesM3PerYear = scope.expectedLosses,
                        measuredLakeLossesM3PerYear = scope.measuredLosses,
                        expectedOutflowM3PerYear = scope.expectedOutflow,
                        supportedStorageChangeM3PerYear = graph.nodes.single { it.id == nodeId }.storageChangeM3PerYear,
                        terminalLake = terminal,
                        dependencyClosureComplete = scope.externalRegions.isEmpty() && scope.failedRegions.isEmpty() && upstreamMeasured != null,
                        outletDestinationResolved = outgoing.size == 1 && graph.nodes.any { it.id == outgoing.single().to } && actualOutletRouteResolved,
                        outgoingEdgeCount = outgoing.size,
                        measuredOutletDischargeM3PerYear = actualOutletMeasurements.singleOrNull()
                    )
                    val balance = IndependentLakeWaterBalanceReconstructor.reconstruct(evidence)
                    lakeMeasurementInProgress.remove(lakeId)
                    val measurement = LakeMeasurement(scope, balance, measuredUpstreamByLake)
                    lakeMeasurementCache[lakeId] = measurement
                    return measurement
                }
                val closureStarted = System.nanoTime()
                (visitedLakeIds + lakeIdsTouchingTransfer).toSortedSet().forEach(::independentlyMeasureLake)
                val closureMs = (System.nanoTime() - closureStarted) / 1e6
                val requiredDependencyRegions = lakeMeasurementCache.values
                    .flatMap { it.scope.requiredRegions }.toSet()
                dependencyMetricRows += listOf(seed, transferId,
                    requiredDependencyRegions.size,
                    results.keys.intersect(requiredDependencyRegions).size,
                    generatedRegionInstances,
                    results.keys.count { it !in originalRegions }, closureMs
                ).joinToString(",") { csv(it.toString()) }
                val stitchedLedgers = results.values.mapNotNull { it.resolvedWaterLedger }
                if (stitchedLedgers.isNotEmpty()) stitchedLedgerRows += listOf(
                    seed, transferId, "GENERATED_REGIONAL_DEPENDENCY_SCOPE", results.size,
                    stitchedLedgers.sumOf { it.landPrecipitationM3PerYear },
                    stitchedLedgers.sumOf { it.lakePrecipitationM3PerYear },
                    stitchedLedgers.sumOf { it.landLossesM3PerYear },
                    stitchedLedgers.sumOf { it.lakeLossesM3PerYear },
                    stitchedLedgers.sumOf { it.physicalBoundaryInflowM3PerYear },
                    stitchedLedgers.sumOf { it.physicalBoundaryOutflowM3PerYear },
                    stitchedLedgers.sumOf { it.transitInflowM3PerYear },
                    stitchedLedgers.sumOf { it.transitOutflowM3PerYear },
                    stitchedLedgers.sumOf { it.lakeSpillwayInflowM3PerYear },
                    stitchedLedgers.sumOf { it.lakeAccountingInflowM3PerYear },
                    stitchedLedgers.sumOf { it.lakeAccountingOutflowM3PerYear },
                    stitchedLedgers.sumOf { it.terminalDischargeM3PerYear },
                    stitchedLedgers.sumOf { it.residualM3PerYear },
                    "Regional records summed; internal transfers cancel only when both endpoints are in scope; no global closure claim"
                ).joinToString(",") { csv(it.toString()) }
                results.values.filter { it.region !in originalRegions }.sortedBy { it.region }.forEach { auxiliary ->
                    val lakesHere = auxiliary.refinedLakeFootprints.keys.intersect(lakeIdsTouchingTransfer).sorted()
                    val reason = buildList {
                        if (auxiliary.region in lakeNeighborhoodRegions) add("LAKE_FOOTPRINT_NEIGHBOR")
                        if (auxiliary.region in outletRegions) add("AUTHORITATIVE_LAKE_EDGE_OWNER")
                    }.joinToString("|")
                    val auxiliaryStatus = if (sharedBoundaryConstraintsReproducible) auxiliary.status else "UNQUALIFIED_SHARED_BOUNDARY_CONSTRAINT_REPRODUCIBILITY"
                    auxiliaryRegionRows += listOf(seed, transferId, auxiliary.region, reason,
                        auxiliaryStatus,
                        lakesHere.joinToString("|"), auxiliary.drainage.regionalResidualM3PerYear,
                        auxiliary.drainage.maximumConditioningM, auxiliary.message.orEmpty()).joinToString(",") { csv(it.toString()) }
                    if (auxiliaryStatus != "PASS") failureRows += listOf(seed, transferId, auxiliary.region,
                        "selected dependency closure", "auxiliary region", auxiliaryStatus, "PASS regional contract",
                        auxiliary.drainage.regionalResidualM3PerYear, "existing regional limits", auxiliary.message.orEmpty())
                        .joinToString(",") { csv(it.toString()) }
                    val normalHash = regionalStateFingerprint(auxiliary, seed, hydrologyConfig, regionalConfig).sha256
                    val reversedHash = reverseRouteHashes[auxiliary.region]?.sha256 ?: "MISSING"
                    val randomizedHash = randomizedRouteHashes[auxiliary.region]?.sha256 ?: "MISSING"
                    val isolatedHash = isolatedRouteHashes[auxiliary.region]?.sha256 ?: "MISSING"
                    auxiliaryDeterminismRows += listOf(seed, transferId, auxiliary.region, normalHash,
                        reversedHash, randomizedHash, isolatedHash,
                        normalHash == reversedHash && normalHash == randomizedHash && normalHash == isolatedHash &&
                            sharedBoundaryConstraintsReproducible)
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
                    val terrainStitched = stitchLakeShoreline(results.values.toList(), lakeId, terrainThreshold = true)
                    if (terrainStitched != null) {
                        val authoritativeArea = results.values.sumOf { it.refinedLakeFootprints[lakeId]?.authoritativeFloodedAreaM2 ?: 0.0 }
                        val cellSize = results.values.first { it.lakeShorelines[lakeId] != null }.cellSizeM / 4.0
                        val measuredTerrainArea = terrainStitched.wetSubcellCount * cellSize * cellSize
                        val discrepancy = kotlin.math.abs(authoritativeArea - measuredTerrainArea)
                        val geometricBound = RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
                            terrainStitched.segments.size * cellSize, cellSize
                        )
                        val status = if (terrainStitched.openOutlineVertices == 0 && discrepancy <= geometricBound + 1e-9)
                            "PASS_INDEPENDENT_TERRAIN_THRESHOLD_STITCH" else "UNQUALIFIED_TERRAIN_STITCH_GEOMETRY"
                        terrainStitchedGeometryRows += listOf(seed, transferId, lakeId,
                            "UNION_OF_REGIONALLY_MEASURED_TERRAIN_THRESHOLD_MASKS", terrainStitched.sourceFragments,
                            terrainStitched.wetSubcellCount, authoritativeArea, measuredTerrainArea,
                            discrepancy, geometricBound, terrainStitched.segments.size,
                            terrainStitched.connectedComponents, terrainStitched.openOutlineVertices, status)
                            .joinToString(",") { csv(it.toString()) }
                        if (status != "PASS_INDEPENDENT_TERRAIN_THRESHOLD_STITCH") failureRows += listOf(seed,
                            transferId, "stitched", "terrain shoreline union", lakeId, status, authoritativeArea,
                            measuredTerrainArea, geometricBound, "terrain area discrepancy=$discrepancy")
                            .joinToString(",") { csv(it.toString()) }
                        terrainStitched.segments.forEach { segment ->
                            terrainStitchedSegmentRows += listOf(seed, transferId, "STITCHED", lakeId,
                                segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                                .joinToString(",") { csv(it.toString()) }
                        }
                    } else {
                        terrainStitchedGeometryRows += listOf(seed, transferId, lakeId,
                            "INCOMPLETE_MISSING_REGION_TERRAIN_MASK", 0, 0, "", "", "", "", "", "", "",
                            "UNQUALIFIED_TERRAIN_STITCH_INPUTS").joinToString(",") { csv(it.toString()) }
                        failureRows += listOf(seed, transferId, "stitched", "terrain shoreline union", lakeId,
                            "UNQUALIFIED_TERRAIN_STITCH_INPUTS", "all required region masks", "missing mask", "complete closure",
                            "terrain threshold mask unavailable")
                            .joinToString(",") { csv(it.toString()) }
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
                                if (neighborId == result.region) false else {
                                    val bounds = partition.ownership.bounds.firstOrNull { it.id == neighborId }
                                    bounds != null && (
                                        (kotlin.math.abs(result.bounds.maxX - bounds.minX) <= 1e-6 &&
                                            minOf(result.bounds.maxY, bounds.maxY) > maxOf(result.bounds.minY, bounds.minY)) ||
                                        (kotlin.math.abs(bounds.maxX - result.bounds.minX) <= 1e-6 &&
                                            minOf(result.bounds.maxY, bounds.maxY) > maxOf(result.bounds.minY, bounds.minY)) ||
                                        (kotlin.math.abs(result.bounds.maxY - bounds.minY) <= 1e-6 &&
                                            minOf(result.bounds.maxX, bounds.maxX) > maxOf(result.bounds.minX, bounds.minX)) ||
                                        (kotlin.math.abs(bounds.maxY - result.bounds.minY) <= 1e-6 &&
                                            minOf(result.bounds.maxX, bounds.maxX) > maxOf(result.bounds.minX, bounds.minX))
                                    )
                                }
                            }
                            lakeBoundaryRows += listOf(seed, transferId, lakeId, result.region,
                                "", "", shoreline.waterSurfaceElevationM, "", "", "", "",
                                if (adjacentLakeFragmentExists) "NOT_CHECKED_NEIGHBOR_NOT_GENERATED"
                                else "PASS_PROVEN_NO_ADJACENT_AUTHORITATIVE_FRAGMENT", "", "",
                                    "PASS_PROVEN_NO_ADJACENT_AUTHORITATIVE_FRAGMENT", "", "")
                            .joinToString(",") { csv(it.toString()) }
                            if (adjacentLakeFragmentExists) failureRows += listOf(seed, transferId, result.region,
                                "shared lake boundary", "neighbor generation", "NOT_CHECKED_NO_GENERATED_NEIGHBOR",
                                "adjacent authoritative lake fragment generated", "neighbor missing", "neighbor required",
                                "lake=$lakeId")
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
                                }, join.terrainThresholdEdgeOverlapCount,
                                join.terrainThresholdEdgeSymmetricDifferenceCount,
                                if (join.terrainThresholdEdgeSymmetricDifferenceCount == 0 &&
                                    shoreline.terrainFloodMeasurement != null && other.terrainFloodMeasurement != null)
                                    "PASS_TERRAIN_THRESHOLD_EDGE_MASK" else "FAIL_OR_UNMEASURED_TERRAIN_THRESHOLD_EDGE",
                                join.sharedEdgeWetOverlapLengthM, join.sharedEdgeWetSymmetricDifferenceLengthM)
                                .joinToString(",") { csv(it.toString()) }
                            if (join.terrainThresholdEdgeSymmetricDifferenceCount != 0 ||
                                shoreline.terrainFloodMeasurement == null || other.terrainFloodMeasurement == null)
                                failureRows += listOf(seed, transferId, result.region, "shared lake boundary",
                                    "terrain threshold edge intersection", "FAIL_OR_UNMEASURED_TERRAIN_THRESHOLD_EDGE",
                                    "matching measured physical wet intervals", join.terrainThresholdEdgeSymmetricDifferenceCount,
                                    "0 subcell symmetric difference", "lake=$lakeId neighbor=${neighbor.region}")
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
                    if (resolvedLedger != null && kotlin.math.abs(resolvedLedger.residualM3PerYear) > 1.0)
                        failureRows += listOf(seed, transferId, region, "regional physical ledger", "regional conservation",
                            "FAIL_RESIDUAL", "0 m3/year residual", resolvedLedger.residualM3PerYear,
                            "existing regional tolerance", "Regional generation status=${result.status}")
                            .joinToString(",") { csv(it.toString()) }
                    regionalContract.regionalLakes.toSortedMap().forEach { (lakeId, lake) ->
                        val lakeMeasurement = independentlyMeasureLake(lakeId)
                        val lakeScope = lakeMeasurement.scope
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
                        val measurementKey = seed to lakeId
                        if (lakeMeasurementExported.add(measurementKey)) {
                            val measurement = lakeMeasurementCache[lakeId] ?: independentlyMeasureLake(lakeId)
                            val scope = measurement.scope
                            val balance = measurement.balance
                            if (!balance.passed) failureRows += listOf(seed, lakeId, "dependency closure", "logical lake balance",
                                lakeId, balance.measurementCompleteness, scope.expectedDirectInflow + scope.expectedUpstreamInflow,
                                balance.measuredInflowM3PerYear ?: "", "1 m3/year",
                                "External regions=${scope.externalRegions.size}; failed generated regions=${scope.failedRegions.size}; actual outlet measurement required")
                                .joinToString(",") { csv(it.toString()) }
                            val measuredUpstream = balance.measuredInflowM3PerYear?.minus(
                                scope.measuredLocalInflow + scope.measuredPortInflow
                            )
                            independentLakeLedgerRowsBySeedAndLake[measurementKey] = listOf(
                                seed, lakeId, "GENERATED_DEPENDENCY_CLOSURE_WITH_EXTERNAL_TERMS_EXPOSED",
                                scope.expectedDirectInflow, scope.measuredLocalInflow, scope.measuredPortInflow,
                                scope.expectedUpstreamInflow, measuredUpstream ?: "",
                                scope.externalSourcePrecipitation, scope.externalSourceLosses, scope.externalDirectInflow,
                                scope.expectedPrecipitation, scope.measuredPrecipitation,
                                scope.measuredPrecipitation - scope.expectedPrecipitation,
                                scope.expectedLosses, scope.measuredLosses,
                                scope.measuredLosses - scope.expectedLosses,
                                scope.expectedOutflow, balance.measuredOutflowM3PerYear ?: "",
                                balance.outflowDiscrepancyM3PerYear ?: "",
                                balance.inflowDiscrepancyM3PerYear ?: "",
                                balance.balanceResidualM3PerYear ?: "", balance.measurementCompleteness
                            ).joinToString(",") { csv(it.toString()) }
                            val dependencyRows = scope.requiredRegions.sorted().map { requiredRegion ->
                                val regionSourceCells = scope.sourceCells.count { partition.ownership.owner(it) == requiredRegion }
                                val regionSourcePrecipitation = graph.sources.filter { source ->
                                    source.physicalCellId?.let { it in scope.sourceCells && partition.ownership.owner(it) == requiredRegion } == true
                                }.sumOf { it.annualVolumeM3 }
                                val regionSourceLosses = graph.losses.filter { loss ->
                                    loss.nodeId.removePrefix("cell:").toIntOrNull()?.let { cell ->
                                        cell in scope.sourceCells && partition.ownership.owner(cell) == requiredRegion
                                    } == true
                                }.sumOf { it.annualVolumeM3 }
                                val incomingEdgesForLake = graph.edges.filter { it.to == "lake-node:$lakeId" && !it.from.startsWith("lake-node:") }
                                val regionEdges = incomingEdgesForLake.filter { edge ->
                                    val cells = edge.parentRasterPath + listOfNotNull(edge.parentCell) +
                                        listOfNotNull(edge.from.removePrefix("cell:").toIntOrNull())
                                    cells.filter { it in partition.ownership.byCell.indices }
                                        .any { partition.ownership.owner(it) == requiredRegion }
                                }
                                listOf(seed, lakeId, requiredRegion,
                                    if (requiredRegion in lakeFragmentRegionsById[lakeId].orEmpty()) "PHYSICAL_LAKE_FRAGMENT" else "CATCHMENT_ROUTE_OR_SOURCE",
                                    regionSourceCells, regionSourcePrecipitation, regionSourceLosses,
                                    regionEdges.sumOf { it.annualVolumeM3 },
                                    regionEdges.joinToString("|") { "${it.id}:${it.annualVolumeM3}" },
                                    requiredRegion in scope.generatedRegions,
                                    results[requiredRegion]?.let { "GENERATED_STATUS:${it.status}" } ?: "EXTERNAL_UNMEASURED_BOUNDARY")
                                    .joinToString(",") { csv(it.toString()) }
                            }
                            val completeness = balance.measurementCompleteness
                            lakeCompletenessRowsBySeedAndLake[measurementKey] = listOf(
                                seed, lakeId, "GENERATED_DEPENDENCY_CLOSURE_WITH_EXTERNAL_TERMS_EXPOSED",
                                scope.requiredRegions.size, scope.sourceCells.size, scope.generatedRegions.size,
                                scope.externalRegions.size, scope.failedRegions.size,
                                scope.externalSourcePrecipitation, scope.externalSourceLosses,
                                scope.externalDirectInflow, scope.measuredLocalInflow,
                                scope.upstreamLakeIds.joinToString("|"), completeness
                            ).joinToString(",") { csv(it.toString()) }
                            lakeDependencyRowsBySeedAndLake[measurementKey] = dependencyRows
                            lakeSourceRowsBySeedAndLake[measurementKey] = results.values.sortedBy { it.region }.map { sourceRegion ->
                                val portFlows = incomingPortFlowsRoutedToLake(sourceRegion, lakeId)
                                listOf(seed, lakeId, sourceRegion.region,
                                    scope.sourceCells.count { partition.ownership.owner(it) == sourceRegion.region },
                                    localSourceRunoffRoutedToLake(sourceRegion, lakeId),
                                    portFlows.first,
                                    portFlows.second,
                                    sourceRegion.status,
                                    "LOCAL_ROUTED_SOURCE_AND_PORT_TERMS;LAKE_CASCADE_TERMS_REMAIN_SEPARATE")
                                    .joinToString(",") { csv(it.toString()) }
                            }
                            graph.edges.filter { it.from == lakeNode }.sortedBy { it.id }.forEach { outEdge ->
                                val destinationLakeId = outEdge.to.removePrefix("lake-node:")
                                    .takeIf { outEdge.to.startsWith("lake-node:") }
                                // The graph edge is the canonical logical transfer identity. The
                                // measuredLakeCascades list is only the subset materialized for
                                // this region's generation closure; using membership in that
                                // subset as an identity check incorrectly marked out-of-closure
                                // graph cascades as missing transfers.
                                val canonicalCascadeId = canonicalLakeCascadeIdentity(
                                    outEdge.id, destinationLakeId, graph.edges.count { it.id == outEdge.id },
                                    destinationLakeId?.let { downstream -> graph.nodes.any { it.id == "lake-node:$downstream" } } == true
                                )
                                val portIdAliases = crossingPorts.count { port ->
                                    port.parentTransferId == outEdge.id || port.crossingId == outEdge.id || port.crossingId.startsWith("${outEdge.id}#")
                                }
                                val ownershipIdAliases = partition.lakeTransfers.count { it.id == outEdge.id }
                                val graphIdCount = graph.edges.count { it.id == outEdge.id }
                                val destinationValid = graph.nodes.any { it.id == outEdge.to }
                                val measuredOutflow = balance.measuredOutflowM3PerYear
                                val outflowDelta = measuredOutflow?.minus(outEdge.annualVolumeM3)
                                val identityStatus = when {
                                    graphIdCount != 1 -> "FAIL_DUPLICATE_CANONICAL_GRAPH_TRANSFER_ID"
                                    !destinationValid -> "FAIL_MISSING_CANONICAL_DESTINATION"
                                    portIdAliases > 0 || ownershipIdAliases > 0 -> "FAIL_DUPLICATE_TRANSFER_REPRESENTATION_ID"
                                    destinationLakeId != null && canonicalCascadeId == null -> "FAIL_MISSING_CANONICAL_CASCADE_TRANSFER"
                                    else -> "CANONICAL_TRANSFER_IDENTITY_VALID"
                                }
                                transferIdentityRowsBySeedAndEdge[seed to outEdge.id] = listOf(
                                    seed, outEdge.id, outEdge.from, outEdge.to, outEdge.type,
                                    destinationValid, graphIdCount,
                                    canonicalCascadeId ?: "",
                                    if (destinationLakeId != null) "LOGICAL_LAKE_CASCADE_NO_SPATIAL_RIVER_REQUIRED"
                                    else if (outEdge.parentRasterPath.size > 1) "SPATIAL_ROUTE_TRACE_METADATA"
                                    else "AUTHORITATIVE_OUTLET_EDGE",
                                    portIdAliases, ownershipIdAliases, measuredOutflow ?: "", outflowDelta ?: "",
                                    balance.measurementCompleteness, identityStatus
                                ).joinToString(",") { csv(it.toString()) }
                                if (identityStatus != "CANONICAL_TRANSFER_IDENTITY_VALID") failureRows += listOf(seed,
                                    outEdge.id, outEdge.from, "lake transfer identity", "canonical representation", identityStatus,
                                    "one canonical transfer and valid destination", canonicalCascadeId ?: "missing",
                                    "exact identity", "to=${outEdge.to}; physical aliases=$portIdAliases; ownership aliases=$ownershipIdAliases")
                                    .joinToString(",") { csv(it.toString()) }
                                if (destinationLakeId != null) {
                                    val downstreamMeasurement = lakeMeasurementCache[destinationLakeId]
                                        ?: independentlyMeasureLake(destinationLakeId)
                                    val downstreamMeasuredCascadeInflow = downstreamMeasurement.measuredUpstreamByLake[lakeId]
                                    val matchingRegionalEdges = results.values.flatMap { regional ->
                                        regional.regionalLakeGraph?.edges.orEmpty().filter { it.id == outEdge.id }
                                            .map { regional.region to it.annualVolumeM3PerYear }
                                    }
                                    val cascadeResidual = if (measuredOutflow != null && downstreamMeasuredCascadeInflow != null)
                                        downstreamMeasuredCascadeInflow - measuredOutflow else null
                                    val cascadeStatus = when {
                                        canonicalCascadeId == null -> "FAIL_MISSING_CANONICAL_CASCADE_TRANSFER"
                                        measuredOutflow == null || downstreamMeasuredCascadeInflow == null -> "UNQUALIFIED_INDEPENDENT_CASCADE_MEASUREMENT"
                                        kotlin.math.abs(cascadeResidual ?: Double.POSITIVE_INFINITY) > 1.0 -> "FAIL_CASCADE_SOURCE_DESTINATION_DISCREPANCY"
                                        identityStatus != "CANONICAL_TRANSFER_IDENTITY_VALID" -> identityStatus
                                        else -> "PASS_INDEPENDENT_CASCADE_TRANSFER"
                                    }
                                    cascadeAccountingRowsBySeedAndEdge[seed to outEdge.id] = listOf(
                                        seed, outEdge.id, lakeId, destinationLakeId,
                                        measuredOutflow ?: "", outEdge.annualVolumeM3,
                                        downstreamMeasuredCascadeInflow ?: "", cascadeResidual ?: "",
                                        balance.measurementCompleteness, downstreamMeasurement.balance.measurementCompleteness,
                                        matchingRegionalEdges.size, matchingRegionalEdges.map { it.second }.distinct().size,
                                        portIdAliases, ownershipIdAliases, cascadeStatus
                                    ).joinToString(",") { csv(it.toString()) }
                                    if (cascadeStatus != "PASS_INDEPENDENT_CASCADE_TRANSFER") failureRows += listOf(seed,
                                        outEdge.id, lakeId, "logical lake cascade", "independent transfer", cascadeStatus,
                                        outEdge.annualVolumeM3, measuredOutflow ?: "", "1 m3/year",
                                        "downstream=$destinationLakeId measured_in=${downstreamMeasuredCascadeInflow ?: "unavailable"}")
                                        .joinToString(",") { csv(it.toString()) }
                                }
                            }
                        }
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
                        val independentLakeBalance = lakeMeasurementCache[lakeId]?.balance
                        val independentOutflow = independentLakeBalance?.measuredOutflowM3PerYear
                        spillwayRows += listOf(seed, transferId, region, lakeId, lake.spillwayParentCells?.first ?: "",
                            lake.spillwayParentCells?.second ?: "", lake.spillwayDestinationParentCell ?: "",
                            outletChild ?: "", authoritativeOutflow, measuredOutflow ?: "", spillwayStatus,
                            spillwayEdgeValid, logicalCascadeValid, physicalCascadeHandoffValid, remoteSpillwayEdgeValid,
                            result.lakeSpillwayOutletNodeByLake[lakeId].orEmpty(),
                            independentOutflow ?: "",
                            independentOutflow?.minus(authoritativeOutflow) ?: "",
                            independentLakeBalance?.measurementCompleteness ?: "INDEPENDENT_MEASUREMENT_UNAVAILABLE")
                            .joinToString(",") { csv(it.toString()) }
                        if (independentLakeBalance?.passed != true || spillwayStatus !in setOf("PASS", "PASS_TERMINAL_LAKE",
                                "PASS_LOGICAL_LAKE_CASCADE", "PASS_CROSS_REGION_LAKE_CASCADE", "PASS_REMOTE_OUTLET_REGION"))
                            failureRows += listOf(seed, transferId, region, "regional spillway", "actual outlet measurement",
                                independentLakeBalance?.measurementCompleteness ?: spillwayStatus,
                                authoritativeOutflow, independentOutflow ?: "", "1 m3/year",
                                "lake=$lakeId outlet_node=${result.lakeSpillwayOutletNodeByLake[lakeId].orEmpty()}")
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
                            val contourAreaDelta = shoreline?.let { kotlin.math.abs(it.contourPolygonAreaM2 - it.floodedAreaM2) }
                            val contourGeometryAreaValid = shoreline?.fractionalAreaMatchesContour == true
                            val terrainMeasurement = shoreline?.terrainFloodMeasurement
                            val terrainAreaDelta = terrainMeasurement?.let {
                                kotlin.math.abs(it.floodedAreaM2 - footprint.authoritativeFloodedAreaM2)
                            }
                            val terrainAreaBound = terrainMeasurement?.let {
                                RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
                                    it.shorelineLengthM, result.cellSizeM / 4.0
                                )
                            }
                            val terrainGeometryValid = terrainAreaDelta != null && terrainAreaBound != null &&
                                terrainMeasurement?.seedCellCount?.let { it > 0 } == true && terrainAreaDelta <= terrainAreaBound + 1e-9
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
                                } && areaDelta != null && areaDelta <= shoreline.rasterizationAreaErrorBoundM2 + 1e-9 &&
                                contourGeometryAreaValid &&
                                terrainGeometryValid && shoreline.bathymetryAuditBySubcell.values.all { it.withinTerrainBudget }
                            val shorelineStatus = if (shoreline == null) "NOT_GENERATED_REGION_FAILURE:${result.status}"
                                else if (shoreline.maximumWetTerrainM?.let { it > lake.authoritativeSurfaceElevationM + 1e-9 } == true)
                                    "FAIL_WET_TERRAIN_ABOVE_SURFACE"
                                else if (areaDelta != null && areaDelta > shoreline.rasterizationAreaErrorBoundM2 + 1e-9)
                                    "FAIL_AREA_TOLERANCE"
                                else if (!contourGeometryAreaValid) "UNQUALIFIED_FRACTIONAL_GEOMETRY_AREA_MISMATCH"
                                else if (!terrainGeometryValid) "UNQUALIFIED_INDEPENDENT_TERRAIN_GEOMETRY"
                                else if (shoreline.bathymetryAuditBySubcell.values.any { !it.withinTerrainBudget }) "UNQUALIFIED_COMBINED_TERRAIN_BUDGET"
                                else if (shorelineValid) "PASS_WITH_RASTERIZATION_TOLERANCE" else "FAIL_SHORELINE_GEOMETRY"
                            shorelineRows += listOf(seed, transferId, region, lakeId, shoreline != null,
                                result.lakeShorelines.keys.sorted().joinToString("|"),
                                footprint.authoritativeFloodedAreaM2, measuredArea ?: "", areaDelta ?: "", relativeAreaDelta ?: "",
                                shoreline?.contourPolygonAreaM2 ?: "", contourAreaDelta ?: "", contourGeometryAreaValid,
                                shoreline?.rasterizationAreaErrorBoundM2 ?: "",
                                shoreline?.shorelineLengthM ?: "", shoreline?.connectedComponents ?: "",
                                footprint.fractionalShorelineCellCount, shoreline?.regionBoundaryIntersections ?: "",
                                shoreline?.shorelineSegments?.size ?: "", shoreline?.candidateSubcellCount ?: "",
                                shoreline?.minimumCandidateTerrainM ?: "", shoreline?.maximumCandidateTerrainM ?: "",
                                shoreline?.maximumWetTerrainM ?: "",
                                shoreline?.waterSurfaceElevationM ?: "",
                                shorelineStatus,
                                terrainMeasurement?.floodedAreaM2 ?: "", terrainAreaDelta ?: "", terrainAreaBound ?: "",
                                terrainMeasurement?.floodedCells?.size ?: "",
                                terrainMeasurement?.floodedCellsOutsideAuthoritativeFootprint ?: "",
                                terrainMeasurement?.floodedBoundaryCellCount ?: "",
                                terrainMeasurement?.minimumUniformRaiseToDryLeakM ?: "")
                                .joinToString(",") { csv(it.toString()) }
                            if (shorelineStatus != "PASS_WITH_RASTERIZATION_TOLERANCE") {
                                failureRows += listOf(seed, transferId, region, "regional lake shoreline", lakeId, shorelineStatus,
                                    footprint.authoritativeFloodedAreaM2, terrainMeasurement?.floodedAreaM2 ?: "",
                                    terrainAreaBound ?: "unavailable",
                                    "Terrain-threshold geometry failed; outside parent support=" +
                                        (terrainMeasurement?.floodedCellsOutsideAuthoritativeFootprint ?: "unmeasured") +
                                        "; flooded regional edge cells=" +
                                        (terrainMeasurement?.floodedBoundaryCellCount ?: "unmeasured") +
                                        "; uniform raise to dry leaked mask=" +
                                        (terrainMeasurement?.minimumUniformRaiseToDryLeakM ?: "unmeasured") + " m (outside-footprint change prohibited)")
                                    .joinToString(",") { csv(it.toString()) }
                            }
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
                                val audit = shoreline?.bathymetryAuditBySubcell?.get(cell)
                                if (audit != null) {
                                    val row = listOf(seed, transferId, region, lakeId, cell,
                                        audit.originalElevationM, audit.conditionedElevationM,
                                        audit.lakeBedCandidateElevationM, audit.finalLakeBedElevationM,
                                        audit.authoritativeWaterSurfaceM, audit.hydrologicalCorrectionM,
                                        audit.additionalBedCorrectionM, audit.totalEffectiveDisplacementM,
                                        audit.waterDepthM, if (audit.withinTerrainBudget) "PASS" else "UNQUALIFIED_BUDGET_OR_DEPTH")
                                        .joinToString(",") { csv(it.toString()) }
                                    bathymetryRows += row
                                    displacementRows += row
                                    if (!audit.withinTerrainBudget) failureRows += listOf(seed, transferId, region,
                                        "lake subcell", "combined_terrain_budget_and_water_depth", "UNQUALIFIED_BUDGET_OR_DEPTH",
                                        "total displacement <= 100 m and water depth > 0 m",
                                        "displacement=${audit.totalEffectiveDisplacementM} m; depth=${audit.waterDepthM} m",
                                        "100 m; positive depth", "lake=$lakeId subcell=$cell")
                                        .joinToString(",") { csv(it.toString()) }
                                }
                            }
                            shoreline?.fractionalCellPolygons.orEmpty().forEach { (cell, polygon) ->
                                polygon.forEachIndexed { vertex, point ->
                                    shorelinePolygonRows += listOf(seed, transferId, region, lakeId, cell, vertex,
                                        point.xM, point.yM).joinToString(",") { csv(it.toString()) }
                                }
                            }
                            shoreline?.bathymetryAuditBySubcell?.toSortedMap()?.forEach { (cell, audit) ->
                                val localCorrection = if (audit.isWetSubcell) audit.additionalBedCorrectionM
                                    else shoreline.terrainReconciliationCorrectionBySubcellM[cell] ?: 0.0
                                reconciliationRows += listOf(seed, transferId, region, lakeId, cell,
                                    audit.isWetSubcell, audit.originalElevationM, audit.conditionedElevationM,
                                    audit.finalLakeBedElevationM, audit.authoritativeWaterSurfaceM,
                                    audit.hydrologicalCorrectionM, localCorrection, audit.totalEffectiveDisplacementM,
                                    audit.waterDepthM,
                                    if (audit.withinTerrainBudget) "PASS" else "UNQUALIFIED_BUDGET_OR_WATER_SIDE")
                                    .joinToString(",") { csv(it.toString()) }
                            }
                            shoreline?.terrainFloodMeasurement?.let { measurement ->
                                val physicalContour = RegionalLakeShorelineRasterizer.rasterize(
                                    lakeId, shoreline.waterSurfaceElevationM, measurement.floodedCells,
                                    result.bounds, result.width * 4, result.height * 4,
                                    result.cellSizeM / 4.0
                                )
                                physicalContour.shorelineSegments.forEach { segment ->
                                    terrainShorelineRows += listOf(seed, transferId, region, lakeId,
                                        segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                                        .joinToString(",") { csv(it.toString()) }
                                }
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
                                item.lossesM3PerYear - item.lakeLossesM3PerYear,
                                when {
                                    region in lakeScope.generatedRegions && result.status == "PASS" -> "GENERATED_REGION_IN_DECLARED_LAKE_SCOPE"
                                    region in lakeScope.externalRegions -> "EXTERNAL_UNMEASURED_REGION"
                                    else -> "OUTSIDE_OR_FAILED_DECLARED_LAKE_SCOPE"
                                }, result.status, lakeMeasurement.balance.measurementCompleteness,
                                lakeScope.externalRegions.size, lakeScope.failedRegions.size)
                                .joinToString(",") { csv(it.toString()) }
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
                    val physicalState = regionalStateFingerprint(result, seed, hydrologyConfig, regionalConfig, routeHash)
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
                    val isolatedFingerprint = isolatedRouteHashes.getValue(region)
                    val isolatedHash = isolatedFingerprint.sha256
                    val reverseFingerprint = reverseRouteHashes.getValue(region)
                    val randomizedFingerprint = randomizedRouteHashes.getValue(region)
                    val deterministic = physicalState.sha256 == reverseFingerprint.sha256 &&
                        physicalState.sha256 == randomizedFingerprint.sha256 && physicalState.sha256 == isolatedFingerprint.sha256
                    stateFingerprintRows += listOf(seed, transferId, region, "FULL_REGIONAL_PHYSICAL_STATE", physicalState.sha256,
                        if (deterministic) "MATCHES_REVERSED_RANDOMIZED_ISOLATED" else "MISMATCH")
                        .joinToString(",") { csv(it.toString()) }
                    physicalState.components.toSortedMap().forEach { (component, hash) ->
                        stateComponentFingerprintRows += listOf(seed, transferId, region, component, hash)
                            .joinToString(",") { csv(it.toString()) }
                    }
                    listOf("reversed" to reverseFingerprint, "randomized" to randomizedFingerprint,
                        "isolated" to isolatedFingerprint).forEach { (comparison, fingerprint) ->
                        determinismDifferenceRows += listOf(seed, transferId, region, "FULL_REGIONAL_PHYSICAL_STATE",
                            physicalState.sha256, fingerprint.sha256, comparison,
                            if (physicalState.sha256 == fingerprint.sha256) "NO_DIFFERENCE" else "MISMATCH")
                            .joinToString(",") { csv(it.toString()) }
                        physicalState.components.toSortedMap().forEach { (component, canonicalHash) ->
                            val comparisonHash = fingerprint.components[component] ?: "MISSING_COMPONENT"
                            determinismDifferenceRows += listOf(seed, transferId, region, component, canonicalHash,
                                comparisonHash, comparison,
                                if (canonicalHash == comparisonHash) "NO_DIFFERENCE" else "MISMATCH")
                                .joinToString(",") { csv(it.toString()) }
                        }
                    }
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
                        val qualificationStatus = if (sharedBoundaryConstraintsReproducible) result.status else "UNQUALIFIED_SHARED_BOUNDARY_CONSTRAINT_REPRODUCIBILITY"
                        rows += listOf(seed.toString(), transferId, region.toString(), role,
                            qualificationStatus,
                            expected.toString(),
                            discrepancy?.toString() ?: "", result.drainage.regionalResidualM3PerYear.toString(),
                            result.drainage.maximumConditioningM.toString(), result.drainage.conditioningMode,
                            result.drainage.fillMaximumConditioningM.toString(), result.drainage.breachMaximumConditioningM.toString(),
                            maximumRaiseCell.toString(), result.mandatoryConnectionCount.toString(),
                            result.transitPathCells.size.toString(),
                            adaptiveVertices.toString(), adaptivePath, adaptiveConditioning.toString(),
                            noMandatoryConditioning?.toString() ?: "NOT_COMPARABLE", noAnchorsConditioning?.toString() ?: "NOT_COMPARABLE",
                            conditioningOrigin, hashContract(regionalContract, projectionHash), routeHash,
                            (deterministic && sharedBoundaryConstraintsReproducible).toString(), isolatedHash,
                            result.message.orEmpty(), localSourceRoutes.size.toString(), localSourceRouteVolumes,
                            localSourceRoutePaths).joinToString(",") { csv(it) }
                        if (qualificationStatus != "PASS" || !deterministic || !sharedBoundaryConstraintsReproducible) {
                            failureRows += listOf(seed, transferId, region, role, "regional_route", qualificationStatus, expected,
                                result.drainage.regionalResidualM3PerYear, "100m; existing regional tolerance",
                                "route_hash=$routeHash; deterministic=${deterministic && sharedBoundaryConstraintsReproducible}; ${result.message.orEmpty()}")
                                .joinToString(",") { csv(it.toString()) }
                        }
                    }
                }
                val renderStarted = System.nanoTime()
                writeStitchedMap(File(out, "seed-$seed-${transferId.replace(':', '-')}-stitched.png"), transfer, projected, results, 250)
                phasePerformanceRows.add(listOf(seed, transferId, "artifact_rendering", "per_transfer",
                    (System.nanoTime() - renderStarted) / 1e6, 0, 0, 0,
                    Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(), "COMPLETED").joinToString(","))
                val inputFingerprint = MessageDigest.getInstance("SHA-256").digest(
                    (projectionHash + results.values.sortedBy { it.region }.joinToString("|") { hashResult(it) }).toByteArray()
                ).joinToString("") { "%02x".format(it) }
                checkpointRows += listOf("phase3a4a-v1", sourceRevision, dirtyWorktreeFingerprint,
                    "cellSize=16000;terrainStep=250;configuration=existing", seed, transferId,
                    inputFingerprint, "TRANSFER_EXPORTS_COMPLETED", "RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE")
                    .joinToString(",") { csv(it.toString()) }
                val checkpointTemp = File(out, "qualification-checkpoints.csv.tmp")
                checkpointTemp.writeText(checkpointRows.joinToString("\n") + "\n")
                java.nio.file.Files.move(checkpointTemp.toPath(), File(out, "qualification-checkpoints.csv").toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            }
        }
        File(out, "transit-replay.csv").writeText(rows.joinToString("\n") + "\n")
        File(out, "failure-inventory.csv").writeText(failureRows.joinToString("\n") + "\n")
        File(out, "validation-inventory.csv").writeText(
            File("phase3a4a-validation-inventory.csv").takeIf { it.isFile }?.readText()
                ?: "gate,invariant,classification,status\nvalidation inventory source,not found in working directory,diagnostic,UNAVAILABLE\n"
        )
        File(out, "cross-region-elevation.csv").writeText(crossElevationRows.joinToString("\n") + "\n")
        File(out, "lake-contracts.csv").writeText(lakeContractRows.joinToString("\n") + "\n")
        File(out, "regional-lake-fragment-ledger.csv").writeText(lakeFragmentRows.joinToString("\n") + "\n")
        File(out, "lake-source-provenance.csv").writeText(lakeProvenanceRows.joinToString("\n") + "\n")
        File(out, "lake-footprint-validation.csv").writeText(lakeFootprintRows.joinToString("\n") + "\n")
        File(out, "shoreline-geometry-validation.csv").writeText(shorelineRows.joinToString("\n") + "\n")
        File(out, "lake-boundary-validation.csv").writeText(lakeBoundaryRows.joinToString("\n") + "\n")
        shorelineSegmentRows.close()
        terrainStitchedSegmentRows.close()
        terrainShorelineRows.close()
        shorelineCoverageRows.close()
        shorelinePolygonRows.close()
        lakeConditioningRows.close()
        bathymetryRows.close()
        displacementRows.close()
        reconciliationRows.close()
        File(out, "lake-auxiliary-regions.csv").writeText(auxiliaryRegionRows.joinToString("\n") + "\n")
        File(out, "lake-auxiliary-determinism.csv").writeText(auxiliaryDeterminismRows.joinToString("\n") + "\n")
        File(out, "lake-spillway-source-reconstruction.csv").writeText(spillwayReconstructionRows.joinToString("\n") + "\n")
        File(out, "lake-stitched-shoreline-segments.csv").writeText(stitchedShorelineRows.joinToString("\n") + "\n")
        File(out, "lake-stitched-geometry-validation.csv").writeText(stitchedGeometryRows.joinToString("\n") + "\n")
        File(out, "terrain-stitched-geometry-validation.csv").writeText(terrainStitchedGeometryRows.joinToString("\n") + "\n")
        File(out, "lake-inflow-validation.csv").writeText(lakeInflowRows.joinToString("\n") + "\n")
        File(out, "spillway-validation.csv").writeText(spillwayRows.joinToString("\n") + "\n")
        File(out, "spillway-measurement-validation.csv").writeText(spillwayRows.joinToString("\n") + "\n")
        File(out, "lake-transfer-identity-validation.csv").writeText(
            "seed,canonical_transfer_id,from_node,to_node,edge_type,destination_valid,graph_edge_id_count,canonical_cascade_transfer_id,route_semantics,physical_port_alias_count,ownership_accounting_alias_count,measured_outflow_m3_y,outflow_discrepancy_m3_y,measurement_completeness,identity_status\n" +
                transferIdentityRowsBySeedAndEdge.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.joinToString("\n") + "\n"
        )
        File(out, "cascade-accounting-validation.csv").writeText(
            "seed,canonical_transfer_id,upstream_lake_id,downstream_lake_id,measured_upstream_discharge_m3_y,expected_edge_volume_m3_y,measured_downstream_cascade_inflow_m3_y,cascade_discrepancy_m3_y,upstream_measurement_status,downstream_measurement_status,regional_edge_representations,distinct_regional_edge_volumes,physical_port_alias_count,ownership_accounting_alias_count,validation_status\n" +
                cascadeAccountingRowsBySeedAndEdge.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.joinToString("\n") + "\n"
        )
        File(out, "effective-graph-validation.csv").writeText(effectiveGraphValidationRows.joinToString("\n") + "\n")
        File(out, "shared-boundary-constraint-validation.csv").writeText(sharedBoundaryConstraintRows.joinToString("\n") + "\n")
        File(out, "lake-connectivity.csv").writeText(lakeConnectivityRows.joinToString("\n") + "\n")
        File(out, "lake-parent-l1-destinations.csv").writeText(lakeParentChildRows.joinToString("\n") + "\n")
        File(out, "regional-routing-context.csv").writeText(regionalRoutingContextRows.joinToString("\n") + "\n")
        File(out, "regional-water-ledger.csv").writeText(resolvedWaterLedgerRows.joinToString("\n") + "\n")
        File(out, "lake-water-ledger.csv").writeText(listOf(
            "seed,lake_id,surface_elevation_m,lake_precipitation_m3_y,lake_losses_m3_y,authoritative_graph_inflow_m3_y,authoritative_graph_outflow_m3_y,storage_change_m3_y,authoritative_graph_balance_residual_m3_y,incoming_edges,outgoing_edges,measurement_status",
            *lakeLedgerRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.toTypedArray()
        ).joinToString("\n") + "\n")
        File(out, "independent-lake-water-ledger.csv").writeText(
            "seed,lake_id,measurement_scope,expected_direct_inflow_m3_y,measured_local_terrestrial_inflow_m3_y,measured_physical_port_inflow_m3_y,expected_upstream_lake_inflow_m3_y,measured_upstream_lake_inflow_m3_y,external_expected_source_precipitation_m3_y,external_expected_source_losses_m3_y,external_expected_lake_inflow_m3_y,expected_lake_precipitation_m3_y,measured_lake_precipitation_m3_y,lake_precipitation_discrepancy_m3_y,expected_lake_losses_m3_y,measured_lake_losses_m3_y,lake_loss_discrepancy_m3_y,expected_outflow_m3_y,measured_outflow_m3_y,outflow_discrepancy_m3_y,inflow_discrepancy_m3_y,balance_residual_m3_y,measurement_completeness\n" +
                independentLakeLedgerRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.joinToString("\n") + "\n"
        )
        File(out, "lake-measurement-completeness.csv").writeText(
            "seed,lake_id,measurement_scope,required_catchment_regions,physical_source_cells,generated_dependency_regions,external_unmeasured_regions,failed_generated_dependency_regions,external_expected_source_precipitation_m3_y,external_expected_source_losses_m3_y,external_expected_lake_inflow_m3_y,measured_local_routed_source_m3_y,upstream_lake_ids,measurement_completeness\n" +
                lakeCompletenessRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.joinToString("\n") + "\n"
        )
        File(out, "lake-dependency-closure.csv").writeText(
            "seed,lake_id,dependency_region,dependency_role,physical_source_cells,expected_source_precipitation_m3_y,expected_source_losses_m3_y,expected_direct_lake_inflow_m3_y,incoming_graph_edge_id_volumes,generated,status\n" +
                lakeDependencyRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second }))
                    .values.flatten().joinToString("\n") + "\n"
        )
        File(out, "lake-source-contributions.csv").writeText(
            "seed,lake_id,region,physical_source_cells,measured_local_routed_source_m3_y,measured_incoming_port_flow_m3_y,expected_incoming_port_flow_m3_y,regional_generation_status,measurement_scope\n" +
                lakeSourceRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second }))
                    .values.flatten().joinToString("\n") + "\n"
        )
        File(out, "phase-performance.csv").writeText(phasePerformanceRows.joinToString("\n") + "\n")
        File(out, "generation-dependency-metrics.csv").writeText(dependencyMetricRows.joinToString("\n") + "\n")
        File(out, "regional-state-fingerprints.csv").writeText(stateFingerprintRows.joinToString("\n") + "\n")
        File(out, "regional-state-component-fingerprints.csv").writeText(stateComponentFingerprintRows.joinToString("\n") + "\n")
        File(out, "determinism-component-differences.csv").writeText(determinismDifferenceRows.joinToString("\n") + "\n")
        File(out, "stitched-water-ledger.csv").writeText(stitchedLedgerRows.joinToString("\n") + "\n")
        File(out, "README.md").writeText("""# Phase 3A.4a qualification replay

This replay evaluates the selected Phase 3A.2d transfer set at 16 km / 250 m with the existing terrain detail configuration. `transit-replay.csv` and `failure-inventory.csv` retain original transfer outcomes; `lake-auxiliary-regions.csv` reports additional regions generated for lake footprints and lake graph paths separately. Ownership transfers remain accounting edges; physical ports come from ordered spatial crossings. `route_hash` fingerprints routing, source allocation, conditioned elevation, resolved flow, connectors, lake coverage, bathymetry, shoreline and ledger state. Shared-boundary constraints are independently re-derived from fresh reverse-order support-region generation.

`lake-boundary-validation.csv` reports authoritative identity/surface and canonical edge-grid comparisons. `lake-stitched-geometry-validation.csv` and `lake-stitched-shoreline-segments.csv` describe contours reconstructed from the union of generated regional fine masks. Stitched PNGs include original and conditioned terrain, conditioning differences, authoritative parent and refined lake footprints, adaptive patches, effective flow, bed corrections, and lake inflow/spillway locations. Per-cell CSVs retain terrain, flow, and lake fractions.

`independent-lake-water-ledger.csv`, `lake-measurement-completeness.csv`, `lake-dependency-closure.csv`, and `lake-source-contributions.csv` separate measured contributions from expected graph terms and expose external dependency regions. `spillway-measurement-validation.csv`, `cascade-accounting-validation.csv`, and `lake-transfer-identity-validation.csv` keep outlet measurement and transfer identity explicit. Bathymetry and shoreline CSVs contain per-cell terrain displacement and connected terrain-threshold area measurements. A passing transit row does not qualify every auxiliary region or a full lake catchment. Incomplete closure, missing measured outlet flow, shoreline mismatch, and terrain-budget/depth conflict remain blockers.

`phase-performance.csv` and `generation-dependency-metrics.csv` time world/graph/partition setup, regional generation, lake closure, and rendering. `qualification-checkpoints.csv` is atomically updated after each transfer, but currently records `RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE`; it is not a safe resume facility. Visual artifacts are diagnostic and do not determine acceptance. See the repository `phase3a4a-correctness-audit.md` for the measured verdict and remaining gates.

Large streamed per-cell CSV exports may use the `.csv.gz` suffix in compressed qualification runs. These are standard gzip-compressed UTF-8 CSV files and preserve every exported row and column.
""")
    }

    /** Sums locally routed terrestrial runoff reaching a generated logical lake terminal. */
    private fun localSourceRunoffRoutedToLake(result: RegionalTerrainResult, lakeId: String): Double {
        val terminalLakeByCell = result.regionalLakeGraph?.edges.orEmpty()
            .filter { it.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW }
            .associate { it.fromNode.removePrefix("cell:").toInt() to it.toNode.removePrefix("lake-node:") }
        if (terminalLakeByCell.isEmpty()) return 0.0
        fun terminal(start: Int): Int? {
            val seen = hashSetOf<Int>()
            var at = start
            while (at in result.drainage.downstream.indices && seen.add(at)) {
                val next = result.drainage.downstream[at]
                if (next < 0) return at
                at = next
            }
            return null
        }
        return result.localNetRunoffM3PerYear.indices.sumOf { source ->
            val runoff = result.localNetRunoffM3PerYear[source]
            if (runoff <= 0.0) return@sumOf 0.0
            if (terminal(source)?.let(terminalLakeByCell::get) == lakeId) runoff else 0.0
        }
    }

    /** Keeps spatial port flows separate and includes only ports whose local route reaches this lake. */
    private fun incomingPortFlowsRoutedToLake(result: RegionalTerrainResult, lakeId: String): Pair<Double, Double> {
        val terminalLakeByCell = result.regionalLakeGraph?.edges.orEmpty()
            .filter { it.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW }
            .associate { it.fromNode.removePrefix("cell:").toInt() to it.toNode.removePrefix("lake-node:") }
        fun terminal(start: Int): Int? {
            val seen = hashSetOf<Int>()
            var at = start
            while (at in result.drainage.downstream.indices && seen.add(at)) {
                val next = result.drainage.downstream[at]
                if (next < 0) return at
                at = next
            }
            return null
        }
        val incoming = result.physicalBoundaryPorts.filter { port ->
            port.direction == "IN" && terminal(port.routingEntryChildCell)?.let(terminalLakeByCell::get) == lakeId
        }
        return incoming.sumOf { result.actualBoundaryFlowByPort[it.crossingId] ?: 0.0 } to
            incoming.sumOf { result.expectedBoundaryFlowByPort[it.crossingId] ?: 0.0 }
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
        lakeId: String,
        terrainThreshold: Boolean = false
    ): StitchedLakeShoreline? {
        if (terrainThreshold && results.any { result ->
                result.lakeShorelines.containsKey(lakeId) && result.lakeShorelines[lakeId]?.terrainFloodMeasurement == null
            }) return null
        val fragments = results.mapNotNull { result -> result.lakeShorelines[lakeId]?.let { result to it } }
        if (fragments.isEmpty()) return null
        val wet = linkedSetOf<Pair<Int, Int>>()
        val fineCellSize = fragments.first().first.cellSizeM / 4.0
        fragments.forEach { (result, geometry) ->
            val localFineWidth = result.width * 4
            val originX = kotlin.math.round(result.bounds.minX / fineCellSize).toInt()
            val originY = kotlin.math.round(result.bounds.minY / fineCellSize).toInt()
            val localMask = if (terrainThreshold) geometry.terrainFloodMeasurement!!.floodedCells else geometry.wetL1Cells
            localMask.forEach { cell ->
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

    internal fun hashResult(result: RegionalTerrainResult): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun doubles(values: DoubleArray) = values.forEach { digest.update(java.nio.ByteBuffer.allocate(8).putLong(it.toBits()).array()) }
        digest.update("HDR|${result.region}|${result.bounds.minX.toBits()}|${result.bounds.minY.toBits()}|${result.bounds.maxX.toBits()}|${result.bounds.maxY.toBits()}|${result.cellSizeM}|${result.width}|${result.height}|${result.status}|${result.graphIdentity}\n".toByteArray())
        result.drainage.downstream.forEach { digest.update(java.nio.ByteBuffer.allocate(4).putInt(it).array()) }
        doubles(result.parentElevationM); doubles(result.originalElevationM)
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
        result.inheritedRiverCells.sorted().forEach { digest.update("IR|$it\n".toByteArray()) }
        result.routingAnchorByChild?.forEachIndexed { cell, anchor -> digest.update("RA|$cell|$anchor\n".toByteArray()) }
        result.expectedTerminalByChild?.forEachIndexed { cell, terminal -> digest.update("ET|$cell|$terminal\n".toByteArray()) }
        result.mandatoryDownstream.toSortedMap().forEach { (cell, target) -> digest.update("MD|$cell|$target\n".toByteArray()) }
        result.parentCellToChild.toSortedMap().forEach { (parent, child) -> digest.update("PC|$parent|$child\n".toByteArray()) }
        result.importedBoundaryFlowByChild.toSortedMap().forEach { (cell, flow) -> digest.update("IC|$cell|${flow.toBits()}\n".toByteArray()) }
        result.importedBoundaryFlowByTransfer.toSortedMap().forEach { (id, flow) -> digest.update("IT|$id|${flow.toBits()}\n".toByteArray()) }
        result.lakeInflowByTerminalCellM3PerYear.toSortedMap().forEach { (cell, flow) -> digest.update("LI|$cell|${flow.toBits()}\n".toByteArray()) }
        result.lakeInflowByLakeM3PerYear.toSortedMap().forEach { (lake, flow) -> digest.update("LIL|$lake|${flow.toBits()}\n".toByteArray()) }
        result.resolvedWaterLedger?.let { ledger ->
            digest.update(("WL|${ledger.landPrecipitationM3PerYear.toBits()}|${ledger.lakePrecipitationM3PerYear.toBits()}|" +
                "${ledger.landLossesM3PerYear.toBits()}|${ledger.lakeLossesM3PerYear.toBits()}|" +
                "${ledger.physicalBoundaryInflowM3PerYear.toBits()}|${ledger.transitInflowM3PerYear.toBits()}|" +
                "${ledger.lakeSpillwayInflowM3PerYear.toBits()}|${ledger.lakeAccountingInflowM3PerYear.toBits()}|" +
                "${ledger.physicalBoundaryOutflowM3PerYear.toBits()}|${ledger.transitOutflowM3PerYear.toBits()}|" +
                "${ledger.lakeAccountingOutflowM3PerYear.toBits()}|${ledger.terminalDischargeM3PerYear.toBits()}|" +
                "${ledger.residualM3PerYear.toBits()}\n").toByteArray())
        }
        result.physicalBoundaryPorts.sortedWith(compareBy({ it.crossingId }, { it.direction })).forEach { p ->
            digest.update("P|${p.transferId}|${p.crossingId}|${p.crossingSequenceIndex}|${p.crossingX_M.toBits()}|${p.crossingY_M.toBits()}|${p.direction}|${p.annualVolumeM3PerYear.toBits()}|${p.fromCell}|${p.toCell}|${p.adjacentChildCell}|${p.drainageDestinationChildCell}|${p.routingEntryChildCell}|${p.adaptiveConnectorPath.joinToString(";")}\n".toByteArray())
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
        result.lakeSpillwayOutflowM3PerYear.toSortedMap().forEach { (lakeId, volume) ->
            digest.update("LO|$lakeId|${volume.toBits()}|${result.lakeSpillwayOutletChildByLake[lakeId]}|${result.lakeSpillwayOutletNodeByLake[lakeId]}\n".toByteArray())
        }
        result.refinedLakeFootprints.toSortedMap().forEach { (lakeId, footprint) ->
            digest.update("LF|$lakeId|${footprint.authoritativeFloodedAreaM2.toBits()}|${footprint.refinedFloodedAreaM2.toBits()}|${footprint.connectedComponents}|${footprint.geometryValid}\n".toByteArray())
            footprint.floodedCoverageByL1Cell.toSortedMap().forEach { (cell, fraction) ->
                digest.update("LFC|$lakeId|$cell|${fraction.toBits()}\n".toByteArray())
            }
            footprint.authoritativeParentFractions.toSortedMap().forEach { (cell, fraction) ->
                digest.update("LFP|$lakeId|$cell|${fraction.toBits()}|${footprint.parentCellOwnership[cell]}\n".toByteArray())
            }
        }
        result.adaptiveRefinementPatches.sortedBy { it.coarseCell }.forEach { patch ->
            digest.update("RP|${patch.coarseCell}|${patch.level}\n".toByteArray())
            patch.nodes.sortedBy { it.id }.forEach { node ->
                digest.update("RN|${node.id}|${node.xM.toBits()}|${node.yM.toBits()}|${node.cellSizeM.toBits()}|${node.elevationM.toBits()}|${node.conditionedElevationM.toBits()}|${node.precipitationM3PerYear.toBits()}|${node.lossesM3PerYear.toBits()}|${node.runoffM3PerYear.toBits()}\n".toByteArray())
                node.sourceContributions.sortedWith(compareBy({ it.parentCell }, { it.destinationId })).forEach { contribution ->
                    digest.update("RSC|${contribution.parentCell}|${contribution.destinationId}|${contribution.runoffM3PerYear.toBits()}\n".toByteArray())
                }
            }
            patch.connectors.sortedBy { it.crossingId }.forEach { connector ->
                digest.update("RC|${connector.crossingId}|${connector.nodeId}|${connector.xM.toBits()}|${connector.yM.toBits()}|${connector.volumeM3PerYear.toBits()}|${connector.source}|${connector.destination}\n".toByteArray())
            }
        }
        result.adaptiveFlowPaths.sortedBy { it.flowId }.forEach { path ->
            digest.update("RF|${path.flowId}|${path.destinationId}|${path.volumeM3PerYear.toBits()}|${path.importedTransit}|${path.coarseTransitionChildCell}|${path.path.joinToString(";")}|${path.coarseContinuationChildCells.joinToString(";")}\n".toByteArray())
        }
        result.regionalLakeGraph?.let { lakeGraph ->
            lakeGraph.nodes.sorted().forEach { digest.update("LGN|$it\n".toByteArray()) }
            lakeGraph.edges.sortedBy { it.id }.forEach { edge ->
                digest.update("LGE|${edge.id}|${edge.fromNode}|${edge.toNode}|${edge.kind}|${edge.annualVolumeM3PerYear.toBits()}\n".toByteArray())
            }
        }
        result.lakeShorelines.toSortedMap().forEach { (lakeId, geometry) ->
            digest.update("LS|$lakeId|${geometry.waterSurfaceElevationM.toBits()}|${geometry.floodedAreaM2.toBits()}|${geometry.shorelineLengthM.toBits()}|${geometry.connectedComponents}|${geometry.regionBoundaryIntersections}|${geometry.maximumBedCorrectionM.toBits()}|${geometry.rasterizationAreaErrorBoundM2.toBits()}\n".toByteArray())
            geometry.wetL1Cells.sorted().forEach { digest.update("LW|$lakeId|$it\n".toByteArray()) }
            geometry.wetSubcellCoverage.toSortedMap().forEach { (cell, fraction) ->
                digest.update("LC|$lakeId|$cell|${fraction.toBits()}\n".toByteArray())
            }
            geometry.fractionalCellPolygons.toSortedMap().forEach { (cell, polygon) ->
                digest.update("LCP|$lakeId|$cell|${polygon.joinToString(";") { "${it.xM.toBits()},${it.yM.toBits()}" }}\n".toByteArray())
            }
            geometry.submergedBedElevationM.toSortedMap().forEach { (cell, elevation) ->
                digest.update("LB|$lakeId|$cell|${elevation.toBits()}\n".toByteArray())
            }
            geometry.bathymetryAuditBySubcell.toSortedMap().forEach { (cell, audit) ->
                digest.update(("BA|$lakeId|$cell|${audit.originalElevationM.toBits()}|${audit.conditionedElevationM.toBits()}|" +
                    "${audit.lakeBedCandidateElevationM.toBits()}|${audit.finalLakeBedElevationM.toBits()}|" +
                    "${audit.authoritativeWaterSurfaceM.toBits()}|${audit.totalEffectiveDisplacementM.toBits()}|" +
                    "${audit.waterDepthM.toBits()}|${audit.isWetSubcell}|${audit.withinTerrainBudget}\n").toByteArray())
            }
            geometry.terrainReconciliationCorrectionBySubcellM.toSortedMap().forEach { (cell, correction) ->
                digest.update("LRC|$lakeId|$cell|${correction.toBits()}\n".toByteArray())
            }
            geometry.terrainFloodMeasurement?.let { measurement ->
                digest.update("TF|$lakeId|${measurement.floodedAreaM2.toBits()}|${measurement.shorelineLengthM.toBits()}|${measurement.seedCellCount}|${measurement.floodedCellsOutsideAuthoritativeFootprint}|${measurement.floodedBoundaryCellCount}|${measurement.minimumUniformRaiseToDryLeakM.toBits()}\n".toByteArray())
                measurement.floodedCells.sorted().forEach { digest.update("TC|$lakeId|$it\n".toByteArray()) }
            }
            geometry.shorelineSegments.forEach { segment ->
                digest.update("LE|$lakeId|${segment.x1M.toBits()}|${segment.y1M.toBits()}|${segment.x2M.toBits()}|${segment.y2M.toBits()}\n".toByteArray())
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Canonical subsystem hashes for explaining a full-state mismatch. Floating values use raw IEEE bits. */
    internal fun hashResultComponents(
        result: RegionalTerrainResult,
        seed: Long,
        hydrologyConfig: HydrologyConfig,
        config: RegionalTerrainConfig
    ): Map<String, String> {
        fun component(name: String, records: ( (String) -> Unit ) -> Unit): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val emit: (String) -> Unit = { record ->
                digest.update(record.toByteArray(Charsets.UTF_8)); digest.update('\n'.code.toByte())
            }
            emit("component=$name;schema=regional-state-v1")
            records(emit)
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        fun bits(value: Double) = value.toBits().toString(16)
        fun array(name: String, values: DoubleArray, emit: (String) -> Unit) {
            emit("array=$name;size=${values.size}")
            values.forEachIndexed { index, value -> emit("$name|$index|${bits(value)}") }
        }
        fun intArray(name: String, values: IntArray, emit: (String) -> Unit) {
            emit("int-array=$name;size=${values.size}")
            values.forEachIndexed { index, value -> emit("$name|$index|$value") }
        }
        val runConfig = listOf(seed, result.cellSizeM, result.width, result.height,
            hydrologyConfig.cellSizeMeters.toBits(), hydrologyConfig.elevationRangeMeters.toBits(),
            hydrologyConfig.depressionMinDepthMeters.toBits(), hydrologyConfig.minimumLakeAreaCells,
            hydrologyConfig.minimumLakeDepthMeters.toBits(), hydrologyConfig.lakeInfiltrationMmPerYear.toBits(),
            hydrologyConfig.minimumRiverDischargeM3PerYear.toBits(), hydrologyConfig.maximumRiverSources,
            config.detail2KmPeakAmplitudeM.toBits(), config.detail1KmPeakAmplitudeM.toBits(),
            config.maxConditioningM.toBits(), config.riverThresholdM3PerYear.toBits()).joinToString("|")
        val identity = component("run_identity") { emit ->
            emit("seed=$seed|config=$runConfig|region=${result.region}|bounds=" +
                listOf(result.bounds.minX, result.bounds.minY, result.bounds.maxX, result.bounds.maxY)
                    .joinToString(",") { bits(it) })
            emit("status=${result.status}|graph=${result.graphIdentity}")
        }
        val terrainAndSources = component("terrain_and_sources") { emit ->
            emit("boundary_volume_discrepancy=${bits(result.boundaryVolumeDiscrepancyM3PerYear)}")
            emit("mandatory_connection_count=${result.mandatoryConnectionCount}")
            array("parent_elevation", result.parentElevationM, emit)
            array("original_elevation", result.originalElevationM, emit)
            array("conditioned_elevation", result.conditionedElevationM, emit)
            array("precipitation", result.precipitationM3PerYear, emit)
            array("losses", result.lossesM3PerYear, emit)
            array("local_runoff", result.localNetRunoffM3PerYear, emit)
            result.physicalSourceParentsByChild.toSortedMap().forEach { (child, parents) ->
                emit("source_parents|$child|${parents.sorted().joinToString(",")}")
            }
            result.resolvedWaterLedger?.let { ledger -> emit("water_ledger|" + listOf(
                ledger.landPrecipitationM3PerYear, ledger.lakePrecipitationM3PerYear,
                ledger.landLossesM3PerYear, ledger.lakeLossesM3PerYear,
                ledger.physicalBoundaryInflowM3PerYear, ledger.transitInflowM3PerYear,
                ledger.lakeSpillwayInflowM3PerYear, ledger.lakeAccountingInflowM3PerYear,
                ledger.physicalBoundaryOutflowM3PerYear, ledger.transitOutflowM3PerYear,
                ledger.lakeAccountingOutflowM3PerYear, ledger.terminalDischargeM3PerYear,
                ledger.residualM3PerYear).joinToString("|") { bits(it) }) }
        }
        val routing = component("drainage_and_destinations") { emit ->
            emit("drainage_status=${result.drainage.status}|conditioning_mode=${result.drainage.conditioningMode}|" +
                "max_conditioning=${bits(result.drainage.maximumConditioningM)}|fill=${bits(result.drainage.fillMaximumConditioningM)}|" +
                "breach=${bits(result.drainage.breachMaximumConditioningM)}|regional_residual=${bits(result.drainage.regionalResidualM3PerYear)}")
            intArray("downstream", result.drainage.downstream, emit)
            array("accumulation", result.drainage.accumulationM3PerYear, emit)
            array("node_residual", result.drainage.nodeResidualM3PerYear, emit)
            result.drainage.terminalCells.sorted().forEach { emit("terminal|$it") }
            result.drainage.riverCells.sorted().forEach { emit("river|$it") }
            result.inheritedRiverCells.sorted().forEach { emit("inherited_river|$it") }
            result.transitPathCells.sorted().forEach { emit("transit_path|$it") }
            result.routingAnchorByChild?.let { intArray("routing_anchor", it, emit) }
            result.expectedTerminalByChild?.let { intArray("expected_terminal", it, emit) }
            result.mandatoryDownstream.toSortedMap().forEach { (from, to) -> emit("mandatory|$from|$to") }
            result.parentCellToChild.toSortedMap().forEach { (parent, child) -> emit("parent_child|$parent|$child") }
            result.authoritativeDestinationByAnchor.toSortedMap().forEach { (anchor, child) -> emit("authority_destination|$anchor|$child") }
            result.logicalDestinationByAnchor.toSortedMap().forEach { (anchor, destination) -> emit("logical_destination|$anchor|$destination") }
        }
        val portsAndConnectors = component("physical_ports_and_connectors") { emit ->
            result.actualBoundaryFlowByChild.toSortedMap().forEach { (cell, value) -> emit("actual_child_flow|$cell|${bits(value)}") }
            result.expectedBoundaryFlowByChild.toSortedMap().forEach { (cell, value) -> emit("expected_child_flow|$cell|${bits(value)}") }
            result.importedBoundaryFlowByChild.toSortedMap().forEach { (cell, value) -> emit("imported_child_flow|$cell|${bits(value)}") }
            result.importedBoundaryFlowByTransfer.toSortedMap().forEach { (id, value) -> emit("imported_transfer_flow|$id|${bits(value)}") }
            result.actualBoundaryFlowByPort.toSortedMap().forEach { (id, value) -> emit("actual_port_flow|$id|${bits(value)}") }
            result.expectedBoundaryFlowByPort.toSortedMap().forEach { (id, value) -> emit("expected_port_flow|$id|${bits(value)}") }
            result.physicalBoundaryPorts.sortedWith(compareBy({ it.crossingId }, { it.direction })).forEach { p ->
                emit("port|${p.transferId}|${p.crossingId}|${p.crossingSequenceIndex}|${bits(p.crossingX_M)}|${bits(p.crossingY_M)}|${p.direction}|${bits(p.annualVolumeM3PerYear)}|${p.fromCell}|${p.toCell}|${p.adjacentChildCell}|${p.drainageDestinationChildCell}|${p.routingEntryChildCell}|${p.intermediateRegions.joinToString(";")}|${p.adaptiveConnectorPath.joinToString(";")}")
            }
            result.spatialFlowContract?.ports.orEmpty().sortedBy { it.crossingId }.forEach { p ->
                emit("authority_port|${p.crossingId}|${bits(p.xM)}|${bits(p.yM)}|${bits(p.annualVolumeM3PerYear)}|${p.parentFromCell}|${p.parentToCell}|${p.parentDrainageDestination}")
            }
            result.spatialFlowContract?.transitSegments.orEmpty().sortedBy { it.fromPortId }.forEach { emit("transit_segment|$it") }
            result.spatialFlowContract?.ownershipTransfers.orEmpty().sortedBy { it.id }.forEach { t ->
                emit("ownership_transfer|${t.id}|${t.fromCell}|${t.toCell}|${t.fromRegion}|${t.toRegion}|${bits(t.annualVolumeM3)}|${bits(t.crossingX_M)}|${bits(t.crossingY_M)}|${t.intermediateRegions.joinToString(";")}|${t.crossings.joinToString(";")}")
            }
            result.typedAdaptiveConnectorRoutes.sortedBy { it.crossingId }.forEach { route ->
                emit("typed_route|${route.crossingId}|${route.terminalChildCell}|${bits(route.volumeM3PerYear)}|${bits(route.crossingConditionedElevationM)}")
                route.vertices.forEach { v -> emit("typed_vertex|${v.id}|${bits(v.xM)}|${bits(v.yM)}|${bits(v.originalElevationM)}|${bits(v.conditionedElevationM)}") }
            }
            result.sharedBoundaryElevationByCrossing.toSortedMap().forEach { (id, elevation) -> emit("shared_elevation|$id|${bits(elevation)}") }
        }
        val adaptive = component("adaptive_refinement") { emit ->
            result.adaptiveRefinementPatches.sortedBy { it.coarseCell }.forEach { patch ->
                emit("patch|${patch.coarseCell}|${patch.level}")
                patch.nodes.sortedBy { it.id }.forEach { node ->
                    emit("node|${node.id}|${bits(node.xM)}|${bits(node.yM)}|${bits(node.cellSizeM)}|${bits(node.elevationM)}|${bits(node.conditionedElevationM)}|${bits(node.precipitationM3PerYear)}|${bits(node.lossesM3PerYear)}|${bits(node.runoffM3PerYear)}")
                    node.sourceContributions.sortedWith(compareBy({ it.parentCell }, { it.destinationId })).forEach { c ->
                        emit("node_source|${c.parentCell}|${c.destinationId}|${bits(c.runoffM3PerYear)}")
                    }
                }
                patch.connectors.sortedBy { it.crossingId }.forEach { c ->
                    emit("patch_connector|${c.crossingId}|${c.nodeId}|${bits(c.xM)}|${bits(c.yM)}|${bits(c.volumeM3PerYear)}|${c.source}|${c.destination}")
                }
            }
            result.adaptiveFlowPaths.sortedBy { it.flowId }.forEach { path ->
                emit("flow_path|${path.flowId}|${path.destinationId}|${bits(path.volumeM3PerYear)}|${path.importedTransit}|${path.coarseTransitionChildCell}|${path.path.joinToString(";")}|${path.coarseContinuationChildCells.joinToString(";")}")
            }
        }
        val lakeNetwork = component("lake_network_and_transfers") { emit ->
            result.lakeInflowByTerminalCellM3PerYear.toSortedMap().forEach { (cell, value) -> emit("lake_terminal_inflow|$cell|${bits(value)}") }
            result.lakeInflowByLakeM3PerYear.toSortedMap().forEach { (lake, value) -> emit("lake_inflow|$lake|${bits(value)}") }
            result.lakeSpillwayOutflowM3PerYear.toSortedMap().forEach { (lake, value) ->
                emit("spillway|$lake|${bits(value)}|${result.lakeSpillwayOutletChildByLake[lake]}|${result.lakeSpillwayOutletNodeByLake[lake]}")
            }
            result.regionalLakeGraph?.let { graph ->
                graph.nodes.sorted().forEach { emit("lake_node|$it") }
                graph.edges.sortedBy { it.id }.forEach { e -> emit("lake_edge|${e.id}|${e.fromNode}|${e.toNode}|${e.kind}|${bits(e.annualVolumeM3PerYear)}") }
            }
        }
        val lakeGeometry = component("lake_geometry_and_bathymetry") { emit ->
            result.refinedLakeFootprints.toSortedMap().forEach { (lake, f) ->
                emit("footprint|$lake|${bits(f.authoritativeFloodedAreaM2)}|${bits(f.refinedFloodedAreaM2)}|${bits(f.absoluteAreaDiscrepancyM2)}|${bits(f.relativeAreaDiscrepancy)}|${f.connectedComponents}|${f.fractionalShorelineCellCount}|${f.regionBoundaryIntersectionCount}|${f.geometryValid}")
                f.floodedCoverageByL1Cell.toSortedMap().forEach { (cell, value) -> emit("coverage|$lake|$cell|${bits(value)}") }
                f.authoritativeParentFractions.toSortedMap().forEach { (cell, value) -> emit("parent_fraction|$lake|$cell|${bits(value)}|${f.parentCellOwnership[cell]}") }
                f.physicalParentCells.sorted().forEach { emit("physical_parent|$lake|$it|${f.parentCellOwnership[it]}") }
            }
            result.lakeShorelines.toSortedMap().forEach { (lake, g) ->
                emit("shoreline|$lake|${bits(g.waterSurfaceElevationM)}|${bits(g.floodedAreaM2)}|${bits(g.shorelineLengthM)}|${g.connectedComponents}|${g.regionBoundaryIntersections}|${g.candidateSubcellCount}|${g.minimumCandidateTerrainM?.let(::bits)}|${g.maximumCandidateTerrainM?.let(::bits)}|${g.maximumWetTerrainM?.let(::bits)}|${bits(g.maximumBedCorrectionM)}|${bits(g.rasterizationAreaErrorBoundM2)}")
                g.wetL1Cells.sorted().forEach { emit("wet_cell|$lake|$it") }
                g.wetSubcellCoverage.toSortedMap().forEach { (cell, value) -> emit("wet_coverage|$lake|$cell|${bits(value)}") }
                g.fractionalCellPolygons.toSortedMap().forEach { (cell, polygon) -> emit("fractional_polygon|$lake|$cell|${polygon.joinToString(";") { "${bits(it.xM)},${bits(it.yM)}" }}") }
                g.submergedBedElevationM.toSortedMap().forEach { (cell, value) -> emit("bed|$lake|$cell|${bits(value)}") }
                g.bedCorrectionBySubcellM.toSortedMap().forEach { (cell, value) -> emit("bed_correction|$lake|$cell|${bits(value)}") }
                g.bathymetryAuditBySubcell.toSortedMap().forEach { (cell, a) ->
                    emit("bathymetry|$lake|$cell|${bits(a.originalElevationM)}|${bits(a.conditionedElevationM)}|${bits(a.lakeBedCandidateElevationM)}|${bits(a.finalLakeBedElevationM)}|${bits(a.authoritativeWaterSurfaceM)}|${bits(a.hydrologicalCorrectionM)}|${bits(a.additionalBedCorrectionM)}|${bits(a.totalEffectiveDisplacementM)}|${bits(a.waterDepthM)}|${a.isWetSubcell}|${a.withinTerrainBudget}")
                }
                g.terrainReconciliationCorrectionBySubcellM.toSortedMap().forEach { (cell, value) -> emit("terrain_correction|$lake|$cell|${bits(value)}") }
                g.terrainFloodMeasurement?.let { m ->
                    emit("terrain_flood|$lake|${bits(m.floodedAreaM2)}|${bits(m.shorelineLengthM)}|${m.seedCellCount}|${m.floodedCellsOutsideAuthoritativeFootprint}|${m.floodedBoundaryCellCount}|${bits(m.minimumUniformRaiseToDryLeakM)}")
                    m.floodedCells.sorted().forEach { emit("terrain_wet_cell|$lake|$it") }
                }
                g.shorelineSegments.forEach { s -> emit("shoreline_segment|$lake|${bits(s.x1M)}|${bits(s.y1M)}|${bits(s.x2M)}|${bits(s.y2M)}") }
            }
        }
        return sortedMapOf(
            "run_identity" to identity,
            "terrain_and_sources" to terrainAndSources,
            "drainage_and_destinations" to routing,
            "physical_ports_and_connectors" to portsAndConnectors,
            "adaptive_refinement" to adaptive,
            "lake_network_and_transfers" to lakeNetwork,
            "lake_geometry_and_bathymetry" to lakeGeometry
        )
    }

    internal data class RegionalStateFingerprint(
        val sha256: String,
        val components: Map<String, String>
    )

    internal fun regionalStateFingerprint(
        result: RegionalTerrainResult,
        seed: Long,
        hydrologyConfig: HydrologyConfig,
        regionalConfig: RegionalTerrainConfig,
        existingWholeStateHash: String = hashResult(result)
    ): RegionalStateFingerprint {
        val components = hashResultComponents(result, seed, hydrologyConfig, regionalConfig)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("regional-physical-state-v2|$seed|$existingWholeStateHash\n".toByteArray(Charsets.UTF_8))
        components.toSortedMap().forEach { (component, hash) ->
            digest.update("$component|$hash\n".toByteArray(Charsets.UTF_8))
        }
        return RegionalStateFingerprint(digest.digest().joinToString("") { "%02x".format(it) }, components)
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
        val shorelinePolygons = BufferedImage(stitchedWidth * 4, stitchedHeight * 4, BufferedImage.TYPE_INT_RGB)
        listOf(parentLakes, adaptivePatches).forEach { layer ->
            for (y in 0 until stitchedHeight) for (x in 0 until stitchedWidth) layer.setRGB(x, y, Color.WHITE.rgb)
        }
        for (y in 0 until shorelinePolygons.height) for (x in 0 until shorelinePolygons.width)
            shorelinePolygons.setRGB(x, y, Color.WHITE.rgb)
        val shorelineGraphics = shorelinePolygons.createGraphics()
        shorelineGraphics.stroke = BasicStroke(1f)
        val fineCellSizeM = results.values.firstOrNull()?.cellSizeM?.div(4.0) ?: 1.0
        regions.forEach { region ->
            val result = results.getValue(region)
            val ox = (region.x - minRegionX) * tileWidth * 4
            val oy = (maxRegionY - region.y) * tileHeight * 4
            result.lakeShorelines.toSortedMap().forEach { (lakeId, geometry) ->
                val color = lakeColor[lakeId] ?: Color.BLUE
                geometry.fractionalCellPolygons.toSortedMap().values.forEach { polygon ->
                    if (polygon.size >= 3) {
                        val path = java.awt.geom.Path2D.Double()
                        polygon.forEachIndexed { index, point ->
                            val px = ox + kotlin.math.round((point.xM - result.bounds.minX) / fineCellSizeM).toInt()
                            val py = oy + tileHeight * 4 - 1 - kotlin.math.round((point.yM - result.bounds.minY) / fineCellSizeM).toInt()
                            if (index == 0) path.moveTo(px.toDouble(), py.toDouble()) else path.lineTo(px.toDouble(), py.toDouble())
                        }
                        path.closePath()
                        shorelineGraphics.color = color
                        shorelineGraphics.fill(path)
                    }
                }
                shorelineGraphics.color = Color.BLACK
                geometry.shorelineSegments.forEach { segment ->
                    val x1 = ox + kotlin.math.round((segment.x1M - result.bounds.minX) / fineCellSizeM).toInt()
                    val y1 = oy + tileHeight * 4 - 1 - kotlin.math.round((segment.y1M - result.bounds.minY) / fineCellSizeM).toInt()
                    val x2 = ox + kotlin.math.round((segment.x2M - result.bounds.minX) / fineCellSizeM).toInt()
                    val y2 = oy + tileHeight * 4 - 1 - kotlin.math.round((segment.y2M - result.bounds.minY) / fineCellSizeM).toInt()
                    shorelineGraphics.drawLine(x1, y1, x2, y2)
                }
            }
        }
        shorelineGraphics.dispose()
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
        save(shorelinePolygons, "fractional-shoreline-polygons")
        File(file.parentFile, "$stem-l1-terrain-and-flow.csv").writeText(csv.toString())
    }

    private fun grayscale(value: Double): Int {
        val channel = (value.coerceIn(0.0, 1.0) * 255.0).toInt()
        return Color(channel, channel, channel).rgb
    }
}
