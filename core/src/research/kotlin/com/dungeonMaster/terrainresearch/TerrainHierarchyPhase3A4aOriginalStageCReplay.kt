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

    private class Outputs {
        val regionRows = StringBuilder(
            "seed,region,role,status,regional_residual_m3_y,boundary_discrepancy_m3_y,max_conditioning_m,invalid_downstream_count,port_count,max_port_discrepancy_m3_y,shared_constraints_reproducible,full_state_deterministic,full_state_sha256,qualification_status,message\n"
        )
        val portRows = StringBuilder(
            "seed,region,crossing_id,source_region,destination_region,expected_volume_m3_y,measured_volume_m3_y,discrepancy_m3_y,shared_conditioned_elevation_m,reverse_order_shared_elevation_m,shared_elevation_reproducible,port_status\n"
        )
        val summaryRows = StringBuilder(
            "seed,regions,shared_crossings,canonical_constraint_count,reverse_constraint_count,all_regions_pass,all_full_state_deterministic,maximum_regional_residual_m3_y,maximum_port_discrepancy_m3_y,maximum_conditioning_m,qualification_status\n"
        )
    }

    @JvmStatic fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4a-original-stagec-20261128")
        require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
        out.mkdirs()
        val outputs = Outputs()
        val config = HydrologyConfig()
        val regionalConfig = RegionalTerrainConfig(detail2KmPeakAmplitudeM = 12.0, detail1KmPeakAmplitudeM = 4.0)
        pairs.forEach { pair -> PairReplay(pair, outputs, config, regionalConfig).run() }
        writeOutputs(out, outputs)
    }

    private fun writeOutputs(out: File, outputs: Outputs) {
        File(out, "original-stagec-region-results.csv").writeText(outputs.regionRows.toString())
        File(out, "original-stagec-port-results.csv").writeText(outputs.portRows.toString())
        File(out, "original-stagec-seed-summary.csv").writeText(outputs.summaryRows.toString())
        File(out, "README.md").writeText(
            "# Original Phase 3A.3 Stage C replay\n\n" +
                "Replays the original five seed pairs (ten regions) at 16 km / 250 m with 12 m / 4 m detail amplitudes. " +
                "Shared boundary conditioning is derived from preliminary pair generation, independently re-derived in reverse order, " +
                "and final full-state hashes are compared under reversed final generation order. PASS requires regional conservation, " +
                "the 100 m conditioning cap, valid downstream references, measured ports, reproducible shared constraints, " +
                "and matching full-state fingerprints. See the CSV files for region, port, and seed-level outcomes.\n"
        )
    }

    /** One seed pair: preliminary generation derives shared constraints, which are then re-derived in reverse order and applied. */
    private class PairReplay(
        private val pair: SeedPair,
        private val outputs: Outputs,
        private val config: HydrologyConfig,
        private val regionalConfig: RegionalTerrainConfig
    ) {
        private val world = WorldModelGenerator(175).generate(WorldSeed(pair.seed), config)
        private val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        private val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        private val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        private val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = pair.seed)
        private val requestedOrder = listOf(pair.first, pair.second)
        private val reversedOrder = requestedOrder.reversed()
        private val boundsById = partition.ownership.bounds.associateBy { it.id }
        private val projected = SpatialTransferProjector.project(partition)
        private val pairPorts = projected.values.flatMap { it.ports }
            .filter { it.sourceRegion in requestedOrder && it.destinationRegion in requestedOrder }
            .distinctBy { it.crossingId }.sortedBy { it.crossingId }

        fun run() {
            require(requestedOrder.all { it in boundsById }) { "Missing original region for seed ${pair.seed}" }
            val preliminary = generate(requestedOrder)
            val constraints = deriveConstraints(preliminary)
            val reversePreliminary = generate(reversedOrder)
            val reverseConstraints = deriveConstraints(reversePreliminary)
            val constraintsReproducible = canonical(constraints) == canonical(reverseConstraints)
            val finalResults = generate(requestedOrder, constraints)
            val reversedResults = generate(reversedOrder, constraints)
            val deterministicByRegion = requestedOrder.associateWith { region ->
                regionalHash(finalResults, region) == regionalHash(reversedResults, region)
            }
            val hashes = requestedOrder.associateWith { regionalHash(finalResults, it) }
            val maxPortDiscrepancy = appendPortRows(finalResults, constraints, reverseConstraints)
            appendRegionAndSummaryRows(finalResults, constraints, reverseConstraints, constraintsReproducible, deterministicByRegion, hashes, maxPortDiscrepancy)
        }

        private fun regionalHash(results: Map<RegionId, RegionalTerrainResult>, region: RegionId): String =
            TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(results.getValue(region), pair.seed, config, regionalConfig).sha256

        private fun generate(order: List<RegionId>, constraints: Map<RegionId, Map<String, Double>> = emptyMap()) =
            order.associateWith { id ->
                RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, boundsById.getValue(id), 16_000.0, 250, graph, partition, inventory, regionalConfig, constraints[id].orEmpty()))
            }

        private fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
            val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
            val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
            val x0 = gx.toInt()
            val y0 = gy.toInt()
            val x1 = (x0 + 1).coerceAtMost(result.width - 1)
            val y1 = (y0 + 1).coerceAtMost(result.height - 1)
            val fx = gx - x0
            val fy = gy - y0
            val a = values[y0 * result.width + x0]
            val b = values[y0 * result.width + x1]
            val c = values[y1 * result.width + x0]
            val d = values[y1 * result.width + x1]
            return (a * (1.0 - fx) + b * fx) * (1.0 - fy) +
                (c * (1.0 - fx) + d * fx) * fy
        }

        private fun deriveConstraints(results: Map<RegionId, RegionalTerrainResult>): Map<RegionId, Map<String, Double>> {
            val constraints = linkedMapOf<RegionId, MutableMap<String, Double>>()
            pairPorts.forEach { port -> applyPortConstraint(port, results, constraints) }
            return constraints.mapValues { it.value.toSortedMap() }.toSortedMap()
        }

        private fun applyPortConstraint(
            port: SpatialBoundaryPort,
            results: Map<RegionId, RegionalTerrainResult>,
            constraints: MutableMap<RegionId, MutableMap<String, Double>>
        ) {
            val upstream = results[port.sourceRegion] ?: return
            val downstream = results[port.destinationRegion] ?: return
            val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return
            val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return
            val upCenter = cellCenter(upstream, upPort.adjacentChildCell)
            val downCenter = cellCenter(downstream, downPort.routingEntryChildCell)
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
                constraints.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = resolvedConstraint.sharedConditionedM
                constraints.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = resolvedConstraint.sharedConditionedM
            }
        }

        private fun cellCenter(result: RegionalTerrainResult, cell: Int) =
            result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                result.bounds.minY + (cell / result.width + .5) * result.cellSizeM

        private fun canonical(values: Map<RegionId, Map<String, Double>>) = values.toSortedMap().flatMap { (region, entries) ->
            entries.toSortedMap().map { (crossing, elevation) -> "$region|$crossing|${elevation.toBits()}" }
        }

        private fun appendPortRows(
            finalResults: Map<RegionId, RegionalTerrainResult>,
            constraints: Map<RegionId, Map<String, Double>>,
            reverseConstraints: Map<RegionId, Map<String, Double>>
        ): Double {
            var maxPortDiscrepancy = 0.0
            pairPorts.forEach { port ->
                val source = finalResults[port.sourceRegion]
                val expected = port.annualVolumeM3PerYear
                val measured = source?.actualBoundaryFlowByPort?.get(port.crossingId)
                val discrepancy = measured?.let { abs(it - expected) }
                if (discrepancy != null) maxPortDiscrepancy = maxOf(maxPortDiscrepancy, discrepancy)
                val forward = constraints[port.sourceRegion]?.get(port.crossingId)
                val reversed = reverseConstraints[port.sourceRegion]?.get(port.crossingId)
                val sharedReproducible = forward != null && reversed != null && forward.toBits() == reversed.toBits()
                val portPass = measured != null && discrepancy!! <= 1.0 && sharedReproducible
                outputs.portRows.append(
                    listOf(
                        pair.seed, port.sourceRegion, csv(port.crossingId), port.sourceRegion,
                        port.destinationRegion, expected, measured ?: "", discrepancy ?: "", forward ?: "", reversed ?: "",
                        sharedReproducible, if (portPass) "PASS" else "UNQUALIFIED_PORT_OR_CONSTRAINT"
                    ).joinToString(",") { csv(it.toString()) }
                ).append('\n')
            }
            return maxPortDiscrepancy
        }

        private fun appendRegionAndSummaryRows(
            finalResults: Map<RegionId, RegionalTerrainResult>,
            constraints: Map<RegionId, Map<String, Double>>,
            reverseConstraints: Map<RegionId, Map<String, Double>>,
            constraintsReproducible: Boolean,
            deterministicByRegion: Map<RegionId, Boolean>,
            hashes: Map<RegionId, String>,
            maxPortDiscrepancy: Double
        ) {
            val aggregate = RegionAggregate()
            requestedOrder.forEach { region ->
                aggregate.record(appendRegionRow(finalResults.getValue(region), region, constraintsReproducible, deterministicByRegion, hashes))
            }
            outputs.summaryRows.append(
                listOf(
                    pair.seed, "${pair.first}|${pair.second}", pairPorts.size,
                    constraints.values.sumOf { it.size }, reverseConstraints.values.sumOf { it.size },
                    aggregate.allRegionsPass, aggregate.allDeterministic, aggregate.maxResidual, maxPortDiscrepancy, aggregate.maxConditioning,
                    if (aggregate.allRegionsPass) "PASS" else "UNQUALIFIED_STAGE_C_REGRESSION"
                ).joinToString(",") { csv(it.toString()) }
            ).append('\n')
        }

        private class RegionAggregate {
            var maxResidual = 0.0
            var maxConditioning = 0.0
            var allRegionsPass = true
            var allDeterministic = true

            fun record(row: RegionRow) {
                allRegionsPass = allRegionsPass && row.regionPass
                allDeterministic = allDeterministic && row.deterministic
                maxResidual = maxOf(maxResidual, row.residual)
                maxConditioning = maxOf(maxConditioning, row.conditioning)
            }
        }

        private class RegionRow(val regionPass: Boolean, val deterministic: Boolean, val residual: Double, val conditioning: Double)

        private fun appendRegionRow(
            result: RegionalTerrainResult,
            region: RegionId,
            constraintsReproducible: Boolean,
            deterministicByRegion: Map<RegionId, Boolean>,
            hashes: Map<RegionId, String>
        ): RegionRow {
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
            outputs.regionRows.append(
                listOf(
                    pair.seed, region, if (region == pair.first) "FIRST" else "SECOND",
                    result.status, result.drainage.regionalResidualM3PerYear,
                    result.boundaryVolumeDiscrepancyM3PerYear, conditioning, invalidDownstream,
                    result.physicalBoundaryPorts.distinctBy { it.crossingId }.size, portDiscrepancy,
                    constraintsReproducible, deterministicByRegion[region], hashes[region],
                    if (regionPass) "PASS" else "UNQUALIFIED_STAGE_C_REGRESSION", result.message.orEmpty()
                ).joinToString(",") { csv(it.toString()) }
            ).append('\n')
            return RegionRow(regionPass, deterministicByRegion[region] == true, residual, conditioning)
        }
    }

    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
