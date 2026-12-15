package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*
import kotlin.math.floor

private data class AdaptiveTransitContext(
    val segment: RegionalTransitSegment,
    val portId: String,
    val startCell: Int,
    val localTarget: Int,
    val sourceTerms: Map<Int, DoubleArray>,
    val sourceVolume: Double,
    val port: SpatialBoundaryPort
)

private data class AdaptiveTransitExit(val cell: Int, val coarsePath: IntArray)
private data class AdaptiveTransitSetup(
    val context: AdaptiveTransitContext,
    val localExits: List<AdaptiveTransitExit>,
    val transitExits: List<AdaptiveTransitExit>
)
private data class AdaptiveCandidateRoute(
    val patch: AdaptiveRefinementPatch,
    val flows: List<AdaptiveFlowPath>,
    val transitFlow: AdaptiveFlowPath
)

/** Resolves the existing ordinary adaptive transit fallback against one regional routing workspace. */
internal class RegionalAdaptiveTransitResolver(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace
) {
    private val pathSearch = RegionalConflictAwarePathSearch()
    private val typedTransitResolver = RegionalTypedTransitResolver(input, workspace)

    fun tryAdaptiveTransit(segment: RegionalTransitSegment, portId: String, startCell: Int, endCell: Int): Int? {
        if (startCell !in workspace.expectedTerminalByChild.indices ||
            endCell !in workspace.expectedTerminalByChild.indices
        ) return null
        val setup = prepareTransit(segment, portId, startCell, endCell) ?: return null
        for (level in 1..2) {
            val transitCell = tryAdaptiveLevel(setup, level)
            if (transitCell != null) return transitCell
        }
        return null
    }

    private fun tryAdaptiveLevel(setup: AdaptiveTransitSetup, level: Int): Int? {
        val side = 1 shl level
        val sources = refinedSources(setup.context, side)
        val crossingSubcell = nearestCrossingSubcell(setup.context, side)
        for (localExit in setup.localExits) for (transitExit in setup.transitExits) {
            if (localExit.cell == transitExit.cell) continue
            val transitCell = tryCandidate(
                setup.context, localExit, transitExit, level, side, sources, crossingSubcell
            )
            if (transitCell != null) return transitCell
        }
        return null
    }

    fun tryTypedAdaptiveTransit(
        segment: RegionalTransitSegment,
        portId: String,
        startCell: Int,
        endCell: Int
    ): Int? = typedTransitResolver.tryResolve(segment, portId, startCell, endCell)

    private fun prepareTransit(
        segment: RegionalTransitSegment,
        portId: String,
        startCell: Int,
        endCell: Int
    ): AdaptiveTransitSetup? {
        val terms = positiveSourceTerms(startCell)
        if (terms.isEmpty()) return null
        val targets = terms.keys.mapNotNull { parent ->
            workspace.expectedTerminalByAnchor[input.parentToChild[parent]]
        }.distinct()
        if (targets.size != 1) return null
        val port = input.spatialPorts.firstOrNull { it.crossingId == portId } ?: return null
        val volume = terms.values.sumOf { (it[0] - it[1]).coerceAtLeast(0.0) }
        if (kotlin.math.abs(volume - workspace.localRunoff[startCell]) > 1.0) return null
        val context = AdaptiveTransitContext(segment, portId, startCell, targets.single(), terms, volume, port)
        val localExits = findExitPaths(startCell, context.localTarget)
        val transitExits = findExitPaths(startCell, endCell)
        if (localExits.isEmpty() || transitExits.isEmpty()) return null
        return AdaptiveTransitSetup(context, localExits, transitExits)
    }

    private fun positiveSourceTerms(startCell: Int): Map<Int, DoubleArray> =
        input.physicalTermsByChildParent[startCell].filterValues { it[0] - it[1] > 0.0 }.toSortedMap()

    private fun findExitPaths(startCell: Int, target: Int): List<AdaptiveTransitExit> =
        eligibleNeighbors(startCell, target).mapNotNull { candidate ->
            val path = pathSearch.findPath(
                candidate, target, target, workspace.expectedTerminalByChild, input, workspace
            ) ?: return@mapNotNull null
            AdaptiveTransitExit(candidate, path)
        }

    private fun eligibleNeighbors(cell: Int, target: Int): List<Int> =
        (0 until input.width * input.height).filter { candidate ->
            candidate != cell && kotlin.math.abs(candidate % input.width - cell % input.width) <= 1 &&
                kotlin.math.abs(candidate / input.width - cell / input.width) <= 1 &&
                workspace.expectedTerminalByChild[candidate] == target &&
                (candidate !in workspace.terminals || candidate == target) &&
                (workspace.localRunoff[candidate] == 0.0 || workspace.physicalSourceParentsByChild[candidate].all { parent ->
                    workspace.expectedTerminalByAnchor[input.parentToChild[parent]] == target
                })
        }.sortedWith(
            compareBy<Int>(
                { kotlin.math.abs(it % input.width - cell % input.width) +
                    kotlin.math.abs(it / input.width - cell / input.width) },
                { it }
            )
        )

    private fun refinedSources(context: AdaptiveTransitContext, side: Int): List<RefinedPhysicalSource> =
        context.sourceTerms.map { (parent, terms) ->
            val worldX = (parent % input.parentSize) * input.parentSpacingM
            val worldY = (parent / input.parentSize) * input.parentSpacingM
            val originX = input.bounds.minX + (context.startCell % input.width) * input.cellSizeM
            val originY = input.bounds.minY + (context.startCell / input.width) * input.cellSizeM
            val sx = floor((worldX - originX) / (input.cellSizeM / side)).toInt().coerceIn(0, side - 1)
            val sy = floor((worldY - originY) / (input.cellSizeM / side)).toInt().coerceIn(0, side - 1)
            RefinedPhysicalSource(
                parent, terms[0], terms[1], (terms[0] - terms[1]).coerceAtLeast(0.0),
                "local:${context.localTarget}", sy * side + sx
            )
        }

    private fun nearestCrossingSubcell(context: AdaptiveTransitContext, side: Int): Int {
        val originX = input.bounds.minX + (context.startCell % input.width) * input.cellSizeM
        val originY = input.bounds.minY + (context.startCell / input.width) * input.cellSizeM
        return (0 until side * side).minBy { subcell ->
            val x = originX + (subcell % side + .5) * input.cellSizeM / side
            val y = originY + (subcell / side + .5) * input.cellSizeM / side
            val dx = x - context.port.xM
            val dy = y - context.port.yM
            dx * dx + dy * dy
        }
    }

    private fun tryCandidate(
        context: AdaptiveTransitContext,
        localExit: AdaptiveTransitExit,
        transitExit: AdaptiveTransitExit,
        level: Int,
        side: Int,
        sources: List<RefinedPhysicalSource>,
        crossingSubcell: Int
    ): Int? {
        val patch = buildPatch(context, localExit, transitExit, level, side, sources, crossingSubcell) ?: return null
        val route = buildCandidateRoute(context, localExit, transitExit, level, patch) ?: return null
        applyCandidate(context, localExit, transitExit, route)
        return transitExit.cell
    }

    private fun buildPatch(
        context: AdaptiveTransitContext,
        localExit: AdaptiveTransitExit,
        transitExit: AdaptiveTransitExit,
        level: Int,
        side: Int,
        sources: List<RefinedPhysicalSource>,
        crossingSubcell: Int
    ): AdaptiveRefinementPatch? {
        val localFineExit = fineExit(context.startCell, localExit.cell, side)
        val transitFineExit = fineExit(context.startCell, transitExit.cell, side)
        if (localFineExit == transitFineExit) return null
        val originX = input.bounds.minX + (context.startCell % input.width) * input.cellSizeM
        val originY = input.bounds.minY + (context.startCell / input.width) * input.cellSizeM
        val localOutlet = "local:${context.localTarget}"
        val transitOutlet = "transit:${context.segment.parentTransferId}:${context.portId}"
        val base = runCatching {
            AdaptiveRegionalRefinement.refine(
                AdaptiveRegionalRefinement.RefinedPatchGrid(
                    context.startCell, context.startCell % input.width, context.startCell / input.width,
                    level, input.cellSizeM.toDouble(), input.originalElevationM[context.startCell],
                    originX, originY),
                AdaptiveRegionalRefinement.RefinedPatchBudget(
                    input.precipitationM3PerYear[context.startCell], input.lossesM3PerYear[context.startCell]),
                sources,
                listOf(TypedPhysicalConnector(
                    context.portId, RefinedCellId(context.startCell, level, crossingSubcell),
                    context.port.xM, context.port.yM, context.segment.annualVolumeM3PerYear,
                    "imported-port", transitOutlet
                ))
            )
        }.getOrNull() ?: return null
        val sampled = base.copy(nodes = base.nodes.map { node ->
            node.copy(elevationM = input.sampleTerrainM(node.xM, node.yM))
        })
        return sampled
    }

    private fun fineExit(startCell: Int, candidate: Int, side: Int): Int {
        val dx = candidate % input.width - startCell % input.width
        val dy = candidate / input.width - startCell / input.width
        val sx = if (dx > 0) side - 1 else if (dx < 0) 0 else side / 2
        val sy = if (dy > 0) side - 1 else if (dy < 0) 0 else side / 2
        return sy * side + sx
    }

    private fun buildCandidateRoute(
        context: AdaptiveTransitContext,
        localExit: AdaptiveTransitExit,
        transitExit: AdaptiveTransitExit,
        level: Int,
        patch: AdaptiveRefinementPatch
    ): AdaptiveCandidateRoute? {
        val localOutlet = "local:${context.localTarget}"
        val transitOutlet = "transit:${context.segment.parentTransferId}:${context.portId}"
        val outletNodes = mapOf(
            localOutlet to RefinedCellId(context.startCell, level, fineExit(context.startCell, localExit.cell, 1 shl level)),
            transitOutlet to RefinedCellId(context.startCell, level, fineExit(context.startCell, transitExit.cell, 1 shl level))
        )
        val rawFlows = runCatching { AdaptiveRegionalRefinement.route(patch, outletNodes) }.getOrNull() ?: return null
        val flows = rawFlows.map { flow ->
            if (flow.importedTransit) flow.copy(
                coarseTransitionChildCell = transitExit.cell,
                coarseContinuationChildCells = transitExit.coarsePath.toList()
            ) else flow.copy(
                coarseTransitionChildCell = localExit.cell,
                coarseContinuationChildCells = localExit.coarsePath.toList()
            )
        }
        val transitFlow = flows.singleOrNull { it.flowId == "port:${context.portId}" } ?: return null
        if (flows.filterNot { it.importedTransit }.any { flow ->
                flow.path.toSet().intersect(transitFlow.path.toSet()).isNotEmpty()
            }
        ) return null
        val conditioned = AdaptiveRegionalRefinement.conditionRoutes(
            patch, flows,
            mapOf(localExit.cell to input.originalElevationM[localExit.cell],
                transitExit.cell to input.originalElevationM[transitExit.cell]),
            input.maxConditioningM
        ) ?: return null
        if (!isValidTransition(patch, context.startCell, localExit.cell, level) ||
            !isValidTransition(patch, context.startCell, transitExit.cell, level)
        ) return null
        return AdaptiveCandidateRoute(conditioned, flows, transitFlow)
    }

    private fun isValidTransition(
        patch: AdaptiveRefinementPatch,
        startCell: Int,
        coarseCell: Int,
        level: Int
    ): Boolean {
        val fine = RefinedCellId(startCell, level, fineExit(startCell, coarseCell, 1 shl level))
        val fineNode = patch.nodes.single { it.id == fine }
        val coarse = AdaptiveRegionalRefinement.coarseNode(
            coarseCell,
            input.bounds.minX + (coarseCell % input.width + .5) * input.cellSizeM,
            input.bounds.minY + (coarseCell / input.width + .5) * input.cellSizeM,
            input.cellSizeM.toDouble(), input.originalElevationM[coarseCell]
        )
        return AdaptiveRegionalRefinement.adjacent(fineNode, coarse)
    }

    private fun applyCandidate(
        context: AdaptiveTransitContext,
        localExit: AdaptiveTransitExit,
        transitExit: AdaptiveTransitExit,
        route: AdaptiveCandidateRoute
    ) {
        workspace.localRunoff[context.startCell] =
            (workspace.localRunoff[context.startCell] - context.sourceVolume).coerceAtLeast(0.0)
        workspace.localRunoff[localExit.cell] += context.sourceVolume
        context.sourceTerms.keys.forEach { parent ->
            workspace.physicalSourceParentsByChild[context.startCell].remove(parent)
            workspace.physicalSourceParentsByChild[localExit.cell] += parent
        }
        val remaining = (workspace.imported[context.startCell] ?: 0.0) - context.segment.annualVolumeM3PerYear
        if (remaining <= 1e-9) workspace.imported.remove(context.startCell)
        else workspace.imported[context.startCell] = remaining
        workspace.imported[transitExit.cell] =
            (workspace.imported[transitExit.cell] ?: 0.0) + context.segment.annualVolumeM3PerYear
        workspace.adaptivePatches += route.patch
        workspace.adaptiveFlowPaths += route.flows
        workspace.adaptiveRoutingEntryByPort[context.portId] = transitExit.cell
        workspace.adaptiveConnectorPathByPort[context.portId] = route.transitFlow.path
        workspace.mandatoryDownstream.putAll(
            localExit.coarsePath.asList().zipWithNext().associate { it.first to it.second }
        )
    }
}
