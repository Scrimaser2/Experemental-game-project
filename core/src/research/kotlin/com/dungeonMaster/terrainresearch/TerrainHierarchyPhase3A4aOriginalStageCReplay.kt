package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.io.File
import kotlin.math.abs

/** Replays the original ten Phase 3A.3 Stage C regions with independently re-derived pair constraints. */
object TerrainHierarchyPhase3A4aOriginalStageCReplay {
    private data class SeedPair(val seed: Long, val first: RegionId, val second: RegionId)

    private val pairs = listOf(
        SeedPair(24301L, RegionId(10, 19), RegionId(10, 18)),
        SeedPair(871107L, RegionId(17, 12), RegionId(17, 11)),
        SeedPair(285101L, RegionId(11, 17), RegionId(11, 16)),
        SeedPair(31693L, RegionId(12, 0), RegionId(12, 1)),
        SeedPair(229668L, RegionId(21, 15), RegionId(20, 15))
    )

    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4a-original-stagec-20261128")
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val regionRows = StringBuilder(
            "seed,region,role,status,regional_residual_m3_y,boundary_discrepancy_m3_y,max_conditioning_m,invalid_downstream_count,port_count,max_port_discrepancy_m3_y,shared_constraints_reproducible,full_state_deterministic,full_state_sha256,qualification_status,message\n"
        )
        val portRows = StringBuilder(
            "seed,region,crossing_id,source_region,destination_region,expected_volume_m3_y,measured_volume_m3_y,discrepancy_m3_y,shared_conditioned_elevation_m,reverse_order_shared_elevation_m,shared_elevation_reproducible,port_status\n"
        )
        val summaryRows = StringBuilder(
            "seed,regions,shared_crossings,canonical_constraint_count,reverse_constraint_count,all_regions_pass,all_full_state_deterministic,maximum_regional_residual_m3_y,maximum_port_discrepancy_m3_y,maximum_conditioning_m,qualification_status\n"
        )
        val config = HydrologyConfig()
        val regionalConfig = RegionalTerrainConfig(detail2KmPeakAmplitudeM = 12.0, detail1KmPeakAmplitudeM = 4.0)

        pairs.forEach { pair ->
            val world = WorldModelGenerator(175).generate(WorldSeed(pair.seed), config)
            val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
            val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
            val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
            val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = pair.seed)
            val requestedOrder = listOf(pair.first, pair.second)
            val reversedOrder = requestedOrder.reversed()
            val boundsById = partition.ownership.bounds.associateBy { it.id }
            require(requestedOrder.all { it in boundsById }) { "Missing original region for seed ${pair.seed}" }
            val projected = SpatialTransferProjector.project(partition)
            val pairPorts = projected.values.flatMap { it.ports }
                .filter { it.sourceRegion in requestedOrder && it.destinationRegion in requestedOrder }
                .distinctBy { it.crossingId }.sortedBy { it.crossingId }

            fun generate(order: List<RegionId>, constraints: Map<RegionId, Map<String, Double>> = emptyMap()) =
                order.associateWith { id ->
                    RegionalTerrainGenerator.generate(
                        world, boundsById.getValue(id), 16_000.0, 250, graph, partition, inventory,
                        regionalConfig, constraints[id].orEmpty()
                    )
                }

            fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
                val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
                val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
                val x0 = gx.toInt(); val y0 = gy.toInt()
                val x1 = (x0 + 1).coerceAtMost(result.width - 1)
                val y1 = (y0 + 1).coerceAtMost(result.height - 1)
                val fx = gx - x0; val fy = gy - y0
                val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
                val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
                return (a * (1.0 - fx) + b * fx) * (1.0 - fy) +
                    (c * (1.0 - fx) + d * fx) * fy
            }

            fun deriveConstraints(results: Map<RegionId, RegionalTerrainResult>): Map<RegionId, Map<String, Double>> {
                val constraints = linkedMapOf<RegionId, MutableMap<String, Double>>()
                pairPorts.forEach { port ->
                    val upstream = results[port.sourceRegion] ?: return@forEach
                    val downstream = results[port.destinationRegion] ?: return@forEach
                    val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId }
                        ?: return@forEach
                    val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId }
                        ?: return@forEach
                    fun center(result: RegionalTerrainResult, cell: Int) =
                        result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                            result.bounds.minY + (cell / result.width + .5) * result.cellSizeM
                    val upCenter = center(upstream, upPort.adjacentChildCell)
                    val downCenter = center(downstream, downPort.routingEntryChildCell)
                    val upConditioned = sample(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
                    val downConditioned = sample(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
                    val grade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
                    val resolvedConstraint = SharedBoundaryElevationResolver.resolve(
                        port.crossingId, port.xM, port.yM,
                        sample(upstream, upstream.originalElevationM, port.xM, port.yM),
                        sample(downstream, downstream.originalElevationM, port.xM, port.yM),
                        100.0, upConditioned + grade, downConditioned + grade
                    )
                    if (resolvedConstraint.withinConditioningLimit) {
                        constraints.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] =
                            resolvedConstraint.sharedConditionedM
                        constraints.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] =
                            resolvedConstraint.sharedConditionedM
                    }
                }
                return constraints.mapValues { it.value.toSortedMap() }.toSortedMap()
            }

            fun canonical(values: Map<RegionId, Map<String, Double>>) = values.toSortedMap().flatMap { (region, entries) ->
                entries.toSortedMap().map { (crossing, elevation) -> "$region|$crossing|${elevation.toBits()}" }
            }

            val preliminary = generate(requestedOrder)
            val constraints = deriveConstraints(preliminary)
            val reversePreliminary = generate(reversedOrder)
            val reverseConstraints = deriveConstraints(reversePreliminary)
            val constraintsReproducible = canonical(constraints) == canonical(reverseConstraints)
            val finalResults = generate(requestedOrder, constraints)
            val reversedResults = generate(reversedOrder, constraints)
            val hashes = requestedOrder.associateWith {
                TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(finalResults.getValue(it), pair.seed,
                    config, regionalConfig).sha256
            }
            val reverseHashes = reversedOrder.associateWith {
                TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(reversedResults.getValue(it), pair.seed,
                    config, regionalConfig).sha256
            }
            val deterministicByRegion = requestedOrder.associateWith { hashes[it] == reverseHashes[it] }

            var maxPortDiscrepancy = 0.0
            pairPorts.forEach { port ->
                val source = finalResults[port.sourceRegion]
                val expected = port.annualVolumeM3PerYear
                val measured = source?.actualBoundaryFlowByPort?.get(port.crossingId)
                val discrepancy = measured?.let { abs(it - expected) }
                if (discrepancy != null) maxPortDiscrepancy = maxOf(maxPortDiscrepancy, discrepancy)
                val forward = constraints[port.sourceRegion]?.get(port.crossingId)
                val reversed = reverseConstraints[port.sourceRegion]?.get(port.crossingId)
                val portPass = measured != null && discrepancy!! <= 1.0 && forward != null && reversed != null &&
                    forward.toBits() == reversed.toBits()
                portRows.append(listOf(pair.seed, port.sourceRegion, csv(port.crossingId), port.sourceRegion,
                    port.destinationRegion, expected, measured ?: "", discrepancy ?: "", forward ?: "", reversed ?: "",
                    forward != null && reversed != null && forward.toBits() == reversed.toBits(),
                    if (portPass) "PASS" else "UNQUALIFIED_PORT_OR_CONSTRAINT")
                    .joinToString(",") { csv(it.toString()) }).append('\n')
            }

            var maxResidual = 0.0
            var maxConditioning = 0.0
            var allRegionsPass = true
            var allDeterministic = true
            requestedOrder.forEach { region ->
                val result = finalResults.getValue(region)
                val residual = abs(result.drainage.regionalResidualM3PerYear)
                val conditioning = result.drainage.maximumConditioningM
                val portDiscrepancy = result.expectedBoundaryFlowByPort.keys.maxOfOrNull { crossing ->
                    abs((result.actualBoundaryFlowByPort[crossing] ?: Double.NaN) -
                        (result.expectedBoundaryFlowByPort[crossing] ?: Double.NaN))
                } ?: 0.0
                val invalidDownstream = result.drainage.downstream.count { it < -1 }
                val regionPass = result.status == "PASS" && residual <= 1.0 &&
                    result.boundaryVolumeDiscrepancyM3PerYear <= 1.0 && conditioning <= 100.0 + 1e-9 &&
                    invalidDownstream == 0 && portDiscrepancy <= 1.0 && constraintsReproducible &&
                    deterministicByRegion[region] == true
                allRegionsPass = allRegionsPass && regionPass
                allDeterministic = allDeterministic && deterministicByRegion[region] == true
                maxResidual = maxOf(maxResidual, residual)
                maxConditioning = maxOf(maxConditioning, conditioning)
                regionRows.append(listOf(pair.seed, region, if (region == pair.first) "FIRST" else "SECOND",
                    result.status, result.drainage.regionalResidualM3PerYear,
                    result.boundaryVolumeDiscrepancyM3PerYear, conditioning, invalidDownstream,
                    result.physicalBoundaryPorts.distinctBy { it.crossingId }.size, portDiscrepancy,
                    constraintsReproducible, deterministicByRegion[region], hashes[region],
                    if (regionPass) "PASS" else "UNQUALIFIED_STAGE_C_REGRESSION", result.message.orEmpty())
                    .joinToString(",") { csv(it.toString()) }).append('\n')
            }
            summaryRows.append(listOf(pair.seed, "${pair.first}|${pair.second}", pairPorts.size,
                constraints.values.sumOf { it.size }, reverseConstraints.values.sumOf { it.size },
                allRegionsPass, allDeterministic, maxResidual, maxPortDiscrepancy, maxConditioning,
                if (allRegionsPass) "PASS" else "UNQUALIFIED_STAGE_C_REGRESSION")
                .joinToString(",") { csv(it.toString()) }).append('\n')
        }
        File(out, "original-stagec-region-results.csv").writeText(regionRows.toString())
        File(out, "original-stagec-port-results.csv").writeText(portRows.toString())
        File(out, "original-stagec-seed-summary.csv").writeText(summaryRows.toString())
        File(out, "README.md").writeText(
            "# Original Phase 3A.3 Stage C replay\n\n" +
                "Replays the original five seed pairs (ten regions) at 16 km / 250 m with 12 m / 4 m detail amplitudes. " +
                "Shared boundary conditioning is derived from preliminary pair generation, independently re-derived in reverse order, " +
                "and final full-state hashes are compared under reversed final generation order. PASS requires regional conservation, " +
                "the 100 m conditioning cap, valid downstream references, measured ports, reproducible shared constraints, " +
                "and matching full-state fingerprints. See the CSV files for region, port, and seed-level outcomes.\n"
        )
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
