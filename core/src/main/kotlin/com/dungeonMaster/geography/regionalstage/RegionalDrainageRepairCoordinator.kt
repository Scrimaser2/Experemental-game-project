package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.RegionalDrainageConstraints
import com.dungeonMaster.geography.RegionalDrainageFlowSources
import com.dungeonMaster.geography.RegionalDrainageResolutionInput
import com.dungeonMaster.geography.RegionalDrainageResolver
import com.dungeonMaster.geography.RegionalDrainageResult
import com.dungeonMaster.geography.RegionalDrainageTerrainInput
import com.dungeonMaster.geography.RefinedCellId
import com.dungeonMaster.geography.TypedAdaptiveConnectorRoute

/** Result of the bounded typed local-source repair and destination reconciliation pass. */
internal data class RegionalDrainageRepairResult(
    val drainage: RegionalDrainageResult,
    val diagnostic: String?
)

/** Narrow orchestration seam for proving loop bounds and historical partial-mutation behavior. */
internal class RegionalDrainageRepairTestHooks(
    val routeBuilder: ((Int, Int, Int, List<Int>, Double, Int) -> TypedAdaptiveConnectorRoute?)? = null,
    val routeFailureDiagnostic: String = "Controlled repair route construction failed",
    val drainageResolver: ((Int, Map<Int, Int>) -> RegionalDrainageResult)? = null
)

/** Coordinates the existing maximum-16 local-source reroutes around typed transit branches. */
internal class RegionalDrainageRepairCoordinator(
    private val input: RegionalRoutingInput,
    private val workspace: RegionalRoutingWorkspace,
    private val testHooks: RegionalDrainageRepairTestHooks? = null
) {
    private data class LocalSourceRepair(
        val sourceCell: Int,
        val observedTerminal: Int,
        val target: Int,
        val parents: List<Int>,
        val volumeM3PerYear: Double
    )

    private data class RouteAttempt(
        val route: TypedAdaptiveConnectorRoute?,
        val diagnostic: String?
    )

    fun repair(
        initialDrainage: RegionalDrainageResult,
        fixedDownstream: Map<Int, Int>
    ): RegionalDrainageRepairResult {
        var drainage = initialDrainage
        var diagnostic: String? = null
        if (drainage.downstream.all { it >= -1 } && workspace.typedAdaptiveConnectorRoutes.isNotEmpty()) {
            var attempt = 0
            while (attempt++ < 16) {
                val repair = selectNextRepair(drainage) ?: break
                val routeAttempt = buildRoute(repair, attempt)
                val route = routeAttempt.route
                if (route == null) {
                    diagnostic = routeAttempt.diagnostic
                    break
                }
                applyRepair(repair, route)
                drainage = resolveDrainage(fixedDownstream, attempt)
                if (drainage.status != "PASS") break
            }
        }
        reconcileDestinations(drainage)
        return RegionalDrainageRepairResult(drainage, diagnostic)
    }

    private fun selectNextRepair(drainage: RegionalDrainageResult): LocalSourceRepair? {
        val sourceCell = workspace.physicalSourceParentsByChild.indices.asSequence()
            .filter { workspace.localRunoff[it] > 1.0 && workspace.physicalSourceParentsByChild[it].isNotEmpty() }
            .sorted().firstOrNull { cell ->
                RegionalResolvedTerminalResolver.resolve(cell, drainage.downstream) !=
                    workspace.expectedTerminalByChild[cell]
            } ?: return null
        val observedTerminal = RegionalResolvedTerminalResolver.resolve(sourceCell, drainage.downstream)
        val selectedParents = workspace.physicalSourceParentsByChild[sourceCell].filter { parent ->
            val destination = workspace.expectedTerminalByAnchor[input.parentToChild[parent]] ?: -1
            destination >= 0 && destination != observedTerminal
        }.sorted()
        if (selectedParents.isEmpty()) return null
        val target = workspace.expectedTerminalByAnchor[input.parentToChild[selectedParents.first()]] ?: return null
        val parents = selectedParents.filter { workspace.expectedTerminalByAnchor[input.parentToChild[it]] == target }
        val contributions = parents.mapNotNull { parent ->
            input.physicalTermsByChildParent[sourceCell][parent]?.let { parent to it }
        }.filter { (_, terms) -> terms[0] - terms[1] > 0.0 }
        val volume = contributions.sumOf { (_, terms) -> (terms[0] - terms[1]).coerceAtLeast(0.0) }
        if (volume <= 1.0 || target !in workspace.terminals ||
            volume > workspace.localRunoff[sourceCell] + 1.0
        ) return null
        return LocalSourceRepair(sourceCell, observedTerminal, target, parents, volume)
    }

    private fun buildRoute(repair: LocalSourceRepair, attempt: Int): RouteAttempt {
        val routeBuilder = testHooks?.routeBuilder
        return if (routeBuilder == null) buildProductionRoute(repair) else
            buildTestRoute(repair, attempt, routeBuilder)
    }

    private fun buildTestRoute(
        repair: LocalSourceRepair,
        attempt: Int,
        routeBuilder: (Int, Int, Int, List<Int>, Double, Int) -> TypedAdaptiveConnectorRoute?
    ): RouteAttempt {
        val route = routeBuilder(
            repair.sourceCell, repair.observedTerminal, repair.target, repair.parents,
            repair.volumeM3PerYear, attempt
        )
        if (route != null && !endsInsideTarget(route, repair.target)) return RouteAttempt(
            null,
            "Fine route for local source child=${repair.sourceCell} does not transition into outlet child=${repair.target}"
        )
        return RouteAttempt(route, if (route == null) testHooks?.routeFailureDiagnostic else null)
    }

    private fun buildProductionRoute(repair: LocalSourceRepair): RouteAttempt {
        val bounds = input.bounds
        val width = input.width
        val height = input.height
        val cellSizeM = input.cellSizeM
        val fineWidth = width * 4
        val fineHeight = height * 4
        val fineSize = cellSizeM / 4.0
        val fineElevation = DoubleArray(fineWidth * fineHeight)
        val allowed = BooleanArray(fineElevation.size)
        val startX = bounds.minX + (repair.sourceCell % width + .5) * cellSizeM
        val startY = bounds.minY + (repair.sourceCell / width + .5) * cellSizeM
        val targetX = bounds.minX + (repair.target % width + .5) * cellSizeM
        val targetY = bounds.minY + (repair.target / width + .5) * cellSizeM
        populateFineCorridor(
            fineElevation, allowed, fineSize,
            startX, startY, targetX, targetY
        )
        val startFine = fineIndex(startX, startY, fineSize, fineWidth, fineHeight)
        val targetFine = fineIndex(targetX, targetY, fineSize, fineWidth, fineHeight)
        allowed[startFine] = true
        allowed[targetFine] = true
        val sourceId = "local-source:${repair.sourceCell}:${repair.target}:${repair.parents.joinToString("+")}"
        val route = AdaptiveRegionalRefinement.routeTypedConnector(
            AdaptiveRegionalRefinement.TypedConnectorCrossing(
                sourceId, startX, startY, input.sampleTerrainM(startX, startY)),
            AdaptiveRegionalRefinement.TypedConnectorTarget(
                repair.target, input.conditioningReferenceElevationM[repair.target], repair.volumeM3PerYear),
            AdaptiveRegionalRefinement.TypedConnectorFineGrid(
                bounds, width, height, cellSizeM, fineElevation, allowed),
            AdaptiveRegionalRefinement.TypedConnectorConditioning(maxConditioningM = input.maxConditioningM)
        )
        if (route == null) return RouteAttempt(
            null,
            "No bounded fine route for local source child=${repair.sourceCell} outlet=${repair.target} " +
                "parents=${repair.parents.joinToString()}; actualCoarseOutlet=${repair.observedTerminal}"
        )
        if (!endsInsideTarget(route, repair.target)) return RouteAttempt(
            null,
            "Fine route for local source child=${repair.sourceCell} does not transition into outlet child=${repair.target}"
        )
        return RouteAttempt(route, null)
    }

    private fun populateFineCorridor(
        fineElevation: DoubleArray,
        allowed: BooleanArray,
        fineSize: Double,
        startX: Double,
        startY: Double,
        targetX: Double,
        targetY: Double
    ) {
        val fineWidth = input.width * 4
        val fineHeight = input.height * 4
        val dx = targetX - startX
        val dy = targetY - startY
        val length2 = dx * dx + dy * dy
        for (fy in 0 until fineHeight) for (fx in 0 until fineWidth) {
            val fine = fy * fineWidth + fx
            val coarse = (fy / 4) * input.width + fx / 4
            val x = input.bounds.minX + (fx + .5) * fineSize
            val y = input.bounds.minY + (fy + .5) * fineSize
            val t = if (length2 == 0.0) 0.0 else
                (((x - startX) * dx + (y - startY) * dy) / length2).coerceIn(0.0, 1.0)
            if (kotlin.math.hypot(x - (startX + t * dx), y - (startY + t * dy)) / input.cellSizeM > 4.0) continue
            val anchorParent = input.parentCellByAnchor[workspace.zoneAnchorByChild[coarse]]
            if (anchorParent !in 0 until input.parentSize * input.parentSize ||
                !input.landMask[anchorParent / input.parentSize][anchorParent % input.parentSize]
            ) continue
            fineElevation[fine] = input.sampleTerrainM(x, y)
            allowed[fine] = true
        }
    }

    private fun fineIndex(x: Double, y: Double, fineSize: Double, fineWidth: Int, fineHeight: Int): Int {
        val fx = kotlin.math.round((x - input.bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
        val fy = kotlin.math.round((y - input.bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
        return fy * fineWidth + fx
    }

    private fun endsInsideTarget(route: TypedAdaptiveConnectorRoute, target: Int): Boolean =
        route.vertices.lastOrNull()?.let { vertex ->
            vertex.xM >= input.bounds.minX + (target % input.width) * input.cellSizeM &&
                vertex.xM <= input.bounds.minX + (target % input.width + 1) * input.cellSizeM &&
                vertex.yM >= input.bounds.minY + (target / input.width) * input.cellSizeM &&
                vertex.yM <= input.bounds.minY + (target / input.width + 1) * input.cellSizeM
        } ?: false

    private fun applyRepair(repair: LocalSourceRepair, route: TypedAdaptiveConnectorRoute) {
        val sourceCell = repair.sourceCell
        val target = repair.target
        workspace.localRunoff[sourceCell] =
            (workspace.localRunoff[sourceCell] - repair.volumeM3PerYear).coerceAtLeast(0.0)
        workspace.localRunoff[target] += repair.volumeM3PerYear
        repair.parents.forEach { parent ->
            workspace.physicalSourceParentsByChild[sourceCell].remove(parent)
            workspace.physicalSourceParentsByChild[target].add(parent)
        }
        val remainingSourceVolume = workspace.physicalSourceParentsByChild[sourceCell].sumOf { parent ->
            (input.physicalTermsByChildParent[sourceCell][parent]?.let { it[0] - it[1] } ?: 0.0)
                .coerceAtLeast(0.0)
        }
        if (workspace.localRunoff[sourceCell] <= 1.0 && remainingSourceVolume <= 1.0) {
            workspace.expectedTerminalByChild[sourceCell] = repair.observedTerminal
            workspace.zoneAnchorByChild[sourceCell] = repair.observedTerminal
        }
        workspace.typedAdaptiveConnectorRoutes += route
    }

    private fun resolveDrainage(fixedDownstream: Map<Int, Int>, attempt: Int): RegionalDrainageResult =
        testHooks?.drainageResolver?.invoke(attempt, fixedDownstream) ?: RegionalDrainageResolver.resolve(
            RegionalDrainageResolutionInput(
                RegionalDrainageTerrainInput(input.width, input.height, input.originalElevationM),
                RegionalDrainageFlowSources(workspace.localRunoff, workspace.imported),
                RegionalDrainageConstraints(
                    workspace.terminals, fixedDownstream, input.riverThresholdM3PerYear, 1.0,
                    input.maxConditioningM, workspace.zoneAnchorByChild, workspace.expectedTerminalByChild)
            )
        )

    private fun reconcileDestinations(drainage: RegionalDrainageResult) {
        if (!drainage.downstream.all { it >= -1 }) return
        val resolvedTerminals = IntArray(input.width * input.height) {
            RegionalResolvedTerminalResolver.resolve(it, drainage.downstream)
        }
        val activeSourceCells = workspace.physicalSourceParentsByChild.indices
            .filterTo(linkedSetOf()) { workspace.physicalSourceParentsByChild[it].isNotEmpty() }
        val protectedCells = (
            workspace.terminals + workspace.expectedByTerminal.keys + workspace.crossingChild.values +
                workspace.imported.keys
            ).toSet()
        val reconciled = AdaptiveRegionalRefinement.reconcileDryCellDestinations(
            workspace.expectedTerminalByChild,
            resolvedTerminals,
            workspace.localRunoff,
            workspace.imported,
            drainage.accumulationM3PerYear,
            activeSourceCells,
            protectedCells
        )
        reconciled.copyInto(workspace.expectedTerminalByChild)
        val (alignedTerminals, alignedAnchors) = AdaptiveRegionalRefinement.alignTypedTransitTerminals(
            workspace.expectedTerminalByChild,
            workspace.zoneAnchorByChild,
            workspace.localRunoff,
            workspace.imported,
            activeSourceCells,
            workspace.typedAdaptiveConnectorRoutes
        )
        alignedTerminals.copyInto(workspace.expectedTerminalByChild)
        alignedAnchors.copyInto(workspace.zoneAnchorByChild)
    }
}
