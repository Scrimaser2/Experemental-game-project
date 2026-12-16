package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

/** Flat-rank stage for the performance benchmark, decomposed from the original inline implementation. */
internal object TerrainFlowPerformanceFlatRank {
    private const val N = 175

    private class FlatRankWorkspace(val height: FloatArray, val land: BooleanArray) {
        val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size)
        val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        val queue = IntArray(height.size)
        var head = 0; var tail = 0
    }

    fun flatRank(height: FloatArray, land: BooleanArray): IntArray {
        val workspace = FlatRankWorkspace(height, land)
        for (start in height.indices) {
            processComponent(workspace, start)
        }
        return workspace.rank
    }

    private fun processComponent(workspace: FlatRankWorkspace, start: Int) {
        if (!workspace.land[start] || workspace.seen[start]) return
        val outlets = collectOutlets(workspace, start)
        if (outlets.isEmpty()) return
        assignRanks(workspace, outlets)
    }

    private fun collectOutlets(workspace: FlatRankWorkspace, start: Int): ArrayList<Int> {
        val outlets = ArrayList<Int>()
        workspace.head = 0; workspace.tail = 0
        workspace.queue[workspace.tail++] = start; workspace.seen[start] = true
        while (workspace.head < workspace.tail) {
            val i = workspace.queue[workspace.head++]; val x = i % N; val y = i / N
            var outlet = isBorderCell(x, y)
            for (d in workspace.dx.indices) {
                val nx = x + workspace.dx[d]; val ny = y + workspace.dy[d]
                if (nx !in 0 until N || ny !in 0 until N) continue
                val j = ny * N + nx
                if (visitOutletNeighbor(workspace, i, j, start)) outlet = true
            }
            if (outlet) outlets += i
        }
        return outlets
    }

    private fun visitOutletNeighbor(workspace: FlatRankWorkspace, i: Int, j: Int, start: Int): Boolean {
        var outlet = false
        if (!workspace.land[j] || workspace.height[j] < workspace.height[i]) outlet = true
        if (workspace.land[j] && !workspace.seen[j] && workspace.height[j] == workspace.height[start]) {
            workspace.seen[j] = true; workspace.queue[workspace.tail++] = j
        }
        return outlet
    }

    private fun assignRanks(workspace: FlatRankWorkspace, outlets: ArrayList<Int>) {
        workspace.head = 0; workspace.tail = 0
        outlets.forEach { workspace.rank[it] = 0; workspace.queue[workspace.tail++] = it }
        while (workspace.head < workspace.tail) {
            val i = workspace.queue[workspace.head++]; val x = i % N; val y = i / N
            for (d in workspace.dx.indices) {
                val nx = x + workspace.dx[d]; val ny = y + workspace.dy[d]
                if (nx !in 0 until N || ny !in 0 until N) continue
                val j = ny * N + nx
                visitRankNeighbor(workspace, i, j)
            }
        }
    }

    private fun visitRankNeighbor(workspace: FlatRankWorkspace, i: Int, j: Int) {
        if (workspace.land[j] && workspace.height[j] == workspace.height[i] && workspace.rank[j] < 0) {
            workspace.rank[j] = workspace.rank[i] + 1; workspace.queue[workspace.tail++] = j
        }
    }

    private fun isBorderCell(x: Int, y: Int): Boolean {
        return x == 0 || y == 0 || x == N - 1 || y == N - 1
    }
}
