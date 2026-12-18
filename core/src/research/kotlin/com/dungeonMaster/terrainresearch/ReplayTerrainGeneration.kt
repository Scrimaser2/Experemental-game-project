package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeCascadeTransfer
import com.dungeonMaster.geography.RegionalLakeSpillwayImport
import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.RegionalTerrainGenerationRequest
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.geography.SharedBoundaryElevationResolver
import com.dungeonMaster.geography.SpatialBoundaryPort

/** The three deterministic support-region orders used by the replay. */
internal data class ReplayRegionOrders(
    val normal: List<RegionId>,
    val reverse: List<RegionId>,
    val randomized: List<RegionId>
)

/** Immutable products of the per-transfer generation passes. */
internal data class ReplayGenerationOutcome(
    val constraintMap: Map<RegionId, Map<String, Double>>,
    val sharedBoundaryConstraintsReproducible: Boolean,
    val results: Map<RegionId, RegionalTerrainResult>,
    val reverseRouteHashes: Map<RegionId, TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint>,
    val randomizedRouteHashes: Map<RegionId, TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint>,
    val isolatedRouteHashes: Map<RegionId, TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint>,
    val generatedRegionInstances: Int
)

/**
 * Per-transfer regional generation.
 *
 * Generation order, shared-boundary constraint derivation and the isolated/reversed/randomized
 * fingerprint passes are preserved verbatim; only the surrounding ownership moved.
 */
internal class ReplayTerrainGeneration(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val orders: ReplayRegionOrders,
    private val crossingPorts: List<SpatialBoundaryPort>,
    private val spillwayImportsByRegion: Map<RegionId, List<RegionalLakeSpillwayImport>>,
    private val measuredLakeCascades: List<RegionalLakeCascadeTransfer>,
    private val regionalConfig: RegionalTerrainConfig,
    private val artifacts: ReplayArtifacts
) {
    private var generatedRegionInstances = 0
    private val generationCountByRegion = mutableMapOf<RegionId, Int>()

    fun run(): ReplayGenerationOutcome {
        var preliminaryResults = generateInOrder(orders.normal)
        val constraintMap = deriveSharedConstraints(preliminaryResults)
        preliminaryResults = emptyMap()
        var independentPreliminaryResults = generateInOrder(orders.reverse)
        val independentlyDerivedConstraints = deriveSharedConstraints(independentPreliminaryResults)
        independentPreliminaryResults = emptyMap()
        val reproducible = canonicalConstraints(constraintMap) ==
            canonicalConstraints(independentlyDerivedConstraints)
        recordSharedBoundaryConstraints(constraintMap, independentlyDerivedConstraints)
        val results = generateInOrder(orders.normal, constraintMap)
        return ReplayGenerationOutcome(
            constraintMap = constraintMap,
            sharedBoundaryConstraintsReproducible = reproducible,
            results = results,
            reverseRouteHashes = fingerprintInOrder(orders.reverse, constraintMap),
            randomizedRouteHashes = fingerprintInOrder(orders.randomized, constraintMap),
            isolatedRouteHashes = fingerprintInOrder(orders.normal, constraintMap),
            generatedRegionInstances = generatedRegionInstances
        )
    }

    private fun generateInOrder(
        order: List<RegionId>,
        constraints: Map<RegionId, Map<String, Double>> = emptyMap()
    ): Map<RegionId, RegionalTerrainResult> = buildMap {
        order.forEach { region ->
            val bounds = seedContext.partition.ownership.bounds.single { it.id == region }
            val started = System.nanoTime()
            put(
                region,
                RegionalTerrainGenerator.generate(
                    RegionalTerrainGenerationRequest(
                        seedContext.world, bounds, 16_000.0, 250, seedContext.graph, seedContext.partition,
                        seedContext.inventory, regionalConfig, constraints[region].orEmpty(),
                        spillwayImportsByRegion[region].orEmpty(), measuredLakeCascades
                    )
                )
            )
            generatedRegionInstances++
            val generationNumber = generationCountByRegion.merge(region, 1, Int::plus)!!
            artifacts.phasePerformanceRows.add(
                listOf(
                    seedContext.seed, transferId, "regional_terrain_generation",
                    if (generationNumber == 1) "first_generation" else "repeat_generation_no_cache_claim",
                    (System.nanoTime() - started) / 1e6, 1, 1, if (generationNumber > 1) 1 else 0,
                    Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(), "COMPLETED"
                ).joinToString(",")
            )
        }
    }

    private fun sampleAt(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
        val gx = ((x - result.bounds.minX) / result.cellSizeM - .5).coerceIn(0.0, result.width - 1.0)
        val gy = ((y - result.bounds.minY) / result.cellSizeM - .5).coerceIn(0.0, result.height - 1.0)
        val x0 = gx.toInt(); val y0 = gy.toInt()
        val x1 = (x0 + 1).coerceAtMost(result.width - 1); val y1 = (y0 + 1).coerceAtMost(result.height - 1)
        val fx = gx - x0; val fy = gy - y0
        val a = values[y0 * result.width + x0]; val b = values[y0 * result.width + x1]
        val c = values[y1 * result.width + x0]; val d = values[y1 * result.width + x1]
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
    }

    private fun deriveSharedConstraints(inputs: Map<RegionId, RegionalTerrainResult>): Map<RegionId, Map<String, Double>> {
        val constraints = linkedMapOf<RegionId, MutableMap<String, Double>>()
        crossingPorts.forEach { port ->
            val upstream = inputs[port.sourceRegion] ?: return@forEach
            val downstream = inputs[port.destinationRegion] ?: return@forEach
            val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
            val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return@forEach
            fun cellCenter(result: RegionalTerrainResult, cell: Int): Pair<Double, Double> =
                result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
                    result.bounds.minY + (cell / result.width + .5) * result.cellSizeM
            val upCenter = cellCenter(upstream, upPort.adjacentChildCell)
            val downCenter = cellCenter(downstream, downPort.routingEntryChildCell)
            val upConditioned = sampleAt(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
            val downConditioned = sampleAt(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
            // Keep a deterministic head drop from the shared surface into the downstream port cell.
            val grade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
            val shared = SharedBoundaryElevationResolver.resolve(port.crossingId, port.xM, port.yM,
                sampleAt(upstream, upstream.originalElevationM, port.xM, port.yM),
                sampleAt(downstream, downstream.originalElevationM, port.xM, port.yM), 100.0,
                upConditioned + grade, downConditioned + grade)
            if (shared.withinConditioningLimit) {
                constraints.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
                constraints.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = shared.sharedConditionedM
            }
        }
        return constraints.mapValues { it.value.toMap() }
    }

    private fun canonicalConstraints(values: Map<RegionId, Map<String, Double>>) =
        values.toSortedMap().flatMap { (region, constraints) ->
            constraints.toSortedMap().map { (crossingId, elevation) -> "$region|$crossingId|${elevation.toBits()}" }
        }

    private fun recordSharedBoundaryConstraints(
        constraintMap: Map<RegionId, Map<String, Double>>,
        independentlyDerivedConstraints: Map<RegionId, Map<String, Double>>
    ) {
        crossingPorts.forEach { port ->
            val expected = constraintMap[port.sourceRegion]?.get(port.crossingId)
            val actual = independentlyDerivedConstraints[port.sourceRegion]?.get(port.crossingId)
            val delta = if (expected == null && actual == null) 0.0 else
                kotlin.math.abs((expected ?: Double.NaN) - (actual ?: Double.NaN))
            artifacts.sharedBoundaryConstraintRows += listOf(
                seedContext.seed, transferId, port.crossingId,
                port.sourceRegion, port.destinationRegion, expected ?: "", actual ?: "", delta,
                expected?.toBits() == actual?.toBits()
            ).joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun fingerprintInOrder(
        order: List<RegionId>,
        constraintMap: Map<RegionId, Map<String, Double>>
    ): Map<RegionId, TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint> = buildMap {
        order.forEach { region ->
            val singleResult = generateInOrder(listOf(region), constraintMap).getValue(region)
            put(region, TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(
                singleResult, seedContext.seed, seedContext.hydrologyConfig, regionalConfig))
        }
    }
}
