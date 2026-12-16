package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** CPU-only Phase 2D multi-resolution D8 benchmark. Production generation defaults are never changed. */
object TerrainResolutionResearch {
    @JvmStatic fun main(args: Array<String>) {
        val options = parseResolutionOptions(args)
        options["report-from"]?.let { path ->
            regenerateReport(path)
            return
        }
        val plan = buildResolutionPlan(options)
        runExperiment(plan)
    }

    private fun regenerateReport(path: String) {
        val reportDir = File(path).canonicalFile
        require(reportDir.isDirectory) { "Experiment directory not found: $reportDir" }
        val rows = loadResolutionResults(reportDir)
        val failures = File(reportDir, "failures.csv").takeIf { it.isFile }?.readLines()?.drop(1)?.filter(String::isNotBlank) ?: emptyList()
        ResolutionReportBuilder(File(reportDir, RESOLUTION_REPORT), rows, failures, File(reportDir, "seeds.csv").readLines().size - 1, rows.size + failures.size).write()
        println("Regenerated report at ${File(reportDir, RESOLUTION_REPORT)}")
    }

    private fun runExperiment(plan: ResolutionExperimentPlan) {
        val hashes = File(plan.out, "manifest.json")
        hashes.writeText(manifestText(plan))
        writeResolutionSeeds(File(plan.out, "seeds.csv"), plan.seeds)
        val rows = ArrayList<ResolutionResult>(plan.expected)
        val failures = mutableListOf<String>()
        for (seed in plan.seeds) for (detail in RESOLUTION_DETAILS) for (size in plan.selected) {
            runOne(plan, seed, size, detail, rows, failures, hashes)
        }
        ResolutionArtifacts.writeAll(plan.out, rows, failures, plan.expected, includeStatistics = true)
        ResolutionReportBuilder(File(plan.out, RESOLUTION_REPORT), rows, failures, plan.seeds.size, plan.expected).write()
        if (plan.pngEnabled) ResolutionDiagnostics.renderComparisonPanels(plan.out)
        println("Phase 2D wrote ${plan.out} (${rows.size}/${plan.expected} completed, ${failures.size} failed)")
    }

    private fun runOne(
        plan: ResolutionExperimentPlan,
        seed: Long,
        size: Int,
        detail: TerrainDetailMode,
        rows: MutableList<ResolutionResult>,
        failures: MutableList<String>,
        hashes: File
    ) {
        val label = "$seed,$size,$detail"
        try {
            val measured = ResolutionMeasurement.measure(seed, size, detail)
            rows += measured
            ResolutionArtifacts.writeAll(plan.out, rows, failures, plan.expected)
            updateManifestCounts(hashes, rows.size, failures.size)
            if (plan.pngEnabled && seed == 24301L) ResolutionDiagnostics.renderDiagnostics(plan.out, measured)
            println("completed $label (${rows.size}/${plan.expected})")
        } catch (t: Throwable) {
            failures += "$label,${resolutionCsv(t.javaClass.simpleName + ": " + (t.message ?: ""))}"
            ResolutionArtifacts.writeAll(plan.out, rows, failures, plan.expected)
            updateManifestCounts(hashes, rows.size, failures.size)
            System.err.println("failed $label: ${t.message}")
            if (t is OutOfMemoryError) throw t
        }
    }

    private fun updateManifestCounts(hashes: File, completed: Int, failed: Int) {
        hashes.writeText(
            hashes.readText()
                .replace(Regex("\\\"completedConfigurations\\\": \\d+"), "\"completedConfigurations\": $completed")
                .replace(Regex("\\\"failedConfigurations\\\": \\d+"), "\"failedConfigurations\": $failed")
        )
    }

    private fun manifestText(plan: ResolutionExperimentPlan): String {
        val selected = plan.selected
        val seeds = plan.seeds
        return """{
  "schemaVersion": 1,
  "experimentId": "phase-2d-resolution-${if (seeds.size == 20) "pilot" else "evaluation"}",
  "experimentConfigHash": "${resolutionSha256("world=$RESOLUTION_WORLD_METERS|range=$RESOLUTION_ELEVATION_RANGE_METERS|sizes=$selected|detail=$RESOLUTION_DETAILS|threshold=18000000|lakeMinAreaR1=3|seeds=$seeds|bootstrap=24301")}",
  "generatorConfigHash": "${resolutionSha256("VALUE_PRODUCTION|domainWarp=.15|D8|HydrologyConfig production defaults except explicit resolution scale")}",
  "implementationHash": "${resolutionSourceHash()}",
  "seedFile": "${plan.seedFile.name}", "seeds": [${seeds.joinToString(",")}],
  "worldWidthMeters": $RESOLUTION_WORLD_METERS, "worldHeightMeters": $RESOLUTION_WORLD_METERS, "elevationRangeMeters": $RESOLUTION_ELEVATION_RANGE_METERS,
  "resolutions": [${selected.joinToString(",")}], "terrainDetailModes": [${RESOLUTION_DETAILS.joinToString { "\"$it\"" }}],
  "noiseImplementation": "production Value Noise + DomainWarping; explicit low-amplitude structured bands in SCALE_AWARE_DETAIL",
  "routing": "production D8", "riverThresholdM3PerYear": 18000000,
  "jvm": "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}", "kotlin": "2.3.21", "maxHeapBytes": ${Runtime.getRuntime().maxMemory()},
  "plannedConfigurations": ${plan.expected}, "completedConfigurations": 0, "failedConfigurations": 0,
  "diagnosticsEnabled": ${plan.pngEnabled}, "coordinateConvention": "legacy normalized endpoints retained for R1 compatibility; physical grid-cell area is extent/gridSize"
}"""
    }
}
