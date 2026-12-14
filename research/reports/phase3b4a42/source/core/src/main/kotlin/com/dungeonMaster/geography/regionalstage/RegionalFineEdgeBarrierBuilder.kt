package com.dungeonMaster.geography.regionalstage

/** Projects forbidden coarse D8 transitions onto fine-grid edges in stable row-major order. */
internal object RegionalFineEdgeBarrierBuilder {
    fun build(
        coarseWidth: Int,
        fineWidth: Int,
        fineHeight: Int,
        coarseTransitions: Set<Pair<Int, Int>>
    ): Set<Pair<Int, Int>> {
        val blocked = linkedSetOf<Pair<Int, Int>>()
        for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
            val from = fy * fineWidth + fx
            blockNeighborEdges(from, fx, fy, coarseWidth, fineWidth, fineHeight, coarseTransitions, blocked)
        }
        return blocked
    }

    private fun blockNeighborEdges(
        from: Int,
        fx: Int,
        fy: Int,
        coarseWidth: Int,
        fineWidth: Int,
        fineHeight: Int,
        coarseTransitions: Set<Pair<Int, Int>>,
        blocked: MutableSet<Pair<Int, Int>>
    ) {
        val fromCoarse = (fy / 4) * coarseWidth + fx / 4
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val nx = fx + dx
            val ny = fy + dy
            if (nx !in 0 until fineWidth || ny !in 0 until fineHeight) continue
            val to = ny * fineWidth + nx
            val toCoarse = (ny / 4) * coarseWidth + nx / 4
            if (fromCoarse != toCoarse && (fromCoarse to toCoarse) in coarseTransitions) {
                blocked += from to to
                blocked += to to from
            }
        }
    }
}
