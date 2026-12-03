package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import kotlin.math.hypot
import kotlin.math.ceil

/** Pure physical-scale helpers shared by the resolution benchmark and its tests. */
internal object ResolutionResearchMath {
    fun cellSizeMeters(worldExtentMeters: Double, gridSize: Int): Double {
        require(worldExtentMeters > 0.0 && gridSize > 0)
        return worldExtentMeters / gridSize
    }

    /** Keeps the legacy R1 endpoint sampling convention so its terrain remains bit-compatible. */
    fun sampleCoordinateMeters(index: Int, gridSize: Int, worldExtentMeters: Double): Double {
        require(gridSize >= 2 && index in 0 until gridSize && worldExtentMeters > 0.0)
        return index.toDouble() / (gridSize - 1) * worldExtentMeters
    }

    fun cellCenterMeters(index: Int, gridSize: Int, worldExtentMeters: Double): Double {
        require(gridSize > 0 && index in 0 until gridSize && worldExtentMeters > 0.0)
        return (index + 0.5) * worldExtentMeters / gridSize
    }

    fun annualRunoffM3(runoffMmPerYear: Double, cellAreaM2: Double): Double {
        require(runoffMmPerYear >= 0.0 && cellAreaM2 > 0.0)
        return runoffMmPerYear * cellAreaM2 / 1000.0
    }

    fun d8EdgeLengthMeters(dxCells: Int, dyCells: Int, cellSizeMeters: Double): Double {
        require(cellSizeMeters > 0.0 && (dxCells != 0 || dyCells != 0))
        return hypot(dxCells * cellSizeMeters, dyCells * cellSizeMeters)
    }

    fun minimumLakeAreaCells(r1MinimumCells: Int, r1CellSizeMeters: Double, targetCellSizeMeters: Double): Int {
        require(r1MinimumCells > 0 && r1CellSizeMeters > 0 && targetCellSizeMeters > 0)
        val physicalArea = r1MinimumCells * r1CellSizeMeters * r1CellSizeMeters
        return ceil(physicalArea / (targetCellSizeMeters * targetCellSizeMeters)).toInt().coerceAtLeast(1)
    }
}
