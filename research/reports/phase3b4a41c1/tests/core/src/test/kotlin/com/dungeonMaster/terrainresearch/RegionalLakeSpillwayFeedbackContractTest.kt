package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RegionalLakeSpillwayFeedbackContractTest {
    @Test
    fun `nonfinite and negative measured outflow preserve exact historical failure boundary`() {
        val nonfiniteCases = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        nonfiniteCases.forEach { actual ->
            val fixture = fixture(accumulation = doubleArrayOf(actual, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to actual))
            val result = RegionalLakeSpillwayFeedback().apply(fixture.input)
            val expectedNumber = actual.toString()
            assertEquals(
                "Measured lake lake spillway balance $expectedNumber m³/year does not match " +
                    "authoritative overflow $expectedNumber m³/year " +
                    "(routedInflow=$expectedNumber,localLakeNet=0.0,accountingIn=0.0)",
                result.conflict
            )
            assertFailedLakeUnmutated(fixture, result)
        }

        val below = fixture(accumulation = doubleArrayOf(-1.0001e-6, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to -1.0001e-6))
        val belowResult = RegionalLakeSpillwayFeedback().apply(below.input)
        assertTrue(belowResult.conflict!!.contains("balance -1.0001E-6 m³/year"))
        assertFailedLakeUnmutated(below, belowResult)

        val exact = fixture(accumulation = doubleArrayOf(-1e-6, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to -1e-6))
        val exactResult = RegionalLakeSpillwayFeedback().apply(exact.input)
        assertNull(exactResult.conflict, "the inherited comparison rejects values strictly below -1e-6")
        assertEquals(setOf(0), exactResult.spillwayLakeTerminalCells)
        assertTrue(exactResult.actualSpillwayImportsByChild.isEmpty())
        assertEquals(0.0, exact.input.outflowByLake.getValue("lake"))
        assertEquals(1, exact.input.outletChildByLake.getValue("lake"))

        val slightlyNegative = fixture(accumulation = doubleArrayOf(-5e-7, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to -5e-7))
        val negativeResult = RegionalLakeSpillwayFeedback().apply(slightlyNegative.input)
        assertNull(negativeResult.conflict)
        assertTrue(negativeResult.actualSpillwayImportsByChild.isEmpty())
        assertEquals(0.0, slightlyNegative.input.outflowByLake.getValue("lake"))
    }

    @Test
    fun `positive import and authoritative balance use strict inherited thresholds`() {
        val zero = fixture(accumulation = doubleArrayOf(0.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 0.0))
        val zeroResult = RegionalLakeSpillwayFeedback().apply(zero.input)
        assertNull(zeroResult.conflict)
        assertTrue(zeroResult.actualSpillwayImportsByChild.isEmpty())
        assertEquals(0.0, zero.input.outflowByLake.getValue("lake"))

        val exactImportBoundary = fixture(accumulation = doubleArrayOf(1e-9, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to 1e-9))
        val exactBoundarySpy = DrainageSpy()
        val exactBoundaryResult = RegionalLakeSpillwayFeedback(exactBoundarySpy).apply(exactImportBoundary.input)
        assertNull(exactBoundaryResult.conflict)
        assertTrue(exactBoundaryResult.actualSpillwayImportsByChild.isEmpty(), "imports require strictly more than 1e-9")
        assertEquals(0, exactBoundarySpy.inputs.size)
        assertEquals(1e-9, exactImportBoundary.input.outflowByLake.getValue("lake"))

        val aboveBoundary = Math.nextUp(1e-9)
        val positive = fixture(accumulation = doubleArrayOf(aboveBoundary, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to aboveBoundary))
        val positiveSpy = DrainageSpy()
        val positiveResult = RegionalLakeSpillwayFeedback(positiveSpy).apply(positive.input)
        assertNull(positiveResult.conflict)
        assertEquals(mapOf(1 to aboveBoundary), positiveResult.actualSpillwayImportsByChild)
        assertEquals(1, positiveSpy.inputs.size)
        assertEquals(mapOf(1 to aboveBoundary), positiveSpy.inputs.single().importedByChild)
        assertSame(positiveSpy.results.single(), positiveResult.drainage)

        val exactBalance = fixture(accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to 5.0))
        val exactBalanceResult = RegionalLakeSpillwayFeedback().apply(exactBalance.input)
        assertNull(exactBalanceResult.conflict, "a measured/authoritative difference of exactly 1.0 is accepted")
        assertEquals(mapOf(1 to 4.0), exactBalanceResult.actualSpillwayImportsByChild)

        val outsideBalance = fixture(accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0),
            overflowVolumes = mapOf("lake" to 5.0000001))
        val outsideBalanceResult = RegionalLakeSpillwayFeedback().apply(outsideBalance.input)
        assertEquals(
            "Measured lake lake spillway balance 4.0 m³/year does not match authoritative overflow 5.0000001 m³/year " +
                "(routedInflow=4.0,localLakeNet=0.0,accountingIn=0.0)",
            outsideBalanceResult.conflict
        )
        assertFailedLakeUnmutated(outsideBalance, outsideBalanceResult)
    }

    @Test
    fun `incompatible physical source ownership is reached only after balanced local outlet measurement`() {
        val sources = arrayOf(emptySet<Int>(), setOf(2, 0), emptySet(), emptySet())
        val incompatible = fixture(
            accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0),
            physicalSources = sources, expectedTerminalByAnchor = mapOf(0 to 0, 1 to 1, 2 to 2, 3 to 3),
            existingImports = mapOf(3 to 7.0), existingOutflows = mapOf("other" to 8.0), existingOutlets = mapOf("other" to 9)
        )
        val spy = DrainageSpy()
        val result = RegionalLakeSpillwayFeedback(spy).apply(incompatible.input)

        assertEquals(
            "Lake lake spillway outlet child 1 overlaps independently routed sources [0, 2] with destination 1",
            result.conflict
        )
        assertEquals(setOf(0), result.spillwayLakeTerminalCells)
        assertTrue(result.actualSpillwayImportsByChild.isEmpty())
        assertEquals(mapOf(3 to 7.0), incompatible.input.importedByChild)
        assertEquals(mapOf("other" to 8.0), incompatible.input.outflowByLake)
        assertEquals(mapOf("other" to 9), incompatible.input.outletChildByLake)
        assertEquals(0, spy.inputs.size)

        val compatible = fixture(
            accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0),
            physicalSources = sources, expectedTerminalByAnchor = mapOf(0 to 1, 1 to 1, 2 to 1, 3 to 3)
        )
        val compatibleResult = RegionalLakeSpillwayFeedback().apply(compatible.input)
        assertNull(compatibleResult.conflict)
        assertEquals(mapOf(1 to 4.0), compatibleResult.actualSpillwayImportsByChild)
        assertEquals(4.0, compatible.input.outflowByLake.getValue("lake"))
        assertEquals(1, compatible.input.outletChildByLake.getValue("lake"))
    }

    @Test
    fun `feedback invokes additional drainage exactly once only for conflict free positive imports`() {
        val cases = listOf(
            "base-failure" to fixture(status = "UNSATISFIED_CONSTRAINTS"),
            "no-overflow" to fixture(overflowVolumes = emptyMap()),
            "zero-volume" to fixture(accumulation = doubleArrayOf(0.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 0.0)),
            "one-positive" to fixture(accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0)),
            "multiple-positive" to fixture(
                lakeByTerminal = linkedMapOf(1 to "z", 0 to "a"),
                accumulation = doubleArrayOf(2.0, 3.0, 0.0, 0.0),
                overflowVolumes = mapOf("a" to 2.0, "z" to 3.0)
            ),
            "balance-failure" to fixture(accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 5.1)),
            "source-conflict" to fixture(
                accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0),
                physicalSources = arrayOf(emptySet(), setOf(0), emptySet(), emptySet())
            ),
            "success-then-conflict" to fixture(
                lakeByTerminal = linkedMapOf(1 to "z", 0 to "a"),
                accumulation = doubleArrayOf(2.0, 3.0, 0.0, 0.0),
                overflowVolumes = mapOf("a" to 2.0, "z" to 30.0)
            ),
            "initial-conflict" to fixture(
                accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0),
                initialConflict = "existing conflict"
            )
        )

        cases.forEach { (name, fixture) ->
            val spy = DrainageSpy()
            val result = RegionalLakeSpillwayFeedback(spy).apply(fixture.input)
            val expectedCalls = if (name == "one-positive" || name == "multiple-positive") 1 else 0
            assertEquals(expectedCalls, spy.inputs.size, name)
            if (expectedCalls == 1) {
                assertSame(spy.results.single(), result.drainage, name)
                assertEquals(fixture.input.importedByChild.toMap(), spy.inputs.single().importedByChild, name)
                assertEquals(fixture.input.terminals, spy.inputs.single().terminals, name)
                assertEquals(fixture.input.fixedDownstream, spy.inputs.single().fixedDownstream, name)
                assertEquals(fixture.input.width, spy.inputs.single().width, name)
                assertEquals(fixture.input.height, spy.inputs.single().height, name)
                assertArrayEquals(fixture.input.originalElevationM, spy.inputs.single().originalElevationM, name)
                assertArrayEquals(fixture.input.localRunoffM3PerYear, spy.inputs.single().localRunoffM3PerYear, name)
                assertArrayEquals(fixture.input.zoneAnchorByChild, spy.inputs.single().zoneAnchorByChild, name)
                assertArrayEquals(fixture.input.expectedTerminalByChild, spy.inputs.single().expectedTerminalByChild, name)
                assertEquals(fixture.input.config.riverThresholdM3PerYear, spy.inputs.single().config.riverThresholdM3PerYear, name)
                assertEquals(fixture.input.config.maxConditioningM, spy.inputs.single().config.maxConditioningM, name)
            }
        }
        val initialConflict = fixture(
            accumulation = doubleArrayOf(4.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0),
            initialConflict = "existing conflict"
        )
        val importedBeforeInitialConflict = initialConflict.input.importedByChild.toMap()
        val initialConflictResult = RegionalLakeSpillwayFeedback().apply(initialConflict.input)
        assertEquals("existing conflict", initialConflictResult.conflict)
        assertEquals(mapOf(1 to 4.0), initialConflictResult.actualSpillwayImportsByChild)
        assertEquals(importedBeforeInitialConflict + (1 to 4.0), initialConflict.input.importedByChild)
    }

    @Test
    fun `multiple lakes preserve sorted partial mutations and conflict overwrite semantics`() {
        val insertedZThenA = linkedMapOf(1 to "z", 0 to "a")

        val successThenFailure = fixture(
            lakeByTerminal = insertedZThenA, accumulation = doubleArrayOf(2.0, 3.0, 0.0, 0.0),
            overflowVolumes = mapOf("a" to 2.0, "z" to 30.0), outletByLake = mapOf("a" to 2, "z" to 3)
        )
        val firstSpy = DrainageSpy()
        val firstResult = RegionalLakeSpillwayFeedback(firstSpy).apply(successThenFailure.input)
        assertTrue(firstResult.conflict!!.startsWith("Measured lake z spillway balance 3.0"))
        assertEquals(mapOf(2 to 2.0), successThenFailure.input.importedByChild)
        assertEquals(mapOf(2 to 2.0), firstResult.actualSpillwayImportsByChild)
        assertEquals(mapOf("a" to 2.0), successThenFailure.input.outflowByLake)
        assertEquals(mapOf("a" to 2), successThenFailure.input.outletChildByLake)
        assertEquals(setOf(0, 1), firstResult.spillwayLakeTerminalCells)
        assertEquals(0, firstSpy.inputs.size)

        val failureThenSuccess = fixture(
            lakeByTerminal = insertedZThenA, accumulation = doubleArrayOf(2.0, 3.0, 0.0, 0.0),
            overflowVolumes = mapOf("a" to 20.0, "z" to 3.0), outletByLake = mapOf("a" to 2, "z" to 3)
        )
        val secondResult = RegionalLakeSpillwayFeedback().apply(failureThenSuccess.input)
        assertTrue(secondResult.conflict!!.startsWith("Measured lake a spillway balance 2.0"))
        assertEquals(mapOf(3 to 3.0), failureThenSuccess.input.importedByChild)
        assertEquals(mapOf(3 to 3.0), secondResult.actualSpillwayImportsByChild)
        assertEquals(mapOf("z" to 3.0), failureThenSuccess.input.outflowByLake)
        assertEquals(setOf(0, 1), secondResult.spillwayLakeTerminalCells)

        val twoFailures = fixture(
            lakeByTerminal = insertedZThenA, accumulation = doubleArrayOf(2.0, 3.0, 0.0, 0.0),
            overflowVolumes = mapOf("a" to 20.0, "z" to 3.0), outletByLake = mapOf("a" to 2, "z" to 3),
            physicalSources = arrayOf(emptySet(), emptySet(), emptySet(), setOf(0))
        )
        val thirdResult = RegionalLakeSpillwayFeedback().apply(twoFailures.input)
        assertEquals("Lake z spillway outlet child 3 overlaps independently routed sources [0] with destination 3",
            thirdResult.conflict, "sorted a-then-z processing lets the later z ownership conflict replace a's balance conflict")
        assertTrue(twoFailures.input.importedByChild.isEmpty())
        assertTrue(twoFailures.input.outflowByLake.isEmpty())
        assertEquals(setOf(0, 1), thirdResult.spillwayLakeTerminalCells)

        val sharedOutlet = fixture(
            lakeByTerminal = insertedZThenA, accumulation = doubleArrayOf(2.0, 3.0, 0.0, 0.0),
            overflowVolumes = mapOf("a" to 2.0, "z" to 3.0), outletByLake = mapOf("a" to 2, "z" to 2),
            existingImports = mapOf(2 to 1.0, 3 to 11.0)
        )
        val sharedSpy = DrainageSpy()
        val sharedResult = RegionalLakeSpillwayFeedback(sharedSpy).apply(sharedOutlet.input)
        assertNull(sharedResult.conflict)
        assertEquals(mapOf(2 to 5.0), sharedResult.actualSpillwayImportsByChild)
        assertEquals(mapOf(2 to 6.0, 3 to 11.0), sharedOutlet.input.importedByChild)
        assertEquals(mapOf("a" to 2.0, "z" to 3.0), sharedOutlet.input.outflowByLake)
        assertEquals(mapOf("a" to 2, "z" to 2), sharedOutlet.input.outletChildByLake)
        assertEquals(1, sharedSpy.inputs.size)
        assertEquals(mapOf(2 to 6.0, 3 to 11.0), sharedSpy.inputs.single().importedByChild)
        assertSame(sharedSpy.results.single(), sharedResult.drainage)
    }

    @Test
    fun `spillway eligibility skips ineligible edges and includes accounting import in measured balance`() {
        val base = fixture()
        val ineligible = listOf(
            "missing" to base.input.copy(graph = base.input.graph.copy(edges = emptyList())),
            "ambiguous" to base.input.copy(graph = base.input.graph.copy(edges = base.input.graph.edges + base.input.graph.edges)),
            "unsupported-node" to base.input.copy(graph = graph(listOf(overflow("lake", "other:1", 4.0)))),
            "invalid-parent" to base.input.copy(graph = graph(listOf(overflow("lake", "cell:8", 4.0)))),
            "foreign-owner" to base.input.copy(
                graph = graph(listOf(overflow("lake", "cell:1", 4.0))),
                partition = base.input.partition.copy(
                    ownership = RegionOwnership(4, listOf(base.input.region, RegionId(1, 0), base.input.region,
                        base.input.region), emptyList())
                )
            ),
            "invalid-mapping" to base.input.copy(
                graph = graph(listOf(overflow("lake", "cell:1", 4.0))),
                parentToChild = intArrayOf(0, 99, 2, 3)
            )
        )
        ineligible.forEach { (name, input) ->
            val spy = DrainageSpy()
            val result = RegionalLakeSpillwayFeedback(spy).apply(input)
            assertNull(result.conflict, name)
            assertTrue(result.spillwayLakeTerminalCells.isEmpty(), name)
            assertTrue(result.actualSpillwayImportsByChild.isEmpty(), name)
            assertTrue(input.outflowByLake.isEmpty(), name)
            assertEquals(0, spy.inputs.size, name)
        }

        val accounting = fixture(
            accumulation = doubleArrayOf(2.0, 0.0, 0.0, 0.0), overflowVolumes = mapOf("lake" to 4.0),
            lakeTransfers = listOf(LakeAccountingTransfer("accounting", "lake", RegionId(1, 0), RegionId(0, 0), 2.0))
        )
        val accountingResult = RegionalLakeSpillwayFeedback().apply(accounting.input)
        assertNull(accountingResult.conflict)
        assertEquals(mapOf(1 to 4.0), accountingResult.actualSpillwayImportsByChild)
    }

    private fun assertFailedLakeUnmutated(fixture: Fixture, result: RegionalLakeSpillwayFeedbackResult) {
        assertEquals(setOf(0), result.spillwayLakeTerminalCells)
        assertTrue(result.actualSpillwayImportsByChild.isEmpty())
        assertEquals(emptyMap<Int, Double>(), fixture.input.importedByChild)
        assertTrue(fixture.input.outflowByLake.isEmpty())
        assertTrue(fixture.input.outletChildByLake.isEmpty())
    }

    private fun fixture(
        lakeByTerminal: LinkedHashMap<Int, String> = linkedMapOf(0 to "lake"),
        accumulation: DoubleArray = doubleArrayOf(4.0, 0.0, 0.0, 0.0),
        overflowVolumes: Map<String, Double> = lakeByTerminal.values.distinct().associateWith { 4.0 },
        outletByLake: Map<String, Int> = lakeByTerminal.values.distinct().associateWith { 1 },
        status: String = "PASS",
        initialConflict: String? = null,
        physicalSources: Array<out Set<Int>> = Array(4) { emptySet() },
        expectedTerminalByAnchor: Map<Int, Int> = (0..3).associateWith { it },
        existingImports: Map<Int, Double> = emptyMap(),
        existingOutflows: Map<String, Double> = emptyMap(),
        existingOutlets: Map<String, Int> = emptyMap(),
        lakeTransfers: List<LakeAccountingTransfer> = emptyList()
    ): Fixture {
        val region = RegionId(0, 0)
        val ownership = RegionOwnership(4, List(4) { region }, emptyList())
        val partition = RegionalPartitionResult(
            1L, ownership, emptyList(), lakeTransfers, emptyList(), emptyMap(), 0.0, "spillway-fixture"
        )
        val outlets = lakeByTerminal.values.distinct().associateWith { outletByLake.getValue(it) }
        val edges = overflowVolumes.map { (lakeId, volume) -> overflow(lakeId, "cell:${outlets.getValue(lakeId)}", volume) }
        val graph = graph(edges)
        val drainage = RegionalDrainageResult(
            status, IntArray(4) { -1 }, DoubleArray(4), accumulation.copyOf(), lakeByTerminal.keys + outlets.values,
            emptySet(), 0.0, DoubleArray(4), 0.0
        )
        val input = RegionalLakeSpillwayFeedbackInput(
            graph = graph,
            partition = partition,
            region = region,
            parentToChild = IntArray(4) { it },
            physicalInventory = emptyList(),
            lakeIdByTerminalChild = lakeByTerminal,
            expectedTerminalByChild = IntArray(4) { it },
            expectedTerminalByAnchor = expectedTerminalByAnchor,
            physicalSourceParentsByChild = physicalSources,
            terminals = linkedSetOf(0, 1, 2, 3),
            fixedDownstream = emptyMap(),
            importedByChild = existingImports.toMutableMap(),
            zoneAnchorByChild = IntArray(4) { it },
            width = 4,
            height = 1,
            originalElevationM = DoubleArray(4),
            localRunoffM3PerYear = DoubleArray(4),
            config = RegionalTerrainConfig(),
            initialDrainage = drainage,
            initialConflict = initialConflict,
            outflowByLake = existingOutflows.toMutableMap(),
            outletChildByLake = existingOutlets.toMutableMap()
        )
        return Fixture(input)
    }

    private fun overflow(lakeId: String, destination: String, volume: Double) = EffectiveFlowEdge(
        "overflow:$lakeId", "lake-node:$lakeId", destination, volume, "LAKE_OVERFLOW", provenance = "test"
    )

    private fun graph(edges: List<EffectiveFlowEdge>) = EffectiveHydrologyGraphV1(
        emptyList(), edges, emptyList(), emptyList(), emptySet()
    )

    private data class Fixture(val input: RegionalLakeSpillwayFeedbackInput)

    private class DrainageSpy : RegionalLakeFeedbackDrainageResolver {
        val inputs = mutableListOf<RegionalLakeSpillwayFeedbackInput>()
        val results = mutableListOf<RegionalDrainageResult>()

        override fun resolve(input: RegionalLakeSpillwayFeedbackInput): RegionalDrainageResult {
            inputs += input.copy(importedByChild = input.importedByChild.toMutableMap())
            val result = ProductionRegionalLakeFeedbackDrainageResolver.resolve(input)
            results += result
            return result
        }
    }
}
