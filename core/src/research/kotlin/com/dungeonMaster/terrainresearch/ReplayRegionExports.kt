package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalDrainageConstraints
import com.dungeonMaster.geography.RegionalDrainageFlowSources
import com.dungeonMaster.geography.RegionalDrainageResolutionInput
import com.dungeonMaster.geography.RegionalDrainageResolver
import com.dungeonMaster.geography.RegionalDrainageTerrainInput
import com.dungeonMaster.geography.RegionalHydrologyContract
import com.dungeonMaster.geography.RegionalLakeContract
import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.geography.SpatialBoundaryPort

/**
 * Per-region replay exports: regional ledger, lake contract rows, routing context, port summaries,
 * physical-state fingerprints, determinism differences, conditioning ablations and transit rows.
 */
internal class ReplayRegionExports(
    private val identity: ReplayTransferIdentity,
    private val generation: ReplayGenerationOutcome,
    private val crossingPorts: List<SpatialBoundaryPort>,
    private val lakeMeasurements: ReplayLakeMeasurement,
    private val lakeGraphScope: ReplayLakeGraphScope,
    private val regionalConfig: RegionalTerrainConfig,
    private val projectionHash: String,
    private val artifacts: ReplayArtifacts
) {
    private val seedContext = identity.seedContext
    private val results = generation.results
    private val lakeBalance = ReplayLakeBalanceExports(
        seedContext, identity.transferId, results, crossingPorts, lakeGraphScope, lakeMeasurements, artifacts
    )
    private val lakeContract = ReplayLakeContractExports(
        seedContext, identity.transferId, results, lakeMeasurements, artifacts
    )
    private val lakeGeometry = ReplayLakeGeometryExports(
        seedContext, identity.transferId, results, lakeGraphScope.lakeIdsTouchingTransfer, artifacts
    )

    fun export() {
        val originalParent = DoubleArray(seedContext.world.size * seedContext.world.size) { i ->
            seedContext.world.fields.height[i / seedContext.world.size][i % seedContext.world.size] * 3500.0
        }
        val conditionedParent = seedContext.world.hydrology.filledHeight.map { it.toDouble() * 3500.0 }.toDoubleArray()
        results.keys.sorted().forEach { region -> exportRegion(region, originalParent, conditionedParent) }
    }

    private fun exportRegion(region: com.dungeonMaster.geography.RegionId, originalParent: DoubleArray, conditionedParent: DoubleArray) {
        val result = results.getValue(region)
        val regionalContract = seedContext.partition.contract(
            region, seedContext.graph, originalParent, conditionedParent, seedContext.inventory
        )
        val role = when {
            region !in lakeGraphScope.originalRegions -> "AUXILIARY"
            region == identity.transfer.fromRegion -> "SOURCE_OWNERSHIP"
            region == identity.transfer.toRegion -> "DESTINATION_OWNERSHIP"
            else -> "TRANSIT"
        }
        val inventoryByCell = seedContext.inventory.associateBy { it.cell }
        exportRegionalLedger(region, result)
        regionalContract.regionalLakes.toSortedMap().forEach { (lakeId, lake) ->
            lakeBalance.exportLake(region, lakeId, lake)
            lakeContract.exportLake(region, result, lakeId, lake, inventoryByCell, role)
            val footprint = regionalContract.refinedLakeFootprints[lakeId]
            if (footprint != null) lakeGeometry.exportLakeGeometry(region, result, lakeId, lake, footprint)
        }
        regionalContract.regionalLakes.toSortedMap().forEach { (lakeId, lake) ->
            exportLakeSourceParentRows(region, result, lakeId, lake)
        }
        exportPhysicalPortRows(region, result)
        exportSpatialPortRows(region, result)
        exportTransferRows(region, result, regionalContract, role)
    }

    private fun exportRegionalLedger(region: com.dungeonMaster.geography.RegionId, result: RegionalTerrainResult) {
        val resolvedLedger = result.resolvedWaterLedger
        val ledgerFields: List<Any> = if (resolvedLedger == null) List(13) { "" } else listOf(
            resolvedLedger.landPrecipitationM3PerYear,
            resolvedLedger.lakePrecipitationM3PerYear,
            resolvedLedger.landLossesM3PerYear,
            resolvedLedger.lakeLossesM3PerYear,
            resolvedLedger.physicalBoundaryInflowM3PerYear,
            resolvedLedger.transitInflowM3PerYear,
            resolvedLedger.lakeSpillwayInflowM3PerYear,
            resolvedLedger.lakeAccountingInflowM3PerYear,
            resolvedLedger.physicalBoundaryOutflowM3PerYear,
            resolvedLedger.transitOutflowM3PerYear,
            resolvedLedger.lakeAccountingOutflowM3PerYear,
            resolvedLedger.terminalDischargeM3PerYear,
            resolvedLedger.residualM3PerYear
        )
        artifacts.resolvedWaterLedgerRows +=
            (listOf(seedContext.seed, identity.transferId, region) + ledgerFields)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (resolvedLedger != null && kotlin.math.abs(resolvedLedger.residualM3PerYear) > 1.0)
            artifacts.failureRows += listOf(seedContext.seed, identity.transferId, region, "regional physical ledger",
                "regional conservation", "FAIL_RESIDUAL", "0 m3/year residual", resolvedLedger.residualM3PerYear,
                "existing regional tolerance", "Regional generation status=${result.status}")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportLakeSourceParentRows(
        region: com.dungeonMaster.geography.RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract
    ) {
        val graph = seedContext.graph
        val partition = seedContext.partition
        lake.parentCellsRoutingToLake.sorted().forEach { parentCell ->
            val next = graph.routingReceivers.getOrNull(parentCell)
                ?: seedContext.world.hydrology.downstream.getOrNull(parentCell) ?: -1
            val child = result.parentCellToChild[parentCell]
            val anchor = child?.let { result.routingAnchorByChild?.getOrNull(it) }
            val terminal = child?.let { result.expectedTerminalByChild?.getOrNull(it) }
            artifacts.regionalRoutingContextRows += listOf(seedContext.seed, identity.transferId, region,
                "LAKE_SOURCE_PARENT", lakeId, parentCell, next,
                next.takeIf { it in partition.ownership.byCell.indices }?.let { partition.ownership.owner(it) } ?: "",
                graph.floodedLakeByCell[next] ?: "", child ?: "", anchor ?: "", terminal ?: "",
                anchor?.let { result.logicalDestinationByAnchor[it] } ?: "", "", "", "", "", "", "", "",
                parentCell, next, next)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportPhysicalPortRows(region: com.dungeonMaster.geography.RegionId, result: RegionalTerrainResult) {
        result.physicalBoundaryPorts.sortedBy { it.crossingId }.forEach { port ->
            artifacts.regionalRoutingContextRows += listOf(seedContext.seed, identity.transferId, region,
                "PHYSICAL_PORT", "", "", "", "", "", "", "", "", "", port.crossingId, port.adjacentChildCell,
                port.routingEntryChildCell, port.drainageDestinationChildCell, port.crossingX_M, port.crossingY_M,
                port.annualVolumeM3PerYear, port.fromCell, port.toCell, "")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportSpatialPortRows(region: com.dungeonMaster.geography.RegionId, result: RegionalTerrainResult) {
        result.spatialFlowContract?.ports.orEmpty().sortedBy { it.crossingId }.forEach { port ->
            artifacts.regionalRoutingContextRows += listOf(seedContext.seed, identity.transferId, region,
                "AUTHORITATIVE_SPATIAL_PORT", "", "", "", "", "", "", "", "", "", port.crossingId, "", "", "",
                port.xM, port.yM, port.annualVolumeM3PerYear, port.parentFromCell, port.parentToCell,
                port.parentDrainageDestination)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportTransferRows(
        region: com.dungeonMaster.geography.RegionId,
        result: RegionalTerrainResult,
        regionalContract: RegionalHydrologyContract,
        role: String
    ) {
        val flowIds = result.physicalBoundaryPorts.filter { it.transferId == identity.transferId }
        val expected = flowIds.maxOfOrNull { it.annualVolumeM3PerYear } ?: identity.transfer.annualVolumeM3
        val discrepancy = flowIds.mapNotNull { port ->
            result.actualBoundaryFlowByPort[port.crossingId]?.let { actual ->
                kotlin.math.abs(actual - port.annualVolumeM3PerYear)
            }
        }.maxOrNull()
        val routeHash = TerrainHierarchyPhase3A2bReplay.hashResult(result)
        val physicalState = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(
            result, seedContext.seed, seedContext.hydrologyConfig, regionalConfig, routeHash
        )
        val adaptive = AdaptiveRouteSummary.from(result)
        val isolatedFingerprint = generation.isolatedRouteHashes.getValue(region)
        val isolatedHash = isolatedFingerprint.sha256
        val reverseFingerprint = generation.reverseRouteHashes.getValue(region)
        val randomizedFingerprint = generation.randomizedRouteHashes.getValue(region)
        val deterministic = physicalState.sha256 == reverseFingerprint.sha256 &&
            physicalState.sha256 == randomizedFingerprint.sha256 && physicalState.sha256 == isolatedFingerprint.sha256
        exportStateFingerprintRows(region, physicalState, deterministic)
        exportDeterminismDifferences(region, physicalState, reverseFingerprint, randomizedFingerprint, isolatedFingerprint)
        val maximumRaiseCell = result.conditionedElevationM.indices.maxByOrNull {
            result.conditionedElevationM[it] - result.originalElevationM[it]
        } ?: -1
        val noMandatoryConditioning = ablationConditioning(result, useMandatory = false, useAnchors = true)
        val noAnchorsConditioning = ablationConditioning(result, useMandatory = true, useAnchors = false)
        val conditioningOrigin = conditioningOrigin(result, maximumRaiseCell, noMandatoryConditioning, noAnchorsConditioning)
        if (region in lakeGraphScope.originalRegions) {
            val qualificationStatus = if (generation.sharedBoundaryConstraintsReproducible) result.status
                else "UNQUALIFIED_SHARED_BOUNDARY_CONSTRAINT_REPRODUCIBILITY"
            exportTransitRow(TransitRow(region, result, role, expected, discrepancy, routeHash, physicalState,
                deterministic, isolatedHash, adaptive, noMandatoryConditioning, noAnchorsConditioning,
                conditioningOrigin, regionalContract, qualificationStatus))
        }
    }

    private data class TransitRow(
        val region: com.dungeonMaster.geography.RegionId,
        val result: RegionalTerrainResult,
        val role: String,
        val expected: Double,
        val discrepancy: Double?,
        val routeHash: String,
        val physicalState: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint,
        val deterministic: Boolean,
        val isolatedHash: String,
        val adaptive: AdaptiveRouteSummary,
        val noMandatoryConditioning: Double?,
        val noAnchorsConditioning: Double?,
        val conditioningOrigin: String,
        val regionalContract: RegionalHydrologyContract,
        val qualificationStatus: String
    )

    private fun exportTransitRow(row: TransitRow) {
        artifacts.rows += listOf(seedContext.seed.toString(), identity.transferId, row.region.toString(), row.role,
            row.qualificationStatus,
            row.expected.toString(),
            row.discrepancy?.toString() ?: "", row.result.drainage.regionalResidualM3PerYear.toString(),
            row.result.drainage.maximumConditioningM.toString(), row.result.drainage.conditioningMode,
            row.result.drainage.fillMaximumConditioningM.toString(), row.result.drainage.breachMaximumConditioningM.toString(),
            (row.result.conditionedElevationM.indices.maxByOrNull {
                row.result.conditionedElevationM[it] - row.result.originalElevationM[it]
            } ?: -1).toString(), row.result.mandatoryConnectionCount.toString(),
            row.result.transitPathCells.size.toString(),
            row.adaptive.vertices.toString(), row.adaptive.path, row.adaptive.conditioning.toString(),
            row.noMandatoryConditioning?.toString() ?: "NOT_COMPARABLE", row.noAnchorsConditioning?.toString() ?: "NOT_COMPARABLE",
            row.conditioningOrigin, ReplayContractHash.hashContract(row.regionalContract, projectionHash),
            row.routeHash,
            (row.deterministic && generation.sharedBoundaryConstraintsReproducible).toString(), row.isolatedHash,
            row.result.message.orEmpty(), row.adaptive.localSourceRoutes.size.toString(), row.adaptive.localSourceRouteVolumes,
            row.adaptive.localSourceRoutePaths).joinToString(",") { ReplayCsv.quote(it) }
        if (row.qualificationStatus != "PASS" || !row.deterministic || !generation.sharedBoundaryConstraintsReproducible) {
            artifacts.failureRows += listOf(seedContext.seed, identity.transferId, row.region, row.role, "regional_route",
                row.qualificationStatus, row.expected, row.result.drainage.regionalResidualM3PerYear,
                "100m; existing regional tolerance",
                "route_hash=${row.routeHash}; deterministic=${row.deterministic && generation.sharedBoundaryConstraintsReproducible}; ${row.result.message.orEmpty()}")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportStateFingerprintRows(
        region: com.dungeonMaster.geography.RegionId,
        physicalState: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint,
        deterministic: Boolean
    ) {
        artifacts.stateFingerprintRows += listOf(seedContext.seed, identity.transferId, region,
            "FULL_REGIONAL_PHYSICAL_STATE", physicalState.sha256,
            if (deterministic) "MATCHES_REVERSED_RANDOMIZED_ISOLATED" else "MISMATCH")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        physicalState.components.toSortedMap().forEach { (component, hash) ->
            artifacts.stateComponentFingerprintRows += listOf(seedContext.seed, identity.transferId, region,
                component, hash).joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportDeterminismDifferences(
        region: com.dungeonMaster.geography.RegionId,
        physicalState: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint,
        reverseFingerprint: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint,
        randomizedFingerprint: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint,
        isolatedFingerprint: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint
    ) {
        listOf("reversed" to reverseFingerprint, "randomized" to randomizedFingerprint,
            "isolated" to isolatedFingerprint).forEach { (comparison, fingerprint) ->
            artifacts.determinismDifferenceRows += listOf(seedContext.seed, identity.transferId, region,
                "FULL_REGIONAL_PHYSICAL_STATE", physicalState.sha256, fingerprint.sha256, comparison,
                if (physicalState.sha256 == fingerprint.sha256) "NO_DIFFERENCE" else "MISMATCH")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
            physicalState.components.toSortedMap().forEach { (component, canonicalHash) ->
                val comparisonHash = fingerprint.components[component] ?: "MISSING_COMPONENT"
                artifacts.determinismDifferenceRows += listOf(seedContext.seed, identity.transferId, region,
                    component, canonicalHash, comparisonHash, comparison,
                    if (canonicalHash == comparisonHash) "NO_DIFFERENCE" else "MISMATCH")
                    .joinToString(",") { ReplayCsv.quote(it.toString()) }
            }
        }
    }

    private fun ablationConditioning(result: RegionalTerrainResult, useMandatory: Boolean, useAnchors: Boolean): Double? {
        if (result.drainage.fillMaximumConditioningM <= 100.0 ||
            result.routingAnchorByChild == null || result.expectedTerminalByChild == null) return null
        val ablated = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(
            RegionalDrainageTerrainInput(result.width, result.height, result.originalElevationM),
            RegionalDrainageFlowSources(result.localNetRunoffM3PerYear, result.importedBoundaryFlowByChild),
            RegionalDrainageConstraints(
                result.drainage.terminalCells,
                if (useMandatory) result.mandatoryDownstream else emptyMap(),
                0.0, 1.0, Double.MAX_VALUE,
                result.routingAnchorByChild.takeIf { useAnchors },
                result.expectedTerminalByChild.takeIf { useAnchors }
            )
        ))
        return ablated.maximumConditioningM.takeIf { it > 0.0 && it.isFinite() }
    }

    private fun conditioningOrigin(
        result: RegionalTerrainResult,
        maximumRaiseCell: Int,
        noMandatoryConditioning: Double?,
        noAnchorsConditioning: Double?
    ): String = when {
        result.drainage.conditioningMode == "BOUNDED_MIXED_BREACH" -> "BOUNDED_MIXED_BREACH"
        !result.drainage.maximumConditioningM.isFinite() || result.drainage.maximumConditioningM <= 100.0 -> "WITHIN_LIMIT"
        maximumRaiseCell in result.transitPathCells -> "TRANSIT_EMBEDDED_ROUTE"
        noMandatoryConditioning != null && noMandatoryConditioning <= 100.0 -> "MANDATORY_CORRIDORS_CAUSAL_IN_ABLATION"
        noAnchorsConditioning != null && noAnchorsConditioning <= 100.0 -> "LOCAL_CATCHMENT_ANCHORS_CAUSAL_IN_ABLATION"
        noMandatoryConditioning != null && noAnchorsConditioning != null -> "COMBINED_MANDATORY_AND_ANCHOR_EFFECTS; BOTH_ABLATIONS_REMAIN_OVER_LIMIT"
        else -> "ORDINARY_PRIORITY_FLOOD_OR_UNRESOLVED_ABLATION"
    }

    private class AdaptiveRouteSummary(
        val vertices: Int,
        val path: String,
        val conditioning: Double,
        val localSourceRoutes: List<com.dungeonMaster.geography.TypedAdaptiveConnectorRoute>,
        val localSourceRouteVolumes: String,
        val localSourceRoutePaths: String
    ) {
        companion object {
            fun from(result: RegionalTerrainResult): AdaptiveRouteSummary {
                val adaptiveRoutes = result.typedAdaptiveConnectorRoutes.filter {
                    it.crossingId.startsWith("${result.region}#crossing:")
                }
                val vertices = adaptiveRoutes.sumOf { it.vertices.size }
                val path = adaptiveRoutes.joinToString("|") { route ->
                    "${route.crossingId}:" + route.vertices.joinToString(";") {
                        "${it.id.coarseCell}/${it.id.level}/${it.id.subcell}"
                    }
                }
                val conditioning = adaptiveRoutes.flatMap { route ->
                    route.vertices.map { kotlin.math.abs(it.conditionedElevationM - it.originalElevationM) } +
                        kotlin.math.abs(route.crossingConditionedElevationM - route.crossingOriginalElevationM)
                }.maxOrNull() ?: 0.0
                val localSourceRoutes = result.typedAdaptiveConnectorRoutes
                    .filter { it.crossingId.startsWith("local-source:") }
                    .sortedBy { it.crossingId }
                val volumes = localSourceRoutes.joinToString("|") {
                    "${it.crossingId}:${it.volumeM3PerYear}"
                }
                val paths = localSourceRoutes.joinToString("|") { route ->
                    "${route.crossingId}:" + route.vertices.joinToString(";") {
                        "${it.id.coarseCell}/${it.id.level}/${it.id.subcell}"
                    } + "->${route.terminalChildCell}"
                }
                return AdaptiveRouteSummary(vertices, path, conditioning, localSourceRoutes, volumes, paths)
            }
        }
    }
}
