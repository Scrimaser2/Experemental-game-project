package com.dungeonMaster.generation

/** Annual physical terms for one terrain cell. Fractional inundation is linear across its band. */
internal data class LakeCellTerms(
    val cellId: Int,
    val bottomElevationM: Double,
    val bandHeightM: Double,
    val dryRunoffM3PerYear: Double,
    val precipitationM3PerYear: Double,
    val evaporationM3PerYear: Double,
    val infiltrationM3PerYear: Double,
    val cellAreaM2: Double = 1.0
)

internal data class ConservativeLakeInput(
    val cells: List<LakeCellTerms>,
    val spillwayElevationM: Double,
    val externalInflowM3PerYear: Double,
    val localDryCatchmentInflowM3PerYear: Double = 0.0,
    val minimumLakeAreaCells: Int = 1,
    val toleranceM3PerYear: Double = 1.0
)

internal data class ConservativeLakeSolution(
    val surfaceElevationM: Double,
    val floodedFractions: Map<Int, Double>,
    val physicalAreaCells: Double,
    val volumeM3: Double,
    val dryCatchmentInflowM3PerYear: Double,
    val externalInflowM3PerYear: Double,
    val precipitationM3PerYear: Double,
    val evaporationM3PerYear: Double,
    val infiltrationM3PerYear: Double,
    val overflowM3PerYear: Double,
    val spills: Boolean,
    val balanceResidualM3PerYear: Double
)

internal open class LakeEquilibriumFailure(message: String) : IllegalStateException(message)
internal class LakeNotFormed(message: String) : LakeEquilibriumFailure(message)

/** Solves the piecewise-linear physical balance; every cell contributes dry or lake terms by ownership fraction. */
internal object ConservativeLakeSolver {
    private data class SweepEvent(val elevation: Double, val balanceSlopeChange: Double, val areaSlopeChange: Double)
    private data class RootCandidate(val elevation: Double, val area: Double)

    internal fun cellVolumeM3(cell: LakeCellTerms, waterLevelM: Double): Double {
        val depth = (waterLevelM - cell.bottomElevationM).coerceAtLeast(0.0)
        val perArea = if (depth <= cell.bandHeightM) depth * depth / (2.0 * cell.bandHeightM)
        else depth - cell.bandHeightM * 0.5
        return cell.cellAreaM2 * perArea
    }

    fun solve(input: ConservativeLakeInput): ConservativeLakeSolution {
        validate(input)
        val events = ArrayList<SweepEvent>(input.cells.size * 2)
        var balance = input.externalInflowM3PerYear + input.localDryCatchmentInflowM3PerYear
        input.cells.forEach { cell ->
            balance += cell.dryRunoffM3PerYear
            val top = (cell.bottomElevationM + cell.bandHeightM).coerceAtMost(input.spillwayElevationM)
            val balanceSlope = (cell.precipitationM3PerYear - cell.evaporationM3PerYear - cell.infiltrationM3PerYear - cell.dryRunoffM3PerYear) / cell.bandHeightM
            val areaSlope = 1.0 / cell.bandHeightM
            events += SweepEvent(cell.bottomElevationM, balanceSlope, areaSlope)
            events += SweepEvent(top, -balanceSlope, -areaSlope)
        }
        events += SweepEvent(input.spillwayElevationM, 0.0, 0.0)
        events.sortBy { it.elevation }
        val levels = events.map { it.elevation }.distinct()
        val balances = DoubleArray(levels.size)
        val areas = DoubleArray(levels.size)
        val roots = mutableListOf<RootCandidate>()
        var balanceSlope = 0.0
        var areaSlope = 0.0
        var eventIndex = 0
        var previousLevel = levels.firstOrNull() ?: throw LakeEquilibriumFailure("No terrain below spillway")
        var maximumBalance = Double.NEGATIVE_INFINITY
        for (index in levels.indices) {
            val level = levels[index]
            if (index > 0) {
                val delta = level - previousLevel
                val previousBalance = balance
                val previousArea = areas[index - 1]
                val nextBalance = balance + balanceSlope * delta
                val nextArea = previousArea + areaSlope * delta
                if (previousBalance > input.toleranceM3PerYear && nextBalance < -input.toleranceM3PerYear) {
                    val root = previousLevel + delta * (-previousBalance / (nextBalance - previousBalance))
                    val rootArea = previousArea + areaSlope * (root - previousLevel)
                    roots += RootCandidate(root, rootArea)
                }
                balance = nextBalance
                areas[index] = nextArea
            }
            balances[index] = balance
            maximumBalance = maxOf(maximumBalance, balance)
            while (eventIndex < events.size && events[eventIndex].elevation == level) {
                balanceSlope += events[eventIndex].balanceSlopeChange
                areaSlope += events[eventIndex].areaSlopeChange
                eventIndex++
            }
            previousLevel = level
        }
        for (index in 1 until levels.lastIndex) {
            if (kotlin.math.abs(balances[index]) <= input.toleranceM3PerYear &&
                balances[index - 1] > input.toleranceM3PerYear && balances[index + 1] < -input.toleranceM3PerYear) {
                roots += RootCandidate(levels[index], areas[index])
            }
        }
        val spillBalance = balances.last()
        if (kotlin.math.abs(spillBalance) <= input.toleranceM3PerYear) roots += RootCandidate(input.spillwayElevationM, areas.last())
        val selectedRoot = roots.sortedBy { it.elevation }.firstOrNull { it.area >= input.minimumLakeAreaCells }
        if (selectedRoot != null) return solution(input, selectedRoot.elevation, false, 0.0)

        if (spillBalance >= -input.toleranceM3PerYear && areas.last() >= input.minimumLakeAreaCells) {
            return solution(input, input.spillwayElevationM, true, spillBalance.coerceAtLeast(0.0))
        }
        if (maximumBalance <= input.toleranceM3PerYear || areas.last() < input.minimumLakeAreaCells ||
            roots.any { it.area < input.minimumLakeAreaCells }) {
            throw LakeNotFormed("Depression does not sustain the configured minimum lake: maxBalance=$maximumBalance, spillBalance=$spillBalance")
        }
        throw LakeEquilibriumFailure("No valid steady-state equilibrium or nonnegative spill at spillway; balance=$spillBalance")
    }

    private fun validate(input: ConservativeLakeInput) {
        require(input.cells.isNotEmpty() && input.spillwayElevationM.isFinite())
        require(input.externalInflowM3PerYear.isFinite() && input.externalInflowM3PerYear >= 0.0)
        require(input.localDryCatchmentInflowM3PerYear.isFinite() && input.localDryCatchmentInflowM3PerYear >= 0.0)
        require(input.toleranceM3PerYear.isFinite() && input.toleranceM3PerYear >= 0.0)
        require(input.minimumLakeAreaCells > 0)
        require(input.cells.all { it.cellId >= 0 }) { "Lake cell IDs must be nonnegative raster indices" }
        require(input.cells.map { it.cellId }.toSet().size == input.cells.size) { "Overlapping lake ownership: duplicate cell id" }
        input.cells.forEach {
            require(it.bottomElevationM.isFinite() && it.bandHeightM.isFinite() && it.bandHeightM > 0.0)
            require(it.bottomElevationM < input.spillwayElevationM)
            require(listOf(it.dryRunoffM3PerYear, it.precipitationM3PerYear, it.evaporationM3PerYear, it.infiltrationM3PerYear, it.cellAreaM2).all { v -> v.isFinite() && v >= 0.0 })
            require(it.cellAreaM2 > 0.0)
        }
    }

    private fun fraction(cell: LakeCellTerms, h: Double) = ((h - cell.bottomElevationM) / cell.bandHeightM).coerceIn(0.0, 1.0)
    private fun solution(input: ConservativeLakeInput, h: Double, spills: Boolean, overflow: Double): ConservativeLakeSolution {
        val fractions = input.cells.associate { it.cellId to fraction(it, h) }
        val area = fractions.values.sum()
        val dry = input.localDryCatchmentInflowM3PerYear + input.cells.sumOf { it.dryRunoffM3PerYear * (1.0 - fractions.getValue(it.cellId)) }
        val rain = input.cells.sumOf { it.precipitationM3PerYear * fractions.getValue(it.cellId) }
        val evaporation = input.cells.sumOf { it.evaporationM3PerYear * fractions.getValue(it.cellId) }
        val infiltration = input.cells.sumOf { it.infiltrationM3PerYear * fractions.getValue(it.cellId) }
        val residual = input.externalInflowM3PerYear + dry + rain - evaporation - infiltration - overflow
        val volume = input.cells.sumOf { cell -> cellVolumeM3(cell, h) }
        return ConservativeLakeSolution(h, fractions, area, volume, dry, input.externalInflowM3PerYear, rain,
            evaporation, infiltration, overflow, spills, residual)
    }
}
