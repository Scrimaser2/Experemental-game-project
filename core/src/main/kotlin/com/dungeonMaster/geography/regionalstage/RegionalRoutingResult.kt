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
internal class RegionalRoutingResult internal constructor(
    val zoneAnchorByChild: IntArray,
    val expectedTerminalByChild: IntArray,
    val expectedTerminalByAnchor: MutableMap<Int, Int>,
    val terminals: MutableSet<Int>,
    val localRunoff: DoubleArray,
    val physicalSourceParentsByChild: Array<LinkedHashSet<Int>>,
    val expectedByTerminal: MutableMap<Int, Double>,
    val imported: MutableMap<Int, Double>,
    val crossingChild: MutableMap<String, Int>,
    val portChildByTransferId: MutableMap<String, Int>,
    val mandatoryDownstream: MutableMap<Int, Int>,
    val inheritedRiverCells: MutableSet<Int>,
    val boundaryPathDestination: IntArray,
    val transitRouteRequests: MutableList<ConflictAwareRegionalRouter.RouteRequest>,
    val transitPathCells: MutableSet<Int>,
    val adaptivePatches: MutableList<AdaptiveRefinementPatch>,
    val adaptiveFlowPaths: MutableList<AdaptiveFlowPath>,
    val typedAdaptiveConnectorRoutes: MutableList<TypedAdaptiveConnectorRoute>,
    val adaptiveRoutingEntryByPort: MutableMap<String, Int>,
    val adaptiveConnectorPathByPort: MutableMap<String, List<RefinedCellId>>,
    val searchBudgetExhausted: Boolean,
    val lastPathSearchDiagnostic: String,
    val fixedDownstream: Map<Int, Int>,
    val drainageRepairDiagnostic: String?
)
