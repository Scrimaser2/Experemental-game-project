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
        val rows = mutableListOf("seed,transfer_id,region,role,status,annual_volume_m3_y,actual_port_discrepancy_m3_y,regional_residual_m3_y,conditioning_m,conditioning_mode,fill_conditioning_m,breach_candidate_m,conditioning_max_cell,mandatory_connections,transit_path_cells,adaptive_connector_vertex_count,adaptive_connector_path,adaptive_connector_conditioning_m,ablation_no_mandatory_m,ablation_no_anchors_m,conditioning_origin,contract_hash,route_hash,deterministic_three_orders,message,adaptive_local_source_route_count,adaptive_local_source_route_volumes_m3_y,adaptive_local_source_route_paths")
        val crossElevationRows = mutableListOf("seed,transfer_id,crossing_id,x_m,y_m,upstream_region,downstream_region,original_upstream_crossing_m,original_downstream_crossing_m,conditioned_upstream_crossing_m,conditioned_downstream_crossing_m,upstream_connector_profile_m,downstream_connector_profile_m,max_elevation_discontinuity_m,flow_direction,conditioning_delta_upstream_m,conditioning_delta_downstream_m,connector_geometry_status,stitched_validation_status")
        val lakeContractRows = mutableListOf("seed,transfer_id,region,role,regional_status,failure_reason,lake_id,surface_elevation_m,terminal,spillway_from_parent,spillway_to_parent,spillway_destination_parent,flooded_parent_cells,accounting_parent_cells,authoritative_flooded_area_m2,lake_precipitation_m3_y,lake_losses_m3_y,imported_accounting_in_m3_y,routed_parent_source_cells,routed_land_precipitation_m3_y,routed_land_losses_m3_y,routed_land_net_runoff_m3_y,accounting_transfers,physical_inflow_crossings,physical_outflow_crossings,incoming_edges,outgoing_edges,upstream_lake_ids,downstream_lake_ids")
        val lakeFragmentRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cells,flooded_parent_cells,local_lake_precipitation_m3_y,local_lake_losses_m3_y,accounting_in_m3_y,accounting_out_m3_y,accounting_residual_m3_y,measured_local_routed_inflow_m3_y,physical_inflow_m3_y,physical_outflow_m3_y,authoritative_surface_m")
        val lakeProvenanceRows = mutableListOf("seed,transfer_id,region,lake_id,parent_cell,owner,flooded_fraction,physical_area_m2,lake_precipitation_m3_y,lake_losses_m3_y,land_precipitation_m3_y,land_losses_m3_y")
        val lakeFootprintRows = mutableListOf("seed,transfer_id,region,lake_id,authoritative_flooded_area_m2,refined_flooded_area_m2,absolute_area_discrepancy_m2,relative_area_discrepancy,connected_components,fractional_shoreline_cells,region_boundary_intersections,geometry_valid")
        val shorelineRows = mutableListOf("seed,transfer_id,region,lake_id,shoreline_lookup_found,shoreline_result_ids,authoritative_area_m2,measured_area_m2,absolute_area_discrepancy_m2,relative_area_discrepancy,shoreline_length_m,connected_components,fractional_shoreline_cells,region_boundary_intersections,segment_count,footprint_candidate_subcells,min_candidate_terrain_m,max_candidate_terrain_m,water_surface_m,validation_status")
        val shorelineSegmentRows = mutableListOf("seed,transfer_id,region,lake_id,x1_m,y1_m,x2_m,y2_m")
        val lakeInflowRows = mutableListOf("seed,transfer_id,region,lake_id,measured_local_routed_inflow_m3_y,logical_node,inflow_cells,regional_graph_valid")
        val spillwayRows = mutableListOf("seed,transfer_id,region,lake_id,spillway_from_parent,spillway_to_parent,destination_parent,authoritative_outflow_m3_y,measured_regional_outflow_m3_y,validation_status")
        val lakeConnectivityRows = mutableListOf("seed,transfer_id,region,lake_id,physical_fragment_cells,logical_node,measured_inflow_m3_y,authoritative_outgoing_edges,upstream_lake_ids,downstream_lake_ids,connectivity_status")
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
                val normalOrder = projected.keys.sorted()
                val reverseOrder = normalOrder.reversed()
                val randomizedOrder = normalOrder.sortedBy { (it.x.toLong() * 73856093L) xor (it.y.toLong() * 19349663L) }
                fun generateInOrder(order: List<RegionId>, constraints: Map<RegionId, Map<String, Double>> = emptyMap()): Map<RegionId, RegionalTerrainResult> = buildMap {
                    order.forEach { region ->
                        val bounds = partition.ownership.bounds.single { it.id == region }
                        put(region, RegionalTerrainGenerator.generate(world, bounds, 16_000.0, 250, graph, partition, inventory,
                            sharedBoundaryElevationByCrossing = constraints[region].orEmpty()))
                    }
                }
                val crossingPorts = projected.values.flatMap { it.ports }.distinctBy { it.crossingId }.sortedBy { it.crossingId }
                val preliminaryResults = generateInOrder(normalOrder)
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
                val results = generateInOrder(normalOrder, constraintMap)
                val reverseResults = generateInOrder(reverseOrder, constraintMap)
                val randomizedResults = generateInOrder(randomizedOrder, constraintMap)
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
                normalOrder.forEach { region ->
                    val result = results.getValue(region)
                    val originalParent = DoubleArray(world.size * world.size) { i ->
                        world.fields.height[i / world.size][i % world.size] * 3500.0
                    }
                    val conditionedParent = world.hydrology.filledHeight.map { it.toDouble() * 3500.0 }.toDoubleArray()
                    val regionalContract = partition.contract(region, graph, originalParent, conditionedParent, inventory)
                    val role = when {
                        region == transfer.fromRegion -> "SOURCE_OWNERSHIP"
                        region == transfer.toRegion -> "DESTINATION_OWNERSHIP"
                        else -> "TRANSIT"
                    }
                    val inventoryByCell = inventory.associateBy { it.cell }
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
                                outgoing.joinToString("|") { "${it.id}:${it.annualVolumeM3}" }).joinToString(",") { csv(it.toString()) })
                        val floodedArea = lake.parentCellFloodedFractions.entries.sumOf { (cell, fraction) ->
                            (inventoryByCell[cell]?.physicalAreaM2 ?: 0.0) * fraction
                        }
                        val accountingIn = lake.importedLakeInflows.sumOf { it.annualVolumeM3 }
                        val accountingOut = lake.lakeAccountingTransfers.filter { it.fromRegion == region }.sumOf { it.annualVolumeM3 }
                        val physicalIn = lake.physicalInflowCrossings.sumOf { it.annualVolumeM3 }
                        val physicalOut = lake.physicalOutflowCrossings.sumOf { it.annualVolumeM3 }
                        val measuredLakeInflow = result.lakeInflowByLakeM3PerYear[lakeId] ?: 0.0
                        val regionalLakeGraphValid = result.regionalLakeGraph?.let { RegionalLakeGraphValidator.validate(it).valid } ?: false
                        lakeInflowRows += listOf(seed, transferId, region, lakeId, measuredLakeInflow,
                            "lake-node:$lakeId", lake.parentCellsRoutingToLake.size, regionalLakeGraphValid)
                            .joinToString(",") { csv(it.toString()) }
                        val authoritativeOutflow = lake.outgoingLakeEdges.sumOf { it.annualVolumeM3 }
                        spillwayRows += listOf(seed, transferId, region, lakeId, lake.spillwayParentCells?.first ?: "",
                            lake.spillwayParentCells?.second ?: "", lake.spillwayDestinationParentCell ?: "",
                            authoritativeOutflow, "", "OUTFLOW_ROUTE_NOT_IMPLEMENTED")
                            .joinToString(",") { csv(it.toString()) }
                        lakeConnectivityRows += listOf(seed, transferId, region, lakeId, lake.physicalParentCells.size,
                            "lake-node:$lakeId", measuredLakeInflow,
                            lake.outgoingLakeEdges.joinToString("|") { "${it.id}:${it.to}->${it.annualVolumeM3}" },
                            lake.upstreamLakeIds.sorted().joinToString("|"), lake.downstreamLakeIds.sorted().joinToString("|"),
                            if (regionalLakeGraphValid) "LAND_INFLOW_GRAPH_VALID_OUTFLOW_PENDING" else "INVALID_REGIONAL_LAKE_GRAPH")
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
                            shorelineRows += listOf(seed, transferId, region, lakeId, shoreline != null,
                                result.lakeShorelines.keys.sorted().joinToString("|"),
                                footprint.authoritativeFloodedAreaM2, measuredArea ?: "", areaDelta ?: "", relativeAreaDelta ?: "",
                                shoreline?.shorelineLengthM ?: "", shoreline?.connectedComponents ?: "",
                                footprint.fractionalShorelineCellCount, shoreline?.regionBoundaryIntersections ?: "",
                                shoreline?.shorelineSegments?.size ?: "", shoreline?.candidateSubcellCount ?: "",
                                shoreline?.minimumCandidateTerrainM ?: "", shoreline?.maximumCandidateTerrainM ?: "",
                                shoreline?.waterSurfaceElevationM ?: "",
                                if (shoreline == null) "NOT_GENERATED_REGION_FAILURE:${result.status}" else "MEASURED_NOT_QUALIFIED")
                                .joinToString(",") { csv(it.toString()) }
                            shoreline?.shorelineSegments.orEmpty().forEach { segment ->
                                shorelineSegmentRows += listOf(seed, transferId, region, lakeId,
                                    segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                                    .joinToString(",") { csv(it.toString()) }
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
                            measuredLakeInflow,
                            physicalIn, physicalOut, lake.authoritativeSurfaceElevationM).joinToString(",") { csv(it.toString()) }
                        lake.accountingParentCells.sorted().forEach lakeCell@ { cell ->
                            val item = inventoryByCell[cell] ?: return@lakeCell
                            lakeProvenanceRows += listOf(seed, transferId, region, lakeId, cell, region,
                                item.floodedFraction, item.physicalAreaM2, item.lakePrecipitationM3PerYear,
                                item.lakeLossesM3PerYear, item.precipitationM3PerYear - item.lakePrecipitationM3PerYear,
                                item.lossesM3PerYear - item.lakeLossesM3PerYear).joinToString(",") { csv(it.toString()) }
                        }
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
                    val deterministic = routeHash == hashResult(reverseResults.getValue(region)) &&
                        routeHash == hashResult(randomizedResults.getValue(region))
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
                    rows += listOf(seed.toString(), transferId, region.toString(), role, result.status, expected.toString(),
                        discrepancy?.toString() ?: "", result.drainage.regionalResidualM3PerYear.toString(),
                        result.drainage.maximumConditioningM.toString(), result.drainage.conditioningMode,
                        result.drainage.fillMaximumConditioningM.toString(), result.drainage.breachMaximumConditioningM.toString(),
                        maximumRaiseCell.toString(), result.mandatoryConnectionCount.toString(),
                        result.transitPathCells.size.toString(),
                        adaptiveVertices.toString(), adaptivePath, adaptiveConditioning.toString(),
                        noMandatoryConditioning?.toString() ?: "NOT_COMPARABLE", noAnchorsConditioning?.toString() ?: "NOT_COMPARABLE",
                        conditioningOrigin, hashContract(regionalContract, projectionHash), routeHash, deterministic.toString(),
                        result.message.orEmpty(), localSourceRoutes.size.toString(), localSourceRouteVolumes,
                        localSourceRoutePaths).joinToString(",") { csv(it) }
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
        File(out, "lake-boundary-validation.csv").writeText(shorelineRows.joinToString("\n") + "\n")
        File(out, "lake-shoreline-segments.csv").writeText(shorelineSegmentRows.joinToString("\n") + "\n")
        File(out, "lake-inflow-validation.csv").writeText(lakeInflowRows.joinToString("\n") + "\n")
        File(out, "spillway-validation.csv").writeText(spillwayRows.joinToString("\n") + "\n")
        File(out, "lake-connectivity.csv").writeText(lakeConnectivityRows.joinToString("\n") + "\n")
        File(out, "lake-water-ledger.csv").writeText(listOf(
            "seed,lake_id,surface_elevation_m,lake_precipitation_m3_y,lake_losses_m3_y,graph_inflow_m3_y,graph_outflow_m3_y,storage_change_m3_y,residual_m3_y,incoming_edges,outgoing_edges",
            *lakeLedgerRowsBySeedAndLake.toSortedMap(compareBy<Pair<Long, String>>({ it.first }, { it.second })).values.toTypedArray()
        ).joinToString("\n") + "\n")
        File(out, "README.md").writeText("""# Phase 3A.2d adaptive transit qualification replay

This diagnostic replays the nine prescribed physical parent transfers plus the four requested conflict transfers and the seed 229668 colliding-port case, at 16 km / 250 m with the existing terrain detail configuration. Each CSV row is one touched spatial region. Ownership transfers remain the authoritative accounting edges; transit ports are projected from ordered physical crossings. `contract_hash` covers the complete canonical hydrology and spatial projection contracts. `route_hash` covers the downstream array, source allocation, conditioned elevation, resolved flow quantities, port geometry, coarse transit paths, and adaptive local-source routes. `deterministic_three_orders` compares normal, reversed, and deterministically randomized region generation order. Conditioning columns report the selected method, fill-only maximum adjustment, and bounded breach candidate maximum. Local adaptive source routes, when needed, are exported separately from transit connectors. Unsupported lake cases remain explicit.

The lake CSVs are an investigation export: `lake-contracts.csv` identifies per-row logical lake fragments, `lake-water-ledger.csv` records global effective-graph terms once per seed/lake, `regional-lake-fragment-ledger.csv` records the partitioner's lake accounting residuals, and `lake-source-provenance.csv` records parent-cell flooded fractions and separate lake/land physical budgets. These exports do not promote unsupported regions to PASS.
""")
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""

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
        val minX = contracts.keys.minOf { it.x }; val minY = contracts.keys.minOf { it.y }
        val maxX = contracts.keys.maxOf { it.x }; val maxY = contracts.keys.maxOf { it.y }
        val cell = cellSizeM
        val width = contracts.keys.maxOf { region -> results[region]?.width ?: 64 }
        val height = contracts.keys.maxOf { region -> results[region]?.height ?: 64 }
        val image = BufferedImage((maxX - minX + 1) * width, (maxY - minY + 1) * height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.color = Color(248, 248, 244); g.fillRect(0, 0, image.width, image.height)
        g.stroke = BasicStroke(1f)
        val originByRegion = contracts.keys.associateWith { region ->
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
    }
}
