package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** Bounded deterministic D8 search for one physical corridor. */
internal object ConflictAwareRegionalRouter {
    data class RouteRequest(val id: String, val start: Int, val end: Int, val allowed: BooleanArray)
    data class RouteSet(val status: String, val paths: Map<String, IntArray>, val reroutes: Int, val message: String? = null)
    data class Result(val status: String, val path: IntArray?, val expandedNodes: Int, val message: String? = null)
    private data class Candidate(val cell: Int, val cost: Double, val estimate: Double) : Comparable<Candidate> {
        override fun compareTo(other: Candidate): Int = compareValuesBy(this, other, Candidate::estimate, Candidate::cell)
    }

    fun findPath(
        start: Int, end: Int, width: Int, height: Int,
        allowed: BooleanArray, elevationM: DoubleArray,
        existingDownstream: Map<Int, Int> = emptyMap(),
        conditioningReferenceM: DoubleArray? = null,
        maxExpandedNodes: Int = width * height * 4,
        incompatibleTransitions: Set<Pair<Int, Int>> = emptySet()
    ): Result {
        val count = width * height
        require(width > 0 && height > 0 && allowed.size == count && elevationM.size == count)
        require(conditioningReferenceM == null || (conditioningReferenceM.size == count && conditioningReferenceM.all { it.isFinite() }))
        require(maxExpandedNodes > 0)
        if (start !in 0 until count || end !in 0 until count || !allowed[start] || !allowed[end])
            return Result("NO_VALID_PATH", null, 0, "A corridor endpoint is not eligible")
        val cost = DoubleArray(count) { Double.POSITIVE_INFINITY }
        val previous = IntArray(count) { -1 }
        val queue = PriorityQueue<Candidate>()
        fun heuristic(cell: Int) = max(abs(cell % width - end % width), abs(cell / width - end / width)).toDouble()
        cost[start] = 0.0
        queue += Candidate(start, 0.0, heuristic(start))
        var expanded = 0
        while (queue.isNotEmpty()) {
            val current = queue.remove()
            if (current.cost != cost[current.cell]) continue
            if (current.cell == end) break
            if (expanded >= maxExpandedNodes) return Result("SEARCH_BUDGET_EXHAUSTED", null, expanded,
                "Path search exceeded $maxExpandedNodes expanded nodes")
            expanded++
            val x = current.cell % width; val y = current.cell / width
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx; val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                val next = ny * width + nx
                if ((current.cell to next) in incompatibleTransitions) continue
                if (current.cell in existingDownstream && existingDownstream[current.cell] != next) continue
                if (!allowed[next]) continue
                val rise = max(0.0, elevationM[next] - elevationM[current.cell])
                val relief = abs(elevationM[next] - elevationM[current.cell])
                val conditionedRise = conditioningReferenceM?.let { max(0.0, it[next] - it[current.cell]) } ?: 0.0
                val conditionedRelief = conditioningReferenceM?.let { abs(it[next] - it[current.cell]) } ?: 0.0
                val edge = (if (dx != 0 && dy != 0) sqrt(2.0) else 1.0) + rise * 0.05 + relief * 0.001 +
                    conditionedRise * 0.025 + conditionedRelief * 0.001
                val candidate = current.cost + edge
                if (candidate + 1e-12 < cost[next]) {
                    cost[next] = candidate
                    previous[next] = current.cell
                    queue += Candidate(next, candidate, candidate + heuristic(next))
                }
            }
        }
        if (!cost[end].isFinite()) return Result("NO_VALID_PATH", null, expanded, "No eligible D8 corridor connects $start to $end")
        val reversed = mutableListOf<Int>()
        var at = end
        while (at >= 0) { reversed += at; if (at == start) break; at = previous[at] }
        if (reversed.last() != start) return Result("NO_VALID_PATH", null, expanded, "Path reconstruction failed")
        return Result("PASS", reversed.asReversed().toIntArray(), expanded)
    }

    /** Routes a deterministic set of corridors and retries once per blocked predecessor, within a strict bound. */
    fun findRoutes(requests: List<RouteRequest>, width: Int, height: Int, elevationM: DoubleArray,
                   fixedDownstream: Map<Int, Int> = emptyMap(), maxReroutes: Int = 4,
                   conditioningReferenceM: DoubleArray? = null): RouteSet {
        require(requests.map { it.id }.distinct().size == requests.size)
        require(maxReroutes >= 0)
        val ordered = requests.sortedBy { it.id }
        val paths = linkedMapOf<String, IntArray>()
        fun composed(except: String? = null): Map<Int, Int>? {
            val result = fixedDownstream.toMutableMap()
            paths.filterKeys { it != except }.toSortedMap().values.forEach { path ->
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
        var reroutes = 0
        for (request in ordered) {
            val fixed = composed() ?: return RouteSet("INCOMPATIBLE_EMBEDDED_ROUTES", paths, reroutes,
                "Previously selected paths have conflicting receivers")
            val attempt = findPath(request.start, request.end, width, height, request.allowed, elevationM, fixed,
                conditioningReferenceM)
            if (attempt.path != null) { paths[request.id] = attempt.path; continue }
            if (attempt.status == "SEARCH_BUDGET_EXHAUSTED") return RouteSet(attempt.status, paths, reroutes, attempt.message)
            var repaired: Pair<RouteRequest, IntArray>? = null
            for (prior in paths.keys.toList().asReversed().take((maxReroutes - reroutes).coerceAtLeast(0))) {
                val oldPath = paths.remove(prior) ?: continue
                val base = composed()
                val current = if (base == null) null else findPath(request.start, request.end, width, height,
                    request.allowed, elevationM, base, conditioningReferenceM).path
                if (current != null) {
                    paths[request.id] = current
                    val priorRequest = ordered.first { it.id == prior }
                    val followupFixed = composed()
                    val replacement = if (followupFixed == null) null else findPath(priorRequest.start, priorRequest.end,
                        width, height, priorRequest.allowed, elevationM, followupFixed, conditioningReferenceM).path
                    if (replacement != null) {
                        repaired = priorRequest to replacement
                        reroutes++
                        break
                    }
                    paths.remove(request.id)
                }
                paths[prior] = oldPath
                reroutes++
                if (reroutes >= maxReroutes) break
            }
            if (repaired != null) {
                paths[repaired.first.id] = repaired.second
            } else return RouteSet("NO_VALID_PATH", paths, reroutes,
                "No corridor assignment found within reroute bound $maxReroutes")
        }
        return RouteSet("PASS", paths.toSortedMap(), reroutes)
    }
}
