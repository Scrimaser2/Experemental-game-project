package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.*
import com.dungeonMaster.runtime.terrain.CachedRegionalTerrainProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest
import java.util.Collections
import java.util.Random

/** Real cached-provider sequences; each independent ordering rebuilds its provider and world context. */
class RegionalRequestOrderVerificationTest {
    @Test
    fun `forward reversed and fixed shuffled requests preserve same world regions`() {
        verifySeed24301()
        verifySeed285101()
        verifyRestrictedSeed229668()
    }

    private fun verifySeed24301() {
        val regions = listOf(RegionId(9, 14), RegionId(10, 19), RegionId(10, 18), RegionId(21, 0), RegionId(20, 0))
        val outputs = runOrders(24301L, regions)
        assertEquals(outputs.getValue("forward"), outputs.getValue("reversed"))
        assertEquals(outputs.getValue("forward"), outputs.getValue("shuffled"))
        assertTrue(outputs.getValue("forward").getValue(RegionId(9, 14)).lakeIds.isNotEmpty(),
            "RG04 is the lake-bearing regional request-order fixture")
        assertEquals("PASS", outputs.getValue("forward").getValue(RegionId(21, 0)).status)
    }

    private fun verifySeed285101() {
        val config = HydrologyConfig()
        val world = WorldModelGenerator(175).generate(WorldSeed(285101L), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = 285101L)
        val transfer = partition.physicalTransfers.single { it.id == "raster:22495:22321" }
        val projected = SpatialTransferProjector.project(listOf(transfer))
        val regions = (projected.keys + listOf(RegionId(11, 16), RegionId(12, 16))).distinct().sorted()
        require(transfer.fromRegion in regions && transfer.toRegion in regions)
        require(projected.values.flatMap { it.ports }.map { it.crossingId }.toSet().containsAll(
            setOf("${transfer.id}#crossing:0", "${transfer.id}#crossing:1")
        ))

        val outputs = runOrders(285101L, regions)
        assertEquals(outputs.getValue("forward"), outputs.getValue("reversed"))
        assertEquals(outputs.getValue("forward"), outputs.getValue("shuffled"))
        println("REQUEST_ORDER_RG07 transfer=${transfer.id} from=${transfer.fromRegion} to=${transfer.toRegion} regions=$regions")
    }

    private fun verifyRestrictedSeed229668() {
        val regions = listOf(RegionId(13, 18), RegionId(13, 19))
        val outputs = runOrders(229668L, regions)
        assertEquals(outputs.getValue("forward"), outputs.getValue("reversed"))
        assertEquals(outputs.getValue("forward"), outputs.getValue("shuffled"))
        assertEquals("UNSATISFIED_CONSTRAINTS", outputs.getValue("forward").getValue(RegionId(13, 18)).status)
    }

    private fun runOrders(seed: Long, regions: List<RegionId>): Map<String, Map<RegionId, RegionalObservation>> {
        val sequences = linkedMapOf(
            "forward" to regions,
            "reversed" to regions.reversed(),
            "shuffled" to regions.toMutableList().also { Collections.shuffle(it, Random(0x3B4A41B1L)) }
        )
        val observed = linkedMapOf<String, Map<RegionId, RegionalObservation>>()
        sequences.forEach { (name, order) ->
            // Rebuild provider/world context between independent order experiments. Within a
            // sequence, all requests still share that provider's world and contract state.
            val provider = CachedRegionalTerrainProvider(seed = seed, cacheCapacity = regions.size + 1)
            val before = provider.cacheStatistics()
            val byRegion = linkedMapOf<RegionId, RegionalObservation>()
            val retainedSnapshots = linkedMapOf<RegionId, RegionalTerrainSnapshot>()
            order.forEach { region ->
                val snapshot = provider.getRegion(region)
                retainedSnapshots[region] = snapshot
                val result = snapshot.copyResult()
                byRegion[region] = RegionalObservation(result.status, fingerprint(result), result.refinedLakeFootprints.keys.toSet())
            }
            val after = provider.cacheStatistics()
            assertEquals(regions.size.toLong(), after.generations - before.generations, "$seed/$name generation count")
            assertEquals(0L, after.hits - before.hits, "$seed/$name cache hits")
            assertEquals(regions.size.toLong(), after.misses - before.misses, "$seed/$name cache misses")
            assertEquals(regions.toSet(), byRegion.keys, "$seed/$name canonical request set")
            retainedSnapshots.forEach { (region, snapshot) ->
                val retainedResult = snapshot.copyResult()
                assertEquals(byRegion.getValue(region).lakeIds, snapshot.lakeIds,
                    "$seed/$name retained lake identities for $region")
                assertEquals(byRegion.getValue(region).fingerprint, fingerprint(retainedResult),
                    "$seed/$name published result stability for $region")
                assertSame(snapshot, retainedSnapshots.getValue(region), "$seed/$name retained snapshot instance for $region")
            }
            observed[name] = byRegion
            println("REQUEST_ORDER seed=$seed order=$name requested=${order.joinToString()} " +
                "generations=${after.generations - before.generations} hits=${after.hits - before.hits} " +
                "fingerprints=${byRegion.toSortedMap().mapValues { it.value.fingerprint }}")
        }
        return observed
    }

    private fun fingerprint(result: RegionalTerrainResult): String {
        val fields = buildString {
            append("region=${result.region}|status=${result.status}|bounds=${result.bounds}|graph=${result.graphIdentity}|")
            append("parent="); append(result.parentElevationM.rawBits())
            append("|original="); append(result.originalElevationM.rawBits())
            append("|conditioned="); append(result.conditionedElevationM.rawBits())
            append("|precip="); append(result.precipitationM3PerYear.rawBits())
            append("|loss="); append(result.lossesM3PerYear.rawBits())
            append("|runoff="); append(result.localNetRunoffM3PerYear.rawBits())
            append("|downstream="); append(result.drainage.downstream.joinToString(","))
            append("|accumulation="); append(result.drainage.accumulationM3PerYear.rawBits())
            append("|mandatory="); append(result.mandatoryDownstream.toSortedMap())
            append("|terminals="); append(result.authoritativeDestinationByAnchor.toSortedMap())
            append("|routingAnchors="); append(result.routingAnchorByChild?.joinToString(","))
            append("|expectedTerminals="); append(result.expectedTerminalByChild?.joinToString(","))
            append("|expectedFlows="); append(result.expectedBoundaryFlowByChild.toSortedMap())
            append("|actualFlows="); append(result.actualBoundaryFlowByChild.toSortedMap())
            append("|importedFlows="); append(result.importedBoundaryFlowByChild.toSortedMap())
            append("|sourceOwnership="); append(result.physicalSourceParentsByChild.toSortedMap().mapValues { it.value.sorted() })
            append("|ports="); append(result.physicalBoundaryPorts.sortedBy { it.crossingId }.joinToString(";") {
                listOf(it.transferId, it.crossingId, it.direction, it.adjacentChildCell, it.drainageDestinationChildCell,
                    it.routingEntryChildCell, it.annualVolumeM3PerYear.toBits()).joinToString(":")
            })
            append("|transit="); append(result.transitPathCells.sorted())
            append("|patches="); append(result.adaptiveRefinementPatches.sortedBy { it.coarseCell })
            append("|flows="); append(result.adaptiveFlowPaths.sortedBy { it.flowId })
            append("|adaptive="); append(result.typedAdaptiveConnectorRoutes.joinToString(";") { route ->
                "${route.crossingId}:${route.terminalChildCell}:${route.volumeM3PerYear.toBits()}:" +
                    route.vertices.joinToString(",") {
                        "${it.id}:${it.xM.toBits()}/${it.yM.toBits()}/" +
                            "${it.originalElevationM.toBits()}/${it.conditionedElevationM.toBits()}"
                    }
            })
            append("|lakeFootprints="); append(result.refinedLakeFootprints.toSortedMap().mapValues { (_, footprint) ->
                listOf(footprint.authoritativeFloodedAreaM2.toBits(), footprint.refinedFloodedAreaM2.toBits(),
                    footprint.absoluteAreaDiscrepancyM2.toBits(), footprint.geometryValid,
                    footprint.authoritativeParentFractions.toSortedMap().mapValues { it.value.toBits() },
                    footprint.parentCellOwnership.toSortedMap(), footprint.floodedCoverageByL1Cell.toSortedMap().mapValues { it.value.toBits() })
            })
            append("|lakeShorelines="); append(result.lakeShorelines.toSortedMap().mapValues { (_, shoreline) ->
                listOf(
                    shoreline.waterSurfaceElevationM.toBits(), shoreline.wetL1Cells.sorted(),
                    shoreline.wetSubcellCoverage.toSortedMap().mapValues { it.value.toBits() },
                    shoreline.shorelineSegments.map { listOf(it.x1M.toBits(), it.y1M.toBits(), it.x2M.toBits(), it.y2M.toBits()) },
                    shoreline.floodedAreaM2.toBits(), shoreline.shorelineLengthM.toBits(),
                    shoreline.bathymetryAuditBySubcell.toSortedMap().mapValues { (_, audit) ->
                        listOf(audit.originalElevationM.toBits(), audit.conditionedElevationM.toBits(),
                            audit.lakeBedCandidateElevationM.toBits(), audit.finalLakeBedElevationM.toBits(),
                            audit.authoritativeWaterSurfaceM.toBits(), audit.hydrologicalCorrectionM.toBits(),
                            audit.additionalBedCorrectionM.toBits(), audit.totalEffectiveDisplacementM.toBits(),
                            audit.waterDepthM.toBits(), audit.isWetSubcell, audit.withinTerrainBudget)
                    },
                    shoreline.terrainReconciliationCorrectionBySubcellM.toSortedMap().mapValues { it.value.toBits() },
                    shoreline.terrainFloodMeasurement?.let { flood ->
                        listOf(flood.floodedCells.sorted(), flood.floodedAreaM2.toBits(), flood.shorelineLengthM.toBits(),
                            flood.seedCellCount, flood.floodedCellsOutsideAuthoritativeFootprint,
                            flood.floodedBoundaryCellCount, flood.minimumUniformRaiseToDryLeakM.toBits())
                    }
                )
            })
            append("|lakeGraph="); append(result.regionalLakeGraph?.let { graph ->
                listOf(graph.nodes.sorted(), graph.edges.sortedBy { it.id }.map {
                    listOf(it.id, it.fromNode, it.toNode, it.kind, it.annualVolumeM3PerYear.toBits())
                })
            })
            append("|lakeSpillways=")
            append(result.lakeSpillwayOutflowM3PerYear.toSortedMap())
            append(result.lakeSpillwayOutletChildByLake.toSortedMap())
            append(result.lakeSpillwayOutletNodeByLake.toSortedMap())
            append("|message=").append(result.message)
        }
        return MessageDigest.getInstance("SHA-256").digest(fields.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun DoubleArray.rawBits(): String = joinToString(",") { java.lang.Double.doubleToRawLongBits(it).toString() }

    private data class RegionalObservation(val status: String, val fingerprint: String, val lakeIds: Set<String>)
}
