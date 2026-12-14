package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

/** Coupled routing-state changes caused by external lake ports and authoritative lake cascades. */
internal class RegionalLakeSpillwayPreparation {
    fun importExternalSpillways(input: RegionalLakeExternalSpillwayInput) {
        input.spillways.sortedBy { it.lakeId }.forEach { spillway ->
            require(spillway.outletParentCell in input.ownership.byCell.indices &&
                input.ownership.owner(spillway.outletParentCell) == input.region) {
                "Lake ${spillway.lakeId} spillway outlet ${spillway.outletParentCell} is not owned by ${input.region}"
            }
            if (spillway.lakeId in input.localTerminalLakeIds) return@forEach
            val child = input.childForParent(spillway.outletParentCell)
            input.importedByChild[child] = (input.importedByChild[child] ?: 0.0) + spillway.annualVolumeM3PerYear
            input.terminals += child
            input.expectedByTerminal[child] = (input.expectedByTerminal[child] ?: 0.0) + spillway.annualVolumeM3PerYear
            input.externalInflowByLake[spillway.lakeId] = spillway.annualVolumeM3PerYear
            input.outflowByLake[spillway.lakeId] = spillway.annualVolumeM3PerYear
            input.outletChildByLake[spillway.lakeId] = child
        }
    }

    fun attributeCascadeCrossings(
        cascades: List<RegionalLakeCascadeTransfer>,
        partition: RegionalPartitionResult,
        region: RegionId,
        outgoingTransfers: List<PhysicalBoundaryTransfer>,
        cascadeOutflowByCrossing: MutableMap<String, Double>,
        outflowByLake: MutableMap<String, Double>,
        outletNodeByLake: MutableMap<String, String>
    ) {
        cascades.filter { transfer ->
            transfer.spillwayParentCell != null && transfer.outletParentCell != null &&
                transfer.parentRasterPath.size >= 2 &&
                transfer.spillwayParentCell in partition.ownership.byCell.indices &&
                transfer.parentRasterPath.all { it in partition.ownership.byCell.indices } &&
                transfer.parentRasterPath.zipWithNext().any { (from, to) ->
                    partition.ownership.owner(from) == region && partition.ownership.owner(from) != partition.ownership.owner(to)
                }
        }.sortedBy { it.id }.forEach { transfer ->
            val outgoingTransferById = outgoingTransfers.associateBy { it.id }
            val routeCrossings = transfer.parentRasterPath.zipWithNext().mapNotNull { (from, to) ->
                val id = "raster:$from:$to"
                outgoingTransferById[id]?.let { crossing -> id to crossing }
            }
            routeCrossings.forEach { (id, crossing) ->
                require(crossing.annualVolumeM3 + 1.0 >= transfer.annualVolumeM3PerYear) {
                    "Lake cascade ${transfer.id} exceeds physical crossing $id: " +
                        "${transfer.annualVolumeM3PerYear} vs ${crossing.annualVolumeM3} m³/year"
                }
                val portId = "${crossing.id}#crossing:0"
                cascadeOutflowByCrossing[portId] = transfer.annualVolumeM3PerYear
                val sourceRegion = transfer.spillwayParentCell?.let(partition.ownership::owner)
                if (sourceRegion == region && transfer.fromLakeId !in outletNodeByLake) {
                    outflowByLake[transfer.fromLakeId] = transfer.annualVolumeM3PerYear
                    outletNodeByLake[transfer.fromLakeId] = "port:$portId"
                }
            }
        }
    }
}

internal data class RegionalLakeExternalSpillwayInput(
    val spillways: List<RegionalLakeSpillwayImport>,
    val ownership: RegionOwnership,
    val region: RegionId,
    val childForParent: (Int) -> Int,
    val localTerminalLakeIds: Collection<String>,
    val importedByChild: MutableMap<Int, Double>,
    val terminals: MutableSet<Int>,
    val expectedByTerminal: MutableMap<Int, Double>,
    val externalInflowByLake: MutableMap<String, Double>,
    val outflowByLake: MutableMap<String, Double>,
    val outletChildByLake: MutableMap<String, Int>
)
