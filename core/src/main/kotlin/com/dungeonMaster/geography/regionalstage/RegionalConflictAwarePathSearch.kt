package com.dungeonMaster.geography.regionalstage

/**
 * Regional destination and terminal eligibility adapter around the bounded path kernel.
 * The search borrows terrain arrays and fixed route edges for one call and mutates neither.
 */
internal class RegionalConflictAwarePathSearch {
    fun findPath(
        start: Int,
        end: Int,
        destination: Int,
        destinations: IntArray,
        input: RegionalRoutingInput,
        workspace: RegionalRoutingWorkspace,
        fixedEdges: Map<Int, Int> = workspace.mandatoryDownstream
    ): IntArray? {
        val width = input.width
        val height = input.height
        val count = width * height
        if (start !in 0 until count || end !in 0 until count ||
            destinations[start] != destination || destinations[end] != destination
        ) return null

        val allowed = BooleanArray(count) { cell ->
            destinations[cell] == destination && (cell !in workspace.terminals || cell == end)
        }
        allowed[start] = true
        allowed[end] = true
        val eligibleCellCount = allowed.count { it }
        val result = ConflictAwareRegionalRouter.findPath(
            start,
            end,
            ConflictAwareRegionalRouter.PathSearchGrid(width, height, allowed, input.originalElevationM),
            ConflictAwareRegionalRouter.PathSearchConstraints(
                existingDownstream = fixedEdges,
                conditioningReferenceM = input.conditioningReferenceElevationM
            )
        )
        if (result.status == "SEARCH_BUDGET_EXHAUSTED") workspace.searchBudgetExhausted = true
        workspace.lastPathSearchDiagnostic =
            "${result.status}:expanded=${result.expandedNodes}:allowed=$eligibleCellCount:" +
                "fixed=${fixedEdges.size}:${result.message.orEmpty()}"
        return result.path
    }
}
