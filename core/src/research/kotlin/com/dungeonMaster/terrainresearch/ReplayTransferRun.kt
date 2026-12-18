package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.ParentRouteLakeDestinationResolver
import com.dungeonMaster.geography.PhysicalBoundaryTransfer
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalSpatialFlowContract
import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.SpatialBoundaryPort
import com.dungeonMaster.geography.SpatialTransferProjector
import java.io.File
import java.security.MessageDigest

/** Stable identity of one replayed transfer. */
internal class ReplayTransferIdentity(
    val seedContext: ReplaySeedContext,
    val transferId: String,
    val transfer: PhysicalBoundaryTransfer
)

/**
 * One transfer replay: projection, lake graph scope, generation, independent measurement,
 * artifact exports and diagnostic rendering. All state is per transfer; nothing is hoisted
 * to seed or process lifetime.
 */
internal class ReplayTransferRun(
    private val seedContext: ReplaySeedContext,
    private val transfer: PhysicalBoundaryTransfer?,
    private val transferId: String,
    private val provenance: ReplayProvenance,
    private val artifacts: ReplayArtifacts
) {
    private val regionalConfig = RegionalTerrainConfig()
    private lateinit var identity: ReplayTransferIdentity
    private lateinit var projected: Map<RegionId, RegionalSpatialFlowContract>
    private lateinit var projectionHash: String
    private lateinit var originalRegions: Set<RegionId>
    private lateinit var lakeDestinationByParentCell: List<String?>
    private lateinit var crossingPorts: List<SpatialBoundaryPort>
    private lateinit var lakeGraphScope: ReplayLakeGraphScope
    private lateinit var generation: ReplayGenerationOutcome
    private lateinit var lakeMeasurements: ReplayLakeMeasurement

    fun run() {
        val transfer = transfer ?: return exportMissingTransfer()
        prepare(transfer)
        lakeGraphScope = ReplayLakeGraphScope(seedContext.graph, seedContext.partition, seedContext.inventory,
            seedContext.world, originalRegions, lakeDestinationByParentCell, seedContext.seed, transferId)
        artifacts.spillwayReconstructionRows += lakeGraphScope.spillwayReconstructionRows
        generation = ReplayTerrainGeneration(seedContext, transferId,
            ReplayRegionOrders(lakeGraphScope.normalOrder, lakeGraphScope.reverseOrder, lakeGraphScope.randomizedOrder),
            crossingPorts, lakeGraphScope.spillwayImportsByRegion, lakeGraphScope.measuredLakeCascades,
            regionalConfig, artifacts).run()
        lakeMeasurements = ReplayLakeMeasurement(seedContext.graph, seedContext.partition, seedContext.inventory,
            lakeDestinationByParentCell, lakeGraphScope.lakeFragmentRegionsById, generation.results)
        measureClosure()
        exportStitchedLedger()
        exportAuxiliaryRegions()
        ReplayLakeGeometryExports(seedContext, transferId, generation.results,
            lakeGraphScope.lakeIdsTouchingTransfer, artifacts).exportStitchedShorelines()
        ReplayLakeBoundaryExports(seedContext, transferId, generation.results,
            lakeGraphScope.lakeFragmentRegionsById, artifacts).export()
        ReplayCrossElevationExports(seedContext, transferId, crossingPorts, generation.results, artifacts).export()
        ReplayRegionExports(identity, generation, crossingPorts, lakeMeasurements, lakeGraphScope,
            regionalConfig, projectionHash, artifacts).export()
        renderArtifacts(transfer)
    }

    private fun prepare(transfer: PhysicalBoundaryTransfer) {
        projected = SpatialTransferProjector.project(listOf(transfer))
        projectionHash = SpatialTransferProjector.canonicalHash(projected)
        originalRegions = projected.keys.toSortedSet()
        lakeDestinationByParentCell = ParentRouteLakeDestinationResolver.resolveAll(
            seedContext.graph.routingReceivers.toIntArray(), seedContext.graph.floodedLakeByCell
        )
        crossingPorts = projected.values.flatMap { it.ports }.distinctBy { it.crossingId }.sortedBy { it.crossingId }
        identity = ReplayTransferIdentity(seedContext, transferId, transfer)
    }

    private fun exportMissingTransfer() {
        val missingRow = listOf(seedContext.seed, transferId, "", "MISSING_TRANSFER", "UNSUPPORTED", "", "", "", "", "",
            "", "", "", "", "", "", "0", "", "0", "NOT_COMPARABLE", "NOT_COMPARABLE", "", "", "", "false",
            "transfer absent from authoritative partition", "0", "", "")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        artifacts.rows += missingRow
        artifacts.failureRows += listOf(seedContext.seed, transferId, "", "authoritative partition", "transfer_presence",
            "UNSUPPORTED", "one physical transfer", "missing", "exact identity",
            "transfer absent from authoritative partition").joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun measureClosure() {
        val closureStarted = System.nanoTime()
        (lakeGraphScope.visitedLakeIds + lakeGraphScope.lakeIdsTouchingTransfer).toSortedSet()
            .forEach(lakeMeasurements::independentlyMeasureLake)
        val closureMs = (System.nanoTime() - closureStarted) / 1e6
        val requiredDependencyRegions = lakeMeasurements.cachedMeasurements()
            .flatMap { it.scope.requiredRegions }.toSet()
        artifacts.dependencyMetricRows += listOf(seedContext.seed, transferId,
            requiredDependencyRegions.size,
            generation.results.keys.intersect(requiredDependencyRegions).size,
            generation.generatedRegionInstances,
            generation.results.keys.count { it !in originalRegions }, closureMs
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportStitchedLedger() {
        val stitchedLedgers = generation.results.values.mapNotNull { it.resolvedWaterLedger }
        if (stitchedLedgers.isNotEmpty()) artifacts.stitchedLedgerRows += listOf(
            seedContext.seed, transferId, "GENERATED_REGIONAL_DEPENDENCY_SCOPE", generation.results.size,
            stitchedLedgers.sumOf { it.landPrecipitationM3PerYear },
            stitchedLedgers.sumOf { it.lakePrecipitationM3PerYear },
            stitchedLedgers.sumOf { it.landLossesM3PerYear },
            stitchedLedgers.sumOf { it.lakeLossesM3PerYear },
            stitchedLedgers.sumOf { it.physicalBoundaryInflowM3PerYear },
            stitchedLedgers.sumOf { it.physicalBoundaryOutflowM3PerYear },
            stitchedLedgers.sumOf { it.transitInflowM3PerYear },
            stitchedLedgers.sumOf { it.transitOutflowM3PerYear },
            stitchedLedgers.sumOf { it.lakeSpillwayInflowM3PerYear },
            stitchedLedgers.sumOf { it.lakeAccountingInflowM3PerYear },
            stitchedLedgers.sumOf { it.lakeAccountingOutflowM3PerYear },
            stitchedLedgers.sumOf { it.terminalDischargeM3PerYear },
            stitchedLedgers.sumOf { it.residualM3PerYear },
            "Regional records summed; internal transfers cancel only when both endpoints are in scope; no global closure claim"
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportAuxiliaryRegions() {
        generation.results.values.filter { it.region !in originalRegions }.sortedBy { it.region }.forEach { auxiliary ->
            val lakesHere = auxiliary.refinedLakeFootprints.keys.intersect(lakeGraphScope.lakeIdsTouchingTransfer).sorted()
            val reason = buildList {
                if (auxiliary.region in lakeGraphScope.lakeNeighborhoodRegions) add("LAKE_FOOTPRINT_NEIGHBOR")
                if (auxiliary.region in lakeGraphScope.outletRegions) add("AUTHORITATIVE_LAKE_EDGE_OWNER")
            }.joinToString("|")
            val auxiliaryStatus = if (generation.sharedBoundaryConstraintsReproducible) auxiliary.status
                else "UNQUALIFIED_SHARED_BOUNDARY_CONSTRAINT_REPRODUCIBILITY"
            artifacts.auxiliaryRegionRows += listOf(seedContext.seed, transferId, auxiliary.region, reason,
                auxiliaryStatus,
                lakesHere.joinToString("|"), auxiliary.drainage.regionalResidualM3PerYear,
                auxiliary.drainage.maximumConditioningM, auxiliary.message.orEmpty())
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
            if (auxiliaryStatus != "PASS") artifacts.failureRows += listOf(seedContext.seed, transferId, auxiliary.region,
                "selected dependency closure", "auxiliary region", auxiliaryStatus, "PASS regional contract",
                auxiliary.drainage.regionalResidualM3PerYear, "existing regional limits", auxiliary.message.orEmpty())
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
            val normalHash = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(
                auxiliary, seedContext.seed, seedContext.hydrologyConfig, regionalConfig
            ).sha256
            val reversedHash = generation.reverseRouteHashes[auxiliary.region]?.sha256 ?: "MISSING"
            val randomizedHash = generation.randomizedRouteHashes[auxiliary.region]?.sha256 ?: "MISSING"
            val isolatedHash = generation.isolatedRouteHashes[auxiliary.region]?.sha256 ?: "MISSING"
            artifacts.auxiliaryDeterminismRows += listOf(seedContext.seed, transferId, auxiliary.region, normalHash,
                reversedHash, randomizedHash, isolatedHash,
                normalHash == reversedHash && normalHash == randomizedHash && normalHash == isolatedHash &&
                    generation.sharedBoundaryConstraintsReproducible)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun renderArtifacts(transfer: PhysicalBoundaryTransfer) {
        val renderStarted = System.nanoTime()
        ReplayMapArtifacts.writeStitchedMap(
            File(artifacts.out, "seed-${seedContext.seed}-${transferId.replace(':', '-')}-stitched.png"),
            transfer, projected, generation.results, 250
        )
        artifacts.phasePerformanceRows.add(listOf(seedContext.seed, transferId, "artifact_rendering", "per_transfer",
            (System.nanoTime() - renderStarted) / 1e6, 0, 0, 0,
            Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(), "COMPLETED").joinToString(","))
        val inputFingerprint = MessageDigest.getInstance("SHA-256").digest(
            (projectionHash + generation.results.values.sortedBy { it.region }
                .joinToString("|") { TerrainHierarchyPhase3A2bReplay.hashResult(it) }).toByteArray()
        ).joinToString("") { "%02x".format(it) }
        artifacts.checkpointRows += listOf("phase3a4a-v1", provenance.sourceRevision,
            provenance.dirtyWorktreeFingerprint,
            "cellSize=16000;terrainStep=250;configuration=existing", seedContext.seed, transferId,
            inputFingerprint, "TRANSFER_EXPORTS_COMPLETED", "RERUN_REQUIRED_CHECKPOINT_NOT_RESTARTABLE")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        val checkpointTemp = File(artifacts.out, "qualification-checkpoints.csv.tmp")
        checkpointTemp.writeText(artifacts.checkpointRows.joinToString("\n") + "\n")
        java.nio.file.Files.move(checkpointTemp.toPath(),
            File(artifacts.out, "qualification-checkpoints.csv").toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }
}
