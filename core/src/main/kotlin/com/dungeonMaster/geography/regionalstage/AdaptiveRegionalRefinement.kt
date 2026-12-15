package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.generation.*
import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*

/** Builds level-1 2x2 or level-2 4x4 overlays without changing the base grid or source budget. */
object AdaptiveRegionalRefinement {
    /** Coarse-cell geometry of one refinement patch. */
    data class RefinedPatchGrid(
        val coarseCell: Int, val coarseX: Int, val coarseY: Int, val level: Int,
        val cellSizeM: Double, val coarseElevationM: Double,
        val originX_M: Double = 0.0, val originY_M: Double = 0.0
    )

    /** Parent-cell physical budget the refined nodes must reproduce. */
    data class RefinedPatchBudget(val precipitationM3PerYear: Double, val lossesM3PerYear: Double)

    /** Typed-connector crossing identity, position and original terrain elevation. */
    data class TypedConnectorCrossing(
        val crossingId: String, val crossingX_M: Double, val crossingY_M: Double, val originalElevationM: Double
    )

    /** Coarse terminal the typed connector must reach and its volume. */
    data class TypedConnectorTarget(
        val terminalChildCell: Int, val terminalElevationM: Double, val volumeM3PerYear: Double
    )

    /** Fine (4x) overlay grid the typed connector is routed on. */
    data class TypedConnectorFineGrid(
        val bounds: OwnedRegionBounds, val width: Int, val height: Int, val cellSizeM: Int,
        val fineElevationM: DoubleArray, val allowedFineCells: BooleanArray
    )

    /** Typed-connector conditioning policy, including the optional shared crossing elevation. */
    data class TypedConnectorConditioning(
        val incompatibleTransitions: Set<Pair<Int, Int>> = emptySet(),
        val maxConditioningM: Double = 100.0,
        val sharedCrossingElevationM: Double? = null
    )
    /** Pins an imported connector's coarse terminal only when that footprint has no local
     * runoff owner. If unrelated runoff shares the same terminal cell, keep both destinations
     * unresolved so the caller must refine that footprint instead of merging the flows. */
    fun alignTypedTransitTerminals(
        expectedTerminalByCell: IntArray,
        zoneAnchorByCell: IntArray,
        localRunoffM3PerYear: DoubleArray,
        importedFlowM3PerYear: Map<Int, Double>,
        physicalSourceCells: Set<Int>,
        routes: List<TypedAdaptiveConnectorRoute>,
        toleranceM3PerYear: Double = 1.0
    ): Pair<IntArray, IntArray> {
        val count = expectedTerminalByCell.size
        require(zoneAnchorByCell.size == count && localRunoffM3PerYear.size == count)
        require(toleranceM3PerYear >= 0.0 && toleranceM3PerYear.isFinite())
        val expected = expectedTerminalByCell.copyOf()
        val anchors = zoneAnchorByCell.copyOf()
        routes.sortedBy { it.crossingId }.forEach { route ->
            val cell = route.terminalChildCell
            if (cell !in 0 until count || cell in physicalSourceCells ||
                localRunoffM3PerYear[cell] > toleranceM3PerYear ||
                (importedFlowM3PerYear[cell] ?: 0.0) + toleranceM3PerYear < route.volumeM3PerYear) return@forEach
            expected[cell] = cell
            anchors[cell] = cell
        }
        return expected to anchors
    }

    /** Reconciles only dry, source-free coarse cells to the terminal their resolved graph uses.
     * Active runoff, imported flow, source ownership, and physical ports are never rewritten. */
    fun reconcileDryCellDestinations(
        authoritativeTerminalByCell: IntArray,
        resolvedTerminalByCell: IntArray,
        localRunoffM3PerYear: DoubleArray,
        importedFlowM3PerYear: Map<Int, Double>,
        accumulatedFlowM3PerYear: DoubleArray,
        physicalSourceCells: Set<Int>,
        protectedCells: Set<Int>,
        toleranceM3PerYear: Double = 1.0
    ): IntArray {
        val count = authoritativeTerminalByCell.size
        require(resolvedTerminalByCell.size == count && localRunoffM3PerYear.size == count &&
            accumulatedFlowM3PerYear.size == count)
        require(toleranceM3PerYear >= 0.0 && toleranceM3PerYear.isFinite())
        val result = authoritativeTerminalByCell.copyOf()
        for (cell in 0 until count) {
            if (resolvedTerminalByCell[cell] < 0 || resolvedTerminalByCell[cell] == result[cell] ||
                cell in physicalSourceCells || cell in protectedCells) continue
            if (localRunoffM3PerYear[cell] > toleranceM3PerYear ||
                (importedFlowM3PerYear[cell] ?: 0.0) > toleranceM3PerYear ||
                accumulatedFlowM3PerYear[cell] > toleranceM3PerYear) continue
            result[cell] = resolvedTerminalByCell[cell]
        }
        return result
    }

    fun coarseNode(coarseCell: Int, xM: Double, yM: Double, cellSizeM: Double, elevationM: Double) =
        RefinedNode(RefinedCellId(coarseCell, 0, 0), xM, yM, cellSizeM, elevationM,
            0.0, 0.0, 0.0, emptyList())

    fun refine(
        grid: RefinedPatchGrid,
        budget: RefinedPatchBudget,
        sources: List<RefinedPhysicalSource>,
        connectors: List<TypedPhysicalConnector> = emptyList()
    ): AdaptiveRefinementPatch {
        require(grid.coarseCell >= 0 && grid.coarseX >= 0 && grid.coarseY >= 0 && grid.cellSizeM > 0.0)
        require(grid.level in 1..2 && budget.precipitationM3PerYear >= 0.0 && budget.lossesM3PerYear >= 0.0)
        val orderedSources = validateSourceBudget(grid, budget, sources)
        val nodes = refinedNodes(grid, orderedSources)
        requireConnectorsWithinPatch(grid, nodes, connectors)
        val patch = AdaptiveRefinementPatch(grid.coarseCell, grid.level, nodes, connectors.sortedBy { it.crossingId })
        validate(patch, budget.precipitationM3PerYear, budget.lossesM3PerYear, orderedSources)
        return patch
    }

    private fun validateSourceBudget(
        grid: RefinedPatchGrid,
        budget: RefinedPatchBudget,
        sources: List<RefinedPhysicalSource>
    ): List<RefinedPhysicalSource> {
        val side = 1 shl grid.level
        val count = side * side
        require(sources.map { it.parentCell }.distinct().size == sources.size) { "Duplicate physical source identity" }
        val orderedSources = sources.sortedBy { it.parentCell }
        require(orderedSources.all { it.precipitationM3PerYear >= 0 && it.lossesM3PerYear >= 0 &&
            it.runoffM3PerYear >= 0 && it.destinationId.isNotBlank() && it.sourceSubcell in 0 until count &&
            kotlin.math.abs(it.runoffM3PerYear - (it.precipitationM3PerYear - it.lossesM3PerYear)) < 1e-7 })
        val sourceP = orderedSources.sumOf { it.precipitationM3PerYear }
        val sourceL = orderedSources.sumOf { it.lossesM3PerYear }
        require(kotlin.math.abs(sourceP - budget.precipitationM3PerYear) <= 1e-6 * maxOf(1.0, budget.precipitationM3PerYear))
        require(kotlin.math.abs(sourceL - budget.lossesM3PerYear) <= 1e-6 * maxOf(1.0, budget.lossesM3PerYear))
        return orderedSources
    }

    private fun refinedNodes(grid: RefinedPatchGrid, orderedSources: List<RefinedPhysicalSource>): List<RefinedNode> {
        val side = 1 shl grid.level
        val count = side * side
        return (0 until count).map { sub ->
            val sx = sub % side; val sy = sub / side
            val colocatedSources = orderedSources.filter { it.sourceSubcell == sub }
            val p = colocatedSources.sumOf { it.precipitationM3PerYear }
            val loss = colocatedSources.sumOf { it.lossesM3PerYear }
            RefinedNode(RefinedCellId(grid.coarseCell, grid.level, sub),
                grid.originX_M + grid.coarseX * grid.cellSizeM + (sx + .5) * grid.cellSizeM / side,
                grid.originY_M + grid.coarseY * grid.cellSizeM + (sy + .5) * grid.cellSizeM / side,
                grid.cellSizeM / side, grid.coarseElevationM, p, loss, p - loss,
                colocatedSources.filter { it.runoffM3PerYear > 0.0 }.map {
                    RefinedSourceContribution(it.parentCell, it.runoffM3PerYear, it.destinationId)
                }.sortedBy { it.parentCell })
        }
    }

    private fun requireConnectorsWithinPatch(grid: RefinedPatchGrid, nodes: List<RefinedNode>, connectors: List<TypedPhysicalConnector>) {
        val side = 1 shl grid.level
        val count = side * side
        require(connectors.all { connector ->
            val cell = nodes.getOrNull(connector.nodeId.subcell)
            connector.crossingId.isNotBlank() && connector.source.isNotBlank() && connector.destination.isNotBlank() &&
                connector.nodeId.coarseCell == grid.coarseCell && connector.nodeId.level == grid.level &&
                connector.nodeId.subcell in 0 until count && connector.volumeM3PerYear >= 0.0 &&
                connector.xM in (grid.coarseX * grid.cellSizeM)..((grid.coarseX + 1) * grid.cellSizeM) &&
                connector.yM in (grid.coarseY * grid.cellSizeM)..((grid.coarseY + 1) * grid.cellSizeM) && cell != null &&
                kotlin.math.hypot(connector.xM - cell.xM, connector.yM - cell.yM) <=
                kotlin.math.sqrt(2.0) * (grid.cellSizeM / side) / 2.0 + 1e-9
        }) { "Physical connector is outside the patch or exceeds its local subcell connector length" }
    }

    /** D8 neighbor lookup across coarse and refined cells, using physical footprints. */
    fun adjacent(a: RefinedNode, b: RefinedNode): Boolean {
        val dx = kotlin.math.abs(a.xM - b.xM); val dy = kotlin.math.abs(a.yM - b.yM)
        val reach = (a.cellSizeM + b.cellSizeM) / 2.0 + 1e-9
        return kotlin.math.abs(a.id.level - b.id.level) <= 1 && (dx > 1e-9 || dy > 1e-9) && dx <= reach && dy <= reach
    }

    fun transitions(nodes: Collection<RefinedNode>): List<Pair<RefinedCellId, RefinedCellId>> =
        nodes.sortedBy { it.id }.flatMapIndexed { index, a ->
            nodes.drop(index + 1).filter { b -> a.id.level != b.id.level && adjacent(a, b) }
                .map { b -> a.id to b.id }
        }

    /** Routes a typed transit-only connector on a local 4x overlay. Coarse runoff stays owned and
     * routed by the base graph; the overlay contains no second copy of that local source budget. */
    fun routeTypedConnector(
        crossing: TypedConnectorCrossing,
        target: TypedConnectorTarget,
        grid: TypedConnectorFineGrid,
        conditioning: TypedConnectorConditioning = TypedConnectorConditioning()
    ): TypedAdaptiveConnectorRoute? = TypedConnectorRouter(crossing, target, grid, conditioning).route()

    /**
     * Single-use router for one typed connector on the local 4x overlay.
     * Coarse runoff stays owned and routed by the base graph; the overlay
     * contains no second copy of that local source budget.
     */
    private class TypedConnectorRouter(
        private val crossing: TypedConnectorCrossing,
        private val target: TypedConnectorTarget,
        private val grid: TypedConnectorFineGrid,
        private val conditioning: TypedConnectorConditioning
    ) {
        private val scale = 4
        private val fineWidth = grid.width * scale
        private val fineHeight = grid.height * scale
        private val fineSize = grid.cellSizeM / scale.toDouble()

        private data class FineEndpoints(val start: Int, val target: Int, val targetCenterX: Double, val targetCenterY: Double)
        private data class ConditionedPath(val conditioned: DoubleArray, val crossingConditionedM: Double)

        fun route(): TypedAdaptiveConnectorRoute? {
            val endpoints = fineEndpoints() ?: return null
            val search = ConflictAwareRegionalRouter.findPath(endpoints.start, endpoints.target,
                ConflictAwareRegionalRouter.PathSearchGrid(fineWidth, fineHeight, grid.allowedFineCells, grid.fineElevationM),
                ConflictAwareRegionalRouter.PathSearchConstraints(incompatibleTransitions = conditioning.incompatibleTransitions))
            val path = search.path ?: return null
            if (path.distinct().size != path.size) return null
            val conditioned = conditionPath(path) ?: return null
            if (kotlin.math.abs(conditioned.crossingConditionedM - crossing.originalElevationM) > conditioning.maxConditioningM + 1e-9) return null
            return TypedAdaptiveConnectorRoute(crossing.crossingId, crossing.crossingX_M, crossing.crossingY_M, target.terminalChildCell,
                target.volumeM3PerYear, crossing.originalElevationM, conditioned.crossingConditionedM,
                connectorVertices(path, conditioned.conditioned))
        }

        private fun fineEndpoints(): FineEndpoints? {
            require(grid.width > 0 && grid.height > 0 && grid.cellSizeM > 0 && grid.fineElevationM.size == grid.width * grid.height * 16 &&
                grid.allowedFineCells.size == grid.fineElevationM.size && target.terminalChildCell in 0 until grid.width * grid.height &&
                target.volumeM3PerYear >= 0.0 && crossing.crossingX_M.isFinite() && crossing.crossingY_M.isFinite())
            val start = fineCell(crossing.crossingX_M, crossing.crossingY_M)
            val targetCoarseX = target.terminalChildCell % grid.width
            val targetCoarseY = target.terminalChildCell / grid.width
            val targetCenterX = grid.bounds.minX + (targetCoarseX + .5) * grid.cellSizeM
            val targetCenterY = grid.bounds.minY + (targetCoarseY + .5) * grid.cellSizeM
            val targetCell = fineCell(targetCenterX, targetCenterY)
            if (grid.fineElevationM.any { !it.isFinite() } || !grid.allowedFineCells[start] || !grid.allowedFineCells[targetCell]) return null
            if (!endpointsWithinConnectorLength(start, targetCell, targetCenterX, targetCenterY)) return null
            return FineEndpoints(start, targetCell, targetCenterX, targetCenterY)
        }

        private fun conditionPath(path: IntArray): ConditionedPath? {
            val conditioned = DoubleArray(path.size)
            val shared = conditioning.sharedCrossingElevationM
            val crossingConditioned = if (shared == null) conditionUnshared(path, conditioned)
                else conditionShared(path, conditioned, shared)
            return crossingConditioned?.let { ConditionedPath(conditioned, it) }
        }

        private fun fineCell(xM: Double, yM: Double): Int {
            val x = kotlin.math.round((xM - grid.bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
            val y = kotlin.math.round((yM - grid.bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
            return y * fineWidth + x
        }

        private fun endpointsWithinConnectorLength(start: Int, targetCell: Int, targetCenterX: Double, targetCenterY: Double): Boolean {
            val bounds = grid.bounds
            val maximumConnectorLength = kotlin.math.sqrt(2.0) * fineSize / 2.0
            val startX = bounds.minX + (start % fineWidth + .5) * fineSize
            val startY = bounds.minY + (start / fineWidth + .5) * fineSize
            val targetX = bounds.minX + (targetCell % fineWidth + .5) * fineSize
            val targetY = bounds.minY + (targetCell / fineWidth + .5) * fineSize
            return !(kotlin.math.hypot(crossing.crossingX_M - startX, crossing.crossingY_M - startY) > maximumConnectorLength + 1e-9 ||
                kotlin.math.hypot(targetX - targetCenterX, targetY - targetCenterY) > maximumConnectorLength + 1e-9)
        }

        private fun conditionUnshared(path: IntArray, conditioned: DoubleArray): Double? {
            var downstream = target.terminalElevationM
            for (i in path.indices.reversed()) {
                val elevation = grid.fineElevationM[path[i]]
                conditioned[i] = maxOf(elevation, downstream + .01)
                if (conditioned[i] - elevation > conditioning.maxConditioningM + 1e-9) return null
                downstream = conditioned[i]
            }
            return maxOf(crossing.originalElevationM, (conditioned.firstOrNull() ?: target.terminalElevationM) + .01)
        }

        private fun conditionShared(path: IntArray, conditioned: DoubleArray, sharedCrossingElevationM: Double): Double? {
            val minimumRequiredAtStart = target.terminalElevationM + path.size * .01
            if (sharedCrossingElevationM < minimumRequiredAtStart - 1e-9) return null
            var upstreamElevation = sharedCrossingElevationM
            for (i in path.indices) {
                val upper = upstreamElevation - .01
                val lower = target.terminalElevationM + (path.size - i) * .01
                if (lower > upper + 1e-9) return null
                // Floating point arithmetic can invert a mathematically equal interval by a few
                // ulps (for example 0.05 versus 0.049999999999999996). Preserve the shared
                // endpoint grade and clamp to the nearer representable bound in that case.
                conditioned[i] = if (lower <= upper) grid.fineElevationM[path[i]].coerceIn(lower, upper)
                    else upper
                if (kotlin.math.abs(conditioned[i] - grid.fineElevationM[path[i]]) > conditioning.maxConditioningM + 1e-9) return null
                upstreamElevation = conditioned[i]
            }
            return sharedCrossingElevationM
        }

        private fun connectorVertices(path: IntArray, conditioned: DoubleArray): List<AdaptiveConnectorVertex> =
            path.mapIndexed { i, fine ->
                val x = fine % fineWidth; val y = fine / fineWidth
                AdaptiveConnectorVertex(RefinedCellId((y / scale) * grid.width + x / scale, 2,
                    (y % scale) * scale + x % scale), grid.bounds.minX + (x + .5) * fineSize,
                    grid.bounds.minY + (y + .5) * fineSize, grid.fineElevationM[fine], conditioned[i])
            }
    }

    /** Applies a shared bounded fill to all typed routes in the patch and their coarse exits. */
    fun conditionRoutes(patch: AdaptiveRefinementPatch, flows: List<AdaptiveFlowPath>,
                        coarseExitElevationM: Map<Int, Double>, maxConditioningM: Double): AdaptiveRefinementPatch? {
        val nodes = patch.nodes.associateBy { it.id }
        val edges = flows.flatMap { flow -> flow.path.zipWithNext() }.distinct()
        if (!hasAcyclicRouteOrder(nodes, edges)) return null
        val result = applyConditioningPasses(nodes, flows, coarseExitElevationM, maxConditioningM) ?: return null
        val conditioned = result.conditioned
        if (result.changed || edges.any { (from, to) -> conditioned.getValue(from) < conditioned.getValue(to) + 0.009 }) return null
        return patch.copy(nodes = patch.nodes.map { it.copy(conditionedElevationM = conditioned.getValue(it.id)) })
    }

    private data class ConditioningPassResult(val conditioned: MutableMap<RefinedCellId, Double>, val changed: Boolean)

    /** Kahn topological check over the route edges; false when an edge endpoint is outside the patch or a cycle remains. */
    private fun hasAcyclicRouteOrder(nodes: Map<RefinedCellId, RefinedNode>, edges: List<Pair<RefinedCellId, RefinedCellId>>): Boolean {
        val outgoing = edges.groupBy({ it.first }, { it.second })
        val indegree = nodes.keys.associateWith { 0 }.toMutableMap()
        for ((_, to) in edges) {
            indegree[to] = indegree[to]?.plus(1) ?: return false
        }
        val queue = java.util.PriorityQueue<RefinedCellId>()
        indegree.filterValues { it == 0 }.keys.forEach(queue::add)
        var processed = 0
        while (queue.isNotEmpty()) {
            val at = queue.remove(); processed++
            outgoing[at].orEmpty().forEach { to ->
                indegree[to] = indegree.getValue(to) - 1
                if (indegree[to] == 0) queue += to
            }
        }
        return processed == nodes.size
    }

    /**
     * Iterates the shared fill passes (flows in flowId order, paths reversed)
     * until stable, the pass bound is exhausted, or the conditioning budget
     * is exceeded inside a pass. Null results preserve the original
     * non-local-return failure points.
     */
    private fun applyConditioningPasses(
        nodes: Map<RefinedCellId, RefinedNode>,
        flows: List<AdaptiveFlowPath>,
        coarseExitElevationM: Map<Int, Double>,
        maxConditioningM: Double
    ): ConditioningPassResult? {
        val conditioned = nodes.mapValues { it.value.elevationM }.toMutableMap()
        var changed = true; var passes = 0
        while (changed && passes++ <= nodes.size) {
            changed = false
            for (flow in flows.sortedBy { it.flowId }) {
                val exitCell = flow.coarseTransitionChildCell ?: return null
                var downstreamElevation = coarseExitElevationM[exitCell] ?: return null
                for (id in flow.path.asReversed()) {
                    val needed = downstreamElevation + 0.01
                    if (needed > conditioned.getValue(id) + 1e-9) {
                        conditioned[id] = needed
                        changed = true
                    }
                    downstreamElevation = conditioned.getValue(id)
                }
            }
            if (conditioned.any { (id, z) -> kotlin.math.abs(z - nodes.getValue(id).elevationM) > maxConditioningM + 1e-9 }) return null
        }
        return ConditioningPassResult(conditioned, changed)
    }

    /** Builds deterministic, source-specific D8 routes inside a patch. Every source remains a
     * separate commodity even when several source footprints overlap the same refined cells. */
    fun route(patch: AdaptiveRefinementPatch, outletById: Map<String, RefinedCellId>,
              incompatibleTransitions: Set<Pair<RefinedCellId, RefinedCellId>> = emptySet()): List<AdaptiveFlowPath> {
        val byId = patch.nodes.associateBy { it.id }
        require(byId.size == patch.nodes.size)
        fun path(from: RefinedCellId, to: RefinedCellId): List<RefinedCellId> {
            require(from in byId && to in byId)
            var x = from.subcell % (1 shl from.level); var y = from.subcell / (1 shl from.level)
            val tx = to.subcell % (1 shl to.level); val ty = to.subcell / (1 shl to.level)
            require(from.coarseCell == to.coarseCell && from.level == to.level)
            val result = mutableListOf(from)
            while (x != tx || y != ty) {
                x += (tx - x).compareTo(0); y += (ty - y).compareTo(0)
                result += RefinedCellId(from.coarseCell, from.level, y * (1 shl from.level) + x)
            }
            require(result.zipWithNext().all { (a, b) ->
                adjacent(byId.getValue(a), byId.getValue(b)) && (a to b) !in incompatibleTransitions
            }) { "Adaptive route crosses an incompatible physical flow path" }
            return result
        }
        val flows = mutableListOf<AdaptiveFlowPath>()
        patch.nodes.forEach { node -> node.sourceContributions.forEach { contribution ->
            val outlet = outletById[contribution.destinationId] ?: error("Missing outlet ${contribution.destinationId}")
            flows += AdaptiveFlowPath("source:${contribution.parentCell}:${node.id.subcell}",
                path(node.id, outlet), contribution.destinationId, contribution.runoffM3PerYear, false)
        } }
        patch.connectors.forEach { connector ->
            val destination = outletById[connector.destination] ?: error("Missing connector outlet ${connector.destination}")
            flows += AdaptiveFlowPath("port:${connector.crossingId}", path(connector.nodeId, destination),
                connector.destination, connector.volumeM3PerYear, true)
        }
        require(flows.all { it.path.distinct().size == it.path.size })
        return flows.sortedBy { it.flowId }
    }

    fun validate(patch: AdaptiveRefinementPatch, precipitation: Double, losses: Double,
                 sources: List<RefinedPhysicalSource> = emptyList()) {
        require(patch.nodes.map { it.id }.distinct().size == patch.nodes.size)
        require(kotlin.math.abs(patch.nodes.sumOf { it.precipitationM3PerYear } - precipitation) <= 1e-6 * maxOf(1.0, precipitation))
        require(kotlin.math.abs(patch.nodes.sumOf { it.lossesM3PerYear } - losses) <= 1e-6 * maxOf(1.0, losses))
        require(patch.nodes.all { kotlin.math.abs(it.runoffM3PerYear - (it.precipitationM3PerYear - it.lossesM3PerYear)) < 1e-7 })
        val sourceFlows = patch.nodes.flatMap { it.sourceContributions }.groupBy { it.parentCell }
        sources.forEach { source ->
            val contributions = sourceFlows[source.parentCell].orEmpty()
            require(contributions.all { it.destinationId == source.destinationId })
            require(kotlin.math.abs(contributions.sumOf { it.runoffM3PerYear } - source.runoffM3PerYear) <=
                1e-6 * maxOf(1.0, source.runoffM3PerYear))
        }
        require(patch.connectors.map { it.crossingId }.distinct().size == patch.connectors.size)
    }
}
