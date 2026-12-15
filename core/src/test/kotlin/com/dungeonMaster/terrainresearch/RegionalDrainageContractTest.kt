package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest

/** Direct invalid-input and publication fixtures for the regional drainage stage. */
class RegionalDrainageContractTest {
    private fun bits(value: Double) = java.lang.Double.doubleToRawLongBits(value)

    private fun fingerprint(result: RegionalDrainageResult): String {
        val payload = buildString {
            append(result.status).append('|')
            result.downstream.forEach { append(it).append(',') }
            append('|')
            result.conditionedElevationM.forEach { append(bits(it)).append(',') }
            append('|')
            result.accumulationM3PerYear.forEach { append(bits(it)).append(',') }
            append('|').append(result.terminalCells.sorted()).append('|').append(result.riverCells.sorted())
            append('|').append(bits(result.maximumConditioningM)).append('|')
            result.nodeResidualM3PerYear.forEach { append(bits(it)).append(',') }
            append('|').append(bits(result.regionalResidualM3PerYear)).append('|').append(result.message)
            append('|').append(result.conditioningMode).append('|').append(bits(result.fillMaximumConditioningM))
            append('|').append(bits(result.breachMaximumConditioningM))
        }
        return MessageDigest.getInstance("SHA-256").digest(payload.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `dimension numerical and configuration violations fail at the physical boundary`() {
        fun resolve(
            width: Int = 2,
            height: Int = 1,
            elevation: DoubleArray = doubleArrayOf(1.0, 0.0),
            runoff: DoubleArray = doubleArrayOf(1.0, 0.0),
            threshold: Double = 0.0
        ) = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(width, height, elevation), RegionalDrainageFlowSources(runoff), RegionalDrainageConstraints(setOf(1), riverThresholdM3PerYear = threshold)))

        assertThrows(IllegalArgumentException::class.java) { resolve(elevation = doubleArrayOf(1.0)) }
        assertThrows(IllegalArgumentException::class.java) { resolve(runoff = doubleArrayOf(1.0)) }
        assertThrows(IllegalArgumentException::class.java) { resolve(elevation = doubleArrayOf(1.0, Double.NaN)) }
        assertThrows(IllegalArgumentException::class.java) { resolve(elevation = doubleArrayOf(1.0, Double.POSITIVE_INFINITY)) }
        assertThrows(IllegalArgumentException::class.java) { resolve(runoff = doubleArrayOf(1.0, -0.5)) }
        assertThrows(IllegalArgumentException::class.java) { resolve(runoff = doubleArrayOf(1.0, Double.NaN)) }
        assertThrows(IllegalArgumentException::class.java) { resolve(threshold = -1.0) }
        assertThrows(IllegalArgumentException::class.java) {
            RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(doubleArrayOf(0.0, 0.0)), RegionalDrainageConstraints(setOf(1), toleranceM3PerYear = -1.0)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(doubleArrayOf(0.0, 0.0)), RegionalDrainageConstraints(setOf(1), maxConditioningM = -1.0)))
        }
    }

    @Test
    fun `terminal and authoritative destination maps reject missing and out of range identities`() {
        val emptyTerminals = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2)), RegionalDrainageConstraints(emptySet())))
        assertEquals("UNSATISFIED_CONSTRAINTS", emptyTerminals.status)
        assertEquals("Missing or invalid terminal outlet", emptyTerminals.message)

        val outside = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2)), RegionalDrainageConstraints(setOf(2))))
        assertEquals("Missing or invalid terminal outlet", outside.message)

        val expectedSize = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2)), RegionalDrainageConstraints(setOf(1), expectedTerminalByCell = intArrayOf(1))))
        assertEquals("Invalid authoritative destination map", expectedSize.message)

        val expectedRange = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2)), RegionalDrainageConstraints(setOf(1), expectedTerminalByCell = intArrayOf(1, 5))))
        assertEquals("Invalid authoritative destination map", expectedRange.message)
    }

    @Test
    fun `routing anchor maps require one canonical representative per catchment`() {
        fun resolve(anchors: IntArray) = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2)), RegionalDrainageConstraints(setOf(1), routingAnchorByCell = anchors)))

        assertEquals("Invalid parent catchment anchor map", resolve(intArrayOf(0)).message)
        assertEquals("Invalid parent catchment anchor map", resolve(intArrayOf(0, 5)).message)
        assertEquals("Invalid parent catchment anchor map", resolve(intArrayOf(1, 0)).message)

        val valid = resolve(intArrayOf(1, 1))
        assertEquals("PASS", valid.status, valid.message)
        assertEquals(listOf(1, -1), valid.downstream.toList())
    }

    @Test
    fun `imported boundary flow rejects invalid indices negative and nonfinite values`() {
        fun resolve(imported: Map<Int, Double>) = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2), imported), RegionalDrainageConstraints(setOf(1))))

        assertEquals("Invalid imported boundary flow", resolve(mapOf(2 to 1.0)).message)
        assertEquals("Invalid imported boundary flow", resolve(mapOf(-1 to 1.0)).message)
        assertEquals("Invalid imported boundary flow", resolve(mapOf(0 to -1.0)).message)
        assertEquals("Invalid imported boundary flow", resolve(mapOf(0 to Double.NaN)).message)
        assertEquals("Invalid imported boundary flow", resolve(mapOf(0 to Double.POSITIVE_INFINITY)).message)
    }

    @Test
    fun `mandatory parent edges reject nonadjacent self terminal and unresolved transitions`() {
        fun resolve(
            terminals: Set<Int> = setOf(2),
            mandatory: Map<Int, Int>,
            width: Int = 3,
            height: Int = 1
        ) = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(width, height, DoubleArray(width * height)), RegionalDrainageFlowSources(DoubleArray(width * height)), RegionalDrainageConstraints(terminals, mandatory)))

        assertEquals("Invalid mandatory edge 0->2", resolve(mandatory = mapOf(0 to 2)).message)
        assertEquals("Invalid mandatory edge 0->0", resolve(mandatory = mapOf(0 to 0)).message)
        assertEquals("Invalid mandatory edge 0->5", resolve(mandatory = mapOf(0 to 5)).message)
        assertEquals("Terminal cell 0 cannot have a mandatory receiver",
            resolve(setOf(0, 1), mapOf(0 to 1)).message)
        assertEquals("Mandatory topology ends before a declared outlet at 1",
            resolve(setOf(2), mapOf(0 to 1)).message)
        assertEquals("Mandatory parent topology contains a cycle",
            resolve(setOf(2, 3), mapOf(0 to 1, 1 to 0), width = 2, height = 2).message)
    }

    @Test
    fun `equal elevation ties resolve to the canonical terminal and cell order`() {
        val single = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, DoubleArray(3) { 10.0 }), RegionalDrainageFlowSources(DoubleArray(3)), RegionalDrainageConstraints(setOf(2))))
        assertEquals("PASS", single.status, single.message)
        assertEquals(listOf(1, 2, -1), single.downstream.toList())

        val first = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, DoubleArray(3) { 10.0 }), RegionalDrainageFlowSources(DoubleArray(3)), RegionalDrainageConstraints(linkedSetOf(2, 0))))
        val second = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, DoubleArray(3) { 10.0 }), RegionalDrainageFlowSources(DoubleArray(3)), RegionalDrainageConstraints(linkedSetOf(0, 2))))
        assertEquals(listOf(-1, 0, -1), first.downstream.toList())
        assertArrayEquals(first.downstream, second.downstream)
        assertArrayEquals(first.conditionedElevationM, second.conditionedElevationM)
    }

    @Test
    fun `river threshold classifies below equal and above the exact configured boundary`() {
        fun resolve(threshold: Double, runoff: DoubleArray = doubleArrayOf(2.0, 3.0, 5.0)) =
            RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, doubleArrayOf(3.0, 2.0, 1.0)), RegionalDrainageFlowSources(runoff), RegionalDrainageConstraints(setOf(2), mapOf(0 to 1, 1 to 2), threshold)))

        assertEquals(setOf(2), resolve(10.0).riverCells)
        assertEquals(emptySet<Int>(), resolve(10.0000001).riverCells)
        assertEquals(setOf(0, 1, 2), resolve(0.0).riverCells)
        assertEquals(setOf(1, 2), resolve(0.0, doubleArrayOf(0.0, 3.0, 5.0)).riverCells)
    }

    @Test
    fun `published drainage result is isolated from later requests and caller array mutation`() {
        val elevation = doubleArrayOf(3.0, 2.0, 1.0)
        val runoff = doubleArrayOf(2.0, 3.0, 5.0)
        val retained = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, elevation), RegionalDrainageFlowSources(runoff), RegionalDrainageConstraints(setOf(2), mapOf(0 to 1, 1 to 2), 5.0)))
        val before = fingerprint(retained)

        elevation[0] = 99.0
        runoff[0] = 0.0
        RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 2, DoubleArray(4)), RegionalDrainageFlowSources(DoubleArray(4)), RegionalDrainageConstraints(setOf(3))))
        RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(0.0, 250.0)), RegionalDrainageFlowSources(doubleArrayOf(1.0, 0.0)), RegionalDrainageConstraints(setOf(1), mapOf(0 to 1), maxConditioningM = 100.0)))
        RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 1, doubleArrayOf(1.0, 0.0)), RegionalDrainageFlowSources(DoubleArray(2)), RegionalDrainageConstraints(emptySet())))

        assertEquals(before, fingerprint(retained))
        assertEquals(10.0, retained.accumulationM3PerYear[2])
        assertTrue(2 in retained.riverCells)
    }

    @Test
    fun `partial failure publication retains diagnostics arrays and residual measurements`() {
        val elevation = doubleArrayOf(1.0, 2.0, 3.0)
        val runoff = doubleArrayOf(2.0, 3.0, 5.0)
        val retained = RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, elevation), RegionalDrainageFlowSources(runoff), RegionalDrainageConstraints(setOf(2), riverThresholdM3PerYear = 0.0, maxConditioningM = 0.5)))
        assertEquals("UNSATISFIED_CONSTRAINTS", retained.status)
        assertTrue(retained.message != null && retained.message!!.isNotBlank())
        val downstream = retained.downstream.copyOf()
        val conditioned = retained.conditionedElevationM.copyOf()
        val accumulation = retained.accumulationM3PerYear.copyOf()
        val nodeResidual = retained.nodeResidualM3PerYear.copyOf()
        val residual = retained.regionalResidualM3PerYear
        val maximumConditioning = retained.maximumConditioningM
        val riverCellsBefore = retained.riverCells.toSet()
        val before = fingerprint(retained)

        elevation[0] = 99.0
        runoff[0] = 0.0
        RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(2, 2, DoubleArray(4)), RegionalDrainageFlowSources(DoubleArray(4)), RegionalDrainageConstraints(setOf(3))))
        RegionalDrainageResolver.resolve(RegionalDrainageResolutionInput(RegionalDrainageTerrainInput(3, 1, doubleArrayOf(3.0, 2.0, 1.0)), RegionalDrainageFlowSources(DoubleArray(3)), RegionalDrainageConstraints(setOf(2))))

        assertEquals(before, fingerprint(retained))
        assertArrayEquals(downstream, retained.downstream)
        assertArrayEquals(conditioned, retained.conditionedElevationM, 0.0)
        assertArrayEquals(accumulation, retained.accumulationM3PerYear, 0.0)
        assertArrayEquals(nodeResidual, retained.nodeResidualM3PerYear, 0.0)
        assertEquals(residual, retained.regionalResidualM3PerYear)
        assertEquals(maximumConditioning, retained.maximumConditioningM)
        assertEquals(setOf(2), retained.terminalCells)
        // RD22: status/message/river identities are re-read from the retained partial
        // publication after caller-buffer mutation and subsequent requests, not only
        // captured before them (the fingerprint above covers the same fields jointly).
        assertEquals("UNSATISFIED_CONSTRAINTS", retained.status)
        assertTrue(retained.message != null && retained.message!!.isNotBlank())
        assertEquals(setOf(2), retained.terminalCells)
        assertEquals(riverCellsBefore, retained.riverCells)
    }
}
