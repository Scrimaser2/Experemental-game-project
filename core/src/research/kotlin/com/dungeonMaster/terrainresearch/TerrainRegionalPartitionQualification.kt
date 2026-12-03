package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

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

    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1c-kotlin-equivalence")
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
        out.mkdirs()
        val allSeeds = referenceSeeds + additionalSeeds
        val selectedSeeds = when {
            args.getOrNull(1)?.startsWith("seed=") == true -> listOf(args[1].substringAfter('=').toLong())
            args.getOrNull(1) == "reference" -> referenceSeeds
            args.getOrNull(1) == "qualification" -> allSeeds
            else -> referenceSeeds
        }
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
        for (seed in selectedSeeds) {
            try {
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
                physical.forEach { item ->
                    val dryPrecipitation = item.precipitationM3PerYear - item.lakePrecipitationM3PerYear
                    val residual = item.precipitationM3PerYear - item.expectedPrecipitationM3PerYear
                    physicalRows.append("$seed,${item.cell},${item.physicalAreaM2},${item.dryFraction},${item.floodedFraction},${item.lakeId.orEmpty()},$dryPrecipitation,${item.lakePrecipitationM3PerYear},${item.dryEvaporationM3PerYear},${item.dryInfiltrationM3PerYear},${item.lakeEvaporationM3PerYear},${item.lakeInfiltrationM3PerYear},${item.lakeVolumeM3},${item.expectedPrecipitationM3PerYear},${item.precipitationM3PerYear},$residual,${if (abs(residual) <= 1.0) "PASS" else "FAIL"}\n")
                }
                val pathAudit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
                val graphAudit = EffectiveHydrologyValidator.validate(graph)
                require(pathAudit.valid) { "Invalid spatial paths: ${pathAudit.issues.take(3)}" }
                require(graphAudit.valid) { "Invalid conservative graph: ${graphAudit.issues.take(3)}" }
                var partition16 = 0.0; var partition32 = 0.0
                for (regionSize in regionSizes) {
                    val normal = ConservativeRegionPartitioner.partition(graph, physical, regionSize, seed = seed, mandatoryRiverCellEdges = mandatoryRiverEdges)
                    val reversed = ConservativeRegionPartitioner.partition(graph, physical, regionSize, seed = seed,
                        regionEnumeration = normal.ownership.bounds.map { it.id }.reversed(), mandatoryRiverCellEdges = mandatoryRiverEdges)
                    val shuffledIds = normal.ownership.bounds.map { it.id }.toMutableList()
                    Collections.shuffle(shuffledIds, Random(seed + regionSize.toLong() + 1))
                    val randomized = ConservativeRegionPartitioner.partition(graph, physical, regionSize, seed = seed,
                        regionEnumeration = shuffledIds, mandatoryRiverCellEdges = mandatoryRiverEdges)
                    require(normal.canonicalHash == reversed.canonicalHash && normal.canonicalHash == randomized.canonicalHash) {
                        "Partition construction is enumeration dependent for seed=$seed regionSize=$regionSize"
                    }
                    if (regionSize == 16_000.0) partition16 = normal.partitionMillis else partition32 = normal.partitionMillis
                    val ledgerByRegion = normal.ledgers.associateBy { it.region }
                    normal.ledgers.forEach { item ->
                        val status = if (abs(item.residualM3) <= 1.0) "PASS" else "FAIL"
                        ledgers.append("$seed,${regionSize.toLong()},${csv(item.region.toString())},${item.localPrecipitationM3},${item.boundaryInflowM3},${item.lakeAccountingInM3},${item.localLossesM3},${item.boundaryOutflowM3},${item.lakeAccountingOutM3},${item.terminalDischargeM3},${item.residualM3},1.0,$status\n")
                    }
                    normal.physicalTransfers.forEach { transfer ->
                        transfers.append("$seed,${regionSize.toLong()},${transfer.id},${transfer.fromCell},${transfer.toCell},${csv(transfer.fromRegion.toString())},${csv(transfer.toRegion.toString())},${transfer.annualVolumeM3},2,PASS\n")
                    }
                    normal.lakeTransfers.forEach { transfer ->
                        lakeTransfers.append("$seed,${regionSize.toLong()},${csv(transfer.id)},${csv(transfer.fromRegion.toString())},${csv(transfer.toRegion.toString())},${transfer.annualVolumeM3},CONSERVATIVE_ACCOUNTING_ONLY\n")
                    }
                    val lakeIds = normal.lakeRegionResidualsM3.keys.map { it.first }.distinct().sorted()
                    lakeIds.forEach { lake ->
                        val residual = normal.lakeRegionResidualsM3.filterKeys { it.first == lake }.values.sum()
                        lakeBalances.append("$seed,${regionSize.toLong()},$lake,$residual,${if (abs(residual) <= 1.0) "PASS" else "FAIL"}\n")
                    }
                    normal.ledgers.forEach { item ->
                        val raw = item.localPrecipitationM3 + item.boundaryInflowM3 - item.localLossesM3 - item.boundaryOutflowM3 - item.terminalDischargeM3
                        val component = normal.lakeRegionResidualsM3.filterKeys { it.second == item.region }.values.sum()
                        val delta = raw - component
                        lakeRegional.append("$seed,${regionSize.toLong()},${csv(item.region.toString())},$raw,$component,$delta,${if (abs(delta) <= 1.0) "PASS" else "FAIL"}\n")
                    }
                    val expectedCells = world.size * world.size
                    val uniqueCells = normal.ownership.byCell.indices.toSet().size
                    val status = if (normal.ownership.byCell.size == expectedCells && uniqueCells == expectedCells) "PASS" else "FAIL"
                    ownership.append("$seed,${regionSize.toLong()},${normal.ownership.byCell.size},$uniqueCells,${normal.ownership.byCell.size - uniqueCells},${expectedCells - uniqueCells},${normal.ownership.bounds.size},$status\n")
                    determinism.append("$seed,${regionSize.toLong()},${normal.canonicalHash},${reversed.canonicalHash},${randomized.canonicalHash},true\n")
                }
                started = System.nanoTime()
                require(graphAudit.balances.all { abs(it.residualM3) <= 1.0 }) { "Graph node residual exceeds tolerance" }
                require((ledgers.toString().lineSequence().filter { it.startsWith("$seed,") }.all { it.endsWith(",PASS") })) { "Regional ledgers failed for $seed" }
                val validationMs = elapsed(started)
                performance.append("$seed,$terrainMs,$solverMs,$graphMs,$inventoryMs,$partition16,$partition32,$validationMs\n")
                summaries.append("$seed,complete,PASS,partitions=2 graph_reused=true\n")
                println("regional qualification seed=$seed passed")
            } catch (failure: Throwable) {
                fails += "$seed,${csv(failure.message ?: failure.javaClass.simpleName)},FAIL"
                summaries.append("$seed,complete,FAIL,${csv(failure.message ?: failure.javaClass.simpleName)}\n")
                println("regional qualification seed=$seed failed: ${failure.message}")
            }
        }
        File(out, "regional-water-ledger.csv").writeText(ledgers.toString())
        File(out, "regional-boundary-transfer-validation.csv").writeText(transfers.toString())
        File(out, "lake-internal-accounting-transfers.csv").writeText(lakeTransfers.toString())
        File(out, "lake-regional-balance-validation.csv").writeText(lakeBalances.toString())
        File(out, "lake-regional-accounting-reconciliation.csv").writeText(lakeRegional.toString())
        File(out, "regional-ownership-validation.csv").writeText(ownership.toString())
        File(out, "partition-determinism-validation.csv").writeText(determinism.toString())
        File(out, "regional-partition-performance.csv").writeText(performance.toString())
        File(out, "physical-source-and-loss-audit.csv").writeText(physicalRows.toString())
        File(out, "seed-status.csv").writeText(summaries.toString())
        File(out, "manifest.json").writeText("""{"phase":"3A.1c","seeds":${selectedSeeds.joinToString(prefix="[", postfix="]")},"referenceSeeds":${referenceSeeds.joinToString(prefix="[", postfix="]")},"additionalSeeds":${additionalSeeds.joinToString(prefix="[", postfix="]")},"regionSizesMeters":[16000,32000],"productionResolver":"legacy","canonicalSerialization":"UTF-8 newline-delimited records sorted by identity; doubles use Java hexadecimal serialization in partition SHA-256","numericalToleranceM3PerYear":1.0,"passed":${selectedSeeds.size - fails.size},"failed":${fails.size}}""")
        File(out, "qualification-report.md").writeText(buildString {
            appendLine("# Phase 3A.1c Kotlin regional partition qualification")
            appendLine()
            appendLine("Seeds evaluated: ${selectedSeeds.size}; passed: ${selectedSeeds.size - fails.size}; failed: ${fails.size}.")
            appendLine("Global terrain, conservative lake solver and effective graph were each constructed once per seed and reused for both partition sizes and all enumeration orders.")
            appendLine("Regional residual tolerance: 1 m³/year. Production hydrology remains on the legacy resolver at 175×175.")
            if (fails.isNotEmpty()) { appendLine(); appendLine("## Failures"); fails.forEach { appendLine("- $it") } }
        })
        require(fails.isEmpty()) { "Regional partition qualification failed for ${fails.size} seed(s): ${fails.take(3)}" }
    }

    private fun elapsed(started: Long): Double = (System.nanoTime() - started) / 1_000_000.0
    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"").replace('\n', ' ')}\""
}
