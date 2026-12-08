package com.dungeonMaster.geography.regionalstage

/**
 * Regional destination and terminal eligibility adapter around the bounded path kernel.
 * The search borrows terrain arrays and fixed route edges for one call and mutates neither.
 */
internal class RegionalConflictAwarePathSearch {
    data class Outcome(
        val result: ConflictAwareRegionalRouter.Result,
        val eligibleCellCount: Int
    )

    fun findPath(
        start: Int,
        end: Int,
        destination: Int,
        destinations: IntArray,
        terminals: Set<Int>,
        width: Int,
        height: Int,
        elevationM: DoubleArray,
        fixedEdges: Map<Int, Int>,
        conditioningReferenceM: DoubleArray
    ): Outcome? {
        val count = width * height
        if (start !in 0 until count || end !in 0 until count ||
            destinations[start] != destination || destinations[end] != destination
        ) return null

        val allowed = BooleanArray(count) { cell ->
            destinations[cell] == destination && (cell !in terminals || cell == end)
        }
        allowed[start] = true
        allowed[end] = true
        val eligibleCellCount = allowed.count { it }
        val result = ConflictAwareRegionalRouter.findPath(
            start,
            end,
            width,
            height,
            allowed,
            elevationM,
            fixedEdges,
            conditioningReferenceM
        )
        return Outcome(result, eligibleCellCount)
    }
}
