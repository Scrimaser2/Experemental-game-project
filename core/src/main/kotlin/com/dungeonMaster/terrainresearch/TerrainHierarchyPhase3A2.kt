package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
object TerrainHierarchyPhase3A2 {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "build/terrain-research/hierarchy-phase-3a2")
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val seeds = listOf(24301L, 31693L, 229668L, 871107L, 285101L)
        val water = StringBuilder("seed,region,status,local_net_runoff_m3_y,incoming_m3_y,outgoing_m3_y,residual_m3_y,boundary_volume_discrepancy_m3_y,tolerance_m3_y\n")
        val ports = StringBuilder("seed,region,transfer_id,from_region,to_region,direction,from_cell,to_cell,x_m,y_m,annual_volume_m3_y,resolved_volume_m3_y,discrepancy_m3_y,river_class\n")
        val connectivity = StringBuilder("seed,region,mandatory_connections,regional_rivers,added_tributary_cells,preserved_connections,status\n")
        val tributaries = StringBuilder("seed,region,inherited_cells,new_tributary_cells,new_tributary_length_m,threshold_m3_y,status\n")
        val conditioning = StringBuilder("seed,region,max_raise_m,rms_raise_m,status\n")
        val determinism = StringBuilder("seed,region,first_hash,second_hash,identical\n")
        val performance = StringBuilder("seed,region,generation_ms,estimated_array_bytes,cells,status\n")
        val failures = StringBuilder("seed,region,category,detail,status\n")
        val reports = mutableListOf<String>()
        for (seed in seeds) {
            val config = HydrologyConfig()
            val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
            val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
            val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
            val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
            val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
            val parentReceivers = graph.routingReceivers
            val lakeCells = graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys
            val lakeRegions = (graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys)
                .map { partition.ownership.owner(it) }.toSet()
            val routeIntoLakeRegions = parentReceivers.indices.asSequence().filter { parent -> parentReceivers[parent] in lakeCells }
                .map { partition.ownership.owner(it) }.toSet()
            val candidates = partition.ownership.bounds.filter { region ->
                region.id !in lakeRegions && region.id !in routeIntoLakeRegions
            }
            val regionsWithOutlet = candidates.filter { candidate ->
                partition.physicalTransfers.any { it.fromRegion == candidate.id }
            }.sortedByDescending { candidate ->
                partition.physicalTransfers.filter { it.fromRegion == candidate.id }.sumOf { it.annualVolumeM3 }
            }
            val region = regionsWithOutlet.firstOrNull()
            if (region == null) {
                failures.append("$seed,,UNSUPPORTED_NO_OUTLET,\"no lake-free region with a physical outgoing boundary\",UNSUPPORTED\n")
                reports += "seed $seed: no lake-free region with a physical outgoing boundary"
                continue
            }
            val adjacent = candidates.firstOrNull { candidate ->
                kotlin.math.abs(candidate.id.x - region.id.x) + kotlin.math.abs(candidate.id.y - region.id.y) == 1 &&
                    partition.physicalTransfers.any { (it.fromRegion == region.id && it.toRegion == candidate.id) ||
                        (it.fromRegion == candidate.id && it.toRegion == region.id) }
            }
            val chosenRegions = listOf(region) + listOfNotNull(adjacent)
            var firstForStitch: RegionalTerrainResult? = null
            if (adjacent == null) failures.append("$seed,${region.id},ADJACENT_PAIR_UNAVAILABLE,no adjacent lake-free region,UNSUPPORTED\n")
            for (chosen in chosenRegions) {
            val started = System.nanoTime()
            val result = RegionalTerrainGenerator.generate(world, chosen, 16_000.0, 250, graph, partition, inventory)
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
                val child = result.parentCellToChild[parentCell]
                val incomingPort = edge.toRegion == chosen.id
                val actual = child?.let {
                    if (incomingPort) result.importedBoundaryFlowByChild[it] else result.actualBoundaryFlowByChild[it]
                } ?: 0.0
                val direction = if (incomingPort) "IN" else "OUT"
                ports.append("$seed,\"${chosen.id}\",${edge.id},\"${edge.fromRegion}\",\"${edge.toRegion}\",$direction,${edge.fromCell},${edge.toCell},${edge.crossingX_M},${edge.crossingY_M},${edge.annualVolumeM3},$actual,${kotlin.math.abs(edge.annualVolumeM3 - actual)},$kind\n")
            }
            val inherited = result.mandatoryConnectionCount
            val riverCells = result.drainage.riverCells.size
            val added = result.drainage.riverCells.count { it !in result.inheritedRiverCells }
            connectivity.append("$seed,\"${chosen.id}\",$inherited,$riverCells,$added,$inherited,${result.status}\n")
            val addedLength = result.drainage.riverCells.filter { it !in result.inheritedRiverCells && result.drainage.downstream[it] >= 0 }
                .sumOf { cell ->
                    val to = result.drainage.downstream[cell]
                    val dx = kotlin.math.abs(cell % result.width - to % result.width)
                    val dy = kotlin.math.abs(cell / result.width - to / result.width)
                    250.0 * if (dx != 0 && dy != 0) kotlin.math.sqrt(2.0) else 1.0
                }
            tributaries.append("$seed,\"${chosen.id}\",${result.inheritedRiverCells.size},$added,$addedLength,${world.hydrology.riverThreshold},${result.status}\n")
            val raises = result.conditionedElevationM.indices.map { result.conditionedElevationM[it] - result.originalElevationM[it] }
            conditioning.append("$seed,\"${chosen.id}\",${raises.maxOrNull() ?: 0.0},${kotlin.math.sqrt(raises.sumOf { it * it } / raises.size)},${result.status}\n")
            val repeat = RegionalTerrainGenerator.generate(world, chosen, 16_000.0, 250, graph, partition, inventory)
            val hashA = result.drainage.downstream.contentHashCode().toString() + result.drainage.accumulationM3PerYear.contentHashCode()
            val hashB = repeat.drainage.downstream.contentHashCode().toString() + repeat.drainage.accumulationM3PerYear.contentHashCode()
            determinism.append("$seed,\"${chosen.id}\",$hashA,$hashB,${hashA == hashB}\n")
            performance.append("$seed,\"${chosen.id}\",$elapsed,${result.width * result.height * 8L * 8L},${result.width * result.height},${result.status}\n")
            if (result.status != "PASS") failures.append("$seed,\"${chosen.id}\",${result.status},\"${result.message.orEmpty().replace('"', '\'')}\",UNSUPPORTED_OR_FAIL\n")
            reports += "seed=$seed region=${chosen.id}: ${result.status}, residual=${result.drainage.regionalResidualM3PerYear} m³/year"
            render(result, File(out, "diagnostics/final/seed-$seed-region-${chosen.id}"),
                contract.physicalBoundaryConstraints.filter { it.fromRegion == chosen.id || it.toRegion == chosen.id })
            if (firstForStitch == null) firstForStitch = result else renderStitched(firstForStitch!!, result,
                File(out, "diagnostics/final/seed-$seed-adjacent-regions.png"))
            }
        }
        File(out, "regional-water-ledger.csv").writeText(water.toString())
        File(out, "boundary-port-validation.csv").writeText(ports.toString())
        File(out, "river-connectivity.csv").writeText(connectivity.toString())
        File(out, "tributary-metrics.csv").writeText(tributaries.toString())
        File(out, "terrain-conditioning.csv").writeText(conditioning.toString())
        File(out, "determinism.csv").writeText(determinism.toString())
        File(out, "performance.csv").writeText(performance.toString())
        File(out, "failure-inventory.csv").writeText(failures.toString())
        File(out, "qualification-report.md").writeText("# Phase 3A.2 pilot\n\n" + reports.joinToString("\n") +
            "\n\nOnly explicit PASS rows are accepted. Lake-bearing regions are unsupported. 125 m, 32 km and the 20-seed benchmark were not run. Production remains on the legacy 175×175 resolver.\n")
        File(out, "regional-contract-spec.md").writeText("""# L0 → L1 contract

The contract binds seed, generator version, canonical physical region bounds and effective global graph identity. Parent cells use the legacy endpoint convention (`worldExtent/(N-1)`). Parent physical precipitation and losses are separately assigned once to a child cell; net runoff is their difference. Boundary transfers expose stable raster-edge identity, exact crossing coordinates, direction, volume and inherited-river classification. Lake-accounting transfers remain separate from physical ports. Parent topology, destinations, elevations, flooded fractions, lake identities and spillway transitions are exposed by `RegionalHydrologyContract`.

Only lake-free regions are qualified by this pilot. Regional absolute water tolerance is 1 m³/year.
""")
    }

    private fun render(result: RegionalTerrainResult, directory: File, transfers: List<PhysicalBoundaryTransfer>) {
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
        map(DoubleArray(result.drainage.downstream.size) { i -> if (i in result.drainage.riverCells && i !in result.inheritedRiverCells) 1.0 else 0.0 },
            result.width, result.height, File(directory, "new-tributaries.png"))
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
            val x = ((transfer.crossingX_M - result.bounds.minX) / result.cellSizeM).toInt().coerceIn(0, result.width - 1)
            val y = ((transfer.crossingY_M - result.bounds.minY) / result.cellSizeM).toInt().coerceIn(0, result.height - 1)
            portImage.setRGB(x, result.height - y - 1, if (transfer.toRegion == result.region) Color.GREEN.rgb else Color.RED.rgb)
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

    private fun renderStitched(left: RegionalTerrainResult, right: RegionalTerrainResult, file: File) {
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
        ImageIO.write(image, "png", file)
    }

    private fun map(values: DoubleArray, width: Int, height: Int, file: File) {
        ImageIO.write(baseMap(values, width, height), "png", file)
    }
}
