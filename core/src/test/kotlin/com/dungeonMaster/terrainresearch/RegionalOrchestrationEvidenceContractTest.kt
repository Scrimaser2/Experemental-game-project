package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import com.dungeonMaster.generation.*
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Direct boundary-conditioning, flow-evidence, source-budget and diagnostic fixtures. */
class RegionalOrchestrationEvidenceContractTest {
    private fun ownership(size: Int): RegionOwnership =
        RegionOwnership(size, List(size * size) { RegionId(0, 0) },
            listOf(OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, size * 500.0, size * 500.0)))

    private fun partition(regionOwnership: RegionOwnership) = RegionalPartitionResult(
        seed = 0L, ownership = regionOwnership, physicalTransfers = emptyList(), lakeTransfers = emptyList(),
        ledgers = emptyList(), lakeRegionResidualsM3 = emptyMap(), partitionMillis = 0.0, canonicalHash = ""
    )

    private fun transfer(id: String, from: Int, to: Int, fromRegion: RegionId, toRegion: RegionId) =
        PhysicalBoundaryTransfer(id, from, to, fromRegion, toRegion, 3.0, 0.0, 0.0)

    @Test
    fun `parent child ownership maps anchors sources transfers and lake cells deterministically`() {
        val region = RegionId(0, 0)
        val regionOwnership = ownership(3)
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(), sources = emptyList(), losses = emptyList(),
            terminals = emptySet(), floodedLakeByCell = mapOf(4 to "lake-node:lake-A")
        )
        val incoming = transfer("in", 5, 1, RegionId(1, 0), region)
        val outgoing = transfer("out", 0, 1, region, RegionId(1, 0))
        val input = RegionalParentChildOwnershipInput(
            partition(regionOwnership), graph,
            OwnedRegionBounds(region, 0.0, 0.0, 1_000.0, 1_000.0),
            width = 4, height = 4, cellSizeM = 250, parentSpacingM = 500.0,
            outgoingTransfers = listOf(outgoing), incomingTransfers = listOf(incoming),
            portChildByTransferId = mapOf("out" to 9, "in" to 7)
        )

        val prepared = RegionalParentChildOwnershipPreparation.prepare(input)

        assertEquals(listOf(0, 2, 3, 8, 10, 11, 12, 14, 15), prepared.parentToChild.toList())
        assertEquals((0..8).toList(), prepared.regionParentCells)
        assertEquals(0, prepared.zoneAnchorByChild[9])
        assertEquals(2, prepared.zoneAnchorByChild[7])
        assertEquals(10, prepared.zoneAnchorByChild[10])
        assertEquals(4, prepared.parentCellByAnchor[10])
        assertEquals((0 until 16).toSet(), prepared.childCellsByAnchor.values.flatten().toSet())
        assertTrue(prepared.childCellsByAnchor.keys.all { it in 0 until 16 })
        assertTrue(prepared.zoneAnchorByChild.all { it in 0 until 16 })
        assertTrue(prepared.childCellsByAnchor.keys.all { prepared.parentCellByAnchor[it] >= 0 })
    }

    private fun routingResult(
        count: Int,
        zoneAnchors: IntArray = IntArray(count),
        expectedChild: IntArray = IntArray(count),
        expectedAnchor: MutableMap<Int, Int> = linkedMapOf(),
        terminals: MutableSet<Int> = linkedSetOf(),
        localRunoff: DoubleArray = DoubleArray(count),
        physicalSources: Array<LinkedHashSet<Int>> = Array(count) { linkedSetOf() },
        expectedByTerminal: MutableMap<Int, Double> = linkedMapOf(),
        imported: MutableMap<Int, Double> = linkedMapOf(),
        crossingChild: MutableMap<String, Int> = linkedMapOf(),
        portChild: MutableMap<String, Int> = linkedMapOf(),
        mandatory: MutableMap<Int, Int> = linkedMapOf()
    ) = RegionalRoutingResult(
        RegionalRouteOwnershipState(zoneAnchors, expectedChild, expectedAnchor, terminals),
        RegionalRoutingSourceState(localRunoff, physicalSources, expectedByTerminal, imported),
        RegionalRoutingPortState(crossingChild, portChild),
        RegionalResolvedRoutes(mandatory, linkedSetOf(), linkedSetOf(), mutableListOf(), mutableListOf(),
            mutableListOf(), linkedMapOf(), linkedMapOf()),
        RegionalRoutingEvidence(false, "", emptyMap(), null)
    )

    private fun drainage(
        status: String = "PASS",
        downstream: IntArray = intArrayOf(1, 2, -1),
        accumulation: DoubleArray = DoubleArray(3),
        residual: Double = 0.0,
        conditionedElevation: DoubleArray = DoubleArray(downstream.size)
    ) = RegionalDrainageResult(
        status, downstream, conditionedElevation, accumulation, setOf(2), emptySet(),
        0.0, DoubleArray(downstream.size), residual
    )

    private fun port(crossingId: String, volume: Double) = SpatialBoundaryPort(
        "raster:0:1", 0, crossingId, 1_000.0, 0.0, RegionId(1, 0), RegionId(0, 0),
        volume, 0, 1, 2
    )

    @Test
    fun `shared boundary conditioning propagates the cap and preserves typed connector exclusions`() {
        val region = RegionId(0, 0)
        val routing = routingResult(3, crossingChild = linkedMapOf("c0" to 0))
        val flatProfile = doubleArrayOf(10.0, 10.0, 10.0)

        // RD22: conditioning a shared boundary must not mutate an earlier published drainage profile.
        val retained = drainage(conditionedElevation = flatProfile.copyOf())
        val retainedProfile = retained.conditionedElevationM.copyOf()
        val retainedDownstream = retained.downstream.copyOf()

        val applied = RegionalSharedBoundaryConditioning.apply(
            retained, listOf(port("c0", 1.0)),
            mapOf("c0" to 5.0), routing, flatProfile, region, 100.0
        )
        assertArrayEquals(retainedProfile, retained.conditionedElevationM, 0.0)
        assertArrayEquals(retainedDownstream, retained.downstream)
        assertEquals(listOf(10.0, 10.0, 10.0), flatProfile.toList())
        assertEquals("PASS", applied.status)
        assertEquals(4.99, applied.conditionedElevationM[0], 1e-12)
        assertEquals(4.98, applied.conditionedElevationM[1], 1e-12)
        assertEquals(4.97, applied.conditionedElevationM[2], 1e-12)
        assertEquals(5.03, applied.maximumConditioningM, 1e-9)

        val rejected = RegionalSharedBoundaryConditioning.apply(
            drainage(conditionedElevation = flatProfile.copyOf()), listOf(port("c0", 1.0)),
            mapOf("c0" to -50.0), routing, flatProfile, region, 50.0
        )
        assertEquals("UNSATISFIED_CONSTRAINTS", rejected.status)
        assertEquals("Shared-boundary conditioning exceeds 50.0 m", rejected.message)

        val typed = routingResult(3, crossingChild = linkedMapOf("c0" to 0))
            .let { base ->
                RegionalRoutingResult(
                    RegionalRouteOwnershipState(base.zoneAnchorByChild, base.expectedTerminalByChild,
                        linkedMapOf(), linkedSetOf()),
                    RegionalRoutingSourceState(base.localRunoff,
                        Array(3) { linkedSetOf() }, linkedMapOf(), linkedMapOf()),
                    RegionalRoutingPortState(base.crossingChild, linkedMapOf()),
                    RegionalResolvedRoutes(linkedMapOf(), linkedSetOf(), linkedSetOf(), mutableListOf(),
                        mutableListOf(), mutableListOf(TypedAdaptiveConnectorRoute("c0", 0.0, 0.0, 0, 1.0, 0.0, 0.0,
                            emptyList())), linkedMapOf(), linkedMapOf()),
                    RegionalRoutingEvidence(false, "", emptyMap(), null)
                )
            }
        val excluded = RegionalSharedBoundaryConditioning.apply(
            drainage(conditionedElevation = flatProfile.copyOf()), listOf(port("c0", 1.0)),
            mapOf("c0" to 5.0), typed, flatProfile, region, 100.0
        )
        assertEquals(listOf(10.0, 10.0, 10.0), excluded.conditionedElevationM.toList())

        val invalidEntry = RegionalSharedBoundaryConditioning.apply(
            drainage(conditionedElevation = flatProfile.copyOf()), listOf(port("c0", 1.0)),
            mapOf("c0" to 5.0), routingResult(3, crossingChild = linkedMapOf("c0" to 9)),
            flatProfile, region, 100.0
        )
        assertEquals(listOf(10.0, 10.0, 10.0), invalidEntry.conditionedElevationM.toList())
    }

    @Test
    fun `generic terminal and port discrepancy reports preserve exact measurements and details`() {
        val builder = RegionalFlowEvidenceBuilder()

        val terminal = builder.measure(RegionalFlowMeasurementInput(
            drainage(accumulation = doubleArrayOf(0.0, 0.0, 5.0)),
            routingResult(3, expectedByTerminal = linkedMapOf(2 to 4.0)),
            emptyList(), emptyMap(), emptyMap(), mapOf(2 to 1.0)
        ))
        assertTrue(terminal.flowMeasured)
        assertEquals(2.0, terminal.terminalDiscrepancyM3PerYear)
        assertEquals("cell:2 expected=4.0 actual=6.0 discrepancy=2.0", terminal.terminalDiscrepancyDetail)

        val ports = builder.measure(RegionalFlowMeasurementInput(
            drainage(), routingResult(3), listOf(port("out:0", 10.0)),
            linkedMapOf("in:0" to 5.0), linkedMapOf("out:0" to 12.0), emptyMap()
        ))
        assertEquals(2.0, ports.portDiscrepancyM3PerYear)
        assertEquals(mapOf("out:0" to 12.0, "in:0" to 5.0), ports.actualByPort)
        assertEquals(mapOf("out:0" to 10.0, "in:0" to 5.0), ports.expectedByPort)
        assertEquals("out:0 expected=10.0 actual=12.0 discrepancy=2.0", ports.portDiscrepancyDetail)

        val failed = builder.measure(RegionalFlowMeasurementInput(
            drainage("UNSATISFIED_CONSTRAINTS", intArrayOf(1, -2, -1), residual = Double.NaN),
            routingResult(3), listOf(port("out:0", 10.0)), linkedMapOf("in:0" to 5.0),
            linkedMapOf("out:0" to 12.0), emptyMap()
        ))
        assertFalse(failed.flowMeasured)
        assertTrue(failed.terminalDiscrepancyM3PerYear.isNaN())
        assertTrue(failed.portDiscrepancyM3PerYear.isNaN())
        assertEquals(mapOf("in:0" to 5.0), failed.actualByPort)
    }

    @Test
    fun `independent source budget measures only cell owned terrestrial terms`() {
        val regionOwnership = ownership(2)
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(), edges = emptyList(),
            sources = listOf(
                HydrologicalSource("land:0", "cell:0", 10.0, "LAND_PRECIPITATION", 0),
                HydrologicalSource("lake:1", "lake-node:lake-A", 5.0, "LAKE_PRECIPITATION", 1)
            ),
            losses = listOf(
                HydrologicalLoss("land-loss:0", "cell:0", 2.0, "LAND_EVAPORATION"),
                HydrologicalLoss("lake-loss:1", "lake-node:lake-A", 5.0, "LAKE_EVAPORATION")
            ),
            terminals = emptySet(),
            lakeEquilibria = listOf(LakeEquilibriumRecord("lake-node:lake-A", 20.0, 25.0, 0.0, false))
        )
        val inventory = listOf(
            PhysicalCellInventory(0, 10.0, 2.0, dryEvaporationM3PerYear = 2.0),
            PhysicalCellInventory(1, 5.0, 5.0, lakeId = "lake-A", lakePrecipitationM3PerYear = 5.0,
                lakeLossesM3PerYear = 5.0)
        )
        val partition = partition(regionOwnership)

        assertEquals(0.0, RegionalSourceBudgetEvidence.measure(graph, partition, inventory, RegionId(0, 0)))
        assertEquals(8.0, RegionalSourceBudgetEvidence.measure(
            graph.copy(sources = graph.sources.filter { it.id != "land:0" },
                losses = graph.losses.filter { it.id != "land-loss:0" }),
            partition, inventory, RegionId(0, 0)
        ))
    }

    private fun worldStub(size: Int): GeneratedWorld {
        fun grid(value: Float) = Array(size) { FloatArray(size) { value } }
        val count = size * size
        val fields = NoiseFields(
            grid(0.1f), grid(0.5f), grid(0.5f), grid(1_000f), grid(100f), grid(200f),
            grid(1f), Array(size) { BooleanArray(size) { true } }
        )
        val hydrology = Hydrology(
            downstream = IntArray(count) { -1 }, accumulation = FloatArray(count),
            localRunoffM3PerYear = FloatArray(count), landEvaporationM3PerYear = FloatArray(count),
            landInfiltrationM3PerYear = FloatArray(count), landConservationErrorM3PerYear = 0.0,
            filledHeight = FloatArray(count), watershedIds = IntArray(count), depressionIds = IntArray(count) { -1 },
            basins = emptyList(), lakes = emptyList(), cascadeTransfers = emptyList(),
            cascadeAdjustments = emptyList(), lakeIds = IntArray(count) { -1 }, riverMask = BooleanArray(count),
            riverThreshold = 0f, riverPaths = emptyList(), gridSize = size, cellSizeMeters = 250f,
            elevationRangeMeters = 3_500f
        )
        return GeneratedWorld(WorldSeed(1L), fields, hydrology, arrayOf<Array<Biome>>())
    }

    @Test
    fun `destination mismatch reads the first child and prints the full ordered trace`() {
        val region = RegionId(0, 0)
        val physicalSources = Array(4) { linkedSetOf<Int>() }.also { it[0].addAll(listOf(5, 4)) }
        val routing = routingResult(
            count = 4, expectedChild = intArrayOf(0, 1, 0, 1), expectedAnchor = linkedMapOf(0 to 0, 1 to 1),
            terminals = linkedSetOf(3), localRunoff = DoubleArray(4) { 2.0 },
            physicalSources = physicalSources, imported = linkedMapOf(0 to 7.0),
            crossingChild = linkedMapOf("x0" to 0), portChild = linkedMapOf("t0" to 0, "t1" to 0),
            mandatory = linkedMapOf(0 to 1)
        )
        val input = RegionalDestinationMismatchInput(
            RegionalDrainageResult(
                "UNSATISFIED_CONSTRAINTS", intArrayOf(1, 3, 2, -1), DoubleArray(4), DoubleArray(4),
                setOf(3), emptySet(), 0.0, DoubleArray(4), Double.NaN, "fixture"
            ),
            routing, count = 4,
            physicalInventory = listOf(PhysicalCellInventory(0, 10.0, 0.0), PhysicalCellInventory(1, 5.0, 0.0)),
            ownership = ownership(2), parentToChild = intArrayOf(0, 1),
            graph = EffectiveHydrologyGraphV1(emptyList(), emptyList(), emptyList(), emptyList(), emptySet()),
            world = worldStub(2), size = 2, parentReceiver = intArrayOf(-1, -1),
            lakeIdByTerminalChild = mapOf(0 to "lake-A"),
            spatialPorts = listOf(SpatialBoundaryPort(
                "t1", 0, "x0", 1_000.0, 0.0, RegionId(1, 0), region, 4.0, 2, 0, 0
            )),
            incomingTransfers = listOf(transfer("t1", 2, 0, RegionId(1, 0), region)),
            outgoingTransfers = listOf(transfer("t0", 0, 1, region, RegionId(1, 0))),
            region = region
        )

        val diagnostic = RegionalDestinationMismatchDiagnostics.describe(input)

        assertEquals(
            "Destination mismatch child=0 expectedTerminal=0 actualTerminal=3 localRunoff=2.0 " +
                "importedFlow=7.0 zoneAnchor=0 physicalSources=[4, 5] expectedParentSources=[0] " +
                "actualParentSources=[0, 1] sourceRoutes=[0@0=>0/actual:3] actualPath=[0>1!;1>3;3>TERM] " +
                "childParents=[0(land=true,lake=null,receiver=-1)] lakeTerminal=lake-A zoneAnchor=0 " +
                "portsAtChild=[x0:IN:2->0] incomingAtChild=[t1:2->0] outgoingAtChild=[t0:0->1] " +
                "terminal=false unexpectedParentSources=[1] missingParentSources=[] " +
                "firstIncompatibleChildEdge=0->1",
            diagnostic
        )
        assertNull(RegionalDestinationMismatchDiagnostics.describe(input.copy(
            drainage = drainage()
        )))
    }

    @Test
    fun `final qualification message preserves the established issue order exactly`() {
        val input = RegionalFailureMessageInput(
            status = "UNSATISFIED_CONSTRAINTS", conflict = "conflict", drainageMessage = "drainage",
            destinationDiagnostic = "destination", lakeGraphIssues = listOf("lake-1", "lake-2"),
            fractionalFootprintsValid = false, shorelineFailure = "shoreline",
            duplicateOutputCrossings = listOf("c1", "c2"), duplicateOutputCell = 7,
            connectorElevationValid = false, boundaryDiscrepancyM3PerYear = 1.5,
            terminalDiscrepancyDetail = "terminal-detail", portDiscrepancyM3PerYear = 2.5,
            portDiscrepancyDetail = "port-detail", regionalResidualM3PerYear = 3.5,
            landRunoffM3PerYear = 10.0, externalImportsM3PerYear = 1.0,
            lakeNetPhysicalInputM3PerYear = 2.0, lakeAccountingInM3PerYear = 3.0,
            lakeAccountingOutM3PerYear = 4.0, terminalOutflowM3PerYear = 5.0,
            lakeTerminalAccumulationM3PerYear = 6.0, internalSpillwayFlowM3PerYear = 7.0,
            physicalSourceBudgetDiscrepancyM3PerYear = 4.5
        )

        assertEquals(
            "conflict; drainage; destination; lake-1; lake-2; " +
                "Fractional flooded-area footprint exceeds the declared area contract; " +
                "Shoreline validation failed: shoreline; " +
                "Distinct outgoing ports [c1, c2] share L1 terminal cell 7; " +
                "Adaptive connector elevation profile is invalid or exceeds its shared boundary constraint; " +
                "Boundary discrepancy=1.5 m³/year; Boundary details=[terminal-detail]; " +
                "Port discrepancy=2.5 m³/year; Port details=[port-detail]; " +
                "Regional residual=3.5 m³/year (landRunoff=10.0,externalImports=1.0," +
                "lakeNet=2.0,lakeAccountingIn=3.0,lakeAccountingOut=4.0,terminalOut=5.0," +
                "lakeTerminalAccumulation=6.0,internalSpillwayFlow=7.0); " +
                "Physical source budget discrepancy=4.5 m³/year",
            RegionalFailureMessageAssembly.assemble(input)
        )
        assertNull(RegionalFailureMessageAssembly.assemble(input.copy(status = "PASS")))
    }
}
