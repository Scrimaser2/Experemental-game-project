package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.awt.image.BufferedImage
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.*

/** CPU-only reproducible baseline collector. Output schemas are versioned independently of the game. */
object TerrainResearch {
    private const val CELL_METERS = 2_000.0
    private const val SIZE = 175
    private const val RESULT_SCHEMA = 5
    private const val PAIRED_HEADER = "schema_version,seed,raw_length_m,smoothed_length_m,raw_axis_anisotropy,smoothed_axis_anisotropy,raw_route_sinuosity,smoothed_route_sinuosity,raw_self_intersections,smoothed_self_intersections,path_count,path_endpoint_count"
    private val directions = listOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")

    @JvmStatic
    fun main(args: Array<String>) {
        val options = args.mapNotNull { arg -> arg.substringAfter("--", "").takeIf { it.contains('=') } }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        options["report-from"]?.let { path ->
            val dir = File(path).canonicalFile;
            val manifest = File(dir, "manifest.json").readText()
            requireReportSchema(manifest)
            val id = Regex("\\\"experimentId\\\":\\\"([^\\\"]+)\\\"").find(manifest)?.groupValues?.get(1)
                ?: error("experimentId missing in manifest")
            val hash = Regex("\\\"configHash\\\":\\\"([^\\\"]+)\\\"").find(manifest)?.groupValues?.get(1)
                ?: error("configHash missing in manifest")
            val seeds = File(dir, "seeds.csv").readLines().drop(1).filter { it.isNotBlank() }
                .map { it.substringAfter(',').toLong() }
            val target = File(options["report-out"] ?: error("--report-out is required; saved experiment directories are immutable" )).canonicalFile
            require(target.absolutePath != dir.absolutePath) { "Report output must be outside the experiment directory" }
            target.parentFile?.mkdirs()
            target.writeText(report(id, hash, seeds, dir)); println("Wrote report to $target"); return
        }
        val id = options["id"] ?: "terrain-baseline-v1"
        val count = options["count"]?.toInt() ?: 200
        val pngEnabled = options["png"]?.toBooleanStrictOrNull() ?: true
        val out = File(options["out"] ?: "research/build/artifacts/$id").canonicalFile
        require(count > 0)
        require(
            !out.exists() || out.listFiles().isNullOrEmpty()
        ) { "Refusing to overwrite non-empty experiment directory: $out" }
        out.mkdirs()
        val seeds =
            options["seeds"]?.split(',')?.map(String::toLong) ?: (0 until count).map { it.toLong() * 7919L + 17L }
                .let { list -> if (24301L in list || count != 200) list else list.dropLast(1) + 24301L }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size) { "Seed list must be non-empty and contain no duplicates" }
        File(
            out,
            "seeds.csv"
        ).writeText("schema_version,seed\n" + seeds.joinToString("\n") { "$RESULT_SCHEMA,$it" } + "\n")
        val minEffects = options.filterKeys { it.startsWith("min-effect-") }
            .toSortedMap().entries.joinToString(",") { "${it.key}=${it.value}" }
        val practicalEffects =
            options.filterKeys { it.startsWith("min-effect-") }.mapKeys { it.key.removePrefix("min-effect-") }
                .mapValues { it.value.toDouble() }
        require(practicalEffects.values.all { it.isFinite() && it >= 0.0 }) { "Minimum practical effects must be finite non-negative numbers" }
        val terrainConfig = "continentLayouts=4;landness=shape+continentalNoise*0.19;landThreshold=0;height=0.43+max(shape,-0.2)*0.25+noise(2.4)*0.46+noise(7)*0.13;warp=0.15"
        val climateConfig = "temperature=clamp(1-abs(ny-0.5)*1.8+noise*0.24);moisture=clamp(0.5+noise(1.1)*0.95);precipitation=clamp(90+humidity*1260+max(elevationNoise,0)*140,50,1800);evaporation=70+temperature*980;infiltration=35+humidity*115"
        val generatorConfig =
            "size=$SIZE|cellSizeMeters=$CELL_METERS|terrainVersion=1|hydrologyVersion=1|climateVersion=1|noise=VALUE+DOMAIN_WARPING|terrainConfig=$terrainConfig|climateConfig=$climateConfig|routing=D8|riverGeometry=CURRENT|hydrologyConfig=${HydrologyConfig()}"
        val config =
            "resultSchema=$RESULT_SCHEMA|generatorConfigHash=${sha256(generatorConfig)}|warmups=1|repeats=5|bootstrapIterations=2000|bootstrapSeed=24301|minimumPracticalEffects=$minEffects|png=$pngEnabled|visualSamples=min_median_max_land_fraction+24301|seedSet=${
                seeds.joinToString(",")
            }"
        val hash = sha256(config);
        val generatorHash = sha256(generatorConfig)
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory }
            ?: error("Unable to locate repository root from ${System.getProperty("user.dir")}")
        fun command(vararg args: String): Pair<Boolean, String> = runCatching {
            val process = ProcessBuilder(*args).directory(repoRoot).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText().trim()
            (process.waitFor() == 0) to output
        }.getOrElse { false to "" }
        val (commitOk, commitText) = command("git", "rev-parse", "HEAD")
        val gitCommit = commitText.takeIf { commitOk && it.isNotBlank() }
        val (statusOk, statusText) = command("git", "status", "--porcelain")
        val gitDirty: Boolean? = if (statusOk) statusText.isNotEmpty() else null
        val sourceInputs = listOf("core/src/main/kotlin", "core/src/main/java")
            .map { File(repoRoot, it) }.filter { it.exists() }
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.toList() }
            .sortedBy { it.relativeTo(repoRoot).invariantSeparatorsPath }
        val implementationCanonical = sourceInputs.joinToString("\n") { f ->
            "${f.relativeTo(repoRoot).invariantSeparatorsPath}\u0000${f.readText(Charsets.UTF_8)}"
        }
        val implementationHash = sha256(implementationCanonical)
        File(out, "manifest.json").writeText(
            """{
  "schemaVersion":1,"resultSchemaVersion":$RESULT_SCHEMA,"experimentId":${json(id)},"configHash":"$hash","generatorConfigHash":"$generatorHash","seedCount":${seeds.size},
  "implementation":{"gitCommit":${gitCommit?.let(::json) ?: "null"},"gitDirty":${gitDirty?.toString() ?: "null"},"javaVersion":${json(System.getProperty("java.version"))},"jvm":${json(System.getProperty("java.vm.name"))},"kotlinVersion":${json(KotlinVersion.CURRENT.toString())},"implementationHash":${json(implementationHash)},"implementationHashScope":"all core Kotlin and Java source files","implementationHashAlgorithm":"SHA-256 over sorted normalized relative paths and file contents"},
  "seedListFile":"seeds.csv","worldGeneration":{"terrainVersion":1,"hydrologyVersion":1,"climateVersion":1,"resolution":$SIZE,"cellSizeMeters":$CELL_METERS},
  "algorithms":{"noise":"VALUE+DOMAIN_WARPING","flowRouting":"D8","riverGeometry":"CURRENT"},
  "climate":{"precipitation":"90 + humidity*1260 + positive elevation noise*140 mm/year, clamped 50..1800","evaporation":"70 + temperature*980 mm/year","infiltration":"35 + humidity*115 mm/year","temperature":"latitude gradient + value noise"},
  "performance":{"warmups":1,"measuredRepeats":5,"bootstrapIterations":2000,"bootstrapSeed":24301},"diagnostics":{"pngEnabled":$pngEnabled,"selection":"minimum,median,maximum land fraction plus seed 24301"},"minimumPracticalEffects":${
                json(
                    minEffects
                )
            },"generatorConfigCanonical":${json(generatorConfig)},"configCanonical":${json(config)}
}"""
        )
        val rows = mutableListOf<Row>()
        val lakeRows = mutableListOf<String>();
        val depressionRows = mutableListOf<String>();
        val segmentRows = mutableListOf<String>()
        val geometryRows = mutableListOf<String>();
        val sinuosityRows = mutableListOf<String>();
        val directionalRows = mutableListOf<String>();
        val pairedRows = mutableListOf<String>();
        val distributionRows = mutableListOf<String>()
        val performance = mutableListOf<String>();
        val potentialRows = mutableListOf<String>();
        val cascadeRows = mutableListOf<String>()
        seeds.forEachIndexed { index, seed ->
            val timing = linkedMapOf<String, Long>()
            val start = System.nanoTime()
            val fields = NoiseFields.generate(SIZE, WorldSeed(seed))
            timing["noise"] = System.nanoTime() - start
            val hydroStart = System.nanoTime()
            val h = HydrologyResolver.resolve(fields, HydrologyConfig(), timing)
            val hydroNanos = System.nanoTime() - hydroStart
            val bioStart = System.nanoTime();
            val biomes = BiomeResolver.resolve(fields, h)
            timing["biomes"] = System.nanoTime() - bioStart
            val total = System.nanoTime() - start
            val row = measure(seed, fields, h, timing, total)
            rows += row
            val strahler = strahlerOrders(h)
            distributionRows += terrainDistributions(seed, fields, h)
            val depressionGroups =
                h.depressionIds.indices.filter { h.depressionIds[it] >= 0 }.groupBy { h.depressionIds[it] }
            depressionGroups.toSortedMap().forEach { (depressionId, cells) ->
                val minCell = cells.minByOrNull { fields.height[it / SIZE][it % SIZE] }!!
                val minElevation = fields.height[minCell / SIZE][minCell % SIZE] * h.elevationRangeMeters
                val spill = cells.maxOf { h.filledHeight[it].toDouble() * h.elevationRangeMeters };
                val volume = cells.sumOf {
                    (spill - fields.height[it / SIZE][it % SIZE] * h.elevationRangeMeters).coerceAtLeast(0.0) * HydrologyConfig().cellAreaM2
                }
                depressionRows += listOf(
                    RESULT_SCHEMA,
                    seed,
                    depressionId,
                    cells.size,
                    minCell % SIZE,
                    minCell / SIZE,
                    minElevation,
                    spill,
                    (spill - minElevation).coerceAtLeast(0.0),
                    volume
                ).joinToString(",")
            }
            h.basins.forEach { basin ->
                potentialRows += listOf(
                    RESULT_SCHEMA,
                    seed,
                    basin.id,
                    basin.cells.size,
                    basin.spillCell % SIZE,
                    basin.spillCell / SIZE,
                    basin.spillElevationMeters,
                    basin.maximumVolumeM3,
                    basin.catchmentAreaCells
                ).joinToString(",")
            }
            h.lakes.forEach { lake ->
                val maxDepth = lake.cells.maxOfOrNull {
                    (lake.surfaceElevationMeters - fields.height[it / SIZE][it % SIZE] * h.elevationRangeMeters).coerceAtLeast(
                        0f
                    )
                } ?: 0f; lakeRows += listOf(
                RESULT_SCHEMA,
                seed,
                lake.id,
                lake.basinId,
                lake.areaCells,
                lake.areaCells * CELL_METERS * CELL_METERS / 1e6,
                lake.volumeM3,
                lake.volumeM3 / (lake.areaCells * CELL_METERS * CELL_METERS),
                maxDepth,
                lake.surfaceElevationMeters,
                h.basins.getOrNull(lake.basinId)?.spillElevationMeters ?: "",
                lake.totalInflowM3PerYear,
                lake.evaporationLossM3PerYear,
                lake.infiltrationLossM3PerYear,
                lake.overflowM3PerYear,
                lake.endorheic,
                lake.equilibriumResidualM3PerYear,
                lake.conservationErrorM3PerYear
            ).joinToString(",")
            }
            h.riverPaths.forEachIndexed { riverId, path ->
                for (i in 0 until path.lastIndex) {
                    val a = path[i];
                    val b = path[i + 1];
                    val dx = (b % SIZE - a % SIZE).toDouble() * CELL_METERS;
                    val dy = (b / SIZE - a / SIZE).toDouble() * CELL_METERS
                    val len = hypot(dx, dy);
                    val flow = h.accumulation[a].toDouble();
                    val elevA = fields.height[a / SIZE][a % SIZE] * h.elevationRangeMeters
                    val elevB = fields.height[b / SIZE][b % SIZE] * h.elevationRangeMeters
                    val startType = if (i == 0) "source" else "channel";
                    val endType = if (i == path.lastIndex - 1) riverEndpointType(path.last(), h, fields) else "channel"
                    segmentRows += listOf(
                        RESULT_SCHEMA,
                        seed,
                        riverId,
                        i,
                        a % SIZE,
                        a / SIZE,
                        b % SIZE,
                        b / SIZE,
                        len,
                        screenAngleDegrees(dx, dy),
                        (elevA - elevB) / len,
                        flow,
                        flow,
                        RiverWidthResolver.radiusPixels(h.accumulation[a], h.riverThreshold) * 2,
                        startType,
                        endType,
                        h.watershedIds[a],
                        h.lakeIds[b],
                        strahler[a]
                    ).joinToString(",")
                }
                val rawPoints = path.map { (it % SIZE + .5) to (it / SIZE + .5) }
                val smoothPoints = RiverGeometryResolver.smooth(path, h, tilePixels = 1, stepsPerSegment = 8)
                    .map { it.x.toDouble() to it.y.toDouble() }
                listOf(
                    "RAW_D8_GEOMETRY" to rawPoints,
                    "CURRENT_SMOOTHED_GEOMETRY" to smoothPoints
                ).forEach { (mode, points) ->
                    for (i in 0 until points.lastIndex) {
                        val (x0, y0) = points[i]; val (x1, y1) = points[i + 1];
                        val dx = (x1 - x0) * CELL_METERS;
                        val dy = (y1 - y0) * CELL_METERS
                        val length = hypot(dx, dy); if (length <= 1e-6) continue
                        val angle = screenAngleDegrees(dx, dy)
                        val edge = geometryEdgeIndex(i, points.size, path.size)
                        geometryRows += listOf(
                            RESULT_SCHEMA,
                            seed,
                            riverId,
                            i,
                            mode,
                            x0,
                            y0,
                            x1,
                            y1,
                            length,
                            angle,
                            h.accumulation[path[edge]],
                            h.watershedIds[path.first()],
                            h.lakeIds[path.first()]
                        ).joinToString(",")
                    }
                    addSinuosityWindows(sinuosityRows, seed, riverId, path, points, mode, fields, h)
                }
            }
            directionalRows += directionRows(seed, h)
            pairedRows += pairedRiverMetrics(seed, h, fields)
            h.cascadeTransfers.forEach { transfer ->
                cascadeRows += listOf(
                    RESULT_SCHEMA,
                    seed,
                    transfer.fromBasinId,
                    transfer.toBasinId,
                    transfer.baselineFlowM3PerYear,
                    transfer.actualFlowM3PerYear,
                    transfer.appliedAdjustmentM3PerYear,
                    transfer.conservationErrorM3PerYear
                ).joinToString(",")
            }
            performance += benchmark(seed)
            println("[${index + 1}/${seeds.size}] seed=$seed totalMs=${total / 1e6}")
        }
        if (pngEnabled) {
            val ordered = rows.sortedBy { it.landFraction };
            val visualSeeds = (listOfNotNull(
                ordered.firstOrNull()?.seed,
                ordered.getOrNull(ordered.size / 2)?.seed,
                ordered.lastOrNull()?.seed
            ) + 24301L).distinct()
            visualSeeds.forEach { seed ->
                val fields = NoiseFields.generate(SIZE, WorldSeed(seed));
                val h = HydrologyResolver.resolve(fields);
                val paired = pairedRiverMetrics(seed, h, fields)
                renderDiagnostics(File(out, "diagnostics/seed-$seed"), fields, h, paired, sinuosityRows.filter { it.startsWith("$RESULT_SCHEMA,$seed,") })
            }
        }
        writeRows(File(out, "terrain-metrics.csv"), rows)
        writeTable(
            File(out, "hydrology-metrics.csv"),
            "schema_version,seed,land_cells,basin_count,lake_count,flowing_lakes,endorheic_lakes,cascade_links,land_balance_error_m3_per_year,river_paths,river_cells",
            rows.map { it.hydroCsv })
        writeTable(
            File(out, "depressions.csv"),
            "schema_version,seed,depression_id,cells,min_x,min_y,min_elevation_m,spill_height_m,max_depth_m,max_volume_m3",
            depressionRows
        )
        writeTable(
            File(out, "potential-basins.csv"),
            "schema_version,seed,basin_id,cells,spill_x,spill_y,spill_height_m,max_volume_m3,catchment_area_cells",
            potentialRows
        )
        writeTable(
            File(out, "lakes.csv"),
            "schema_version,seed,lake_id,basin_id,area_cells,area_km2,volume_m3,mean_depth_m,max_depth_m,surface_m,spill_m,inflow_m3_per_year,evaporation_m3_per_year,infiltration_m3_per_year,overflow_m3_per_year,endorheic,equilibrium_residual_m3_per_year,conservation_error_m3_per_year",
            lakeRows
        )
        writeTable(
            File(out, "river-segments.csv"),
            "schema_version,seed,river_id,segment_id,start_x,start_y,end_x,end_y,length_m,azimuth_deg,local_slope_m_per_m,accumulated_runoff_m3_per_year,accumulation_m3_per_year,width_px,start_type,end_type,watershed_id,lake_id,strahler_order",
            segmentRows
        )
        writeTable(
            File(out, "river-geometry.csv"),
            "schema_version,seed,river_id,segment_id,mode,x0_cells,y0_cells,x1_cells,y1_cells,length_m,azimuth_deg,accumulated_runoff_m3_per_year,watershed_id,lake_id",
            geometryRows
        )
        writeTable(
            File(out, "river-sinuosity.csv"),
            "schema_version,seed,river_id,mode,window_length_m,path_length_m,straight_distance_m,sinuosity,mean_directed_slope_m_per_m,total_elevation_variation_m_per_m,mean_accumulated_runoff_m3_per_year",
            sinuosityRows
        )
        writeTable(
            File(out, "directional-metrics.csv"),
            "schema_version,seed,mode,weighting,direction,count_or_weight,axis_anisotropy",
            directionalRows
        )
        writeTable(
            File(out, "raw-smoothed-paired.csv"),
            PAIRED_HEADER,
            pairedRows
        )
        writePairedSummary(File(out, "raw-smoothed-bootstrap.csv"), pairedRows, practicalEffects)
        writeTable(
            File(out, "terrain-distributions.csv"),
            "schema_version,seed,metric,unit,q05,q25,median,q75,q95,mean,max,flat_fraction_below_0_01,steep_fraction_at_least_0_05",
            distributionRows
        )
        writeTable(
            File(out, "cascade-transfers.csv"),
            "schema_version,seed,from_basin_id,to_basin_id,baseline_flow_m3_per_year,actual_flow_m3_per_year,applied_adjustment_m3_per_year,conservation_error_m3_per_year",
            cascadeRows
        )
        writeTable(
            File(out, "performance.csv"),
            "schema_version,seed,stage,repeats,median_nanos,p95_nanos,min_nanos,max_nanos,jvm_version,jvm_args,processor_count,heap_used_bytes",
            performance
        )
        writeStat(File(out, "summary.json"), rows)
        File(out, "report.md").writeText(report(id, hash, seeds, out))
        println("Wrote $out configHash=$hash")
    }

    private data class Row(
        val seed: Long,
        val heightMin: Double,
        val heightMax: Double,
        val heightMean: Double,
        val heightMedian: Double,
        val heightStd: Double,
        val landFraction: Double,
        val slopeMean: Double,
        val slopeMedian: Double,
        val slopeMax: Double,
        val autocorr1: Double,
        val landCells: Int,
        val basins: Int,
        val lakes: Int,
        val flowing: Int,
        val endorheic: Int,
        val cascade: Int,
        val landError: Double,
        val rivers: Int,
        val riverCells: Int,
        val totalNanos: Long,
        val directions: LongArray
    ) {
        val hydroCsv
            get() = listOf(
                RESULT_SCHEMA,
                seed,
                landCells,
                basins,
                lakes,
                flowing,
                endorheic,
                cascade,
                landError,
                rivers,
                riverCells
            ).joinToString(",")
    }

    private fun measure(seed: Long, f: NoiseFields, h: Hydrology, t: Map<String, Long>, total: Long): Row {
        val n = f.size;
        val heights = ArrayList<Double>();
        var land = 0;
        var slopeSum = 0.0;
        var slopeMax = 0.0;
        val slopes = ArrayList<Double>()
        val dirs = LongArray(8);
        var sumX = 0.0;
        var sumY = 0.0;
        var sumXX = 0.0;
        var sumYY = 0.0;
        var sumXY = 0.0;
        var count = 0
        for (y in 0 until n) for (x in 0 until n) {
            val z = f.height[y][x].toDouble(); heights += z; if (f.landMask[y][x]) land++
            if (x < n - 1 && y < n - 1 && f.landMask[y][x]) {
                val dzdx = (f.height[y][x + 1] - f.height[y][x]) * h.elevationRangeMeters / CELL_METERS;
                val dzdy = (f.height[y + 1][x] - f.height[y][x]) * h.elevationRangeMeters / CELL_METERS
                val s = hypot(dzdx, dzdy); slopes += s; slopeSum += s; slopeMax = max(slopeMax, s)
                val a = z;
                val b =
                    f.height[y][x + 1].toDouble(); sumX += a; sumY += b; sumXX += a * a; sumYY += b * b; sumXY += a * b; count++
            }
            val next = h.downstream[y * n + x]; if (next >= 0) {
                val dx = next % n - x;
                val dy = next / n - y;
                val k = when {
                    dx > 0 && dy == 0 -> 0; dx > 0 && dy > 0 -> 1; dx == 0 && dy > 0 -> 2; dx < 0 && dy > 0 -> 3; dx < 0 && dy == 0 -> 4; dx < 0 && dy < 0 -> 5; dx == 0 && dy < 0 -> 6; else -> 7
                }; dirs[k]++
            }
        }
        heights.sort(); slopes.sort();
        val mean = heights.average();
        val std = sqrt(heights.sumOf { (it - mean).pow(2) } / heights.size)
        val riverCells = h.riverMask.count { it }
        val cov = sumXY - sumX * sumY / count;
        val var0 = sumXX - sumX * sumX / count;
        val var1 = sumYY - sumY * sumY / count
        return Row(
            seed,
            heights.first(),
            heights.last(),
            mean,
            q(heights, .5),
            std,
            land.toDouble() / (n * n),
            slopeSum / slopes.size,
            q(slopes, .5),
            slopeMax,
            if (var0 * var1 <= 0.0) 0.0 else cov / sqrt(var0 * var1),
            land,
            h.basins.size,
            h.lakes.size,
            h.lakes.count { !it.endorheic },
            h.lakes.count { it.endorheic },
            h.cascadeTransfers.size,
            h.landConservationErrorM3PerYear,
            h.riverPaths.size,
            riverCells,
            total,
            dirs
        )
    }

    private fun q(v: List<Double>, p: Double) = v[((v.size - 1) * p).roundToInt()]
    internal fun strahlerOrders(
        downstream: IntArray,
        included: BooleanArray = BooleanArray(downstream.size) { true }
    ): IntArray {
        require(downstream.size == included.size)
        val indegree = IntArray(downstream.size);
        val maxUp = IntArray(downstream.size);
        val maxCount = IntArray(downstream.size);
        val order = IntArray(downstream.size)
        downstream.indices.filter { included[it] }
            .forEach { val n = downstream[it]; if (n >= 0 && included[n]) indegree[n]++ }
        val queue = java.util.ArrayDeque<Int>(); downstream.indices.filter { included[it] && indegree[it] == 0 }
            .forEach(queue::addLast);
        var visited = 0
        while (queue.isNotEmpty()) {
            val cell = queue.removeFirst(); visited++
            order[cell] = if (maxUp[cell] == 0) 1 else maxUp[cell] + if (maxCount[cell] >= 2) 1 else 0
            val next = downstream[cell]; if (next >= 0 && included[next]) {
                val current = order[cell]
                if (current > maxUp[next]) {
                    maxUp[next] = current; maxCount[next] = 1
                } else if (current == maxUp[next]) maxCount[next]++
                if (--indegree[next] == 0) queue.addLast(next)
            }
        }
        require(visited == included.count { it }) { "Drainage graph contains a cycle (${included.count { it } - visited} included cells unresolved)" }
        return order
    }

    private fun strahlerOrders(h: Hydrology) = strahlerOrders(h.downstream, h.riverMask)
    private fun addSinuosityWindows(
        out: MutableList<String>,
        seed: Long,
        river: Int,
        path: IntArray,
        points: List<Pair<Double, Double>>,
        mode: String,
        f: NoiseFields,
        h: Hydrology
    ) {
        if (points.size < 2) return
        val cumulative = DoubleArray(points.size); for (i in 1 until points.size) {
            val dx = (points[i].first - points[i - 1].first) * CELL_METERS;
            val dy = (points[i].second - points[i - 1].second) * CELL_METERS; cumulative[i] =
                cumulative[i - 1] + hypot(dx, dy)
        }
        val total = cumulative.last(); if (total <= 0) return
        fun segmentAt(distance: Double): Pair<Int, Double> {
            val i = (1 until cumulative.size).firstOrNull { cumulative[it] >= distance } ?: cumulative.lastIndex
            val span = cumulative[i] - cumulative[i - 1]
            return (i - 1) to if (span == 0.0) 0.0 else ((distance - cumulative[i - 1]) / span).coerceIn(0.0, 1.0)
        }
        fun at(distance: Double): Pair<Double, Double> {
            val (segment, t) = segmentAt(distance)
            return (points[segment].first + (points[segment + 1].first - points[segment].first) * t) to (points[segment].second + (points[segment + 1].second - points[segment].second) * t)
        }
        fun heightAt(distance: Double): Double {
            val (segment, t) = segmentAt(distance)
            val subdivisions = (points.size - 1) / (path.size - 1)
            val edge = geometryEdgeIndex(segment, points.size, path.size)
            val edgeT = (segment % subdivisions + t) / subdivisions
            val from = path[edge.coerceIn(0, path.lastIndex - 1)]
            val to = path[(edge + 1).coerceIn(1, path.lastIndex)]
            val z0 = f.height[from / SIZE][from % SIZE] * h.elevationRangeMeters
            val z1 = f.height[to / SIZE][to % SIZE] * h.elevationRangeMeters
            return z0 + (z1 - z0) * edgeT
        }
        for (window in listOf(5000.0, 10000.0, 20000.0)) {
            if (total + 1e-6 < window) continue
            val starts =
                generateSequence(0.0) { v -> if (v + window * 0.5 <= total - window + 1e-6) v + window * 0.5 else null }.toList()
                    .ifEmpty { listOf(0.0) }
            for (start in starts) {
                val a = at(start);
                val b = at(start + window);
                val chord = hypot(
                    (b.first - a.first) * CELL_METERS,
                    (b.second - a.second) * CELL_METERS
                ); if (chord < 1e-3) continue
                val end = start + window
                val startHeight = heightAt(start)
                val endHeight = heightAt(end)
                val cuts = (listOf(start) + cumulative.filter { it > start + 1e-8 && it < end - 1e-8 } + listOf(end)).sorted()
                val variation = cuts.zipWithNext().sumOf { (x, y) -> abs(heightAt(y) - heightAt(x)) }
                val flowSegments = (0 until points.lastIndex).map { segment ->
                    val edge = geometryEdgeIndex(segment, points.size, path.size)
                    Triple(cumulative[segment], cumulative[segment + 1], h.accumulation[path[edge]].toDouble())
                }
                val meanFlow = lengthWeightedMean(flowSegments, start, end) ?: continue
                val directedSlope = (startHeight - endHeight) / window
                out += listOf(
                    RESULT_SCHEMA,
                    seed,
                    river,
                    mode,
                    window,
                    window,
                    chord,
                    window / chord,
                    directedSlope,
                    variation / window,
                    meanFlow
                ).joinToString(",")
            }
        }
    }

    /** Samples are (start distance, end distance, value); partial overlaps contribute by covered length. */
    internal fun lengthWeightedMean(
        segments: List<Triple<Double, Double, Double>>,
        start: Double,
        end: Double
    ): Double? {
        val windowLength = end - start
        if (!windowLength.isFinite() || windowLength <= 0.0) return null
        var weightedTotal = 0.0
        var coveredLength = 0.0
        segments.forEach { (segmentStart, segmentEnd, value) ->
            if (!segmentStart.isFinite() || !segmentEnd.isFinite() || !value.isFinite() || segmentEnd <= segmentStart) return@forEach
            val overlap = min(end, segmentEnd) - max(start, segmentStart)
            if (overlap > 0.0) {
                weightedTotal += value * overlap
                coveredLength += overlap
            }
        }
        if (coveredLength + 1e-8 < windowLength || coveredLength - windowLength > 1e-8) return null
        return weightedTotal / coveredLength
    }

    private fun directionRows(seed: Long, h: Hydrology): List<String> {
        val rows = mutableListOf<String>();
        val cell = DoubleArray(8);
        val flow = DoubleArray(8)
        var undefined = 0
        for (i in h.downstream.indices) {
            val next = h.downstream[i]; if (next < 0) {
                undefined++; continue
            };
            val dx = next % h.gridSize - i % h.gridSize;
            val dy = next / h.gridSize - i / h.gridSize;
            val k = directionIndex(dx, dy); cell[k]++; flow[k] += h.accumulation[i].toDouble()
        }
        fun anis(v: DoubleArray): Double {
            val sum = v.sum(); if (sum == 0.0) return 0.0;
            var c = 0.0;
            var s = 0.0; for (i in 0..7) {
                val a = Math.toRadians(i * 45.0); c += v[i] * cos(2 * a); s += v[i] * sin(2 * a)
            }; return hypot(c, s) / sum
        }
        for (weight in listOf(
            "cell_count" to cell,
            "accumulated_runoff_weighted" to flow
        )) for (i in 0..7) rows += "$RESULT_SCHEMA,$seed,D8,${weight.first},${directions[i]},${weight.second[i]},${
            anis(
                weight.second
            )
        }"
        rows += "$RESULT_SCHEMA,$seed,D8,cell_count,undefined_ocean_or_outlet,$undefined,0.0"
        for (mode in listOf("RAW_D8_GEOMETRY", "CURRENT_SMOOTHED_GEOMETRY")) for (weighting in listOf(
            "unweighted",
            "length_weighted",
            "accumulated_runoff_weighted"
        )) {
            val values = DoubleArray(8); h.riverPaths.forEach { path ->
                val pts =
                    if (mode == "RAW_D8_GEOMETRY") path.map { (it % h.gridSize + .5) to (it / h.gridSize + .5) } else RiverGeometryResolver.smooth(
                        path,
                        h,
                        tilePixels = 1,
                        stepsPerSegment = 8
                    ).map { it.x.toDouble() to it.y.toDouble() }; for (i in 0 until pts.lastIndex) {
                val dx = pts[i + 1].first - pts[i].first;
                val dy = pts[i + 1].second - pts[i].second;
                val len = hypot(dx, dy);
                val edge = geometryEdgeIndex(i, pts.size, path.size)
                val w = when (weighting) {
                    "length_weighted" -> len; "accumulated_runoff_weighted" -> len * h.accumulation[path[edge]].toDouble(); else -> 1.0
                }; values[directionIndex(dx, dy, continuous = true)] += w
            }
            }
            for (i in values.indices) rows += "$RESULT_SCHEMA,$seed,$mode,$weighting,${directions[i]},${values[i]},${
                anis(
                    values
                )
            }"
        }
        return rows
    }

    internal fun screenAngleDegrees(dx: Double, dy: Double): Double {
        require(dx != 0.0 || dy != 0.0); return (Math.toDegrees(atan2(dy, dx)) + 360.0) % 360.0
    }

    internal fun directionIndex(dx: Double, dy: Double, continuous: Boolean = false): Int =
        (floor((screenAngleDegrees(dx, dy) + 22.5) / 45.0).toInt() % 8)

    private fun directionIndex(dx: Int, dy: Int) = directionIndex(dx.toDouble(), dy.toDouble())

    internal fun geometryEdgeIndex(segmentIndex: Int, pointCount: Int, pathPointCount: Int): Int {
        require(pathPointCount >= 2) { "At least two source D8 points are required" }
        val sourceEdges = pathPointCount - 1
        val geometrySegments = pointCount - 1
        require(geometrySegments > 0 && geometrySegments % sourceEdges == 0) {
            "Geometry points cannot be mapped evenly to source D8 edges"
        }
        require(segmentIndex in 0 until geometrySegments)
        val subdivisions = geometrySegments / sourceEdges
        return (segmentIndex / subdivisions).coerceAtMost(sourceEdges - 1)
    }

    internal fun routeSinuosity(points: List<Pair<Double, Double>>): Double? {
        if (points.size < 2) return null
        val length = (0 until points.lastIndex).sumOf { i ->
            hypot(points[i + 1].first - points[i].first, points[i + 1].second - points[i].second)
        }
        val chord = hypot(points.last().first - points.first().first, points.last().second - points.first().second)
        return (length / chord).takeIf { chord > 1e-12 && it.isFinite() }
    }

    private fun riverEndpointType(cell: Int, h: Hydrology, fields: NoiseFields): String {
        if (h.lakeIds[cell] >= 0) return "lake"
        val next = h.downstream[cell]
        if (next == -1) return "mouth"
        if (next !in h.downstream.indices) return "invalidDownstream"
        if (!fields.landMask[next / h.gridSize][next % h.gridSize]) return "mouth"
        if (h.riverMask[next]) return "confluence"
        when (RiverEndpointClassification.modeledLakeEndpoint(next, h.downstream, h.lakeIds, h.lakes)) {
            ModeledLakeEndpoint.LAKE_INLET, ModeledLakeEndpoint.ENDORHEIC_SINK -> return "lake"
            ModeledLakeEndpoint.INVALID_LAKE_CONNECTION -> return "lakeConnectivityDefect"
            null -> Unit
        }
        return "terminal"
    }

    private fun terrainDistributions(seed: Long, f: NoiseFields, h: Hydrology): List<String> {
        val heights = f.height.flatMap { row -> row.map { it.toDouble() } }.sorted();
        val slopes = mutableListOf<Double>();
        val n = f.size
        for (y in 0 until n - 1) for (x in 0 until n - 1) if (f.landMask[y][x]) {
            val gx = (f.height[y][x + 1] - f.height[y][x]) * h.elevationRangeMeters / CELL_METERS;
            val gy = (f.height[y + 1][x] - f.height[y][x]) * h.elevationRangeMeters / CELL_METERS; slopes += hypot(
                gx,
                gy
            )
        }
        fun line(name: String, unit: String, v: List<Double>): String {
            val mean = v.average();
            val flat: Any = if (name == "slope") v.count { it < .01 }.toDouble() / v.size else "";
            val steep: Any = if (name == "slope") v.count { it >= .05 }.toDouble() / v.size else ""; return listOf(
                RESULT_SCHEMA,
                seed,
                name,
                unit,
                q(v, .05),
                q(v, .25),
                q(v, .5),
                q(v, .75),
                q(v, .95),
                mean,
                v.last(),
                flat,
                steep
            ).joinToString(",")
        }
        return listOf(line("height", "normalized", heights), line("slope", "m_per_m", slopes.sorted()))
    }

    private fun benchmark(seed: Long): List<String> {
        val stages = listOf(
            "noise",
            "priorityFlood",
            "d8FlowDirection",
            "flowAccumulation",
            "watersheds",
            "depressionsAndBasins",
            "lakeBalanceAndCascades",
            "riverNetwork",
            "hydrology_total",
            "biomes",
            "generation_total"
        )
        repeat(1) {
            val f = NoiseFields.generate(SIZE, WorldSeed(seed));
            val h = HydrologyResolver.resolve(f, HydrologyConfig()); BiomeResolver.resolve(f, h)
        }
        val samples = stages.associateWith { mutableListOf<Long>() }
        repeat(5) {
            val allStart = System.nanoTime();
            val noiseStart = System.nanoTime();
            val fields =
                NoiseFields.generate(SIZE, WorldSeed(seed)); samples.getValue("noise") += System.nanoTime() - noiseStart
            val stagesMap = linkedMapOf<String, Long>();
            val hydroStart = System.nanoTime();
            val hydrology = HydrologyResolver.resolve(
                fields,
                HydrologyConfig(),
                stagesMap
            ); samples.getValue("hydrology_total") += System.nanoTime() - hydroStart
            stagesMap.forEach { (stage, nanos) -> if (stage in samples) samples.getValue(stage) += nanos }
            val bioStart = System.nanoTime(); BiomeResolver.resolve(
            fields,
            hydrology
        ); samples.getValue("biomes") += System.nanoTime() - bioStart
            samples.getValue("generation_total") += System.nanoTime() - allStart
        }
        val runtime = java.lang.management.ManagementFactory.getRuntimeMXBean();
        val args = runtime.inputArguments.joinToString("|")
        val heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        val out = mutableListOf<String>()
        for (stage in stages) {
            val v = samples.getValue(stage).sorted();
            val med = v[(v.size - 1) / 2];
            val p95 = v[kotlin.math.ceil(v.size * .95).toInt() - 1]
            out += listOf(
                RESULT_SCHEMA,
                seed,
                stage,
                v.size,
                med,
                p95,
                v.first(),
                v.last(),
                runtime.vmVersion,
                csv(args),
                Runtime.getRuntime().availableProcessors(),
                heap
            ).joinToString(",")
        }; return out
    }

    private fun pairedRiverMetrics(seed: Long, h: Hydrology, f: NoiseFields): String {
        data class Summary(
            var length: Double = 0.0,
            var c: Double = 0.0,
            var s: Double = 0.0,
            var weight: Double = 0.0,
            var crossings: Int = 0
        )

        val summaries = mapOf("RAW_D8_GEOMETRY" to Summary(), "CURRENT_SMOOTHED_GEOMETRY" to Summary());
        val routeSinuosity = mutableMapOf<String, MutableList<Double>>()
        val endpoints = mutableSetOf<Int>(); h.riverPaths.forEach { path ->
            if (path.isNotEmpty()) {
                endpoints += path.first(); endpoints += path.last()
            }
        }
        h.riverPaths.forEach { path ->
            for (mode in summaries.keys) {
                val points =
                    if (mode == "RAW_D8_GEOMETRY") path.map { (it % h.gridSize + .5) to (it / h.gridSize + .5) } else RiverGeometryResolver.smooth(
                        path,
                        h,
                        tilePixels = 1,
                        stepsPerSegment = 8
                    ).map { it.x.toDouble() to it.y.toDouble() };
                val sum = summaries.getValue(mode)
                for (i in 0 until points.lastIndex) {
                    val dx = points[i + 1].first - points[i].first;
                    val dy = points[i + 1].second - points[i].second;
                    val len = hypot(dx, dy) * CELL_METERS; if (len < 1e-7) continue;
                    val angle = Math.toRadians(screenAngleDegrees(dx, dy) * 2); sum.length += len; sum.c += len * cos(
                        angle
                    ); sum.s += len * sin(angle); sum.weight += len
                }
                sum.crossings += countSelfIntersections(points)
                if (points.size >= 2) {
                    routeSinuosity(points)?.let { routeSinuosity.getOrPut(mode) { mutableListOf() } += it }
                }
            }
        }
        fun anis(s: Summary) = if (s.weight == 0.0) 0.0 else hypot(s.c, s.s) / s.weight
        fun sm(mode: String): Any = routeSinuosity[mode]?.average()?.takeIf { it.isFinite() } ?: ""
        // River paths are generated as routes from source to outlet. Endpoints are retained by both render modes.
        return listOf(
            RESULT_SCHEMA,
            seed,
            summaries.getValue("RAW_D8_GEOMETRY").length,
            summaries.getValue("CURRENT_SMOOTHED_GEOMETRY").length,
            anis(summaries.getValue("RAW_D8_GEOMETRY")),
            anis(summaries.getValue("CURRENT_SMOOTHED_GEOMETRY")),
            sm("RAW_D8_GEOMETRY"),
            sm("CURRENT_SMOOTHED_GEOMETRY"),
            summaries.getValue("RAW_D8_GEOMETRY").crossings,
            summaries.getValue("CURRENT_SMOOTHED_GEOMETRY").crossings,
            h.riverPaths.size,
            endpoints.size
        ).joinToString(",")
    }

    internal fun countSelfIntersections(points: List<Pair<Double, Double>>): Int {
        if (points.size < 4) return 0
        val buckets = HashMap<Long, MutableList<Int>>();
        val seen = HashSet<Long>();
        var hits = 0
        fun key(x: Int, y: Int) = ((x.toLong()) shl 32) xor (y.toLong() and 0xffffffffL)
        for (i in 0 until points.lastIndex) {
            val a = points[i];
            val b = points[i + 1];
            val minX = floor(min(a.first, b.first) * 4).toInt();
            val maxX = floor(max(a.first, b.first) * 4).toInt();
            val minY = floor(min(a.second, b.second) * 4).toInt();
            val maxY = floor(max(a.second, b.second) * 4).toInt();
            val candidates = HashSet<Int>()
            for (x in minX..maxX) for (y in minY..maxY) buckets[key(x, y)]?.let { candidates.addAll(it) }
            for (j in candidates) if (j < i - 1) {
                val pair = (j.toLong() shl 32) or (i.toLong() and 0xffffffffL); if (seen.add(pair) && segmentsCross(
                        points[j],
                        points[j + 1],
                        a,
                        b
                    )
                ) hits++
            }
            for (x in minX..maxX) for (y in minY..maxY) buckets.getOrPut(key(x, y)) { mutableListOf() } += i
        }; return hits
    }

    private fun segmentsCross(
        a: Pair<Double, Double>,
        b: Pair<Double, Double>,
        c: Pair<Double, Double>,
        d: Pair<Double, Double>
    ): Boolean {
        fun orient(p: Pair<Double, Double>, q: Pair<Double, Double>, r: Pair<Double, Double>) =
            (q.first - p.first) * (r.second - p.second) - (q.second - p.second) * (r.first - p.first)

        val x = orient(a, b, c);
        val y = orient(a, b, d);
        val z = orient(c, d, a);
        val w = orient(c, d, b)
        val scale =
            maxOf(1.0, hypot(b.first - a.first, b.second - a.second), hypot(d.first - c.first, d.second - c.second))
        val eps = 1e-12 * scale * scale
        return (x > eps && y < -eps || x < -eps && y > eps) && (z > eps && w < -eps || z < -eps && w > eps)
    }

    private fun writePairedSummary(file: File, rows: List<String>, thresholds: Map<String, Double>) {
        val names = listOf(
            "raw_length_m",
            "smoothed_length_m",
            "raw_axis_anisotropy",
            "smoothed_axis_anisotropy",
            "raw_route_sinuosity",
            "smoothed_route_sinuosity"
        )
        val parsed = rows.map { it.split(',') };
        val out =
            mutableListOf("schema_version,metric,pairs,mean_delta_smoothed_minus_raw,median_delta,bootstrap_95_ci_low,bootstrap_95_ci_high,relative_effect,paired_correlation,minimum_practical_effect,exceeds_minimum_practical_effect")
        names.filter { it.startsWith("raw_") }.forEach { name ->
            val a = names.indexOf(name);
            val b = a + 1;
            val pairs = parsed.mapNotNull { r ->
                val x = r.getOrNull(a + 2)?.toDoubleOrNull();
                val y = r.getOrNull(b + 2)
                    ?.toDoubleOrNull(); if (x == null || y == null || !x.isFinite() || !y.isFinite()) null else x to y
            };
            val deltas = pairs.map { it.second - it.first }; if (deltas.isEmpty()) return@forEach
            val rand = Random(0x5EEDL + a);
            val boots = DoubleArray(2000) {
                var total = 0.0; repeat(deltas.size) { total += deltas[rand.nextInt(deltas.size)] }; total / deltas.size
            }.sortedArray();
            val sorted = deltas.sorted();
            val mean = deltas.average();
            val base =
                parsed.mapNotNull { it.getOrNull(a + 2)?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } }.average();
            val relative = if (base == 0.0 || !base.isFinite()) "" else mean / base
            val mx = pairs.map { it.first }.average();
            val my = pairs.map { it.second }.average();
            val cov = pairs.sumOf { (it.first - mx) * (it.second - my) };
            val vx = pairs.sumOf { (it.first - mx).pow(2) };
            val vy = pairs.sumOf { (it.second - my).pow(2) };
            val corr = if (pairs.size < 2 || vx * vy == 0.0) "" else cov / sqrt(vx * vy)
            val metric = name.removePrefix("raw_");
            val threshold = thresholds[metric];
            val practical = threshold?.let { abs(mean) >= it }?.toString() ?: ""
            out += "$RESULT_SCHEMA,$metric,${deltas.size},$mean,${
                q(
                    sorted,
                    .5
                )
            },${boots[(.025 * boots.size).toInt()]},${boots[(.975 * boots.size).toInt()]},$relative,$corr,${threshold ?: ""},$practical"
        }; writeTable(file, out.first(), out.drop(1))
    }

    private fun writeRows(file: File, rows: List<Row>) {
        val head =
            "schema_version,seed,height_min_norm,height_max_norm,height_mean_norm,height_median_norm,height_std_norm,land_fraction,slope_mean_m_per_m,slope_median_m_per_m,slope_max_m_per_m,autocorr_lag1,land_cells,basins,lakes,flowing_lakes,endorheic_lakes,cascade_links,land_conservation_error_m3_per_year,river_paths,river_cells,total_nanos,direction_E,direction_SE,direction_S,direction_SW,direction_W,direction_NW,direction_N,direction_NE"
        writeTable(
            file,
            head,
            rows.map {
                listOf(
                    RESULT_SCHEMA,
                    it.seed,
                    it.heightMin,
                    it.heightMax,
                    it.heightMean,
                    it.heightMedian,
                    it.heightStd,
                    it.landFraction,
                    it.slopeMean,
                    it.slopeMedian,
                    it.slopeMax,
                    it.autocorr1,
                    it.landCells,
                    it.basins,
                    it.lakes,
                    it.flowing,
                    it.endorheic,
                    it.cascade,
                    it.landError,
                    it.rivers,
                    it.riverCells,
                    it.totalNanos,
                    *it.directions.toTypedArray()
                ).joinToString(",")
            })
    }

    private fun writeTable(file: File, head: String, rows: List<String>) {
        file.parentFile.mkdirs(); file.writeText(head + "\n" + rows.joinToString("\n") + if (rows.isEmpty()) "" else "\n")
    }

    private fun csv(value: String) =
        if (value.any { it == ',' || it == '"' || it == '\n' }) "\"${value.replace("\"", "\"\"")}\"" else value

    private fun json(value: String) =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun writeStat(file: File, r: List<Row>) {
        val values = listOf(
            "height_mean_norm" to r.map { it.heightMean },
            "height_std_norm" to r.map { it.heightStd },
            "land_fraction" to r.map { it.landFraction },
            "slope_mean_m_per_m" to r.map { it.slopeMean },
            "slope_median_m_per_m" to r.map { it.slopeMedian },
            "slope_max_m_per_m" to r.map { it.slopeMax },
            "height_autocorrelation_east_lag1" to r.map { it.autocorr1 },
            "basins" to r.map { it.basins.toDouble() },
            "lakes" to r.map { it.lakes.toDouble() },
            "flowing_lakes" to r.map { it.flowing.toDouble() },
            "endorheic_lakes" to r.map { it.endorheic.toDouble() },
            "cascade_links" to r.map { it.cascade.toDouble() },
            "land_conservation_error_m3_per_year" to r.map { it.landError },
            "river_paths" to r.map { it.rivers.toDouble() },
            "river_cells" to r.map { it.riverCells.toDouble() },
            "generation_single_pass_ms" to r.map { it.totalNanos / 1e6 })
        file.writeText(
            "{\n  \"schemaVersion\":$RESULT_SCHEMA,\n  \"seedCount\":${r.size},\n  \"metrics\":{\n" + values.joinToString(
                ",\n"
            ) { (name, v) ->
                val sorted = v.sorted();
                val m = v.average(); "    \"$name\":{\"valid\":${v.size},\"missing\":0,\"mean\":$m,\"median\":${
                q(
                    sorted,
                    .5
                )
            },\"q05\":${q(sorted, .05)},\"q25\":${q(sorted, .25)},\"q75\":${q(sorted, .75)},\"q95\":${
                q(
                    sorted,
                    .95
                )
            },\"min\":${sorted.first()},\"max\":${sorted.last()},\"stdDev\":${sqrt(v.sumOf { (it - m).pow(2) } / v.size)}}"
            } + "\n  }\n}\n"
        )
    }

    private fun report(id: String, hash: String, seeds: List<Long>, out: File): String {
        val generatorHash = Regex("\\\"generatorConfigHash\\\":\\\"([^\\\"]+)\\\"")
            .find(File(out, "manifest.json").readText())?.groupValues?.get(1) ?: "unavailable"
        fun data(name: String) = File(out, name).readLines().drop(1).filter { it.isNotBlank() }.map { parseCsv(it) }
        fun nums(rows: List<List<String>>, index: Int) =
            rows.mapNotNull { it.getOrNull(index)?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } }

        fun stats(name: String, v: List<Double>) =
            if (v.isEmpty()) "| $name | 0 | n/a | n/a | n/a | n/a |" else "| $name | ${v.size} | ${
                v.average().fmt()
            } | ${q(v.sorted(), .5).fmt()} | ${v.minOrNull()!!.fmt()} | ${v.maxOrNull()!!.fmt()} |"

        val metricsRows = data("terrain-metrics.csv");
        val hydro = data("hydrology-metrics.csv");
        val distributions = data("terrain-distributions.csv");
        val depressionData = data("depressions.csv")
        val distByMetric = distributions.groupBy { it[2] }
        val height = distByMetric["height"].orEmpty();
        val slope = distByMetric["slope"].orEmpty()
        val baseMetrics = listOf(
            "Height mean (normalized)" to nums(metricsRows, 4),
            "Height standard deviation" to nums(metricsRows, 6),
            "Land fraction" to nums(metricsRows, 7),
            "Mean land slope (m/m)" to nums(metricsRows, 8),
            "Median land slope (m/m)" to nums(metricsRows, 9),
            "Land fraction with slope < 0.01 m/m" to nums(slope, 11),
            "Land fraction with slope ≥ 0.05 m/m" to nums(slope, 12),
            "Eastward height autocorrelation (lag 1)" to nums(metricsRows, 11),
            "Geometric depressions / seed" to hydro.map { it[1] }.distinct()
                .map { seed -> depressionData.count { it[1] == seed }.toDouble() },
            "Potential basins / seed" to nums(hydro, 3),
            "Filled lakes / seed" to nums(hydro, 4),
            "Flowing lakes / seed" to nums(hydro, 5),
            "Endorheic lakes / seed" to nums(hydro, 6),
            "River paths / seed" to nums(hydro, 9),
            "River cells / seed" to nums(hydro, 10)
        )
        val metrics = baseMetrics.joinToString("\n") { (name, v) -> stats(name, v) }
        val heightQs = listOf(
            "height q05" to nums(height, 4),
            "height q25" to nums(height, 5),
            "height median" to nums(height, 6),
            "height q75" to nums(height, 7),
            "height q95" to nums(height, 8),
            "slope q05 (m/m)" to nums(slope, 4),
            "slope q25 (m/m)" to nums(slope, 5),
            "slope median (m/m)" to nums(slope, 6),
            "slope q75 (m/m)" to nums(slope, 7),
            "slope q95 (m/m)" to nums(slope, 8)
        )
        val quantiles = heightQs.joinToString("\n") { (name, v) -> stats(name, v) }
        val lakes = data("lakes.csv");
        val lakeSummary = listOf(
            "Lake area (km²)" to nums(lakes, 5),
            "Lake volume (m³)" to nums(lakes, 6),
            "Lake mean depth (m)" to nums(lakes, 7),
            "Lake maximum depth (m)" to nums(lakes, 8)
        )
        val lakeStats = lakeSummary.joinToString("\n") { (name, v) -> stats(name, v) }
        val lakeErrors = nums(lakes, 17);
        val equilibrium = nums(lakes, 16);
        val landErrors = nums(hydro, 8).map { abs(it) };
        val cascadeErrors = nums(data("cascade-transfers.csv"), 7).map { abs(it) }
        val directional = data("directional-metrics.csv");
        val anisotropy = directional.groupBy { it[2] + "|" + it[3] }.mapValues { (_, rs) ->
            rs.groupBy { it[1] }.values.mapNotNull {
                it.firstOrNull()?.getOrNull(6)?.toDoubleOrNull()
            }
        }
        val directionalSummary = anisotropy.entries.joinToString("\n") { (key, v) ->
            "| ${
                key.replace(
                    "|",
                    " / "
                )
            } | ${v.size} | ${v.average().fmt()} |"
        }
        val bootstrap = data("raw-smoothed-bootstrap.csv")
        val effectTable = bootstrap.joinToString("\n") { r ->
            "| ${r[1]} | ${r[2]} | ${r[3].toDouble().fmt()} | ${
                r[4].toDouble().fmt()
            } | [${r[5].toDouble().fmt()}, ${
                r[6].toDouble().fmt()
            }] | ${r[8].ifBlank { "n/a" }} | ${r[9].ifBlank { "none" }} | ${r[10].ifBlank { "n/a" }} |"
        }
        val performance = data("performance.csv");
        val perfGroups = performance.groupBy { it[2] };
        val stageTable = perfGroups.entries.sortedBy { it.key }.joinToString("\n") { (stage, rs) ->
            val med = nums(rs, 4).map { it / 1e6 };
            val p95 = nums(rs, 5).map { it / 1e6 }; "| $stage | ${rs.size} | ${
            q(
                med.sorted(),
                .5
            ).fmt()
        } | ${q(p95.sorted(), .5).fmt()} | ${med.minOrNull()!!.fmt()}–${med.maxOrNull()!!.fmt()} |"
        }
        val generation = perfGroups["generation_total"].orEmpty();
        val times = nums(generation, 4).map { it / 1e6 };
        val heap = nums(generation, 11)
        val timeSummary = "${times.size} seeds, one warmup and five measured runs each; median of per-seed medians ${
            q(
                times.sorted(),
                .5
            ).fmt()
        } ms; range ${times.minOrNull()!!.fmt()}–${times.maxOrNull()!!.fmt()} ms. Median sampled heap ${
            q(
                heap.sorted(),
                .5
            ).fmt()
        } bytes."
        val endpointGroups =
            data("river-segments.csv").filter { it.getOrNull(15) != "channel" }.groupingBy { it[15] }.eachCount()
                .toSortedMap()
        val endpoints = endpointGroups.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            .ifBlank { "no terminal segments exported" }
        val topDirections =
            directional.filter { it[2] == "D8" && it[3] == "cell_count" && it[4] != "undefined_ocean_or_outlet" }
                .groupBy { it[4] }
                .mapValues { (_, rs) -> nums(rs, 5).average() }.entries.sortedByDescending { it.value }.take(3)
                .joinToString(", ") { "${it.key} ${it.value.fmt()} cells" }
        val water = "Land conservation error: mean |error| ${
            landErrors.average().fmt()
        } m³/year, maximum ${
            landErrors.maxOrNull()?.fmt() ?: "n/a"
        }; lake local equilibrium residual max |value| ${
            equilibrium.maxOfOrNull { abs(it) }?.fmt() ?: "n/a"
        } m³/year; lake conservation error max |value| ${
            lakeErrors.maxOfOrNull { abs(it) }?.fmt() ?: "n/a"
        } m³/year; cascade-transfer error max |value| ${cascadeErrors.maxOrNull()?.fmt() ?: "n/a"} m³/year."
        return """# Terrain Research: $id

Config hash: `$hash`
Generator config hash: `$generatorHash`
Result schema: $RESULT_SCHEMA
Seeds: ${seeds.size}; control seed 24301 ${if (24301L in seeds) "is included" else "is not included in this experiment"}. The ordered seed list is in `seeds.csv`.

## Summary

| Metric | Valid | Mean | Median | Min | Max |
|---|---:|---:|---:|---:|---:|
""" + metrics + """

## Height and slope quantiles

| Metric | Valid seeds | Mean per-seed quantile |
|---|---:|---:|
""" + heightQs.joinToString("\n") { (name, v) -> "| $name | ${v.size} | ${v.average().fmt()} |" } + """

## Lake distributions

| Metric | Valid lakes | Mean | Median | Min | Max |
|---|---:|---:|---:|---:|---:|
""" + lakeStats + """

## Water balance checks

""" + water + """

Global water balance is not calculated as one scalar: the model mixes land runoff with lake-local precipitation and uses internal lake transfers. The CSVs keep those terms separate to avoid counting a cascade as external water input.

## Directional bias

| Network / weighting | Seeds | Mean axial anisotropy |
|---|---:|---:|
|---|---:|---:|
""" + directionalSummary + """

Most frequent D8 cell directions: $topDirections. Accumulated-runoff-weighted counts deliberately count the same accumulated runoff again at downstream cells.

## RAW vs smoothed

| Metric | Paired seeds | Mean delta (smoothed − raw) | Median delta | Paired bootstrap 95% CI | Pair correlation | Min practical effect | Threshold reached |
|---|---:|---:|---:|---:|---:|---:|---:|
""" + effectTable + """

## Performance

""" + timeSummary + """

| Stage | Seeds | Median per-seed median (ms) | Median per-seed P95 (ms) | Median range (ms) |
|---|---:|---:|---:|---:|
""" + stageTable + """

River terminal segment classifications: $endpoints.

## Methods and limits

- Height metrics use normalized source height in [0,1]. Land area is land-cell count × 4 km²; the map contains 122,500 km².
- Slope is the forward-difference physical gradient magnitude (m/m), using 3.5 km elevation range and 2 km cell spacing.
- Lag-1 autocorrelation uses east-neighbor height samples centered on the measured mean. Slope is a land-cell gradient in m/m; distributions and flat/steep fractions are in `terrain-distributions.csv`.
- `depressions.csv` records geometric filled depressions, `potential-basins.csv` the production basin candidates, and `lakes.csv` the filled production lakes. Geometric spill level is the maximum Priority-Flood filled level over each component; its volume is the terrain volume to that level. Catchment area is only reported for production basins.
- `river-geometry.csv` stores raw D8 and production-smoothed segments. `river-sinuosity.csv` reports descriptive, unpaired 5/10/20 km windows within each path; paths shorter than a window have no observation. Each row reports window-local directed slope, total elevation variation, sinuosity ratio, and length-weighted accumulated runoff (m³/year).
- Direction angles use screen coordinates: 0° east, 90° south, clockwise. `strahler_order` uses the river-mask D8 subgraph and source-to-outlet topological traversal. `self_intersections` count strict interior crossings between non-adjacent segments within each route; confluences between routes are not counted.
- Schema 5 defines `raw-smoothed-paired.csv` as whole-route paired sinuosity, path-based length and anisotropy, self-intersections, route count, and endpoint count. `raw-smoothed-bootstrap.csv` resamples matched seed-paired deltas using 2,000 draws and a fixed internal seed. Shared downstream edges are repeated for every source route, so these are not unique-network totals. Axis anisotropy is the length-weighted axial resultant, not a test of geographic realism.
- `performance.csv` has one warmup and five measured runs per seed and stage. P95 with five repetitions equals the slowest observation. Heap is a process-wide snapshot after sampling, not per-stage allocation; JVM allocation volume is not measured.
- The collector also emits directional histograms, D8 undefined outlet/ocean counts, cascade-transfer errors, raw/smoothed self-intersections and path endpoint counts (the same production paths feed both geometry modes). PSD analysis and a separate numerical measure of visible raster gaps remain out of scope; raster gaps are not claimed to be measured.

## Phase 2 recommendations

1. Add radial PSD and two-axis/diagonal autocorrelation to assess spatial structure independently of octave labels.
2. Define a whole-world water balance using explicit external boundary discharge and lake cascade accounting; retain current land, lake-equilibrium, lake-conservation, and transfer residuals as separate terms.
3. Measure rendered river continuity and junction preservation on raster masks at production resolution, then compare those counts with the vector centerlines.
4. Use the same fixed seeds and practical-effect thresholds for future noise or routing variants; compare them with these per-seed baseline rows before considering production changes.

See the CSV exports, `summary.json`, and `diagnostics/seed-24301/`.
""".trimIndent() + "\n"
    }

    private fun Double.fmt() = String.format(Locale.ROOT, "%.6f", this)
    private fun parseCsv(line: String): List<String> {
        val cells = mutableListOf<String>();
        val cell = StringBuilder();
        var quoted = false;
        var i = 0
        while (i < line.length) {
            val c = line[i]; if (c == '"') {
                if (quoted && i + 1 < line.length && line[i + 1] == '"') {
                    cell.append('"'); i++
                } else quoted = !quoted
            } else if (c == ',' && !quoted) {
                cells += cell.toString(); cell.setLength(0)
            } else cell.append(c); i++
        }; cells += cell.toString(); return cells
    }

    private fun renderDiagnostics(dir: File, f: NoiseFields, h: Hydrology, paired: String, windowRows: List<String>) {
        dir.mkdirs();
        val n = f.size;
        val scale = 32;
        val img = BufferedImage(n * scale, n * scale, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until n) for (x in 0 until n) {
            val v = (f.height[y][x] * 255).roundToInt().coerceIn(0, 255);
            val c =
                if (f.landMask[y][x]) (v shl 16) or (v shl 8) or v else 0x17304f; for (sy in 0 until scale) for (sx in 0 until scale) img.setRGB(
                x * scale + sx,
                y * scale + sy,
                c
            )
        }
        ImageIO.write(img, "png", File(dir, "heightmap.png"))
        fun river(smoothed: Boolean): BufferedImage {
            val im = BufferedImage(n * scale, n * scale, BufferedImage.TYPE_INT_RGB);
            val g = im.createGraphics(); g.drawImage(img, 0, 0, null); g.color =
                java.awt.Color(30, 180, 235); g.stroke = java.awt.BasicStroke(
                1f,
                java.awt.BasicStroke.CAP_ROUND,
                java.awt.BasicStroke.JOIN_ROUND
            ); h.riverPaths.forEach { path ->
                if (smoothed) {
                    val pts = RiverGeometryResolver.smooth(
                        path,
                        h,
                        tilePixels = scale,
                        stepsPerSegment = 8
                    ); for (i in 0 until pts.lastIndex) {
                        g.stroke = java.awt.BasicStroke(
                            max(1f, pts[i].radius + pts[i + 1].radius),
                            java.awt.BasicStroke.CAP_ROUND,
                            java.awt.BasicStroke.JOIN_ROUND
                        ); g.drawLine(pts[i].x.toInt(), pts[i].y.toInt(), pts[i + 1].x.toInt(), pts[i + 1].y.toInt())
                    }
                } else for (i in 0 until path.lastIndex) {
                    val a = path[i];
                    val b = path[i + 1];
                    val radius = RiverWidthResolver.radiusPixels(h.accumulation[a], h.riverThreshold); g.stroke =
                        java.awt.BasicStroke(
                            radius * 2f,
                            java.awt.BasicStroke.CAP_ROUND,
                            java.awt.BasicStroke.JOIN_ROUND
                        ); g.drawLine(
                        (a % n * scale + scale / 2),
                        (a / n * scale + scale / 2),
                        (b % n * scale + scale / 2),
                        (b / n * scale + scale / 2)
                    )
                }
            }; g.dispose(); return im
        }

        val raw = river(false);
        val smooth = river(true)
        ImageIO.write(raw, "png", File(dir, "rivers-raw.png")); ImageIO.write(
            smooth,
            "png",
            File(dir, "rivers-smoothed.png")
        )
        val panel = raw.width / 2;
        val side = BufferedImage(panel * 2, panel, BufferedImage.TYPE_INT_RGB);
        val sg = side.createGraphics(); sg.drawImage(raw, 0, 0, panel, panel, null); sg.drawImage(
            smooth,
            panel,
            0,
            panel,
            panel,
            null
        ); sg.color = java.awt.Color.WHITE; sg.drawString("RAW D8", 20, 30); sg.drawString(
            "CURRENT SMOOTHED",
            panel + 20,
            30
        ); sg.dispose()
        ImageIO.write(side, "png", File(dir, "rivers-side-by-side.png"))
        val hist = BufferedImage(760, 400, BufferedImage.TYPE_INT_RGB);
        val hg = hist.createGraphics(); hg.color = java.awt.Color.WHITE; hg.fillRect(
            0,
            0,
            hist.width,
            hist.height
        ); hg.color = java.awt.Color.DARK_GRAY; hg.drawString(
            "Direction counts: D8, raw paths, smoothed geometry",
            20,
            24
        )
        val counts = Array(3) { DoubleArray(8) }
        for (nextIndex in h.downstream.indices) {
            val next = h.downstream[nextIndex]; if (next < 0) continue;
            val dx = next % n - nextIndex % n;
            val dy = next / n - nextIndex / n; counts[0][directionIndex(dx, dy)]++
        }
        h.riverPaths.forEach { path ->
            for (i in 0 until path.lastIndex) {
                val a = path[i];
                val b = path[i + 1]; counts[1][directionIndex(b % n - a % n, b / n - a / n)]++
            }
            val pts = RiverGeometryResolver.smooth(
                path,
                h,
                tilePixels = 1,
                stepsPerSegment = 8
            ); for (i in 0 until pts.lastIndex) counts[2][directionIndex(
            (pts[i + 1].x - pts[i].x).toDouble(),
            (pts[i + 1].y - pts[i].y).toDouble()
        )]++
        }
        val colors = listOf(java.awt.Color(35, 135, 190), java.awt.Color(70, 165, 85), java.awt.Color(235, 135, 45));
        val maxCount = counts.flatMap { it.toList() }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        for (i in 0..7) {
            val center = 35 + i * 88; for (series in 0..2) {
                val height = (counts[series][i] / maxCount * 280).toInt(); hg.color =
                    colors[series]; hg.fillRect(center + series * 15, 320 - height, 13, height)
            }; hg.color = java.awt.Color.DARK_GRAY; hg.drawString(directions[i], center, 340)
        }
        listOf("D8 cells", "Raw paths", "Smoothed").forEachIndexed { idx, label ->
            hg.color = colors[idx]; hg.fillRect(
            30 + idx * 120,
            370,
            12,
            12
        ); hg.color = java.awt.Color.DARK_GRAY; hg.drawString(label, 48 + idx * 120, 381)
        }
        hg.dispose(); ImageIO.write(hist, "png", File(dir, "river-direction-histogram.png"))
        val pairedFields = pairedDiagnosticFields(paired)
        val rawRouteSinuosity = pairedFields.getValue("raw_route_sinuosity").toDoubleOrNull()
        val smoothRouteSinuosity = pairedFields.getValue("smoothed_route_sinuosity").toDoubleOrNull()
        renderMetricChart(
            File(dir, "river-sinuosity-comparison.png"),
            "Paired whole-route sinuosity (ratio; mean across routes)",
            listOf("RAW D8" to rawRouteSinuosity, "Smoothed" to smoothRouteSinuosity)
        )
        val windowHeader = "schema_version,seed,river_id,mode,window_length_m,path_length_m,straight_distance_m,sinuosity,mean_directed_slope_m_per_m,total_elevation_variation_m_per_m,mean_accumulated_runoff_m3_per_year".split(',')
        val parsedWindows = windowRows.map { windowHeader.zip(parseCsv(it)).toMap() }
        val windowValues = listOf(5_000, 10_000, 20_000).flatMap { window ->
            listOf("RAW_D8_GEOMETRY", "CURRENT_SMOOTHED_GEOMETRY").map { mode ->
                val selected = parsedWindows.filter { it["mode"] == mode && it["window_length_m"]?.toDoubleOrNull() == window.toDouble() }
                    .mapNotNull { it["sinuosity"]?.toDoubleOrNull()?.takeIf(Double::isFinite) }
                "${window / 1000} km ${if (mode == "RAW_D8_GEOMETRY") "RAW" else "smooth"}" to selected.takeIf { it.isNotEmpty() }?.average()
            }
        }
        renderMetricChart(File(dir, "river-sinuosity-windows.png"), "Descriptive window sinuosity (unitless; mean of complete windows)", windowValues)
        renderMetricChart(File(dir, "river-self-intersections.png"), "Self-intersections (total strict crossings across routes; count)",
            listOf("RAW D8" to pairedFields.getValue("raw_self_intersections").toDoubleOrNull(), "Smoothed" to pairedFields.getValue("smoothed_self_intersections").toDoubleOrNull()))
    }

    private fun renderMetricChart(file: File, title: String, values: List<Pair<String, Double?>>) {
        val image = BufferedImage(760, 390, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.color = java.awt.Color.WHITE; g.fillRect(0, 0, image.width, image.height)
        g.color = java.awt.Color.DARK_GRAY; g.drawString(title, 20, 24)
        val maxValue = values.mapNotNull { it.second }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        values.forEachIndexed { index, (label, value) ->
            val x = 35 + index * (700 / max(1, values.size))
            val height = ((value ?: 0.0) / maxValue * 280).toInt()
            g.color = if (index % 2 == 0) java.awt.Color(30, 130, 190) else java.awt.Color(235, 135, 45)
            g.fillRect(x, 330 - height, 34, height)
            g.color = java.awt.Color.DARK_GRAY; g.drawString(label, x, 352)
            g.drawString(value?.let { String.format(Locale.ROOT, "%.3f", it) } ?: "n/a", x, 315 - height)
        }
        g.dispose(); file.parentFile?.mkdirs(); ImageIO.write(image, "png", file)
    }

    internal fun requireReportSchema(manifest: String) {
        val schema = Regex("\\\"resultSchemaVersion\\\":(\\d+)").find(manifest)?.groupValues?.get(1)?.toInt()
            ?: error("resultSchemaVersion missing in manifest")
        require(schema == RESULT_SCHEMA) { "Cannot interpret result schema $schema with report schema $RESULT_SCHEMA" }
    }

    internal fun pairedDiagnosticFields(csvLine: String): Map<String, String> {
        val header = PAIRED_HEADER.split(',')
        val cells = parseCsv(csvLine)
        require(cells.size == header.size) { "Paired CSV schema mismatch: expected ${header.size} fields, found ${cells.size}" }
        return header.zip(cells).toMap()
    }
}
