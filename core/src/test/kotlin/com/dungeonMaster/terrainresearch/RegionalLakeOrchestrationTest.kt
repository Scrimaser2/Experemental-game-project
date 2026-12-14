package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RegionalLakeOrchestrationTest {
    @Test
    fun `terminal preparation preserves one logical lake and reports coarse collisions before mutation`() {
        val region = RegionId(0, 0)
        val ownership = RegionOwnership(2, listOf(region, region), emptyList())
        val terminals = linkedSetOf<Int>()
        val sameLake = RegionalLakeTerminalPreparationStage().prepare(
            mapOf(0 to "lake-node:a", 1 to "lake-node:a"), ownership, region, { 7 }, terminals
        )
        assertNull(sameLake.collisionMessage)
        assertEquals(mapOf(7 to "a"), sameLake.lakeIdByTerminalChild)
        assertEquals(setOf(7), terminals)

        terminals.clear()
        val collision = RegionalLakeTerminalPreparationStage().prepare(
            mapOf(0 to "lake-node:a", 1 to "lake-node:b"), ownership, region, { 7 }, terminals
        )
        assertEquals("Distinct logical lakes a and b map to one coarse child cell 7", collision.collisionMessage)
        assertTrue(terminals.isEmpty(), "a collision must happen before terminal registration")
    }

    @Test
    fun `cascade indexing retains canonical first and final crossing positions`() {
        val cascade = RegionalLakeCascadeTransfer(
            "cascade:a:b", "a", "b", 9.0, 10, 13, listOf(10, 13, 14, 15)
        )
        val indexed = RegionalLakeCascadePreparation().index(
            listOf(cascade), setOf("raster:10:13", "raster:14:15")
        )

        assertEquals("raster:10:13", indexed.firstParentTransferByCascadeId.getValue("cascade:a:b"))
        assertEquals(Triple(cascade, 0, 2), indexed.segmentByParentTransferId.getValue("raster:10:13"))
        assertEquals(Triple(cascade, 2, 2), indexed.segmentByParentTransferId.getValue("raster:14:15"))
        assertTrue(RegionalLakeCascadePreparation().index(listOf(cascade), emptySet()).segmentByParentTransferId.isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeCascadePreparation().index(
                listOf(cascade, cascade.copy(id = "cascade:c:d", fromLakeId = "c", toLakeId = "d")),
                setOf("raster:10:13")
            )
        }
    }

    @Test
    fun `first cascade crossing owns its lake destination before routing publication`() {
        val region = RegionId(0, 0)
        val outside = RegionId(1, 0)
        val ownership = RegionOwnership(3, listOf(region, outside, region), emptyList())
        val transfer = PhysicalBoundaryTransfer("raster:2:1", 2, 1, region, outside, 10.0, 1.0, 0.0)
        val cascade = RegionalLakeCascadeTransfer("cascade:a:b", "a", "b", 10.0, 2, 1, listOf(2, 1))
        val zoneAnchorByChild = intArrayOf(0, 0)
        val parentCellByAnchor = intArrayOf(2, 1)
        val expectedTerminalByAnchor = linkedMapOf(0 to 0)

        val result = RegionalLakeRoutingDestinationIntegration().apply(
            RegionalLakeRoutingDestinationInput(
                2, intArrayOf(0, 1, 0), mapOf(0 to "a"), mapOf(0 to "lake-node:a", 1 to "lake-node:b"),
                zoneAnchorByChild, expectedTerminalByAnchor, parentCellByAnchor, listOf(transfer),
                mapOf(transfer.id to Triple(cascade, 0, 0)), mapOf(cascade.id to transfer.id),
                ownership, region, mapOf(transfer.id to 1)
            )
        )

        assertEquals(1, result.expectedTerminalByChild[1])
        assertEquals(1, zoneAnchorByChild[1])
        assertEquals(2, parentCellByAnchor[1])
        assertEquals(RegionalRouteDestination.LogicalLake("a"), result.logicalDestinationByAnchor[1])
    }

    @Test
    fun `external spillway import couples imported volume terminal and lake attribution`() {
        val region = RegionId(0, 0)
        val ownership = RegionOwnership(3, List(3) { region }, emptyList())
        val imports = linkedMapOf(0 to 2.0)
        val terminals = linkedSetOf(8)
        val expected = linkedMapOf(0 to 2.0)
        val external = linkedMapOf<String, Double>()
        val outflow = linkedMapOf<String, Double>()
        val outlet = linkedMapOf<String, Int>()

        RegionalLakeSpillwayPreparation().importExternalSpillways(
            RegionalLakeExternalSpillwayInput(
                listOf(
                    RegionalLakeSpillwayImport("external", "edge", 1, "cell:1", 5.0),
                    RegionalLakeSpillwayImport("local", "edge-2", 2, "cell:2", 7.0)
                ), ownership, region, { 0 }, setOf("local"), imports, terminals, expected, external, outflow, outlet
            )
        )

        assertEquals(7.0, imports.getValue(0))
        assertEquals(7.0, expected.getValue(0))
        assertEquals(setOf(0, 8), terminals)
        assertEquals(mapOf("external" to 5.0), external)
        assertEquals(mapOf("external" to 5.0), outflow)
        assertEquals(mapOf("external" to 0), outlet)
        val foreignOwnership = RegionOwnership(2, listOf(region, RegionId(1, 0)), emptyList())
        assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeSpillwayPreparation().importExternalSpillways(
                RegionalLakeExternalSpillwayInput(
                    listOf(RegionalLakeSpillwayImport("bad", "edge", 1, "cell:1", 1.0)),
                    foreignOwnership, region, { it }, emptySet(), linkedMapOf(), linkedSetOf(), linkedMapOf(),
                    linkedMapOf(), linkedMapOf(), linkedMapOf()
                )
            )
        }
    }

    @Test
    fun `cascade crossing attribution uses physical volume tolerance and canonical port id`() {
        val region = RegionId(0, 0)
        val outside = RegionId(1, 0)
        val ownership = RegionOwnership(2, listOf(region, outside), emptyList())
        val crossing = PhysicalBoundaryTransfer(
            "raster:0:1", 0, 1, region, outside, 10.0, 1.0, 0.0
        )
        val partition = partition(ownership, listOf(crossing))
        val cascade = RegionalLakeCascadeTransfer("cascade:a:b", "a", "b", 9.0, 0, 1, listOf(0, 1))
        val outflow = linkedMapOf<String, Double>()
        val outlet = linkedMapOf<String, String>()
        val byCrossing = linkedMapOf<String, Double>()

        RegionalLakeSpillwayPreparation().attributeCascadeCrossings(
            listOf(cascade), partition, region, listOf(crossing), byCrossing, outflow, outlet
        )

        assertEquals(mapOf("raster:0:1#crossing:0" to 9.0), byCrossing)
        assertEquals(mapOf("a" to 9.0), outflow)
        assertEquals(mapOf("a" to "port:raster:0:1#crossing:0"), outlet)
        assertThrows(IllegalArgumentException::class.java) {
            RegionalLakeSpillwayPreparation().attributeCascadeCrossings(
                listOf(cascade.copy(annualVolumeM3PerYear = 11.1)), partition, region,
                listOf(crossing), linkedMapOf(), linkedMapOf(), linkedMapOf()
            )
        }
    }

    @Test
    fun `measured overflow mutates routing imports only after balance and conditionally re-resolves drainage`() {
        val valid = spillwayFeedback(overflowM3PerYear = 4.0)
        assertNull(valid.conflict)
        assertEquals(mapOf(1 to 4.0), valid.actualSpillwayImportsByChild)
        assertEquals(setOf(0), valid.spillwayLakeTerminalCells)
        assertEquals("PASS", valid.drainage.status)
        assertEquals(4.0, valid.drainage.accumulationM3PerYear[1],
            "the imported overflow is present after the conditional drainage recomputation")

        val mismatch = spillwayFeedback(overflowM3PerYear = 5.1)
        assertTrue(mismatch.conflict!!.startsWith("Measured lake lake spillway balance 4.0 m³/year"))
        assertTrue(mismatch.actualSpillwayImportsByChild.isEmpty())
        assertEquals(setOf(0), mismatch.spillwayLakeTerminalCells,
            "the historical pre-balance terminal observation remains visible after a failed balance")
    }

    @Test
    fun `cascade flow evidence avoids double counting source lake terminal flow`() {
        val region = RegionId(0, 0)
        val outside = RegionId(1, 0)
        val crossingId = "raster:0:1#crossing:0"
        val transfer = PhysicalBoundaryTransfer("raster:0:1", 0, 1, region, outside, 10.0, 1.0, 0.0)
        val port = SpatialBoundaryPort(
            transfer.id, 0, crossingId, 1.0, 0.0, region, outside, 10.0, 0, 1, 1
        )
        val cascade = RegionalLakeCascadeTransfer("cascade:a:b", "a", "b", 10.0, 0, 1, listOf(0, 1))
        val routing = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(intArrayOf(0, 0), intArrayOf(0, 0), linkedMapOf(0 to 0), linkedSetOf(0)),
            RegionalRoutingSourceState(
                doubleArrayOf(0.0, 0.0), arrayOf(linkedSetOf<Int>(), linkedSetOf()),
                linkedMapOf(0 to 10.0), linkedMapOf()
            ),
            RegionalRoutingPortState(linkedMapOf(crossingId to 0), linkedMapOf(transfer.id to 0))
        ).publish(emptyMap(), null)
        val drainage = RegionalDrainageResult(
            "PASS", intArrayOf(-1, -1), doubleArrayOf(0.0, 0.0), doubleArrayOf(3.0, 0.0),
            setOf(0), emptySet(), 0.0, DoubleArray(2), 0.0
        )

        val evidence = RegionalLakeFlowEvidenceBuilder().measure(
            RegionalLakeFlowMeasurementInput(
                drainage, routing, listOf(port), emptyMap(), listOf(cascade),
                mapOf(transfer.id to Triple(cascade, 0, 0)), mapOf(cascade.id to transfer.id),
                mapOf("a" to "port:$crossingId"), mapOf(0 to "a"), mapOf(crossingId to 10.0)
            )
        )

        assertEquals(setOf(0), evidence.cascadeLakeInflowCells)
        assertEquals(mapOf(crossingId to 10.0), evidence.additionalCascadeOutflowByCrossing)
        assertEquals(0.0, evidence.terminalDiscrepancyM3PerYear)
        assertEquals(10.0, evidence.actualByPort.getValue(crossingId))
        assertEquals(0.0, evidence.portDiscrepancyM3PerYear)
    }

    @Test
    fun `generic regional flow evidence reconstructs terminal discrepancy independently`() {
        val routing = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(
                intArrayOf(0), intArrayOf(0), linkedMapOf(0 to 0), linkedSetOf(0)
            ),
            RegionalRoutingSourceState(
                doubleArrayOf(3.0), arrayOf(linkedSetOf(0)), linkedMapOf(0 to 5.0), linkedMapOf()
            ),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        ).publish(emptyMap(), null)
        val drainage = RegionalDrainageResult(
            "PASS", intArrayOf(-1), doubleArrayOf(0.0), doubleArrayOf(3.0),
            setOf(0), emptySet(), 0.0, doubleArrayOf(0.0), 0.0
        )

        val evidence = RegionalFlowEvidenceBuilder().measure(
            RegionalFlowMeasurementInput(drainage, routing, emptyList(), emptyMap(), emptyMap(), emptyMap())
        )

        assertTrue(evidence.flowMeasured)
        assertEquals(2.0, evidence.terminalDiscrepancyM3PerYear)
        assertEquals("cell:0 expected=5.0 actual=3.0 discrepancy=2.0", evidence.terminalDiscrepancyDetail)
        assertTrue(evidence.actualByPort.isEmpty())
        assertTrue(evidence.expectedByPort.isEmpty())
        assertEquals(0.0, evidence.portDiscrepancyM3PerYear)
    }

    @Test
    fun `lake water balance removes imported spillway duplication and excludes lake terminals`() {
        val region = RegionId(0, 0)
        val outside = RegionId(1, 0)
        val ownership = RegionOwnership(2, listOf(region, region), emptyList())
        val partition = RegionalPartitionResult(
            seed = 1L,
            ownership = ownership,
            physicalTransfers = emptyList(),
            lakeTransfers = listOf(
                LakeAccountingTransfer("in", "lake", outside, region, 7.0),
                LakeAccountingTransfer("out", "lake", region, outside, 2.0)
            ),
            ledgers = emptyList(),
            lakeRegionResidualsM3 = emptyMap(),
            partitionMillis = 0.0,
            canonicalHash = "fixture"
        )
        val routing = RegionalRoutingWorkspace(
            RegionalRouteOwnershipState(intArrayOf(0, 1), intArrayOf(0, 1), linkedMapOf(0 to 0, 1 to 1), linkedSetOf(0, 1)),
            RegionalRoutingSourceState(
                doubleArrayOf(5.0, 0.0), arrayOf(linkedSetOf(0), linkedSetOf(1)),
                linkedMapOf(0 to 4.0, 1 to 9.0), linkedMapOf(0 to 5.0, 1 to 3.0)
            ),
            RegionalRoutingPortState(linkedMapOf(), linkedMapOf())
        ).publish(emptyMap(), null)
        val drainage = RegionalDrainageResult(
            "PASS", intArrayOf(-1, -1), doubleArrayOf(10.0, 10.0), doubleArrayOf(4.0, 9.0),
            setOf(0, 1), emptySet(), 0.0, DoubleArray(2), 0.0
        )

        val balance = RegionalLakeWaterBalance().evaluate(
            RegionalLakeWaterBalanceInput(
                routing = routing,
                region = region,
                partition = partition,
                physicalInventory = listOf(
                    PhysicalCellInventory(
                        cell = 0, precipitationM3PerYear = 30.0, lossesM3PerYear = 5.0,
                        lakeId = "lake", lakePrecipitationM3PerYear = 30.0, lakeLossesM3PerYear = 5.0
                    )
                ),
                actualSpillwayImportsByChild = mapOf(0 to 5.0),
                additionalCascadeOutflowByCrossing = emptyMap(),
                drainage = drainage,
                spillwayLakeTerminalCells = setOf(0),
                cascadeLakeInflowCells = emptySet(),
                flowMeasured = true
            )
        )

        assertEquals(7.0, balance.accountingInM3PerYear)
        assertEquals(2.0, balance.accountingOutM3PerYear)
        assertEquals(25.0, balance.physicalNetInputM3PerYear)
        assertEquals(32.0, balance.routedLakeNodeInputM3PerYear)
        assertEquals(40.0, balance.totalIncomingM3PerYear)
        assertEquals(9.0, balance.totalOutflowM3PerYear)
        assertEquals(31.0, balance.residualM3PerYear)
    }

    @Test
    fun `shoreline preparation keeps lake free grid empty and wet dry audit shares one budget`() {
        val empty = RegionalLakeShorelineConstruction().construct(
            RegionalLakeShorelineConstructionInput(
                emptyMap(), emptyMap(), OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0),
                1, 1, 4, 4, 4, 62.5, DoubleArray(0), doubleArrayOf(0.0), 100.0
            ), null
        )
        assertTrue(empty.isEmpty())

        val region = RegionId(0, 0)
        val bounds = OwnedRegionBounds(region, 0.0, 0.0, 250.0, 250.0)
        val footprint = RegionalLakeFootprintRefiner.refine(
            listOf(AuthoritativeLakeParentFraction("lake", 0, .5, 62_500.0, 125.0, 125.0, region)),
            bounds, 1, 1, 250
        )
        val constructionBounds = OwnedRegionBounds(region, 0.0, 0.0, 500.0, 500.0)
        val constructionFootprints = RegionalLakeFootprintRefiner.refine(
            listOf(AuthoritativeLakeParentFraction("lake", 0, .5, 62_500.0, 125.0, 125.0, region)),
            constructionBounds, 2, 2, 250
        )
        val constructionTerrain = DoubleArray(64) { fineCell ->
            val x = fineCell % 8
            val y = fineCell / 8
            if (x < 4 && y < 4 && ((y % 4) * 4 + x) < 8) 10.0 else 30.0
        }
        val constructed = RegionalLakeShorelineConstruction().construct(
            RegionalLakeShorelineConstructionInput(
                constructionFootprints, mapOf("lake" to 20.0), constructionBounds, 2, 2,
                4, 8, 8, 62.5, constructionTerrain, DoubleArray(4), 100.0
            ), null
        ).getValue("lake")
        assertEquals(16, constructed.candidateSubcellCount)
        assertEquals(8.0, constructed.wetSubcellCoverage.values.sum(), 1e-12)
        assertEquals(31_250.0, constructed.floodedAreaM2)
        assertEquals(footprint.getValue("lake").authoritativeFloodedAreaM2, constructed.floodedAreaM2)
        assertNotNull(constructed.terrainFloodMeasurement)
        val orderedFailure = RegionalLakeShorelineQualificationEvidence().evaluate(
            constructionFootprints, emptyMap(), mapOf("lake" to 20.0), constructionBounds, 250, 100.0
        )
        assertEquals("lake lake has no generated shoreline fragment", orderedFailure.failure)

        val terrain = DoubleArray(16) { 10.0 }
        val geometry = RegionalLakeShorelineRasterizer.rasterize("lake", 20.0, setOf(5), bounds, 4, 4, 62.5)
            .copy(submergedBedElevationM = mapOf(5 to 10.0), bedCorrectionBySubcellM = mapOf(5 to 0.0))
        val audited = RegionalLakeBathymetryReconciliation().reconcile(
            RegionalLakeBathymetryInput(
                mapOf("lake" to geometry), footprint, 1, 4, 62.5,
                doubleArrayOf(20.0), doubleArrayOf(70.0), terrain, 100.0
            )
        ).getValue("lake")

        assertEquals(50.0, audited.bathymetryAuditBySubcell.getValue(5).hydrologicalCorrectionM)
        assertEquals(90.01, audited.bathymetryAuditBySubcell.getValue(5).totalEffectiveDisplacementM, 1e-9)
        assertTrue(audited.bathymetryAuditBySubcell.getValue(5).withinTerrainBudget)
        assertNotNull(audited.terrainFloodMeasurement)
        assertEquals(15, audited.terrainReconciliationCorrectionBySubcellM.size)
        assertTrue(audited.bathymetryAuditBySubcell.filterKeys { it != 5 }.values.all { !it.isWetSubcell })

        val overBudget = RegionalLakeBathymetryReconciliation().reconcile(
            RegionalLakeBathymetryInput(
                mapOf("lake" to geometry), footprint, 1, 4, 62.5,
                doubleArrayOf(20.0), doubleArrayOf(170.0), terrain, 100.0
            )
        ).getValue("lake")
        assertFalse(overBudget.bathymetryAuditBySubcell.getValue(5).withinTerrainBudget)
        assertTrue(overBudget.bathymetryAuditBySubcell.getValue(5).totalEffectiveDisplacementM > 100.0)

        val drySkip = RegionalLakeBathymetryReconciliation().reconcile(
            RegionalLakeBathymetryInput(
                mapOf("lake" to geometry), footprint, 1, 4, 62.5,
                doubleArrayOf(20.0), doubleArrayOf(20.0), DoubleArray(16) { 30.0 }, 100.0
            )
        ).getValue("lake")
        assertTrue(drySkip.terrainReconciliationCorrectionBySubcellM.isEmpty(),
            "dry terrain above the surface with no hydrology correction keeps the historical skip")
    }

    private fun spillwayFeedback(overflowM3PerYear: Double): RegionalLakeSpillwayFeedbackResult {
        val region = RegionId(0, 0)
        val ownership = RegionOwnership(2, listOf(region, region), emptyList())
        val partition = partition(ownership)
        val graph = EffectiveHydrologyGraphV1(
            nodes = emptyList(),
            edges = listOf(EffectiveFlowEdge(
                "overflow", "lake-node:lake", "cell:1", overflowM3PerYear, "LAKE_OVERFLOW",
                parentCell = 1, provenance = "test"
            )),
            sources = emptyList(), losses = emptyList(), terminals = emptySet()
        )
        val drainage = RegionalDrainageResult(
            "PASS", intArrayOf(-1, -1), doubleArrayOf(0.0, 0.0), doubleArrayOf(4.0, 0.0),
            setOf(1), emptySet(), 0.0, DoubleArray(2), 0.0
        )
        return RegionalLakeSpillwayFeedback().apply(
            RegionalLakeSpillwayFeedbackInput(
                graph, partition, region, intArrayOf(0, 1), emptyList(), mapOf(0 to "lake"),
                intArrayOf(0, 1), mapOf(0 to 0, 1 to 1), arrayOf(emptySet(), emptySet()),
                setOf(0, 1), emptyMap(), linkedMapOf(), intArrayOf(0, 1), 2, 1,
                doubleArrayOf(0.0, 0.0), doubleArrayOf(4.0, 0.0), RegionalTerrainConfig(),
                drainage, null, linkedMapOf(), linkedMapOf()
            )
        )
    }

    private fun partition(
        ownership: RegionOwnership,
        physicalTransfers: List<PhysicalBoundaryTransfer> = emptyList()
    ) = RegionalPartitionResult(
        0L, ownership, physicalTransfers, emptyList(), emptyList(), emptyMap(), 0.0, "fixture"
    )
}
