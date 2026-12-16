package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*

/** Priority-Flood flat ranking over the exact physical DEM, decomposed from the original inline implementation. */
internal object TerrainFlowResearchFlatRank {
    private class FlatRankWorkspace(val size: Int, val height: FloatArray, val land: BooleanArray) {
        val rank = IntArray(height.size) { -1 }
        val seen = BooleanArray(height.size)
        val dxs = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
        val dys = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        val queue = IntArray(height.size)
        var head = 0; var tail = 0
    }

    fun rankFromPhysicalSurface(height: FloatArray, land: BooleanArray): IntArray {
        // Multi-source BFS ranks only exact physical-height flats toward lower terrain, coast, or map boundary.
        val size = kotlin.math.sqrt(height.size.toDouble()).toInt()
        val workspace = FlatRankWorkspace(size, height, land)
        for (start in height.indices) {
            processComponent(workspace, start)
        }
        return workspace.rank
    }

    private fun processComponent(workspace: FlatRankWorkspace, start: Int) {
        if (!workspace.land[start] || workspace.seen[start]) return
        val componentSeeds = collectOutlets(workspace, start)
        if (componentSeeds.isEmpty()) return
        assignRanks(workspace, componentSeeds)
    }

    private fun collectOutlets(workspace: FlatRankWorkspace, start: Int): ArrayList<Int> {
        val componentSeeds = ArrayList<Int>()
        workspace.head = 0; workspace.tail = 0
        workspace.queue[workspace.tail++] = start; workspace.seen[start] = true
        while (workspace.head < workspace.tail) {
            val i = workspace.queue[workspace.head++]
            val x = i % workspace.size; val y = i / workspace.size
            var isOutlet = isBorderCell(x, y, workspace.size)
            for (d in workspace.dxs.indices) {
                val nx = x + workspace.dxs[d]; val ny = y + workspace.dys[d]
                if (nx !in 0 until workspace.size || ny !in 0 until workspace.size) continue
                val j = ny * workspace.size + nx
                if (visitOutletNeighbor(workspace, i, j, start)) isOutlet = true
            }
            if (isOutlet) componentSeeds += i
        }
        return componentSeeds
    }

    private fun visitOutletNeighbor(workspace: FlatRankWorkspace, i: Int, j: Int, start: Int): Boolean {
        var isOutlet = false
        if (!workspace.land[j] || workspace.height[j] < workspace.height[i]) isOutlet = true
        if (workspace.land[j] && !workspace.seen[j] && workspace.height[j] == workspace.height[start]) {
            workspace.seen[j] = true; workspace.queue[workspace.tail++] = j
        }
        return isOutlet
    }

    private fun assignRanks(workspace: FlatRankWorkspace, componentSeeds: ArrayList<Int>) {
        workspace.head = 0; workspace.tail = 0
        componentSeeds.forEach { workspace.rank[it] = 0; workspace.queue[workspace.tail++] = it }
        while (workspace.head < workspace.tail) {
            val i = workspace.queue[workspace.head++]; val x = i % workspace.size; val y = i / workspace.size
            for (d in workspace.dxs.indices) {
                val nx = x + workspace.dxs[d]; val ny = y + workspace.dys[d]
                if (nx !in 0 until workspace.size || ny !in 0 until workspace.size) continue
                val j = ny * workspace.size + nx
                visitRankNeighbor(workspace, i, j)
            }
        }
    }

    private fun visitRankNeighbor(workspace: FlatRankWorkspace, i: Int, j: Int) {
        if (workspace.land[j] && workspace.height[j] == workspace.height[i] && workspace.rank[j] < 0) {
            workspace.rank[j] = workspace.rank[i] + 1; workspace.queue[workspace.tail++] = j
        }
    }

    private fun isBorderCell(x: Int, y: Int, size: Int): Boolean {
        return x == 0 || y == 0 || x == size - 1 || y == size - 1
    }
}
