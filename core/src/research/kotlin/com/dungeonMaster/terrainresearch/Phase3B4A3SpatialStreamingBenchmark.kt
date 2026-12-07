package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.runtime.streaming.ChunkStreamingConfig
import com.dungeonMaster.runtime.streaming.ChunkStreamingManager
import com.dungeonMaster.runtime.streaming.InterestSourceId
import com.dungeonMaster.runtime.streaming.SpatialInterest
import com.dungeonMaster.runtime.terrain.CachedRegionalTerrainProvider
import com.dungeonMaster.spatial.ChunkConfig
import com.dungeonMaster.spatial.ChunkMaterializer
import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ExperimentalChunkGenerator
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.spatial.L1SpatialContract
import com.dungeonMaster.spatial.WorldPosition
import com.dungeonMaster.terrain.ReconstructedGameplayTerrainSurface
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import java.lang.management.ManagementFactory
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/** Focused repeatable timing harness; it reuses one initialized regional world and avoids hydrology re-runs. */
object Phase3B4A3SpatialStreamingBenchmark {
    private const val WARMUPS = 5
    private const val SAMPLES = 31
    private const val REPETITIONS = 1_000
    @Volatile private var blackhole: Any? = null

    @JvmStatic
    fun main(args: Array<String>) {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 4)
        val spatial = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val generator = ExperimentalChunkGenerator(spatial, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 25))
        val position = WorldPosition(168_125.0, 312_125.0)
        val key = ChunkKey(672, 1_248)
        val region = RegionId(10, 19)
        val snapshot = generator.generate(key)
        val surface = ReconstructedGameplayTerrainSurface(snapshot, TerrainSurfaceConfig(seed = 24301L))
        val revision = System.getProperty("benchmark.revision", "unspecified")
        val runtime = ManagementFactory.getRuntimeMXBean()
        println("BENCHMARK_META revision=$revision seed=24301 region=$region chunk=$key os=${System.getProperty("os.name")}/${System.getProperty("os.arch")} processors=${Runtime.getRuntime().availableProcessors()} jvm=${System.getProperty("java.vm.name")}/${System.getProperty("java.version")} args=${runtime.inputArguments} warmups=$WARMUPS samples=$SAMPLES repetitions=$REPETITIONS context=one-initialized-provider-cache-capacity-4")
        println("BENCHMARK_SOURCE status=${snapshot.qualificationStatuses[region]} fingerprint=${snapshot.contentRevision.fingerprint} cells=${snapshot.width}x${snapshot.height} provider=${provider.cacheStatistics()}")

        provider.getRegion(region)
        measure("coordinate.regionAt", 100_000) { spatial.regionAt(position) }
        measure("provider.warmRegionLookup", REPETITIONS) { provider.getRegion(region) }
        measure("coordinate.elevationSample", 50_000) { spatial.sampleElevation(position) }
        measure("materialization.chunkGenerate", 1) { generator.generate(key) }
        check(surface.sampleHeight(WorldPosition(snapshot.bounds.minX + 125.0, snapshot.bounds.minY + 125.0)).status ==
            com.dungeonMaster.terrain.TerrainQueryStatus.AVAILABLE) { "Surface benchmark point must use supported in-bounds terrain" }
        measure("surface.heightAndNormal", 25_000) {
            val p = WorldPosition(snapshot.bounds.minX + (it % 250), snapshot.bounds.minY + ((it * 17) % 250))
            surface.sampleHeight(p) to surface.sampleNormal(p)
        }
        benchmarkInterestReconciliation(generator, position)
        benchmarkCacheLookup(snapshot, position, generator.config)
        benchmarkCompletionProcessing(snapshot, position, generator.config)
        benchmarkCompletionPublication(snapshot, position, generator.config)
        println("BENCHMARK_META_END provider=${provider.cacheStatistics()}")
    }

    private fun measure(name: String, operationsPerSample: Int, action: (Int) -> Any?) {
        repeat(WARMUPS) { runBatch(operationsPerSample, action) }
        val allocationBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val samples = ArrayList<Double>(SAMPLES)
        val allocations = ArrayList<Long>(SAMPLES)
        repeat(SAMPLES) {
            val thread = Thread.currentThread().id
            val beforeBytes = allocationBean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(thread) ?: -1L
            val start = System.nanoTime()
            runBatch(operationsPerSample, action)
            val elapsed = System.nanoTime() - start
            val afterBytes = allocationBean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(thread) ?: -1L
            samples += elapsed.toDouble() / operationsPerSample
            allocations += if (beforeBytes >= 0L && afterBytes >= beforeBytes) (afterBytes - beforeBytes) / operationsPerSample else -1L
        }
        printStats(name, samples, allocations)
    }

    private fun runBatch(count: Int, action: (Int) -> Any?) {
        var result: Any? = null
        repeat(count) { result = action(it) }
        blackhole = result
    }

    private fun benchmarkInterestReconciliation(generator: ExperimentalChunkGenerator, position: WorldPosition) {
        val manager = ChunkStreamingManager(generator, ChunkStreamingConfig(maximumActiveChunks = 4,
            maximumPrefetchChunks = 0, maximumQueuedRequests = 4, maximumCachedChunks = 4))
        val id = InterestSourceId("benchmark-interest")
        manager.setSchedulingPaused(true)
        val interest = SpatialInterest(position, activeRadiusChunks = 0, prefetchRadiusChunks = 0, prefetchEnabled = false)
        manager.updateInterest(id, interest)
        measure("streaming.interestReconcile", REPETITIONS) { manager.updateInterest(id, interest) }
        manager.close()
    }


    private fun benchmarkCacheLookup(
        snapshot: ExperimentalChunkSnapshot,
        position: WorldPosition,
        config: ChunkConfig
    ) {
        val materializer = object : ChunkMaterializer {
            override val config = config
            override fun identityContext() = snapshot.identity.worldId to snapshot.identity.configurationId
            override fun generate(key: ChunkKey) = snapshot
        }
        val manager = ChunkStreamingManager(materializer, ChunkStreamingConfig(maximumActiveChunks = 1,
            maximumPrefetchChunks = 0, maximumQueuedRequests = 2, maximumCachedChunks = 2))
        val id = InterestSourceId("benchmark-cache")
        val original = SpatialInterest(position, activeRadiusChunks = 0, prefetchRadiusChunks = 0, prefetchEnabled = false)
        val neighbor = SpatialInterest(WorldPosition(position.xMeters + config.chunkSizeM, position.yMeters),
            activeRadiusChunks = 0, prefetchRadiusChunks = 0, prefetchEnabled = false)
        try {
            manager.updateInterest(id, original)
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (manager.statistics().completedRequests == 0L && System.nanoTime() < until) {
                manager.update()
                Thread.yield()
            }
            check(manager.statistics().completedRequests == 1L)
            manager.setSchedulingPaused(true)
            repeat(WARMUPS) {
                manager.updateInterest(id, neighbor)
                manager.updateInterest(id, original)
            }
            val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
            val values = ArrayList<Double>(SAMPLES)
            val allocations = ArrayList<Long>(SAMPLES)
            repeat(SAMPLES) {
                manager.updateInterest(id, neighbor)
                val threadId = Thread.currentThread().id
                val beforeBytes = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(threadId) ?: -1L
                val start = System.nanoTime()
                manager.updateInterest(id, original)
                values += (System.nanoTime() - start).toDouble()
                val afterBytes = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(threadId) ?: -1L
                allocations += if (beforeBytes >= 0L && afterBytes >= beforeBytes) afterBytes - beforeBytes else -1L
            }
            check(manager.statistics().cacheHits >= WARMUPS + SAMPLES) { "Expected cached snapshot lookups: ${manager.statistics()}" }
            printStats("streaming.cacheLookup", values, allocations)
        } finally {
            manager.close()
            check(manager.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    private fun benchmarkCompletionPublication(
        snapshot: ExperimentalChunkSnapshot,
        position: WorldPosition,
        config: ChunkConfig
    ) {
        val materializer = object : ChunkMaterializer {
            override val config = config
            override fun identityContext() = snapshot.identity.worldId to snapshot.identity.configurationId
            override fun generate(key: ChunkKey) = snapshot
        }
        val elapsed = ArrayList<Double>(SAMPLES)
        val allocation = ArrayList<Long>(SAMPLES)
        repeat(WARMUPS + SAMPLES) { sampleIndex ->
            val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
            val threadId = Thread.currentThread().id
            val beforeBytes = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(threadId) ?: -1L
            val started = System.nanoTime()
            val manager = ChunkStreamingManager(materializer, ChunkStreamingConfig(maximumActiveChunks = 1,
                maximumPrefetchChunks = 0, maximumQueuedRequests = 1, maximumCachedChunks = 1))
            try {
                manager.updateInterest(InterestSourceId("benchmark-publication"),
                    SpatialInterest(position, activeRadiusChunks = 0, prefetchRadiusChunks = 0, prefetchEnabled = false))
                val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (manager.statistics().completedRequests == 0L && System.nanoTime() < until) {
                    manager.update()
                    java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MICROSECONDS.toNanos(100))
                }
                manager.update()
                check(manager.statistics().completedRequests == 1L) { "Fake materialization did not publish" }
                blackhole = manager.activeChunks().single().contentRevision.fingerprint
                val elapsedNanos = System.nanoTime() - started
                val afterBytes = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(threadId) ?: -1L
                if (sampleIndex >= WARMUPS) {
                    elapsed += elapsedNanos.toDouble()
                    allocation += if (beforeBytes >= 0L && afterBytes >= beforeBytes) afterBytes - beforeBytes else -1L
                }
            } finally {
                manager.close()
                check(manager.awaitTermination(2, TimeUnit.SECONDS))
            }
        }
        printStats("streaming.completionPublish.e2e", elapsed, allocation)
    }

    /** Times only coordinator update while a completed result is already waiting in the bounded queue. */
    private fun benchmarkCompletionProcessing(
        snapshot: ExperimentalChunkSnapshot,
        position: WorldPosition,
        config: ChunkConfig
    ) {
        val materializer = object : ChunkMaterializer {
            override val config = config
            override fun identityContext() = snapshot.identity.worldId to snapshot.identity.configurationId
            override fun generate(key: ChunkKey) = snapshot
        }
        val manager = ChunkStreamingManager(materializer, ChunkStreamingConfig(maximumActiveChunks = 1,
            maximumPrefetchChunks = 0, maximumQueuedRequests = 1, maximumCachedChunks = 1))
        val id = InterestSourceId("benchmark-completion-processing")
        val interest = SpatialInterest(position, activeRadiusChunks = 0, prefetchRadiusChunks = 0, prefetchEnabled = false)
        val threadId = Thread.currentThread().id
        val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val elapsed = ArrayList<Double>(SAMPLES)
        val allocations = ArrayList<Long>(SAMPLES)
        try {
            repeat(WARMUPS + SAMPLES) { sampleIndex ->
                manager.updateInterest(id, interest)
                val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (manager.statistics().pendingCompletions == 0 && System.nanoTime() < until) Thread.yield()
                check(manager.statistics().pendingCompletions == 1) { "Expected one bounded completion awaiting publication" }
                val beforeBytes = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(threadId) ?: -1L
                val started = System.nanoTime()
                manager.update()
                val elapsedNanos = System.nanoTime() - started
                val afterBytes = bean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(threadId) ?: -1L
                if (sampleIndex >= WARMUPS) {
                    elapsed += elapsedNanos.toDouble()
                    allocations += if (beforeBytes >= 0L && afterBytes >= beforeBytes) afterBytes - beforeBytes else -1L
                }
                check(manager.statistics().completedRequests == (sampleIndex + 1).toLong())
                manager.removeInterest(id)
                manager.clearEligibleInactiveCache()
            }
        } finally {
            manager.close()
            check(manager.awaitTermination(2, TimeUnit.SECONDS))
        }
        printStats("streaming.completionPublish.processing", elapsed, allocations)
    }

    private fun printStats(name: String, values: List<Double>, allocationBytes: List<Long>) {
        val ordered = values.sorted()
        val median = ordered[ordered.size / 2]
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        val sortedAllocation = allocationBytes.filter { it >= 0L }.sorted()
        val allocationMedian = sortedAllocation.getOrNull(sortedAllocation.size / 2) ?: -1L
        println("BENCHMARK_RESULT name=$name count=${values.size} median_ns=$median sd_ns=${sqrt(variance)} min_ns=${ordered.first()} max_ns=${ordered.last()} allocation_median_bytes=$allocationMedian")
    }
}
