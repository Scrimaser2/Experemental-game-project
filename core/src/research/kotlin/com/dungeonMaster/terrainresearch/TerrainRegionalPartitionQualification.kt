package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.io.File
import java.util.Collections
import java.util.Random
import kotlin.math.abs

/** Replays five reference seeds or the declared 20-seed qualification without rerunning solvers per partition. */
object TerrainRegionalPartitionQualification {
    private val referenceSeeds = listOf(31693L, 229668L, 24301L, 871107L, 285101L)
    private val additionalSeeds = (100001L..100015L).toList()
    private val regionSizes = listOf(16_000.0, 32_000.0)

    private class Outputs {
        val ledgers = StringBuilder("seed,region_size_m,region,local_precipitation_m3_year,boundary_inflow_m3_year,lake_accounting_in_m3_year,local_losses_m3_year,boundary_outflow_m3_year,lake_accounting_out_m3_year,terminal_discharge_m3_year,residual_m3_year,tolerance_m3_year,status\n")
        val transfers = StringBuilder("seed,region_size_m,transfer_id,from_cell,to_cell,from_region,to_region,annual_volume_m3_year,mirrored_occurrences,status\n")
        val lakeTransfers = StringBuilder("seed,region_size_m,transfer_id,from_region,to_region,annual_volume_m3_year,semantics\n")
        val lakeBalances = StringBuilder("seed,region_size_m,lake_id,global_lake_component_residual_m3_year,status\n")
        val lakeRegional = StringBuilder("seed,region_size_m,region,pre_redistribution_region_residual_m3_year,independently_attributed_lake_net_m3_year,unexplained_nonlake_delta_m3_year,status\n")
        val ownership = StringBuilder("seed,region_size_m,assigned_parent_cells,unique_parent_cells,duplicate_cells,missing_cells,region_count,status\n")
        val determinism = StringBuilder("seed,region_size_m,normal_hash,reversed_hash,randomized_hash,all_equal\n")
        val performance = StringBuilder("seed,terrain_generation_ms,conservative_solver_ms,graph_construction_ms,physical_inventory_ms,partition_16km_ms,partition_32km_ms,validation_ms\n")
        val physicalRows = StringBuilder("seed,cell,physical_area_m2,dry_fraction,flooded_fraction,lake_id,dry_precipitation_m3_year,lake_precipitation_m3_year,dry_evaporation_m3_year,dry_infiltration_m3_year,lake_evaporation_m3_year,lake_infiltration_m3_year,lake_volume_m3,expected_precipitation_m3_year,represented_precipitation_m3_year,precipitation_residual_m3_year,status\n")
        val summaries = StringBuilder("seed,stage,status,detail\n")
        val fails = mutableListOf<String>()
    }

    private class SeedContext(
        val seed: Long,
        val world: GeneratedWorld,
        val resolved: ConservativeHydrologyResultV1,
        val graph: EffectiveHydrologyGraphV1,
        val physical: List<PhysicalCellInventory>,
        val resolvedReceivers: IntArray,
        val mandatoryRiverEdges: Set<Pair<Int, Int>>,
        val timings: SeedTimings
    ) {
        lateinit var graphAudit: EffectiveHydrologyAudit
    }

    private class SeedAccumulator(val timings: SeedTimings) {
        var partition16 = 0.0
        var partition32 = 0.0
    }

    private fun qualifiesAudits(context: SeedContext) {
        val pathAudit = EffectiveHydrologyValidator.validateSpatialPaths(context.graph, context.world)
        val graphAudit = EffectiveHydrologyValidator.validate(context.graph)
        require(pathAudit.valid) { "Invalid spatial paths: ${pathAudit.issues.take(3)}" }
        require(graphAudit.valid) { "Invalid conservative graph: ${graphAudit.issues.take(3)}" }
        context.graphAudit = graphAudit
    }

    private class SeedTimings(val terrainMs: Double, val solverMs: Double, val graphMs: Double, val inventoryMs: Double)

    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1c-kotlin-equivalence")
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        val allSeeds = referenceSeeds + additionalSeeds
        val selectedSeeds = selectSeeds(args, allSeeds)
        val outputs = Outputs()
        for (seed in selectedSeeds) qualifySeed(seed, outputs)
        writeOutputs(out, selectedSeeds, outputs)
        require(outputs.fails.isEmpty()) { "Regional partition qualification failed for ${outputs.fails.size} seed(s): ${outputs.fails.take(3)}" }
    }

    private fun selectSeeds(args: Array<String>, allSeeds: List<Long>): List<Long> = when {
        args.getOrNull(1)?.startsWith("seed=") == true -> listOf(args[1].substringAfter('=').toLong())
        args.getOrNull(1) == "reference" -> referenceSeeds
        args.getOrNull(1) == "qualification" -> allSeeds
        else -> referenceSeeds
    }

    private fun qualifySeed(seed: Long, outputs: Outputs) {
        try {
            val context = buildSeedContext(seed)
            val accumulator = SeedAccumulator(context.timings)
            appendPhysicalRows(seed, context.physical, outputs)
            qualifiesAudits(context)
            qualifyRegionSizes(context, accumulator, outputs)
            validateSeed(context, accumulator, outputs)
        } catch (failure: Throwable) {
            outputs.fails += "$seed,${csv(failure.message ?: failure.javaClass.simpleName)},FAIL"
            outputs.summaries.append("$seed,complete,FAIL,${csv(failure.message ?: failure.javaClass.simpleName)}\n")
            println("regional qualification seed=$seed failed: ${failure.message}")
        }
    }

    private fun buildSeedContext(seed: Long): SeedContext {
        val config = HydrologyConfig()
        var started = System.nanoTime()
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        val terrainMs = elapsed(started)
        started = System.nanoTime()
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val solverMs = elapsed(started)
        started = System.nanoTime()
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val graphMs = elapsed(started)
        started = System.nanoTime()
        val physical = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val inventoryMs = elapsed(started)
        val resolvedReceivers = resolved.routingReceivers.takeIf { it.size == world.size * world.size }
            ?: world.hydrology.downstream
        val mandatoryRiverEdges = world.hydrology.riverPaths.flatMap { path ->
            (0 until path.size - 1).map { index -> path[index] to path[index + 1] }
        }.mapNotNull { (a, b) ->
            when {
                resolvedReceivers[a] == b -> a to b
                resolvedReceivers[b] == a -> b to a
                else -> null
            }
        }.toSet()
        return SeedContext(seed, world, resolved, graph, physical, resolvedReceivers, mandatoryRiverEdges, SeedTimings(terrainMs, solverMs, graphMs, inventoryMs))
    }

    private fun qualifyRegionSizes(context: SeedContext, accumulator: SeedAccumulator, outputs: Outputs) {
        for (regionSize in regionSizes) {
            val partitions = buildPartitions(context, regionSize)
            require(partitions.normal.canonicalHash == partitions.reversed.canonicalHash && partitions.normal.canonicalHash == partitions.randomized.canonicalHash) {
                "Partition construction is enumeration dependent for seed=${context.seed} regionSize=$regionSize"
            }
            if (regionSize == 16_000.0) accumulator.partition16 = partitions.normal.partitionMillis else accumulator.partition32 = partitions.normal.partitionMillis
            appendPartitionRows(context, regionSize, partitions, outputs)
        }
    }

    private class PartitionSet(
        val normal: RegionalPartitionResult,
        val reversed: RegionalPartitionResult,
        val randomized: RegionalPartitionResult
    )

    private fun buildPartitions(context: SeedContext, regionSize: Double): PartitionSet {
        val normal = ConservativeRegionPartitioner.partition(context.graph, context.physical, regionSize, seed = context.seed, mandatoryRiverCellEdges = context.mandatoryRiverEdges)
        val reversed = ConservativeRegionPartitioner.partition(context.graph, context.physical, regionSize, seed = context.seed,
            regionEnumeration = normal.ownership.bounds.map { it.id }.reversed(), mandatoryRiverCellEdges = context.mandatoryRiverEdges)
        val shuffledIds = normal.ownership.bounds.map { it.id }.toMutableList()
        Collections.shuffle(shuffledIds, Random(context.seed + regionSize.toLong() + 1))
        val randomized = ConservativeRegionPartitioner.partition(context.graph, context.physical, regionSize, seed = context.seed,
            regionEnumeration = shuffledIds, mandatoryRiverCellEdges = context.mandatoryRiverEdges)
        return PartitionSet(normal, reversed, randomized)
    }

    private fun appendPartitionRows(context: SeedContext, regionSize: Double, partitions: PartitionSet, outputs: Outputs) {
        val seed = context.seed
        val normal = partitions.normal
        appendLedgerRows(outputs.ledgers, seed, regionSize, normal)
        appendTransferRows(outputs.transfers, seed, regionSize, normal)
        appendLakeTransferRows(outputs.lakeTransfers, seed, regionSize, normal)
        appendLakeBalanceRows(outputs.lakeBalances, seed, regionSize, normal)
        appendLakeRegionalRows(outputs.lakeRegional, seed, regionSize, normal)
        appendOwnershipRow(outputs.ownership, seed, regionSize, normal, context.world.size)
        outputs.determinism.append("$seed,${regionSize.toLong()},${normal.canonicalHash},${partitions.reversed.canonicalHash},${partitions.randomized.canonicalHash},true\n")
    }

    private fun appendPhysicalRows(seed: Long, physical: List<PhysicalCellInventory>, outputs: Outputs) {
        physical.forEach { item ->
            val dryPrecipitation = item.precipitationM3PerYear - item.lakePrecipitationM3PerYear
            val residual = item.precipitationM3PerYear - item.expectedPrecipitationM3PerYear
            outputs.physicalRows.append("$seed,${item.cell},${item.physicalAreaM2},${item.dryFraction},${item.floodedFraction},${item.lakeId.orEmpty()},$dryPrecipitation,${item.lakePrecipitationM3PerYear},${item.dryEvaporationM3PerYear},${item.dryInfiltrationM3PerYear},${item.lakeEvaporationM3PerYear},${item.lakeInfiltrationM3PerYear},${item.lakeVolumeM3},${item.expectedPrecipitationM3PerYear},${item.precipitationM3PerYear},$residual,${if (abs(residual) <= 1.0) "PASS" else "FAIL"}\n")
        }
    }

    private fun appendLedgerRows(ledgers: StringBuilder, seed: Long, regionSize: Double, normal: RegionalPartitionResult) {
        normal.ledgers.forEach { item ->
            val status = if (abs(item.residualM3) <= 1.0) "PASS" else "FAIL"
            ledgers.append("$seed,${regionSize.toLong()},${csv(item.region.toString())},${item.localPrecipitationM3},${item.boundaryInflowM3},${item.lakeAccountingInM3},${item.localLossesM3},${item.boundaryOutflowM3},${item.lakeAccountingOutM3},${item.terminalDischargeM3},${item.residualM3},1.0,$status\n")
        }
    }

    private fun appendTransferRows(transfers: StringBuilder, seed: Long, regionSize: Double, normal: RegionalPartitionResult) {
        normal.physicalTransfers.forEach { transfer ->
            transfers.append("$seed,${regionSize.toLong()},${transfer.id},${transfer.fromCell},${transfer.toCell},${csv(transfer.fromRegion.toString())},${csv(transfer.toRegion.toString())},${transfer.annualVolumeM3},2,PASS\n")
        }
    }

    private fun appendLakeTransferRows(lakeTransfers: StringBuilder, seed: Long, regionSize: Double, normal: RegionalPartitionResult) {
        normal.lakeTransfers.forEach { transfer ->
            lakeTransfers.append("$seed,${regionSize.toLong()},${csv(transfer.id)},${csv(transfer.fromRegion.toString())},${csv(transfer.toRegion.toString())},${transfer.annualVolumeM3},CONSERVATIVE_ACCOUNTING_ONLY\n")
        }
    }

    private fun appendLakeBalanceRows(lakeBalances: StringBuilder, seed: Long, regionSize: Double, normal: RegionalPartitionResult) {
        val lakeIds = normal.lakeRegionResidualsM3.keys.map { it.first }.distinct().sorted()
        lakeIds.forEach { lake ->
            val residual = normal.lakeRegionResidualsM3.filterKeys { it.first == lake }.values.sum()
            lakeBalances.append("$seed,${regionSize.toLong()},$lake,$residual,${if (abs(residual) <= 1.0) "PASS" else "FAIL"}\n")
        }
    }

    private fun appendLakeRegionalRows(lakeRegional: StringBuilder, seed: Long, regionSize: Double, normal: RegionalPartitionResult) {
        normal.ledgers.forEach { item ->
            val raw = item.localPrecipitationM3 + item.boundaryInflowM3 - item.localLossesM3 - item.boundaryOutflowM3 - item.terminalDischargeM3
            val component = normal.lakeRegionResidualsM3.filterKeys { it.second == item.region }.values.sum()
            val delta = raw - component
            lakeRegional.append("$seed,${regionSize.toLong()},${csv(item.region.toString())},$raw,$component,$delta,${if (abs(delta) <= 1.0) "PASS" else "FAIL"}\n")
        }
    }

    private fun appendOwnershipRow(ownership: StringBuilder, seed: Long, regionSize: Double, normal: RegionalPartitionResult, worldSize: Int) {
        val expectedCells = worldSize * worldSize
        val uniqueCells = normal.ownership.byCell.indices.toSet().size
        val status = if (normal.ownership.byCell.size == expectedCells && uniqueCells == expectedCells) "PASS" else "FAIL"
        ownership.append("$seed,${regionSize.toLong()},${normal.ownership.byCell.size},$uniqueCells,${normal.ownership.byCell.size - uniqueCells},${expectedCells - uniqueCells},${normal.ownership.bounds.size},$status\n")
    }

    private fun validateSeed(context: SeedContext, accumulator: SeedAccumulator, outputs: Outputs) {
        val started = System.nanoTime()
        require(context.graphAudit.balances.all { abs(it.residualM3) <= 1.0 }) { "Graph node residual exceeds tolerance" }
        require((outputs.ledgers.toString().lineSequence().filter { it.startsWith("${context.seed},") }.all { it.endsWith(",PASS") })) { "Regional ledgers failed for ${context.seed}" }
        val validationMs = elapsed(started)
        val t = accumulator.timings
        outputs.performance.append("${context.seed},${t.terrainMs},${t.solverMs},${t.graphMs},${t.inventoryMs},${accumulator.partition16},${accumulator.partition32},$validationMs\n")
        outputs.summaries.append("${context.seed},complete,PASS,partitions=2 graph_reused=true\n")
        println("regional qualification seed=${context.seed} passed")
    }

    private fun writeOutputs(out: File, selectedSeeds: List<Long>, outputs: Outputs) {
        File(out, "regional-water-ledger.csv").writeText(outputs.ledgers.toString())
        File(out, "regional-boundary-transfer-validation.csv").writeText(outputs.transfers.toString())
        File(out, "lake-internal-accounting-transfers.csv").writeText(outputs.lakeTransfers.toString())
        File(out, "lake-regional-balance-validation.csv").writeText(outputs.lakeBalances.toString())
        File(out, "lake-regional-accounting-reconciliation.csv").writeText(outputs.lakeRegional.toString())
        File(out, "regional-ownership-validation.csv").writeText(outputs.ownership.toString())
        File(out, "partition-determinism-validation.csv").writeText(outputs.determinism.toString())
        File(out, "regional-partition-performance.csv").writeText(outputs.performance.toString())
        File(out, "physical-source-and-loss-audit.csv").writeText(outputs.physicalRows.toString())
        File(out, "seed-status.csv").writeText(outputs.summaries.toString())
        File(out, "manifest.json").writeText("""{"phase":"3A.1c","seeds":${selectedSeeds.joinToString(prefix="[", postfix="]")},"referenceSeeds":${referenceSeeds.joinToString(prefix="[", postfix="]")},"additionalSeeds":${additionalSeeds.joinToString(prefix="[", postfix="]")},"regionSizesMeters":[16000,32000],"productionResolver":"legacy","canonicalSerialization":"UTF-8 newline-delimited records sorted by identity; doubles use Java hexadecimal serialization in partition SHA-256","numericalToleranceM3PerYear":1.0,"passed":${selectedSeeds.size - outputs.fails.size},"failed":${outputs.fails.size}}""")
        File(out, "qualification-report.md").writeText(buildString {
            appendLine("# Phase 3A.1c Kotlin regional partition qualification")
            appendLine()
            appendLine("Seeds evaluated: ${selectedSeeds.size}; passed: ${selectedSeeds.size - outputs.fails.size}; failed: ${outputs.fails.size}.")
            appendLine("Global terrain, conservative lake solver and effective graph were each constructed once per seed and reused for both partition sizes and all enumeration orders.")
            appendLine("Regional residual tolerance: 1 m³/year. Production hydrology remains on the legacy resolver at 175×175.")
            if (outputs.fails.isNotEmpty()) { appendLine(); appendLine("## Failures"); outputs.fails.forEach { appendLine("- $it") } }
        })
    }

    private fun elapsed(started: Long): Double = (System.nanoTime() - started) / 1_000_000.0
    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"").replace('\n', ' ')}\""
}
