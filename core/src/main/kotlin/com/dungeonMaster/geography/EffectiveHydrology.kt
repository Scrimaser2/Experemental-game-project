package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.ConservativeHydrologyResultV1

/** Versioned accounting graph for conservative hydrology experiments. Fluxes are annual m³. */
data class EffectiveHydrologyGraphV1(
    val nodes: List<EffectiveHydrologyNode>,
    val edges: List<EffectiveFlowEdge>,
    val sources: List<HydrologicalSource>,
    val losses: List<HydrologicalLoss>,
    val terminals: Set<String>,
    val lakeEquilibria: List<LakeEquilibriumRecord> = emptyList(),
    /** Per-cell receiver state shared with the conservative solver, including internal basin routes. */
    val routingReceivers: List<Int> = emptyList(),
    /** Physical flooded-cell ownership used to validate a lake transfer's actual destination. */
    val floodedLakeByCell: Map<Int, String> = emptyMap(),
    /** Priority-Flood surface declared by the conservative router. */
    val conditionedElevationByCell: List<Double> = emptyList(),
    /** Authoritative geometric spillway transition for each logical lake node. */
    val spillwayByLakeNode: Map<String, Pair<Int, Int>> = emptyMap(),
    /** Candidate parent-basin ownership, including dry cells, used for accounting attribution. */
    val lakeOwnershipByCell: Map<Int, String> = emptyMap()
)

data class EffectiveHydrologyNode(val id: String, val kind: String, val storageChangeM3PerYear: Double = 0.0)
data class RasterCoordinate(val x: Int, val y: Int)
data class EffectiveFlowEdge(
    val id: String,
    val from: String,
    val to: String,
    val annualVolumeM3: Double,
    val type: String,
    val parentCell: Int? = null,
    val provenance: String,
    /** Trace metadata for a compressed logical transfer; never an additional active flow. */
    val parentRasterPath: List<Int> = emptyList(),
    val entryCoordinate: RasterCoordinate? = null,
    val exitCoordinate: RasterCoordinate? = null,
    val lakeSemantics: String? = null,
    val parentCatchmentId: Int? = null,
    val spatialStatus: String = "UNRECONSTRUCTED"
)
data class HydrologicalSource(val id: String, val nodeId: String, val annualVolumeM3: Double, val type: String, val physicalCellId: Int? = null)
data class HydrologicalLoss(val id: String, val nodeId: String, val annualVolumeM3: Double, val type: String)
data class EffectiveWaterBalance(val nodeId: String, val incomingM3: Double, val sourcesM3: Double,
    val outgoingM3: Double, val lossesM3: Double, val storageChangeM3: Double, val residualM3: Double)
data class EffectiveHydrologyAudit(val valid: Boolean, val issues: List<String>, val balances: List<EffectiveWaterBalance>)
data class SpatialPathAudit(
    val valid: Boolean,
    val issues: List<String>,
    val unsupportedEdgeIds: List<String>,
    val uphillOriginalTransitions: Int = 0,
    val uphillConditionedTransitions: Int = 0,
    val maximumPositiveOriginalDelta: Double = 0.0,
    val maximumPositiveConditionedDelta: Double = 0.0,
    val conditionedToleranceViolations: Int = 0
)
data class LakeEquilibriumRecord(
    val lakeNodeId: String,
    val surfaceElevationM: Double,
    val spillwayElevationM: Double,
    val overflowM3PerYear: Double,
    val spills: Boolean
)

/** Builds a conservative candidate graph from legacy topology and geometry, preserving the legacy result. */
internal object EffectiveHydrologyGraphBuilder {
    /** Builds edges and physical source ownership from the newly solved lake fractions and cascade. */
    fun fromConservative(world: GeneratedWorld, resolved: ConservativeHydrologyResultV1): EffectiveHydrologyGraphV1 {
        val topology = ConservativeEffectiveHydrologyTopologyPreparation.prepare(world, resolved)
        val flow = EffectiveHydrologyFlowPropagation.propagate(
            topology.nodes, topology.edges, topology.sources, topology.losses, EffectiveHydrologyFlowPolicy.CONSERVATIVE,
            "Conservative effective graph contains a cycle",
            resolved.lakes.mapKeys { (lakeId, _) -> topology.lakeNodeById.getValue(lakeId) }
                .mapValues { (_, lake) -> lake.overflowM3PerYear }
        )
        val spatialEdges = ConservativeSpatialPathReconstruction.reconstruct(
            flow.edges, topology.routingReceivers, topology.floodedLakeAt, topology.lakeIdByNodeId,
            topology.cascadeById.mapValues { (_, lake) -> lake.spillCell to lake.outletCell },
            world.hydrology.watershedIds, world.size, world.size * world.size
        )
        val floodedLakeByCell = buildMap<Int, String> {
            for (cell in topology.floodedLakeAt.indices) {
                val lakeId = topology.floodedLakeAt[cell]
                if (lakeId >= 0) put(cell, topology.lakeNodeById.getValue(lakeId))
            }
        }
        return EffectiveHydrologyGraphV1(flow.nodes, spatialEdges, topology.sources, topology.losses, topology.terminals,
            topology.lakeEquilibria, topology.routingReceivers.toList(), floodedLakeByCell,
            resolved.conditionedSurface.map { it.toDouble() },
            resolved.cascadeNodes.associate { topology.lakeNodeById.getValue(it.id) to (it.spillCell to it.outletCell) },
            resolved.lakeOwnerByCell.mapValues { (_, lakeId) -> topology.lakeNodeById.getValue(lakeId) })
    }

    fun fromLegacy(world: GeneratedWorld): EffectiveHydrologyGraphV1 {
        val topology = LegacyEffectiveHydrologyTopologyPreparation.prepare(world)
        val flow = EffectiveHydrologyFlowPropagation.propagate(
            topology.nodes, topology.edges, topology.sources, topology.losses, EffectiveHydrologyFlowPolicy.LEGACY,
            "Effective hydrology cascade contains a cycle"
        )
        val floodedLakeByCell = buildMap<Int, String> {
            for (cell in topology.lakeAt.indices) {
                val lakeIndex = topology.lakeAt[cell]
                if (lakeIndex >= 0) put(cell, "lake-node:${topology.lakeNodeIds[lakeIndex]}")
            }
        }
        val lakeOwnershipByCell = topology.lakeAt.indices.filter { topology.lakeAt[it] >= 0 }
            .associate { cell -> cell to "lake-node:${topology.lakeNodeIds[topology.lakeAt[cell]]}" }
        return EffectiveHydrologyGraphV1(flow.nodes, flow.edges, topology.sources, topology.losses, topology.terminals,
            topology.lakeEquilibria, floodedLakeByCell = floodedLakeByCell, lakeOwnershipByCell = lakeOwnershipByCell)
    }
}

/** Independently derives node and global residuals from graph records, never solver residual fields. */
object EffectiveHydrologyValidator {
    /** HydrologyResolver's declared flat-conditioning increment, in normalized elevation units. */
    // Includes one Float ULP at typical normalized elevation values above FLAT_EPSILON.
    const val FLAT_ROUTING_TOLERANCE = 1.1e-5
    /** Verifies trace metadata against parent D8. Logical edge volumes remain the active accounting representation. */
    internal fun validateSpatialPaths(graph: EffectiveHydrologyGraphV1, world: GeneratedWorld): SpatialPathAudit =
        EffectiveHydrologySpatialPathAuditor.audit(graph, world)

    fun validate(graph: EffectiveHydrologyGraphV1, absoluteToleranceM3: Double = 1.0): EffectiveHydrologyAudit =
        EffectiveHydrologyGraphAuditor.validate(graph, absoluteToleranceM3)

    /** Checks emitted source ownership against precipitation independently derived from terrain and climate fields. */
    internal fun validateAgainstWorld(
        graph: EffectiveHydrologyGraphV1,
        world: GeneratedWorld,
        absoluteToleranceM3: Double = 1.0
    ): EffectiveHydrologyAudit = EffectiveHydrologyWorldSourceAuditor.validate(graph, world, absoluteToleranceM3)

}
