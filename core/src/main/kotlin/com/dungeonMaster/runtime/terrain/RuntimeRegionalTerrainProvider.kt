package com.dungeonMaster.runtime.terrain

import com.dungeonMaster.generation.*
import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import java.util.LinkedHashMap
import java.util.concurrent.CompletableFuture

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
