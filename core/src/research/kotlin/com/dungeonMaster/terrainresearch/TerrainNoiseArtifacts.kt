package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** Writes every noise-experiment CSV/JSON artifact with the original headers and row order. */
internal object TerrainNoiseArtifacts {
    fun writeConfigurationTable(
        out: File,
        options: TerrainNoiseOptions,
        coefficients: Map<TerrainNoiseConfig, Float>,
        canonical: String,
        hash: String
    ) {
        NoiseIo.write(out, "noise-configurations.csv", "schema_version,variant,config_hash,implementation,version,license,profile,base_frequency,octaves,lacunarity,gain,domain_warp,calibration_coefficient,climate_mode\n" + options.variants.joinToString("\n") { v ->
            val valueFamily = v in setOf(TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.VALUE_FBM5)
            val productionProfile = v in setOf(TerrainNoiseConfig.VALUE_PRODUCTION, TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE, TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED)
            val profile = when { productionProfile -> "production"; v == TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED -> "fbm5+ridged"; else -> "fbm5" }
            val octaves = if (productionProfile) 2 else 5
            "$NOISE_SCHEMA,$v,${NoiseIo.sha("$canonical|variant=$v")},${if (valueFamily) "ValueNoise" else "SquidGrid.OpenSimplex2"},${if (valueFamily) "project" else "4.0.11"},${if (valueFamily) "project" else "Apache-2.0"},$profile,2.4,$octaves,2,0.5,0.15,${NoiseIo.fmt(coefficients[v]?.toDouble() ?: 1.0)},${options.mode}"
        })
    }

    fun writeSpectral(out: File, rows: List<NoiseRow>) {
        val spectrumKeys = (rows.firstOrNull()?.multiLagAutocorrelation?.keys ?: emptySet()).sorted()
        NoiseIo.write(out, "noise-spectral-metrics.csv", "schema_version,seed,variant,${spectrumKeys.joinToString(",")}\n" + rows.joinToString("\n") { r ->
            "$NOISE_SCHEMA,${r.seed},${r.variant},${spectrumKeys.joinToString(",") { NoiseIo.fmt(r.multiLagAutocorrelation[it] ?: Double.NaN) }}"
        })
    }

    fun writePaired(out: File, rows: List<NoiseRow>) {
        val header = "schema_version,seed,variant,height_mean_land,height_sd_land,mean_slope,flat_land_fraction,land_fraction,depression_cells,potential_basins,lakes,river_cells,river_paths,land_conservation_error_m3_per_year,noise_ms,hydrology_ms,biome_ms,total_ms"
        NoiseIo.write(out, "noise-comparison-paired.csv", header + "\n" + rows.joinToString("\n") {
            "$NOISE_SCHEMA,${it.seed},${it.variant},${NoiseIo.fmt(it.heightMean)},${NoiseIo.fmt(it.heightSd)},${NoiseIo.fmt(it.slopeMean)},${NoiseIo.fmt(it.flatLandFraction)},${NoiseIo.fmt(it.landFraction)},${it.depressions},${it.basins},${it.lakes},${it.riverCells},${it.riverPaths},${NoiseIo.fmt(it.landError)},${NoiseIo.fmt(it.noiseMs)},${NoiseIo.fmt(it.hydrologyMs)},${NoiseIo.fmt(it.biomeMs)},${NoiseIo.fmt(it.totalMs)}"
        })
    }

    fun writePerformance(out: File, rows: List<NoiseRow>, stageKeys: List<String>) {
        NoiseIo.write(out, "noise-performance.csv", "schema_version,variant,seed,warmups,repeats,noise_median_ms,hydrology_median_ms,biome_median_ms,total_median_ms,${stageKeys.joinToString(",") { "${it}_median_ms" }},process_heap_mb\n" + rows.joinToString("\n") { r ->
            "$NOISE_SCHEMA,${r.variant},${r.seed},1,5,${NoiseIo.fmt(r.noiseMs)},${NoiseIo.fmt(r.hydrologyMs)},${NoiseIo.fmt(r.biomeMs)},${NoiseIo.fmt(r.totalMs)},${stageKeys.joinToString(",") { NoiseIo.fmt(r.stageTimesMs[it] ?: Double.NaN) }},${NoiseIo.fmt(r.processHeapMb)}"
        })
    }

    fun writeEvidenceTables(out: File, run: NoiseRun) {
        val a = run.artifacts
        NoiseIo.write(out, "noise-hydrology-failures.csv", "schema_version,seed,variant,error\n" + run.failures.joinToString("\n"))
        NoiseIo.write(out, "depression-metrics.csv", "schema_version,seed,variant,depression_id,cell_count,area_m2\n" + a.depressionRows.joinToString("\n"))
        NoiseIo.write(out, "basin-metrics.csv", "schema_version,seed,variant,basin_id,depression_cells,depression_area_m2,catchment_area_m2,spill_elevation_m,potential_volume_m3\n" + a.basinRows.joinToString("\n"))
        NoiseIo.write(out, "lake-metrics.csv", "schema_version,seed,variant,lake_id,basin_id,area_cells,area_m2,volume_m3,max_depth_m,surface_elevation_m,inflow_m3_per_year,evaporation_loss_m3_per_year,infiltration_loss_m3_per_year,overflow_m3_per_year,endorheic,equilibrium_residual_m3_per_year,conservation_error_m3_per_year\n" + a.lakeRows.joinToString("\n"))
        NoiseIo.write(out, "river-network-metrics.csv", "schema_version,seed,variant,unique_edge_count,unique_length_m\n" + a.riverNetworkRows.joinToString("\n"))
        NoiseIo.write(out, "hydrology-validation.csv", "schema_version,seed,variant,downstream_cycles,negative_lake_volumes,nonfinite_lake_conservation,max_abs_lake_conservation_error_m3_per_year,max_abs_lake_equilibrium_residual_m3_per_year,max_abs_cascade_conservation_error_m3_per_year,land_conservation_error_m3_per_year\n" + a.validationRows.joinToString("\n"))
    }

    fun writeSeeds(out: File, seeds: List<Long>) {
        NoiseIo.write(out, "seeds.csv", "schema_version,seed\n" + seeds.joinToString("\n") { "$NOISE_SCHEMA,$it" })
    }

    fun writeSummary(out: File, summary: String) {
        NoiseIo.write(out, "noise-comparison-summary.csv", summary)
    }

    fun writeInteractions(out: File, interactionLines: List<String>) {
        NoiseIo.write(out, "factor-interactions.csv", interactionLines.joinToString("\n"))
    }

    fun writeManifest(
        options: TerrainNoiseOptions,
        coefficients: Map<TerrainNoiseConfig, Float>,
        canonical: String,
        hash: String,
        run: NoiseRun,
        stageKeys: List<String>
    ) {
        val out = options.out
        val calibrationCoefficientsJson = coefficients.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { "${NoiseIo.json(it.key.name)}:${it.value}" }
        NoiseIo.write(out, "manifest.json", """{"schemaVersion":1,"resultSchemaVersion":1,"experimentId":${NoiseIo.json(options.id)},"pilot":${options.pilot},"configHash":"$hash","generatorConfigCanonical":${NoiseIo.json(canonical)},"evaluationSeedCount":${options.seeds.size},"calibrationSeedCount":${options.calibrationSeeds.size},"completedRows":${run.rows.size},"failedRows":${run.failures.size},"implementation":{"implementationHash":"${implementationHash()}","javaVersion":${NoiseIo.json(System.getProperty("java.version"))},"kotlinVersion":${NoiseIo.json(KotlinVersion.CURRENT.toString())},"jvm":${NoiseIo.json(System.getProperty("java.vm.name"))},"noiseLibrary":"SquidGrid 4.0.11 OpenSimplex2"},"noiseImplementationVersions":{"ValueNoise":"project implementation","OpenSimplex2":"SquidGrid 4.0.11"},"seedFiles":{"calibration":"calibration-seeds.csv","evaluation":"evaluation-seeds.csv"},"calibrationCoefficients":$calibrationCoefficientsJson,"worldGeneration":{"resolution":$NOISE_SIZE,"cellSizeMeters":$NOISE_CELL,"worldWidthMeters":${NOISE_SIZE * NOISE_CELL},"worldHeightMeters":${NOISE_SIZE * NOISE_CELL},"elevationRangeMeters":3500},"variants":${options.variants.joinToString(prefix="[\"",postfix="\"]",separator="\",\"")},"climateMode":"${options.mode}","performance":{"pipeline":"NoiseFields+HydrologyResolver+BiomeResolver","warmups":1,"measuredRepeats":5,"timingStages":["noise","hydrology","biomes","total"${stageKeys.joinToString(separator=""){",${NoiseIo.json(it)}"}}]},"bootstrap":{"iterations":2000,"seed":24301},"baselineV6":{"resultSchemaVersion":5,"configHash":"c1d2f2f66e84b062d039d1ec76258ac01c789fc682bcceaf4bd9713a69519c85","comparisonFile":"noise-baseline-compatibility.csv"}}""")
    }

    private fun implementationHash(): String {
        val sourceFiles = listOf(File("src/main/kotlin"), File("src/main/java")).filter { it.exists() }
            .flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }.toList() }
            .sortedBy { it.path }
        return NoiseIo.sha(sourceFiles.joinToString("\n") { it.path.replace(File.separatorChar, '/') + "\u0000" + it.readText() })
    }

    fun canonicalConfig(options: TerrainNoiseOptions, coefficients: Map<TerrainNoiseConfig, Float>): String =
        "schema=$NOISE_SCHEMA|size=$NOISE_SIZE|cell=$NOISE_CELL|elevationRange=3500|variants=${options.variants.joinToString(",")}|climate=${options.mode}|evaluationSeeds=${options.seeds.joinToString(",")}|calibrationSeeds=${options.calibrationSeeds.joinToString(",")}|coefficients=${coefficients.toSortedMap(compareBy { it.name })}|opensimplex=SquidGrid-4.0.11-OpenSimplex2-fbm5-base2.4-lacunarity2-gain0.5|ridged-frequency=7.2-strength=0.16|warp=production-0.15|hydrology=D8-production-default|performancePipeline=NoiseFields+HydrologyResolver+BiomeResolver|performanceWarmups=1|performanceRepeats=5"
}
