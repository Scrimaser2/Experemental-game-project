package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.AdaptiveFlowPath
import com.dungeonMaster.geography.AdaptiveRefinementPatch
import com.dungeonMaster.geography.RefinedCellId
import com.dungeonMaster.geography.TypedAdaptiveConnectorRoute

/**
 * Completed routing outputs transferred from a single-use workspace. Mutable primitive arrays
 * and collections are intentionally adopted without copying; the workspace drops every alias at
 * publication and downstream generation treats these values as read-only. Snapshot assembly
 * retains its pre-existing defensive-copy boundaries.
 */
internal class RegionalResolvedRoutes internal constructor(
    val mandatoryDownstream: MutableMap<Int, Int>,
    val inheritedRiverCells: MutableSet<Int>,
    val transitPathCells: MutableSet<Int>,
    val adaptivePatches: MutableList<AdaptiveRefinementPatch>,
    val adaptiveFlowPaths: MutableList<AdaptiveFlowPath>,
    val typedAdaptiveConnectorRoutes: MutableList<TypedAdaptiveConnectorRoute>,
    val adaptiveRoutingEntryByPort: MutableMap<String, Int>,
    val adaptiveConnectorPathByPort: MutableMap<String, List<RefinedCellId>>
)

internal data class RegionalRoutingEvidence(
    val searchBudgetExhausted: Boolean,
    val lastPathSearchDiagnostic: String,
    val fixedDownstream: Map<Int, Int>,
    val drainageRepairDiagnostic: String?
)

internal class RegionalRoutingResult internal constructor(
    private val ownership: RegionalRouteOwnershipState,
    private val sources: RegionalRoutingSourceState,
    private val ports: RegionalRoutingPortState,
    val routes: RegionalResolvedRoutes,
    val evidence: RegionalRoutingEvidence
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
    val mandatoryDownstream get() = routes.mandatoryDownstream
    val inheritedRiverCells get() = routes.inheritedRiverCells
    val transitPathCells get() = routes.transitPathCells
    val adaptivePatches get() = routes.adaptivePatches
    val adaptiveFlowPaths get() = routes.adaptiveFlowPaths
    val typedAdaptiveConnectorRoutes get() = routes.typedAdaptiveConnectorRoutes
    val adaptiveRoutingEntryByPort get() = routes.adaptiveRoutingEntryByPort
    val adaptiveConnectorPathByPort get() = routes.adaptiveConnectorPathByPort
    val searchBudgetExhausted get() = evidence.searchBudgetExhausted
    val lastPathSearchDiagnostic get() = evidence.lastPathSearchDiagnostic
    val fixedDownstream get() = evidence.fixedDownstream
    val drainageRepairDiagnostic get() = evidence.drainageRepairDiagnostic
}
