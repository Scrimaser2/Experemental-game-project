package com.dungeonMaster.terrainresearch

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
        val out = File(args.firstOrNull() ?: "build/terrain-research/hierarchy-phase-3a2")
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
        val water = StringBuilder("seed,region,status,local_net_runoff_m3_y,incoming_m3_y,outgoing_m3_y,residual_m3_y,boundary_volume_discrepancy_m3_y,tolerance_m3_y\n")
        val ports = StringBuilder("seed,region,transfer_id,from_region,to_region,direction,from_cell,to_cell,x_m,y_m,child_port_cell,drainage_destination_cell,annual_volume_m3_y,resolved_volume_m3_y,discrepancy_m3_y,river_class\n")
        val incomingGroups = StringBuilder("seed,region,receiving_port_children,child_cell,expected_group_volume_m3_y,injected_group_volume_m3_y,discrepancy_m3_y\n")
        val transitAudit = StringBuilder("seed,transfer_id,from_region,to_region,intermediate_regions,crossing_sequence,geometry_status,annual_volume_m3_y\n")
        val outletSources = StringBuilder("seed,region,transfer_id,expected_flow_m3_y,actual_flow_m3_y,expected_parent_sources,actual_parent_sources,unexpected_sources,missing_sources,first_incompatible_child_edge,source_trace_status\n")
        val connectivity = StringBuilder("seed,region,threshold_m3_y,river_cells,river_edges,physical_river_length_m,connected_components,confluences,new_tributary_components,new_tributary_cells,new_tributary_length_m,preserved_connections,status\n")
        val tributaries = StringBuilder("seed,region,inherited_cells,threshold_m3_y,new_tributary_components,new_tributary_cells,new_tributary_length_m,inherited_threshold_m3_y,status\n")
        val conditioning = StringBuilder("seed,region,max_raise_m,rms_raise_m,status\n")
        val conditioningPath = StringBuilder("seed,region,sequence,child_cell,raise_m,original_parent_terrain_m,conditioned_parent_hydrology_m,refined_l1_m,conditioned_l1_m,downstream_cell,mandatory_edge,conditioning_is_game_terrain\n")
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
            for (chosen in chosenRegions) {
            val started = System.nanoTime()
            val result = RegionalTerrainGenerator.generate(world, chosen, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig)
            val elapsed = (System.nanoTime() - started) / 1e6
            val contract = partition.contract(chosen.id, graph,
                DoubleArray(world.size * world.size) { i -> world.fields.height[i / world.size][i % world.size] * 3500.0 },
                world.hydrology.filledHeight.map { it.toDouble() * 3500.0 }.toDoubleArray(), inventory)
            val incoming = contract.physicalBoundaryConstraints.filter { it.toRegion == chosen.id }.sumOf { it.annualVolumeM3 }
            val outgoing = contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id }.sumOf { it.annualVolumeM3 }
            val runoff = result.localNetRunoffM3PerYear.sum()
            val residual = result.drainage.regionalResidualM3PerYear
            water.append("$seed,\"${chosen.id}\",${result.status},$runoff,$incoming,$outgoing,$residual,${result.boundaryVolumeDiscrepancyM3PerYear},1.0\n")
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
                val portChild = result.parentCellToChild[transfer.fromCell] ?: -1
                val expectedFlow = transfer.annualVolumeM3
                val actualFlow = result.actualBoundaryFlowByChild[portChild]
                val topologyResolved = result.drainage.downstream.all { it >= -1 }
                val measured = result.drainage.regionalResidualM3PerYear.isFinite() && topologyResolved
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
                outletSources.append("$seed,\"${chosen.id}\",${transfer.id},$expectedFlow,${actualFlow ?: "NOT_MEASURED"},${csvSet(expectedSources)},${csvSet(actualSources)},${csvSet(unexpected)},${csvSet(missing)},${firstIncompatible.ifEmpty { "NONE" }},$traceStatus\n")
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
            val raises = result.conditionedElevationM.indices.map { result.conditionedElevationM[it] - result.originalElevationM[it] }
            conditioning.append("$seed,\"${chosen.id}\",${raises.maxOrNull() ?: 0.0},${kotlin.math.sqrt(raises.sumOf { it * it } / raises.size)},${result.status}\n")
            val largestRaisedCell = raises.indices.maxByOrNull { raises[it] }
            if (largestRaisedCell != null && raises[largestRaisedCell] > 0.0 && result.drainage.downstream.all { it >= -1 }) {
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
                var at = largestRaisedCell!!
                var sequence = 0; val seenPath = hashSetOf<Int>()
                while (at in result.drainage.downstream.indices && seenPath.add(at)) {
                    val next = result.drainage.downstream[at]
                    conditioningPath.append("$seed,\"${chosen.id}\",$sequence,$at,${raises[at]},${result.parentElevationM[at]},${conditionedParentAt(at)},${result.originalElevationM[at]},${result.conditionedElevationM[at]},$next,${next >= 0 && result.mandatoryDownstream[at] == next},false\n")
                    sequence++
                    if (next < 0) break
                    at = next
                }
            }
            val repeat = RegionalTerrainGenerator.generate(world, chosen, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig)
            val hashA = result.drainage.downstream.contentHashCode().toString() + result.drainage.accumulationM3PerYear.contentHashCode()
            val hashB = repeat.drainage.downstream.contentHashCode().toString() + repeat.drainage.accumulationM3PerYear.contentHashCode()
            determinism.append("$seed,\"${chosen.id}\",$hashA,$hashB,${hashA == hashB}\n")
            performance.append("$seed,\"${chosen.id}\",$elapsed,${result.width * result.height * 8L * 8L},${result.width * result.height},${result.status}\n")
            if (result.status != "PASS") failures.append("$seed,\"${chosen.id}\",${result.status},\"${result.message.orEmpty().replace('"', '\'')}\",UNSUPPORTED_OR_FAIL\n")
            reports += "seed=$seed region=${chosen.id}: ${result.status}, residual=${result.drainage.regionalResidualM3PerYear} m³/year"
            val tributaryResearchThreshold = world.hydrology.riverThreshold / 10.0
            val researchTributaries = riverMetrics[tributaryResearchThreshold]?.newTributaryCellIds.orEmpty()
            render(result, File(out, "diagnostics/final/seed-$seed-region-${chosen.id}"),
                contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id || it.toRegion == chosen.id },
                tributaryResearchThreshold, researchTributaries)
            if (firstForStitch == null) {
                firstForStitch = result
                firstTributaryCells = researchTributaries
            } else renderStitched(firstForStitch!!, firstTributaryCells, result, researchTributaries,
                firstRiverThreshold, File(out, "diagnostics/final/seed-$seed-adjacent-regions-connected-rivers.png"))
            }
        }
        File(out, "regional-water-ledger.csv").writeText(water.toString())
        File(out, "boundary-port-validation.csv").writeText(ports.toString())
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
        val leftPorts = left.physicalBoundaryPorts.associateBy { it.transferId }
        val rightPorts = right.physicalBoundaryPorts.associateBy { it.transferId }
        (leftPorts.keys intersect rightPorts.keys).sorted().forEach { id ->
            val lp = leftPorts.getValue(id); val rp = rightPorts.getValue(id)
            if (setOf(lp.direction, rp.direction) != setOf("IN", "OUT") || lp.intermediateRegions.isNotEmpty() || rp.intermediateRegions.isNotEmpty()) return@forEach
            if (lp.annualVolumeM3PerYear < thresholdM3PerYear) return@forEach
            val lx = leftOffsetX + lp.adjacentChildCell % left.width
            val ly = height - (leftOffsetY + lp.adjacentChildCell / left.width) - 1
            val rx = rightOffsetX + rp.adjacentChildCell % right.width
            val ry = height - (rightOffsetY + rp.adjacentChildCell / right.width) - 1
            graphics.color = Color(255, 80, 40)
            graphics.stroke = BasicStroke(2.0f)
            graphics.drawLine(lx, ly, rx, ry)
        }
        graphics.dispose()
        ImageIO.write(image, "png", file)
    }

    private fun map(values: DoubleArray, width: Int, height: Int, file: File) {
        ImageIO.write(baseMap(values, width, height), "png", file)
    }
}
