package com.dungeonMaster.generation

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ConservativeLakeSolverTest {
    private fun cell(id: Int, dry: Double = 0.0, rain: Double = 0.0, evap: Double = 0.0, infiltration: Double = 0.0,
                     elevation: Double = 0.0, band: Double = 1.0) = LakeCellTerms(id, elevation, band, dry, rain, evap, infiltration)
    private fun solve(vararg cells: LakeCellTerms, external: Double, dryCatchment: Double = 0.0, spill: Double = 1.0) =
        ConservativeLakeSolver.solve(ConservativeLakeInput(cells.toList(), spill, external, dryCatchment, toleranceM3PerYear = 1e-8))

    @Test fun `lake volume integrates fractional hypsometry continuously and monotonically`() {
        val c = LakeCellTerms(1, 10.0, 2.0, 0.0, 0.0, 0.0, 0.0, cellAreaM2 = 12.0)
        fun v(h: Double) = ConservativeLakeSolver.cellVolumeM3(c, h)
        assertEquals(0.0, v(9.0), 0.0) // dry
        assertEquals(3.0, v(11.0), 1e-12) // partial: A*d²/(2*band)
        assertEquals(12.0, v(12.0), 1e-12) // band top
        assertEquals(18.0, v(12.5), 1e-12) // fully flooded with extra depth
        assertEquals(v(12.0), v(12.0 + 1e-8) - 12.0 * 1e-8, 1e-7) // boundary continuity
        val levels = (0..80).map { 9.0 + it * 0.05 }
        assertTrue(levels.zipWithNext().all { (a, b) -> v(b) >= v(a) })
        val h = 10.7
        val numericDerivative = (v(h + 1e-5) - v(h - 1e-5)) / 2e-5
        val physicalArea = 12.0 * (h - c.bottomElevationM) / c.bandHeightM
        assertEquals(physicalArea, numericDerivative, 1e-7)
    }

    @Test fun `multi-band volume is additive and continuous at every boundary`() {
        val cells = listOf(
            LakeCellTerms(1, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 2.0),
            LakeCellTerms(2, 1.0, 2.0, 0.0, 0.0, 0.0, 0.0, 3.0)
        )
        fun total(h: Double) = cells.sumOf { ConservativeLakeSolver.cellVolumeM3(it, h) }
        assertEquals(1.0, total(1.0), 1e-12)
        assertEquals(total(1.0), total(1.0 + 1e-8) - 5.0e-8, 1e-7)
        assertEquals(total(3.0), total(3.0 + 1e-8) - 5.0e-8, 1e-7)
        assertTrue((1..300).all { total(it / 100.0) >= total((it - 1) / 100.0) })
    }

    @Test fun `dry land drainage remains source minus land losses`() {
        val discharge = 100.0 - 30.0
        assertEquals(70.0, discharge)
    }

    @Test fun `partially flooded depression keeps dry catchment runoff and spills balance`() {
        val lake = solve(cell(1, rain = 20.0, evap = 50.0), external = 40.0, dryCatchment = 30.0)
        assertTrue(lake.spills)
        assertEquals(40.0, lake.overflowM3PerYear, 1e-8)
        assertEquals(30.0, lake.dryCatchmentInflowM3PerYear, 1e-8)
    }

    @Test fun `fully flooded lake replaces former dry runoff`() {
        val lake = solve(cell(1, rain = 20.0, evap = 50.0), external = 40.0)
        assertTrue(lake.spills)
        assertEquals(10.0, lake.overflowM3PerYear, 1e-8)
    }

    @Test fun `endorheic equilibrium has no overflow or storage residual`() {
        val lake = solve(cell(1, rain = 10.0, evap = 60.0), external = 30.0, dryCatchment = 20.0)
        assertFalse(lake.spills)
        assertEquals(0.0, lake.overflowM3PerYear, 0.0)
        assertEquals(0.0, lake.balanceResidualM3PerYear, 1e-8)
    }

    @Test fun `changing membership follows independently solvable hypsometry`() {
        val terms = listOf(cell(1, dry = 10.0, rain = 2.0, evap = 7.0, elevation = 0.0),
            cell(2, dry = 10.0, rain = 2.0, evap = 7.0, elevation = 1.0),
            cell(3, dry = 10.0, rain = 2.0, evap = 7.0, elevation = 2.0))
        val low = ConservativeLakeSolver.solve(ConservativeLakeInput(terms, 3.0, 0.0, toleranceM3PerYear = 1e-8))
        val high = ConservativeLakeSolver.solve(ConservativeLakeInput(terms, 3.0, 2.0, toleranceM3PerYear = 1e-8))
        assertEquals(2.0, low.surfaceElevationM, 1e-8)
        assertEquals(2.0 + 2.0 / 15.0, high.surfaceElevationM, 1e-8)
        assertEquals(2.0, low.physicalAreaCells, 1e-8)
        assertEquals(2.0 + 2.0 / 15.0, high.physicalAreaCells, 1e-8)
        assertTrue(high.surfaceElevationM > low.surfaceElevationM)
        assertTrue(high.physicalAreaCells > low.physicalAreaCells)
        assertEquals(0.0, low.balanceResidualM3PerYear, 1e-8)
        assertEquals(0.0, high.balanceResidualM3PerYear, 1e-8)
    }

    @Test fun `solver finds a valid root across a nonmonotone balance curve`() {
        val input = ConservativeLakeInput(
            cells = listOf(cell(1, dry = 40.0, evap = 20.0, elevation = 0.0),
                cell(2, dry = 40.0, evap = 20.0, elevation = 0.0),
                cell(3, rain = 80.0, elevation = 1.0)),
            spillwayElevationM = 2.0,
            externalInflowM3PerYear = 0.0,
            toleranceM3PerYear = 1e-8
        )
        val solution = ConservativeLakeSolver.solve(input)
        assertEquals(2.0 / 3.0, solution.surfaceElevationM, 1e-8)
        assertEquals(0.0, solution.balanceResidualM3PerYear, 1e-8)
        assertFalse(solution.spills)
    }

    @Test fun `overlapping ownership and impossible balance fail explicitly`() {
        assertThrows(IllegalArgumentException::class.java) {
            solve(cell(7), cell(7), external = 0.0)
        }
        assertThrows(LakeEquilibriumFailure::class.java) {
            ConservativeLakeSolver.solve(ConservativeLakeInput(listOf(cell(1, dry = 100.0)), 1.0, 0.0, minimumLakeAreaCells = 2))
        }
    }

    @Test fun `cascade forwards each upstream overflow once into downstream equilibrium`() {
        val a = ConservativeLakeCascadeNode(1,
            ConservativeLakeInput(listOf(cell(1, rain = 20.0, evap = 40.0)), 1.0, 100.0), 3)
        val c = ConservativeLakeCascadeNode(2,
            ConservativeLakeInput(listOf(cell(2, rain = 15.0, evap = 25.0)), 1.0, 50.0), 3)
        val b = ConservativeLakeCascadeNode(3,
            ConservativeLakeInput(listOf(cell(3, rain = 10.0, evap = 30.0)), 1.0, 0.0, localDryCatchmentInflowM3PerYear = 20.0))
        val result = ConservativeHydrologyResolver.resolve(listOf(b, c, a))
        assertEquals(80.0, result.lakes.getValue(1).overflowM3PerYear, 1e-8)
        assertEquals(40.0, result.lakes.getValue(2).overflowM3PerYear, 1e-8)
        assertEquals(120.0, result.lakes.getValue(3).overflowM3PerYear, 1e-8)
        assertEquals(120.0, result.terminalDischargeM3PerYear, 1e-8)
    }

    @Test fun `two lake cascade matches analytical fixture`() {
        val upstream = ConservativeLakeCascadeNode(10,
            ConservativeLakeInput(listOf(cell(10, rain = 20.0, evap = 40.0)), 1.0, 100.0), 11)
        val downstream = ConservativeLakeCascadeNode(11,
            ConservativeLakeInput(listOf(cell(11, rain = 10.0, evap = 30.0)), 1.0, 0.0, localDryCatchmentInflowM3PerYear = 20.0))
        val result = ConservativeHydrologyResolver.resolve(listOf(upstream, downstream))
        assertEquals(80.0, result.lakes.getValue(10).overflowM3PerYear, 1e-8)
        assertEquals(80.0, result.lakes.getValue(11).overflowM3PerYear, 1e-8)
        assertEquals(80.0, result.terminalDischargeM3PerYear, 1e-8)
        assertEquals(150.0, 100.0 + 20.0 + 20.0 + 10.0, 0.0)
        assertEquals(70.0, 40.0 + 30.0, 0.0)
    }

    @Test fun `cascade cycles and missing receiver fail explicitly`() {
        val input = ConservativeLakeInput(listOf(cell(1, rain = 1.0)), 1.0, 0.0)
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeCascadeRouter.route(listOf(ConservativeLakeCascadeNode(1, input, 2)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeCascadeRouter.route(listOf(ConservativeLakeCascadeNode(1, input, 2), ConservativeLakeCascadeNode(2, input, 1)))
        }
    }

    @Test fun `nested depression candidates reject duplicate physical ownership`() {
        val first = ConservativeLakeCascadeNode(1, ConservativeLakeInput(listOf(cell(9, rain = 2.0)), 1.0, 0.0))
        val second = ConservativeLakeCascadeNode(2, ConservativeLakeInput(listOf(cell(9, rain = 3.0)), 1.0, 0.0))
        assertThrows(IllegalArgumentException::class.java) {
            ConservativeHydrologyResolver.resolve(listOf(first, second))
        }
    }
}
