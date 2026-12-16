package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

internal data class Phase3A2Options(
    val out: File,
    val cellSizeM: Int,
    val regionSizeM: Double,
    val seeds: List<Long>,
    val includeLakeRegions: Boolean,
    val detail2KmAmplitudeM: Double,
    val detail1KmAmplitudeM: Double
) {
    val regionalConfig: RegionalTerrainConfig
        get() = RegionalTerrainConfig(detail2KmPeakAmplitudeM = detail2KmAmplitudeM, detail1KmPeakAmplitudeM = detail1KmAmplitudeM)
}

internal class StitchState {
    var firstForStitch: RegionalTerrainResult? = null
    var firstTributaryCells: Set<Int> = emptySet()
    var firstRiverThreshold: Double = 0.0
}

internal class RegionSelection(val regions: List<OwnedRegionBounds>, val adjacent: OwnedRegionBounds?)

/** One-seed replay: a global conservative solution is constructed once and reused for all regions. */
internal class Phase3A2SeedReplay(
    val seed: Long,
    val out: File,
    val options: Phase3A2Options,
    val outputs: Phase3A2Outputs
) {
    val cellSizeM = options.cellSizeM
    val regionSizeM = options.regionSizeM
    val regionalConfig = options.regionalConfig
    val stitch = StitchState()
    lateinit var world: GeneratedWorld
    lateinit var graph: EffectiveHydrologyGraphV1
    lateinit var partition: RegionalPartitionResult
    lateinit var inventory: List<PhysicalCellInventory>

    val firstRiverThreshold: Double
        get() = world.hydrology.riverThreshold / 10.0

    fun run() {
        val config = HydrologyConfig()
        world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        partition = ConservativeRegionPartitioner.partition(graph, inventory, regionSizeM, seed = seed)
        val lakeContext = LakeRegionContext.from(graph, partition)
        appendRegionScopeRows(lakeContext)
        val selection = selectRegions(lakeContext) ?: return
        stitch.firstRiverThreshold = firstRiverThreshold
        val preliminary = selection.regions.associate { candidate ->
            candidate.id to RegionalTerrainGenerator.generate(
                RegionalTerrainGenerationRequest(world, candidate, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig)
            )
        }
        val sharedByRegion = deriveSharedConstraints(preliminary)
        for (chosen in selection.regions) {
            ChosenRegionEvidence(this, chosen, sharedByRegion[chosen.id].orEmpty().toMap()).run()
        }
    }

    private class LakeRegionContext(val lakeRegions: Set<RegionId>, val routeIntoLakeRegions: Set<RegionId>) {
        companion object {
            fun from(graph: EffectiveHydrologyGraphV1, partition: RegionalPartitionResult): LakeRegionContext {
                val parentReceivers = graph.routingReceivers
                val lakeCells = graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys
                val lakeRegions = (graph.floodedLakeByCell.keys + graph.lakeOwnershipByCell.keys)
                    .map { partition.ownership.owner(it) }.toSet()
                val routeIntoLakeRegions = parentReceivers.indices.asSequence().filter { parent -> parentReceivers[parent] in lakeCells }
                    .map { partition.ownership.owner(it) }.toSet()
                return LakeRegionContext(lakeRegions, routeIntoLakeRegions)
            }
        }
    }

    private fun appendRegionScopeRows(lakeContext: LakeRegionContext) {
        partition.ownership.bounds.forEach { candidate ->
            val outgoingCount = partition.physicalTransfers.count { it.fromRegion == candidate.id }
            val transitCount = partition.physicalTransfers.count { candidate.id in it.intermediateRegions }
            outputs.regionScope.append("$seed,\"${candidate.id}\",${candidate.id in lakeContext.lakeRegions},${candidate.id in lakeContext.routeIntoLakeRegions},$outgoingCount,$transitCount\n")
        }
    }

    private fun selectRegions(lakeContext: LakeRegionContext): RegionSelection? {
        val candidates = partition.ownership.bounds.filter { region ->
            options.includeLakeRegions || region.id !in lakeContext.lakeRegions && region.id !in lakeContext.routeIntoLakeRegions
        }
        val regionsWithOutlet = candidates.filter { candidate ->
            partition.physicalTransfers.any { it.fromRegion == candidate.id }
        }.sortedByDescending { candidate ->
            partition.physicalTransfers.filter { it.fromRegion == candidate.id }.sumOf { it.annualVolumeM3 }
        }
        val region = regionsWithOutlet.firstOrNull()
        if (region == null) {
            outputs.failures.append("$seed,,UNSUPPORTED_NO_OUTLET,\"no eligible region with a physical outgoing boundary\",UNSUPPORTED\n")
            outputs.reports += "seed $seed: no eligible region with a physical outgoing boundary"
            return null
        }
        val adjacent = candidates.firstOrNull { candidate ->
            kotlin.math.abs(candidate.id.x - region.id.x) + kotlin.math.abs(candidate.id.y - region.id.y) == 1 &&
                partition.physicalTransfers.any {
                    (it.fromRegion == region.id && it.toRegion == candidate.id) ||
                        (it.fromRegion == candidate.id && it.toRegion == region.id)
                }
        }
        if (adjacent == null) outputs.failures.append("$seed,\"${region.id}\",ADJACENT_PAIR_UNAVAILABLE,no adjacent eligible region,UNSUPPORTED\n")
        return RegionSelection(listOf(region) + listOfNotNull(adjacent), adjacent)
    }

    private fun deriveSharedConstraints(preliminary: Map<RegionId, RegionalTerrainResult>): Map<RegionId, Map<String, Double>> {
        val sharedByRegion = linkedMapOf<RegionId, MutableMap<String, Double>>()
        preliminary.values.flatMap { it.spatialFlowContract?.ports.orEmpty() }.distinctBy { it.crossingId }
            .sortedBy { it.crossingId }.forEach { port ->
                applySharedPortConstraint(port, preliminary, sharedByRegion)
            }
        return sharedByRegion
    }

    private fun applySharedPortConstraint(
        port: SpatialBoundaryPort,
        preliminary: Map<RegionId, RegionalTerrainResult>,
        sharedByRegion: MutableMap<RegionId, MutableMap<String, Double>>
    ) {
        val upstream = preliminary[port.sourceRegion] ?: return
        val downstream = preliminary[port.destinationRegion] ?: return
        val upPort = upstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return
        val downPort = downstream.physicalBoundaryPorts.firstOrNull { it.crossingId == port.crossingId } ?: return
        val upCenter = portCenter(upstream, upPort.adjacentChildCell)
        val downCenter = portCenter(downstream, downPort.routingEntryChildCell)
        val upConditioned = sampleForConstraint(upstream, upstream.conditionedElevationM, upCenter.first, upCenter.second)
        val downConditioned = sampleForConstraint(downstream, downstream.conditionedElevationM, downCenter.first, downCenter.second)
        val grade = minOf(.25, ((upConditioned - downConditioned) / 2.0).coerceAtLeast(0.0))
        val constraint = SharedBoundaryElevationResolver.resolve(
            port.crossingId, port.xM, port.yM,
            sampleForConstraint(upstream, upstream.originalElevationM, port.xM, port.yM),
            sampleForConstraint(downstream, downstream.originalElevationM, port.xM, port.yM), 100.0,
            upConditioned + grade, downConditioned + grade
        )
        if (constraint.withinConditioningLimit) {
            sharedByRegion.getOrPut(port.sourceRegion) { linkedMapOf() }[port.crossingId] = constraint.sharedConditionedM
            sharedByRegion.getOrPut(port.destinationRegion) { linkedMapOf() }[port.crossingId] = constraint.sharedConditionedM
        }
    }

    private fun portCenter(result: RegionalTerrainResult, cell: Int): Pair<Double, Double> =
        result.bounds.minX + (cell % result.width + .5) * result.cellSizeM to
            result.bounds.minY + (cell / result.width + .5) * result.cellSizeM

    private fun sampleForConstraint(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double {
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
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
    }

    internal fun sample(result: RegionalTerrainResult, values: DoubleArray, x: Double, y: Double): Double =
        sampleForConstraint(result, values, x, y)
}
