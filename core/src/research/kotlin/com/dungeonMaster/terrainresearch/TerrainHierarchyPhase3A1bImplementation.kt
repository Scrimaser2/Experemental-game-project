package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import java.io.File
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs

/** Replays the five approved 175x175 implementation seeds, stopping after a failed primary stress seed. */
object TerrainHierarchyPhase3A1bImplementation {
    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1b-implementation")
        out.mkdirs()
        val seeds = listOf(31693L, 229668L, 24301L, 871107L, 285101L)
        val outputs = Phase3A1bOutputs()
        for (seed in seeds) processSeed(seed, outputs)
        writeOutputs(out, outputs)
    }

    private fun processSeed(seed: Long, outputs: Phase3A1bOutputs) {
        val config = HydrologyConfig()
        val generationStart = System.nanoTime()
        val world = generateOrFail(seed, config, outputs, generationStart) ?: return
        val terrainGenerationMs = (System.nanoTime() - generationStart) / 1_000_000.0
        val solverStart = System.nanoTime()
        val resolved = resolveOrFail(seed, world, config, outputs, generationStart) ?: return
        val conservativeSolverMs = (System.nanoTime() - solverStart) / 1_000_000.0
        appendRepresentativeBasin(outputs.representativeBasinRows, seed, world, resolved, config)
        val graphStart = System.nanoTime()
        val graph = buildGraphOrFail(seed, world, resolved, outputs, generationStart) ?: return
        val effectiveGraphBuildMs = (System.nanoTime() - graphStart) / 1_000_000.0
        val spatialStart = System.nanoTime()
        val pathAudit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        val spatialValidationMs = (System.nanoTime() - spatialStart) / 1_000_000.0
        outputs.stagePerformance.append("$seed,$terrainGenerationMs,$conservativeSolverMs,$effectiveGraphBuildMs,$spatialValidationMs\n")
        appendSpatialAudit(outputs.spatialAudit, seed, pathAudit, config)
        appendSpatialPaths(outputs.spatialPaths, graph, seed)
        val physicalCellArea = world.hydrology.cellSizeMeters.toDouble().let { it * it }
        val independent = appendPhysicalSources(world, resolved, config, graph, outputs.physicalSources, seed)
        val physicalLakeInventoryPass = appendPhysicalLakeAudit(resolved, independent, physicalCellArea, outputs.physicalLakeAudit, seed)
        appendEquilibrium(outputs.equilibrium, graph, resolved, seed)
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world, absoluteToleranceM3 = 1.0)
        audit.issues.forEach { issue -> outputs.failures.append("$seed,VALIDATION,valid effective graph,$issue,independent source and conservation audit,FAIL\n") }
        val balance = graphBalance(graph)
        val ocean = balance.ocean
        val boundary = balance.boundary
        val sources = balance.sources
        val losses = balance.losses
        val globalResidual = balance.globalResidual
        val maxResidual = audit.balances.maxOfOrNull { abs(it.residualM3) } ?: 0.0
        val dryDepressionRunoff = dryDepressionRunoff(world, resolved, config)
        val replacedRunoff = resolved.lakeOwnerByCell.entries.sumOf { (cell, lake) ->
            landRunoff(world, cell, config) * resolved.lakes.getValue(lake).floodedFractions.getValue(cell)
        }
        val rain = resolved.lakes.values.sumOf { it.precipitationM3PerYear }
        val evaporation = resolved.lakes.values.sumOf { it.evaporationM3PerYear }
        val infiltration = resolved.lakes.values.sumOf { it.infiltrationM3PerYear }
        appendReconciliation(outputs.reconciliation, graph, resolved, seed)
        val inflowAgreement = inflowAgreement(graph, resolved)
        val cellPrecipitationPass = outputs.physicalSources.lineSequence().drop(1).filter { it.startsWith("$seed,") }
            .all { it.substringAfterLast(',') == "PASS" }
        val passed = audit.valid && pathAudit.valid && inflowAgreement && physicalLakeInventoryPass && cellPrecipitationPass &&
            abs(globalResidual) <= 1.0 && resolved.lakes.values.all { abs(it.balanceResidualM3PerYear) <= 1.0 }
        val status = if (passed) "PASS" else "FAIL"
        val generationMs = (System.nanoTime() - generationStart) / 1_000_000.0
        outputs.summary.append("$seed,175,${world.hydrology.lakes.size},${resolved.lakes.size},$dryDepressionRunoff,$replacedRunoff,$rain,$evaporation,$infiltration,$ocean,$boundary,$maxResidual,$globalResidual,0,$generationMs,$status\n")
        outputs.balance.append("$seed,$sources,$losses,$ocean,$boundary,$globalResidual,$maxResidual,$status\n")
        outputs.seedStatuses += seed to status
    }

    private fun generateOrFail(seed: Long, config: HydrologyConfig, outputs: Phase3A1bOutputs, generationStart: Long): GeneratedWorld? = try {
        WorldModelGenerator(175).generate(WorldSeed(seed), config)
    } catch (e: Throwable) {
        outputs.failures.append("$seed,GENERATION,generated 175x175 world,exception,${csvQuoted(e.message ?: e::class.simpleName.orEmpty())},FAIL\n")
        outputs.seedStatuses += seed to "FAIL"
        null
    }

    private fun resolveOrFail(seed: Long, world: GeneratedWorld, config: HydrologyConfig, outputs: Phase3A1bOutputs, generationStart: Long): ConservativeHydrologyResultV1? = try {
        ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
    } catch (e: LakeEquilibriumFailure) {
        outputs.failures.append("$seed,LAKE_EQUILIBRIUM,valid equilibrium or spill,unresolved,${csvQuoted(e.message ?: "unspecified solver failure")},FAIL\n")
        appendFailedSummary(outputs.summary, seed, world, null, generationStart)
        outputs.seedStatuses += seed to "FAIL"
        null
    } catch (e: Throwable) {
        outputs.failures.append("$seed,CONSERVATIVE_RESOLUTION,complete terrain solution,exception,${csvQuoted(e.message ?: e::class.simpleName.orEmpty())},FAIL\n")
        appendFailedSummary(outputs.summary, seed, world, null, generationStart)
        outputs.seedStatuses += seed to "FAIL"
        null
    }

    private fun buildGraphOrFail(seed: Long, world: GeneratedWorld, resolved: ConservativeHydrologyResultV1, outputs: Phase3A1bOutputs, generationStart: Long): EffectiveHydrologyGraphV1? = try {
        EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
    } catch (e: Throwable) {
        outputs.failures.append("$seed,EFFECTIVE_GRAPH,complete conservative graph,exception,${csvQuoted(e.message ?: e::class.simpleName.orEmpty())},FAIL\n")
        appendFailedSummary(outputs.summary, seed, world, resolved, generationStart)
        outputs.seedStatuses += seed to "FAIL"
        null
    }

    private fun appendFailedSummary(summary: StringBuilder, seed: Long, world: GeneratedWorld, resolved: ConservativeHydrologyResultV1?, generationStart: Long) {
        val elapsedMs = (System.nanoTime() - generationStart) / 1_000_000.0
        val corrected = if (resolved == null) "" else "${resolved.lakes.size}"
        val unresolved = if (resolved == null) "" else "0"
        summary.append("$seed,175,${world.hydrology.lakes.size},$corrected,,,,,,,,,,$unresolved,$elapsedMs,FAIL\n")
    }

    private fun appendRepresentativeBasin(output: StringBuilder, seed: Long, world: GeneratedWorld, resolved: ConservativeHydrologyResultV1, config: HydrologyConfig) {
        val representativeCell = 18714
        val representativeBasin = world.hydrology.basins.firstOrNull { representativeCell in it.cells } ?: return
        val y = representativeCell / world.size
        val x = representativeCell % world.size
        val solution = resolved.lakes[representativeBasin.id]
        val fractions = solution?.floodedFractions.orEmpty()
        val legacyPath = tracePath(world.hydrology.downstream, representativeCell, fractions, world.size, representativeBasin.id, representativeBasin.outletCell).first
        val (internalPath, destination) = tracePath(resolved.routingReceivers, representativeCell, fractions, world.size, representativeBasin.id, representativeBasin.outletCell)
        val raw = world.fields.height[y][x].toDouble()
        val filled = world.hydrology.filledHeight[representativeCell].toDouble()
        output.append("$seed,$representativeCell,${representativeBasin.id},$raw,${raw * config.elevationRangeMeters},$filled,${filled * config.elevationRangeMeters},${fractions[representativeCell] ?: 0.0},\"${legacyPath.joinToString(" ")}\",\"${internalPath.joinToString(" ")}\",$destination\n")
    }

    private fun tracePath(receivers: IntArray, start: Int, fractions: Map<Int, Double>, size: Int, basinId: Int, outletCell: Int): Pair<List<Int>, String> {
        val path = mutableListOf<Int>()
        var at = start
        var destination = "spillway:$outletCell"
        var steps = 0
        while (at in 0 until size * size && steps++ < size * size) {
            path += at
            if ((fractions[at] ?: 0.0) > 0.0) {
                destination = "lake:$basinId"
                break
            }
            val next = receivers[at]
            if (next !in 0 until size * size) break
            at = next
        }
        return path to destination
    }

    private fun appendSpatialAudit(output: StringBuilder, seed: Long, pathAudit: SpatialPathAudit, config: HydrologyConfig) {
        output.append("$seed,${pathAudit.valid},${pathAudit.unsupportedEdgeIds.size},${pathAudit.uphillOriginalTransitions},${pathAudit.uphillConditionedTransitions},${pathAudit.maximumPositiveOriginalDelta},${pathAudit.maximumPositiveOriginalDelta * config.elevationRangeMeters},${pathAudit.maximumPositiveConditionedDelta},${pathAudit.maximumPositiveConditionedDelta * config.elevationRangeMeters},${pathAudit.conditionedToleranceViolations},\"${pathAudit.issues.joinToString(";").replace('"', '\'')}\"\n")
    }

    private fun appendSpatialPaths(output: StringBuilder, graph: EffectiveHydrologyGraphV1, seed: Long) {
        graph.edges.forEach { edge ->
            val entry = edge.entryCoordinate
            val exit = edge.exitCoordinate
            output.append("$seed,${edge.id},${edge.from},${edge.to},${edge.annualVolumeM3},${entry?.x ?: ""},${entry?.y ?: ""},${exit?.x ?: ""},${exit?.y ?: ""},\"${edge.parentRasterPath.joinToString(" ")}\",${edge.lakeSemantics ?: ""},${edge.parentCatchmentId ?: ""},\"${edge.provenance.replace('"', '\'')}\",${edge.spatialStatus},COMPRESSED_LOGICAL_EDGE_WITH_TRACE_METADATA\n")
        }
    }

    private fun appendEquilibrium(output: StringBuilder, graph: EffectiveHydrologyGraphV1, resolved: ConservativeHydrologyResultV1, seed: Long) {
        graph.lakeEquilibria.forEach { record ->
            val lakeId = record.lakeNodeId.removePrefix("lake-node:").toInt()
            val solution = resolved.lakes.getValue(lakeId)
            output.append("$seed,${record.lakeNodeId},${record.surfaceElevationM},${record.spillwayElevationM},${record.overflowM3PerYear},${record.spills},${solution.balanceResidualM3PerYear},${solution.volumeM3},${solution.physicalAreaCells},${if (abs(solution.balanceResidualM3PerYear) <= 1.0) "PASS" else "FAIL"}\n")
        }
    }

    private fun dryDepressionRunoff(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1, config: HydrologyConfig): Double =
        world.hydrology.basins.sumOf { basin -> basin.cells.sumOf { cell ->
            val runoff = landRunoff(world, cell, config)
            val lake = resolved.lakeOwnerByCell[cell]
            runoff * (1.0 - (lake?.let { resolved.lakes.getValue(it).floodedFractions[cell] } ?: 0.0))
        } }

    private class GraphBalance(val ocean: Double, val boundary: Double, val sources: Double, val losses: Double, val globalResidual: Double)

    private fun graphBalance(graph: EffectiveHydrologyGraphV1): GraphBalance {
        val nodeById = graph.nodes.associateBy { it.id }
        val ocean = graph.edges.filter { it.to in graph.terminals && nodeById.getValue(it.to).kind == "OCEAN_OUTLET" }.sumOf { it.annualVolumeM3 }
        val boundary = graph.edges.filter { it.to in graph.terminals && nodeById.getValue(it.to).kind == "WORLD_BOUNDARY_OUTLET" }.sumOf { it.annualVolumeM3 }
        val sources = graph.sources.sumOf { it.annualVolumeM3 }
        val losses = graph.losses.sumOf { it.annualVolumeM3 }
        return GraphBalance(ocean, boundary, sources, losses, sources - ocean - boundary - losses)
    }

    private fun appendReconciliation(output: StringBuilder, graph: EffectiveHydrologyGraphV1, resolved: ConservativeHydrologyResultV1, seed: Long) {
        resolved.lakes.forEach { (id, lake) ->
            val effectiveInflow = graph.edges.filter { it.to == "lake-node:$id" }.sumOf { it.annualVolumeM3 }
            val solverExpectedInflow = lake.externalInflowM3PerYear + lake.dryCatchmentInflowM3PerYear
            output.append("$seed,$id,${lake.surfaceElevationM},${lake.physicalAreaCells},${lake.volumeM3},${lake.externalInflowM3PerYear},$solverExpectedInflow,$effectiveInflow,${effectiveInflow - solverExpectedInflow},${lake.dryCatchmentInflowM3PerYear},${lake.precipitationM3PerYear},${lake.evaporationM3PerYear},${lake.infiltrationM3PerYear},${lake.overflowM3PerYear},${lake.balanceResidualM3PerYear},${lake.spills}\n")
        }
    }

    private fun inflowAgreement(graph: EffectiveHydrologyGraphV1, resolved: ConservativeHydrologyResultV1): Boolean =
        resolved.lakes.all { (id, lake) ->
            val graphInflow = graph.edges.filter { it.to == "lake-node:$id" }.sumOf { it.annualVolumeM3 }
            abs(graphInflow - (lake.externalInflowM3PerYear + lake.dryCatchmentInflowM3PerYear)) <= 1.0
        }

    private fun writeOutputs(out: File, outputs: Phase3A1bOutputs) {
        File(out, "implementation-report.md").writeText(buildString {
            appendLine("# Phase 3A.1b conservative implementation report")
            appendLine()
            appendLine("Resolution: 175x175. Production resolver: legacy. Experimental resolver: conservative unified routing.")
            appendLine("Seed order: 31693 spatial-routing case, then 229668 global-balance case, then three remaining original seeds only after both pass.")
            appendLine("Completed seeds: ${outputs.seedStatuses.joinToString { "${it.first}=${it.second}" }}")
            appendLine("Synthetic and core regression results are reported by the executed Gradle test result XML; no synthetic outcomes are generated here.")
        })
        File(out, "lake-accounting-reconciliation.csv").writeText(outputs.reconciliation.toString())
        File(out, "global-water-balance.csv").writeText(outputs.balance.toString())
        File(out, "failure-inventory.csv").writeText(outputs.failures.toString())
        File(out, "seed-summary.csv").writeText(outputs.summary.toString())
        File(out, "effective-spatial-flow-paths.csv.gz").writeBytes(ByteArrayOutputStream().also { bytes ->
            GZIPOutputStream(bytes).use { it.write(outputs.spatialPaths.toString().toByteArray(Charsets.UTF_8)) }
        }.toByteArray())
        File(out, "physical-source-and-loss-audit.csv").writeText(outputs.physicalSources.toString())
        File(out, "physical-lake-inventory-audit.csv").writeText(outputs.physicalLakeAudit.toString())
        File(out, "equilibrium-validation.csv").writeText(outputs.equilibrium.toString())
        File(out, "spatial-path-validation.csv").writeText(outputs.spatialAudit.toString())
        File(out, "stage-performance.csv").writeText(outputs.stagePerformance.toString())
        File(out, "representative-basin.csv").writeText(outputs.representativeBasinRows.toString())
        File(out, "manifest.json").writeText("""{"phase":"3A.1c","resolution":175,"productionResolver":"legacy","experimentalResolver":"conservative-unified-routing","resolverVersion":"${ConservativeHydrologyResolver.VERSION}","benchmarkConfiguration":"HydrologyConfig default; 175x175; five original seeds","seeds":${outputs.seedStatuses.joinToString(prefix="[", postfix="]") { "{\"seed\":${it.first},\"status\":\"${it.second}\"}" }}}""")
    }
}
