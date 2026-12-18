package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.EffectiveFlowEdge
import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.PhysicalCellInventory
import com.dungeonMaster.geography.PhysicalWaterTermSplitter
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeEdgeKind
import com.dungeonMaster.geography.RegionalPartitionResult
import com.dungeonMaster.geography.RegionalTerrainResult

internal data class LakeScope(
    val sourceCells: Set<Int>,
    val requiredRegions: Set<RegionId>,
    val generatedRegions: Set<RegionId>,
    val externalRegions: Set<RegionId>,
    val failedRegions: Set<RegionId>,
    val upstreamLakeIds: Set<String>,
    val externalSourcePrecipitation: Double,
    val externalSourceLosses: Double,
    val externalDirectInflow: Double,
    val expectedDirectInflow: Double,
    val expectedUpstreamInflow: Double,
    val measuredLocalInflow: Double,
    val measuredPortInflow: Double,
    val expectedPrecipitation: Double,
    val measuredPrecipitation: Double,
    val expectedLosses: Double,
    val measuredLosses: Double,
    val expectedOutflow: Double
)

internal data class LakeMeasurement(
    val scope: LakeScope,
    val balance: IndependentLakeWaterBalanceResult,
    val measuredUpstreamByLake: Map<String, Double>
)

/**
 * Independent lake water-balance measurement over the generated regional dependency closure.
 *
 * The scope is a cached pure function of authoritative graph, partition, inventory and the
 * generated result keys. The measurement recursion preserves the original in-progress cycle
 * guard: a cycle returns an uncached incomplete measurement, exactly as before.
 */
internal class ReplayLakeMeasurement(
    private val graph: EffectiveHydrologyGraphV1,
    private val partition: RegionalPartitionResult,
    private val inventory: List<PhysicalCellInventory>,
    private val lakeDestinationByParentCell: List<String?>,
    private val lakeFragmentRegionsById: Map<String, Set<RegionId>>,
    private val results: Map<RegionId, RegionalTerrainResult>
) {
    private val lakeScopeCache = mutableMapOf<String, LakeScope>()
    private val lakeMeasurementCache = mutableMapOf<String, LakeMeasurement>()
    private val lakeMeasurementInProgress = linkedSetOf<String>()

    fun measurement(lakeId: String): LakeMeasurement =
        lakeMeasurementCache[lakeId] ?: independentlyMeasureLake(lakeId)

    fun cachedMeasurements(): Collection<LakeMeasurement> = lakeMeasurementCache.values

    fun lakeScope(lakeId: String): LakeScope = lakeScopeCache.getOrPut(lakeId) { computeLakeScope(lakeId) }

    private fun computeLakeScope(lakeId: String): LakeScope {
        val nodeId = "lake-node:$lakeId"
        val sources = graph.sources.filter { source ->
            source.annualVolumeM3 > 0.0 && source.nodeId.startsWith("cell:") &&
                source.physicalCellId?.let { cell ->
                    cell in lakeDestinationByParentCell.indices && lakeDestinationByParentCell[cell] == lakeId &&
                        graph.floodedLakeByCell[cell] == null
                } == true
        }
        val sourceCells = sources.mapNotNull { it.physicalCellId }.toSet()
        val incomingEdges = graph.edges.filter { it.to == nodeId }
        val outgoingEdges = graph.edges.filter { it.from == nodeId }
        val routeRegions = routeRegions(incomingEdges + outgoingEdges)
        // A logical lake measurement must include its physical fragment owners as well
        // as catchment/import paths and the resolved outlet route. Otherwise a region
        // can contribute an outlet measurement without belonging to the declared scope.
        val fragmentRegions = lakeFragmentRegionsById[lakeId].orEmpty()
        val requiredRegions = sourceCells.map(partition.ownership::owner).toSet() + routeRegions + fragmentRegions
        val externalRegions = requiredRegions - results.keys
        val failedRegions = requiredRegions.intersect(results.keys)
            .filterTo(linkedSetOf()) { results[it]?.status != "PASS" }
        val externalSources = sources.filter { source ->
            source.physicalCellId?.let { partition.ownership.owner(it) in externalRegions } == true
        }
        val externalSourceNodeIds = externalSources.mapNotNull { source ->
            source.physicalCellId?.takeIf { partition.ownership.owner(it) in externalRegions }?.let { "cell:$it" }
        }.toSet()
        val externalDirectInflow = externalDirectInflow(incomingEdges, externalRegions)
        val terms = inventory.asSequence().filter { it.lakeId == lakeId }
            .map(PhysicalWaterTermSplitter::split).toList()
        return LakeScope(
            sourceCells, requiredRegions, requiredRegions.intersect(results.keys), externalRegions, failedRegions,
            incomingEdges.mapNotNull { it.from.removePrefix("lake-node:").takeIf { _ -> it.from.startsWith("lake-node:") } }
                .toSortedSet(),
            externalSources.sumOf { it.annualVolumeM3 },
            graph.losses.filter { it.nodeId in externalSourceNodeIds }.sumOf { it.annualVolumeM3 },
            externalDirectInflow,
            incomingEdges.filterNot { it.from.startsWith("lake-node:") }.sumOf { it.annualVolumeM3 },
            incomingEdges.filter { it.from.startsWith("lake-node:") }.sumOf { it.annualVolumeM3 },
            results.values.filter { it.region in requiredRegions }
                .sumOf { localSourceRunoffRoutedToLake(it, lakeId) },
            results.values.filter { it.region in requiredRegions }
                .sumOf { incomingPortFlowsRoutedToLake(it, lakeId).first },
            graph.sources.filter { it.nodeId == nodeId }.sumOf { it.annualVolumeM3 },
            terms.sumOf { it.lakePrecipitationM3PerYear },
            graph.losses.filter { it.nodeId == nodeId }.sumOf { it.annualVolumeM3 },
            terms.sumOf { it.lakeLossesM3PerYear },
            graph.edges.filter { it.from == nodeId }.sumOf { it.annualVolumeM3 }
        )
    }

    private fun externalDirectInflow(incomingEdges: List<EffectiveFlowEdge>, externalRegions: Set<RegionId>): Double =
        incomingEdges.filterNot { it.from.startsWith("lake-node:") }.filter { edge ->
            val owners = (edge.parentRasterPath + listOfNotNull(edge.parentCell))
                .filter { it in partition.ownership.byCell.indices }.map(partition.ownership::owner)
            owners.any { it in externalRegions } || (owners.isEmpty() && edge.from.startsWith("cell:"))
        }.sumOf { it.annualVolumeM3 }

    private fun routeRegions(edges: List<EffectiveFlowEdge>): Set<RegionId> =
        edges.flatMap { edge ->
            (edge.parentRasterPath + listOfNotNull(edge.parentCell))
                .filter { it in partition.ownership.byCell.indices }.map(partition.ownership::owner)
        }.toSet()

    fun independentlyMeasureLake(lakeId: String): LakeMeasurement {
        lakeMeasurementCache[lakeId]?.let { return it }
        val scope = lakeScope(lakeId)
        if (!lakeMeasurementInProgress.add(lakeId)) return incompleteClosureMeasurement(lakeId, scope)
        val upstreamMeasurements = upstreamMeasurements(lakeId)
        val upstreamMeasured = measuredUpstream(lakeId, upstreamMeasurements)
        val measuredUpstreamByLake = measuredUpstreamByLake(upstreamMeasurements, upstreamMeasured)
        val balance = reconstructBalance(lakeId, scope, upstreamMeasured)
        lakeMeasurementInProgress.remove(lakeId)
        val measurement = LakeMeasurement(scope, balance, measuredUpstreamByLake)
        lakeMeasurementCache[lakeId] = measurement
        return measurement
    }

    private fun incompleteClosureMeasurement(lakeId: String, scope: LakeScope): LakeMeasurement {
        val nodeId = "lake-node:$lakeId"
        val edges = graph.edges.filter { it.from == nodeId }
        val incomplete = IndependentLakeWaterBalanceReconstructor.reconstruct(
            IndependentLakeWaterBalanceEvidence(
                scope.expectedDirectInflow + scope.expectedUpstreamInflow,
                scope.measuredLocalInflow, scope.measuredPortInflow,
                scope.expectedUpstreamInflow, null,
                scope.expectedPrecipitation, scope.measuredPrecipitation,
                scope.expectedLosses, scope.measuredLosses,
                scope.expectedOutflow,
                graph.nodes.single { it.id == nodeId }.storageChangeM3PerYear,
                nodeId in graph.terminals, false,
                edges.singleOrNull()?.to?.let { target -> graph.nodes.any { it.id == target } } == true,
                edges.size
            )
        )
        return LakeMeasurement(scope, incomplete, emptyMap())
    }

    private fun upstreamMeasurements(lakeId: String): List<Pair<EffectiveFlowEdge, LakeMeasurement>> {
        val nodeId = "lake-node:$lakeId"
        val incomingLakeEdges = graph.edges.filter { it.to == nodeId && it.from.startsWith("lake-node:") }
        return incomingLakeEdges.map { edge ->
            edge to independentlyMeasureLake(edge.from.removePrefix("lake-node:"))
        }
    }

    private fun measuredUpstream(
        lakeId: String,
        upstreamMeasurements: List<Pair<EffectiveFlowEdge, LakeMeasurement>>
    ): Double? {
        val nodeId = "lake-node:$lakeId"
        val incomingLakeEdges = graph.edges.filter { it.to == nodeId && it.from.startsWith("lake-node:") }
        return when {
            incomingLakeEdges.isEmpty() -> 0.0
            incomingLakeEdges.map { it.from }.toSet().size != incomingLakeEdges.size -> null
            upstreamMeasurements.all { (_, measurement) ->
                measurement.balance.passed && measurement.balance.measuredOutflowM3PerYear != null
            } -> upstreamMeasurements.sumOf { (_, measurement) -> measurement.balance.measuredOutflowM3PerYear!! }
            else -> null
        }
    }

    private fun measuredUpstreamByLake(
        upstreamMeasurements: List<Pair<EffectiveFlowEdge, LakeMeasurement>>,
        upstreamMeasured: Double?
    ): Map<String, Double> = if (upstreamMeasured != null) upstreamMeasurements.associate { (edge, measurement) ->
        edge.from.removePrefix("lake-node:") to measurement.balance.measuredOutflowM3PerYear!!
    } else emptyMap()

    private fun reconstructBalance(lakeId: String, scope: LakeScope, upstreamMeasured: Double?): IndependentLakeWaterBalanceResult {
        val nodeId = "lake-node:$lakeId"
        val outgoing = graph.edges.filter { it.from == nodeId }
        val terminal = nodeId in graph.terminals
        val actualOutletMeasurements = results.values.asSequence()
            .filter { it.region in scope.requiredRegions }
            .mapNotNull { it.lakeSpillwayOutflowM3PerYear[lakeId] }.distinct().toList()
        val evidence = IndependentLakeWaterBalanceEvidence(
            expectedInflowM3PerYear = scope.expectedDirectInflow + scope.expectedUpstreamInflow,
            measuredLocalTerrestrialInflowM3PerYear = scope.measuredLocalInflow,
            measuredPhysicalPortInflowM3PerYear = scope.measuredPortInflow,
            expectedUpstreamLakeInflowM3PerYear = scope.expectedUpstreamInflow,
            measuredUpstreamLakeInflowM3PerYear = upstreamMeasured,
            expectedLakePrecipitationM3PerYear = scope.expectedPrecipitation,
            measuredLakePrecipitationM3PerYear = scope.measuredPrecipitation,
            expectedLakeLossesM3PerYear = scope.expectedLosses,
            measuredLakeLossesM3PerYear = scope.measuredLosses,
            expectedOutflowM3PerYear = scope.expectedOutflow,
            supportedStorageChangeM3PerYear = graph.nodes.single { it.id == nodeId }.storageChangeM3PerYear,
            terminalLake = terminal,
            dependencyClosureComplete = scope.externalRegions.isEmpty() && scope.failedRegions.isEmpty() && upstreamMeasured != null,
            outletDestinationResolved = outgoing.size == 1 && graph.nodes.any { it.id == outgoing.single().to } &&
                outletRouteResolved(lakeId, scope, outgoing),
            outgoingEdgeCount = outgoing.size,
            measuredOutletDischargeM3PerYear = actualOutletMeasurements.singleOrNull()
        )
        return IndependentLakeWaterBalanceReconstructor.reconstruct(evidence)
    }

    private fun outletRouteResolved(
        lakeId: String,
        scope: LakeScope,
        outgoing: List<EffectiveFlowEdge>
    ): Boolean {
        val outletEdge = outgoing.singleOrNull() ?: return false
        return results.values.asSequence()
            .filter { it.region in scope.requiredRegions }.any { result ->
                result.regionalLakeGraph?.edges.orEmpty().any { edge ->
                    edge.id == outletEdge.id && edge.toNode == outletEdge.to &&
                        edge.kind in setOf(
                            RegionalLakeEdgeKind.SPILLWAY_OUTFLOW,
                            RegionalLakeEdgeKind.LAKE_CASCADE
                        )
                }
            }
    }

    /** Sums locally routed terrestrial runoff reaching a generated logical lake terminal. */
    fun localSourceRunoffRoutedToLake(result: RegionalTerrainResult, lakeId: String): Double {
        val terminalLakeByCell = terminalLakeByCell(result)
        if (terminalLakeByCell.isEmpty()) return 0.0
        fun terminal(start: Int): Int? = drainageTerminal(result, start)
        return result.localNetRunoffM3PerYear.indices.sumOf { source ->
            val runoff = result.localNetRunoffM3PerYear[source]
            if (runoff <= 0.0) return@sumOf 0.0
            if (terminal(source)?.let(terminalLakeByCell::get) == lakeId) runoff else 0.0
        }
    }

    /** Keeps spatial port flows separate and includes only ports whose local route reaches this lake. */
    fun incomingPortFlowsRoutedToLake(result: RegionalTerrainResult, lakeId: String): Pair<Double, Double> {
        val terminalLakeByCell = terminalLakeByCell(result)
        val incoming = result.physicalBoundaryPorts.filter { port ->
            port.direction == "IN" &&
                drainageTerminal(result, port.routingEntryChildCell)?.let(terminalLakeByCell::get) == lakeId
        }
        return incoming.sumOf { result.actualBoundaryFlowByPort[it.crossingId] ?: 0.0 } to
            incoming.sumOf { result.expectedBoundaryFlowByPort[it.crossingId] ?: 0.0 }
    }

    private fun terminalLakeByCell(result: RegionalTerrainResult): Map<Int, String> =
        result.regionalLakeGraph?.edges.orEmpty()
            .filter { it.kind == RegionalLakeEdgeKind.SHORELINE_INFLOW }
            .associate { it.fromNode.removePrefix("cell:").toInt() to it.toNode.removePrefix("lake-node:") }

    private fun drainageTerminal(result: RegionalTerrainResult, start: Int): Int? {
        val seen = hashSetOf<Int>()
        var at = start
        while (at in result.drainage.downstream.indices && seen.add(at)) {
            val next = result.drainage.downstream[at]
            if (next < 0) return at
            at = next
        }
        return null
    }
}
