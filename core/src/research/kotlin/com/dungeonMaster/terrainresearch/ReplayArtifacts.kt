package com.dungeonMaster.terrainresearch

import java.io.File

/**
 * Owns every replay artifact sink for the lifetime of one process.
 *
 * Header strings, collector kinds and publication order are the artifact schema; they are moved
 * verbatim from the original entrypoint. Streamed per-cell CSV sinks are closed before the
 * remaining in-memory collectors are published, exactly as before.
 */
internal class ReplayArtifacts(val out: File, private val gzipLargeCsv: Boolean) {

    private fun streamedCsv(name: String) = File(out, name + if (gzipLargeCsv) ".gz" else "")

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
    val shorelineSegmentRows = ReplayCsvSink(streamedCsv("lake-shoreline-segments.csv"), shorelineSegmentHeader)
    val shorelineCoverageRows = ReplayCsvSink(streamedCsv("shoreline-subcell-coverage.csv"), shorelineCoverageHeader)
    val shorelinePolygonRows = ReplayCsvSink(streamedCsv("shoreline-subcell-polygons.csv"), shorelinePolygonHeader)
    val lakeConditioningRows = ReplayCsvSink(streamedCsv("lake-conditioning.csv"), lakeConditioningHeader)
    val terrainShorelineRows = ReplayCsvSink(streamedCsv("terrain-threshold-shoreline-segments.csv"), shorelineSegmentHeader)
    val bathymetryHeader = "seed,transfer_id,region,lake_id,subcell_id,original_elevation_m,conditioned_elevation_m,lake_bed_candidate_m,final_lake_bed_m,authoritative_water_surface_m,hydrological_correction_m,additional_bed_correction_m,total_effective_displacement_m,water_depth_m,qualification_status"
    val bathymetryRows = ReplayCsvSink(streamedCsv("lake-bathymetry-validation.csv"), bathymetryHeader)
    val displacementRows = ReplayCsvSink(streamedCsv("terrain-displacement-budget.csv"), bathymetryHeader)
    val reconciliationHeader = "seed,transfer_id,region,lake_id,subcell_id,is_wet_subcell,original_elevation_m,conditioned_hydrology_elevation_m,final_reconciled_elevation_m,water_surface_m,hydrological_correction_m,local_reconciliation_correction_m,total_effective_displacement_m,water_depth_m,qualification_status"
    val reconciliationRows = ReplayCsvSink(streamedCsv("lake-terrain-reconciliation.csv"), reconciliationHeader)
    val auxiliaryRegionRows = mutableListOf("seed,transfer_id,region,reason,status,lake_ids,regional_residual_m3_y,conditioning_m,message")
    val auxiliaryDeterminismRows = mutableListOf("seed,transfer_id,region,normal_route_hash,reversed_route_hash,randomized_route_hash,isolated_route_hash,deterministic")
    val spillwayReconstructionRows = mutableListOf("seed,transfer_id,lake_id,spillway_edge_id,downstream_node,outlet_parent_cell,outlet_owner,authoritative_incoming_edge_volume_m3_y,authoritative_lake_precipitation_m3_y,authoritative_lake_losses_m3_y,graph_derived_outflow_m3_y,authoritative_outflow_m3_y,graph_balance_residual_m3_y,measurement_status")
    val stitchedShorelineRows = mutableListOf("seed,transfer_id,lake_id,x1_m,y1_m,x2_m,y2_m")
    val stitchedGeometryRows = mutableListOf("seed,transfer_id,lake_id,source_fragments,stitched_wet_subcells,authoritative_area_m2,refined_area_m2,absolute_area_discrepancy_m2,area_error_bound_m2,outline_segments,connected_components,open_outline_vertices,validation_status")
    val terrainStitchedGeometryRows = mutableListOf("seed,transfer_id,lake_id,measurement_scope,source_fragments,terrain_threshold_wet_subcells,authoritative_area_m2,measured_terrain_area_m2,absolute_area_discrepancy_m2,geometric_error_bound_m2,outline_segments,connected_components,open_outline_vertices,validation_status")
    val terrainStitchedSegmentRows = ReplayCsvSink(streamedCsv("terrain-stitched-shoreline-segments.csv"), shorelineSegmentHeader)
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
    val checkpointRows = mutableListOf("schema_version,source_revision,dirty_worktree_fingerprint,generation_config,seed,transfer_id,input_fingerprint,completion_status,resume_status")
    val stitchedLedgerRows = mutableListOf("seed,transfer_id,measurement_scope,generated_regions,land_precipitation_m3_y,lake_precipitation_m3_y,land_losses_m3_y,lake_losses_m3_y,physical_boundary_in_m3_y,physical_boundary_out_m3_y,transit_in_m3_y,transit_out_m3_y,lake_spillway_in_m3_y,lake_accounting_in_m3_y,lake_accounting_out_m3_y,terminal_discharge_m3_y,regional_residual_sum_m3_y,scope_note")

    fun publish() {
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
        closeStreams()
        publishSecondaryRows()
        publishTransferIdentityRows()
        publishFingerprintAndLedgerRows()
        publishReadme()
    }

    private fun closeStreams() {
shorelineSegmentRows.close()
terrainStitchedSegmentRows.close()
terrainShorelineRows.close()
shorelineCoverageRows.close()
shorelinePolygonRows.close()
lakeConditioningRows.close()
bathymetryRows.close()
displacementRows.close()
reconciliationRows.close()
    }

    private fun publishSecondaryRows() {
File(out, "lake-auxiliary-regions.csv").writeText(auxiliaryRegionRows.joinToString("\n") + "\n")
File(out, "lake-auxiliary-determinism.csv").writeText(auxiliaryDeterminismRows.joinToString("\n") + "\n")
File(out, "lake-spillway-source-reconstruction.csv").writeText(spillwayReconstructionRows.joinToString("\n") + "\n")
File(out, "lake-stitched-shoreline-segments.csv").writeText(stitchedShorelineRows.joinToString("\n") + "\n")
File(out, "lake-stitched-geometry-validation.csv").writeText(stitchedGeometryRows.joinToString("\n") + "\n")
File(out, "terrain-stitched-geometry-validation.csv").writeText(terrainStitchedGeometryRows.joinToString("\n") + "\n")
File(out, "lake-inflow-validation.csv").writeText(lakeInflowRows.joinToString("\n") + "\n")
File(out, "spillway-validation.csv").writeText(spillwayRows.joinToString("\n") + "\n")
File(out, "spillway-measurement-validation.csv").writeText(spillwayRows.joinToString("\n") + "\n")
    }

    private fun publishTransferIdentityRows() {
File(out, "lake-transfer-identity-validation.csv").writeText(
    "seed,canonical_transfer_id,from_node,to_node,edge_type,destination_valid,graph_edge_id_count,canonical_cascade_transfer_id,route_semantics,physical_port_alias_count,ownership_accounting_alias_count,measured_outflow_m3_y,outflow_discrepancy_m3_y,measurement_completeness,identity_status\n" +
        transferIdentityRowsBySeedAndEdge.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.joinToString("\n") + "\n"
)
File(out, "cascade-accounting-validation.csv").writeText(
    "seed,canonical_transfer_id,upstream_lake_id,downstream_lake_id,measured_upstream_discharge_m3_y,expected_edge_volume_m3_y,measured_downstream_cascade_inflow_m3_y,cascade_discrepancy_m3_y,upstream_measurement_status,downstream_measurement_status,regional_edge_representations,distinct_regional_edge_volumes,physical_port_alias_count,ownership_accounting_alias_count,validation_status\n" +
        cascadeAccountingRowsBySeedAndEdge.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.joinToString("\n") + "\n"
)
    }

    private fun publishFingerprintAndLedgerRows() {
File(out, "effective-graph-validation.csv").writeText(effectiveGraphValidationRows.joinToString("\n") + "\n")
File(out, "shared-boundary-constraint-validation.csv").writeText(sharedBoundaryConstraintRows.joinToString("\n") + "\n")
File(out, "lake-connectivity.csv").writeText(lakeConnectivityRows.joinToString("\n") + "\n")
File(out, "lake-parent-l1-destinations.csv").writeText(lakeParentChildRows.joinToString("\n") + "\n")
File(out, "regional-routing-context.csv").writeText(regionalRoutingContextRows.joinToString("\n") + "\n")
File(out, "regional-water-ledger.csv").writeText(resolvedWaterLedgerRows.joinToString("\n") + "\n")
File(out, "lake-water-ledger.csv").writeText((
    listOf("seed,lake_id,surface_elevation_m,lake_precipitation_m3_y,lake_losses_m3_y,authoritative_graph_inflow_m3_y,authoritative_graph_outflow_m3_y,storage_change_m3_y,authoritative_graph_balance_residual_m3_y,incoming_edges,outgoing_edges,measurement_status") +
        lakeLedgerRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values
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
    }

    private fun publishReadme() {
File(out, "README.md").writeText("""# Phase 3A.4a qualification replay

This replay evaluates the selected Phase 3A.2d transfer set at 16 km / 250 m with the existing terrain detail configuration. `transit-replay.csv` and `failure-inventory.csv` retain original transfer outcomes; `lake-auxiliary-regions.csv` reports additional regions generated for lake footprints and lake graph paths separately. Ownership transfers remain accounting edges; physical ports come from ordered spatial crossings. `route_hash` fingerprints routing, source allocation, conditioned elevation, resolved flow, connectors, lake coverage, bathymetry, shoreline and ledger state. Shared-boundary constraints are independently re-derived from fresh reverse-order support-region generation.

`lake-boundary-validation.csv` reports authoritative identity/surface and canonical edge-grid comparisons. `lake-stitched-geometry-validation.csv` and `lake-stitched-shoreline-segments.csv` describe contours reconstructed from the union of generated regional fine masks. Stitched PNGs include original and conditioned terrain, conditioning differences, authoritative parent and refined lake footprints, adaptive patches, effective flow, bed corrections, and lake inflow/spillway locations. Per-cell CSVs retain terrain, flow, and lake fractions.

`independent-lake-water-ledger.csv`, `lake-measurement-completeness.csv`, `lake-dependency-closure.csv`, and `lake-source-contributions.csv` separate measured contributions from expected graph terms and expose external dependency regions. `spillway-measurement-validation.csv`, `cascade-accounting-validation.csv`, and `lake-transfer-identity-validation.csv` keep outlet measurement and transfer identity explicit. Bathymetry and shoreline CSVs contain per-cell terrain displacement and connected terrain-threshold area measurements. A passing transit row does not qualify every auxiliary region or a full lake catchment. Incomplete closure, missing measured outlet flow, shoreline mismatch, and terrain-budget/depth conflict remain blockers.

`phase-performance.csv` and `generation-dependency-metrics.csv` time world/graph/partition setup, regional generation, lake closure, and rendering. `qualification-checkpoints.csv` is atomically updated after each transfer, but currently records `RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE`; it is not a safe resume facility. Visual artifacts are diagnostic and do not determine acceptance. See the repository `phase3a4a-correctness-audit.md` for the measured verdict and remaining gates.

Large streamed per-cell CSV exports may use the `.csv.gz` suffix in compressed qualification runs. These are standard gzip-compressed UTF-8 CSV files and preserve every exported row and column.
""")
    }

}
