package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegionalDrainageRepairCoordinatorTest {
    @Test
    fun `repair entry requires valid downstream and a typed connector but still reconciles destinations`() {
        val noConnectors = fixture(sourceCount = 1, includeTypedConnector = false)
        val noConnectorCalls = mutableListOf<Int>()
        val noConnectorResult = RegionalDrainageRepairCoordinator(
            noConnectors.input, noConnectors.workspace,
            hooks(routeAttempts = noConnectorCalls)
        ).repair(noConnectors.drainage, emptyMap())
        assertTrue(noConnectorCalls.isEmpty())
        assertEquals(2, noConnectors.workspace.expectedTerminalByChild[2])
        assertEquals("PASS", noConnectorResult.drainage.status)

        val invalid = fixture(sourceCount = 1, invalidDownstream = true)
        val invalidCalls = mutableListOf<Int>()
        RegionalDrainageRepairCoordinator(invalid.input, invalid.workspace, hooks(routeAttempts = invalidCalls))
            .repair(invalid.drainage, emptyMap())
        assertTrue(invalidCalls.isEmpty())
        assertEquals(0, invalid.workspace.expectedTerminalByChild[2])
    }

    @Test
    fun `repair converges after transferring the mismatched source to its expected terminal`() {
        val fixture = fixture(sourceCount = 1)
        val attempts = mutableListOf<Int>()
        val selected = mutableListOf<Int>()
        val hooks = hooks(attempts, selected) { _, _ -> fixture.drainage }

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, hooks)
            .repair(fixture.drainage, emptyMap())

        assertEquals(listOf(1), attempts)
        assertEquals(listOf(1), selected)
        assertEquals(0.0, fixture.workspace.localRunoff[1])
        assertEquals(10.0, fixture.workspace.localRunoff[0])
        assertTrue(fixture.workspace.physicalSourceParentsByChild[1].isEmpty())
        assertEquals(setOf(1), fixture.workspace.physicalSourceParentsByChild[0])
        assertEquals(1, fixture.workspace.expectedTerminalByChild[1])
        assertEquals(1, fixture.workspace.zoneAnchorByChild[1])
        assertEquals(2, fixture.workspace.typedAdaptiveConnectorRoutes.size)
        assertEquals("PASS", result.drainage.status)
        assertNull(result.diagnostic)
    }

    @Test
    fun `repair skips a source with no compatible physical source parents`() {
        val fixture = fixture(sourceCount = 1)
        fixture.workspace.expectedTerminalByAnchor[1] = 1
        val attempts = mutableListOf<Int>()
        val runoffBefore = fixture.workspace.localRunoff.copyOf()
        val parentsBefore = fixture.workspace.physicalSourceParentsByChild.map { it.toSet() }

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, hooks(attempts))
            .repair(fixture.drainage, emptyMap())

        assertTrue(attempts.isEmpty())
        assertEquals(runoffBefore.toList(), fixture.workspace.localRunoff.toList())
        assertEquals(parentsBefore, fixture.workspace.physicalSourceParentsByChild.map { it.toSet() })
        assertEquals(2, fixture.workspace.expectedTerminalByChild[2])
        assertEquals("PASS", result.drainage.status)
    }

    @Test
    fun `repair skips an expected destination that is not an active terminal`() {
        val fixture = fixture(sourceCount = 1)
        fixture.workspace.expectedTerminalByAnchor[1] = 2
        val attempts = mutableListOf<Int>()
        val runoffBefore = fixture.workspace.localRunoff.copyOf()

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, hooks(attempts))
            .repair(fixture.drainage, emptyMap())

        assertTrue(attempts.isEmpty())
        assertEquals(runoffBefore.toList(), fixture.workspace.localRunoff.toList())
        assertEquals(setOf(0), fixture.workspace.terminals)
        assertEquals(2, fixture.workspace.expectedTerminalByChild[2])
        assertEquals("PASS", result.drainage.status)
    }

    @Test
    fun `repair skips transferable physical volume at the existing minimum`() {
        val fixture = fixture(sourceCount = 1)
        fixture.input.physicalTermsByChildParent[1][1] = doubleArrayOf(1.0, 0.0)
        val attempts = mutableListOf<Int>()
        val runoffBefore = fixture.workspace.localRunoff.copyOf()
        val parentsBefore = fixture.workspace.physicalSourceParentsByChild.map { it.toSet() }

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, hooks(attempts))
            .repair(fixture.drainage, emptyMap())

        assertTrue(attempts.isEmpty())
        assertEquals(runoffBefore.toList(), fixture.workspace.localRunoff.toList())
        assertEquals(parentsBefore, fixture.workspace.physicalSourceParentsByChild.map { it.toSet() })
        assertEquals(2, fixture.workspace.expectedTerminalByChild[2])
        assertEquals("PASS", result.drainage.status)
    }

    @Test
    fun `repair skips transfer volume above available source runoff tolerance`() {
        val fixture = fixture(sourceCount = 1)
        fixture.input.physicalTermsByChildParent[1][1] = doubleArrayOf(12.0, 0.0)
        val attempts = mutableListOf<Int>()
        val runoffBefore = fixture.workspace.localRunoff.copyOf()
        val parentsBefore = fixture.workspace.physicalSourceParentsByChild.map { it.toSet() }

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, hooks(attempts))
            .repair(fixture.drainage, emptyMap())

        assertTrue(attempts.isEmpty())
        assertEquals(runoffBefore.toList(), fixture.workspace.localRunoff.toList())
        assertEquals(parentsBefore, fixture.workspace.physicalSourceParentsByChild.map { it.toSet() })
        assertEquals(2, fixture.workspace.expectedTerminalByChild[2])
        assertEquals("PASS", result.drainage.status)
    }

    @Test
    fun `failed route construction publishes diagnostic without applying its transfer`() {
        val fixture = fixture(sourceCount = 1)
        val attempts = mutableListOf<Int>()
        val selected = mutableListOf<Int>()
        val testHooks = RegionalDrainageRepairTestHooks(
            routeBuilder = { source, _, _, _, _, attempt ->
                attempts += attempt
                selected += source
                null
            },
            routeFailureDiagnostic = "No bounded fine route in controlled fixture"
        )

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, testHooks)
            .repair(fixture.drainage, emptyMap())

        assertEquals(listOf(1), attempts)
        assertEquals(listOf(1), selected)
        assertEquals(10.0, fixture.workspace.localRunoff[1])
        assertEquals(0.0, fixture.workspace.localRunoff[0])
        assertEquals(setOf(1), fixture.workspace.physicalSourceParentsByChild[1])
        assertTrue(fixture.workspace.physicalSourceParentsByChild[0].isEmpty())
        assertEquals("No bounded fine route in controlled fixture", result.diagnostic)
        assertEquals("PASS", result.drainage.status)
    }

    @Test
    fun `fine route that does not reach its target stops before transferring its source`() {
        val fixture = fixture(sourceCount = 1)
        val attempts = mutableListOf<Int>()
        var drainageCalls = 0
        val invalidRoute = connectorRoute("repair:1:0", target = 0, finalX = 375.0)
        val testHooks = RegionalDrainageRepairTestHooks(
            routeBuilder = { _, _, _, _, _, attempt -> attempts += attempt; invalidRoute },
            drainageResolver = { _, _ -> drainageCalls++; fixture.drainage }
        )

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, testHooks)
            .repair(fixture.drainage, emptyMap())

        assertEquals(listOf(1), attempts)
        assertEquals(0, drainageCalls)
        assertEquals(10.0, fixture.workspace.localRunoff[1])
        assertEquals(0.0, fixture.workspace.localRunoff[0])
        assertEquals(setOf(1), fixture.workspace.physicalSourceParentsByChild[1])
        assertTrue(fixture.workspace.physicalSourceParentsByChild[0].isEmpty())
        assertEquals(1, fixture.workspace.typedAdaptiveConnectorRoutes.size)
        assertTrue(result.diagnostic.orEmpty().contains("does not transition into outlet child=0"))
        assertEquals("PASS", result.drainage.status)
    }

    @Test
    fun `failed drainage after a successful transfer preserves historical partial mutation`() {
        val fixture = fixture(sourceCount = 1)
        val attempts = mutableListOf<Int>()
        val failedDrainage = fixture.drainage.copy(
            status = "UNSATISFIED_CONSTRAINTS",
            downstream = IntArray(fixture.workspace.localRunoff.size) { -2 },
            message = "controlled drainage failure"
        )
        val testHooks = hooks(attempts, drainageResult = { _, _ -> failedDrainage })

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, testHooks)
            .repair(fixture.drainage, emptyMap())

        assertEquals(listOf(1), attempts)
        assertEquals(0.0, fixture.workspace.localRunoff[1])
        assertEquals(10.0, fixture.workspace.localRunoff[0])
        assertTrue(fixture.workspace.physicalSourceParentsByChild[1].isEmpty())
        assertEquals(setOf(1), fixture.workspace.physicalSourceParentsByChild[0])
        assertEquals(2, fixture.workspace.typedAdaptiveConnectorRoutes.size)
        assertEquals("UNSATISFIED_CONSTRAINTS", result.drainage.status)
        assertNull(result.diagnostic)
    }

    @Test
    fun `repair loop makes exactly sixteen attempts and never starts a seventeenth`() {
        val fixture = fixture(sourceCount = 17)
        val attempts = mutableListOf<Int>()
        val selected = mutableListOf<Int>()
        val hooks = hooks(attempts, selected) { _, _ -> fixture.drainage }

        val result = RegionalDrainageRepairCoordinator(fixture.input, fixture.workspace, hooks)
            .repair(fixture.drainage, emptyMap())

        assertEquals((1..16).toList(), attempts)
        assertEquals((1..16).toList(), selected)
        assertEquals(10.0, fixture.workspace.localRunoff[17])
        assertEquals(setOf(17), fixture.workspace.physicalSourceParentsByChild[17])
        assertEquals(160.0, fixture.workspace.localRunoff[0])
        assertEquals(17, fixture.workspace.typedAdaptiveConnectorRoutes.size)
        assertEquals("PASS", result.drainage.status)
        assertNull(result.diagnostic)
    }

    private data class Fixture(
        val input: RegionalRoutingInput,
        val workspace: RegionalRoutingWorkspace,
        val drainage: RegionalDrainageResult
    )

    private fun fixture(
        sourceCount: Int,
        includeTypedConnector: Boolean = true,
        invalidDownstream: Boolean = false
    ): Fixture {
        val count = sourceCount + 2
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, count * 250.0, 250.0)
        val ownership = RegionOwnership(count, List(count) { bounds.id }, listOf(bounds))
        val parentToChild = IntArray(count) { it }
        val parentTerms = Array(count) { linkedMapOf<Int, DoubleArray>() }
        val sourceParents = Array(count) { linkedSetOf<Int>() }
        val runoff = DoubleArray(count)
        for (cell in 1..sourceCount) {
            sourceParents[cell] += cell
            parentTerms[cell][cell] = doubleArrayOf(10.0, 0.0)
            runoff[cell] = 10.0
        }
        val workspace = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(
                IntArray(count), IntArray(count), (0 until count).associateWith { 0 }.toMutableMap(), linkedSetOf(0)
            ),
            RegionalRoutingSourceState(runoff, sourceParents, linkedMapOf(), linkedMapOf()),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        )
        if (includeTypedConnector) workspace.typedAdaptiveConnectorRoutes += seedConnector()
        val input = RegionalRoutingInput(
            bounds = bounds,
            width = count,
            height = 1,
            cellSizeM = 250,
            parentSize = count,
            parentSpacingM = 250.0,
            parentToChild = parentToChild,
            parentCellByAnchor = parentToChild.copyOf(),
            parentReceiver = IntArray(count) { -1 },
            ownership = ownership,
            landMask = Array(count) { BooleanArray(count) { true } },
            originalElevationM = DoubleArray(count),
            conditioningReferenceElevationM = DoubleArray(count),
            precipitationM3PerYear = DoubleArray(count),
            lossesM3PerYear = DoubleArray(count),
            physicalTermsByChildParent = parentTerms,
            spatialPorts = emptyList(),
            sharedBoundaryElevationByCrossing = emptyMap(),
            maxConditioningM = 100.0,
            riverThresholdM3PerYear = 18_000_000.0,
            sampleTerrainM = { _, _ -> 0.0 }
        )
        val downstream = IntArray(count) { -1 }
        if (invalidDownstream) downstream[count - 1] = -2
        val drainage = RegionalDrainageResult(
            if (invalidDownstream) "UNSATISFIED_CONSTRAINTS" else "PASS",
            downstream, DoubleArray(count), DoubleArray(count), setOf(0), emptySet(), 0.0,
            DoubleArray(count), 0.0
        )
        return Fixture(input, workspace, drainage)
    }

    private fun hooks(
        routeAttempts: MutableList<Int>,
        selectedSources: MutableList<Int> = mutableListOf(),
        drainageResult: ((Int, Map<Int, Int>) -> RegionalDrainageResult)? = null
    ) = RegionalDrainageRepairTestHooks(
        routeBuilder = { source, _, target, _, volume, attempt ->
            routeAttempts += attempt
            selectedSources += source
            connectorRoute("repair:$source:$target", target, volume)
        },
        drainageResolver = drainageResult
    )

    private fun connectorRoute(
        crossingId: String,
        target: Int,
        volume: Double = 1.0,
        finalX: Double = (target + .5) * 250.0
    ) = TypedAdaptiveConnectorRoute(
        crossingId, finalX, 125.0, target, volume, 0.0, 0.0,
        listOf(AdaptiveConnectorVertex(RefinedCellId(target, 4, 0), finalX, 125.0, 0.0, 0.0))
    )

    private fun seedConnector() = connectorRoute("transit-seed", target = 1)
}
