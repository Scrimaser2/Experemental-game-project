package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

private data class TypedTransitGrid(
    val elevations: DoubleArray,
    val allowedCells: BooleanArray,
    val blockedEdges: Set<Pair<Int, Int>>
)

/** Builds and applies the existing typed fine-grid transit connector for one canonical port. */
internal class RegionalTypedTransitResolver(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace
) {
    fun tryResolve(
        segment: RegionalTransitSegment,
        portId: String,
        startCell: Int,
        endCell: Int
    ): Int? {
        val port = input.spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
        if (port.xM !in input.bounds.minX..input.bounds.maxX || port.yM !in input.bounds.minY..input.bounds.maxY)
            return null
        val targetX = input.bounds.minX + (endCell % input.width + .5) * input.cellSizeM
        val targetY = input.bounds.minY + (endCell / input.width + .5) * input.cellSizeM
        val grid = prepareGrid(port, targetX, targetY) ?: return null
        val route = routeConnector(segment, portId, port, endCell, grid) ?: return null
        moveImportedFlow(startCell, endCell, segment.annualVolumeM3PerYear)
        workspace.typedAdaptiveConnectorRoutes += route
        workspace.adaptiveRoutingEntryByPort[portId] = endCell
        workspace.adaptiveConnectorPathByPort[portId] = route.vertices.map { it.id }
        workspace.transitPathCells += route.vertices.map { it.id.coarseCell }
        return endCell
    }

    private fun prepareGrid(port: SpatialBoundaryPort, targetX: Double, targetY: Double): TypedTransitGrid? {
        val fineSize = input.cellSizeM / 4.0
        val fineWidth = input.width * 4
        val fineHeight = input.height * 4
        val elevation = DoubleArray(fineWidth * fineHeight)
        val allowed = BooleanArray(elevation.size)
        populateFineGrid(port, targetX, targetY, fineSize, fineWidth, fineHeight, elevation, allowed)
        val startFine = fineIndex(port.xM, port.yM, fineSize, fineWidth, fineHeight)
        val targetFine = fineIndex(targetX, targetY, fineSize, fineWidth, fineHeight)
        val protectedFine = protectedSourceFineCells(fineSize, fineWidth, fineHeight)
        if (startFine in protectedFine && startFine != targetFine) return null
        protectedFine.filter { it != startFine && it != targetFine }.forEach { allowed[it] = false }
        allowed[startFine] = true
        allowed[targetFine] = true
        val sourceTransitions = incompatibleSourceTransitions()
        val blockedEdges = RegionalFineEdgeBarrierBuilder.build(
            input.width, fineWidth, fineHeight, sourceTransitions
        )
        return TypedTransitGrid(elevation, allowed, blockedEdges)
    }

    private fun populateFineGrid(
        port: SpatialBoundaryPort,
        targetX: Double,
        targetY: Double,
        fineSize: Double,
        fineWidth: Int,
        fineHeight: Int,
        elevation: DoubleArray,
        allowed: BooleanArray
    ) {
        for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
            val id = fy * fineWidth + fx
            val coarse = (fy / 4) * input.width + fx / 4
            val x = input.bounds.minX + (fx + .5) * fineSize
            val y = input.bounds.minY + (fy + .5) * fineSize
            if (distanceToCorridorCells(port.xM, port.yM, targetX, targetY, x, y) > 4.0) continue
            elevation[id] = input.sampleTerrainM(x, y)
            val anchor = workspace.zoneAnchorByChild[coarse]
            val parent = input.parentCellByAnchor[anchor]
            allowed[id] = parent in input.parentReceiver.indices &&
                input.landMask[parent / input.parentSize][parent % input.parentSize]
        }
    }

    private fun distanceToCorridorCells(ax: Double, ay: Double, bx: Double, by: Double, x: Double, y: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val denominator = dx * dx + dy * dy
        val t = if (denominator == 0.0) 0.0 else
            (((x - ax) * dx + (y - ay) * dy) / denominator).coerceIn(0.0, 1.0)
        return kotlin.math.hypot(x - (ax + t * dx), y - (ay + t * dy)) / input.cellSizeM
    }

    private fun fineIndex(x: Double, y: Double, fineSize: Double, fineWidth: Int, fineHeight: Int): Int {
        val fx = kotlin.math.round((x - input.bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
        val fy = kotlin.math.round((y - input.bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
        return fy * fineWidth + fx
    }

    private fun protectedSourceFineCells(fineSize: Double, fineWidth: Int, fineHeight: Int): Set<Int> {
        val sourceParents = workspace.physicalSourceParentsByChild.flatMap { it }.distinct()
        return sourceParents.mapTo(hashSetOf()) { parent ->
            fineIndex((parent % input.parentSize) * input.parentSpacingM,
                (parent / input.parentSize) * input.parentSpacingM, fineSize, fineWidth, fineHeight)
        }
    }

    /** Keeps fine transit edges off the coarse D8 transitions of authoritative sources. */
    private fun incompatibleSourceTransitions(): Set<Pair<Int, Int>> {
        val incompatible = linkedSetOf<Pair<Int, Int>>()
        val receivers = input.parentReceiver
        val parentToChild = input.parentToChild
        workspace.physicalSourceParentsByChild.flatMap { it }.distinct().forEach { sourceParent ->
            var parent = sourceParent
            val seen = hashSetOf<Int>()
            while (parent in receivers.indices && seen.add(parent)) {
                val next = receivers[parent]
                if (next !in receivers.indices || input.ownership.owner(next) != input.bounds.id) break
                val from = parentToChild[parent]
                val to = parentToChild[next]
                if (from >= 0 && to >= 0 && from != to) incompatible += from to to
                parent = next
            }
        }
        return incompatible
    }

    private fun routeConnector(
        segment: RegionalTransitSegment,
        portId: String,
        port: SpatialBoundaryPort,
        endCell: Int,
        grid: TypedTransitGrid
    ): TypedAdaptiveConnectorRoute? = AdaptiveRegionalRefinement.routeTypedConnector(
        AdaptiveRegionalRefinement.TypedConnectorCrossing(
            portId, port.xM, port.yM, input.sampleTerrainM(port.xM, port.yM)),
        AdaptiveRegionalRefinement.TypedConnectorTarget(
            endCell, input.conditioningReferenceElevationM[endCell], segment.annualVolumeM3PerYear),
        AdaptiveRegionalRefinement.TypedConnectorFineGrid(
            input.bounds, input.width, input.height, input.cellSizeM, grid.elevations, grid.allowedCells),
        AdaptiveRegionalRefinement.TypedConnectorConditioning(
            incompatibleTransitions = grid.blockedEdges, maxConditioningM = input.maxConditioningM,
            sharedCrossingElevationM = input.sharedBoundaryElevationByCrossing[portId])
    )

    private fun moveImportedFlow(startCell: Int, endCell: Int, volumeM3PerYear: Double) {
        val remaining = (workspace.imported[startCell] ?: 0.0) - volumeM3PerYear
        if (remaining <= 1e-9) workspace.imported.remove(startCell) else workspace.imported[startCell] = remaining
        workspace.imported[endCell] = (workspace.imported[endCell] ?: 0.0) + volumeM3PerYear
    }
}
