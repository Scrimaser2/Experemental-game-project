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
import java.security.MessageDigest
import java.util.Locale
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.*

/** Paired CPU terrain noise benchmark. Kept separate from game entry points and baseline-v6 output. */
object TerrainNoiseResearch {
    private const val SIZE = 175
    private const val CELL = 2000.0
    private const val SCHEMA = 1
    private data class Row(val seed: Long, val variant: TerrainNoiseConfig, val heightMean: Double, val heightSd: Double,
        val slopeMean: Double, val flatLandFraction: Double, val landFraction: Double, val depressions: Int,
        val basins: Int, val lakes: Int, val riverCells: Int, val riverPaths: Int, val landError: Double,
        val noiseMs: Double, val hydrologyMs: Double, val biomeMs: Double, val totalMs: Double, val acX: Double, val acY: Double, val acD: Double,
        val stageTimesMs: Map<String, Double>, val processHeapMb: Double, val multiLagAutocorrelation: Map<String, Double>,
        val lakeAreaM2: Double, val lakeVolumeM3: Double, val uniqueRiverLengthM: Double,
        val maxLakeConservationError: Double, val maxLakeEquilibriumResidual: Double, val maxCascadeError: Double, val downstreamCycles: Int)

    @JvmStatic fun main(args: Array<String>) {
        val o = args.mapNotNull { it.removePrefix("--").takeIf { a -> '=' in a } }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val id = o["id"] ?: "noise-benchmark-v1"
        val count = o["count"]?.toInt() ?: 200
        val pilot = o["pilot"]?.toBooleanStrictOrNull() ?: false
        val seeds = o["seeds"]?.split(',')?.map(String::toLong) ?: (0 until count).map { it * 7919L + 17L }.let { if (24301L in it) it else it.dropLast(1) + 24301L }
        require(seeds.isNotEmpty() && seeds.distinct().size == seeds.size)
        val variants = o["variants"]?.split(',')?.map { TerrainNoiseConfig.valueOf(it.uppercase().replace('-', '_')) }
            ?: listOf(TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE, TerrainNoiseConfig.VALUE_FBM5, TerrainNoiseConfig.SIMPLEX_FBM5, TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED, TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED)
        require(variants.distinct().size == variants.size) { "Variant list must not contain duplicates" }
        if (TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED in variants) {
            val coreMatrix = TerrainNoiseConfig.entries.filter { it != TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED }
            if (variants.size == 1) {
                val afManifestFile = File(o["after-af-manifest"] ?: error("G-only runs require --after-af-manifest from a successful full A-F evaluation")).canonicalFile
                require(afManifestFile.isFile) { "A-F prerequisite manifest does not exist: $afManifestFile" }
                val afManifest = afManifestFile.readText()
                require(Regex("\\\"pilot\\\"\\s*:\\s*false").containsMatchIn(afManifest) && Regex("\\\"completedRows\\\"\\s*:\\s*1200").containsMatchIn(afManifest) && Regex("\\\"failedRows\\\"\\s*:\\s*0").containsMatchIn(afManifest)) { "G requires a successful full 1200-row A-F evaluation" }
                val afSeeds = File(afManifestFile.parentFile, "evaluation-seeds.csv").readLines().drop(1).filter { it.isNotBlank() }.map { it.substringAfter(',').toLong() }
                require(afSeeds == seeds) { "G evaluation seeds must exactly match the completed A-F experiment" }
            } else require(variants.containsAll(coreMatrix)) { "G may only run with the complete A-F matrix or after a successful A-F manifest" }
        }
        val mode = TerrainClimateMode.valueOf((o["climate-mode"] ?: "controlled").uppercase())
        val png = o["png"]?.toBooleanStrictOrNull() ?: true
        val out = File(o["out"] ?: "research/build/artifacts/$id").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty directory $out" }; out.mkdirs()
        val calibrationSeeds = o["calibration-seeds"]?.split(',')?.map(String::toLong) ?: (0 until 24).map { 900_001L + it * 104_729L }
        require(calibrationSeeds.isNotEmpty() && calibrationSeeds.distinct().size == calibrationSeeds.size && calibrationSeeds.none { it in seeds }) { "Calibration and evaluation seeds must be distinct" }
        val calibratable = variants.filter { it in setOf(TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED, TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED, TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED) }
        val calibrationRows = mutableListOf<String>()
        val referenceSamples = calibrationSeeds.map { seed -> contributionSamples(NoiseFields.generate(SIZE, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, mode, captureNoiseContribution = true)) }
        val targetRms = rms(referenceSamples.flatMap { it.asIterable() })
        val coefficients = calibratable.associateWith { config ->
            val source = calibrationSeeds.map { seed -> contributionSamples(NoiseFields.generate(SIZE, WorldSeed(seed), when(config) {
                TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED -> TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE
                TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED -> TerrainNoiseConfig.SIMPLEX_FBM5
                TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED -> TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED
                else -> config
            }, mode, captureNoiseContribution = true)) }.flatMap { it.asIterable() }
            val coefficient = NoiseCalibrator.coefficient(listOf(source.toFloatArray()), targetRms)
            val appliedCoefficient = coefficient.toFloat()
            calibrationRows += "$SCHEMA,$config,${calibrationSeeds.size},${fmt(targetRms)},${fmt(rms(source))},${fmt(appliedCoefficient.toDouble())}"
            appliedCoefficient
        }
        write(out, "calibration-seeds.csv", "schema_version,seed\n" + calibrationSeeds.joinToString("\n") { "$SCHEMA,$it" })
        write(out, "evaluation-seeds.csv", "schema_version,seed\n" + seeds.joinToString("\n") { "$SCHEMA,$it" })
        write(out, "calibration-coefficients.csv", "schema_version,variant,calibration_seed_count,target_rms,source_rms,coefficient\n" + calibrationRows.joinToString("\n"))
        val rows = mutableListOf<Row>(); val failures = mutableListOf<String>()
        val depressionRows = mutableListOf<String>(); val basinRows = mutableListOf<String>(); val lakeRows = mutableListOf<String>()
        val riverNetworkRows = mutableListOf<String>(); val validationRows = mutableListOf<String>()
        for (seed in seeds) for (variant in variants) try {
            val coefficient = coefficients[variant]?.toDouble() ?: 1.0
            val fields = NoiseFields.generate(SIZE, WorldSeed(seed), variant, mode, coefficient.toFloat())
            val h = HydrologyResolver.resolve(fields)
            h.depressionIds.filter { it >= 0 }.toSet().sorted().forEach { id ->
                val cells = h.depressionIds.count { it == id }
                depressionRows += "$SCHEMA,$seed,$variant,$id,$cells,${cells * CELL * CELL}"
            }
            h.basins.forEach { basin -> basinRows += "$SCHEMA,$seed,$variant,${basin.id},${basin.cells.size},${basin.cells.size * CELL * CELL},${fmt(basin.catchmentAreaCells * CELL * CELL)},${fmt(basin.spillElevationMeters.toDouble())},${fmt(basin.maximumVolumeM3)}" }
            h.lakes.forEach { lake ->
                val maxDepth = lake.cells.maxOfOrNull { (lake.surfaceElevationMeters - fields.height[it / SIZE][it % SIZE] * 3500f).coerceAtLeast(0f) } ?: 0f
                lakeRows += "$SCHEMA,$seed,$variant,${lake.id},${lake.basinId},${lake.areaCells},${fmt(lake.areaCells * CELL * CELL)},${fmt(lake.volumeM3)},${fmt(maxDepth.toDouble())},${fmt(lake.surfaceElevationMeters.toDouble())},${fmt(lake.totalInflowM3PerYear)},${fmt(lake.evaporationLossM3PerYear)},${fmt(lake.infiltrationLossM3PerYear)},${fmt(lake.overflowM3PerYear)},${lake.endorheic},${fmt(lake.equilibriumResidualM3PerYear)},${fmt(lake.conservationErrorM3PerYear)}"
            }
            val uniqueEdges = mutableSetOf<Long>()
            h.riverPaths.forEach { path -> for (i in 0 until path.lastIndex) { val a = path[i]; val b = path[i + 1]; val lo = minOf(a, b); val hi = maxOf(a, b); uniqueEdges += (lo.toLong() shl 32) or (hi.toLong() and 0xffffffffL) } }
            val uniqueLength = uniqueEdges.sumOf { edge -> val a = (edge ushr 32).toInt(); val b = edge.toInt(); hypot(((a % SIZE) - (b % SIZE)).toDouble() * CELL, ((a / SIZE) - (b / SIZE)).toDouble() * CELL) }
            riverNetworkRows += "$SCHEMA,$seed,$variant,${uniqueEdges.size},${fmt(uniqueLength)}"
            val cycleCount = downstreamCycleCount(h.downstream)
            validationRows += "$SCHEMA,$seed,$variant,$cycleCount,${h.lakes.count { it.volumeM3 < 0.0 }},${h.lakes.count { !it.conservationErrorM3PerYear.isFinite() }},${fmt(h.lakes.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0)},${fmt(h.lakes.maxOfOrNull { abs(it.equilibriumResidualM3PerYear) } ?: 0.0)},${fmt(h.cascadeTransfers.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0)},${fmt(h.landConservationErrorM3PerYear)}"
            val landHeights = buildList { for (y in 0 until SIZE) for (x in 0 until SIZE) if (fields.landMask[y][x]) add(fields.height[y][x].toDouble()) }
            val mean = landHeights.average(); val sd = sqrt(landHeights.sumOf { (it - mean).pow(2) } / landHeights.size)
            var slopeSum = 0.0; var slopeN = 0; var flat = 0
            for (y in 0 until SIZE - 1) for (x in 0 until SIZE - 1) if (fields.landMask[y][x]) {
                val dx = (fields.height[y][x + 1] - fields.height[y][x]) * 3500.0 / CELL
                val dy = (fields.height[y + 1][x] - fields.height[y][x]) * 3500.0 / CELL
                val s = hypot(dx, dy); slopeSum += s; slopeN++; if (s < 0.02) flat++
            }
            // Separate warmed, repeated measurements from the diagnostic generation above.
            run { val warmFields=NoiseFields.generate(SIZE,WorldSeed(seed),variant,mode,coefficient.toFloat()); val warmHydrology=HydrologyResolver.resolve(warmFields); BiomeResolver.resolve(warmFields,warmHydrology) }
            val noiseSamples=mutableListOf<Long>();val hydrologySamples=mutableListOf<Long>();val biomeSamples=mutableListOf<Long>();val pipelineSamples=mutableListOf<Long>();val stageSamples=linkedMapOf<String,MutableList<Long>>()
            repeat(5) {
                val pipelineStart=System.nanoTime()
                val ns=System.nanoTime();val measuredFields=NoiseFields.generate(SIZE,WorldSeed(seed),variant,mode,coefficient.toFloat());noiseSamples+=System.nanoTime()-ns
                val stage=linkedMapOf<String,Long>();val hs=System.nanoTime();val measuredHydrology=HydrologyResolver.resolve(measuredFields,timingsNanos=stage);hydrologySamples+=System.nanoTime()-hs
                val bs=System.nanoTime();BiomeResolver.resolve(measuredFields,measuredHydrology);biomeSamples+=System.nanoTime()-bs
                pipelineSamples+=System.nanoTime()-pipelineStart
                stage.forEach{(key,value)->stageSamples.getOrPut(key){mutableListOf()}+=value}
            }
            val stageTimes=stageSamples.mapValues{(_,values)->median(values.map{it/1e6})}
            val hydrologyMedian=median(hydrologySamples.map{it/1e6})
            val noiseMedian=median(noiseSamples.map{it/1e6})
            val biomeMedian=median(biomeSamples.map{it/1e6})
            val pipelineMedian=median(pipelineSamples.map{it/1e6})
            val heapMb=(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1048576.0
            val n = SIZE * SIZE
            rows += Row(seed, variant, mean, sd, slopeSum / slopeN, flat.toDouble() / slopeN,
                landHeights.size.toDouble() / n, h.depressionIds.count { it >= 0 }, h.basins.size, h.lakes.size,
                h.riverMask.count { it }, h.riverPaths.size, h.landConservationErrorM3PerYear,
                noiseMedian, hydrologyMedian, biomeMedian, pipelineMedian,
                autocorr(fields.height, fields.landMask, 1, 0), autocorr(fields.height, fields.landMask, 0, 1), autocorr(fields.height, fields.landMask, 1, 1),stageTimes,heapMb,
                listOf(1, 2, 4, 8).flatMap { lag -> listOf("x" to Pair(lag, 0), "y" to Pair(0, lag), "diagonal" to Pair(lag, lag)).map { (axis, delta) -> "${axis}_$lag" to autocorr(fields.height, fields.landMask, delta.first, delta.second) } }.toMap(),
                h.lakes.sumOf { it.areaCells * CELL * CELL }, h.lakes.sumOf { it.volumeM3 }, uniqueLength,
                h.lakes.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0,
                h.lakes.maxOfOrNull { abs(it.equilibriumResidualM3PerYear) } ?: 0.0,
                h.cascadeTransfers.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0, cycleCount)
        } catch (e: Throwable) { failures += "$SCHEMA,$seed,$variant,${csv(e.javaClass.simpleName + ": " + e.message)}" }
        val canonical = "schema=$SCHEMA|size=$SIZE|cell=$CELL|elevationRange=3500|variants=${variants.joinToString(",")}|climate=$mode|evaluationSeeds=${seeds.joinToString(",")}|calibrationSeeds=${calibrationSeeds.joinToString(",")}|coefficients=${coefficients.toSortedMap(compareBy { it.name })}|opensimplex=SquidGrid-4.0.11-OpenSimplex2-fbm5-base2.4-lacunarity2-gain0.5|ridged-frequency=7.2-strength=0.16|warp=production-0.15|hydrology=D8-production-default|performancePipeline=NoiseFields+HydrologyResolver+BiomeResolver|performanceWarmups=1|performanceRepeats=5"
        val hash = sha(canonical)
        write(out, "noise-configurations.csv", "schema_version,variant,config_hash,implementation,version,license,profile,base_frequency,octaves,lacunarity,gain,domain_warp,calibration_coefficient,climate_mode\n" + variants.joinToString("\n") { v ->
            val valueFamily = v in setOf(TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.VALUE_FBM5)
            val productionProfile = v in setOf(TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE, TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED)
            val profile = when { productionProfile -> "production"; v == TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED -> "fbm5+ridged"; else -> "fbm5" }
            val octaves = if (productionProfile) 2 else 5
            "$SCHEMA,$v,${sha("$canonical|variant=$v")},${if (valueFamily) "ValueNoise" else "SquidGrid.OpenSimplex2"},${if (valueFamily) "project" else "4.0.11"},${if (valueFamily) "project" else "Apache-2.0"},$profile,2.4,$octaves,2,0.5,0.15,${fmt(coefficients[v]?.toDouble() ?: 1.0)},$mode"
        })
        val spectrumKeys = (rows.firstOrNull()?.multiLagAutocorrelation?.keys ?: emptySet()).sorted()
        write(out, "noise-spectral-metrics.csv", "schema_version,seed,variant,${spectrumKeys.joinToString(",")}\n" + rows.joinToString("\n") { r -> "$SCHEMA,${r.seed},${r.variant},${spectrumKeys.joinToString(",") { fmt(r.multiLagAutocorrelation[it] ?: Double.NaN) }}" })
        val header = "schema_version,seed,variant,height_mean_land,height_sd_land,mean_slope,flat_land_fraction,land_fraction,depression_cells,potential_basins,lakes,river_cells,river_paths,land_conservation_error_m3_per_year,noise_ms,hydrology_ms,biome_ms,total_ms"
        write(out, "noise-comparison-paired.csv", header + "\n" + rows.joinToString("\n") { "$SCHEMA,${it.seed},${it.variant},${fmt(it.heightMean)},${fmt(it.heightSd)},${fmt(it.slopeMean)},${fmt(it.flatLandFraction)},${fmt(it.landFraction)},${it.depressions},${it.basins},${it.lakes},${it.riverCells},${it.riverPaths},${fmt(it.landError)},${fmt(it.noiseMs)},${fmt(it.hydrologyMs)},${fmt(it.biomeMs)},${fmt(it.totalMs)}" })
        val stageKeys=rows.firstOrNull()?.stageTimesMs?.keys?.sorted()?:emptyList()
        write(out, "noise-performance.csv", "schema_version,variant,seed,warmups,repeats,noise_median_ms,hydrology_median_ms,biome_median_ms,total_median_ms,${stageKeys.joinToString(",") { "${it}_median_ms" }},process_heap_mb\n" + rows.joinToString("\n") { r -> "$SCHEMA,${r.variant},${r.seed},1,5,${fmt(r.noiseMs)},${fmt(r.hydrologyMs)},${fmt(r.biomeMs)},${fmt(r.totalMs)},${stageKeys.joinToString(","){fmt(r.stageTimesMs[it]?:Double.NaN)}},${fmt(r.processHeapMb)}" })
        write(out, "noise-hydrology-failures.csv", "schema_version,seed,variant,error\n" + failures.joinToString("\n"))
        write(out, "depression-metrics.csv", "schema_version,seed,variant,depression_id,cell_count,area_m2\n" + depressionRows.joinToString("\n"))
        write(out, "basin-metrics.csv", "schema_version,seed,variant,basin_id,depression_cells,depression_area_m2,catchment_area_m2,spill_elevation_m,potential_volume_m3\n" + basinRows.joinToString("\n"))
        write(out, "lake-metrics.csv", "schema_version,seed,variant,lake_id,basin_id,area_cells,area_m2,volume_m3,max_depth_m,surface_elevation_m,inflow_m3_per_year,evaporation_loss_m3_per_year,infiltration_loss_m3_per_year,overflow_m3_per_year,endorheic,equilibrium_residual_m3_per_year,conservation_error_m3_per_year\n" + lakeRows.joinToString("\n"))
        write(out, "river-network-metrics.csv", "schema_version,seed,variant,unique_edge_count,unique_length_m\n" + riverNetworkRows.joinToString("\n"))
        write(out, "hydrology-validation.csv", "schema_version,seed,variant,downstream_cycles,negative_lake_volumes,nonfinite_lake_conservation,max_abs_lake_conservation_error_m3_per_year,max_abs_lake_equilibrium_residual_m3_per_year,max_abs_cascade_conservation_error_m3_per_year,land_conservation_error_m3_per_year\n" + validationRows.joinToString("\n"))
        write(out, "seeds.csv", "schema_version,seed\n" + seeds.joinToString("\n") { "$SCHEMA,$it" })
        val baselineCompatibility=writeBaselineCompatibility(out,rows)
        val metrics = listOf("height_mean_land" to { r: Row -> r.heightMean }, "height_sd_land" to { r: Row -> r.heightSd }, "mean_slope" to { r: Row -> r.slopeMean }, "flat_land_fraction" to { r: Row -> r.flatLandFraction }, "depression_cells" to { r: Row -> r.depressions.toDouble() }, "potential_basins" to { r: Row -> r.basins.toDouble() }, "lakes" to { r: Row -> r.lakes.toDouble() }, "lake_area_m2" to { r: Row -> r.lakeAreaM2 }, "lake_volume_m3" to { r: Row -> r.lakeVolumeM3 }, "river_cells" to { r: Row -> r.riverCells.toDouble() }, "river_paths" to { r: Row -> r.riverPaths.toDouble() }, "unique_river_length_m" to { r: Row -> r.uniqueRiverLengthM }, "land_conservation_error_abs_m3_per_year" to { r: Row -> abs(r.landError) }, "lake_conservation_error_abs_m3_per_year" to { r: Row -> r.maxLakeConservationError }, "lake_equilibrium_residual_abs_m3_per_year" to { r: Row -> r.maxLakeEquilibriumResidual }, "cascade_conservation_error_abs_m3_per_year" to { r: Row -> r.maxCascadeError }, "downstream_cycles" to { r: Row -> r.downstreamCycles.toDouble() }, "autocorrelation_x_1" to { r: Row -> r.acX }, "autocorrelation_y_1" to { r: Row -> r.acY }, "autocorrelation_diagonal_1" to { r: Row -> r.acD }, "biome_ms" to { r: Row -> r.biomeMs }, "total_ms" to { r: Row -> r.totalMs })
        val comparisons = listOf(TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE to TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.SIMPLEX_FBM5 to TerrainNoiseConfig.VALUE_FBM5, TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED to TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE, TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED to TerrainNoiseConfig.SIMPLEX_FBM5, TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED to TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED)
        val summary = buildString { append("schema_version,metric,comparison,n_pairs,mean_delta,median_delta,ci95_low,ci95_high,relative_effect,paired_correlation\n"); for ((metric, value) in metrics) for ((a,b) in comparisons) {
            val paired = seeds.mapNotNull { seed -> val x=rows.firstOrNull { it.seed==seed && it.variant==a }; val y=rows.firstOrNull { it.seed==seed && it.variant==b }; if (x==null||y==null) null else value(x) to value(y) }
            val deltas=paired.map{it.first-it.second}
            if (deltas.isNotEmpty()) { val sorted=deltas.sorted(); val boot=Random(24301).let { rng -> DoubleArray(2000) { (0 until deltas.size).map { deltas[rng.nextInt(deltas.size)] }.average() }.sortedArray() }; val base=rows.filter { it.variant==b }.map(value).average(); append("$SCHEMA,$metric,$a-$b,${deltas.size},${fmt(deltas.average())},${fmt(sorted[sorted.size/2])},${fmt(boot[49])},${fmt(boot[1949])},${fmt(if (base==0.0) Double.NaN else deltas.average()/base)},${fmt(correlation(paired.map{it.first},paired.map{it.second}))}\n") }
        } }
        write(out, "noise-comparison-summary.csv", summary)
        val interactionLines = mutableListOf("schema_version,metric,n_pairs,frequency_interaction_mean,ci95_low,ci95_high")
        for ((metric, value) in metrics) {
            val bySeed = seeds.mapNotNull { seed ->
                val a = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }
                val b = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE }
                val c = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.VALUE_FBM5 }
                val d = rows.firstOrNull { it.seed == seed && it.variant == TerrainNoiseConfig.SIMPLEX_FBM5 }
                if (a == null || b == null || c == null || d == null) null else (value(d) - value(c)) - (value(b) - value(a))
            }
            if (bySeed.isNotEmpty()) {
                val boot = Random(24301L).let { rng -> DoubleArray(2000) { DoubleArray(bySeed.size) { bySeed[rng.nextInt(bySeed.size)] }.average() }.sortedArray() }
                interactionLines += "$SCHEMA,$metric,${bySeed.size},${fmt(bySeed.average())},${fmt(boot[49])},${fmt(boot[1949])}"
            }
        }
        write(out, "factor-interactions.csv", interactionLines.joinToString("\n"))
        val sourceFiles = listOf(File("src/main/kotlin"),File("src/main/java")).filter{it.exists()}.flatMap{root->root.walkTopDown().filter { it.isFile && it.extension in setOf("kt","java") }.toList()}.sortedBy{it.path}
        val implementationHash = sha(sourceFiles.joinToString("\n") { it.path.replace(File.separatorChar, '/') + "\u0000" + it.readText() })
        val calibrationCoefficientsJson = coefficients.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { "${json(it.key.name)}:${it.value}" }
        write(out, "manifest.json", """{"schemaVersion":1,"resultSchemaVersion":1,"experimentId":${json(id)},"pilot":$pilot,"configHash":"$hash","generatorConfigCanonical":${json(canonical)},"evaluationSeedCount":${seeds.size},"calibrationSeedCount":${calibrationSeeds.size},"completedRows":${rows.size},"failedRows":${failures.size},"implementation":{"implementationHash":"$implementationHash","javaVersion":${json(System.getProperty("java.version"))},"kotlinVersion":${json(KotlinVersion.CURRENT.toString())},"jvm":${json(System.getProperty("java.vm.name"))},"noiseLibrary":"SquidGrid 4.0.11 OpenSimplex2"},"noiseImplementationVersions":{"ValueNoise":"project implementation","OpenSimplex2":"SquidGrid 4.0.11"},"seedFiles":{"calibration":"calibration-seeds.csv","evaluation":"evaluation-seeds.csv"},"calibrationCoefficients":$calibrationCoefficientsJson,"worldGeneration":{"resolution":$SIZE,"cellSizeMeters":$CELL,"worldWidthMeters":${SIZE * CELL},"worldHeightMeters":${SIZE * CELL},"elevationRangeMeters":3500},"variants":${variants.joinToString(prefix="[\"",postfix="\"]",separator="\",\"")},"climateMode":"$mode","performance":{"pipeline":"NoiseFields+HydrologyResolver+BiomeResolver","warmups":1,"measuredRepeats":5,"timingStages":["noise","hydrology","biomes","total"${stageKeys.joinToString(separator=""){",${json(it)}"}}]},"bootstrap":{"iterations":2000,"seed":24301},"baselineV6":{"resultSchemaVersion":5,"configHash":"c1d2f2f66e84b062d039d1ec76258ac01c789fc682bcceaf4bd9713a69519c85","comparisonFile":"noise-baseline-compatibility.csv"}}""")
        if (png) {
            val baseline = rows.filter { it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }.sortedBy { it.landFraction }
            val samples = (listOfNotNull(24301L.takeIf { it in seeds }) + listOfNotNull(baseline.firstOrNull()?.seed, baseline.getOrNull(baseline.size / 2)?.seed, baseline.lastOrNull()?.seed, rows.filter { it.variant == TerrainNoiseConfig.VALUE_PRODUCTION }.maxByOrNull { it.heightSd }?.seed)).distinct()
            for (sample in samples) writeDiagnostics(out, sample, variants, mode, coefficients)
        }
        val performanceReport=buildString {
            append("| Variant | Stage | Median ms | P95 ms |\n|---|---|---:|---:|\n")
            for(v in variants){val vr=rows.filter{it.variant==v};val series=listOf("noise" to vr.map{it.noiseMs},"hydrology" to vr.map{it.hydrologyMs},"biomes" to vr.map{it.biomeMs},"total" to vr.map{it.totalMs})+stageKeys.map{k->k to vr.mapNotNull{it.stageTimesMs[k]}};for((name,data) in series)if(data.isNotEmpty()){val sorted=data.sorted();append("| $v | $name | ${fmt(median(data))} | ${fmt(sorted[(ceil(sorted.size*0.95).toInt()-1).coerceAtLeast(0)])} |\n")}}
            append("\nProcess heap after the five measured repeats: median ${fmt(median(rows.map{it.processHeapMb}))} MB; P95 ${fmt(rows.map{it.processHeapMb}.sorted()[(ceil(rows.size*0.95).toInt()-1).coerceAtLeast(0)])} MB. Heap is process-wide, sampled and not allocated bytes. P95 is across per-seed medians, not a claim about within-seed latency distribution.\n")
        }
        write(out,"noise-benchmark-report.md",report(rows,failures.size,seeds.size,mode,hash,summary,performanceReport,baselineCompatibility))
        write(out,"noise-phase-2b-report.md",report(rows,failures.size,seeds.size,mode,hash,summary,performanceReport,baselineCompatibility))
        println("Wrote $out: ${rows.size} rows, ${failures.size} failures, configHash=$hash")
    }
    private fun contributionSamples(f: NoiseFields): FloatArray = buildList { for (y in f.noiseContribution.indices) for (x in f.noiseContribution[y].indices) if (f.landMask[y][x]) add(f.noiseContribution[y][x]) }.toFloatArray()
    private fun rms(values: List<Float>): Double { require(values.isNotEmpty()); val mean=values.map(Float::toDouble).average(); return sqrt(values.sumOf { (it-mean).toDouble().pow(2) } / values.size) }
    private fun downstreamCycleCount(downstream: IntArray): Int {
        val state = ByteArray(downstream.size); var cycles = 0
        for (start in downstream.indices) {
            var current = start; val path = mutableListOf<Int>()
            while (current >= 0 && state[current].toInt() == 0) { state[current] = 1; path += current; current = downstream[current] }
            if (current >= 0 && state[current].toInt() == 1) cycles++
            path.forEach { state[it] = 2 }
        }
        return cycles
    }
    private fun autocorr(h:Array<FloatArray>, mask:Array<BooleanArray>, dx:Int,dy:Int):Double { var a=0.0;var b=0.0;var n=0;for(y in 0 until SIZE-dy)for(x in 0 until SIZE-dx)if(mask[y][x]&&mask[y+dy][x+dx]){a+=h[y][x];b+=h[y+dy][x+dx];n++};if(n<2)return Double.NaN;val ma=a/n;val mb=b/n;var cov=0.0;var va=0.0;var vb=0.0;for(y in 0 until SIZE-dy)for(x in 0 until SIZE-dx)if(mask[y][x]&&mask[y+dy][x+dx]){val p=h[y][x]-ma;val q=h[y+dy][x+dx]-mb;cov+=p*q;va+=p*p;vb+=q*q};return cov/sqrt(va*vb) }
    private fun writeDiagnostics(out:File, seed:Long, variants:List<TerrainNoiseConfig>, mode:TerrainClimateMode, coefficients:Map<TerrainNoiseConfig,Float>) {
        val records=variants.map { v -> val f=NoiseFields.generate(SIZE,WorldSeed(seed),v,mode,coefficients[v]?:1f); val h=HydrologyResolver.resolve(f); val s=Array(SIZE){y->FloatArray(SIZE){x->if(x+1<SIZE&&y+1<SIZE)hypot((f.height[y][x+1]-f.height[y][x]).toDouble(),(f.height[y+1][x]-f.height[y][x]).toDouble()).toFloat() else 0f}}; Triple(v,f,Pair(h,s)) }
        for ((v,f,hs) in records) {
            val h=hs.first; val slope=hs.second; val dir=File(out,"diagnostics/seed-$seed/${v.name.lowercase().replace('_','-')}");dir.mkdirs()
            image(f.height,File(dir,"heightmap.png"),0.0,1.0); image(slope,File(dir,"slope-map.png"),0.0,0.15)
            val depression=Array(SIZE){y->FloatArray(SIZE){x->(h.filledHeight[y*SIZE+x]-f.height[y][x]).coerceAtLeast(0f)}}
            val basin=Array(SIZE){y->FloatArray(SIZE){x->h.watershedIds[y*SIZE+x].coerceAtLeast(0).toFloat()}}
            val rivers=Array(SIZE){y->FloatArray(SIZE){x->if(h.riverMask[y*SIZE+x])1f else 0f}}
            val lakes=Array(SIZE){y->FloatArray(SIZE){x->if(h.lakeIds[y*SIZE+x]>=0)1f else 0f}}
            image(depression,File(dir,"depression-map.png"),0.0,0.25);image(basin,File(dir,"basin-map.png"),0.0,(h.watershedIds.maxOrNull()?.coerceAtLeast(1)?:1).toDouble());image(rivers,File(dir,"rivers.png"),0.0,1.0);image(lakes,File(dir,"lakes.png"),0.0,1.0)
        }
        val comp=File(out,"diagnostics/seed-$seed/comparison");comp.mkdirs()
        fun combined(selector:(Triple<TerrainNoiseConfig,NoiseFields,Pair<Hydrology,Array<FloatArray>>>) -> Array<FloatArray>, name:String, lo:Double, hi:Double) { val mats=records.map(selector); val joined=Array(SIZE){y->FloatArray(SIZE*mats.size){i->mats[i/SIZE][y][i%SIZE]}};image(joined,File(comp,name),lo,hi) }
        combined({it.second.height},"heightmaps-side-by-side.png",0.0,1.0);combined({it.third.second},"slopes-side-by-side.png",0.0,0.15)
        combined({r->Array(SIZE){y->FloatArray(SIZE){x->if(r.third.first.riverMask[y*SIZE+x])1f else 0f}}},"rivers-side-by-side.png",0.0,1.0)
        combined({r->Array(SIZE){y->FloatArray(SIZE){x->if(r.third.first.lakeIds[y*SIZE+x]>=0)1f else 0f}}},"lake-distribution.png",0.0,1.0)
        if(records.size>1){val base=records.first().second.height;val diffs=records.drop(1).map{r->Array(SIZE){y->FloatArray(SIZE){x->abs(r.second.height[y][x]-base[y][x])}}};val joined=Array(SIZE){y->FloatArray(SIZE*diffs.size){i->diffs[i/SIZE][y][i%SIZE]}};image(joined,File(comp,"terrain-difference.png"),0.0,0.25)}
    }
    private fun image(a:Array<FloatArray>, f:File,lo:Double,hi:Double){val im=BufferedImage(a[0].size,a.size,BufferedImage.TYPE_INT_RGB);for(y in a.indices)for(x in a[y].indices){val t=((a[y][x]-lo)/(hi-lo)).coerceIn(0.0,1.0);im.setRGB(x,a.size-1-y,Color.getHSBColor((0.68f-(t.toFloat()*0.68f)),0.82f,0.2f+t.toFloat()*0.8f).rgb)};ImageIO.write(im,"png",f)}
    private fun median(values:List<Double>):Double{val s=values.sorted();return if(s.size%2==1)s[s.size/2] else (s[s.size/2-1]+s[s.size/2])/2.0}
    private fun correlation(a:List<Double>,b:List<Double>):Double{if(a.size!=b.size||a.size<2)return Double.NaN;val ma=a.average();val mb=b.average();var cov=0.0;var va=0.0;var vb=0.0;for(i in a.indices){val x=a[i]-ma;val y=b[i]-mb;cov+=x*y;va+=x*x;vb+=y*y};return cov/sqrt(va*vb)}
    private fun writeBaselineCompatibility(out:File,rows:List<Row>):String {
        val baseline=File("build/terrain-research/terrain-baseline-v6-final/terrain-metrics.csv")
        if(!baseline.isFile){write(out,"noise-baseline-compatibility.csv","schema_version,seed,field,baseline_v6,value_delta,status\n");return "Baseline v6 CSV was unavailable at runtime; compatibility was not verified."}
        val data=baseline.readLines();val header=data.first().split(',');val ix=header.withIndex().associate{it.value to it.index};val old=data.drop(1).filter{it.isNotBlank()}.associate{line->val c=line.split(',');c[ix.getValue("seed")] to c}
        val fields=listOf("land_fraction" to {r:Row->r.landFraction},"basins" to {r:Row->r.basins.toDouble()},"lakes" to {r:Row->r.lakes.toDouble()},"river_paths" to {r:Row->r.riverPaths.toDouble()},"river_cells" to {r:Row->r.riverCells.toDouble()},"land_conservation_error_m3_per_year" to {r:Row->r.landError})
        val lines=mutableListOf("schema_version,seed,field,baseline_v6,value_delta,status");var mismatches=0;var compared=0;val maxDelta=fields.associate{it.first to 0.0}.toMutableMap()
        for(r in rows.filter{it.variant==TerrainNoiseConfig.VALUE_PRODUCTION}){val c=old[r.seed.toString()]?:continue;for((field,value) in fields){val delta=value(r)-c[ix.getValue(field)].toDouble();val tolerance=if(field=="land_fraction")1e-7 else if(field=="land_conservation_error_m3_per_year")1e-6 else 0.0;val pass=abs(delta)<=tolerance;if(!pass)mismatches++;compared++;maxDelta[field]=max(maxDelta.getValue(field),abs(delta));lines+="$SCHEMA,${r.seed},$field,${c[ix.getValue(field)]},${fmt(delta)},${if(pass)"PASS" else "MISMATCH"}"}}
        write(out,"noise-baseline-compatibility.csv",lines.joinToString("\n"));return "Compared $compared baseline-A measurements against result-schema-5 v6 data; mismatches $mismatches. Maximum absolute deltas: ${maxDelta.entries.joinToString { "${it.key}=${fmt(it.value)}" }}. Land fraction tolerance was 1e-7 for representation rounding; conservation tolerance was 1e-6 m³/year."
    }
    private fun write(d:File,n:String,s:String){File(d,n).writeText(s.trimEnd()+"\n")}; private fun fmt(v:Double)=if(v.isFinite())String.format(Locale.US,"%.8f",v) else ""; private fun csv(s:String)="\"${s.replace("\"","\"\"")}\""; private fun sha(s:String)=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString(""){"%02x".format(it)}; private fun json(s:String)="\"${s.replace("\\","\\\\").replace("\"","\\\"")}\""
    private fun report(r:List<Row>,f:Int,n:Int,m:TerrainClimateMode,h:String,summary:String,performance:String,compatibility:String):String {
        val pairedTable=buildString { append("| Metric | Comparison | Pairs | Mean delta | Median delta | 95% paired bootstrap CI | Relative effect | Pair correlation |\n|---|---|---:|---:|---:|---:|---:|---:|\n");for(line in summary.lineSequence().drop(1).filter{it.isNotBlank()}){val c=line.split(',');if(c.size>=10)append("| ${c[1]} | ${c[2]} | ${c[3]} | ${c[4]} | ${c[5]} | [${c[6]}, ${c[7]}] | ${c[8]} | ${c[9]} |\n")} }
        return """# Terrain Noise Benchmark

Schema 1; configHash `$h`; climate mode `$m`; requested evaluation seeds $n; completed rows ${r.size}; failed configurations $f. Calibration seed set and coefficients are recorded separately in `calibration-seeds.csv` and `calibration-coefficients.csv`.

## Method

A is production Value Noise; B is OpenSimplex2 using the same two production frequencies and weights; C and D compare Value Noise and OpenSimplex2 with the Phase 2A five octave fBm profile; E and F apply RMS coefficients fit on the independent calibration seed set. G adds the separate masked ridged field after A–F. The RMS is calculated from the unclamped experimental noise contribution over land and targets A's RMS. Continental generation, land mask, warp amount, climate policy and D8 hydrology are held fixed. Controlled climate uses the same production climate fields across variants.

## Direct measurements

Per-seed measurements and paired bootstrap intervals are in the CSV files. The spectrum export reports one-cell X/Y/diagonal spatial autocorrelation, not a full radial PSD. The PNG diagnostics use common fixed scales and baseline-selected seed samples. The summary reports paired means, medians, 2,000-resample 95% bootstrap intervals, relative effect and paired correlation.

## Paired results

$pairedTable

No practical-effect thresholds were pre-registered for this phase; confidence intervals and relative effects describe measured changes but do not establish practical value.

## Baseline compatibility

$compatibility

## Performance

One warmup and five repeated `NoiseFields`, `HydrologyResolver`, and `BiomeResolver` pipeline measurements were made per variant and seed. Total is the median of direct end-to-end wall-clock samples, not a sum of stage medians. P95 below is the 95th percentile across seed-level medians. Hydrology stages come from the existing resolver's stage timer.

$performance

## Interpretation and limitations

No single quality score is computed. Land mask is held fixed, so coastlines are not compared. Means, slopes, basin counts, lakes, river cells and runtime are proxies, not proof of geographic realism or RPG suitability. Climate is controlled only. Heap is process-wide and sampled rather than allocated bytes. This runner's current schema does not yet export full lake volume/depth and unique river-edge distributions. A failed row is not a zero. No production algorithm is promoted by this report.

## Recommendation

No conclusion is made until the paired results in this run are inspected against predeclared RPG constraints. A–F isolate the requested factors; G is a distinct terrain-model experiment. Production remains on A during research.
"""
    }
}
