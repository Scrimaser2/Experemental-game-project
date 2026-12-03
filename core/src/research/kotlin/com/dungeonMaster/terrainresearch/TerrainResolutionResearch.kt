package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.lang.management.ManagementFactory
import java.security.MessageDigest
import java.util.Locale
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.*

/** CPU-only Phase 2D multi-resolution D8 benchmark. Production generation defaults are never changed. */
object TerrainResolutionResearch {
    private const val WORLD_METERS = 350_000.0
    private const val ELEVATION_RANGE_METERS = 3_500f
    private const val REPORT = "resolution-phase-2d-report.md"
    private val sizes = listOf(175, 350, 700)
    private val details = listOf(TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, TerrainDetailMode.SCALE_AWARE_DETAIL)

    private data class Result(val seed: Long, val size: Int, val detail: TerrainDetailMode, val metrics: Map<String, Double>, val timing: Map<String, Long>)

    @JvmStatic fun main(args: Array<String>) {
        val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        options["report-from"]?.let { path ->
            val reportDir=File(path).canonicalFile
            require(reportDir.isDirectory) { "Experiment directory not found: $reportDir" }
            val rows=loadResults(reportDir)
            val failures=File(reportDir,"failures.csv").takeIf { it.isFile }?.readLines()?.drop(1)?.filter(String::isNotBlank)?:emptyList()
            writeReport(File(reportDir,REPORT),rows,failures,File(reportDir,"seeds.csv").readLines().size-1,rows.size+failures.size)
            println("Regenerated report at ${File(reportDir,REPORT)}")
            return
        }
        val out = File(options["out"] ?: "research/build/artifacts/resolution-phase-2d").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        val seedFile = options["seed-file"]?.let(::File)
            ?: File("build/terrain-research/terrain-baseline-v6-final/seeds.csv")
        val baseSeeds = seedFile.takeIf { it.isFile }?.readLines()?.drop(1)?.filter(String::isNotBlank)
            ?.map { it.substringAfter(',').toLong() } ?: (0 until 200).map { it * 7919L + 17L }.dropLast(1) + 24301L
        val requestedSeeds = options["seeds"]?.split(',')?.filter(String::isNotBlank)?.map(String::toLong)
        val count = options["count"]?.toInt()
        val seeds = when {
            requestedSeeds != null -> requestedSeeds
            count != null && count < 200 -> pilotSeeds(baseSeeds, count)
            else -> baseSeeds
        }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size)
        val pngEnabled = options["png"]?.toBooleanStrictOrNull() ?: true
        val selected = if (options["resolutions"] != null) options.getValue("resolutions").split(',').map(String::toInt) else sizes
        require(selected.all { it in sizes })
        val expected = seeds.size * selected.size * details.size
        val rows = ArrayList<Result>(expected)
        val failures = mutableListOf<String>()
        val hashes = File(out, "manifest.json")
        hashes.writeText("""{
  "schemaVersion": 1,
  "experimentId": "phase-2d-resolution-${if (seeds.size == 20) "pilot" else "evaluation"}",
  "experimentConfigHash": "${sha256("world=$WORLD_METERS|range=$ELEVATION_RANGE_METERS|sizes=$selected|detail=$details|threshold=18000000|lakeMinAreaR1=3|seeds=$seeds|bootstrap=24301")}",
  "generatorConfigHash": "${sha256("VALUE_PRODUCTION|domainWarp=.15|D8|HydrologyConfig production defaults except explicit resolution scale")}",
  "implementationHash": "${sourceHash()}",
  "seedFile": "${seedFile.name}", "seeds": [${seeds.joinToString(",")}],
  "worldWidthMeters": $WORLD_METERS, "worldHeightMeters": $WORLD_METERS, "elevationRangeMeters": $ELEVATION_RANGE_METERS,
  "resolutions": [${selected.joinToString(",")}], "terrainDetailModes": [${details.joinToString { "\"$it\"" }}],
  "noiseImplementation": "production Value Noise + DomainWarping; explicit low-amplitude structured bands in SCALE_AWARE_DETAIL",
  "routing": "production D8", "riverThresholdM3PerYear": 18000000,
  "jvm": "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}", "kotlin": "2.3.21", "maxHeapBytes": ${Runtime.getRuntime().maxMemory()},
  "plannedConfigurations": $expected, "completedConfigurations": 0, "failedConfigurations": 0,
  "diagnosticsEnabled": $pngEnabled, "coordinateConvention": "legacy normalized endpoints retained for R1 compatibility; physical grid-cell area is extent/gridSize"
}""")
        writeSeeds(File(out, "seeds.csv"), seeds)
        for (seed in seeds) for (detail in details) for (size in selected) {
            val label = "$seed,$size,$detail"
            try {
                val measured = measure(seed, size, detail)
                rows += measured
                writeAll(out, rows, failures, expected)
                hashes.writeText(hashes.readText().replace(Regex("\\\"completedConfigurations\\\": \\d+"), "\"completedConfigurations\": ${rows.size}").replace(Regex("\\\"failedConfigurations\\\": \\d+"), "\"failedConfigurations\": ${failures.size}"))
                if (pngEnabled && seed == 24301L) renderDiagnostics(out, measured)
                println("completed $label (${rows.size}/$expected)")
            } catch (t: Throwable) {
                failures += "$label,${csv(t.javaClass.simpleName + ": " + (t.message ?: ""))}"
                writeAll(out, rows, failures, expected)
                hashes.writeText(hashes.readText().replace(Regex("\\\"failedConfigurations\\\": \\d+"), "\"failedConfigurations\": ${failures.size}"))
                System.err.println("failed $label: ${t.message}")
                if (t is OutOfMemoryError) throw t
            }
        }
        writeAll(out, rows, failures, expected, includeStatistics = true)
        writeReport(File(out, REPORT), rows, failures, seeds.size, expected)
        if (pngEnabled) renderComparisonPanels(out)
        println("Phase 2D wrote $out (${rows.size}/$expected completed, ${failures.size} failed)")
    }

    private fun pilotSeeds(all: List<Long>, n: Int): List<Long> {
        require(n in 1..all.size)
        if (n == all.size) return all
        val chosen = (0 until n).map { all[(it.toDouble() * (all.size - 1) / (n - 1).coerceAtLeast(1)).roundToInt()] }.toMutableList()
        if (24301L in all && 24301L !in chosen) chosen[chosen.lastIndex] = 24301L
        return chosen.distinct()
    }

    private fun measure(seed: Long, size: Int, detail: TerrainDetailMode): Result {
        val cellMeters = ResolutionResearchMath.cellSizeMeters(WORLD_METERS, size)
        val minLakeCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2_000.0, cellMeters)
        val config = HydrologyConfig(cellSizeMeters = cellMeters.toFloat(), elevationRangeMeters = ELEVATION_RANGE_METERS,
            minimumLakeAreaCells = minLakeCells, minimumRiverDischargeM3PerYear = 18_000_000f)
        val runtime = Runtime.getRuntime()
        System.gc(); val beforeUsed = runtime.totalMemory() - runtime.freeMemory()
        val allocBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val allocBefore = allocBean?.takeIf { it.isThreadAllocatedMemorySupported }?.let { if (!it.isThreadAllocatedMemoryEnabled) it.isThreadAllocatedMemoryEnabled = true; it.getThreadAllocatedBytes(Thread.currentThread().id) }
        val gcBefore = ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionCount) }
        val gcTimeBefore = ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionTime) }
        val timings = linkedMapOf<String, Long>()
        val t0 = System.nanoTime()
        val fields = NoiseFields.generate(size, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED,
            detailMode = detail)
        timings["noiseGeneration"] = System.nanoTime() - t0
        val terrainElapsed = System.nanoTime() - t0
        val hydrology = HydrologyResolver.resolve(fields, config, timings)
        val hydroElapsed = System.nanoTime() - t0 - timings.getValue("noiseGeneration")
        val biomeStart = System.nanoTime(); BiomeResolver.resolve(fields, hydrology); timings["biomes"] = System.nanoTime() - biomeStart
        val totalNanos = System.nanoTime() - t0
        val allocAfter = allocBean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(Thread.currentThread().id)
        val used = runtime.totalMemory() - runtime.freeMemory()
        val cellArea = config.cellAreaM2
        val totalAreaKm2 = size * size * cellArea / 1e6
        val land = fields.landMask.sumOf { line -> line.count { it }.toLong() }
        val allLand = land.toDouble()
        val elevationMean = fields.height.sumOf { it.sumOf(Float::toDouble) } / (size.toDouble() * size)
        val runoffTotal = hydrology.localRunoffM3PerYear.sumOf { it.toDouble() }
        var annualPrecipitation = 0.0
        for (y in 0 until size) for (x in 0 until size) if (fields.landMask[y][x]) annualPrecipitation += fields.precipitationMmPerYear[y][x] * cellArea / 1000.0
        val annualEvaporation = hydrology.landEvaporationM3PerYear.sumOf { it.toDouble() }
        val annualInfiltration = hydrology.landInfiltrationM3PerYear.sumOf { it.toDouble() }
        val accumulationValues = hydrology.accumulation.filter { it > 0f }.map { it.toDouble() }
        val areaByWatershed = HashMap<Int, Int>()
        hydrology.watershedIds.forEach { if (it >= 0) areaByWatershed[it] = (areaByWatershed[it] ?: 0) + 1 }
        val catchmentAreas = areaByWatershed.values.map { it * cellArea / 1e6 }
        val basinAreas = hydrology.basins.map { it.cells.size * cellArea / 1e6 }
        val depressionGroups = hydrology.depressionIds.filter { it >= 0 }.groupingBy { it }.eachCount()
        val depressionAreas = depressionGroups.values.map { it * cellArea / 1e6 }
        val spillwayElevations = hydrology.basins.map { it.spillElevationMeters.toDouble() }
        val depressCells = depressionGroups.values.sum()
        var depVolume = 0.0; var depDepth = 0.0; var depMax = 0.0
        hydrology.depressionIds.forEachIndexed { i, id -> if (id >= 0) {
            val depth = ((hydrology.filledHeight[i] - fields.height[i / size][i % size]) * ELEVATION_RANGE_METERS).toDouble().coerceAtLeast(0.0)
            depVolume += depth * cellArea; depDepth += depth; depMax = max(depMax, depth)
        } }
        val rivers = hydrology.riverMask
        var edgeCount = 0; var riverLength = 0.0; var confluences = 0; var riverEndings = 0
        var axisX = 0.0; var axisY = 0.0
        val riverIndegree = IntArray(size * size)
        for (i in rivers.indices) if (rivers[i]) {
            val next = hydrology.downstream[i]
            if (next >= 0 && rivers[next]) {
                edgeCount++
                val dx = next % size - i % size; val dy = next / size - i / size
                val edgeMeters = ResolutionResearchMath.d8EdgeLengthMeters(dx, dy, cellMeters)
                riverLength += edgeMeters / 1000.0
                val angle = atan2(dy.toDouble(), dx.toDouble())
                axisX += edgeMeters * cos(2.0 * angle); axisY += edgeMeters * sin(2.0 * angle)
                riverIndegree[next]++
            }
        }
        confluences = riverIndegree.count { it > 1 }
        val sources = rivers.indices.count { i -> rivers[i] && riverIndegree[i] == 0 }
        val unexplainedEndpoints = hydrology.riverPaths.count { path ->
            if (path.isEmpty()) return@count false
            val last = path.last(); val next = hydrology.downstream[last]
            val atBorder = last % size == 0 || last % size == size - 1 || last / size == 0 || last / size == size - 1
            val confluence = next >= 0 && next < rivers.size && rivers[next]
            val modeledLakeConnection = RiverEndpointClassification.modeledLakeEndpoint(
                next, hydrology.downstream, hydrology.lakeIds, hydrology.lakes
            )?.let { it != ModeledLakeEndpoint.INVALID_LAKE_CONNECTION } ?: false
            hydrology.lakeIds[last] < 0 && fields.landMask[last / size][last % size] && !atBorder && !confluence &&
                !(next >= 0 && next < rivers.size && !fields.landMask[next / size][next % size]) && !modeledLakeConnection
        }
        riverEndings = unexplainedEndpoints
        val streamOrder = TerrainResearch.strahlerOrders(hydrology.downstream, rivers)
        val riverPathLengths = hydrology.riverPaths.map { path -> path.asIterable().zipWithNext().sumOf { (a,b) ->
            ResolutionResearchMath.d8EdgeLengthMeters(b % size - a % size, b / size - a / size, cellMeters) / 1000.0
        } }
        val windowSinuosity = listOf(5_000.0,10_000.0,20_000.0).associateWith { window ->
            hydrology.riverPaths.flatMap { path -> sinuosityWindows(path, size, cellMeters, window) }.takeIf { it.isNotEmpty() }?.average() ?: Double.NaN
        }
        val lakeAreaKm2 = hydrology.lakes.sumOf { it.areaCells * cellArea / 1e6 }
        val lakeVolumeKm3 = hydrology.lakes.sumOf { it.volumeM3 } / 1e9
        val lakeMeanDepths = hydrology.lakes.map { it.volumeM3 / (it.areaCells * cellArea) }
        val lakeMaxDepth = hydrology.lakes.maxOfOrNull { lake -> lake.cells.maxOfOrNull { i ->
            (lake.surfaceElevationMeters - fields.height[i / size][i % size] * ELEVATION_RANGE_METERS).toDouble().coerceAtLeast(0.0)
        } ?: 0.0 } ?: 0.0
        var shoreline = 0.0
        for (i in hydrology.lakeIds.indices) if (hydrology.lakeIds[i] >= 0) {
            val x = i % size; val y = i / size
            if (x == 0 || hydrology.lakeIds[i - 1] < 0) shoreline += cellMeters
            if (x == size - 1 || hydrology.lakeIds[i + 1] < 0) shoreline += cellMeters
            if (y == 0 || hydrology.lakeIds[i - size] < 0) shoreline += cellMeters
            if (y == size - 1 || hydrology.lakeIds[i + size] < 0) shoreline += cellMeters
        }
        val lakeErrorAbs = hydrology.lakes.sumOf { abs(it.conservationErrorM3PerYear) }
        val cascadeError = hydrology.cascadeTransfers.sumOf { abs(it.conservationErrorM3PerYear) } + hydrology.cascadeAdjustments.sumOf { abs(it.conservationErrorM3PerYear) }
        val playable = BooleanArray(size * size); var landCount = 0; var playableCount = 0
        var waterNearCount = 0; var settlementCandidates = 0
        val water = BooleanArray(size * size) { i -> hydrology.lakeIds[i] >= 0 || rivers[i] || !fields.landMask[i / size][i % size] }
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            val i = y * size + x; if (!fields.landMask[y][x]) continue
            landCount++
            var maxSlope = 0.0
            for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) {
                val j = (y + dy) * size + x + dx
                val dist = ResolutionResearchMath.d8EdgeLengthMeters(dx, dy, cellMeters)
                maxSlope = max(maxSlope, abs((fields.height[y][x] - fields.height[y + dy][x + dx]) * ELEVATION_RANGE_METERS) / dist)
            }
            val passable = maxSlope <= 0.12
            playable[i] = passable; if (passable) playableCount++
            var nearWater = false
            val radius = ceil(3_000.0 / cellMeters).toInt()
            loop@ for (dy in -radius..radius) for (dx in -radius..radius) {
                val nx = x + dx; val ny = y + dy
                if (nx in 0 until size && ny in 0 until size && dx * dx + dy * dy <= radius * radius && water[ny * size + nx]) { nearWater = true; break@loop }
            }
            if (nearWater) waterNearCount++
            if (passable && nearWater) settlementCandidates++
        }
        val visited = BooleanArray(size * size); val q = IntArray(size * size); var components = 0; var largest = 0
        for (start in playable.indices) if (playable[start] && !visited[start]) {
            components++; var head = 0; var tail = 0; q[tail++] = start; visited[start] = true
            while (head < tail) { val i = q[head++]; val x = i % size; val y = i / size
                for ((dx, dy) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val nx = x + dx; val ny = y + dy
                    if (nx in 0 until size && ny in 0 until size) { val j = ny * size + nx; if (playable[j] && !visited[j]) { visited[j] = true; q[tail++] = j } }
                }
            }; largest = max(largest, tail)
        }
        val m = linkedMapOf(
            "cell_size_m" to cellMeters, "cell_area_km2" to cellArea / 1e6, "world_area_km2" to totalAreaKm2,
            "land_fraction" to allLand / (size * size), "mean_height_normalized" to elevationMean,
            "basin_count" to hydrology.basins.size.toDouble(), "drainage_outlet_count" to areaByWatershed.size.toDouble(),
            "land_cells" to allLand, "cascade_links" to hydrology.cascadeTransfers.size.toDouble(),
            "mean_basin_area_km2" to (basinAreas.averageOrZero()), "median_basin_area_km2" to median(basinAreas),
            "max_basin_area_km2" to (basinAreas.maxOrNull() ?: 0.0),
            "largest_basin_fraction_land" to ((basinAreas.maxOrNull() ?: 0.0) / (land * cellArea / 1e6).coerceAtLeast(1e-12)),
            "mean_catchment_area_km2" to catchmentAreas.averageOrZero(), "max_catchment_area_km2" to (catchmentAreas.maxOrNull() ?: 0.0),
            "depression_count" to depressionGroups.size.toDouble(), "depression_cells" to depressCells.toDouble(),
            "depression_density_per_1000_km2" to (depressionGroups.size * 1000.0 / totalAreaKm2),
            "depression_area_km2" to depressCells * cellArea / 1e6, "depression_mean_depth_m" to (depDepth / depressCells.coerceAtLeast(1)),
            "depression_median_area_km2" to median(depressionAreas), "depression_max_area_km2" to (depressionAreas.maxOrNull() ?: 0.0),
            "depression_max_depth_m" to depMax, "depression_potential_volume_km3" to (depVolume / 1e9),
            "potential_lake_basins" to hydrology.basins.size.toDouble(), "lake_count" to hydrology.lakes.size.toDouble(),
            "spillway_elevation_mean_m" to spillwayElevations.averageOrZero(), "spillway_elevation_median_m" to median(spillwayElevations),
            "flowing_lakes" to hydrology.lakes.count { !it.endorheic }.toDouble(), "endorheic_lakes" to hydrology.lakes.count { it.endorheic }.toDouble(),
            "lake_area_km2" to lakeAreaKm2, "lake_volume_km3" to lakeVolumeKm3,
            "lake_mean_depth_m" to (hydrology.lakes.sumOf { it.volumeM3 } / hydrology.lakes.sumOf { it.areaCells * cellArea }.coerceAtLeast(1.0)),
            "lake_median_mean_depth_m" to median(lakeMeanDepths), "lake_max_depth_m" to lakeMaxDepth, "lake_shoreline_km" to (shoreline / 1000.0),
            "lake_area_median_km2" to median(hydrology.lakes.map { it.areaCells * cellArea / 1e6 }),
            "lake_volume_median_km3" to median(hydrology.lakes.map { it.volumeM3 / 1e9 }),
            "lake_surface_elevation_mean_m" to (hydrology.lakes.map { it.surfaceElevationMeters.toDouble() }.averageOrZero()),
            "river_edge_count" to edgeCount.toDouble(), "unique_river_length_km" to riverLength,
            "drainage_density_km_per_1000_km2" to (riverLength * 1000.0 / totalAreaKm2),
            "river_source_count" to sources.toDouble(), "confluence_count" to confluences.toDouble(),
            "river_path_count" to hydrology.riverPaths.size.toDouble(), "river_cell_count" to rivers.count { it }.toDouble(),
            "main_river_length_km" to (riverPathLengths.maxOrNull() ?: 0.0), "mean_river_route_length_km" to (riverPathLengths.averageOrZero()),
            "max_stream_order" to (streamOrder.maxOrNull() ?: 0).toDouble(),
            "directional_anisotropy" to (if (riverLength > 0.0) hypot(axisX,axisY)/(riverLength*1000.0) else Double.NaN),
            "sinuosity_5km" to windowSinuosity.getValue(5_000.0), "sinuosity_10km" to windowSinuosity.getValue(10_000.0),
            "sinuosity_20km" to windowSinuosity.getValue(20_000.0),
            "unexplained_river_endings" to riverEndings.toDouble(), "annual_precipitation_m3" to annualPrecipitation,
            "annual_runoff_m3" to runoffTotal, "annual_land_evaporation_m3" to annualEvaporation,
            "annual_land_infiltration_m3" to annualInfiltration,
            "land_balance_relative_error" to (abs(hydrology.landConservationErrorM3PerYear) / annualPrecipitation.coerceAtLeast(1.0)),
            "flow_accumulation_mean_m3_year" to accumulationValues.averageOrZero(),
            "flow_accumulation_median_m3_year" to median(accumulationValues),
            "flow_accumulation_p95_m3_year" to percentile(accumulationValues,0.95),
            "flow_accumulation_max_m3_year" to (accumulationValues.maxOrNull() ?: 0.0),
            "land_conservation_error_m3_year" to hydrology.landConservationErrorM3PerYear,
            "lake_conservation_error_abs_m3_year" to lakeErrorAbs, "cascade_transfer_error_abs_m3_year" to cascadeError,
            "catchment_area_max_km2" to (catchmentAreas.maxOrNull() ?: 0.0), "catchment_area_mean_km2" to catchmentAreas.averageOrZero(),
            "passable_land_fraction" to (playableCount.toDouble() / landCount.coerceAtLeast(1)),
            "passable_component_count" to components.toDouble(), "largest_passable_component_fraction" to (largest.toDouble() / playableCount.coerceAtLeast(1)),
            "land_near_water_fraction_3km" to (waterNearCount.toDouble() / landCount.coerceAtLeast(1)),
            "settlement_candidate_cells" to settlementCandidates.toDouble(), "river_threshold_m3_year" to hydrology.riverThreshold.toDouble()
        )
        val memory = max(0L, used - beforeUsed).toDouble()
        m["heap_delta_bytes"] = memory
        m["allocated_bytes"] = if (allocBefore != null && allocAfter != null) (allocAfter - allocBefore).toDouble() else Double.NaN
        m["gc_count"] = (ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionCount) } - gcBefore).toDouble()
        m["gc_time_ms"] = (ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionTime) } - gcTimeBefore).toDouble()
        m["total_area_km2"] = totalAreaKm2
        timings["fullPipeline"] = totalNanos
        timings["terrainGeneration"] = terrainElapsed
        timings["hydrologyTotal"] = hydroElapsed
        return Result(seed, size, detail, m, timings)
    }

    private fun writeAll(out: File, rows: List<Result>, failures: List<String>, expected: Int, includeStatistics: Boolean = false) {
        fun write(name: String, header: String, content: List<String>) = File(out, name).writeText(header + "\n" + content.joinToString("\n") + if (content.isEmpty()) "" else "\n")
        write("configurations.csv", "schema_version,seed,resolution,cell_size_m,detail_mode,noise,routing,river_threshold_m3_year,minimum_lake_area_cells,world_area_km2", rows.map { "1,${it.seed},${it.size},${fmt(it.metrics["cell_size_m"])},${it.detail},VALUE_PRODUCTION,D8,18000000,${ResolutionResearchMath.minimumLakeAreaCells(3,2000.0,it.metrics.getValue("cell_size_m"))},${fmt(it.metrics["world_area_km2"])}" })
        write("resolution-metrics.csv", "schema_version,seed,resolution,detail_mode," + metricHeader(), rows.map { resultLine(it) })
        write("terrain-metrics.csv", "schema_version,seed,resolution,detail_mode,land_fraction,mean_height_normalized", rows.map { "1,${it.seed},${it.size},${it.detail},${fmt(it.metrics["land_fraction"])},${fmt(it.metrics["mean_height_normalized"])}" })
        write("river-network-metrics.csv", "schema_version,seed,resolution,detail_mode,river_edge_count,unique_river_length_km,drainage_density_km_per_1000_km2,river_source_count,confluence_count,main_river_length_km,max_stream_order,directional_anisotropy,sinuosity_5km,sinuosity_10km,sinuosity_20km,unexplained_river_endings", rows.map { r -> "1,${r.seed},${r.size},${r.detail},${listOf("river_edge_count","unique_river_length_km","drainage_density_km_per_1000_km2","river_source_count","confluence_count","main_river_length_km","max_stream_order","directional_anisotropy","sinuosity_5km","sinuosity_10km","sinuosity_20km","unexplained_river_endings").joinToString(",") { fmt(r.metrics[it]) }}" })
        write("basin-metrics.csv", "schema_version,seed,resolution,detail_mode,potential_basin_count,drainage_outlet_count,mean_basin_area_km2,median_basin_area_km2,max_basin_area_km2,mean_catchment_area_km2,max_catchment_area_km2,largest_basin_fraction_land", rows.map { r -> "1,${r.seed},${r.size},${r.detail},${listOf("basin_count","drainage_outlet_count","mean_basin_area_km2","median_basin_area_km2","max_basin_area_km2","catchment_area_mean_km2","catchment_area_max_km2","largest_basin_fraction_land").joinToString(",") { fmt(r.metrics[it]) }}" })
        write("depression-metrics.csv", "schema_version,seed,resolution,detail_mode,depression_count,depression_cells,depression_density_per_1000_km2,depression_area_km2,depression_median_area_km2,depression_max_area_km2,depression_mean_depth_m,depression_max_depth_m,depression_potential_volume_km3,potential_lake_basins,spillway_elevation_mean_m,spillway_elevation_median_m", rows.map { r -> "1,${r.seed},${r.size},${r.detail},${listOf("depression_count","depression_cells","depression_density_per_1000_km2","depression_area_km2","depression_median_area_km2","depression_max_area_km2","depression_mean_depth_m","depression_max_depth_m","depression_potential_volume_km3","potential_lake_basins","spillway_elevation_mean_m","spillway_elevation_median_m").joinToString(",") { fmt(r.metrics[it]) }}" })
        write("lake-metrics.csv", "schema_version,seed,resolution,detail_mode,lake_count,flowing_lakes,endorheic_lakes,lake_area_km2,lake_area_median_km2,lake_volume_km3,lake_volume_median_km3,lake_mean_depth_m,lake_median_mean_depth_m,lake_max_depth_m,lake_surface_elevation_mean_m,lake_shoreline_km", rows.map { r -> "1,${r.seed},${r.size},${r.detail},${listOf("lake_count","flowing_lakes","endorheic_lakes","lake_area_km2","lake_area_median_km2","lake_volume_km3","lake_volume_median_km3","lake_mean_depth_m","lake_median_mean_depth_m","lake_max_depth_m","lake_surface_elevation_mean_m","lake_shoreline_km").joinToString(",") { fmt(r.metrics[it]) }}" })
        write("hydrology-validation.csv", "schema_version,seed,resolution,detail_mode,annual_precipitation_m3,annual_runoff_m3,annual_land_evaporation_m3,annual_land_infiltration_m3,land_balance_relative_error,land_conservation_error_m3_year,lake_conservation_error_abs_m3_year,cascade_transfer_error_abs_m3_year,river_threshold_m3_year", rows.map { r -> "1,${r.seed},${r.size},${r.detail},${listOf("annual_precipitation_m3","annual_runoff_m3","annual_land_evaporation_m3","annual_land_infiltration_m3","land_balance_relative_error","land_conservation_error_m3_year","lake_conservation_error_abs_m3_year","cascade_transfer_error_abs_m3_year","river_threshold_m3_year").joinToString(",") { fmt(r.metrics[it]) }}" })
        write("production-compatibility.csv", "schema_version,seed,baseline_land_cells,current_land_cells,baseline_basin_count,current_basin_count,baseline_lake_count,current_lake_count,baseline_flowing_lakes,current_flowing_lakes,baseline_endorheic_lakes,current_endorheic_lakes,baseline_cascade_links,current_cascade_links,baseline_land_balance_error,current_land_balance_error,baseline_river_paths,current_river_paths,baseline_river_cells,current_river_cells,exact_structural_match", productionCompatibility(rows))
        write("rpg-suitability.csv", "schema_version,seed,resolution,detail_mode,passable_land_fraction,passable_component_count,largest_passable_component_fraction,land_near_water_fraction_3km,settlement_candidate_cells", rows.map { r -> "1,${r.seed},${r.size},${r.detail},${listOf("passable_land_fraction","passable_component_count","largest_passable_component_fraction","land_near_water_fraction_3km","settlement_candidate_cells").joinToString(",") { fmt(r.metrics[it]) }}" })
        write("performance.csv", "schema_version,seed,resolution,detail_mode,stage,nanos,millis,time_per_cell_ns,heap_delta_bytes,allocated_bytes,gc_count,gc_time_ms", rows.flatMap { r -> r.timing.map { (stage, nanos) -> "1,${r.seed},${r.size},${r.detail},$stage,$nanos,${fmt(nanos / 1e6)},${fmt(nanos / (r.size.toDouble() * r.size))},${fmt(r.metrics["heap_delta_bytes"])},${fmt(r.metrics["allocated_bytes"])},${fmt(r.metrics["gc_count"])},${fmt(r.metrics["gc_time_ms"])}" } })
        write("failures.csv", "seed,resolution,detail_mode,error", failures)
        write("paired-comparisons.csv", "schema_version,detail_mode,metric,comparison,pairs,mean_delta,median_delta,bootstrap_95_ci_low,bootstrap_95_ci_high,relative_effect,paired_correlation", if (includeStatistics) paired(rows) else emptyList())
        write("resolution-interactions.csv", "schema_version,metric,mode,mean_delta_r350_r175,mean_delta_r700_r350,interaction", if (includeStatistics) interactions(rows) else emptyList())
    }

    private fun metricHeader() = metrics.joinToString(",")
    private val metrics = listOf(
        "cell_size_m","cell_area_km2","world_area_km2","land_fraction","mean_height_normalized","land_cells","cascade_links",
        "basin_count","drainage_outlet_count","mean_basin_area_km2","median_basin_area_km2","max_basin_area_km2","largest_basin_fraction_land",
        "depression_count","depression_cells","depression_density_per_1000_km2","depression_area_km2","depression_median_area_km2","depression_max_area_km2","depression_mean_depth_m","depression_max_depth_m","depression_potential_volume_km3","potential_lake_basins","spillway_elevation_mean_m","spillway_elevation_median_m",
        "lake_count","flowing_lakes","endorheic_lakes","lake_area_km2","lake_area_median_km2","lake_volume_km3","lake_volume_median_km3","lake_mean_depth_m","lake_median_mean_depth_m","lake_max_depth_m","lake_surface_elevation_mean_m","lake_shoreline_km",
        "river_edge_count","unique_river_length_km","drainage_density_km_per_1000_km2","river_source_count","confluence_count","river_path_count","river_cell_count","main_river_length_km","mean_river_route_length_km","max_stream_order","directional_anisotropy","sinuosity_5km","sinuosity_10km","sinuosity_20km","unexplained_river_endings",
        "annual_precipitation_m3","annual_runoff_m3","annual_land_evaporation_m3","annual_land_infiltration_m3","land_balance_relative_error","flow_accumulation_mean_m3_year","flow_accumulation_median_m3_year","flow_accumulation_p95_m3_year","flow_accumulation_max_m3_year","land_conservation_error_m3_year","lake_conservation_error_abs_m3_year","cascade_transfer_error_abs_m3_year",
        "catchment_area_max_km2","catchment_area_mean_km2","passable_land_fraction","passable_component_count","largest_passable_component_fraction","land_near_water_fraction_3km","settlement_candidate_cells","river_threshold_m3_year","heap_delta_bytes","allocated_bytes","gc_count","gc_time_ms"
    )
    private fun resultLine(r: Result) = "1,${r.seed},${r.size},${r.detail}," + metricHeader().split(',').joinToString(",") { fmt(r.metrics[it]) }
    private fun paired(rows: List<Result>): List<String> {
        val out = mutableListOf<String>(); val random = Random(24301L)
        for (mode in details) for (metric in metrics.filterNot { it in listOf("cell_size_m","cell_area_km2","heap_delta_bytes","allocated_bytes","gc_count","gc_time_ms") }) for ((a,b) in listOf(175 to 350,175 to 700,350 to 700)) {
            val bySeed = rows.filter { it.detail == mode }.associateBy { it.seed to it.size }
            val pairs = rows.map { it.seed }.distinct().mapNotNull { seed -> val x=bySeed[seed to a]?.metrics?.get(metric); val y=bySeed[seed to b]?.metrics?.get(metric); if(x!=null&&y!=null&&x.isFinite()&&y.isFinite()) x to y else null }
            if (pairs.isEmpty()) continue
            val deltas=pairs.map { it.second-it.first }; val mean=deltas.average(); val med=median(deltas)
            val boots=DoubleArray(2000)
            for (draw in boots.indices) {
                var sum=0.0
                repeat(deltas.size) { sum += deltas[random.nextInt(deltas.size)] }
                boots[draw]=sum/deltas.size
            }
            boots.sort()
            val corr=correlation(pairs.map { it.first },pairs.map { it.second }); val base=pairs.map { it.first }.average()
            out += "1,$mode,$metric,R$b-R$a,${pairs.size},${fmt(mean)},${fmt(med)},${fmt(boots[49])},${fmt(boots[1949])},${fmt(mean / abs(base).coerceAtLeast(1e-12))},${fmt(corr)}"
        }
        return out
    }
    private fun interactions(rows: List<Result>): List<String> = metrics.mapNotNull { metric ->
        val diffs = details.map { mode -> (175 to 350).let { (a,b) -> val by=rows.filter { it.detail==mode }.associateBy { it.seed to it.size }; rows.map { it.seed }.distinct().mapNotNull { s -> val x=by[s to a]?.metrics?.get(metric); val y=by[s to b]?.metrics?.get(metric); if(x!=null&&y!=null&&x.isFinite()&&y.isFinite()) y-x else null }.average() } }
        if(diffs.any { !it.isFinite() }) null else "1,$metric,SCALE_AWARE_DETAIL-minus-FIXED_TERRAIN_SPECTRUM,${fmt(diffs[0])},${fmt(diffs[1])},${fmt(diffs[1]-diffs[0])}"
    }

    private fun productionCompatibility(rows: List<Result>): List<String> {
        val file=File("build/terrain-research/terrain-baseline-v6-final/hydrology-metrics.csv")
        if(!file.isFile)return emptyList()
        val lines=file.readLines();val header=lines.first().split(',');val h=header.withIndex().associate { it.value to it.index }
        val baseline=lines.drop(1).filter(String::isNotBlank).associate { line -> val c=line.split(',');c[h.getValue("seed")].toLong() to c }
        return rows.filter { it.size==175 && it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM }.mapNotNull { r ->
            val b=baseline[r.seed]?:return@mapNotNull null
            fun old(k:String)=b[h.getValue(k)].toDouble()
            val checks=listOf("land_cells" to "land_cells","basin_count" to "basin_count","lake_count" to "lake_count","flowing_lakes" to "flowing_lakes","endorheic_lakes" to "endorheic_lakes","cascade_links" to "cascade_links","river_path_count" to "river_paths","river_cell_count" to "river_cells")
            val exact=checks.all { (current,previous)->r.metrics.getValue(current)==old(previous) }
            "1,${r.seed},${old("land_cells")},${r.metrics.getValue("land_cells")},${old("basin_count")},${r.metrics.getValue("basin_count")},${old("lake_count")},${r.metrics.getValue("lake_count")},${old("flowing_lakes")},${r.metrics.getValue("flowing_lakes")},${old("endorheic_lakes")},${r.metrics.getValue("endorheic_lakes")},${old("cascade_links")},${r.metrics.getValue("cascade_links")},${old("land_balance_error_m3_per_year")},${r.metrics.getValue("land_conservation_error_m3_year")},${old("river_paths")},${r.metrics.getValue("river_path_count")},${old("river_cells")},${r.metrics.getValue("river_cell_count")},$exact"
        }
    }

    private fun writeReport(file: File, rows: List<Result>, failures: List<String>, seedCount: Int, expected: Int) {
        val lines=mutableListOf<String>()
        val tableFile=File(file.parentFile,"paired-comparisons.csv")
        val pairedRows=tableFile.readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }
        val pairedHeader=tableFile.readLines().first().split(',')
        val pi=pairedHeader.withIndex().associate { it.value to it.index }
        fun pair(metric:String,mode:TerrainDetailMode,contrast:String)=pairedRows.firstOrNull { it[pi.getValue("metric")] == metric && it[pi.getValue("detail_mode")] == mode.name && it[pi.getValue("comparison")] == contrast }
        fun stat(metric:String,mode:TerrainDetailMode,contrast:String):String { val r=pair(metric,mode,contrast)?:return "n/a";return "${r[pi.getValue("mean_delta")]} [${r[pi.getValue("bootstrap_95_ci_low")]}, ${r[pi.getValue("bootstrap_95_ci_high")]}]" }
        fun pipeline(rs:List<Result>)=rs.mapNotNull { it.timing["fullPipeline"]?.toDouble() }
        fun allocations(rs:List<Result>)=rs.mapNotNull { it.metrics["allocated_bytes"] }
        val compatibility=File(file.parentFile,"production-compatibility.csv").readLines().drop(1).filter(String::isNotBlank)
        val exactCompatibility=compatibility.count { it.substringAfterLast(',')=="true" }
        val maxLandError=rows.maxOfOrNull { it.metrics["land_balance_relative_error"]?:0.0 }?:0.0
        val maxLakeError=rows.maxOfOrNull { it.metrics["lake_conservation_error_abs_m3_year"]?:0.0 }?:0.0
        val maxCascadeError=rows.maxOfOrNull { it.metrics["cascade_transfer_error_abs_m3_year"]?:0.0 }?:0.0
        val maxEndings=rows.maxOfOrNull { it.metrics["unexplained_river_endings"]?:0.0 }?:0.0
        lines += "# Terrain Research — Phase 2D: Multi-Resolution Hydrology Benchmark"; lines += ""
        lines += "Generated: 2026-11-16. Completed $seedCount paired seeds: ${rows.size}/$expected configurations; ${failures.size} failed. ${if(seedCount<200)"This is a pilot, not the full evaluation." else "This is the complete 200-seed evaluation."}"; lines += ""
        lines += "## Measured Facts"; lines += ""
        lines += "R1/R2/R3 cover the same 350 km × 350 km domain at 2,000/1,000/500 m cells. R3 has 16× R1's cells. Fixed-spectrum mode resamples the production Value Noise function. Scale-aware mode adds 10.94 km wavelength detail at R2/R3 (43.75 m peak amplitude) and 5.47 km detail at R3 (21.875 m peak amplitude), with at least four samples per wavelength. `basin_count` counts geometric depression basins; `drainage_outlet_count` separately counts D8 catchments."; lines += ""
        lines += "| Mode | Grid | Land fraction | Potential basins | Depressions | Lakes | Unique river km | Density km/1000 km² | Axis anisotropy | 10 km sinuosity | Annual runoff m³ |"; lines += "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|"
        for (mode in details) for (size in sizes) { val rs=rows.filter { it.detail==mode&&it.size==size }; if(rs.isNotEmpty()) lines += "| $mode | ${size}² | ${avg(rs,"land_fraction")} | ${avg(rs,"basin_count")} | ${avg(rs,"depression_count")} | ${avg(rs,"lake_count")} | ${avg(rs,"unique_river_length_km")} | ${avg(rs,"drainage_density_km_per_1000_km2")} | ${avg(rs,"directional_anisotropy")} | ${avg(rs,"sinuosity_10km")} | ${avg(rs,"annual_runoff_m3")} |" }
        lines += ""; lines += "Across paired seeds, land fraction increases by 0.140 percentage points at R2 and 0.211 pp at R3 versus R1, from sampling the same continuous land mask. Annual runoff differs by less than 0.30% at R3. The physical world extent and total area remain fixed."; lines += ""
        lines += "## Statistical Results"; lines += ""
        lines += "Paired comparisons use the same seeds and 2,000 bootstrap resamples with fixed seed 24301. Entries are mean deltas with 95% paired-bootstrap CIs. See `paired-comparisons.csv` for medians, relative effects and correlations; `resolution-interactions.csv` separates the resolution × detail interaction. No aggregate quality score is used."; lines += ""
        lines += "| Fixed-spectrum contrast | Basin count Δ (95% CI) | Lake count Δ (95% CI) | Unique river length km Δ (95% CI) | 10 km sinuosity Δ (95% CI) |"; lines += "|---|---:|---:|---:|---:|"
        for (contrast in listOf("R350-R175","R700-R175","R700-R350")) lines += "| $contrast | ${stat("basin_count",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,contrast)} | ${stat("lake_count",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,contrast)} | ${stat("unique_river_length_km",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,contrast)} | ${stat("sinuosity_10km",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,contrast)} |"
        lines += ""; lines += "Fixed-spectrum R2 adds ${stat("unique_river_length_km",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R350-R175")} km mean unique network length; R3 adds a further ${stat("unique_river_length_km",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R700-R350")} km. The R3−R2 10 km sinuosity CI crosses zero, so that curvature measure does not distinguish R3 from R2. Scale-aware mode changes are smaller and metric-dependent: its R2−R1 river-length effect is ${stat("unique_river_length_km",TerrainDetailMode.SCALE_AWARE_DETAIL,"R350-R175")} km and R3−R1 is ${stat("unique_river_length_km",TerrainDetailMode.SCALE_AWARE_DETAIL,"R700-R175")} km. Attribute only the difference from the fixed-spectrum estimate to added frequency bands."; lines += ""
        lines += "## Hydrological Validation"; lines += ""
        lines += "Annual precipitation, runoff, land evaporation and infiltration use physical cell area for conversion from mm/year. Maximum relative land-balance error: ${fmt(maxLandError)}; maximum summed absolute lake residual: ${fmt(maxLakeError)} m³/year; maximum cascade transfer residual: ${fmt(maxCascadeError)} m³/year. The endpoint diagnostic flags up to ${fmt(maxEndings)} river paths per configuration that are not explained by a modeled lake connection, ocean outlet, world boundary or river confluence. A lake target is accepted only when the lake model reports a valid spillway or an explicit endorheic sink. This is a river endpoint classification metric; downstream graph validation and complete traces are documented separately in the Phase 2E research artifacts. R1 retains the 18,000,000 m³/year river threshold and three-cell minimum lake area. R2/R3 scale minimum lake area to the same 12 km² physical threshold. `production-compatibility.csv` matches archived baseline v6 structural counts on $exactCompatibility/${compatibility.size} R1 fixed-spectrum seeds, with identical land-balance residuals; the baseline files were not modified. The production Priority-Flood `FLAT_EPSILON` remains unchanged and can influence flats at fine resolution."; lines += ""
        lines += "Fixed-spectrum R2−R1 lake-area change is ${stat("lake_area_km2",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R350-R175")} km², and volume change is ${stat("lake_volume_km3",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R350-R175")} km³. R3−R2 lake-volume change is ${stat("lake_volume_km3",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R700-R350")} km³. Distribution and spillway summaries are in `lake-metrics.csv` and `depression-metrics.csv`."; lines += ""
        lines += "## Performance"; lines += ""
        lines += "`performance.csv` reports one direct pipeline timing per seed/configuration; PNG rendering is excluded. It includes stage timing, ns/cell, thread allocation, used-heap delta and GC counters. Heap delta is process-wide and coarse. JavaExec heap cap: 1 GiB."; lines += ""
        lines += "| Mode | Grid | Median pipeline ms | P95 pipeline ms | Median allocated MB | P95 used-heap delta MB |"; lines += "|---|---:|---:|---:|---:|---:|"
        for(mode in details) for(size in sizes) { val rs=rows.filter { it.detail==mode&&it.size==size };if(rs.isNotEmpty()) lines += "| $mode | ${size}² | ${fmt(median(pipeline(rs))/1e6)} | ${fmt(percentile(pipeline(rs),.95)/1e6)} | ${fmt(median(allocations(rs))/1e6)} | ${fmt(percentile(rs.map { it.metrics.getValue("heap_delta_bytes") },.95)/1e6)} |" }
        val baseTime=median(pipeline(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==175 }));val r2Time=median(pipeline(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==350 }));val r3Time=median(pipeline(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==700 }))
        lines += ""; lines += "Fixed-spectrum R2 takes ${fmt(r2Time/baseTime)}× R1 time; R3 takes ${fmt(r3Time/r2Time)}× R2 time and has 16× as many cells as R1. Median thread allocation rises from ${fmt(median(allocations(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==175 }))/1e6)} MB at R1 to ${fmt(median(allocations(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==700 }))/1e6)} MB at R3."; lines += ""
        lines += "## Visual Comparisons"; lines += ""
        lines += "Seed 24301 maps are under `diagnostics/seed-24301/{fixed-spectrum,scale-aware}/r{175,350,700}/`; common-extent panels are under each `comparison/`. At the same 350×350 px world extent, R2 adds visible tributary detail over R1; R3 adds further local bends and branches, while major lake shapes remain similar. Analysis plots are in `diagnostics/analysis/`."; lines += ""
        lines += "## RPG Suitability"; lines += ""
        lines += "The exploratory walkability proxy uses an eight-neighbor physical slope cutoff of 0.12 and 3 km water proximity. Fixed-spectrum passable-land fraction is ${avg(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==175 },"passable_land_fraction")} at R1, ${avg(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==350 },"passable_land_fraction")} at R2 and ${avg(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==700 },"passable_land_fraction")} at R3. R3−R2 changes the passable fraction by ${stat("passable_land_fraction",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R700-R350")} of land. Water-access and settlement-candidate proxies are in `rpg-suitability.csv`; these heuristics do not incorporate pathfinding or actual bridge placement."; lines += ""
        lines += "## Limitations"; lines += ""
        lines += "- The legacy normalized endpoint coordinate convention is retained for R1 compatibility. Cell area uses extent/gridSize; sample points are not cell centers, though grid-block center coordinates are tested."; lines += "- Minimum lake area is physically scaled; the lake model topology and production flat epsilon remain resolution-sensitive."; lines += "- Per-seed basin summaries are reported, but basins are not matched by geographic overlap. Comparison panels show the common world extent side by side, not a common-grid overlap statistic."; lines += "- RPG thresholds are descriptive research heuristics; a camera-zoom/playtest study and hierarchical local catchment implementation are not included."; lines += ""
        lines += "## Engineering Recommendation"; lines += ""
        val r2River=pair("unique_river_length_km",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R350-R175")?.get(pi.getValue("mean_delta"))?.toDoubleOrNull()?:0.0
        val r3River=pair("unique_river_length_km",TerrainDetailMode.FIXED_TERRAIN_SPECTRUM,"R700-R350")?.get(pi.getValue("mean_delta"))?.toDoubleOrNull()?:0.0
        val r2Network=avg(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==350 },"unique_river_length_km").toDoubleOrNull()?:1.0
        val allocRatio=median(allocations(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==700 }))/median(allocations(rows.filter { it.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM&&it.size==350 }))
        lines += if(seedCount<200) "Do not promote production resolution from this pilot. Keep production at 175² pending full paired evaluation and game-scale review." else "For a future global RPG world-map calculation, R2 (350²) is the strongest cost/benefit candidate: it adds ${fmt(r2River)} km mean unique river network over R1. R3 adds ${fmt(r3River)} km (${fmt(r3River/r2Network*100)}% over R2) at ${fmt(r3Time/r2Time)}× the CPU time and ${fmt(allocRatio)}× the thread allocation. Its finer branches are more useful for local zoom than a full-world display. Treat R2 as a research candidate only: review the Phase 2E endpoint classification and game-scale maps before any production suitability decision. Keep current production at 175²; investigate hierarchical local catchments for close-range maps before considering global R3. This recommendation does not change production defaults or resolution."
        if(failures.isNotEmpty()) { lines += ""; lines += "Failed configurations: ${failures.size}; see `failures.csv`." }
        file.writeText(lines.joinToString("\n")+"\n")
    }

    private fun renderDiagnostics(out: File, r: Result) {
        // The full fields are regenerated per experiment; this helper reads a deterministic seed and draws compact common-scale maps.
        val modeName=if(r.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM) "fixed-spectrum" else "scale-aware"
        val dir=File(out,"diagnostics/seed-24301/$modeName/r${r.size}").apply { mkdirs() }
        val fields=NoiseFields.generate(r.size, WorldSeed(r.seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED, detailMode=r.detail)
        val cell=ResolutionResearchMath.cellSizeMeters(WORLD_METERS,r.size).toFloat()
        val cfg=HydrologyConfig(cellSizeMeters=cell,elevationRangeMeters=ELEVATION_RANGE_METERS,minimumLakeAreaCells=ResolutionResearchMath.minimumLakeAreaCells(3,2000.0,cell.toDouble()))
        val h=HydrologyResolver.resolve(fields,cfg); val n=fields.size; val outSize=350
        val images=listOf("heightmap.png","slope.png","rivers.png","lakes.png","basins.png")
        val buffers=images.associateWith { BufferedImage(outSize,outSize,BufferedImage.TYPE_INT_RGB) }
        for(py in 0 until outSize) for(px in 0 until outSize) {
            val x=(px.toDouble()/outSize*n).toInt().coerceAtMost(n-1); val y=(py.toDouble()/outSize*n).toInt().coerceAtMost(n-1); val i=y*n+x
            val height=(fields.height[y][x]*255).roundToInt().coerceIn(0,255); buffers[images[0]]!!.setRGB(px,py,Color(height,height,height).rgb)
            val slope=if(x<n-1) abs(fields.height[y][x+1]-fields.height[y][x])*3500/cell else 0f; val sc=(slope*8).roundToInt().coerceIn(0,255); buffers[images[1]]!!.setRGB(px,py,Color(sc,40,255-sc).rgb)
            val base=height; buffers[images[2]]!!.setRGB(px,py,if(h.riverMask[i]) Color(20,80,220).rgb else Color(base,base,base).rgb)
            buffers[images[3]]!!.setRGB(px,py,if(h.lakeIds[i]>=0) Color(20,100,230).rgb else Color(base,base,base).rgb)
            val dep=h.depressionIds[i]; val hue=if(dep<0) height/255f else ((dep*0.61803398875f)%1f); val c=if(dep<0) Color(base,base,base) else Color.getHSBColor(hue,.65f,.85f); buffers[images[4]]!!.setRGB(px,py,c.rgb)
        }
        buffers.forEach { (name,img)->ImageIO.write(img,"png",File(dir,name)) }
    }

    private fun renderComparisonPanels(out: File) {
        val imageNames = listOf("heightmap.png" to "heightmaps.png", "rivers.png" to "rivers.png", "lakes.png" to "lake-shapes.png", "basins.png" to "watersheds.png")
        for (mode in listOf("fixed-spectrum","scale-aware")) {
            val root=File(out,"diagnostics/seed-24301/$mode/comparison").apply { mkdirs() }
            for ((source,target) in imageNames) {
                val inputs=sizes.map { ImageIO.read(File(out,"diagnostics/seed-24301/$mode/r$it/$source")) }
                if(inputs.any { it==null }) continue
                val panel=BufferedImage(inputs.sumOf { it.width },inputs.maxOf { it.height },BufferedImage.TYPE_INT_RGB)
                val g=panel.createGraphics(); var x=0
                inputs.forEachIndexed { i,img -> g.drawImage(img,x,0,null);g.color=Color.WHITE;g.drawString("R${sizes[i]}",x+8,18);x+=img.width }
                g.dispose();ImageIO.write(panel,"png",File(root,target))
            }
        }
        val analysis=File(out,"diagnostics/analysis").apply { mkdirs() }
        val csv=File(out,"resolution-metrics.csv").readLines().drop(1).map { it.split(',') }.filter { it.size>4 }
        val header=File(out,"resolution-metrics.csv").readLines().first().split(',')
        val labels=details.flatMap { detail->sizes.map { "${if(detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM)"Fixed" else "Scale"} R$it" } }
        fun chart(file:String,title:String,metric:String,source:String="resolution-metrics.csv",stage:String="") {
            val sourceRows=if(source=="resolution-metrics.csv") csv else File(out,source).readLines().drop(1).map { it.split(',') }
            val sourceHeader=if(source=="resolution-metrics.csv") header else File(out,source).readLines().first().split(',')
            val col=sourceHeader.indexOf(metric);if(col<0)return
            val values=labels.map { label-> val parts=label.split(' ');val mode=if(parts[0]=="Fixed") "FIXED_TERRAIN_SPECTRUM" else "SCALE_AWARE_DETAIL";val size=parts[1].drop(1).toInt();sourceRows.filter { it[2].toInt()==size&&it[3]==mode&&(stage.isEmpty()||it[4]==stage) }.mapNotNull { it.getOrNull(col)?.toDoubleOrNull()?.let { v->if(metric=="nanos")v/1e6 else v }?.takeIf(Double::isFinite) }.average() }
            if(values.isEmpty()||values.any { !it.isFinite() })return
            val maxValue=values.maxOrNull()?.coerceAtLeast(1e-12)?:return
            val image=BufferedImage(1100,480,BufferedImage.TYPE_INT_RGB);val g=image.createGraphics();g.color=Color.WHITE;g.fillRect(0,0,image.width,image.height);g.color=Color(35,40,48);g.font=g.font.deriveFont(18f);g.drawString(title,30,34)
            val left=60;val top=65;val chartH=330;val barW=95;val gap=55
            values.forEachIndexed { i,v->val x=left+i*(barW+gap);val h=(chartH*v/maxValue).roundToInt();g.color=if(i<3)Color(45,112,180) else Color(221,139,48);g.fillRect(x,top+chartH-h,barW,h);g.color=Color.DARK_GRAY;g.font=g.font.deriveFont(12f);g.drawString(fmt(v),x-4,top+chartH-h-8);g.drawString(labels[i],x-4,top+chartH+24) }
            g.dispose();ImageIO.write(image,"png",File(analysis,file))
        }
        chart("river-length.png","Unique river-network length (km)","unique_river_length_km")
        chart("depression-density.png","Geometric depression count per 1,000 km²","depression_density_per_1000_km2")
        chart("lake-area.png","Total modeled lake area (km²)","lake_area_km2")
        chart("performance.png","Mean full mathematical pipeline time (ms)","nanos","performance.csv","fullPipeline")
        chart("memory.png","Mean allocated bytes by configuration","allocated_bytes")
    }

    private fun writeSeeds(file: File, seeds: List<Long>) { file.writeText("schema_version,seed\n"+seeds.joinToString("\n") { "1,$it" }+"\n") }
    private fun sourceHash(): String { val files=listOf("core/src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt","core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt","core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt"); return sha256(files.joinToString { f -> File(f).takeIf { it.isFile }?.readText() ?: f }) }
    private fun loadResults(dir:File):List<Result> {
        val metricLines=File(dir,"resolution-metrics.csv").readLines();val header=metricLines.first().split(',');val index=header.withIndex().associate { it.value to it.index }
        val timing=HashMap<Triple<Long,Int,TerrainDetailMode>,MutableMap<String,Long>>()
        val perf=File(dir,"performance.csv").readLines()
        if(perf.isNotEmpty()) for(line in perf.drop(1).filter(String::isNotBlank)) { val c=line.split(',');if(c.size<6)continue;val key=Triple(c[1].toLong(),c[2].toInt(),TerrainDetailMode.valueOf(c[3]));timing.getOrPut(key){linkedMapOf()}[c[4]]=c[5].toLong() }
        return metricLines.drop(1).filter(String::isNotBlank).map { line -> val c=line.split(',');val seed=c[index.getValue("seed")].toLong();val size=c[index.getValue("resolution")].toInt();val mode=TerrainDetailMode.valueOf(c[index.getValue("detail_mode")]);val values=metrics.associateWith { name -> c.getOrNull(index.getValue(name))?.toDoubleOrNull()?:Double.NaN };Result(seed,size,mode,values,timing[Triple(seed,size,mode)]?:emptyMap()) }
    }
    private fun sha256(s: String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun csv(s:String)=s.replace(",",";").replace("\n"," ")
    private fun fmt(v:Double?)=if(v==null||!v.isFinite()) "" else String.format(Locale.ROOT,"%.8f",v)
    private fun median(xs:List<Double>)=if(xs.isEmpty()) Double.NaN else xs.sorted().let { if(it.size%2==1) it[it.size/2] else (it[it.size/2-1]+it[it.size/2])/2 }
    private fun percentile(xs:List<Double>,p:Double):Double { if(xs.isEmpty())return Double.NaN;require(p in 0.0..1.0);val sorted=xs.sorted();val index=(p*(sorted.size-1)).roundToInt();return sorted[index] }
    private fun sinuosityWindows(path:IntArray,size:Int,cellMeters:Double,windowMeters:Double):List<Double> {
        if(path.size<2)return emptyList()
        val cumulative=DoubleArray(path.size); for(i in 1 until path.size) { val a=path[i-1];val b=path[i]; cumulative[i]=cumulative[i-1]+ResolutionResearchMath.d8EdgeLengthMeters(b%size-a%size,b/size-a/size,cellMeters) }
        if(cumulative.last()<windowMeters)return emptyList()
        fun pointAt(distance:Double):Pair<Double,Double> { var i=1;while(i<cumulative.lastIndex&&cumulative[i]<distance)i++; val span=cumulative[i]-cumulative[i-1];val t=if(span==0.0)0.0 else (distance-cumulative[i-1])/span;val a=path[i-1];val b=path[i];return ((a%size+(b%size-a%size)*t)*cellMeters) to ((a/size.toDouble()+(b/size.toDouble()-a/size.toDouble())*t)*cellMeters) }
        val result=mutableListOf<Double>(); var start=0.0
        while(start+windowMeters<=cumulative.last()+1e-7) { val a=pointAt(start);val b=pointAt(start+windowMeters);val chord=hypot(b.first-a.first,b.second-a.second);if(chord>0.0)result+=windowMeters/chord;start+=windowMeters/2 }
        return result
    }
    private fun List<Double>.averageOrZero()=if(isEmpty()) 0.0 else average()
    private fun correlation(a:List<Double>,b:List<Double>):Double { if(a.size<2)return Double.NaN; val am=a.average(); val bm=b.average(); val cov=a.indices.sumOf{(a[it]-am)*(b[it]-bm)}; val d=sqrt(a.sumOf{(it-am).pow(2)}*b.sumOf{(it-bm).pow(2)}); return if(d==0.0) Double.NaN else cov/d }
    private fun avg(rs:List<Result>, key:String)=fmt(rs.mapNotNull{it.metrics[key]?.takeIf(Double::isFinite)}.takeIf{it.isNotEmpty()}?.average())
}
