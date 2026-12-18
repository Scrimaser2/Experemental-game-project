package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionalHydrologyContract
import java.security.MessageDigest

/** Regional hydrology contract digest. Append order is the compatibility contract. */
internal object ReplayContractHash {
    fun hashContract(contract: RegionalHydrologyContract, spatialHash: String): String {
        val payload = buildString {
            appendContractTransfers(this, contract, spatialHash)
            appendContractCells(this, contract)
            appendContractTermsAndLakeHeaders(this, contract)
            appendContractRegionalLakes(this, contract)
            appendContractFootprints(this, contract)
        }
        return MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun appendContractTransfers(payload: StringBuilder, contract: RegionalHydrologyContract, spatialHash: String) {
        payload.append(
            "$spatialHash|${contract.region}|${contract.seed}|${contract.generatorVersion}|" +
                "${contract.authoritativeGraphIdentity}|"
        )
        payload.append("${contract.localPhysicalSourceBudgetM3.toBits()}|${contract.localNetRunoffBudgetM3PerYear.toBits()}\n")
        contract.physicalBoundaryConstraints.sortedBy { it.id }.forEach { t ->
            payload.append(
                "X|${t.id}|${t.fromCell}|${t.toCell}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}|" +
                    "${t.crossingX_M.toBits()}|${t.crossingY_M.toBits()}|"
            )
            t.crossings.forEachIndexed { i, c ->
                payload.append("$i:${c.fromRegion}>${c.toRegion}@${c.crossingX_M.toBits()},${c.crossingY_M.toBits()};")
            }
            payload.append("\n")
        }
    }

    private fun appendContractCells(payload: StringBuilder, contract: RegionalHydrologyContract) {
        contract.parentCellIds.sorted().forEach { cell ->
            payload.append("C|$cell|${contract.parentOwnership[cell]}|${contract.originalParentElevationsM[cell]?.toBits()}|")
            payload.append("${contract.conditionedParentElevationsM[cell]?.toBits()}|${contract.internalEffectiveDrainageTopology[cell]}|")
            payload.append("${contract.authoritativeLakeDestinationByParentCell[cell]}|")
            payload.append("${contract.parentDrainageDestinations[cell]}\n")
        }
    }

    private fun appendContractTermsAndLakeHeaders(payload: StringBuilder, contract: RegionalHydrologyContract) {
        contract.physicalTermsByParentCell.sortedBy { it.parentCell }.forEach { t ->
            payload.append(
                "S|${t.parentCell}|${t.precipitationM3PerYear.toBits()}|${t.lossesM3PerYear.toBits()}|" +
                    "${t.netRunoffM3PerYear.toBits()}|"
            )
            payload.append("${t.floodedFraction.toBits()}|${t.lakeId}|${t.landPrecipitationM3PerYear.toBits()}|")
            payload.append(
                "${t.landLossesM3PerYear.toBits()}|${t.lakePrecipitationM3PerYear.toBits()}|" +
                    "${t.lakeLossesM3PerYear.toBits()}\n"
            )
        }
        contract.authoritativeLakeSurfaceElevationM.toSortedMap().forEach { (lake, elevation) ->
            payload.append("L|$lake|${elevation.toBits()}\n")
        }
        contract.spillwayGeometry.toSortedMap().forEach { (lake, edge) ->
            payload.append("W|$lake|${edge.first}|${edge.second}\n")
        }
        contract.accountingOnlyTransfers.sortedBy { it.id }.forEach { t ->
            payload.append("A|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n")
        }
    }

    private fun appendContractRegionalLakes(payload: StringBuilder, contract: RegionalHydrologyContract) {
        contract.regionalLakes.toSortedMap().forEach { (id, lake) ->
            payload.append("RL|$id|${lake.authoritativeSurfaceElevationM.toBits()}|${lake.lakePrecipitationM3PerYear.toBits()}|")
            payload.append("${lake.lakeLossesM3PerYear.toBits()}|${lake.accountingResidualM3PerYear.toBits()}|")
            payload.append("${lake.terminal}|${lake.spillwayParentCells}|${lake.spillwayDestinationParentCell}\n")
            lake.parentCellFloodedFractions.toSortedMap().forEach { (cell, fraction) ->
                payload.append("RF|$cell|${fraction.toBits()}\n")
            }
            lake.physicalParentCells.sorted().forEach { cell -> payload.append("RP|$cell|${lake.parentCellOwnership[cell]}\n") }
            lake.accountingParentCells.sorted().forEach { cell -> payload.append("RAC|$cell\n") }
            lake.parentCellsRoutingToLake.sorted().forEach { cell -> payload.append("RROUTE|$cell\n") }
            lake.importedLakeInflows.sortedBy { it.id }.forEach { t ->
                payload.append("RI|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n")
            }
            lake.lakeAccountingTransfers.sortedBy { it.id }.forEach { t ->
                payload.append("RA|${t.id}|${t.fromRegion}|${t.toRegion}|${t.annualVolumeM3.toBits()}\n")
            }
            lake.physicalInflowCrossings.sortedBy { it.id }.forEach { t ->
                payload.append("RCI|${t.id}|${t.fromCell}|${t.toCell}|${t.annualVolumeM3.toBits()}\n")
            }
            lake.physicalOutflowCrossings.sortedBy { it.id }.forEach { t ->
                payload.append("RCO|${t.id}|${t.fromCell}|${t.toCell}|${t.annualVolumeM3.toBits()}\n")
            }
            lake.incomingLakeEdges.sortedBy { it.id }.forEach { e ->
                payload.append("REI|${e.id}|${e.from}|${e.to}|${e.annualVolumeM3.toBits()}|${e.type}\n")
            }
            lake.outgoingLakeEdges.sortedBy { it.id }.forEach { e ->
                payload.append("REO|${e.id}|${e.from}|${e.to}|${e.annualVolumeM3.toBits()}|${e.type}\n")
            }
            lake.upstreamLakeIds.sorted().forEach { payload.append("RU|$it\n") }
            lake.downstreamLakeIds.sorted().forEach { payload.append("RD|$it\n") }
        }
    }

    private fun appendContractFootprints(payload: StringBuilder, contract: RegionalHydrologyContract) {
        contract.refinedLakeFootprints.toSortedMap().forEach { (id, footprint) ->
            payload.append("FP|$id|${footprint.authoritativeFloodedAreaM2.toBits()}|${footprint.refinedFloodedAreaM2.toBits()}|")
            payload.append("${footprint.absoluteAreaDiscrepancyM2.toBits()}|${footprint.connectedComponents}|")
            payload.append("${footprint.fractionalShorelineCellCount}|${footprint.regionBoundaryIntersectionCount}|${footprint.geometryValid}\n")
            footprint.authoritativeParentFractions.toSortedMap().forEach { (cell, fraction) ->
                payload.append("FPA|$cell|${fraction.toBits()}\n")
            }
            footprint.parentCellOwnership.toSortedMap().forEach { (cell, owner) ->
                payload.append("FPO|$cell|$owner\n")
            }
            footprint.floodedCoverageByL1Cell.toSortedMap().forEach { (cell, fraction) ->
                payload.append("FPL1|$cell|${fraction.toBits()}\n")
            }
        }
    }
}
