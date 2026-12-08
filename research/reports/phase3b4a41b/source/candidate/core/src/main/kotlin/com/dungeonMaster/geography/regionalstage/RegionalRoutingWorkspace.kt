package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.AdaptiveFlowPath
import com.dungeonMaster.geography.AdaptiveRefinementPatch
import com.dungeonMaster.geography.RefinedCellId
import com.dungeonMaster.geography.TypedAdaptiveConnectorRoute

/**
 * Mutable state owned for one regional routing pass. Large arrays and collections are adopted
 * by reference from boundary/source preparation; this workspace does not copy them. The generator
 * creates it after authoritative destinations are known, routing components mutate it on the
 * generation thread, and snapshot assembly receives copied/published outputs after resolution.
 */
internal data class RegionalRouteOwnershipState(
    val zoneAnchorByChild: IntArray,
    val expectedTerminalByChild: IntArray,
    val expectedTerminalByAnchor: MutableMap<Int, Int>,
    val terminals: MutableSet<Int>
)

internal data class RegionalRoutingSourceState(
    val localRunoff: DoubleArray,
    val physicalSourceParentsByChild: Array<LinkedHashSet<Int>>,
    val expectedByTerminal: MutableMap<Int, Double>,
    val imported: MutableMap<Int, Double>
)

internal data class RegionalRoutingPortState(
    val crossingChild: MutableMap<String, Int>,
    val portChildByTransferId: MutableMap<String, Int>
)

internal class RegionalRoutingWorkspace(
    private val ownership: RegionalRouteOwnershipState,
    private val sources: RegionalRoutingSourceState,
    private val ports: RegionalRoutingPortState
) {
    val zoneAnchorByChild get() = ownership.zoneAnchorByChild
    val expectedTerminalByChild get() = ownership.expectedTerminalByChild
    val expectedTerminalByAnchor get() = ownership.expectedTerminalByAnchor
    val terminals get() = ownership.terminals
    val localRunoff get() = sources.localRunoff
    val physicalSourceParentsByChild get() = sources.physicalSourceParentsByChild
    val expectedByTerminal get() = sources.expectedByTerminal
    val imported get() = sources.imported
    val crossingChild get() = ports.crossingChild
    val portChildByTransferId get() = ports.portChildByTransferId
    val mandatoryDownstream: MutableMap<Int, Int> = linkedMapOf()
    val inheritedRiverCells: MutableSet<Int> = linkedSetOf()
    val boundaryPathDestination: IntArray = IntArray(expectedTerminalByChild.size) { -1 }
    val expectedTerminalsBeforeTransit: IntArray = expectedTerminalByChild.copyOf()
    val anchorsBeforeTransit: IntArray = zoneAnchorByChild.copyOf()
    val boundaryDestinationsBeforeTransit: IntArray = boundaryPathDestination.copyOf()
    val transitRouteRequests: MutableList<ConflictAwareRegionalRouter.RouteRequest> = mutableListOf()
    val transitPathCells: MutableSet<Int> = linkedSetOf()
    val adaptivePatches: MutableList<AdaptiveRefinementPatch> = mutableListOf()
    val adaptiveFlowPaths: MutableList<AdaptiveFlowPath> = mutableListOf()
    val typedAdaptiveConnectorRoutes: MutableList<TypedAdaptiveConnectorRoute> = mutableListOf()
    val adaptiveRoutingEntryByPort: MutableMap<String, Int> = linkedMapOf()
    val adaptiveConnectorPathByPort: MutableMap<String, List<RefinedCellId>> = linkedMapOf()
    var searchBudgetExhausted: Boolean = false
    var lastPathSearchDiagnostic: String = "NOT_RUN"

    fun embeddedDestination(startCell: Int): Int? {
        var at = startCell
        val seen = hashSetOf<Int>()
        while (at in mandatoryDownstream && seen.add(at)) at = mandatoryDownstream.getValue(at)
        return at.takeIf { it in terminals }
    }

    /** Keeps port ownership, imported/expected volume, and terminal membership in one mutation. */
    fun relocateTransitPort(
        portId: String,
        oldCell: Int,
        candidateCell: Int,
        volumeM3PerYear: Double,
        entry: Boolean
    ) {
        if (entry) {
            val remaining = (imported[oldCell] ?: 0.0) - volumeM3PerYear
            if (remaining <= 1e-9) imported.remove(oldCell) else imported[oldCell] = remaining
            imported[candidateCell] = (imported[candidateCell] ?: 0.0) + volumeM3PerYear
        } else {
            val remaining = (expectedByTerminal[oldCell] ?: 0.0) - volumeM3PerYear
            if (remaining <= 1e-9) expectedByTerminal.remove(oldCell) else expectedByTerminal[oldCell] = remaining
            if (oldCell !in expectedByTerminal) terminals.remove(oldCell)
            terminals += candidateCell
            expectedByTerminal[candidateCell] = (expectedByTerminal[candidateCell] ?: 0.0) + volumeM3PerYear
        }
        crossingChild[portId] = candidateCell
    }

    /** Retargets a parent boundary terminal and retires its now-unowned child cell together. */
    fun relocateParentTerminal(
        oldCell: Int,
        candidateCell: Int,
        portId: String,
        transferId: String,
        volumeM3PerYear: Double,
        width: Int
    ) {
        terminals.remove(oldCell)
        expectedByTerminal.remove(oldCell)
        terminals += candidateCell
        expectedByTerminal[candidateCell] = volumeM3PerYear
        crossingChild[portId] = candidateCell
        portChildByTransferId[transferId] = candidateCell
        expectedTerminalByAnchor.keys.toList().forEach { anchor ->
            if (expectedTerminalByAnchor[anchor] == oldCell) expectedTerminalByAnchor[anchor] = candidateCell
        }
        expectedTerminalByChild.indices.forEach { cell ->
            if (expectedTerminalByChild[cell] == oldCell) expectedTerminalByChild[cell] = candidateCell
            if (boundaryPathDestination[cell] == oldCell) boundaryPathDestination[cell] = candidateCell
        }
        zoneAnchorByChild[candidateCell] = candidateCell
        expectedTerminalByChild[candidateCell] = candidateCell
        expectedTerminalByAnchor[candidateCell] = candidateCell

        val retiredPortCell = expectedTerminalByChild.indices.filter { cell ->
            cell != oldCell && kotlin.math.abs(cell % width - oldCell % width) <= 1 &&
                kotlin.math.abs(cell / width - oldCell / width) <= 1 &&
                expectedTerminalByChild[cell] >= 0 && expectedTerminalByChild[cell] != candidateCell
        }.minWithOrNull(compareBy<Int>({
            kotlin.math.abs(it % width - oldCell % width) + kotlin.math.abs(it / width - oldCell / width)
        }, { it }))
        if (retiredPortCell != null && physicalSourceParentsByChild[oldCell].isEmpty() &&
            localRunoff[oldCell] == 0.0 && imported[oldCell] == null
        ) {
            expectedTerminalByChild[oldCell] = expectedTerminalByChild[retiredPortCell]
            zoneAnchorByChild[oldCell] = zoneAnchorByChild[retiredPortCell]
            boundaryPathDestination[oldCell] = boundaryPathDestination[retiredPortCell]
            mandatoryDownstream.remove(oldCell)
        }
    }
}
