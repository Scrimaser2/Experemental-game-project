package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/**
 * CPU-only reproducible baseline collector. Output schemas are versioned independently of the game.
 *
 * This object is now only a dispatcher: option/provenance handling lives in
 * [TerrainResearchOptions], per-seed collection in [TerrainResearchSeedRun] and
 * [TerrainResearchRiverRows], direction/paired metrics in [TerrainResearchDirections],
 * report/bootstrap rendering in [TerrainResearchReport], benchmark samples in
 * [TerrainResearchBenchmark], and PNG diagnostics in [TerrainResearchDiagnostics].
 * The internal helpers below keep the historical test-facing entry points delegating
 * to their new owners with identical semantics.
 */
object TerrainResearch {

    @JvmStatic
    fun main(args: Array<String>) {
        val options = TerrainResearchOptions.parse(args)
        options["report-from"]?.let {
            val request = TerrainResearchOptions.reportRequest(options)
            request.target.parentFile?.mkdirs()
            request.target.writeText(TerrainResearchReport.report(request.id, request.hash, request.seeds, request.dir))
            println("Wrote report to ${request.target}")
            return
        }
        val plan = TerrainResearchOptions.buildPlan(options)
        TerrainResearchOptions.writeManifest(plan)
        val collectors = TerrainResearchSeedRun.Collectors()
        plan.seeds.forEachIndexed { index, seed ->
            TerrainResearchSeedRun.runSeed(seed, index, plan.seeds.size, collectors)
        }
        if (plan.pngEnabled) renderVisualDiagnostics(plan.out, collectors)
        TerrainResearchSeedRun.writeArtifacts(plan.out, plan.id, plan.hash, plan.seeds, collectors, plan.practicalEffects)
        println("Wrote ${plan.out} configHash=${plan.hash}")
    }

    private fun renderVisualDiagnostics(out: File, collectors: TerrainResearchSeedRun.Collectors) {
        val ordered = collectors.rows.sortedBy { it.landFraction }
        val visualSeeds = (listOfNotNull(
            ordered.firstOrNull()?.seed,
            ordered.getOrNull(ordered.size / 2)?.seed,
            ordered.lastOrNull()?.seed
        ) + 24301L).distinct()
        visualSeeds.forEach { seed ->
            val fields = NoiseFields.generate(TerrainResearchCommon.SIZE, WorldSeed(seed))
            val h = HydrologyResolver.resolve(fields)
            val paired = TerrainResearchDirections.pairedRiverMetrics(seed, h, fields)
            val prefix = "${TerrainResearchCommon.RESULT_SCHEMA},$seed,"
            TerrainResearchDiagnostics.renderDiagnostics(
                File(out, "diagnostics/seed-$seed"),
                fields,
                h,
                paired,
                collectors.sinuosityRows.filter { it.startsWith(prefix) }
            )
        }
    }

    internal fun strahlerOrders(
        downstream: IntArray,
        included: BooleanArray = BooleanArray(downstream.size) { true }
    ): IntArray = TerrainResearchGeometry.strahlerOrders(downstream, included)

    internal fun screenAngleDegrees(dx: Double, dy: Double): Double =
        TerrainResearchGeometry.screenAngleDegrees(dx, dy)

    internal fun directionIndex(dx: Double, dy: Double, continuous: Boolean = false): Int =
        TerrainResearchGeometry.directionIndex(dx, dy, continuous)

    private fun directionIndex(dx: Int, dy: Int) = TerrainResearchGeometry.directionIndex(dx, dy)

    internal fun geometryEdgeIndex(segmentIndex: Int, pointCount: Int, pathPointCount: Int): Int =
        TerrainResearchGeometry.geometryEdgeIndex(segmentIndex, pointCount, pathPointCount)

    internal fun routeSinuosity(points: List<Pair<Double, Double>>): Double? =
        TerrainResearchGeometry.routeSinuosity(points)

    internal fun lengthWeightedMean(
        segments: List<Triple<Double, Double, Double>>,
        start: Double,
        end: Double
    ): Double? = TerrainResearchGeometry.lengthWeightedMean(segments, start, end)

    internal fun countSelfIntersections(points: List<Pair<Double, Double>>): Int =
        TerrainResearchGeometry.countSelfIntersections(points)

    internal fun requireReportSchema(manifest: String) = TerrainResearchReport.requireReportSchema(manifest)

    internal fun pairedDiagnosticFields(csvLine: String): Map<String, String> =
        TerrainResearchReport.pairedDiagnosticFields(csvLine)
}
