package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.util.LinkedHashMap
import java.util.concurrent.CompletableFuture

/** Bounded synchronous access to L1 terrain built from one canonical world context. */
interface RegionalTerrainProvider {
    /** Returns an immutable access view; mutable numeric buffers are copied when requested. */
    fun getRegion(key: RegionId): RegionalTerrainSnapshot

    /** Removes one cached result so a later request regenerates it from the canonical context. */
    fun invalidate(key: RegionId): Boolean

    /** Clears all generated regions while retaining immutable world and contract data. */
    fun clearRegionCache()

    /** Returns aggregated cache and setup counters. */
    fun cacheStatistics(): RegionCacheStatistics

    /** Stable provider configuration fingerprint for request/cache isolation. */
    fun authoritativeContextRevision(): String = "provider-context-unspecified"

    /** Async-compatible boundary. The current provider serializes misses to protect shared context. */
    fun getRegionAsync(key: RegionId): CompletableFuture<RegionalTerrainSnapshot> =
        CompletableFuture.supplyAsync { getRegion(key) }
}

data class RegionCacheStatistics(
    val requests: Long,
    val hits: Long,
    val misses: Long,
    val generations: Long,
    val evictions: Long,
    val currentEntries: Int,
    val capacity: Int,
    val dependencyRegionsGenerated: Long,
    val worldInitializationNanos: Long,
    val conservativeHydrologyNanos: Long,
    val graphConstructionNanos: Long,
    val partitionConstructionNanos: Long,
    val spatialContractConstructionNanos: Long,
    val graphIdentityNanos: Long
)

/** Full identity of a reusable regional result; provider instances cannot cross these inputs. */
internal data class RegionCacheKey(
    val seed: Long,
    val mapSize: Int,
    val hydrologyConfig: HydrologyConfig,
    val regionSizeM: Double,
    val cellSizeM: Int,
    val regionalConfig: RegionalTerrainConfig,
    val algorithmVersion: String,
    val authoritativeHydrologyIdentity: String,
    val region: RegionId
)

/** Read-only facade over the cached result. Mutable arrays and nested collections are detached on access. */
class RegionalTerrainSnapshot internal constructor(private val value: RegionalTerrainResult) {
    private val elevationArrayCopyCount = java.util.concurrent.atomic.AtomicInteger()
    internal val elevationArrayCopiesForVerification: Int get() = elevationArrayCopyCount.get()
    val region: RegionId get() = value.region
    val status: String get() = value.status
    val qualificationScope: String get() = "regional-generation; independent lake closure not implied"
    val regionalMeasurementsComplete: Boolean get() = value.status == "PASS" && value.resolvedWaterLedger != null
    val bounds: OwnedRegionBounds get() = value.bounds
    val cellSizeM: Int get() = value.cellSizeM
    val width: Int get() = value.width
    val height: Int get() = value.height
    val graphIdentity: String get() = value.graphIdentity
    val message: String? get() = value.message
    val lakeIds: Set<String> get() = value.refinedLakeFootprints.keys.toSet()
    val unsupportedComponents: List<String>
        get() = if (regionalMeasurementsComplete) emptyList() else listOf(value.status, value.message ?: "regional measurements incomplete")

    fun originalElevationM(): DoubleArray { elevationArrayCopyCount.incrementAndGet(); return value.originalElevationM.copyOf() }
    fun conditionedElevationM(): DoubleArray { elevationArrayCopyCount.incrementAndGet(); return value.conditionedElevationM.copyOf() }
    /** Safe scalar reads avoid copying an entire regional raster for point queries. */
    fun originalAt(index: Int): Double = value.originalElevationM[index]
    fun conditionedAt(index: Int): Double = value.conditionedElevationM[index]
    fun precipitationM3PerYear(): DoubleArray = value.precipitationM3PerYear.copyOf()
    fun localNetRunoffM3PerYear(): DoubleArray = value.localNetRunoffM3PerYear.copyOf()
    fun downstream(): IntArray = value.drainage.downstream.copyOf()

    /** Narrow detached views avoid copying raster layers when spatial consumers only need detail geometry. */
    fun adaptiveRefinementPatches(): List<AdaptiveRefinementPatch> = java.util.Collections.unmodifiableList(
        value.adaptiveRefinementPatches.map { patch -> patch.copy(
            nodes = java.util.Collections.unmodifiableList(patch.nodes.map { node -> node.copy(
                sourceContributions = java.util.Collections.unmodifiableList(node.sourceContributions.toList())
            ) }),
            connectors = java.util.Collections.unmodifiableList(patch.connectors.toList())
        ) }
    )
    fun typedAdaptiveConnectorRoutes(): List<TypedAdaptiveConnectorRoute> = java.util.Collections.unmodifiableList(
        value.typedAdaptiveConnectorRoutes.map { it.copy(vertices = java.util.Collections.unmodifiableList(it.vertices.toList())) }
    )
    fun physicalBoundaryPorts(): List<RegionalPhysicalBoundaryPort> = java.util.Collections.unmodifiableList(
        value.physicalBoundaryPorts.map { port -> port.copy(
            intermediateRegions = java.util.Collections.unmodifiableList(port.intermediateRegions.toList()),
            adaptiveConnectorPath = java.util.Collections.unmodifiableList(port.adaptiveConnectorPath.toList())
        ) }
    )
    fun spatialBoundaryPorts(): List<SpatialBoundaryPort> = java.util.Collections.unmodifiableList(
        value.spatialFlowContract?.ports.orEmpty().map { it.copy() }
    )
    fun lakeFootprintCellIndices(): Map<String, Set<Int>> = java.util.Collections.unmodifiableMap(
        value.refinedLakeFootprints.mapValues { (_, fragment) -> java.util.Collections.unmodifiableSet(fragment.floodedCoverageByL1Cell.keys.toSet()) }
    )

    /** Returns a detached result with copied arrays and nested collections. */
    fun copyResult(): RegionalTerrainResult = value.copy(
        parentElevationM = value.parentElevationM.copyOf(),
        originalElevationM = value.originalElevationM.copyOf(),
        conditionedElevationM = value.conditionedElevationM.copyOf(),
        precipitationM3PerYear = value.precipitationM3PerYear.copyOf(),
        lossesM3PerYear = value.lossesM3PerYear.copyOf(),
        localNetRunoffM3PerYear = value.localNetRunoffM3PerYear.copyOf(),
        drainage = value.drainage.copy(
            downstream = value.drainage.downstream.copyOf(),
            conditionedElevationM = value.drainage.conditionedElevationM.copyOf(),
            accumulationM3PerYear = value.drainage.accumulationM3PerYear.copyOf(),
            terminalCells = value.drainage.terminalCells.toSet(),
            riverCells = value.drainage.riverCells.toSet(),
            nodeResidualM3PerYear = value.drainage.nodeResidualM3PerYear.copyOf()
        ),
        inheritedRiverCells = value.inheritedRiverCells.toSet(),
        actualBoundaryFlowByChild = value.actualBoundaryFlowByChild.toMap(),
        expectedBoundaryFlowByChild = value.expectedBoundaryFlowByChild.toMap(),
        parentCellToChild = value.parentCellToChild.toMap(),
        importedBoundaryFlowByChild = value.importedBoundaryFlowByChild.toMap(),
        importedBoundaryFlowByTransfer = value.importedBoundaryFlowByTransfer.toMap(),
        authoritativeDestinationByAnchor = value.authoritativeDestinationByAnchor.toMap(),
        mandatoryDownstream = value.mandatoryDownstream.toMap(),
        physicalSourceParentsByChild = value.physicalSourceParentsByChild.mapValues { it.value.toSet() },
        physicalBoundaryPorts = value.physicalBoundaryPorts.map { it.copy(
            intermediateRegions = it.intermediateRegions.toList(),
            adaptiveConnectorPath = it.adaptiveConnectorPath.toList()
        ) },
        actualBoundaryFlowByPort = value.actualBoundaryFlowByPort.toMap(),
        expectedBoundaryFlowByPort = value.expectedBoundaryFlowByPort.toMap(),
        transitPathCells = value.transitPathCells.toSet(),
        routingAnchorByChild = value.routingAnchorByChild?.copyOf(),
        expectedTerminalByChild = value.expectedTerminalByChild?.copyOf(),
        spatialFlowContract = value.spatialFlowContract?.copy(
            ports = value.spatialFlowContract.ports.toList(),
            transitSegments = value.spatialFlowContract.transitSegments.toList(),
            ownershipTransfers = value.spatialFlowContract.ownershipTransfers.map { it.detachedCopy() }
        ),
        adaptiveRefinementPatches = value.adaptiveRefinementPatches.map { patch -> patch.copy(
            nodes = patch.nodes.map { node -> node.copy(sourceContributions = node.sourceContributions.toList()) },
            connectors = patch.connectors.toList()
        ) },
        adaptiveFlowPaths = value.adaptiveFlowPaths.map { it.copy(
            path = it.path.toList(), coarseContinuationChildCells = it.coarseContinuationChildCells.toList()
        ) },
        typedAdaptiveConnectorRoutes = value.typedAdaptiveConnectorRoutes.map { it.copy(vertices = it.vertices.toList()) },
        sharedBoundaryElevationByCrossing = value.sharedBoundaryElevationByCrossing.toMap(),
        lakeInflowByTerminalCellM3PerYear = value.lakeInflowByTerminalCellM3PerYear.toMap(),
        lakeInflowByLakeM3PerYear = value.lakeInflowByLakeM3PerYear.toMap(),
        regionalLakeGraph = value.regionalLakeGraph?.copy(
            nodes = value.regionalLakeGraph.nodes.toSet(), edges = value.regionalLakeGraph.edges.toList()
        ),
        refinedLakeFootprints = value.refinedLakeFootprints.mapValues { (_, fragment) -> fragment.copy(
            floodedCoverageByL1Cell = fragment.floodedCoverageByL1Cell.toMap(),
            authoritativeParentFractions = fragment.authoritativeParentFractions.toMap(),
            physicalParentCells = fragment.physicalParentCells.toSet(),
            parentCellOwnership = fragment.parentCellOwnership.toMap()
        ) },
        lakeShorelines = value.lakeShorelines.mapValues { (_, shoreline) -> shoreline.copy(
            wetL1Cells = shoreline.wetL1Cells.toSet(),
            wetSubcellCoverage = shoreline.wetSubcellCoverage.toMap(),
            shorelineSegments = shoreline.shorelineSegments.toList(),
            submergedBedElevationM = shoreline.submergedBedElevationM.toMap(),
            bedCorrectionBySubcellM = shoreline.bedCorrectionBySubcellM.toMap(),
            bathymetryAuditBySubcell = shoreline.bathymetryAuditBySubcell.toMap(),
            terrainReconciliationCorrectionBySubcellM = shoreline.terrainReconciliationCorrectionBySubcellM.toMap(),
            terrainFloodMeasurement = shoreline.terrainFloodMeasurement?.copy(
                floodedCells = shoreline.terrainFloodMeasurement.floodedCells.toSet()
            ),
            fractionalCellPolygons = shoreline.fractionalCellPolygons.mapValues { it.value.toList() }
        ) },
        logicalDestinationByAnchor = value.logicalDestinationByAnchor.toMap(),
        lakeSpillwayOutflowM3PerYear = value.lakeSpillwayOutflowM3PerYear.toMap(),
        lakeSpillwayOutletChildByLake = value.lakeSpillwayOutletChildByLake.toMap(),
        lakeSpillwayOutletNodeByLake = value.lakeSpillwayOutletNodeByLake.toMap()
    )

    private fun PhysicalBoundaryTransfer.detachedCopy(): PhysicalBoundaryTransfer = copy(
        intermediateRegions = intermediateRegions.toList(), crossings = crossings.toList()
    )
}

/** Builds global immutable contracts once and bounds generated L1 results with an LRU cache. */
class CachedRegionalTerrainProvider(
    private val seed: Long,
    private val mapSize: Int = 5_600,
    private val hydrologyConfig: HydrologyConfig = HydrologyConfig(),
    private val regionSizeM: Double = 16_000.0,
    private val cellSizeM: Int = 250,
    private val regionalConfig: RegionalTerrainConfig = RegionalTerrainConfig(),
    private val cacheCapacity: Int = 8
) : RegionalTerrainProvider {
    private val publishedCacheStatistics = java.util.concurrent.atomic.AtomicReference<RegionCacheStatistics?>(null)
    private val lock = Any()
    private val world: com.dungeonMaster.generation.GeneratedWorld
    private val graph: EffectiveHydrologyGraphV1
    private val partition: RegionalPartitionResult
    private val inventory: List<PhysicalCellInventory>
    private val spatialContracts: Map<RegionId, RegionalSpatialFlowContract>
    private val graphIdentity: String
    private val contextRevision: String
    private val boundsByRegion: Map<RegionId, OwnedRegionBounds>
    private val cache = LinkedHashMap<RegionCacheKey, RegionalTerrainResult>(16, .75f, true)
    private var requests = 0L
    private var hits = 0L
    private var misses = 0L
    private var generations = 0L
    private var evictions = 0L
    private val worldInitializationNanos: Long
    private val conservativeHydrologyNanos: Long
    private val graphConstructionNanos: Long
    private val partitionConstructionNanos: Long
    private val spatialContractConstructionNanos: Long
    private val graphIdentityNanos: Long

    init {
        require(mapSize >= 96 && mapSize % 32 == 0)
        require(regionSizeM > 0.0 && cellSizeM in setOf(125, 250))
        require(cacheCapacity > 0)
        contextRevision = java.security.MessageDigest.getInstance("SHA-256").digest(
            listOf(seed, mapSize, hydrologyConfig, regionSizeM, cellSizeM, regionalConfig, "regional-terrain-v1")
                .joinToString("|").toByteArray(java.nio.charset.StandardCharsets.UTF_8)
        ).joinToString("") { "%02x".format(it) }
        val started = System.nanoTime()
        world = WorldModelGenerator(mapSize / 32).generate(WorldSeed(seed), hydrologyConfig)
        worldInitializationNanos = System.nanoTime() - started
        var stage = System.nanoTime()
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, hydrologyConfig)
        conservativeHydrologyNanos = System.nanoTime() - stage
        stage = System.nanoTime()
        graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, hydrologyConfig)
        graphConstructionNanos = System.nanoTime() - stage
        stage = System.nanoTime()
        partition = ConservativeRegionPartitioner.partition(graph, inventory, regionSizeM, seed = seed)
        partitionConstructionNanos = System.nanoTime() - stage
        stage = System.nanoTime()
        spatialContracts = SpatialTransferProjector.project(partition)
        spatialContractConstructionNanos = System.nanoTime() - stage
        stage = System.nanoTime()
        graphIdentity = RegionalTerrainGenerator.graphIdentity(graph)
        graphIdentityNanos = System.nanoTime() - stage
        boundsByRegion = partition.ownership.bounds.associateBy { it.id }
    }

    override fun authoritativeContextRevision(): String = contextRevision

    override fun getRegion(key: RegionId): RegionalTerrainSnapshot = synchronized(lock) {
        requests++
        val cacheKey = RegionCacheKey(seed, mapSize, hydrologyConfig, regionSizeM, cellSizeM,
            regionalConfig, "regional-terrain-v1", graphIdentity, key)
        cache[cacheKey]?.let {
            hits++
            return@synchronized RegionalTerrainSnapshot(it).also { publishCacheStatistics() }
        }
        misses++
        val bounds = boundsByRegion[key] ?: throw IllegalArgumentException("Unknown region $key")
        val result = RegionalTerrainGenerator.generate(
            world, bounds, regionSizeM, cellSizeM, graph, partition, inventory, regionalConfig,
            precomputedSpatialContracts = spatialContracts,
            precomputedGraphIdentity = graphIdentity
        )
        generations++
        cache[cacheKey] = result
        if (cache.size > cacheCapacity) {
            val eldest = cache.entries.iterator()
            eldest.next()
            eldest.remove()
            evictions++
        }
        RegionalTerrainSnapshot(result).also { publishCacheStatistics() }
    }

    override fun invalidate(key: RegionId): Boolean = synchronized(lock) {
        val cacheKey = RegionCacheKey(seed, mapSize, hydrologyConfig, regionSizeM, cellSizeM,
            regionalConfig, "regional-terrain-v1", graphIdentity, key)
        (cache.remove(cacheKey) != null).also { publishCacheStatistics() }
    }
    override fun clearRegionCache() = synchronized(lock) { cache.clear(); publishCacheStatistics() }

    /** Returns the last completed immutable telemetry publication; it may lag an in-progress generation. */
    override fun cacheStatistics(): RegionCacheStatistics = publishedCacheStatistics.get() ?: RegionCacheStatistics(
        0, 0, 0, 0, 0, 0, cacheCapacity,
        0, worldInitializationNanos, conservativeHydrologyNanos, graphConstructionNanos,
        partitionConstructionNanos, spatialContractConstructionNanos, graphIdentityNanos)

    private fun publishCacheStatistics() {
        publishedCacheStatistics.set(RegionCacheStatistics(requests, hits, misses, generations, evictions, cache.size, cacheCapacity,
            generations, worldInitializationNanos, conservativeHydrologyNanos, graphConstructionNanos,
            partitionConstructionNanos, spatialContractConstructionNanos, graphIdentityNanos))
    }
}
