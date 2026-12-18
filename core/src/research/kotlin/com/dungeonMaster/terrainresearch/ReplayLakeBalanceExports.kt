package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.EffectiveFlowEdge
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeContract
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.geography.SpatialBoundaryPort

/** Independent lake measurement, dependency closure and canonical transfer identity rows. */
internal class ReplayLakeBalanceExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val results: Map<RegionId, RegionalTerrainResult>,
    private val crossingPorts: List<SpatialBoundaryPort>,
    private val lakeGraphScope: ReplayLakeGraphScope,
    private val lakeMeasurements: ReplayLakeMeasurement,
    private val artifacts: ReplayArtifacts
) {
    fun exportLake(region: RegionId, lakeId: String, lake: RegionalLakeContract) {
        val lakeNode = "lake-node:$lakeId"
        val authoritativeSources = seedContext.graph.sources.filter { it.nodeId == lakeNode }
        val authoritativeLosses = seedContext.graph.losses.filter { it.nodeId == lakeNode }
        val incoming = seedContext.graph.edges.filter { it.to == lakeNode }
        val outgoing = seedContext.graph.edges.filter { it.from == lakeNode }
        val lakeIn = incoming.sumOf { it.annualVolumeM3 }
        val lakeOut = outgoing.sumOf { it.annualVolumeM3 }
        val lakeP = authoritativeSources.sumOf { it.annualVolumeM3 }
        val lakeLoss = authoritativeLosses.sumOf { it.annualVolumeM3 }
        val lakeResidual = lakeIn + lakeP - lakeLoss - lakeOut
        artifacts.lakeLedgerRowsBySeedAndLake.putIfAbsent(seedContext.seed to lakeId,
            listOf(seedContext.seed, lakeId, lake.authoritativeSurfaceElevationM, lakeP, lakeLoss, lakeIn, lakeOut,
                0.0, lakeResidual, incoming.joinToString("|") { "${it.id}:${it.annualVolumeM3}" },
                outgoing.joinToString("|") { "${it.id}:${it.annualVolumeM3}" },
                "AUTHORITATIVE_GRAPH_TERMS_ONLY_REGIONAL_MEASUREMENT_INCOMPLETE")
                .joinToString(",") { ReplayCsv.quote(it.toString()) })
        val measurementKey = seedContext.seed to lakeId
        if (artifacts.lakeMeasurementExported.add(measurementKey)) {
            val measurement = lakeMeasurements.measurement(lakeId)
            exportIndependentLedger(lakeId, measurement)
            exportDependencyRows(lakeId, measurement)
            exportCompleteness(lakeId, measurement)
            exportSourceContributions(lakeId, measurement)
            exportOutgoingTransfers(lakeId, lakeNode, measurement)
        }
    }

    private fun exportIndependentLedger(lakeId: String, measurement: LakeMeasurement) {
        val scope = measurement.scope
        val balance = measurement.balance
        if (!balance.passed) artifacts.failureRows += listOf(seedContext.seed, lakeId, "dependency closure", "logical lake balance",
            lakeId, balance.measurementCompleteness, scope.expectedDirectInflow + scope.expectedUpstreamInflow,
            balance.measuredInflowM3PerYear ?: "", "1 m3/year",
            "External regions=${scope.externalRegions.size}; failed generated regions=${scope.failedRegions.size}; actual outlet measurement required")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        val measuredUpstream = balance.measuredInflowM3PerYear?.minus(
            scope.measuredLocalInflow + scope.measuredPortInflow
        )
        artifacts.independentLakeLedgerRowsBySeedAndLake[seedContext.seed to lakeId] = listOf(
            seedContext.seed, lakeId, "GENERATED_DEPENDENCY_CLOSURE_WITH_EXTERNAL_TERMS_EXPOSED",
            scope.expectedDirectInflow, scope.measuredLocalInflow, scope.measuredPortInflow,
            scope.expectedUpstreamInflow, measuredUpstream ?: "",
            scope.externalSourcePrecipitation, scope.externalSourceLosses, scope.externalDirectInflow,
            scope.expectedPrecipitation, scope.measuredPrecipitation,
            scope.measuredPrecipitation - scope.expectedPrecipitation,
            scope.expectedLosses, scope.measuredLosses,
            scope.measuredLosses - scope.expectedLosses,
            scope.expectedOutflow, balance.measuredOutflowM3PerYear ?: "",
            balance.outflowDiscrepancyM3PerYear ?: "",
            balance.inflowDiscrepancyM3PerYear ?: "",
            balance.balanceResidualM3PerYear ?: "", balance.measurementCompleteness
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportDependencyRows(lakeId: String, measurement: LakeMeasurement) {
        val scope = measurement.scope
        val dependencyRows = scope.requiredRegions.sorted().map { requiredRegion ->
            val regionSourceCells = scope.sourceCells.count { seedContext.partition.ownership.owner(it) == requiredRegion }
            val regionSourcePrecipitation = seedContext.graph.sources.filter { source ->
                source.physicalCellId?.let { it in scope.sourceCells && seedContext.partition.ownership.owner(it) == requiredRegion } == true
            }.sumOf { it.annualVolumeM3 }
            val regionSourceLosses = seedContext.graph.losses.filter { loss ->
                loss.nodeId.removePrefix("cell:").toIntOrNull()?.let { cell ->
                    cell in scope.sourceCells && seedContext.partition.ownership.owner(cell) == requiredRegion
                } == true
            }.sumOf { it.annualVolumeM3 }
            val incomingEdgesForLake = seedContext.graph.edges.filter { it.to == "lake-node:$lakeId" && !it.from.startsWith("lake-node:") }
            val regionEdges = incomingEdgesForLake.filter { edge ->
                val cells = edge.parentRasterPath + listOfNotNull(edge.parentCell) +
                    listOfNotNull(edge.from.removePrefix("cell:").toIntOrNull())
                cells.filter { it in seedContext.partition.ownership.byCell.indices }
                    .any { seedContext.partition.ownership.owner(it) == requiredRegion }
            }
            listOf(seedContext.seed, lakeId, requiredRegion,
                if (requiredRegion in lakeGraphScope.lakeFragmentRegionsById[lakeId].orEmpty()) "PHYSICAL_LAKE_FRAGMENT" else "CATCHMENT_ROUTE_OR_SOURCE",
                regionSourceCells, regionSourcePrecipitation, regionSourceLosses,
                regionEdges.sumOf { it.annualVolumeM3 },
                regionEdges.joinToString("|") { "${it.id}:${it.annualVolumeM3}" },
                requiredRegion in scope.generatedRegions,
                results[requiredRegion]?.let { "GENERATED_STATUS:${it.status}" } ?: "EXTERNAL_UNMEASURED_BOUNDARY")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
        artifacts.lakeDependencyRowsBySeedAndLake[seedContext.seed to lakeId] = dependencyRows
    }

    private fun exportCompleteness(lakeId: String, measurement: LakeMeasurement) {
        val scope = measurement.scope
        val completeness = measurement.balance.measurementCompleteness
        artifacts.lakeCompletenessRowsBySeedAndLake[seedContext.seed to lakeId] = listOf(
            seedContext.seed, lakeId, "GENERATED_DEPENDENCY_CLOSURE_WITH_EXTERNAL_TERMS_EXPOSED",
            scope.requiredRegions.size, scope.sourceCells.size, scope.generatedRegions.size,
            scope.externalRegions.size, scope.failedRegions.size,
            scope.externalSourcePrecipitation, scope.externalSourceLosses,
            scope.externalDirectInflow, scope.measuredLocalInflow,
            scope.upstreamLakeIds.joinToString("|"), completeness
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportSourceContributions(lakeId: String, measurement: LakeMeasurement) {
        val scope = measurement.scope
        artifacts.lakeSourceRowsBySeedAndLake[seedContext.seed to lakeId] =
            results.values.sortedBy { it.region }.map { sourceRegion ->
                val portFlows = lakeMeasurements.incomingPortFlowsRoutedToLake(sourceRegion, lakeId)
                listOf(seedContext.seed, lakeId, sourceRegion.region,
                    scope.sourceCells.count { seedContext.partition.ownership.owner(it) == sourceRegion.region },
                    lakeMeasurements.localSourceRunoffRoutedToLake(sourceRegion, lakeId),
                    portFlows.first,
                    portFlows.second,
                    sourceRegion.status,
                    "LOCAL_ROUTED_SOURCE_AND_PORT_TERMS;LAKE_CASCADE_TERMS_REMAIN_SEPARATE")
                    .joinToString(",") { ReplayCsv.quote(it.toString()) }
            }
    }

    private fun exportOutgoingTransfers(lakeId: String, lakeNode: String, measurement: LakeMeasurement) {
        seedContext.graph.edges.filter { it.from == lakeNode }.sortedBy { it.id }.forEach { outEdge ->
            val identity = transferIdentity(lakeId, outEdge, measurement)
            if (identity.destinationLakeId != null) {
                exportCascadeAccounting(lakeId, outEdge, identity.destinationLakeId, identity.canonicalCascadeId,
                    identity.portIdAliases, identity.ownershipIdAliases, identity.identityStatus, measurement)
            }
        }
    }

    private data class TransferIdentity(
        val destinationLakeId: String?,
        val canonicalCascadeId: String?,
        val portIdAliases: Int,
        val ownershipIdAliases: Int,
        val identityStatus: String
    )

    private fun transferIdentity(lakeId: String, outEdge: EffectiveFlowEdge, measurement: LakeMeasurement): TransferIdentity {
        val destinationLakeId = outEdge.to.removePrefix("lake-node:")
            .takeIf { outEdge.to.startsWith("lake-node:") }
        // The graph edge is the canonical logical transfer identity. The
        // measuredLakeCascades list is only the subset materialized for
        // this region's generation closure; using membership in that
        // subset as an identity check incorrectly marked out-of-closure
        // graph cascades as missing transfers.
        val canonicalCascadeId = canonicalLakeCascadeIdentity(
            outEdge.id, destinationLakeId, seedContext.graph.edges.count { it.id == outEdge.id },
            destinationLakeId?.let { downstream -> seedContext.graph.nodes.any { it.id == "lake-node:$downstream" } } == true
        )
        val portIdAliases = crossingPorts.count { port ->
            port.parentTransferId == outEdge.id || port.crossingId == outEdge.id || port.crossingId.startsWith("${outEdge.id}#")
        }
        val ownershipIdAliases = seedContext.partition.lakeTransfers.count { it.id == outEdge.id }
        val graphIdCount = seedContext.graph.edges.count { it.id == outEdge.id }
        val destinationValid = seedContext.graph.nodes.any { it.id == outEdge.to }
        val measuredOutflow = measurement.balance.measuredOutflowM3PerYear
        val outflowDelta = measuredOutflow?.minus(outEdge.annualVolumeM3)
        val identityStatus = computeIdentityStatus(graphIdCount, destinationValid, portIdAliases,
            ownershipIdAliases, destinationLakeId, canonicalCascadeId)
        artifacts.transferIdentityRowsBySeedAndEdge[seedContext.seed to outEdge.id] = listOf(
            seedContext.seed, outEdge.id, outEdge.from, outEdge.to, outEdge.type,
            destinationValid, graphIdCount,
            canonicalCascadeId ?: "",
            if (destinationLakeId != null) "LOGICAL_LAKE_CASCADE_NO_SPATIAL_RIVER_REQUIRED"
            else if (outEdge.parentRasterPath.size > 1) "SPATIAL_ROUTE_TRACE_METADATA"
            else "AUTHORITATIVE_OUTLET_EDGE",
            portIdAliases, ownershipIdAliases, measuredOutflow ?: "", outflowDelta ?: "",
            measurement.balance.measurementCompleteness, identityStatus
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (identityStatus != "CANONICAL_TRANSFER_IDENTITY_VALID") artifacts.failureRows += listOf(seedContext.seed,
            outEdge.id, outEdge.from, "lake transfer identity", "canonical representation", identityStatus,
            "one canonical transfer and valid destination", canonicalCascadeId ?: "missing",
            "exact identity", "to=${outEdge.to}; physical aliases=$portIdAliases; ownership aliases=$ownershipIdAliases")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        return TransferIdentity(destinationLakeId, canonicalCascadeId, portIdAliases, ownershipIdAliases, identityStatus)
    }

    private fun computeIdentityStatus(
        graphIdCount: Int,
        destinationValid: Boolean,
        portIdAliases: Int,
        ownershipIdAliases: Int,
        destinationLakeId: String?,
        canonicalCascadeId: String?
    ): String = when {
        graphIdCount != 1 -> "FAIL_DUPLICATE_CANONICAL_GRAPH_TRANSFER_ID"
        !destinationValid -> "FAIL_MISSING_CANONICAL_DESTINATION"
        portIdAliases > 0 || ownershipIdAliases > 0 -> "FAIL_DUPLICATE_TRANSFER_REPRESENTATION_ID"
        destinationLakeId != null && canonicalCascadeId == null -> "FAIL_MISSING_CANONICAL_CASCADE_TRANSFER"
        else -> "CANONICAL_TRANSFER_IDENTITY_VALID"
    }

    private fun exportCascadeAccounting(
        lakeId: String,
        outEdge: EffectiveFlowEdge,
        destinationLakeId: String,
        canonicalCascadeId: String?,
        portIdAliases: Int,
        ownershipIdAliases: Int,
        identityStatus: String,
        measurement: LakeMeasurement
    ) {
        val downstreamMeasurement = lakeMeasurements.measurement(destinationLakeId)
        val downstreamMeasuredCascadeInflow = downstreamMeasurement.measuredUpstreamByLake[lakeId]
        val matchingRegionalEdges = results.values.flatMap { regional ->
            regional.regionalLakeGraph?.edges.orEmpty().filter { it.id == outEdge.id }
                .map { regional.region to it.annualVolumeM3PerYear }
        }
        val measuredOutflow = measurement.balance.measuredOutflowM3PerYear
        val cascadeResidual = if (measuredOutflow != null && downstreamMeasuredCascadeInflow != null)
            downstreamMeasuredCascadeInflow - measuredOutflow else null
        val cascadeStatus = computeCascadeStatus(canonicalCascadeId, measuredOutflow,
            downstreamMeasuredCascadeInflow, cascadeResidual, identityStatus)
        artifacts.cascadeAccountingRowsBySeedAndEdge[seedContext.seed to outEdge.id] = listOf(
            seedContext.seed, outEdge.id, lakeId, destinationLakeId,
            measuredOutflow ?: "", outEdge.annualVolumeM3,
            downstreamMeasuredCascadeInflow ?: "", cascadeResidual ?: "",
            measurement.balance.measurementCompleteness, downstreamMeasurement.balance.measurementCompleteness,
            matchingRegionalEdges.size, matchingRegionalEdges.map { it.second }.distinct().size,
            portIdAliases, ownershipIdAliases, cascadeStatus
        ).joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (cascadeStatus != "PASS_INDEPENDENT_CASCADE_TRANSFER") artifacts.failureRows += listOf(seedContext.seed,
            outEdge.id, lakeId, "logical lake cascade", "independent transfer", cascadeStatus,
            outEdge.annualVolumeM3, measuredOutflow ?: "", "1 m3/year",
            "downstream=$destinationLakeId measured_in=${downstreamMeasuredCascadeInflow ?: "unavailable"}")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun computeCascadeStatus(
        canonicalCascadeId: String?,
        measuredOutflow: Double?,
        downstreamMeasuredCascadeInflow: Double?,
        cascadeResidual: Double?,
        identityStatus: String
    ): String = when {
        canonicalCascadeId == null -> "FAIL_MISSING_CANONICAL_CASCADE_TRANSFER"
        measuredOutflow == null || downstreamMeasuredCascadeInflow == null -> "UNQUALIFIED_INDEPENDENT_CASCADE_MEASUREMENT"
        kotlin.math.abs(cascadeResidual ?: Double.POSITIVE_INFINITY) > 1.0 -> "FAIL_CASCADE_SOURCE_DESTINATION_DISCREPANCY"
        identityStatus != "CANONICAL_TRANSFER_IDENTITY_VALID" -> identityStatus
        else -> "PASS_INDEPENDENT_CASCADE_TRANSFER"
    }
}
