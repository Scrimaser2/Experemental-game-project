package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

internal class Phase3A2Outputs {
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
}

internal fun writePhase3A2Outputs(out: File, options: Phase3A2Options, outputs: Phase3A2Outputs) {
    File(out, "regional-water-ledger.csv").writeText(outputs.water.toString())
    File(out, "boundary-port-validation.csv").writeText(outputs.ports.toString())
    File(out, "spatial-port-ledger.csv").writeText(outputs.spatialPortLedger.toString())
    File(out, "cross-region-elevation.csv").writeText(outputs.crossRegionElevation.toString())
    File(out, "incoming-port-group-validation.csv").writeText(outputs.incomingGroups.toString())
    File(out, "diagonal-transit-audit.csv").writeText(outputs.transitAudit.toString())
    File(out, "outgoing-source-provenance.csv").writeText(outputs.outletSources.toString())
    File(out, "river-connectivity.csv").writeText(outputs.connectivity.toString())
    File(out, "tributary-metrics.csv").writeText(outputs.tributaries.toString())
    File(out, "terrain-conditioning.csv").writeText(outputs.conditioning.toString())
    File(out, "terrain-conditioning-path.csv").writeText(outputs.conditioningPath.toString())
    File(out, "determinism.csv").writeText(outputs.determinism.toString())
    File(out, "performance.csv").writeText(outputs.performance.toString())
    File(out, "regional-scope.csv").writeText(outputs.regionScope.toString())
    File(out, "failure-inventory.csv").writeText(outputs.failures.toString())
    File(out, "qualification-report.md").writeText("# Phase 3A.2 pilot\n\n" + outputs.reports.joinToString("\n") +
        "\n\nOnly explicit PASS rows are accepted. This run uses cellSizeM=${options.cellSizeM} and regionSizeM=${options.regionSizeM}; includeLakeRegions=${options.includeLakeRegions}; detail2KmPeakAmplitudeM=${options.detail2KmAmplitudeM}; detail1KmPeakAmplitudeM=${options.detail1KmAmplitudeM}. Lake cases and transfers that transit an intermediate region are reported explicitly. Physical boundary ports are projected to exact crossing coordinates and connected boundary-adjacent child cells; port-level and grouped injection checks are reported separately. Terrain conditioning is a hydrological numerical surface only; it is not the game terrain. A topology-only or mass-balanced replay does not override other acceptance gates. Production remains on the legacy 175×175 resolver until every acceptance gate passes.\n")
    File(out, "regional-contract-spec.md").writeText("""# L0 → L1 contract

The contract binds seed, generator version, canonical physical region bounds and effective global graph identity. Parent cells use the legacy endpoint convention (`worldExtent/(N-1)`). Parent physical precipitation and losses are separately assigned once to a child cell; net runoff is their difference. Boundary transfers expose stable raster-edge identity, exact crossing coordinates, direction, volume, boundary-adjacent child connection and drainage destination. Incoming paths start at the boundary child and outgoing paths end there. Lake-accounting transfers remain separate from physical ports. Parent topology, destinations, elevations, flooded fractions, lake identities and spillway transitions are exposed by `RegionalHydrologyContract`.

Only lake-free regions are qualified by this pilot. Regional absolute water tolerance is 1 m³/year.
""")
}
