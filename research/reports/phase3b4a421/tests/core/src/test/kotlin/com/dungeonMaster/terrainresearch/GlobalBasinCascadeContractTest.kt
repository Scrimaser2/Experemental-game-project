package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Direct contract fixtures for the extracted global basin, term, cascade and topology stages. */
class GlobalBasinCascadeContractTest {
    private fun fields(
        size: Int,
        heights: FloatArray = FloatArray(size * size) { 0.1f },
        precipitation: FloatArray = FloatArray(size * size) { 1_000f },
        evaporation: FloatArray = FloatArray(size * size) { 100f },
        infiltration: FloatArray = FloatArray(size * size) { 200f },
        landMask: BooleanArray = BooleanArray(size * size) { true }
    ): NoiseFields {
        fun grid(values: FloatArray) = Array(size) { y -> FloatArray(size) { x -> values[y * size + x] } }
        fun flags() = Array(size) { y -> BooleanArray(size) { x -> landMask[y * size + x] } }
        return NoiseFields(
            grid(heights), Array(size) { FloatArray(size) }, Array(size) { FloatArray(size) },
            grid(precipitation), grid(evaporation), grid(infiltration),
            Array(size) { FloatArray(size) { 1f } }, flags()
        )
    }

    @Test
    fun `basin terms retain exact land evaporation infiltration and runoff arithmetic`() {
        val size = 2
        val config = HydrologyConfig(cellSizeMeters = 1f, elevationRangeMeters = 3_500f)
        val basin = DepressionBasin(7, intArrayOf(0), 0, 1, 400f, 0.0, 1f)

        val terms = ConservativeBasinPhysicalTermPreparation.prepare(
            listOf(basin), fields(size, floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f)), config, size
        )

        val term = terms.termsByBasin.getValue(7).single()
        assertEquals(0, term.cellId)
        assertEquals(350.0, term.bottomElevationM, 1e-4)
        assertEquals(50.0, term.bandHeightM, 1e-4)
        assertEquals(0.765, term.dryRunoffM3PerYear, 1e-12)
        assertEquals(1.0, term.precipitationM3PerYear, 1e-12)
        assertEquals(0.1, term.evaporationM3PerYear, 1e-12)
        assertEquals(0.018, term.infiltrationM3PerYear, 1e-12)
        assertEquals(1.0, term.cellAreaM2, 1e-9)
        assertEquals(setOf(0), terms.termCellsByBasin.getValue(7))
    }

    @Test
    fun `basin terms exclude cells at or above the declared spill elevation`() {
        val size = 2
        val config = HydrologyConfig(cellSizeMeters = 1f, elevationRangeMeters = 3_500f)
        val basin = DepressionBasin(3, intArrayOf(0, 1), 0, 2, 400f, 0.0, 2f)

        val terms = ConservativeBasinPhysicalTermPreparation.prepare(
            listOf(basin), fields(size, floatArrayOf(0.1f, 0.2f, 0f, 0f)), config, size
        )

        assertEquals(listOf(0), terms.termsByBasin.getValue(3).map { it.cellId })
        assertEquals(setOf(0), terms.termCellsByBasin.getValue(3))
    }

    @Test
    fun `basin routing claims members and routes every depression cell to its spill port`() {
        val size = 2
        val basins = listOf(DepressionBasin(11, intArrayOf(0, 1), 0, 2, 400f, 0.0, 2f))

        val routing = ConservativeBasinRoutingPreparation.prepare(
            basins, size, size * size, intArrayOf(-1, -1, -1, -1)
        )

        assertEquals(listOf(11, 11, -1, -1), routing.candidateBasinAt.toList())
        assertEquals(2, routing.routingReceivers[0])
        assertEquals(0, routing.routingReceivers[1])
        assertEquals(11, routing.basinById.getValue(11).id)

        val cascade = ConservativeBasinCascadeTopologyPreparation.prepare(
            basins, routing.candidateBasinAt, routing.routingReceivers
        )
        assertTrue(cascade.receiverByBasin.isEmpty())
        assertEquals(listOf(11), cascade.order)
    }

    private data class CascadeFixture(val input: ConservativeBasinCascadeInput, val basins: List<DepressionBasin>)

    private fun cascadeFixture(): CascadeFixture {
        val size = 6
        val basins = listOf(
            DepressionBasin(10, intArrayOf(0), 0, 1, 10f, 0.0, 1f),
            DepressionBasin(20, intArrayOf(2), 2, 3, 10f, 0.0, 1f)
        )
        val routing = ConservativeBasinRoutingPreparation.prepare(
            basins, size, size * size,
            IntArray(size * size) { if (it < 6) listOf(1, 2, 3, 5, 0, -1)[it] else -1 }
        )
        val terms = ConservativeBasinTerms(
            mapOf(
                10 to listOf(LakeCellTerms(0, 0.0, 10.0, 0.0, 0.0, 0.0, 0.0, 1.0)),
                20 to listOf(LakeCellTerms(2, 0.0, 10.0, 0.0, 0.0, 0.0, 0.0, 1.0))
            ),
            mapOf(10 to setOf(0), 20 to setOf(2))
        )
        val runoff = DoubleArray(size * size).also { it[4] = 1_000.0 }
        val terrestrial = ConservativeTerrestrialRouting(runoff, (0 until size * size).toList(), emptyList())
        val cascade = ConservativeBasinCascadeTopologyPreparation.prepare(
            basins, routing.candidateBasinAt, routing.routingReceivers
        )
        return CascadeFixture(
            ConservativeBasinCascadeInput(
                basins, routing, terms, terrestrial, cascade, fields(size), size, minimumLakeAreaCells = 1
            ),
            basins
        )
    }

    @Test
    fun `basin cascade order is deterministic and independent of the basin input order`() {
        val fixture = cascadeFixture()
        val forward = ConservativeBasinCascadeTopologyPreparation.prepare(
            fixture.basins, fixture.input.basinRouting.candidateBasinAt, fixture.input.basinRouting.routingReceivers
        )
        val reversed = ConservativeBasinCascadeTopologyPreparation.prepare(
            fixture.basins.reversed(), fixture.input.basinRouting.candidateBasinAt,
            fixture.input.basinRouting.routingReceivers
        )

        assertEquals(mapOf(10 to 20), forward.receiverByBasin)
        assertEquals(listOf(10, 20), forward.order)
        assertEquals(forward.receiverByBasin, reversed.receiverByBasin)
        assertEquals(forward.order, reversed.order)
    }

    @Test
    fun `measured overflow propagates through a multi basin chain to the terminal discharge`() {
        val result = ConservativeBasinCascadeSolver.solve(cascadeFixture().input)

        assertEquals(setOf(10, 20), result.solutions.keys)
        assertEquals(1_000.0, result.solutions.getValue(10).overflowM3PerYear, 1e-9)
        assertEquals(1_000.0, result.solutions.getValue(20).overflowM3PerYear, 1e-9)
        assertEquals(1_000.0, result.solutions.getValue(20).externalInflowM3PerYear, 1e-9)
        assertEquals(1_000.0, result.terminalDischargeM3PerYear, 1e-9)
        assertEquals(20, result.nodes.single { it.id == 10 }.downstreamLakeId)
        assertNull(result.nodes.single { it.id == 20 }.downstreamLakeId)
        assertEquals(1_000.0, result.nodes.single { it.id == 10 }.input.externalInflowM3PerYear, 1e-9)
    }

    @Test
    fun `unsupported basin geometry fails with the established diagnostics`() {
        val size = 3
        fun prepare(basins: List<DepressionBasin>, legacy: IntArray = IntArray(size * size) { -1 }) =
            ConservativeBasinRoutingPreparation.prepare(basins, size, size * size, legacy)

        val duplicateId = assertThrows(IllegalArgumentException::class.java) {
            prepare(listOf(
                DepressionBasin(1, intArrayOf(0), 0, 1, 10f, 0.0, 1f),
                DepressionBasin(1, intArrayOf(2), 2, 5, 10f, 0.0, 1f)
            ))
        }
        assertEquals("Duplicate depression basin id", duplicateId.message)

        val overlap = assertThrows(IllegalArgumentException::class.java) {
            prepare(listOf(
                DepressionBasin(1, intArrayOf(0), 0, 1, 10f, 0.0, 1f),
                DepressionBasin(2, intArrayOf(0), 0, 1, 10f, 0.0, 1f)
            ))
        }
        assertEquals("Overlapping depression ownership at cell 0", overlap.message)

        val invalidSpill = assertThrows(IllegalArgumentException::class.java) {
            prepare(listOf(DepressionBasin(1, intArrayOf(0), 1, 2, 10f, 0.0, 1f)))
        }
        assertEquals("Basin 1 has invalid spill cell 1", invalidSpill.message)

        val invalidOutlet = assertThrows(IllegalArgumentException::class.java) {
            prepare(listOf(DepressionBasin(1, intArrayOf(0), 0, 100, 10f, 0.0, 1f)))
        }
        assertEquals("Basin 1 has invalid outlet cell 100", invalidOutlet.message)

        val nonAdjacent = assertThrows(IllegalArgumentException::class.java) {
            prepare(listOf(DepressionBasin(1, intArrayOf(0, 1), 0, 2, 10f, 0.0, 2f)))
        }
        assertEquals("Basin 1 spill port is not adjacent to its outlet", nonAdjacent.message)

        val disconnected = assertThrows(IllegalArgumentException::class.java) {
            prepare(listOf(DepressionBasin(1, intArrayOf(0, 2), 0, 1, 10f, 0.0, 2f)))
        }
        assertEquals("Basin 1 is not a connected depression", disconnected.message)
    }
}
