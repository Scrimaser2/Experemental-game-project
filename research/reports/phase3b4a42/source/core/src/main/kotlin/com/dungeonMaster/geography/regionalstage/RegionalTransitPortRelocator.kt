package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.SpatialTransferProjector

/** Selects and applies the existing bounded four-cell transit-port relocation policy. */
internal class RegionalTransitPortRelocator(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace
) {
    fun localSourcesCompatible(cell: Int, target: Int): Boolean =
        workspace.physicalSourceParentsByChild[cell].isNotEmpty() &&
            workspace.physicalSourceParentsByChild[cell].all { parent ->
                val anchor = input.parentToChild[parent]
                workspace.expectedTerminalByAnchor[anchor] == target
            }

    fun relocate(
        portId: String,
        oldCell: Int,
        target: Int,
        transitVolumeM3PerYear: Double,
        entry: Boolean,
        diagnostics: MutableList<String>
    ): Int? {
        val port = input.spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
        val excluded = excludedCells(portId, oldCell, target, entry)
        diagnostics += diagnostic(portId, port, oldCell, excluded)
        val candidate = SpatialTransferProjector.assignDistinctBoundaryCells(
            listOf(port), input.bounds, input.width, input.height, input.cellSizeM, excluded,
            maximumDistanceInCells = 4.0
        )?.get(portId) ?: return null
        if (candidate == oldCell) return null
        workspace.relocateTransitPort(portId, oldCell, candidate, transitVolumeM3PerYear, entry)
        return candidate
    }

    private fun excludedCells(portId: String, oldCell: Int, target: Int, entry: Boolean): Set<Int> =
        (0 until workspace.expectedTerminalByChild.size).filterTo(hashSetOf()) { cell ->
            val sourceConflict = workspace.localRunoff[cell] > 0.0 && if (entry)
                !localSourcesCompatible(cell, target)
            else workspace.physicalSourceParentsByChild[cell].any { parent ->
                workspace.expectedTerminalByAnchor[input.parentToChild[parent]] != cell
            }
            val claimedElsewhere = workspace.crossingChild.any { (id, assigned) ->
                id != portId && assigned == cell
            }
            val occupiedByOtherFlow = (workspace.imported[cell] ?: 0.0) > 0.0 ||
                (cell in workspace.terminals && cell != oldCell)
            sourceConflict || claimedElsewhere || occupiedByOtherFlow
        }

    private fun diagnostic(
        portId: String,
        port: com.dungeonMaster.geography.SpatialBoundaryPort,
        oldCell: Int,
        excluded: Set<Int>
    ): String {
        val outsideX = when {
            port.xM < input.bounds.minX -> input.bounds.minX - port.xM
            port.xM > input.bounds.maxX -> port.xM - input.bounds.maxX
            else -> 0.0
        }
        val outsideY = when {
            port.yM < input.bounds.minY -> input.bounds.minY - port.yM
            port.yM > input.bounds.maxY -> port.yM - input.bounds.maxY
            else -> 0.0
        }
        val outsideDistance = kotlin.math.hypot(outsideX, outsideY)
        val available = SpatialTransferProjector.boundaryCellCandidates(
            port, input.bounds, input.width, input.height, input.cellSizeM, excluded, maximumDistanceInCells = 4.0
        )
        val geometricCandidates = SpatialTransferProjector.boundaryCellCandidates(
            port, input.bounds, input.width, input.height, input.cellSizeM, maximumDistanceInCells = 4.0
        )
        val blockedCandidates = geometricCandidates.filter { it in excluded }.joinToString(";") { cell ->
            val reasons = mutableListOf<String>()
            if (workspace.localRunoff[cell] > 0.0) reasons += "localRunoff=${workspace.localRunoff[cell]}->${
                workspace.physicalSourceParentsByChild[cell].mapNotNull {
                    workspace.expectedTerminalByAnchor[input.parentToChild[it]]
                }.distinct().sorted()
            }"
            if (workspace.crossingChild.any { (id, assigned) -> id != portId && assigned == cell }) {
                reasons += "claimedByOtherCrossing"
            }
            if ((workspace.imported[cell] ?: 0.0) > 0.0) reasons += "existingImportedFlow=${workspace.imported[cell]}"
            if (cell in workspace.terminals && cell != oldCell) reasons += "existingTerminal"
            "$cell:${reasons.joinToString("+")}"
        }
        return "$portId@(${port.xM},${port.yM}):regionBounds=(${input.bounds.minX},${input.bounds.minY},${input.bounds.maxX},${input.bounds.maxY})," +
            "distanceOutsideBounds=${outsideDistance}m,geometricCellsWithin_${input.cellSizeM * 4.0}m=${
                geometricCandidates.joinToString(";")
            }," +
            "eligible=${available.joinToString(";")},blocked=$blockedCandidates"
    }
}
