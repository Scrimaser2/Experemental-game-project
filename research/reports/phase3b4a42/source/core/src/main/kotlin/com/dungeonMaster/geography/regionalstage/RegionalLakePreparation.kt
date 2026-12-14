package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.geography.AuthoritativeLakeParentFraction
import com.dungeonMaster.geography.OwnedRegionBounds
import com.dungeonMaster.geography.PhysicalCellInventory
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionOwnership
import com.dungeonMaster.geography.RegionalGenerationMetrics
import com.dungeonMaster.geography.RegionalLakeFootprintFragment
import com.dungeonMaster.geography.RegionalLakeFootprintRefiner
import com.dungeonMaster.geography.RegionalPartitionResult
import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.HierarchyPhase3A
import com.dungeonMaster.spatial.*

/** Geometry needed by the later shoreline stages, built without allocating the fine grid for lake-free regions. */
internal data class RegionalPreparedLakeGeometry(
    val footprints: Map<String, RegionalLakeFootprintFragment>,
    val surfaceElevationByLake: Map<String, Double>,
    val refinement: Int,
    val fineCellSizeM: Double,
    val fineWidth: Int,
    val fineHeight: Int,
    val sampledTerrainM: DoubleArray
)

internal data class RegionalLakeGeometryPreparationInput(
    val world: GeneratedWorld,
    val bounds: OwnedRegionBounds,
    val width: Int,
    val height: Int,
    val cellSizeM: Int,
    val parentSpacingM: Double,
    val physicalInventory: List<PhysicalCellInventory>,
    val graph: EffectiveHydrologyGraphV1,
    val partition: RegionalPartitionResult,
    val config: RegionalTerrainConfig
)

internal fun interface RegionalLakeTerrainSampler {
    fun sample(world: GeneratedWorld, x: Double, y: Double, config: RegionalTerrainConfig): Double
}

private object ProductionRegionalLakeTerrainSampler : RegionalLakeTerrainSampler {
    override fun sample(world: GeneratedWorld, x: Double, y: Double, config: RegionalTerrainConfig): Double =
        HierarchyPhase3A.sampleTerrain(
            world, x, y, config.detail2KmPeakAmplitudeM, config.detail1KmPeakAmplitudeM
        )
}

/** Owns authoritative-inventory projection and its fine terrain overlay. */
internal class RegionalLakeGeometryPreparation(
    private val terrainSampler: RegionalLakeTerrainSampler = ProductionRegionalLakeTerrainSampler
) {
    fun prepare(input: RegionalLakeGeometryPreparationInput, metrics: RegionalGenerationMetrics?): RegionalPreparedLakeGeometry {
        val footprintStarted = metrics?.let { System.nanoTime() }
        val footprints = RegionalLakeFootprintRefiner.refine(
            input.physicalInventory.asSequence()
                .filter { it.lakeId != null && it.floodedFraction > 0.0 && it.physicalAreaM2 > 0.0 }
                .map { item ->
                    val x = item.cell % input.world.size * input.parentSpacingM
                    val y = item.cell / input.world.size * input.parentSpacingM
                    AuthoritativeLakeParentFraction(
                        item.lakeId!!, item.cell, item.floodedFraction,
                        item.physicalAreaM2, x, y, input.partition.ownership.owner(item.cell)
                    )
                }.toList(), input.bounds, input.width, input.height, input.cellSizeM
        )
        footprintStarted?.let { metrics?.record("lake_footprint_allocation", System.nanoTime() - it) }
        val surfaces = input.graph.lakeEquilibria
            .associate { it.lakeNodeId.removePrefix("lake-node:") to it.surfaceElevationM }
        val refinement = 4
        val fineCellSizeM = input.cellSizeM.toDouble() / refinement
        val fineWidth = input.width * refinement
        val fineHeight = input.height * refinement
        val overlayStarted = metrics?.let { System.nanoTime() }
        val sampledTerrain = if (footprints.isEmpty()) DoubleArray(0)
        else DoubleArray(fineWidth * fineHeight)
        for (child in sampledTerrain.indices) {
            val x = child % fineWidth
            val y = child / fineWidth
            val wx = input.bounds.minX + (x + .5) * fineCellSizeM
            val wy = input.bounds.minY + (y + .5) * fineCellSizeM
            sampledTerrain[child] = terrainSampler.sample(input.world, wx, wy, input.config)
        }
        overlayStarted?.let { metrics?.record("lake_overlay_generation", System.nanoTime() - it) }
        return RegionalPreparedLakeGeometry(
            footprints, surfaces, refinement, fineCellSizeM, fineWidth, fineHeight, sampledTerrain
        )
    }
}

/** Parent-to-child terminal identities; a collision is returned before any terminal is registered. */
internal data class RegionalLakeTerminalPreparation(
    val lakeIdByTerminalChild: Map<Int, String>,
    val collisionMessage: String? = null
)

/** Preserves authoritative lake identity and the early unsupported-geometry failure boundary. */
internal class RegionalLakeTerminalPreparationStage {
    fun prepare(
        floodedLakeByCell: Map<Int, String>,
        ownership: RegionOwnership,
        region: RegionId,
        childForParent: (Int) -> Int,
        terminals: MutableSet<Int>
    ): RegionalLakeTerminalPreparation {
        val lakeIdByTerminalChild = linkedMapOf<Int, String>()
        for ((parentCell, lakeNodeId) in floodedLakeByCell.toSortedMap()) {
            if (parentCell !in ownership.byCell.indices || ownership.owner(parentCell) != region) continue
            val child = childForParent(parentCell)
            val lakeId = lakeNodeId.removePrefix("lake-node:")
            val previous = lakeIdByTerminalChild.putIfAbsent(child, lakeId)
            if (previous != null && previous != lakeId) {
                return RegionalLakeTerminalPreparation(
                    lakeIdByTerminalChild,
                    "Distinct logical lakes $previous and $lakeId map to one coarse child cell $child"
                )
            }
        }
        terminals += lakeIdByTerminalChild.keys
        return RegionalLakeTerminalPreparation(lakeIdByTerminalChild)
    }
}
