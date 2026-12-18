package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.PhysicalCellInventory
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeContract
import com.dungeonMaster.geography.RegionalTerrainResult

internal data class LakeFragmentTerms(
        val floodedArea: Double,
        val accountingIn: Double,
        val accountingOut: Double,
        val physicalIn: Double,
        val physicalOut: Double,
        val measuredLakeInflow: Double,
        val measuredOutflow: Double?,
        val measuredFragmentResidual: Double
    )

/** Per-lake fragment accounting, inflow/spillway/connectivity validation and contract rows. */
internal class ReplayLakeContractExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val results: Map<RegionId, RegionalTerrainResult>,
    private val lakeMeasurements: ReplayLakeMeasurement,
    private val artifacts: ReplayArtifacts
) {

    fun exportLake(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        inventoryByCell: Map<Int, PhysicalCellInventory>,
        role: String
    ) {
        val terms = fragmentTerms(result, lakeId, lake, inventoryByCell)
        spillwayExports.export(region, result, lakeId, lake, terms)
        exportLakeContractRow(region, result, lakeId, lake, terms, inventoryByCell, role)
        exportFragmentRow(region, lakeId, lake, terms)
        exportProvenanceRows(region, result, lakeId, lake, inventoryByCell)
        exportParentChildRows(region, result, lakeId, lake)
    }

    private val spillwayExports = ReplayLakeSpillwayExports(seedContext, transferId, results, lakeMeasurements, artifacts)

    private fun fragmentTerms(
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        inventoryByCell: Map<Int, PhysicalCellInventory>
    ): LakeFragmentTerms {
        val floodedArea = lake.parentCellFloodedFractions.entries.sumOf { (cell, fraction) ->
            (inventoryByCell[cell]?.physicalAreaM2 ?: 0.0) * fraction
        }
        val accountingIn = lake.importedLakeInflows.sumOf { it.annualVolumeM3 }
        val accountingOut = lake.lakeAccountingTransfers.filter { it.fromRegion == result.region }
            .sumOf { it.annualVolumeM3 }
        val physicalIn = lake.physicalInflowCrossings.sumOf { it.annualVolumeM3 }
        val physicalOut = lake.physicalOutflowCrossings.sumOf { it.annualVolumeM3 }
        val measuredLakeInflow = result.lakeInflowByLakeM3PerYear[lakeId] ?: 0.0
        val directlyRoutedOutflow = result.lakeSpillwayOutflowM3PerYear[lakeId]
        // When the lake's authoritative spillway is owned by another region,
        // reconstruct this fragment's actual discharge from measured routed
        // inflow, local lake P-loss, accounting inflow/outflow and physical
        // crossings. This is a source balance, not the authoritative expected
        // edge volume copied into a measurement column.
        val reconstructedFragmentOutflow = measuredLakeInflow + lake.lakePrecipitationM3PerYear -
            lake.lakeLossesM3PerYear + accountingIn - accountingOut - physicalOut
        val hasLocalLakeTerms = measuredLakeInflow > 1.0 ||
            lake.lakePrecipitationM3PerYear > 1.0 || lake.lakeLossesM3PerYear > 1.0 ||
            accountingIn > 1.0 || accountingOut > 1.0 || physicalIn > 1.0 || physicalOut > 1.0
        val measuredOutflow = if (hasLocalLakeTerms) directlyRoutedOutflow
            ?: reconstructedFragmentOutflow.takeIf {
                !lake.terminal && lake.outgoingLakeEdges.isNotEmpty() && it > 1.0
            } else null
        // The authoritative regional residual already includes graph inlet
        // and spillway terms. Local routed-flow measurements below are an
        // independent route check, so including them in this balance would
        // count the same authoritative graph edge twice.
        val measuredFragmentResidual = lake.accountingResidualM3PerYear + accountingIn - accountingOut
        return LakeFragmentTerms(floodedArea, accountingIn, accountingOut, physicalIn, physicalOut,
            measuredLakeInflow, measuredOutflow, measuredFragmentResidual)
    }

    private fun exportLakeContractRow(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        terms: LakeFragmentTerms,
        inventoryByCell: Map<Int, PhysicalCellInventory>,
        role: String
    ) {
        val lakeNode = "lake-node:$lakeId"
        val incoming = seedContext.graph.edges.filter { it.to == lakeNode }
        val outgoing = seedContext.graph.edges.filter { it.from == lakeNode }
        val spillway = lake.spillwayParentCells
        val lakeRouteSourceCells = lake.parentCellsRoutingToLake.sorted()
        val lakeRouteSources = lakeRouteSourceCells.mapNotNull(inventoryByCell::get)
            .map(com.dungeonMaster.geography.PhysicalWaterTermSplitter::split)
        artifacts.lakeContractRows += listOf(seedContext.seed, transferId, region, role, result.status,
            result.message.orEmpty(), lakeId,
            lake.authoritativeSurfaceElevationM, lake.terminal, spillway?.first ?: "", spillway?.second ?: "",
            lake.spillwayDestinationParentCell ?: "", lake.parentCellFloodedFractions.size,
            lake.accountingParentCells.size, terms.floodedArea,
            lake.lakePrecipitationM3PerYear, lake.lakeLossesM3PerYear, terms.accountingIn,
            lakeRouteSourceCells.joinToString("|"), lakeRouteSources.sumOf { it.landPrecipitationM3PerYear },
            lakeRouteSources.sumOf { it.landLossesM3PerYear }, lakeRouteSources.sumOf { it.landNetRunoffM3PerYear },
            lake.lakeAccountingTransfers.joinToString("|") { "${it.id}:${it.fromRegion}>${it.toRegion}:${it.annualVolumeM3}" },
            lake.physicalInflowCrossings.joinToString("|") { "${it.id}:${it.fromCell}>${it.toCell}:${it.annualVolumeM3}" },
            lake.physicalOutflowCrossings.joinToString("|") { "${it.id}:${it.fromCell}>${it.toCell}:${it.annualVolumeM3}" },
            incoming.joinToString("|") { "${it.id}:${it.from}->${it.to}:${it.annualVolumeM3}" },
            outgoing.joinToString("|") { "${it.id}:${it.from}->${it.to}:${it.annualVolumeM3}" },
            lake.upstreamLakeIds.sorted().joinToString("|"), lake.downstreamLakeIds.sorted().joinToString("|"))
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportFragmentRow(region: RegionId, lakeId: String, lake: RegionalLakeContract, terms: LakeFragmentTerms) {
        artifacts.lakeFragmentRows += listOf(seedContext.seed, transferId, region, lakeId,
            lake.physicalParentCells.size,
            lake.parentCellFloodedFractions.size, lake.lakePrecipitationM3PerYear, lake.lakeLossesM3PerYear,
            terms.accountingIn, terms.accountingOut, lake.accountingResidualM3PerYear,
            terms.measuredLakeInflow, terms.measuredOutflow ?: "", terms.measuredFragmentResidual,
            terms.physicalIn, terms.physicalOut, lake.authoritativeSurfaceElevationM)
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
    }

    private fun exportProvenanceRows(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        inventoryByCell: Map<Int, PhysicalCellInventory>
    ) {
        val scope = lakeMeasurements.measurement(lakeId).scope
        lake.accountingParentCells.sorted().forEach lakeCell@ { cell ->
            val item = inventoryByCell[cell] ?: return@lakeCell
            artifacts.lakeProvenanceRows += listOf(seedContext.seed, transferId, region, lakeId, cell, region,
                item.floodedFraction, item.physicalAreaM2, item.lakePrecipitationM3PerYear,
                item.lakeLossesM3PerYear, item.precipitationM3PerYear - item.lakePrecipitationM3PerYear,
                item.lossesM3PerYear - item.lakeLossesM3PerYear,
                when {
                    region in scope.generatedRegions && result.status == "PASS" -> "GENERATED_REGION_IN_DECLARED_LAKE_SCOPE"
                    region in scope.externalRegions -> "EXTERNAL_UNMEASURED_REGION"
                    else -> "OUTSIDE_OR_FAILED_DECLARED_LAKE_SCOPE"
                }, result.status, lakeMeasurements.measurement(lakeId).balance.measurementCompleteness,
                scope.externalRegions.size, scope.failedRegions.size)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportParentChildRows(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract
    ) {
        lake.parentCellFloodedFractions.toSortedMap().forEach { (cell, fraction) ->
            val child = result.parentCellToChild[cell]
            val anchor = child?.let { result.routingAnchorByChild?.getOrNull(it) }
            val physicalLakeChild = cell.takeIf { seedContext.graph.floodedLakeByCell[it] == "lake-node:$lakeId" }
                ?.let { result.parentCellToChild[it] }
            val expectedTerminal = child?.let { result.expectedTerminalByChild?.getOrNull(it) }
            artifacts.lakeParentChildRows += listOf(seedContext.seed, transferId, region, lakeId, cell,
                seedContext.partition.ownership.owner(cell), fraction, child ?: "", anchor ?: "", physicalLakeChild ?: "",
                expectedTerminal ?: "", anchor?.let { result.logicalDestinationByAnchor[it] } ?: "",
                seedContext.graph.routingReceivers.getOrNull(cell) ?: -1)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }
}
