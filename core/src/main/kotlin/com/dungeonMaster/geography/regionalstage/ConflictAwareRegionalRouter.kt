package com.dungeonMaster.geography.regionalstage

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Bounded deterministic D8 search for one physical corridor. */
internal object ConflictAwareRegionalRouter {
    data class RouteRequest(val id: String, val start: Int, val end: Int, val allowed: BooleanArray)
    data class RouteSet(val status: String, val paths: Map<String, IntArray>, val reroutes: Int, val message: String? = null)
    data class Result(val status: String, val path: IntArray?, val expandedNodes: Int, val message: String? = null)

    /** Raster authority for one corridor search: dimensions, eligibility mask and elevations (borrowed, never mutated). */
    data class PathSearchGrid(val width: Int, val height: Int, val allowed: BooleanArray, val elevationM: DoubleArray)

    /** Search constraints: fixed downstream edges, optional conditioning reference, expansion budget and incompatible transitions. */
    data class PathSearchConstraints(
        val existingDownstream: Map<Int, Int> = emptyMap(),
        val conditioningReferenceM: DoubleArray? = null,
        val maxExpandedNodes: Int? = null,
        val incompatibleTransitions: Set<Pair<Int, Int>> = emptySet()
    )

    /** Shared raster surface for a route set (endpoints/eligibility stay per-request). */
    data class RouteSetSurface(val width: Int, val height: Int, val elevationM: DoubleArray)

    /** Route-set policy: fixed downstream edges, reroute bound and conditioning reference. */
    data class RouteSetPolicy(
        val fixedDownstream: Map<Int, Int> = emptyMap(),
        val maxReroutes: Int = 4,
        val conditioningReferenceM: DoubleArray? = null
    )

    private data class Candidate(val cell: Int, val cost: Double, val estimate: Double) : Comparable<Candidate> {
        override fun compareTo(other: Candidate): Int = compareValuesBy(this, other, Candidate::estimate, Candidate::cell)
    }

    fun findPath(
        start: Int, end: Int,
        grid: PathSearchGrid,
        constraints: PathSearchConstraints = PathSearchConstraints()
    ): Result {
        val count = grid.width * grid.height
        require(grid.width > 0 && grid.height > 0 && grid.allowed.size == count && grid.elevationM.size == count)
        require(constraints.conditioningReferenceM == null || (constraints.conditioningReferenceM.size == count && constraints.conditioningReferenceM.all { it.isFinite() }))
        val budget = constraints.maxExpandedNodes ?: grid.width * grid.height * 4
        require(budget > 0)
        if (start !in 0 until count || end !in 0 until count || !grid.allowed[start] || !grid.allowed[end])
            return Result("NO_VALID_PATH", null, 0, "A corridor endpoint is not eligible")
        return PathSearchWorkspace(grid, constraints, start, end, budget).search()
    }

    /** Routes a deterministic set of corridors and retries once per blocked predecessor, within a strict bound. */
    fun findRoutes(requests: List<RouteRequest>, surface: RouteSetSurface, policy: RouteSetPolicy = RouteSetPolicy()): RouteSet {
        require(requests.map { it.id }.distinct().size == requests.size)
        require(policy.maxReroutes >= 0)
        return RouteSetBuilder(requests, surface, policy).routeAll()
    }

    /**
     * Single-use A* workspace for one corridor search. Owns the cost/previous
     * arrays and the priority queue for the duration of one findPath call;
     * only the final Result (with a freshly built path array) is published.
     */
    private class PathSearchWorkspace(
        private val grid: PathSearchGrid,
        private val constraints: PathSearchConstraints,
        private val start: Int,
        private val end: Int,
        private val budget: Int
    ) {
        private val cost = DoubleArray(grid.width * grid.height) { Double.POSITIVE_INFINITY }
        private val previous = IntArray(grid.width * grid.height) { -1 }
        private val queue = PriorityQueue<Candidate>()
        private var expanded = 0

        fun search(): Result {
            cost[start] = 0.0
            queue += Candidate(start, 0.0, heuristic(start))
            while (queue.isNotEmpty()) {
                val current = queue.remove()
                if (current.cost != cost[current.cell]) continue
                if (current.cell == end) break
                if (expanded >= budget) return Result("SEARCH_BUDGET_EXHAUSTED", null, expanded,
                    "Path search exceeded $budget expanded nodes")
                expanded++
                expand(current)
            }
            return reconstruct()
        }

        private fun heuristic(cell: Int): Double =
            max(abs(cell % grid.width - end % grid.width), abs(cell / grid.width - end / grid.width)).toDouble()

        private fun expand(current: Candidate) {
            val x = current.cell % grid.width; val y = current.cell / grid.width
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx; val ny = y + dy
                if (nx !in 0 until grid.width || ny !in 0 until grid.height) continue
                tryRelax(current.cell, ny * grid.width + nx, dx, dy, current.cost)
            }
        }

        private fun tryRelax(from: Int, next: Int, dx: Int, dy: Int, fromCost: Double) {
            if ((from to next) in constraints.incompatibleTransitions) return
            if (from in constraints.existingDownstream && constraints.existingDownstream[from] != next) return
            if (!grid.allowed[next]) return
            val candidate = fromCost + edgeCost(dx, dy, from, next)
            if (candidate + 1e-12 < cost[next]) {
                cost[next] = candidate
                previous[next] = from
                queue += Candidate(next, candidate, candidate + heuristic(next))
            }
        }

        private fun edgeCost(dx: Int, dy: Int, from: Int, to: Int): Double {
            val rise = max(0.0, grid.elevationM[to] - grid.elevationM[from])
            val relief = abs(grid.elevationM[to] - grid.elevationM[from])
            val conditionedRise = constraints.conditioningReferenceM?.let { max(0.0, it[to] - it[from]) } ?: 0.0
            val conditionedRelief = constraints.conditioningReferenceM?.let { abs(it[to] - it[from]) } ?: 0.0
            return (if (dx != 0 && dy != 0) sqrt(2.0) else 1.0) + rise * 0.05 + relief * 0.001 +
                conditionedRise * 0.025 + conditionedRelief * 0.001
        }

        private fun reconstruct(): Result {
            if (!cost[end].isFinite()) return Result("NO_VALID_PATH", null, expanded, "No eligible D8 corridor connects $start to $end")
            val reversed = mutableListOf<Int>()
            var at = end
            while (at >= 0) { reversed += at; if (at == start) break; at = previous[at] }
            if (reversed.last() != start) return Result("NO_VALID_PATH", null, expanded, "Path reconstruction failed")
            return Result("PASS", reversed.asReversed().toIntArray(), expanded)
        }
    }

    /**
     * Single-use builder for one route set. Owns the selected paths and the
     * reroute counter; composed downstream maps are rebuilt from the fixed
     * edges plus currently selected paths in sorted-id order, exactly as the
     * established embedding semantics require.
     */
    private class RouteSetBuilder(
        requests: List<RouteRequest>,
        private val surface: RouteSetSurface,
        private val policy: RouteSetPolicy
    ) {
        private val ordered = requests.sortedBy { it.id }
        private val paths = linkedMapOf<String, IntArray>()
        private var reroutes = 0

        fun routeAll(): RouteSet {
            for (request in ordered) {
                routeRequestTerminal(request)?.let { return it }
            }
            return RouteSet("PASS", paths.toSortedMap(), reroutes)
        }

        /** Returns a terminal failure result for this request, or null when it was routed. */
        private fun routeRequestTerminal(request: RouteRequest): RouteSet? {
            val fixed = composed() ?: return RouteSet("INCOMPATIBLE_EMBEDDED_ROUTES", paths, reroutes,
                "Previously selected paths have conflicting receivers")
            val attempt = findPath(request.start, request.end, gridFor(request), constraintsFor(fixed))
            if (attempt.path != null) { paths[request.id] = attempt.path; return null }
            if (attempt.status == "SEARCH_BUDGET_EXHAUSTED") return RouteSet(attempt.status, paths, reroutes, attempt.message)
            val repaired = tryRepair(request) ?: return RouteSet("NO_VALID_PATH", paths, reroutes,
                "No corridor assignment found within reroute bound ${policy.maxReroutes}")
            paths[repaired.first.id] = repaired.second
            return null
        }

        private fun tryRepair(request: RouteRequest): Pair<RouteRequest, IntArray>? {
            for (prior in paths.keys.toList().asReversed().take((policy.maxReroutes - reroutes).coerceAtLeast(0))) {
                val oldPath = paths.remove(prior) ?: continue
                val repaired = attemptReplacement(request, prior)
                if (repaired != null) {
                    reroutes++
                    return repaired
                }
                paths[prior] = oldPath
                reroutes++
                if (reroutes >= policy.maxReroutes) break
            }
            return null
        }

        /**
         * Removes the prior path (already removed by the caller), routes the
         * current request against the remaining composition, then re-routes
         * the prior request against the updated composition. On failure the
         * caller restores the prior path; on success the current request's
         * path stays selected and the replacement pair is returned.
         */
        private fun attemptReplacement(request: RouteRequest, prior: String): Pair<RouteRequest, IntArray>? {
            val base = composed()
            val current = if (base == null) null else findPath(request.start, request.end, gridFor(request), constraintsFor(base)).path
            if (current != null) {
                paths[request.id] = current
                val priorRequest = ordered.first { it.id == prior }
                val followupFixed = composed()
                val replacement = if (followupFixed == null) null else findPath(priorRequest.start, priorRequest.end,
                    gridFor(priorRequest), constraintsFor(followupFixed)).path
                if (replacement != null) return priorRequest to replacement
                paths.remove(request.id)
            }
            return null
        }

        private fun gridFor(request: RouteRequest): PathSearchGrid =
            PathSearchGrid(surface.width, surface.height, request.allowed, surface.elevationM)

        private fun constraintsFor(fixed: Map<Int, Int>): PathSearchConstraints =
            PathSearchConstraints(existingDownstream = fixed, conditioningReferenceM = policy.conditioningReferenceM)

        private fun composed(): Map<Int, Int>? {
            val result = policy.fixedDownstream.toMutableMap()
            paths.toSortedMap().values.forEach { path ->
                path.asList().zipWithNext().forEach { (from, to) ->
                    val old = result.putIfAbsent(from, to)
                    if (old != null && old != to) return null
                }
                val terminal = path.last()
                val oldTerminal = result.putIfAbsent(terminal, -1)
                if (oldTerminal != null && oldTerminal != -1) return null
            }
            return result
        }
    }
}
