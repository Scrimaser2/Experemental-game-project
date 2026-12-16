package com.dungeonMaster.terrainresearch.flow

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max

/** One cell's conservative D-infinity routing in metric coordinates. Angles are CCW from east. */
data class FractionalFlow(
    val fromCell: Int,
    val receiverA: Int?,
    val receiverB: Int?,
    val weightA: Double,
    val weightB: Double,
    val directionRadians: Double?,
    val slope: Double,
    val terminal: Terminal? = null
) {
    init {
        require(fromCell >= 0 && weightA.isFinite() && weightB.isFinite() && slope.isFinite())
        require(weightA >= 0.0 && weightB >= 0.0 && slope >= 0.0)
        require(directionRadians == null || directionRadians.isFinite())
        if (terminal != null) require(receiverA == null && receiverB == null && weightA == 0.0 && weightB == 0.0)
        else {
            require(receiverA != null && kotlin.math.abs(weightA + weightB - 1.0) <= 1e-10)
            require((receiverA == null) == (weightA == 0.0))
            require((receiverB == null) == (weightB == 0.0))
            require(receiverA == null || receiverB == null || receiverA != receiverB)
        }
    }
    enum class Terminal { CLOSED_SINK, MAP_EXIT }
}

data class FractionalFlowGraph(val size: Int, val flows: List<FractionalFlow>) {
    init {
        require(size >= 1)
        val n = size * size
        val sourceCells = BooleanArray(n)
        for (f in flows) {
            require(f.fromCell in 0 until n && (f.receiverA == null || f.receiverA in 0 until n) && (f.receiverB == null || f.receiverB in 0 until n))
            require(!sourceCells[f.fromCell]) { "A cell may have only one flow record" }
            sourceCells[f.fromCell] = true
        }
        for (f in flows) {
            require((f.receiverA == null || sourceCells[f.receiverA]) && (f.receiverB == null || sourceCells[f.receiverB])) {
                "Every receiver must have an explicit flow or terminal state"
            }
        }
    }
    val byCell: Array<FractionalFlow?> = arrayOfNulls<FractionalFlow>(size * size).also { a -> flows.forEach { a[it.fromCell] = it } }
}

data class FlowBalance(
    val totalLocalRunoffM3PerYear: Double,
    val mapExitM3PerYear: Double,
    val closedSinkM3PerYear: Double,
    val conservationResidualM3PerYear: Double
)

data class FractionalAccumulation(
    val accumulation: DoubleArray,
    val topologicalOrder: IntArray,
    val outletVolume: Double,
    val flowBalance: FlowBalance
)

/**
 * Research-only implementation of Tarboton's triangular-facet D-infinity direction.
 * Input heights are the normalized physical DEM; slopes use elevationRangeMeters / cellSizeMeters.
 * Exact equal-height flats use an explicit strictly decreasing flatRank; no height is modified.
 */
object DInfinityFlowRouter {
    private data class Dir(val dx: Int, val dy: Int, val angle: Double, val cos: Double, val sin: Double)
    // CCW from east in world coordinates (positive y is north); grid rows increase southward.
    private val dirs = listOf(
        Dir(1, 0, 0.0, kotlin.math.cos(0.0), kotlin.math.sin(0.0)),
        Dir(1, -1, PI / 4, kotlin.math.cos(PI / 4), kotlin.math.sin(PI / 4)),
        Dir(0, -1, PI / 2, kotlin.math.cos(PI / 2), kotlin.math.sin(PI / 2)),
        Dir(-1, -1, 3 * PI / 4, kotlin.math.cos(3 * PI / 4), kotlin.math.sin(3 * PI / 4)),
        Dir(-1, 0, PI, kotlin.math.cos(PI), kotlin.math.sin(PI)),
        Dir(-1, 1, 5 * PI / 4, kotlin.math.cos(5 * PI / 4), kotlin.math.sin(5 * PI / 4)),
        Dir(0, 1, 3 * PI / 2, kotlin.math.cos(3 * PI / 2), kotlin.math.sin(3 * PI / 2)),
        Dir(1, 1, 7 * PI / 4, kotlin.math.cos(7 * PI / 4), kotlin.math.sin(7 * PI / 4))
    )

    private class RouteWorkspace(
        val size: Int,
        val normalizedHeight: FloatArray,
        val land: BooleanArray,
        val flatRank: IntArray,
        val cellSizeMeters: Double,
        val elevationRangeMeters: Double
    ) {
        var bestSlope = 0.0
        var bestA = -1
        var bestB = -1
        var bestWa = 0.0
        var bestWb = 0.0
        var bestAngle = 0.0
    }

    /** Builds at most two receiver edges per cell; sea cells are excluded as sources. */
    fun route(
        size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
        cellSizeMeters: Double, elevationRangeMeters: Double
    ): FractionalFlowGraph {
        require(size >= 3 && normalizedHeight.size == size * size && land.size == size * size && flatRank.size == size * size)
        require(cellSizeMeters > 0 && elevationRangeMeters > 0)
        val out = ArrayList<FractionalFlow>(size * size)
        val workspace = RouteWorkspace(size, normalizedHeight, land, flatRank, cellSizeMeters, elevationRangeMeters)
        for (i in 0 until size * size) {
            out += routeCell(workspace, i)
        }
        return FractionalFlowGraph(size, out)
    }

    private fun routeCell(workspace: RouteWorkspace, i: Int): FractionalFlow {
        if (!workspace.land[i]) return terminal(i, FractionalFlow.Terminal.MAP_EXIT)
        val x = i % workspace.size; val y = i / workspace.size
        if (isBorderCell(x, y, workspace.size)) return terminal(i, FractionalFlow.Terminal.MAP_EXIT)
        val z0 = workspace.normalizedHeight[i].toDouble() * workspace.elevationRangeMeters
        evaluateFacets(workspace, i, x, y, z0)
        if (workspace.bestA >= 0 && workspace.bestSlope > 1e-12) {
            val receiverB = if (workspace.bestB >= 0) workspace.bestB else null
            return FractionalFlow(i, workspace.bestA, receiverB, workspace.bestWa, workspace.bestWb, workspace.bestAngle, workspace.bestSlope)
        }
        return flatFlow(workspace, i, x, y)
    }

    private fun evaluateFacets(workspace: RouteWorkspace, i: Int, x: Int, y: Int, z0: Double) {
        workspace.bestSlope = 0.0
        workspace.bestA = -1; workspace.bestB = -1
        workspace.bestWa = 0.0; workspace.bestWb = 0.0; workspace.bestAngle = 0.0
        // Eight triangular facets, each bounded by adjacent D8 rays.
        for (k in dirs.indices) {
            evaluateFacet(workspace, i, x, y, z0, k)
        }
    }

    private fun evaluateFacet(workspace: RouteWorkspace, i: Int, x: Int, y: Int, z0: Double, k: Int) {
        val a = dirs[k]; val b = dirs[(k + 1) % dirs.size]
        val ia = (y + a.dy) * workspace.size + x + a.dx
        val ib = (y + b.dy) * workspace.size + x + b.dx
        val ax = a.dx * workspace.cellSizeMeters; val ay = -a.dy * workspace.cellSizeMeters
        val bx = b.dx * workspace.cellSizeMeters; val by = -b.dy * workspace.cellSizeMeters
        val za = workspace.normalizedHeight[ia].toDouble() * workspace.elevationRangeMeters - z0
        val zb = workspace.normalizedHeight[ib].toDouble() * workspace.elevationRangeMeters - z0
        val det = ax * by - ay * bx
        if (kotlin.math.abs(det) < 1e-9) return
        val gx = (za * by - ay * zb) / det
        val gy = (ax * zb - za * bx) / det
        val angle = normalize(atan2(-gy, -gx))
        val sectorStart = a.angle
        val relative = normalize(angle - sectorStart)
        val facetWidth = PI / 4.0
        val facetAngle = relative.coerceIn(0.0, facetWidth)
        val vx = cos(sectorStart + facetAngle); val vy = kotlin.math.sin(sectorStart + facetAngle)
        val slope = max(0.0, -(gx * vx + gy * vy))
        val usedAngle = normalize(sectorStart + facetAngle)
        var candidateAngle = usedAngle
        var candidateSlope = slope
        // Preserve the original strict comparison/tie behavior: only consider the
        // interior direction when it can already beat the best facet. Otherwise
        // evaluate the two valid boundary rays, as the reference implementation did.
        val interiorWins = relative <= facetWidth && slope > workspace.bestSlope
        if (!interiorWins) {
            // Tarboton facet boundary candidates: steepest allowable downslope ray.
            val sa = max(0.0, -(gx * a.cos + gy * a.sin))
            val sb = max(0.0, -(gx * b.cos + gy * b.sin))
            if (sa >= sb) { candidateAngle = a.angle; candidateSlope = sa }
            else { candidateAngle = b.angle; candidateSlope = sb }
        }
        if (candidateSlope > workspace.bestSlope) {
            workspace.bestSlope = candidateSlope
            workspace.bestAngle = normalize(candidateAngle)
            if (!interiorWins) {
                applyBoundaryCandidate(workspace, x, y, a, b, candidateAngle)
            } else {
                applyInteriorCandidate(workspace, x, y, a, b, candidateAngle, sectorStart)
            }
        }
    }

    private fun applyBoundaryCandidate(workspace: RouteWorkspace, x: Int, y: Int, a: Dir, b: Dir, candidateAngle: Double) {
        val boundary = if (candidateAngle == b.angle) b else a
        workspace.bestA = (y + boundary.dy) * workspace.size + x + boundary.dx
        workspace.bestB = -1; workspace.bestWa = 1.0; workspace.bestWb = 0.0
    }

    private fun applyInteriorCandidate(
        workspace: RouteWorkspace, x: Int, y: Int, a: Dir, b: Dir, candidateAngle: Double, sectorStart: Double
    ) {
        val facetWidth = PI / 4.0
        val t = (normalize(candidateAngle - sectorStart) / facetWidth).coerceIn(0.0, 1.0)
        val wa = 1.0 - t
        if (wa <= 1e-12) {
            workspace.bestA = (y + b.dy) * workspace.size + x + b.dx; workspace.bestB = -1; workspace.bestWa = 1.0; workspace.bestWb = 0.0
        } else if (1.0 - wa <= 1e-12) {
            workspace.bestA = (y + a.dy) * workspace.size + x + a.dx; workspace.bestB = -1; workspace.bestWa = 1.0; workspace.bestWb = 0.0
        } else {
            workspace.bestA = (y + a.dy) * workspace.size + x + a.dx
            workspace.bestB = (y + b.dy) * workspace.size + x + b.dx
            workspace.bestWa = wa; workspace.bestWb = 1.0 - wa
        }
    }

    private fun flatFlow(workspace: RouteWorkspace, i: Int, x: Int, y: Int): FractionalFlow {
        // Deterministic flat routing only follows the supplied Priority-Flood rank.
        var lowerCell = -1; var lowerRank = Int.MAX_VALUE
        for (d in dirs) {
            val nx = x + d.dx; val ny = y + d.dy
            if (nx !in 0 until workspace.size || ny !in 0 until workspace.size) continue
            val j = ny * workspace.size + nx
            if (isLowerFlatNeighbor(workspace, i, j, lowerRank)) {
                lowerCell = j; lowerRank = workspace.flatRank[j]
            }
        }
        if (lowerCell >= 0) return FractionalFlow(i, lowerCell, null, 1.0, 0.0, null, 0.0)
        if (hasNonLandNeighbor(workspace, x, y)) return terminal(i, FractionalFlow.Terminal.MAP_EXIT)
        return terminal(i, FractionalFlow.Terminal.CLOSED_SINK)
    }

    private fun isLowerFlatNeighbor(workspace: RouteWorkspace, i: Int, j: Int, lowerRank: Int): Boolean {
        return workspace.land[j] && workspace.normalizedHeight[j] == workspace.normalizedHeight[i] &&
            workspace.flatRank[j] < workspace.flatRank[i] && workspace.flatRank[j] < lowerRank
    }

    private fun hasNonLandNeighbor(workspace: RouteWorkspace, x: Int, y: Int): Boolean {
        return dirs.any { d -> !workspace.land[(y + d.dy) * workspace.size + x + d.dx] }
    }

    private fun isBorderCell(x: Int, y: Int, size: Int): Boolean {
        return x == 0 || y == 0 || x == size - 1 || y == size - 1
    }

    /** Routes runoff through the graph using Kahn's algorithm and fails with cycle diagnostics. */
    fun accumulate(graph: FractionalFlowGraph, localRunoffM3PerYear: DoubleArray): FractionalAccumulation {
        val n = graph.size * graph.size
        require(localRunoffM3PerYear.size == n && localRunoffM3PerYear.all { it.isFinite() && it >= 0.0 })
        val indegree = computeIndegrees(graph, n)
        val outgoing = graph.byCell
        val q = initialQueue(graph, indegree)
        val accum = localRunoffM3PerYear.copyOf()
        val order = IntArray(graph.flows.size); var count = 0; var outlet = 0.0; var closedSink = 0.0
        while (q.isNotEmpty()) {
            val i = q.removeFirst(); order[count++] = i; val f = outgoing[i] ?: continue
            val amount = accum[i]
            if (f.terminal != null) {
                if (f.terminal == FractionalFlow.Terminal.MAP_EXIT) outlet += amount else closedSink += amount
                continue
            }
            propagateTo(f.receiverA, f.weightA, amount, accum, indegree, q)
            propagateTo(f.receiverB, f.weightB, amount, accum, indegree, q)
        }
        failOnCycle(graph, indegree, count)
        val input = localRunoffM3PerYear.sum()
        return FractionalAccumulation(accum, order, outlet,
            FlowBalance(input, outlet, closedSink, input - outlet - closedSink))
    }

    private fun computeIndegrees(graph: FractionalFlowGraph, n: Int): IntArray {
        val indegree = IntArray(n)
        for (f in graph.flows) {
            val a = f.receiverA; if (a != null) indegree[a]++
            val b = f.receiverB; if (b != null) indegree[b]++
        }
        return indegree
    }

    private fun initialQueue(graph: FractionalFlowGraph, indegree: IntArray): java.util.ArrayDeque<Int> {
        val q = java.util.ArrayDeque<Int>()
        val outgoing = graph.byCell
        for (i in 0 until graph.size * graph.size) if (outgoing[i] != null && indegree[i] == 0) q.add(i)
        return q
    }

    private fun propagateTo(
        receiver: Int?, weight: Double, amount: Double, accum: DoubleArray, indegree: IntArray, q: java.util.ArrayDeque<Int>
    ) {
        if (receiver != null && weight > 0.0) {
            accum[receiver] += amount * weight
            if (--indegree[receiver] == 0) q.add(receiver)
        }
    }

    private fun failOnCycle(graph: FractionalFlowGraph, indegree: IntArray, count: Int) {
        if (count != graph.flows.size) {
            val cycleCells = graph.flows.map { it.fromCell }.filter { indegree[it] > 0 }.take(32)
            error("D-infinity flow graph contains a cycle; cells=$cycleCells")
        }
    }

    private fun split(i: Int, size: Int, x: Int, y: Int, a: Dir, b: Dir, angle: Double, slope: Double): FractionalFlow? {
        val ia = (y + a.dy) * size + x + a.dx; val ib = (y + b.dy) * size + x + b.dx
        val width = normalize(b.angle - a.angle)
        val t = if (a == b) 0.0 else (normalize(angle - a.angle) / width).coerceIn(0.0, 1.0)
        val wa = if (a == b) 1.0 else 1.0 - t
        if (wa <= 1e-12) return FractionalFlow(i, ib, null, 1.0, 0.0, angle, slope)
        if (1.0 - wa <= 1e-12) return FractionalFlow(i, ia, null, 1.0, 0.0, angle, slope)
        return FractionalFlow(i, ia, if (a == b) null else ib, wa, 1.0 - wa, angle, slope)
    }
    private fun terminal(i: Int, t: FractionalFlow.Terminal) = FractionalFlow(i, null, null, 0.0, 0.0, null, 0.0, t)
    private fun normalize(a: Double): Double { val v = a % (2 * PI); return if (v < 0) v + 2 * PI else v }
    private fun cos(a: Double) = kotlin.math.cos(a)
}
