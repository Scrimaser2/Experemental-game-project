package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeContract
import com.dungeonMaster.geography.RegionalLakeGraphValidator
import com.dungeonMaster.geography.RegionalTerrainResult

/** Spillway route measurement and lake connectivity validation for one transfer. */
internal class ReplayLakeSpillwayExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val results: Map<RegionId, RegionalTerrainResult>,
    private val lakeMeasurements: ReplayLakeMeasurement,
    private val artifacts: ReplayArtifacts
) {
    fun export(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        terms: LakeFragmentTerms
    ) {
        val regionalLakeGraphValid = result.regionalLakeGraph?.let { RegionalLakeGraphValidator.validate(it).valid } ?: false
        artifacts.lakeInflowRows += listOf(seedContext.seed, transferId, region, lakeId, terms.measuredLakeInflow,
            "lake-node:$lakeId", lake.parentCellsRoutingToLake.size, regionalLakeGraphValid)
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        val flags = spillwayFlags(region, result, lakeId, lake, terms)
        exportSpillwayRow(region, result, lakeId, lake, flags)
        exportConnectivityRow(region, lakeId, lake, terms, flags, regionalLakeGraphValid)
    }

    private data class SpillwayFlags(
        val authoritativeOutflow: Double,
        val measuredOutflow: Double?,
        val outletChild: Int?,
        val spillwayEdgeValid: Boolean,
        val logicalCascadeValid: Boolean,
        val physicalCascadeHandoffValid: Boolean,
        val remoteSpillwayEdgeValid: Boolean,
        val status: String
    )

    private fun spillwayFlags(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        terms: LakeFragmentTerms
    ): SpillwayFlags {
        val authoritativeOutflow = lake.outgoingLakeEdges.sumOf { it.annualVolumeM3 }
        val outletChild = result.lakeSpillwayOutletChildByLake[lakeId]
        val spillwayEdgeValid = spillwayEdgeValid(lakeId, result, outletChild, terms.measuredOutflow)
        val logicalCascadeEdges = lake.outgoingLakeEdges.filter { it.to.startsWith("lake-node:") }
        val logicalCascadeValid = logicalCascadeEdges.isNotEmpty() && logicalCascadeEdges.all { authoritative ->
            result.regionalLakeGraph?.edges?.any { regional ->
                regional.id == authoritative.id && regional.kind == com.dungeonMaster.geography.RegionalLakeEdgeKind.LAKE_CASCADE &&
                    regional.fromNode == "lake-node:$lakeId" && regional.toNode == authoritative.to &&
                    kotlin.math.abs(regional.annualVolumeM3PerYear - authoritative.annualVolumeM3) <= 1.0
            } == true
        }
        val physicalCascadeHandoffValid = physicalCascadeHandoffValid(lakeId, result, logicalCascadeEdges)
        val spatialOutlet = lake.outgoingLakeEdges.singleOrNull { edge ->
            edge.to.startsWith("cell:") || edge.to.startsWith("ocean:") || edge.to.startsWith("boundary:")
        }
        val remoteSpillwayEdgeValid = remoteSpillwayEdgeValid(lakeId, spatialOutlet, authoritativeOutflow)
        val status = spillwayStatus(lake, region, authoritativeOutflow, terms.measuredOutflow, spillwayEdgeValid,
            logicalCascadeValid, physicalCascadeHandoffValid, remoteSpillwayEdgeValid)
        return SpillwayFlags(authoritativeOutflow, terms.measuredOutflow, outletChild, spillwayEdgeValid,
            logicalCascadeValid, physicalCascadeHandoffValid, remoteSpillwayEdgeValid, status)
    }

    private fun exportSpillwayRow(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        flags: SpillwayFlags
    ) {
        val independentLakeBalance = lakeMeasurements.measurement(lakeId).balance
        val independentOutflow = independentLakeBalance?.measuredOutflowM3PerYear
        artifacts.spillwayRows += listOf(seedContext.seed, transferId, region, lakeId, lake.spillwayParentCells?.first ?: "",
            lake.spillwayParentCells?.second ?: "", lake.spillwayDestinationParentCell ?: "",
            flags.outletChild ?: "", flags.authoritativeOutflow, flags.measuredOutflow ?: "", flags.status,
            flags.spillwayEdgeValid, flags.logicalCascadeValid, flags.physicalCascadeHandoffValid, flags.remoteSpillwayEdgeValid,
            result.lakeSpillwayOutletNodeByLake[lakeId].orEmpty(),
            independentOutflow ?: "",
            independentOutflow?.minus(flags.authoritativeOutflow) ?: "",
            independentLakeBalance?.measurementCompleteness ?: "INDEPENDENT_MEASUREMENT_UNAVAILABLE")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (independentLakeBalance?.passed != true || flags.status !in setOf("PASS", "PASS_TERMINAL_LAKE",
                "PASS_LOGICAL_LAKE_CASCADE", "PASS_CROSS_REGION_LAKE_CASCADE", "PASS_REMOTE_OUTLET_REGION"))
            artifacts.failureRows += listOf(seedContext.seed, transferId, region, "regional spillway", "actual outlet measurement",
                independentLakeBalance?.measurementCompleteness ?: flags.status,
                flags.authoritativeOutflow, independentOutflow ?: "", "1 m3/year",
                "lake=$lakeId outlet_node=${result.lakeSpillwayOutletNodeByLake[lakeId].orEmpty()}")
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportConnectivityRow(
        region: RegionId,
        lakeId: String,
        lake: RegionalLakeContract,
        terms: LakeFragmentTerms,
        flags: SpillwayFlags,
        regionalLakeGraphValid: Boolean
    ) {
        artifacts.lakeConnectivityRows += listOf(seedContext.seed, transferId, region, lakeId, lake.physicalParentCells.size,
            "lake-node:$lakeId", terms.measuredLakeInflow,
            lake.outgoingLakeEdges.joinToString("|") { "${it.id}:${it.to}->${it.annualVolumeM3}" },
            lake.upstreamLakeIds.sorted().joinToString("|"), lake.downstreamLakeIds.sorted().joinToString("|"),
            when {
                !regionalLakeGraphValid -> "INVALID_REGIONAL_LAKE_GRAPH"
                lake.physicalParentCells.isEmpty() -> "NO_LOCAL_LAKE_FRAGMENT"
                lake.terminal -> "TERMINAL_LAKE_VALID"
                flags.spillwayEdgeValid -> "SPILLWAY_ROUTE_VALID"
                flags.logicalCascadeValid -> "LOGICAL_LAKE_CASCADE_VALID"
                flags.physicalCascadeHandoffValid -> "CROSS_REGION_LAKE_CASCADE_VALID"
                flags.remoteSpillwayEdgeValid -> "REMOTE_SPILLWAY_ROUTE_VALID"
                else -> "SPILLWAY_ROUTE_UNRESOLVED"
            })
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun spillwayEdgeValid(
        lakeId: String,
        result: RegionalTerrainResult,
        outletChild: Int?,
        measuredOutflow: Double?
    ): Boolean = outletChild != null && result.regionalLakeGraph?.edges?.any { edge ->
        edge.kind == com.dungeonMaster.geography.RegionalLakeEdgeKind.SPILLWAY_OUTFLOW &&
            edge.fromNode == "lake-node:$lakeId" &&
            edge.toNode == "cell:$outletChild" && measuredOutflow != null &&
            kotlin.math.abs(edge.annualVolumeM3PerYear - measuredOutflow) <= 1.0
    } == true

    private fun physicalCascadeHandoffValid(
        lakeId: String,
        result: RegionalTerrainResult,
        logicalCascadeEdges: List<com.dungeonMaster.geography.EffectiveFlowEdge>
    ): Boolean = logicalCascadeEdges.isNotEmpty() &&
        result.lakeSpillwayOutletNodeByLake[lakeId]?.startsWith("port:") == true &&
        logicalCascadeEdges.all { authoritative ->
            val portNode = result.lakeSpillwayOutletNodeByLake.getValue(lakeId)
            val crossingId = portNode.removePrefix("port:")
            val sourceEdge = result.regionalLakeGraph?.edges?.singleOrNull { edge ->
                edge.fromNode == "lake-node:$lakeId" && edge.toNode == portNode &&
                    edge.kind == com.dungeonMaster.geography.RegionalLakeEdgeKind.SPILLWAY_OUTFLOW
            }
            val destinationResult = results.values.firstOrNull { candidate ->
                candidate.physicalBoundaryPorts.any { it.crossingId == crossingId && it.direction == "IN" }
            }
            val targetEdge = destinationResult?.regionalLakeGraph?.edges?.singleOrNull { edge ->
                edge.fromNode == portNode && edge.kind == com.dungeonMaster.geography.RegionalLakeEdgeKind.PHYSICAL_PORT
            }
            sourceEdge != null && targetEdge != null && destinationResult?.status == "PASS" &&
                kotlin.math.abs(sourceEdge.annualVolumeM3PerYear - authoritative.annualVolumeM3) <= 1.0 &&
                targetEdge.annualVolumeM3PerYear + 1.0 >= authoritative.annualVolumeM3 &&
                ReplayGraphPaths.graphHasPathAcrossRegions(results.values,
                    "${destinationResult.region}:${targetEdge.toNode}", authoritative.to)
        }

    private fun remoteSpillwayEdgeValid(
        lakeId: String,
        spatialOutlet: com.dungeonMaster.geography.EffectiveFlowEdge?,
        authoritativeOutflow: Double
    ): Boolean {
        val remoteOutletParent = spatialOutlet?.to?.substringAfter(':')?.toIntOrNull()
        val remoteOutletRegion = remoteOutletParent?.takeIf { it in seedContext.partition.ownership.byCell.indices }
            ?.let(seedContext.partition.ownership::owner)
        val remoteOutletResult = remoteOutletRegion?.let(results::get)
        val remoteOutletChild = remoteOutletParent?.let { remoteOutletResult?.parentCellToChild?.get(it) }
        val remoteMeasuredOutflow = remoteOutletResult?.lakeSpillwayOutflowM3PerYear?.get(lakeId)
        return remoteOutletResult?.status == "PASS" && remoteOutletChild != null &&
            remoteOutletResult.regionalLakeGraph?.edges?.any { edge ->
                edge.kind == com.dungeonMaster.geography.RegionalLakeEdgeKind.SPILLWAY_OUTFLOW &&
                    edge.fromNode == "lake-node:$lakeId" &&
                    edge.toNode == "cell:$remoteOutletChild" && remoteMeasuredOutflow != null &&
                    kotlin.math.abs(edge.annualVolumeM3PerYear - remoteMeasuredOutflow) <= 1.0
            } == true && remoteMeasuredOutflow != null &&
            kotlin.math.abs(remoteMeasuredOutflow - authoritativeOutflow) <= 1.0
    }

    private fun spillwayStatus(
        lake: RegionalLakeContract,
        region: RegionId,
        authoritativeOutflow: Double,
        measuredOutflow: Double?,
        spillwayEdgeValid: Boolean,
        logicalCascadeValid: Boolean,
        physicalCascadeHandoffValid: Boolean,
        remoteSpillwayEdgeValid: Boolean
    ): String = when {
        lake.physicalParentCells.isEmpty() -> "NO_LOCAL_LAKE_FRAGMENT"
        lake.terminal && lake.spillwayParentCells == null -> "PASS_TERMINAL_LAKE"
        spillwayEdgeValid && measuredOutflow != null &&
            kotlin.math.abs(measuredOutflow - authoritativeOutflow) <= 1.0 -> "PASS"
        logicalCascadeValid -> "PASS_LOGICAL_LAKE_CASCADE"
        physicalCascadeHandoffValid -> "PASS_CROSS_REGION_LAKE_CASCADE"
        remoteSpillwayEdgeValid -> "PASS_REMOTE_OUTLET_REGION"
        lake.spillwayDestinationParentCell?.let { seedContext.partition.ownership.owner(it) != region } == true -> "OUTLET_NOT_LOCAL"
        else -> "FAIL_SPILLWAY_ROUTE"
    }

}
