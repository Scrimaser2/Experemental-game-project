package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.EffectiveHydrologyGraphIdentity
import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.RegionalConstrainedPathSearch
import com.dungeonMaster.geography.RegionalTerrainGenerationRequest
import com.dungeonMaster.geography.RegionalTerrainResult

/** Builds 250 m L1 terrain and conservative land-water inputs from one authoritative L0 solution. */
object RegionalTerrainGenerator {
    /**
     * Coordinates the established interleaved regional stages in source order: preparation,
     * lake/destination assembly, routing embedding, drainage feedback, flow evidence,
     * qualification and snapshot publication. The generator owns only this sequencing and the
     * two documented entrypoints; stage workspaces remain owned by their stages.
     */
    internal fun generate(request: RegionalTerrainGenerationRequest): RegionalTerrainResult {
        val prepared = RegionalRegionPreparation().prepare(request)
        val destinations = when (val outcome = RegionalLakeDestinationAssembly(request, prepared).assemble()) {
            is RegionalLakeDestinationOutcome.Failed -> return outcome.result
            is RegionalLakeDestinationOutcome.Ready -> outcome.destinations
        }
        val embedding = when (val outcome = RegionalRoutingEmbeddingStage(request, prepared, destinations).embed()) {
            is RegionalRoutingEmbeddingOutcome.Failed -> return outcome.result
            is RegionalRoutingEmbeddingOutcome.Ready -> outcome.embedding
        }
        val feedback = RegionalDrainageFeedbackStage(request, prepared, destinations, embedding).apply()
        val evidence = RegionalFlowEvidenceStage(request, prepared, destinations, embedding, feedback).evaluate()
        val qualification = RegionalQualificationAssembly(
            request, prepared, destinations, embedding, feedback, evidence
        ).evaluate()
        return RegionalSnapshotAssembler().assembleFrom(
            RegionalSnapshotAssemblyInput(request, prepared, destinations, embedding, feedback, evidence, qualification)
        )
    }

    /** Deterministic terrain-aware D8 path that cannot cross a different L0 destination zone. */
    internal fun constrainedPath(
        start: Int, end: Int, width: Int, height: Int, destination: Int,
        destinationByChild: IntArray, elevation: DoubleArray, terminals: Set<Int>
    ): IntArray? = RegionalConstrainedPathSearch.search(
        start, end, width, height, destination, destinationByChild, elevation, terminals
    )

    internal fun graphIdentity(graph: EffectiveHydrologyGraphV1): String = EffectiveHydrologyGraphIdentity.compute(graph)
}
