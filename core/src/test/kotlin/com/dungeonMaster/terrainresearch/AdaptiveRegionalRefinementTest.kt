package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.AdaptiveRegionalRefinement
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AdaptiveRegionalRefinementTest {
    @Test fun `fine overlay conserves source budgets and keeps connector identities independent`() {
        val sources = listOf(
            RefinedPhysicalSource(22496, 100.0, 20.0, 80.0, "child-4", 0),
            RefinedPhysicalSource(22497, 60.0, 10.0, 50.0, "child-6", 3)
        )
        val connectors = listOf(
            TypedPhysicalConnector("crossing:transit", RefinedCellId(128, 2, 9), 1093.75, 1156.25, 1000.0, "imported-port", "child-2"),
            TypedPhysicalConnector("crossing:local", RefinedCellId(128, 2, 13), 1093.75, 1218.75, 80.0, "parent-22496", "child-4")
        )
        val patch = AdaptiveRegionalRefinement.refine(
            AdaptiveRegionalRefinement.RefinedPatchGrid(128, 4, 4, 2, 250.0, 30.0),
            AdaptiveRegionalRefinement.RefinedPatchBudget(160.0, 30.0), sources, connectors)
        val reversed = AdaptiveRegionalRefinement.refine(
            AdaptiveRegionalRefinement.RefinedPatchGrid(128, 4, 4, 2, 250.0, 30.0),
            AdaptiveRegionalRefinement.RefinedPatchBudget(160.0, 30.0), sources.reversed(), connectors.reversed())
        assertEquals(patch, reversed)
        assertEquals(16, patch.nodes.size)
        assertEquals(160.0, patch.nodes.sumOf { it.precipitationM3PerYear }, 1e-9)
        assertEquals(30.0, patch.nodes.sumOf { it.lossesM3PerYear }, 1e-9)
        assertEquals(130.0, patch.nodes.sumOf { it.runoffM3PerYear }, 1e-9)
        assertEquals(2, patch.connectors.map { it.crossingId }.distinct().size)
        val sourceFlows = patch.nodes.flatMap { it.sourceContributions }.groupBy { it.parentCell }
        assertEquals(80.0, sourceFlows.getValue(22496).sumOf { it.runoffM3PerYear }, 1e-9)
        assertEquals(50.0, sourceFlows.getValue(22497).sumOf { it.runoffM3PerYear }, 1e-9)
        assertEquals(setOf("child-4"), sourceFlows.getValue(22496).map { it.destinationId }.toSet())
        assertEquals(setOf("child-6"), sourceFlows.getValue(22497).map { it.destinationId }.toSet())
        val outlets = mapOf("child-2" to RefinedCellId(128, 2, 8), "child-4" to RefinedCellId(128, 2, 15),
            "child-6" to RefinedCellId(128, 2, 1))
        val flows = AdaptiveRegionalRefinement.route(patch, outlets)
        val transit = flows.single { it.flowId == "port:crossing:transit" }
        assertTrue(transit.importedTransit)
        assertEquals("child-2", transit.destinationId)
        assertEquals("child-4", flows.first { it.flowId.startsWith("source:22496:") }.destinationId)
        assertTrue(flows.all { it.path.zipWithNext().all { (a, b) ->
            AdaptiveRegionalRefinement.adjacent(patch.nodes.single { n -> n.id == a }, patch.nodes.single { n -> n.id == b })
        } })
        val blockedEdge = transit.path.zipWithNext().first()
        val blocked = assertThrows(IllegalArgumentException::class.java) {
            AdaptiveRegionalRefinement.route(patch, outlets, setOf(blockedEdge))
        }
        assertTrue(blocked.message.orEmpty().contains("incompatible physical flow path"))
    }

    @Test fun `invalid coarse source budget is rejected instead of duplicated`() {
        assertThrows(IllegalArgumentException::class.java) {
            AdaptiveRegionalRefinement.refine(
                AdaptiveRegionalRefinement.RefinedPatchGrid(1, 0, 0, 1, 250.0, 1.0),
                AdaptiveRegionalRefinement.RefinedPatchBudget(10.0, 2.0),
                listOf(RefinedPhysicalSource(5, 11.0, 2.0, 9.0, "outlet", 0)))
        }
    }

    @Test fun `shared crossing elevation is symmetric and bounded across build order`() {
        val forward = SharedBoundaryElevationResolver.resolve("crossing-7", 100.0, 200.0, 180.0, 150.0, 100.0)
        val reverse = SharedBoundaryElevationResolver.resolve("crossing-7", 100.0, 200.0, 180.0, 150.0, 100.0)
        assertEquals(forward, reverse)
        assertEquals(150.0, forward.sharedConditionedM)
        assertEquals(0.0, forward.discontinuityM)
        assertTrue(forward.isDownhill)
        assertTrue(forward.withinConditioningLimit)
        assertTrue(forward.isCompatible)
        val overLimit = SharedBoundaryElevationResolver.resolve("crossing-8", 0.0, 0.0, 400.0, 150.0, 100.0)
        assertFalse(overLimit.withinConditioningLimit)
        val independentlyConditioned = SharedBoundaryElevation("crossing-9", 0.0, 0.0,
            120.0, 110.0, 130.0, 125.0, 127.5, 100.0)
        assertFalse(independentlyConditioned.profilesCompatible)
        assertFalse(independentlyConditioned.isCompatible)
    }

    @Test fun `coarse to fine and fine to coarse transitions use physical adjacency`() {
        val patch = AdaptiveRegionalRefinement.refine(
            AdaptiveRegionalRefinement.RefinedPatchGrid(10, 0, 0, 1, 250.0, 100.0),
            AdaptiveRegionalRefinement.RefinedPatchBudget(0.0, 0.0), emptyList())
        val coarse = AdaptiveRegionalRefinement.coarseNode(11, 250.0, 125.0, 250.0, 99.0)
        val transitions = AdaptiveRegionalRefinement.transitions(patch.nodes + coarse)
        assertTrue(transitions.isNotEmpty())
        assertTrue(transitions.all { (a, b) ->
            kotlin.math.abs(a.level - b.level) == 1 &&
                AdaptiveRegionalRefinement.adjacent(
                    (patch.nodes + coarse).single { it.id == a },
                    (patch.nodes + coarse).single { it.id == b }
                )
        })
    }

    @Test fun `ledger reconstructs conservation without adding both transfer representations`() {
        val ledger = AdaptiveRegionalLedger(
            localPrecipitationM3PerYear = 150.0,
            localPhysicalLossesM3PerYear = 50.0,
            netLocalRunoffM3PerYear = 100.0,
            ownershipInflowM3PerYear = 25.0,
            ownershipOutflowM3PerYear = 80.0,
            spatialCrossingInflowM3PerYear = 40.0,
            spatialCrossingOutflowM3PerYear = 95.0,
            intermediateTransitInflowM3PerYear = 15.0,
            intermediateTransitOutflowM3PerYear = 15.0,
            oceanDischargeM3PerYear = 45.0,
            worldBoundaryDischargeM3PerYear = 0.0,
            otherTerminalDischargeM3PerYear = 0.0
        )
        assertEquals(0.0, ledger.reconstructResidual(RegionalTransferAccounting.OWNERSHIP), 1e-9)
        assertEquals(0.0, ledger.reconstructResidual(RegionalTransferAccounting.SPATIAL), 1e-9)
        assertThrows(IllegalArgumentException::class.java) {
            ledger.copy(netLocalRunoffM3PerYear = 101.0)
        }
    }

    @Test fun `stitched three region graph conserves transit and terminal discharge`() {
        fun region(runoff: Double, incoming: Double, outgoing: Double,
                   ocean: Double = 0.0, worldBoundary: Double = 0.0, other: Double = 0.0) =
            AdaptiveRegionalLedger(
                localPrecipitationM3PerYear = runoff,
                localPhysicalLossesM3PerYear = 0.0,
                netLocalRunoffM3PerYear = runoff,
                ownershipInflowM3PerYear = 0.0,
                ownershipOutflowM3PerYear = 0.0,
                spatialCrossingInflowM3PerYear = incoming,
                spatialCrossingOutflowM3PerYear = outgoing,
                intermediateTransitInflowM3PerYear = 0.0,
                intermediateTransitOutflowM3PerYear = 0.0,
                oceanDischargeM3PerYear = ocean,
                worldBoundaryDischargeM3PerYear = worldBoundary,
                otherTerminalDischargeM3PerYear = other
            )
        val upstream = region(runoff = 10.0, incoming = 0.0, outgoing = 10.0)
        val transit = region(runoff = 5.0, incoming = 10.0, outgoing = 15.0)
        val terminal = region(runoff = 0.0, incoming = 15.0, outgoing = 0.0,
            ocean = 7.0, worldBoundary = 5.0, other = 3.0)
        val graph = listOf(upstream, transit, terminal)
        assertTrue(graph.all { kotlin.math.abs(it.reconstructResidual(RegionalTransferAccounting.SPATIAL)) <= 1e-9 })
        assertEquals(0.0, graph.sumOf { it.reconstructResidual(RegionalTransferAccounting.SPATIAL) }, 1e-9)
        assertEquals(15.0, terminal.oceanDischargeM3PerYear + terminal.worldBoundaryDischargeM3PerYear +
            terminal.otherTerminalDischargeM3PerYear, 1e-9)
    }

    @Test fun `dry zero flow cells adopt resolved outlet without moving active sources`() {
        val reconciled = AdaptiveRegionalRefinement.reconcileDryCellDestinations(
            authoritativeTerminalByCell = intArrayOf(4, 4, 2, 4),
            resolvedTerminalByCell = intArrayOf(2, 2, 2, 2),
            localRunoffM3PerYear = doubleArrayOf(0.0, 0.0, 0.0, 3.0),
            importedFlowM3PerYear = mapOf(3 to 4.0),
            accumulatedFlowM3PerYear = doubleArrayOf(0.0, 2.0, 9.0, 3.0),
            physicalSourceCells = setOf(1),
            protectedCells = setOf(2)
        )
        assertArrayEquals(intArrayOf(2, 4, 2, 4), reconciled)
    }

    @Test fun `typed transit outlet is aligned only when its coarse footprint has no local source`() {
        val route = TypedAdaptiveConnectorRoute("crossing:transit", 0.0, 0.0, 2, 100.0,
            10.0, 10.0, listOf(AdaptiveConnectorVertex(RefinedCellId(2, 2, 0), 10.0, 10.0, 9.0, 9.0)))
        val separated = AdaptiveRegionalRefinement.alignTypedTransitTerminals(
            intArrayOf(4, 4, 4), intArrayOf(9, 9, 9), doubleArrayOf(0.0, 0.0, 0.0),
            mapOf(2 to 100.0), emptySet(), listOf(route))
        assertArrayEquals(intArrayOf(4, 4, 2), separated.first)
        assertArrayEquals(intArrayOf(9, 9, 2), separated.second)

        val collocated = AdaptiveRegionalRefinement.alignTypedTransitTerminals(
            intArrayOf(4, 4, 4), intArrayOf(9, 9, 9), doubleArrayOf(0.0, 0.0, 50.0),
            mapOf(2 to 100.0), setOf(2), listOf(route))
        assertArrayEquals(intArrayOf(4, 4, 4), collocated.first)
        assertArrayEquals(intArrayOf(9, 9, 9), collocated.second)
    }

    @Test fun `fine route conditioning stays bounded and rejects an impossible coarse exit`() {
        val source = RefinedPhysicalSource(42, 100.0, 20.0, 80.0, "outlet", 0)
        val patch = AdaptiveRegionalRefinement.refine(
            AdaptiveRegionalRefinement.RefinedPatchGrid(1, 0, 0, 1, 250.0, 10.0),
            AdaptiveRegionalRefinement.RefinedPatchBudget(100.0, 20.0), listOf(source))
        val flows = AdaptiveRegionalRefinement.route(patch,
            mapOf("outlet" to RefinedCellId(1, 1, 1))).map {
            it.copy(coarseTransitionChildCell = 7)
        }
        val bounded = AdaptiveRegionalRefinement.conditionRoutes(patch, flows, mapOf(7 to 0.0), 100.0)
        assertNotNull(bounded)
        assertTrue(flows.flatMap { it.path.zipWithNext() }.all { (from, to) ->
            bounded!!.nodes.single { it.id == from }.conditionedElevationM >=
                bounded.nodes.single { it.id == to }.conditionedElevationM + .009
        })
        assertNull(AdaptiveRegionalRefinement.conditionRoutes(patch, flows, mapOf(7 to 200.0), 100.0))
    }

    @Test fun `typed transit connector follows a local fine grid and preserves its crossing ID`() {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 500.0, 250.0)
        val fineSize = 8 * 4
        val route = AdaptiveRegionalRefinement.routeTypedConnector(
            AdaptiveRegionalRefinement.TypedConnectorCrossing("raster:test#crossing:0", 0.0, 125.0, 0.0),
            AdaptiveRegionalRefinement.TypedConnectorTarget(1, 0.0, 1234.5),
            AdaptiveRegionalRefinement.TypedConnectorFineGrid(bounds, 2, 1, 250,
                DoubleArray(fineSize), BooleanArray(fineSize) { true }),
            AdaptiveRegionalRefinement.TypedConnectorConditioning(maxConditioningM = 100.0)
        )
        assertNotNull(route)
        assertEquals("raster:test#crossing:0", route!!.crossingId)
        assertEquals(1234.5, route.volumeM3PerYear, 0.0)
        assertEquals(1, route.terminalChildCell)
        assertTrue(route.vertices.isNotEmpty())
        assertEquals(route.vertices.size, route.vertices.map { it.id }.distinct().size)
        assertTrue(route.vertices.all { it.conditionedElevationM - it.originalElevationM <= 100.0 })
        val startDistance = kotlin.math.hypot(route.vertices.first().xM - route.crossingX_M,
            route.vertices.first().yM - route.crossingY_M)
        assertTrue(startDistance <= kotlin.math.sqrt(2.0) * 250.0 / 8.0 + 1e-9)
        val shared = AdaptiveRegionalRefinement.routeTypedConnector(
            AdaptiveRegionalRefinement.TypedConnectorCrossing("shared", 0.0, 125.0, 0.0),
            AdaptiveRegionalRefinement.TypedConnectorTarget(1, 0.0, 1.0),
            AdaptiveRegionalRefinement.TypedConnectorFineGrid(bounds, 2, 1, 250,
                DoubleArray(fineSize), BooleanArray(fineSize) { true }),
            AdaptiveRegionalRefinement.TypedConnectorConditioning(
                maxConditioningM = 100.0, sharedCrossingElevationM = 10.0)
        )
        assertNotNull(shared)
        assertEquals(10.0, shared!!.crossingConditionedElevationM, 0.0)
        assertTrue(shared.vertices.zipWithNext().all { (a, b) -> a.conditionedElevationM > b.conditionedElevationM })
        assertTrue(shared.crossingConditionedElevationM > shared.vertices.first().conditionedElevationM)
        val connectorBlocked = buildSet {
            // Block every fine-grid edge crossing the coarse-cell seam. The router may still
            // take any legal detour within either footprint, but cannot enter the outlet cell.
            for (y in 0 until 4) for (dy in -1..1) {
                val nextY = y + dy
                if (nextY !in 0 until 4) continue
                val left = y * 8 + 3
                val right = nextY * 8 + 4
                add(left to right); add(right to left)
            }
        }
        assertNull(AdaptiveRegionalRefinement.routeTypedConnector(
            AdaptiveRegionalRefinement.TypedConnectorCrossing("blocked", 0.0, 125.0, 0.0),
            AdaptiveRegionalRefinement.TypedConnectorTarget(1, 0.0, 1.0),
            AdaptiveRegionalRefinement.TypedConnectorFineGrid(bounds, 2, 1, 250,
                DoubleArray(fineSize), BooleanArray(fineSize) { true }),
            AdaptiveRegionalRefinement.TypedConnectorConditioning(
                incompatibleTransitions = connectorBlocked, maxConditioningM = 100.0)
        ))
    }
}
