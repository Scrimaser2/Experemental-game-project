package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

internal enum class RegionalIncomingConnectorResult { APPLIED, FAILED, DEFERRED }

/** Builds and applies the existing fine-grid fallback for typed incoming boundary ports. */
internal class RegionalIncomingPortConnector(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace,
    private val incomingTransfers: List<PhysicalBoundaryTransfer>
) {
    private data class FineConnectorGrid(
        val elevationM: DoubleArray,
        val allowed: BooleanArray,
        val blockedEdges: Set<Pair<Int, Int>>,
        val startFine: Int,
        val targetFine: Int,
        val targetX: Double,
        val targetY: Double
    )

    fun tryConnect(
        start: Int,
        end: Int,
        destination: Int,
        label: String
    ): RegionalIncomingConnectorResult {
        val transfer = incomingTransfers.firstOrNull { it.id == label } ?: return RegionalIncomingConnectorResult.FAILED
        if (workspace.zoneAnchorByChild[start] != end ||
            workspace.expectedTerminalByChild[start] != destination ||
            workspace.expectedTerminalByChild[end] != destination
        ) return RegionalIncomingConnectorResult.FAILED
        val portId = "${transfer.id}#crossing:${transfer.crossings.lastIndex.coerceAtLeast(0)}"
        val port = input.spatialPorts.firstOrNull { it.crossingId == portId } ?: return RegionalIncomingConnectorResult.FAILED
        val grid = buildFineConnectorGrid(port, end) ?: return RegionalIncomingConnectorResult.FAILED
        val remaining = (workspace.imported[start] ?: 0.0) - transfer.annualVolumeM3
        if (remaining > 1e-9) return RegionalIncomingConnectorResult.DEFERRED
        val route = buildTypedIncomingRoute(portId, port, end, transfer, grid)
            ?: return RegionalIncomingConnectorResult.FAILED
        applyTypedIncomingRoute(start, end, portId, transfer, route)
        return RegionalIncomingConnectorResult.APPLIED
    }

    private fun buildFineConnectorGrid(port: SpatialBoundaryPort, end: Int): FineConnectorGrid? {
        val fineSize = input.cellSizeM / 4.0
        val fineWidth = input.width * 4
        val fineHeight = input.height * 4
        val fineElevation = DoubleArray(fineWidth * fineHeight)
        val allowed = BooleanArray(fineElevation.size)
        val targetX = input.bounds.minX + (end % input.width + .5) * input.cellSizeM
        val targetY = input.bounds.minY + (end / input.width + .5) * input.cellSizeM
        populateFineConnectorTerrain(port, targetX, targetY, fineSize, fineWidth, fineHeight, fineElevation, allowed)
        val startFine = fineIndex(port.xM, port.yM, fineSize, fineWidth, fineHeight)
        val targetFine = fineIndex(targetX, targetY, fineSize, fineWidth, fineHeight)
        allowed[startFine] = true
        allowed[targetFine] = true
        val protectedSources = workspace.physicalSourceParentsByChild.flatMap { it }.distinct()
        protectedFineCells(protectedSources, fineSize, fineWidth, fineHeight)
            .filter { it != startFine && it != targetFine }.forEach { allowed[it] = false }
        val incompatibleCoarseEdges = incompatibleSourceEdges(protectedSources)
        val blockedEdges = RegionalFineEdgeBarrierBuilder.build(
            input.width, fineWidth, fineHeight, incompatibleCoarseEdges
        )
        return FineConnectorGrid(fineElevation, allowed, blockedEdges, startFine, targetFine, targetX, targetY)
    }

    private fun populateFineConnectorTerrain(
        port: SpatialBoundaryPort,
        targetX: Double,
        targetY: Double,
        fineSize: Double,
        fineWidth: Int,
        fineHeight: Int,
        elevation: DoubleArray,
        allowed: BooleanArray
    ) {
        val dx = targetX - port.xM
        val dy = targetY - port.yM
        val length2 = dx * dx + dy * dy
        for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
            val fine = fy * fineWidth + fx
            val coarse = (fy / 4) * input.width + fx / 4
            val x = input.bounds.minX + (fx + .5) * fineSize
            val y = input.bounds.minY + (fy + .5) * fineSize
            val t = if (length2 == 0.0) 0.0 else
                (((x - port.xM) * dx + (y - port.yM) * dy) / length2).coerceIn(0.0, 1.0)
            if (kotlin.math.hypot(x - (port.xM + t * dx), y - (port.yM + t * dy)) > input.cellSizeM * 4.0)
                continue
            val anchor = workspace.zoneAnchorByChild[coarse]
            val parent = input.parentCellByAnchor[anchor]
            if (parent !in input.parentReceiver.indices || !input.landMask[parent / input.parentSize][parent % input.parentSize])
                continue
            elevation[fine] = input.sampleTerrainM(x, y)
            allowed[fine] = true
        }
    }

    private fun fineIndex(x: Double, y: Double, fineSize: Double, fineWidth: Int, fineHeight: Int): Int {
        val fx = kotlin.math.round((x - input.bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
        val fy = kotlin.math.round((y - input.bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
        return fy * fineWidth + fx
    }

    private fun protectedFineCells(
        parents: List<Int>,
        fineSize: Double,
        fineWidth: Int,
        fineHeight: Int
    ): Set<Int> = parents.mapTo(hashSetOf()) { parent ->
        fineIndex((parent % input.parentSize) * input.parentSpacingM,
            (parent / input.parentSize) * input.parentSpacingM, fineSize, fineWidth, fineHeight)
    }

    private fun incompatibleSourceEdges(protectedSources: List<Int>): Set<Pair<Int, Int>> {
        val incompatible = linkedSetOf<Pair<Int, Int>>()
        protectedSources.forEach { sourceParent ->
            var parent = sourceParent
            val seen = hashSetOf<Int>()
            while (parent in input.parentReceiver.indices && seen.add(parent)) {
                val next = input.parentReceiver[parent]
                if (next !in input.parentReceiver.indices || input.ownership.owner(next) != input.bounds.id) break
                val from = input.parentToChild[parent]
                val to = input.parentToChild[next]
                if (from >= 0 && to >= 0 && from != to) incompatible += from to to
                parent = next
            }
        }
        return incompatible
    }

    private fun buildTypedIncomingRoute(
        portId: String,
        port: SpatialBoundaryPort,
        end: Int,
        transfer: PhysicalBoundaryTransfer,
        grid: FineConnectorGrid
    ): TypedAdaptiveConnectorRoute? = AdaptiveRegionalRefinement.routeTypedConnector(
        AdaptiveRegionalRefinement.TypedConnectorCrossing(
            portId, port.xM, port.yM, input.sampleTerrainM(port.xM, port.yM)),
        AdaptiveRegionalRefinement.TypedConnectorTarget(
            end, maxOf(input.conditioningReferenceElevationM[end], input.originalElevationM[end]) + 5.0,
            transfer.annualVolumeM3),
        AdaptiveRegionalRefinement.TypedConnectorFineGrid(
            input.bounds, input.width, input.height, input.cellSizeM, grid.elevationM, grid.allowed),
        AdaptiveRegionalRefinement.TypedConnectorConditioning(
            incompatibleTransitions = grid.blockedEdges, maxConditioningM = input.maxConditioningM,
            sharedCrossingElevationM = input.sharedBoundaryElevationByCrossing[portId])
    )

    private fun applyTypedIncomingRoute(
        start: Int,
        end: Int,
        portId: String,
        transfer: PhysicalBoundaryTransfer,
        route: TypedAdaptiveConnectorRoute
    ) {
        workspace.imported.remove(start)
        workspace.imported[end] = (workspace.imported[end] ?: 0.0) + transfer.annualVolumeM3
        workspace.terminals += start
        workspace.expectedTerminalByChild[start] = start
        workspace.zoneAnchorByChild[start] = start
        workspace.expectedTerminalByAnchor[start] = start
        workspace.typedAdaptiveConnectorRoutes += route
        workspace.adaptiveRoutingEntryByPort[portId] = end
        workspace.adaptiveConnectorPathByPort[portId] = route.vertices.map { it.id }
        workspace.transitPathCells += route.vertices.map { it.id.coarseCell }
    }

}
