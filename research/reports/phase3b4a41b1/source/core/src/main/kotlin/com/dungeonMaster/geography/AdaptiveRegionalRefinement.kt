package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.geography.regionalstage.ConflictAwareRegionalRouter
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrainresearch.*


/** Explicit local refinement overlay. Coarse arrays remain authoritative; patches replace their
 * footprint for routing and carry source ownership into every deterministic fine cell. */
data class RefinedCellId(val coarseCell: Int, val level: Int, val subcell: Int) : Comparable<RefinedCellId> {
    override fun compareTo(other: RefinedCellId): Int =
        compareValuesBy(this, other, RefinedCellId::coarseCell, RefinedCellId::level, RefinedCellId::subcell)
}

data class RefinedPhysicalSource(
    val parentCell: Int,
    val precipitationM3PerYear: Double,
    val lossesM3PerYear: Double,
    val runoffM3PerYear: Double,
    val destinationId: String,
    val sourceSubcell: Int
)

data class RefinedSourceContribution(val parentCell: Int, val runoffM3PerYear: Double, val destinationId: String)

data class RefinedNode(
    val id: RefinedCellId,
    val xM: Double,
    val yM: Double,
    val cellSizeM: Double,
    val elevationM: Double,
    val precipitationM3PerYear: Double,
    val lossesM3PerYear: Double,
    val runoffM3PerYear: Double,
    val sourceContributions: List<RefinedSourceContribution>,
    val conditionedElevationM: Double = elevationM
)

data class TypedPhysicalConnector(
    val crossingId: String,
    val nodeId: RefinedCellId,
    val xM: Double,
    val yM: Double,
    val volumeM3PerYear: Double,
    val source: String,
    val destination: String
)

data class AdaptiveRefinementPatch(
    val coarseCell: Int,
    val level: Int,
    val nodes: List<RefinedNode>,
    val connectors: List<TypedPhysicalConnector>
)

data class AdaptiveFlowPath(
    val flowId: String,
    val path: List<RefinedCellId>,
    val destinationId: String,
    val volumeM3PerYear: Double,
    val importedTransit: Boolean,
    val coarseTransitionChildCell: Int? = null,
    val coarseContinuationChildCells: List<Int> = emptyList()
)

data class AdaptiveConnectorVertex(
    val id: RefinedCellId,
    val xM: Double,
    val yM: Double,
    val originalElevationM: Double,
    val conditionedElevationM: Double
)

data class TypedAdaptiveConnectorRoute(
    val crossingId: String,
    val crossingX_M: Double,
    val crossingY_M: Double,
    val terminalChildCell: Int,
    val volumeM3PerYear: Double,
    val crossingOriginalElevationM: Double,
    val crossingConditionedElevationM: Double,
    val vertices: List<AdaptiveConnectorVertex>
)

enum class RegionalTransferAccounting { OWNERSHIP, SPATIAL }

/** Exportable conservation terms with ownership and physical-crossing accounts kept disjoint. */
data class AdaptiveRegionalLedger(
    val localPrecipitationM3PerYear: Double,
    val localPhysicalLossesM3PerYear: Double,
    val netLocalRunoffM3PerYear: Double,
    val ownershipInflowM3PerYear: Double,
    val ownershipOutflowM3PerYear: Double,
    val spatialCrossingInflowM3PerYear: Double,
    val spatialCrossingOutflowM3PerYear: Double,
    val intermediateTransitInflowM3PerYear: Double,
    val intermediateTransitOutflowM3PerYear: Double,
    val oceanDischargeM3PerYear: Double,
    val worldBoundaryDischargeM3PerYear: Double,
    val otherTerminalDischargeM3PerYear: Double
) {
    init {
        val values = listOf(localPrecipitationM3PerYear, localPhysicalLossesM3PerYear,
            netLocalRunoffM3PerYear, ownershipInflowM3PerYear, ownershipOutflowM3PerYear,
            spatialCrossingInflowM3PerYear, spatialCrossingOutflowM3PerYear,
            intermediateTransitInflowM3PerYear, intermediateTransitOutflowM3PerYear,
            oceanDischargeM3PerYear, worldBoundaryDischargeM3PerYear, otherTerminalDischargeM3PerYear)
        require(values.all { it.isFinite() && it >= 0.0 })
        require(kotlin.math.abs(netLocalRunoffM3PerYear -
            (localPrecipitationM3PerYear - localPhysicalLossesM3PerYear)) <=
            1e-6 * maxOf(1.0, localPrecipitationM3PerYear))
    }

    fun reconstructResidual(accounting: RegionalTransferAccounting): Double {
        val incoming = when (accounting) {
            RegionalTransferAccounting.OWNERSHIP -> ownershipInflowM3PerYear + intermediateTransitInflowM3PerYear
            RegionalTransferAccounting.SPATIAL -> spatialCrossingInflowM3PerYear
        }
        val outgoing = when (accounting) {
            RegionalTransferAccounting.OWNERSHIP -> ownershipOutflowM3PerYear + intermediateTransitOutflowM3PerYear
            RegionalTransferAccounting.SPATIAL -> spatialCrossingOutflowM3PerYear
        }
        return netLocalRunoffM3PerYear + incoming - outgoing - oceanDischargeM3PerYear -
            worldBoundaryDischargeM3PerYear - otherTerminalDischargeM3PerYear
    }
}

data class SharedBoundaryElevation(
    val crossingId: String,
    val xM: Double,
    val yM: Double,
    val upstreamOriginalM: Double,
    val downstreamOriginalM: Double,
    val upstreamConditionedM: Double,
    val downstreamConditionedM: Double,
    val sharedConditionedM: Double,
    val conditioningLimitM: Double
) {
    val discontinuityM: Double get() = downstreamConditionedM - upstreamConditionedM
    val isDownhill: Boolean get() = discontinuityM <= 1e-9
    val profilesCompatible: Boolean get() = kotlin.math.abs(upstreamConditionedM - sharedConditionedM) <= 1e-9 &&
        kotlin.math.abs(downstreamConditionedM - sharedConditionedM) <= 1e-9
    val withinConditioningLimit: Boolean get() =
        kotlin.math.abs(sharedConditionedM - upstreamOriginalM) <= conditioningLimitM + 1e-9 &&
            kotlin.math.abs(sharedConditionedM - downstreamOriginalM) <= conditioningLimitM + 1e-9
    val isCompatible: Boolean get() = isDownhill && profilesCompatible && withinConditioningLimit
}

/** Resolves a physical crossing from both sides at once, independent of region build order. */
object SharedBoundaryElevationResolver {
    fun resolve(crossingId: String, xM: Double, yM: Double, upstreamOriginalM: Double,
                downstreamOriginalM: Double, conditioningLimitM: Double,
                upstreamConditionedM: Double = upstreamOriginalM,
                downstreamConditionedM: Double = downstreamOriginalM): SharedBoundaryElevation {
        require(crossingId.isNotBlank() && xM.isFinite() && yM.isFinite())
        require(upstreamOriginalM.isFinite() && downstreamOriginalM.isFinite() && conditioningLimitM >= 0.0)
        // Shared surface is canonical and symmetric. A downstream drop is retained when present;
        // otherwise the lower original side is selected to avoid introducing an uphill step.
        require(upstreamConditionedM.isFinite() && downstreamConditionedM.isFinite())
        val shared = minOf(upstreamConditionedM, downstreamConditionedM)
        return SharedBoundaryElevation(crossingId, xM, yM, upstreamOriginalM, downstreamOriginalM,
            shared, shared, shared, conditioningLimitM)
    }
}

/** Builds level-1 2x2 or level-2 4x4 overlays without changing the base grid or source budget. */
object AdaptiveRegionalRefinement {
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
        coarseCell: Int,
        coarseX: Int,
        coarseY: Int,
        cellSizeM: Double,
        coarseElevationM: Double,
        precipitationM3PerYear: Double,
        lossesM3PerYear: Double,
        sources: List<RefinedPhysicalSource>,
        level: Int,
        connectors: List<TypedPhysicalConnector> = emptyList(),
        originX_M: Double = 0.0,
        originY_M: Double = 0.0
    ): AdaptiveRefinementPatch {
        require(coarseCell >= 0 && coarseX >= 0 && coarseY >= 0 && cellSizeM > 0.0)
        require(level in 1..2 && precipitationM3PerYear >= 0.0 && lossesM3PerYear >= 0.0)
        val side = 1 shl level
        val count = side * side
        require(sources.map { it.parentCell }.distinct().size == sources.size) { "Duplicate physical source identity" }
        val orderedSources = sources.sortedBy { it.parentCell }
        require(orderedSources.all { it.precipitationM3PerYear >= 0 && it.lossesM3PerYear >= 0 &&
            it.runoffM3PerYear >= 0 && it.destinationId.isNotBlank() && it.sourceSubcell in 0 until count &&
            kotlin.math.abs(it.runoffM3PerYear - (it.precipitationM3PerYear - it.lossesM3PerYear)) < 1e-7 })
        val sourceP = orderedSources.sumOf { it.precipitationM3PerYear }
        val sourceL = orderedSources.sumOf { it.lossesM3PerYear }
        require(kotlin.math.abs(sourceP - precipitationM3PerYear) <= 1e-6 * maxOf(1.0, precipitationM3PerYear))
        require(kotlin.math.abs(sourceL - lossesM3PerYear) <= 1e-6 * maxOf(1.0, lossesM3PerYear))
        val nodes = (0 until count).map { sub ->
            val sx = sub % side; val sy = sub / side
            val colocatedSources = orderedSources.filter { it.sourceSubcell == sub }
            val p = colocatedSources.sumOf { it.precipitationM3PerYear }
            val loss = colocatedSources.sumOf { it.lossesM3PerYear }
            RefinedNode(RefinedCellId(coarseCell, level, sub),
                originX_M + coarseX * cellSizeM + (sx + .5) * cellSizeM / side,
                originY_M + coarseY * cellSizeM + (sy + .5) * cellSizeM / side,
                cellSizeM / side, coarseElevationM, p, loss, p - loss,
                colocatedSources.filter { it.runoffM3PerYear > 0.0 }.map {
                    RefinedSourceContribution(it.parentCell, it.runoffM3PerYear, it.destinationId)
                }.sortedBy { it.parentCell })
        }
        require(connectors.all { connector ->
            val cell = nodes.getOrNull(connector.nodeId.subcell)
            connector.crossingId.isNotBlank() && connector.source.isNotBlank() && connector.destination.isNotBlank() &&
                connector.nodeId.coarseCell == coarseCell && connector.nodeId.level == level &&
                connector.nodeId.subcell in 0 until count && connector.volumeM3PerYear >= 0.0 &&
                connector.xM in (coarseX * cellSizeM)..((coarseX + 1) * cellSizeM) &&
                connector.yM in (coarseY * cellSizeM)..((coarseY + 1) * cellSizeM) && cell != null &&
                kotlin.math.hypot(connector.xM - cell.xM, connector.yM - cell.yM) <=
                kotlin.math.sqrt(2.0) * (cellSizeM / side) / 2.0 + 1e-9
        }) { "Physical connector is outside the patch or exceeds its local subcell connector length" }
        val patch = AdaptiveRefinementPatch(coarseCell, level, nodes, connectors.sortedBy { it.crossingId })
        validate(patch, precipitationM3PerYear, lossesM3PerYear, orderedSources)
        return patch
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
        crossingId: String, crossingX_M: Double, crossingY_M: Double,
        bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int,
        terminalChildCell: Int, terminalElevationM: Double, volumeM3PerYear: Double,
        fineElevationM: DoubleArray, allowedFineCells: BooleanArray,
        incompatibleTransitions: Set<Pair<Int, Int>> = emptySet(), maxConditioningM: Double = 100.0,
        crossingOriginalElevationM: Double,
        sharedCrossingElevationM: Double? = null
    ): TypedAdaptiveConnectorRoute? {
        require(width > 0 && height > 0 && cellSizeM > 0 && fineElevationM.size == width * height * 16 &&
            allowedFineCells.size == fineElevationM.size && terminalChildCell in 0 until width * height &&
            volumeM3PerYear >= 0.0 && crossingX_M.isFinite() && crossingY_M.isFinite())
        val scale = 4
        val fineWidth = width * scale; val fineHeight = height * scale
        val fineSize = cellSizeM / scale.toDouble()
        fun fineCell(xM: Double, yM: Double): Int {
            val x = kotlin.math.round((xM - bounds.minX) / fineSize - .5).toInt().coerceIn(0, fineWidth - 1)
            val y = kotlin.math.round((yM - bounds.minY) / fineSize - .5).toInt().coerceIn(0, fineHeight - 1)
            return y * fineWidth + x
        }
        val start = fineCell(crossingX_M, crossingY_M)
        val targetCoarseX = terminalChildCell % width
        val targetCoarseY = terminalChildCell / width
        val target = fineCell(bounds.minX + (targetCoarseX + .5) * cellSizeM,
            bounds.minY + (targetCoarseY + .5) * cellSizeM)
        if (fineElevationM.any { !it.isFinite() } || !allowedFineCells[start] || !allowedFineCells[target]) return null
        val maximumConnectorLength = kotlin.math.sqrt(2.0) * fineSize / 2.0
        val startX = bounds.minX + (start % fineWidth + .5) * fineSize
        val startY = bounds.minY + (start / fineWidth + .5) * fineSize
        val targetX = bounds.minX + (target % fineWidth + .5) * fineSize
        val targetY = bounds.minY + (target / fineWidth + .5) * fineSize
        if (kotlin.math.hypot(crossingX_M - startX, crossingY_M - startY) > maximumConnectorLength + 1e-9 ||
            kotlin.math.hypot(targetX - (bounds.minX + (targetCoarseX + .5) * cellSizeM),
                targetY - (bounds.minY + (targetCoarseY + .5) * cellSizeM)) > maximumConnectorLength + 1e-9) return null
        val search = ConflictAwareRegionalRouter.findPath(start, target, fineWidth, fineHeight,
            allowedFineCells, fineElevationM, incompatibleTransitions = incompatibleTransitions)
        val path = search.path ?: return null
        if (path.distinct().size != path.size) return null
        val conditioned = DoubleArray(path.size)
        val crossingConditioned: Double
        if (sharedCrossingElevationM == null) {
            var downstream = terminalElevationM
            for (i in path.indices.reversed()) {
                val elevation = fineElevationM[path[i]]
                conditioned[i] = maxOf(elevation, downstream + .01)
                if (conditioned[i] - elevation > maxConditioningM + 1e-9) return null
                downstream = conditioned[i]
            }
            crossingConditioned = maxOf(crossingOriginalElevationM, (conditioned.firstOrNull() ?: terminalElevationM) + .01)
        } else {
            crossingConditioned = sharedCrossingElevationM
            val minimumRequiredAtStart = terminalElevationM + path.size * .01
            if (crossingConditioned < minimumRequiredAtStart - 1e-9) return null
            var upstreamElevation = crossingConditioned
            for (i in path.indices) {
                val upper = upstreamElevation - .01
                val lower = terminalElevationM + (path.size - i) * .01
                if (lower > upper + 1e-9) return null
                // Floating point arithmetic can invert a mathematically equal interval by a few
                // ulps (for example 0.05 versus 0.049999999999999996). Preserve the shared
                // endpoint grade and clamp to the nearer representable bound in that case.
                conditioned[i] = if (lower <= upper) fineElevationM[path[i]].coerceIn(lower, upper)
                    else upper
                if (kotlin.math.abs(conditioned[i] - fineElevationM[path[i]]) > maxConditioningM + 1e-9) return null
                upstreamElevation = conditioned[i]
            }
        }
        if (kotlin.math.abs(crossingConditioned - crossingOriginalElevationM) > maxConditioningM + 1e-9) return null
        val vertices = path.mapIndexed { i, fine ->
            val x = fine % fineWidth; val y = fine / fineWidth
            AdaptiveConnectorVertex(RefinedCellId((y / scale) * width + x / scale, 2,
                (y % scale) * scale + x % scale), bounds.minX + (x + .5) * fineSize,
                bounds.minY + (y + .5) * fineSize, fineElevationM[fine], conditioned[i])
        }
        return TypedAdaptiveConnectorRoute(crossingId, crossingX_M, crossingY_M, terminalChildCell,
            volumeM3PerYear, crossingOriginalElevationM, crossingConditioned, vertices)
    }

    /** Applies a shared bounded fill to all typed routes in the patch and their coarse exits. */
    fun conditionRoutes(patch: AdaptiveRefinementPatch, flows: List<AdaptiveFlowPath>,
                        coarseExitElevationM: Map<Int, Double>, maxConditioningM: Double): AdaptiveRefinementPatch? {
        val nodes = patch.nodes.associateBy { it.id }
        val edges = flows.flatMap { flow -> flow.path.zipWithNext() }.distinct()
        val outgoing = edges.groupBy({ it.first }, { it.second })
        val indegree = nodes.keys.associateWith { 0 }.toMutableMap()
        edges.forEach { (_, to) -> indegree[to] = (indegree[to] ?: return null) + 1 }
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
        if (processed != nodes.size) return null
        val conditioned = nodes.mapValues { it.value.elevationM }.toMutableMap()
        var changed = true; var passes = 0
        while (changed && passes++ <= nodes.size) {
            changed = false
            flows.sortedBy { it.flowId }.forEach { flow ->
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
        if (changed || edges.any { (from, to) -> conditioned.getValue(from) < conditioned.getValue(to) + 0.009 }) return null
        return patch.copy(nodes = patch.nodes.map { it.copy(conditionedElevationM = conditioned.getValue(it.id)) })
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
