package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

/** Paired CPU terrain noise benchmark. Kept separate from game entry points and baseline-v6 output. */
object TerrainNoiseResearch {
    @JvmStatic fun main(args: Array<String>) {
        val options = TerrainNoiseOptionParser.parse(args)
        val calibration = TerrainNoiseCalibration.calibrate(options)
        TerrainNoiseCalibration.writeCalibrationFiles(options.out, options, calibration)
        val run = TerrainNoiseMeasurement.run(options, calibration.coefficients)
        val stageKeys = run.rows.firstOrNull()?.stageTimesMs?.keys?.sorted() ?: emptyList()
        val canonical = TerrainNoiseArtifacts.canonicalConfig(options, calibration.coefficients)
        val hash = NoiseIo.sha(canonical)
        writeTables(options, calibration, run, stageKeys, canonical, hash)
        val baselineCompatibility = TerrainNoiseReport.writeBaselineCompatibility(options.out, run.rows)
        val summary = TerrainNoiseStatistics.pairedSummary(run.rows, options.seeds)
        TerrainNoiseArtifacts.writeSummary(options.out, summary)
        TerrainNoiseArtifacts.writeInteractions(options.out, TerrainNoiseStatistics.interactions(run.rows, options.seeds))
        TerrainNoiseArtifacts.writeManifest(options, calibration.coefficients, canonical, hash, run, stageKeys)
        if (options.png) TerrainNoiseDiagnostics.writeSamples(options.out, run.rows, options.seeds, options.variants, options.mode, calibration.coefficients)
        val performanceReport = TerrainNoiseReport.performanceReport(run.rows, options.variants, stageKeys)
        TerrainNoiseReport.writeReports(options.out, run, options, hash, summary, performanceReport, baselineCompatibility)
        println("Wrote ${options.out}: ${run.rows.size} rows, ${run.failures.size} failures, configHash=$hash")
    }

    private fun writeTables(
        options: TerrainNoiseOptions,
        calibration: NoiseCalibration,
        run: NoiseRun,
        stageKeys: List<String>,
        canonical: String,
        hash: String
    ) {
        TerrainNoiseArtifacts.writeConfigurationTable(options.out, options, calibration.coefficients, canonical, hash)
        TerrainNoiseArtifacts.writeSpectral(options.out, run.rows)
        TerrainNoiseArtifacts.writePaired(options.out, run.rows)
        TerrainNoiseArtifacts.writePerformance(options.out, run.rows, stageKeys)
        TerrainNoiseArtifacts.writeEvidenceTables(options.out, run)
        TerrainNoiseArtifacts.writeSeeds(options.out, options.seeds)
    }
}
