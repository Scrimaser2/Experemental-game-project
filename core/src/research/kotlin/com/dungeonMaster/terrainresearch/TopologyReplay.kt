package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.abs

internal data class TopologyReplayContext(
    val seed: Long,
    val n: Int,
    val detail: TerrainDetailMode,
    val fields: NoiseFields,
    val h: Hydrology
)

internal data class TopologyDiagnostic(
    val riverPath: IntArray,
    val endpoint: Int,
    val downstreamTrace: IntArray,
    val endpointClass: String
)

internal data class TopologyReplayResult(
    val traces: List<String>,
    val inventory: List<String>,
    val diagnostic: TopologyDiagnostic?,
    val terminalPaths: Int,
    val cycles: Int,
    val invalidReferences: Int
)

/** Per-configuration replay of unresolved D8 terminal paths and independent topology invariants. */
internal object TopologyReplay {
    fun replay(context: TopologyReplayContext): TopologyReplayResult {
        val h = context.h
        val fields = context.fields
        val n = context.n
        val terminalPaths = h.riverPaths.mapIndexedNotNull { id, path ->
            if (path.isEmpty()) return@mapIndexedNotNull null
            val last = path.last()
            val next = h.downstream[last]
            val border = last % n == 0 || last % n == n - 1 || last / n == 0 || last / n == n - 1
            val confluence = next in h.riverMask.indices && h.riverMask[next]
            val downstreamWater = next in h.riverMask.indices && !fields.landMask[next / n][next % n]
            val unresolved = h.lakeIds[last] < 0 && fields.landMask[last / n][last % n] && !border && !confluence && !downstreamWater
            if (unresolved) id to path else null
        }
        val graphAudit = D8GraphAudit.inspect(h.downstream)
        val traces = mutableListOf<String>()
        val inventory = mutableListOf<String>()
        var diagnostic: TopologyDiagnostic? = null
        for ((pathId, path) in terminalPaths) {
            val walk = TopologyEndpointWalk(context, pathId, path).run()
            traces += walk.traceRows
            inventory += walk.inventoryRow
            if (diagnostic == null && walk.diagnostic != null) diagnostic = walk.diagnostic
        }
        return TopologyReplayResult(traces, inventory, diagnostic, terminalPaths.size, graphAudit.cycleCount, graphAudit.invalidReferenceCount)
    }

    fun invariants(context: TopologyReplayContext, replay: TopologyReplayResult): String {
        val h = context.h
        val fields = context.fields
        val n = context.n
        val pathAudit = riverPathAudit(context)
        val unrepresented = unrepresentedRiverAudit(context, pathAudit.representedRiverCells)
        val invalidLakeOutlets = h.lakes.count { lake ->
            !lake.endorheic && lake.overflowM3PerYear > 0.0 &&
                (lake.outletCell !in h.downstream.indices || h.lakeIds[lake.outletCell] == lake.id)
        }
        val nonfiniteLakeBalances = h.lakes.count { !it.conservationErrorM3PerYear.isFinite() || !it.equilibriumResidualM3PerYear.isFinite() }
        val nonfiniteCascadeErrors = h.cascadeTransfers.count { !it.conservationErrorM3PerYear.isFinite() } +
            h.cascadeAdjustments.count { !it.conservationErrorM3PerYear.isFinite() }
        return listOf(
            context.seed, n, context.detail, h.downstream.size, replay.invalidReferences, replay.cycles,
            h.accumulation.count { !it.isFinite() }, h.accumulation.count { it < 0f }, pathAudit.pathEdgeMismatches,
            pathAudit.nonRiverNonLakePathCells, pathAudit.pathOceanOutletCells, pathAudit.pathLandUnmaskedCells,
            unrepresented.riverCells, unrepresented.joinWithin3, unrepresented.sinkWithin3, unrepresented.longFragments,
            invalidLakeOutlets, nonfiniteLakeBalances, nonfiniteCascadeErrors,
            h.riverPaths.size, replay.terminalPaths, replay.terminalPaths, h.landConservationErrorM3PerYear
        ).joinToString(",")
    }

    private fun riverPathAudit(context: TopologyReplayContext): RiverPathAudit {
        val h = context.h
        val representedRiverCells = BooleanArray(h.riverMask.size)
        var pathEdgeMismatches = 0
        var nonRiverNonLakePathCells = 0
        var pathOceanOutletCells = 0
        var pathLandUnmaskedCells = 0
        h.riverPaths.forEach { path ->
            val coverage = markRepresentedPathCells(context, path, representedRiverCells)
            nonRiverNonLakePathCells += coverage.nonRiverNonLakePathCells
            pathOceanOutletCells += coverage.pathOceanOutletCells
            pathLandUnmaskedCells += coverage.pathLandUnmaskedCells
            for (j in 0 until path.lastIndex) {
                val a = path[j]
                val b = path[j + 1]
                if (isPathEdgeMismatch(h, a, b)) pathEdgeMismatches++
            }
        }
        return RiverPathAudit(representedRiverCells, pathEdgeMismatches, nonRiverNonLakePathCells, pathOceanOutletCells, pathLandUnmaskedCells)
    }

    private data class PathCoverageCounts(
        val nonRiverNonLakePathCells: Int,
        val pathOceanOutletCells: Int,
        val pathLandUnmaskedCells: Int
    )

    private fun markRepresentedPathCells(
        context: TopologyReplayContext,
        path: IntArray,
        representedRiverCells: BooleanArray
    ): PathCoverageCounts {
        val h = context.h
        val fields = context.fields
        val n = context.n
        var nonRiverNonLakePathCells = 0
        var pathOceanOutletCells = 0
        var pathLandUnmaskedCells = 0
        path.forEach { cell ->
            if (cell !in representedRiverCells.indices) return@forEach
            representedRiverCells[cell] = true
            if (h.riverMask[cell] || h.lakeIds[cell] >= 0) return@forEach
            nonRiverNonLakePathCells++
            if (!fields.landMask[cell / n][cell % n]) pathOceanOutletCells++ else pathLandUnmaskedCells++
        }
        return PathCoverageCounts(nonRiverNonLakePathCells, pathOceanOutletCells, pathLandUnmaskedCells)
    }

    private fun isPathEdgeMismatch(h: Hydrology, a: Int, b: Int): Boolean =
        a !in h.downstream.indices || b !in h.downstream.indices ||
            (h.lakeIds[a] < 0 && h.lakeIds[b] < 0 && h.downstream[a] != b)

    private data class RiverPathAudit(
        val representedRiverCells: BooleanArray,
        val pathEdgeMismatches: Int,
        val nonRiverNonLakePathCells: Int,
        val pathOceanOutletCells: Int,
        val pathLandUnmaskedCells: Int
    )

    private data class UnrepresentedAudit(
        val riverCells: Int,
        val joinWithin3: Int,
        val sinkWithin3: Int,
        val longFragments: Int
    )

    private fun unrepresentedRiverAudit(context: TopologyReplayContext, representedRiverCells: BooleanArray): UnrepresentedAudit {
        val h = context.h
        val fields = context.fields
        val n = context.n
        val unrepresentedRiverCells = h.riverMask.indices.count { h.riverMask[it] && !representedRiverCells[it] }
        var unrepresentedJoinWithin3 = 0
        var unrepresentedSinkWithin3 = 0
        var unrepresentedLongFragments = 0
        h.riverMask.indices.filter { h.riverMask[it] && !representedRiverCells[it] }.forEach { start ->
            val outcome = traceUnrepresented(start, context, representedRiverCells)
            when {
                outcome.first > 3 -> unrepresentedLongFragments++
                outcome.second == "join" -> unrepresentedJoinWithin3++
                outcome.second == "sink" -> unrepresentedSinkWithin3++
                else -> unrepresentedLongFragments++
            }
        }
        return UnrepresentedAudit(unrepresentedRiverCells, unrepresentedJoinWithin3, unrepresentedSinkWithin3, unrepresentedLongFragments)
    }

    private fun traceUnrepresented(start: Int, context: TopologyReplayContext, representedRiverCells: BooleanArray): Pair<Int, String?> {
        val h = context.h
        var at = start
        var hops = 0
        var outcome: String? = null
        val seen = HashSet<Int>()
        while (hops < 4 && at in h.downstream.indices && seen.add(at)) {
            val next = h.downstream[at]
            if (next == -1) { outcome = "sink"; break }
            if (next !in h.downstream.indices) break
            hops++
            val stepOutcome = unrepresentedStepOutcome(next, context, representedRiverCells)
            if (stepOutcome != null) { outcome = stepOutcome; break }
            at = next
        }
        return hops to outcome
    }

    private fun unrepresentedStepOutcome(next: Int, context: TopologyReplayContext, representedRiverCells: BooleanArray): String? {
        val h = context.h
        if (representedRiverCells[next]) return "join"
        val x = next % context.n
        val y = next / context.n
        if (h.lakeIds[next] >= 0 || !context.fields.landMask[y][x] || isWorldEdgeCell(x, y, context.n)) return "sink"
        return null
    }

    private fun isWorldEdgeCell(x: Int, y: Int, n: Int): Boolean =
        x == 0 || y == 0 || x == n - 1 || y == n - 1
}
