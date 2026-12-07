package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.runtime.streaming.ChunkCandidateSelector
import com.dungeonMaster.runtime.streaming.ChunkRequestCandidate
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ChunkStreamingTest {
    private class FakeMaterializer(
        override val config: ChunkConfig = ChunkConfig(250, 25),
        private val action: (ChunkKey) -> ExperimentalChunkSnapshot = ::snapshot
    ) : ChunkMaterializer {
        override fun identityContext() = "test-world" to "test-config"
        override fun generate(key: ChunkKey) = action(key)
    }

    @Test fun `interior interest selects square active and prefetch footprints`() {
        val manager = manager()
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(5_000.0, 5_000.0)))
            val stats = manager.statistics()
            assertEquals(25, stats.requiredChunks)
            assertEquals(24, stats.prefetchCandidates)
            assertTrue(stats.queuedRequests <= 128)
            assertTrue(stats.inFlightTasks <= 1)
        } finally { manager.close() }
    }

    @Test fun `required chunks deferred by queue cap finish without another interest update`() {
        val manager = manager(FakeMaterializer(), ChunkStreamingConfig(worldExtentM = 2_000.0, chunkSizeM = 250, sampleSpacingM = 25,
            maximumActiveChunks = 4, maximumPrefetchChunks = 0, maximumQueuedRequests = 1, maximumCachedChunks = 4))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 1, 1, prefetchEnabled = false))
            awaitCondition({ manager.update(); manager.statistics().completedRequests == 4L })
            assertEquals(4, manager.activeChunks().size)
            assertTrue(manager.statistics().deferredCandidates >= 0)
        } finally { manager.close() }
    }

    @Test fun `required chunks that remain in prefetch lose active residency`() {
        val manager = manager(FakeMaterializer(), config(radius = 0))
        val id = InterestSourceId("camera")
        try {
            manager.updateInterest(id, SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 1))
            awaitCondition({ manager.update(); manager.activeChunks().size == 1 })
            manager.updateInterest(id, SpatialInterest(WorldPosition(1_250.0, 1_000.0), 0, 1))
            assertTrue(manager.activeChunks().none { it.identity.key == ChunkKey(4, 4) })
            assertEquals(ChunkMaterializationState.CACHED, manager.lifecycle().first { it.key.chunk == ChunkKey(4, 4) }.state)
        } finally { manager.close() }
    }

    @Test fun `closed maximum world coordinate maps to final valid chunk`() {
        val manager = manager(FakeMaterializer(), ChunkStreamingConfig(worldExtentM = 1_025.0, chunkSizeM = 250, sampleSpacingM = 25,
            maximumActiveChunks = 1, maximumPrefetchChunks = 0, maximumQueuedRequests = 1, maximumCachedChunks = 1))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_025.0, 1_025.0), 0, 0, prefetchEnabled = false))
            assertEquals(ChunkKey(4, 4), manager.lifecycle().single().key.chunk)
        } finally { manager.close() }
    }

    @Test fun `application statistics do not call a blocking provider telemetry accessor`() {
        val telemetryStarted = CountDownLatch(1)
        val releaseTelemetry = CountDownLatch(1)
        val materializer = object : ChunkMaterializer {
            override val config = ChunkConfig(250, 25)
            override fun identityContext() = "test-world" to "test-config"
            override fun generate(key: ChunkKey) = snapshot(key)
            override fun providerCacheStatistics(): RegionCacheStatistics? {
                telemetryStarted.countDown()
                releaseTelemetry.await(2, TimeUnit.SECONDS)
                return null
            }
        }
        val manager = manager(materializer, config(radius = 0))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
            assertTrue(telemetryStarted.await(1, TimeUnit.SECONDS))
            val start = System.nanoTime()
            assertEquals(1, manager.statistics().inFlightTasks)
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 100)
        } finally { releaseTelemetry.countDown(); manager.close() }
    }

    @Test fun `bounded completion publication backpressures the next worker request`() {
        val generated = AtomicInteger()
        val manager = manager(FakeMaterializer(action = { key -> generated.incrementAndGet(); snapshot(key) }),
            ChunkStreamingConfig(worldExtentM = 10_000.0, chunkSizeM = 250, sampleSpacingM = 25,
                maximumActiveChunks = 2, maximumPrefetchChunks = 0, maximumQueuedRequests = 2,
                maximumCachedChunks = 2, estimatedSnapshotBudgetBytes = 10_000L))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0),
                activeRadiusChunks = 1, prefetchRadiusChunks = 1, prefetchEnabled = false))
            awaitCondition { manager.statistics().pendingCompletions == 1 }
            assertEquals(1, manager.statistics().pendingCompletions)
            assertEquals(1, manager.statistics().inFlightTasks)
            assertEquals(1, generated.get(), "second materialization must wait until the coordinator publishes the first")
            manager.update()
            awaitCondition { generated.get() == 2 || manager.statistics().failedRequests > 0L }
            assertEquals(2, generated.get())
            assertTrue(manager.statistics().pendingCompletions <= 1)
        } finally { manager.close() }
    }

    @Test fun `explicit request aging prevents a lower priority candidate from starving`() {
        val key = MaterializationRequestKey("world", "config", "source", "partition", ChunkKey(0, 0),
            25, "spatial-v1", "surface-v1", 25.0, "baseline")
        fun candidate(priority: InterestPriority, age: Int, tie: String) = ChunkRequestCandidate(
            key, required = false, distanceSquared = 1.0, consumerPriority = priority.rank,
            tieBreakKey = tie, queuedAtNanos = 100L, agingRank = age)
        val order = ChunkCandidateSelector.candidateOrder()
        assertTrue(order.compare(candidate(InterestPriority.URGENT, 0, "urgent"),
            candidate(InterestPriority.BACKGROUND, 0, "background")) < 0)
        assertTrue(order.compare(candidate(InterestPriority.BACKGROUND, 6, "aged"),
            candidate(InterestPriority.NORMAL, 0, "normal")) < 0)
        assertTrue(order.compare(candidate(InterestPriority.NORMAL, 0, "a"),
            candidate(InterestPriority.NORMAL, 0, "b")) < 0)

        val started = java.util.concurrent.LinkedBlockingQueue<ChunkKey>()
        val release = CountDownLatch(1)
        val manager = manager(FakeMaterializer(action = { chunk -> started.put(chunk); release.await(2, TimeUnit.SECONDS); snapshot(chunk) }),
            ChunkStreamingConfig(worldExtentM = 10_000.0, chunkSizeM = 250, sampleSpacingM = 25,
                maximumActiveChunks = 4, maximumPrefetchChunks = 0, maximumQueuedRequests = 4,
                maximumCachedChunks = 4, estimatedSnapshotBudgetBytes = 10_000L))
        try {
            manager.setSchedulingPaused(true)
            manager.updateInterest(InterestSourceId("first"), SpatialInterest(WorldPosition(1_000.0, 1_000.0),
                0, 0, priority = InterestPriority.NORMAL, prefetchEnabled = false))
            manager.updateInterest(InterestSourceId("second"), SpatialInterest(WorldPosition(2_000.0, 2_000.0),
                0, 0, priority = InterestPriority.IMPORTANT, prefetchEnabled = false))
            manager.updateInterest(InterestSourceId("first"), SpatialInterest(WorldPosition(1_000.0, 1_000.0),
                0, 0, priority = InterestPriority.URGENT, prefetchEnabled = false))
            manager.setSchedulingPaused(false)
            assertEquals(ChunkKey(4, 4), started.poll(1, TimeUnit.SECONDS), "updated urgent interest must reprioritize queued work")
        } finally { release.countDown(); manager.close() }
    }

    @Test fun `close initiates promptly and worker eventually terminates without late activation`() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val generator = FakeMaterializer(action = { key ->
            started.countDown()
            try { release.await(2, TimeUnit.SECONDS) } catch (_: InterruptedException) { release.await(2, TimeUnit.SECONDS) }
            snapshot(key)
        })
        val manager = manager(generator, config(radius = 0))
        manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
        assertTrue(started.await(1, TimeUnit.SECONDS))
        val start = System.nanoTime()
        manager.close()
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 100)
        assertTrue(manager.activeChunks().isEmpty())
        release.countDown()
        assertTrue(manager.awaitTermination(2, TimeUnit.SECONDS))
        assertEquals(0, manager.statistics().pendingCompletions)
        assertEquals(0, manager.statistics().activeChunks)
        assertEquals(0, manager.statistics().cachedInactiveChunks)
        assertEquals(0L, manager.statistics().estimatedRetainedSnapshotBytes)
        assertEquals(0L, manager.statistics().reservedMaterializationBytes)
    }

    @Test fun `world edges clip requests and overlapping consumers share work`() {
        val generated = AtomicInteger()
        val gate = CountDownLatch(1)
        val started = CountDownLatch(1)
        val materializer = FakeMaterializer(action = { key ->
            generated.incrementAndGet(); started.countDown(); gate.await(2, TimeUnit.SECONDS); snapshot(key)
        })
        val manager = manager(materializer, ChunkStreamingConfig(worldExtentM = 350_000.0, chunkSizeM = 250, sampleSpacingM = 25,
            maximumActiveChunks = 64, maximumPrefetchChunks = 0, maximumQueuedRequests = 8, maximumCachedChunks = 4))
        try {
            val position = WorldPosition(349_999.0, 349_999.0)
            manager.updateInterest(InterestSourceId("one"), SpatialInterest(position, 2, 2, prefetchEnabled = false))
            assertTrue(started.await(1, TimeUnit.SECONDS))
            manager.updateInterest(InterestSourceId("two"), SpatialInterest(position, 2, 2, prefetchEnabled = false))
            assertEquals(9, manager.statistics().requiredChunks)
            assertTrue(manager.statistics().deduplicatedRequests > 0)
            assertTrue(manager.lifecycle().all { it.key.chunk.x >= 0 && it.key.chunk.y >= 0 })
            manager.removeInterest(InterestSourceId("one"))
            assertEquals(9, manager.statistics().requiredChunks)
            assertEquals(1, generated.get())
        } finally { gate.countDown(); manager.close() }
    }

    @Test fun `obsolete running result is discarded and never activated`() {
        val gate = CountDownLatch(1)
        val started = CountDownLatch(1)
        val done = CountDownLatch(1)
        val materializer = FakeMaterializer(action = { key ->
            started.countDown()
            try { gate.await(2, TimeUnit.SECONDS); snapshot(key) } finally { done.countDown() }
        })
        val manager = manager(materializer, config(radius = 0))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
            assertTrue(started.await(1, TimeUnit.SECONDS))
            manager.removeInterest(InterestSourceId("camera"))
            gate.countDown(); assertTrue(done.await(1, TimeUnit.SECONDS))
            awaitCondition({ manager.update(); manager.statistics().discardedStaleResults == 1L })
            assertTrue(manager.activeChunks().isEmpty())
            assertEquals(1, manager.statistics().obsoleteRunningRequests)
        } finally { gate.countDown(); manager.close() }
    }

    @Test fun `failure is explicit and not retried on each update`() {
        val attempts = AtomicInteger()
        val materializer = FakeMaterializer(action = { attempts.incrementAndGet(); error("fixture failure") })
        val manager = manager(materializer, config(radius = 0))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
            awaitCondition({ manager.update(); manager.statistics().failedRequests == 1L })
            repeat(10) { manager.update() }
            assertEquals(1, attempts.get())
            assertEquals(ChunkMaterializationState.FAILED, manager.lifecycle().single().state)
        } finally { manager.close() }
    }

    @Test fun `snapshot from a different spatial chunk identity is rejected`() {
        val manager = manager(FakeMaterializer(action = { key -> snapshot(ChunkKey(key.x + 1, key.y)) }), config(radius = 0))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0),
                0, 0, prefetchEnabled = false))
            awaitCondition { manager.update(); manager.statistics().failedRequests == 1L }
            assertEquals(ChunkMaterializationState.FAILED, manager.lifecycle().single().state)
            assertEquals("Materialized identity mismatch", manager.lifecycle().single().failure)
            assertTrue(manager.activeChunks().isEmpty())
        } finally { manager.close() }
    }

    @Test fun `queued requests cancel when final interest is removed while paused`() {
        val manager = manager(FakeMaterializer(), config(radius = 0))
        try {
            manager.setSchedulingPaused(true)
            val id = InterestSourceId("camera")
            val interest = SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false)
            manager.updateInterest(id, interest)
            assertEquals(1, manager.statistics().queuedRequests)
            manager.removeInterest(id)
            assertEquals(0, manager.statistics().queuedRequests)
            assertEquals(1, manager.statistics().cancelledQueuedRequests)
            manager.updateInterest(id, interest)
            assertEquals(1, manager.statistics().queuedRequests)
            manager.setSchedulingPaused(false)
            awaitCondition { manager.update(); manager.statistics().completedRequests == 1L }
            assertEquals(1, manager.activeChunks().size)
        } finally { manager.close() }
    }

    @Test fun `active request precedes prefetch and unsupported source remains restricted`() {
        val generatedKeys = java.util.concurrent.LinkedBlockingQueue<ChunkKey>()
        val gate = CountDownLatch(1)
        val started = CountDownLatch(1)
        val materializer = FakeMaterializer(action = { key ->
            generatedKeys.put(key); started.countDown(); gate.await(2, TimeUnit.SECONDS)
            snapshot(key, if (key == ChunkKey(4, 4)) "UNSATISFIED_CONSTRAINTS" else "PASS")
        })
        val manager = manager(materializer, config(radius = 2))
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 1))
            assertTrue(started.await(1, TimeUnit.SECONDS))
            assertEquals(ChunkKey(4, 4), generatedKeys.poll(1, TimeUnit.SECONDS))
            gate.countDown()
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (manager.statistics().completedRequests == 0L && System.nanoTime() < until) { manager.update(); Thread.yield() }
            assertEquals(ChunkMaterializationState.RESTRICTED,
                manager.lifecycle().first { it.key.chunk == ChunkKey(4, 4) }.state)
        } finally { gate.countDown(); manager.close() }
    }

    @Test fun `completed supported snapshot activates and deactivates into bounded cache`() {
        val manager = manager(FakeMaterializer(), config(radius = 0, maxCache = 1))
        try {
            val id = InterestSourceId("camera")
            manager.updateInterest(id, SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (manager.statistics().completedRequests == 0L && System.nanoTime() < until) { manager.update(); Thread.yield() }
            assertEquals(1L, manager.statistics().completedRequests, "${manager.statistics()} ${manager.lifecycle()}")
            assertEquals(1, manager.activeChunks().size)
            manager.updateInterest(id, SpatialInterest(WorldPosition(2_000.0, 2_000.0), 0, 0, prefetchEnabled = false))
            assertTrue(manager.statistics().cachedInactiveChunks <= 1)
            assertTrue(manager.statistics().estimatedRetainedSnapshotBytes >= 0)
        } finally { manager.close() }
    }

    @Test fun `inactive LRU evicts and deterministic return regenerates matching fingerprint`() {
        val generated = AtomicInteger()
        val manager = manager(FakeMaterializer(action = { key -> generated.incrementAndGet(); snapshot(key) }), config(radius = 0, maxCache = 1))
        val interest = InterestSourceId("camera")
        val fingerprints = mutableMapOf<ChunkKey, String>()
        try {
            val positions = listOf(WorldPosition(1_000.0, 1_000.0), WorldPosition(2_000.0, 2_000.0),
                WorldPosition(3_000.0, 3_000.0), WorldPosition(1_000.0, 1_000.0))
            positions.forEach { position ->
                manager.updateInterest(interest, SpatialInterest(position, 0, 0, prefetchEnabled = false))
                val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
                val priorCompleted = manager.statistics().completedRequests
                while (manager.statistics().completedRequests == priorCompleted && System.nanoTime() < until) { manager.update(); Thread.yield() }
                manager.update()
                val snapshot = manager.activeChunks().single()
                val previous = fingerprints.putIfAbsent(snapshot.identity.key, snapshot.contentRevision.fingerprint)
                if (previous != null) assertEquals(previous, snapshot.contentRevision.fingerprint)
            }
            assertTrue(manager.statistics().cacheEvictions >= 1)
            assertEquals(4, generated.get())
            assertTrue(manager.statistics().cachedInactiveChunks <= 1)
        } finally { manager.close() }
    }

    @Test fun `required activation evicts inactive cache before rejecting memory budget`() {
        val materializer = FakeMaterializer()
        val manager = ChunkStreamingManager(materializer, ChunkStreamingConfig(worldExtentM = 10_000.0,
            chunkSizeM = 250, sampleSpacingM = 25, maximumActiveChunks = 2, maximumPrefetchChunks = 0,
            maximumQueuedRequests = 4, maximumCachedChunks = 2, estimatedSnapshotBudgetBytes = 2_048L),
            estimatedBytes = { 2_048L }, estimatedRequestBytes = { 0L })
        try {
            val id = InterestSourceId("camera")
            manager.updateInterest(id, SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
            awaitCondition { manager.update(); manager.statistics().completedRequests == 1L }
            manager.updateInterest(id, SpatialInterest(WorldPosition(2_000.0, 2_000.0), 0, 0, prefetchEnabled = false))
            awaitCondition { manager.update(); manager.statistics().completedRequests == 2L }
            assertEquals(1, manager.activeChunks().size)
            assertEquals(0, manager.statistics().cachedInactiveChunks)
            assertEquals(1, manager.statistics().cacheEvictions)
            assertEquals(2_048L, manager.statistics().estimatedRetainedSnapshotBytes)
            assertEquals(0L, manager.statistics().failedRequests)
        } finally { manager.close() }
    }

    @Test fun `materialization reservation rejects work before generator execution`() {
        val generated = AtomicInteger()
        val manager = ChunkStreamingManager(FakeMaterializer(action = { key -> generated.incrementAndGet(); snapshot(key) }),
            ChunkStreamingConfig(worldExtentM = 10_000.0, chunkSizeM = 250, sampleSpacingM = 25,
                maximumActiveChunks = 1, maximumPrefetchChunks = 0, maximumQueuedRequests = 1,
                maximumCachedChunks = 0, estimatedSnapshotBudgetBytes = 2_048L),
            estimatedBytes = { 2_048L }, estimatedRequestBytes = { 2_049L })
        try {
            manager.updateInterest(InterestSourceId("camera"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0,
                prefetchEnabled = false))
            assertEquals(0, generated.get())
            assertEquals(1L, manager.statistics().failedRequests)
            assertEquals(0L, manager.statistics().reservedMaterializationBytes)
        } finally { manager.close() }
    }

    @Test fun `active snapshot ownership defers new work until consumer releases capacity`() {
        val generated = java.util.concurrent.CopyOnWriteArrayList<ChunkKey>()
        val manager = ChunkStreamingManager(FakeMaterializer(action = { key -> generated += key; snapshot(key) }),
            ChunkStreamingConfig(worldExtentM = 10_000.0, chunkSizeM = 250, sampleSpacingM = 25,
                maximumActiveChunks = 2, maximumPrefetchChunks = 0, maximumQueuedRequests = 2,
                maximumCachedChunks = 0, estimatedSnapshotBudgetBytes = 2_500L),
            estimatedBytes = { 2_048L }, estimatedRequestBytes = { 1_000L })
        val camera = InterestSourceId("camera")
        val secondCamera = InterestSourceId("second-camera")
        try {
            manager.updateInterest(camera, SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0, prefetchEnabled = false))
            awaitCondition { manager.update(); manager.activeChunks().size == 1 }
            manager.updateInterest(secondCamera, SpatialInterest(WorldPosition(2_000.0, 2_000.0), 0, 0, prefetchEnabled = false))
            awaitCondition { manager.statistics().deferredCandidates > 0 }
            assertEquals(listOf(ChunkKey(4, 4)), generated.toList())
            manager.removeInterest(camera)
            awaitCondition { manager.update(); manager.activeChunks().size == 1 && generated.contains(ChunkKey(8, 8)) }
            assertEquals(listOf(ChunkKey(4, 4), ChunkKey(8, 8)), generated.toList())
            assertEquals(0L, manager.statistics().failedRequests)
        } finally { manager.close() }
    }

    @Test fun `real seed 24301 streams stationary movement teleport boundary eviction and replacement headlessly`() {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 2)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val materializer = ExperimentalChunkGenerator(l1, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 25))
        val manager = ChunkStreamingManager(materializer, ChunkStreamingConfig(worldExtentM = 350_000.0, chunkSizeM = 250,
            sampleSpacingM = 25, maximumActiveChunks = 9, maximumPrefetchChunks = 0,
            maximumQueuedRequests = 1, maximumCachedChunks = 2, estimatedSnapshotBudgetBytes = 1_000_000L))
        val camera = InterestSourceId("integration-camera")
        val initial = SpatialInterest(WorldPosition(168_125.0, 312_125.0), 1, 1, prefetchEnabled = false)
        var initialFingerprint: String? = null
        var peakActive = 0
        var peakCached = 0
        var peakRetainedBytes = 0L
        fun observeMainRuntime() {
            val stats = manager.statistics()
            peakActive = maxOf(peakActive, stats.activeChunks)
            peakCached = maxOf(peakCached, stats.cachedInactiveChunks)
            peakRetainedBytes = maxOf(peakRetainedBytes, stats.estimatedRetainedSnapshotBytes)
        }
        fun awaitRealState(target: ChunkStreamingManager, message: String, condition: () -> Boolean) {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
            while (!condition()) {
                assertTrue(System.nanoTime() < deadline, "$message; ${target.statistics()} ${target.lifecycle()}")
                target.update()
                if (target === manager) observeMainRuntime()
                Thread.yield()
            }
        }
        try {
            val begin = System.nanoTime()
            manager.updateInterest(camera, initial)
            val schedulingNanos = System.nanoTime() - begin
            assertTrue(schedulingNanos < TimeUnit.SECONDS.toNanos(1), "interest update blocked on materialization")
            observeMainRuntime()
            var maximumDeferred = manager.statistics().deferredCandidates
            awaitRealState(manager, "stationary required footprint did not progress") {
                maximumDeferred = maxOf(maximumDeferred, manager.statistics().deferredCandidates)
                manager.statistics().completedRequests == 9L || manager.statistics().failedRequests > 0L
            }
            assertEquals(9, manager.activeChunks().size, "required work must finish without moving the interest")
            observeMainRuntime()
            assertEquals(9, manager.statistics().requiredChunks)
            assertTrue(maximumDeferred > 0)
            assertEquals(1, manager.statistics().queueHighWaterMark)
            assertTrue(manager.activeChunks().all { it.qualificationStatuses[RegionId(10, 19)] == "PASS" })

            val initialSnapshot = manager.activeChunks().single { it.identity.key == ChunkKey(672, 1_248) }
            val realSurface = ReconstructedGameplayTerrainSurface(initialSnapshot, TerrainSurfaceConfig(seed = 24301L))
            val realHeight = realSurface.sampleHeight(initial.position)
            assertEquals(TerrainQueryStatus.AVAILABLE, realHeight.status)
            val realNormal = realSurface.sampleNormal(initial.position)
            assertEquals(TerrainQueryStatus.AVAILABLE, realNormal.status)
            assertEquals(TerrainQueryStatus.AVAILABLE,
                realSurface.intersectVertical(initial.position, realHeight.elevationM!! + 5.0).status)

            val shared = InterestSourceId("collision-interest")
            manager.updateInterest(shared, SpatialInterest(initial.position, 0, 0, prefetchEnabled = false))
            assertEquals(9, manager.activeChunks().size)
            manager.removeInterest(shared)
            assertEquals(9, manager.statistics().requiredChunks)
            initialFingerprint = initialSnapshot.contentRevision.fingerprint

            // Normal one-chunk movement, followed by a rapid one-chunk direction reversal.
            val east = initial.copy(position = WorldPosition(168_375.0, 312_125.0))
            manager.updateInterest(camera, east)
            awaitRealState(manager, "normal eastward movement did not publish its required center") {
                manager.activeChunks().any { it.identity.key == ChunkKey(673, 1_248) }
            }
            val cancellationsBeforeReversal = manager.statistics().cancelledQueuedRequests
            manager.updateInterest(camera, east.copy(position = WorldPosition(168_625.0, 312_125.0)))
            manager.updateInterest(camera, east)
            awaitRealState(manager, "direction reversal left the supported footprint incomplete") {
                manager.statistics().cancelledQueuedRequests > cancellationsBeforeReversal && manager.activeChunks().size == 9
            }

            // Cross the known 24301 boundary: region 10 is PASS and region 11 remains unsatisfied.
            manager.updateInterest(camera, SpatialInterest(WorldPosition(176_125.0, 312_125.0), 0, 0, prefetchEnabled = false))
            awaitRealState(manager, "restricted east-region chunk did not publish") {
                manager.lifecycle().any { it.key.chunk == ChunkKey(704, 1_248) && it.state == ChunkMaterializationState.RESTRICTED }
            }
            val restricted = manager.lifecycle().single { it.key.chunk == ChunkKey(704, 1_248) }
            assertEquals("UNSATISFIED_CONSTRAINTS", restricted.snapshot?.qualificationStatuses?.get(RegionId(11, 19)))

            manager.updateInterest(camera, SpatialInterest(initial.position, 0, 0, prefetchEnabled = false))
            awaitRealState(manager, "return to the supported region did not become active") {
                manager.activeChunks().any { it.identity.key == ChunkKey(672, 1_248) }
            }
            assertEquals(initialFingerprint, manager.activeChunks().single { it.identity.key == ChunkKey(672, 1_248) }
                .contentRevision.fingerprint)
            assertTrue(manager.statistics().cacheEvictions > 0L)

            val finalStats = manager.statistics()
            assertTrue(finalStats.queueHighWaterMark <= 1)
            assertTrue(finalStats.estimatedRetainedSnapshotBytes <= 1_000_000L)
            val providerStats = provider.cacheStatistics()
            assertTrue(providerStats.currentEntries <= providerStats.capacity)
            assertEquals(9, peakActive)
            println("STREAMING_REAL seed=24301 supported=(10,19) restricted=(11,19) scheduling_ms=${schedulingNanos / 1e6} completed=${finalStats.completedRequests} stale=${finalStats.discardedStaleResults} queue_high=${finalStats.queueHighWaterMark} peak_active=$peakActive peak_cached=$peakCached peak_retained_bytes=$peakRetainedBytes cache_evictions=${finalStats.cacheEvictions} provider_cache=$providerStats")
        } finally { manager.close() }

        assertTrue(manager.awaitTermination(5, TimeUnit.SECONDS))
        val expectedFingerprint = checkNotNull(initialFingerprint)
        val replacement = ChunkStreamingManager(materializer, ChunkStreamingConfig(worldExtentM = 350_000.0, chunkSizeM = 250,
            sampleSpacingM = 25, maximumActiveChunks = 1, maximumPrefetchChunks = 0,
            maximumQueuedRequests = 1, maximumCachedChunks = 1, estimatedSnapshotBudgetBytes = 1_000_000L))
        try {
            replacement.updateInterest(InterestSourceId("replacement-runtime"),
                SpatialInterest(initial.position, 0, 0, prefetchEnabled = false))
            awaitRealState(replacement, "replacement runtime did not materialize the canonical snapshot") {
                replacement.statistics().completedRequests == 1L || replacement.statistics().failedRequests > 0L
            }
            assertEquals(ChunkMaterializationState.ACTIVE, replacement.lifecycle().single().state)
            assertEquals(expectedFingerprint, replacement.activeChunks().single().contentRevision.fingerprint)
        } finally { replacement.close() }
        assertTrue(replacement.awaitTermination(5, TimeUnit.SECONDS))
    }

    @Test fun `request key separates materialization configurations`() {
        val manager = manager(FakeMaterializer(), config(radius = 0))
        try {
            manager.updateInterest(InterestSourceId("a"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0,
                materializationProfile = "coarse", prefetchEnabled = false))
            manager.updateInterest(InterestSourceId("b"), SpatialInterest(WorldPosition(1_000.0, 1_000.0), 0, 0,
                materializationProfile = "fine", prefetchEnabled = false))
            assertEquals(2, manager.lifecycle().size)
            assertEquals(setOf("coarse", "fine"), manager.lifecycle().map { it.key.profile }.toSet())
            val coarse = manager.lifecycle().first { it.key.profile == "coarse" }.key
            val fine = manager.lifecycle().first { it.key.profile == "fine" }.key
            assertEquals(coarse.snapshotIdentity().canonicalSurface, fine.snapshotIdentity().canonicalSurface)
            assertNotEquals(coarse.snapshotIdentity(), fine.snapshotIdentity())
        } finally { manager.close() }
    }

    @Test fun `changed source revision changes canonical materialized identity`() {
        val base = MaterializationRequestKey("world", "config", "source-r1", "square:250m@0,0",
            ChunkKey(4, 7), 25, "spatial-v1", "surface-v1", 25.0, "baseline")
        val changedSource = base.copy(authoritativeContextRevision = "source-r2")
        val changedWorld = base.copy(worldId = "other-world")
        assertNotEquals(base.snapshotIdentity(), changedSource.snapshotIdentity())
        assertNotEquals(base.snapshotIdentity().canonicalSurface, changedWorld.snapshotIdentity().canonicalSurface)
        assertEquals(base.snapshotIdentity(), base.copy().snapshotIdentity())
    }

    @Test fun `prefetch profile does not become required through another profiles interest`() {
        val manager = manager(FakeMaterializer(), ChunkStreamingConfig(worldExtentM = 10_000.0,
            chunkSizeM = 250, sampleSpacingM = 25, maximumActiveChunks = 4, maximumPrefetchChunks = 16,
            maximumQueuedRequests = 32, maximumCachedChunks = 16, estimatedSnapshotBudgetBytes = 1_000_000L))
        try {
            manager.updateInterest(InterestSourceId("prefetch-consumer"), SpatialInterest(WorldPosition(1_000.0, 1_000.0),
                activeRadiusChunks = 0, prefetchRadiusChunks = 1, materializationProfile = "prefetch-profile"))
            manager.updateInterest(InterestSourceId("required-consumer"), SpatialInterest(WorldPosition(1_250.0, 1_000.0),
                activeRadiusChunks = 0, prefetchRadiusChunks = 0, materializationProfile = "required-profile", prefetchEnabled = false))

            awaitCondition {
                manager.update()
                manager.lifecycle().any { it.key.chunk == ChunkKey(5, 4) && it.key.profile == "prefetch-profile" && it.state == ChunkMaterializationState.CACHED }
            }
            assertTrue(manager.lifecycle().any { it.key.chunk == ChunkKey(5, 4) && it.key.profile == "required-profile" && it.state == ChunkMaterializationState.ACTIVE })
            assertTrue(manager.lifecycle().none { it.key.chunk == ChunkKey(5, 4) && it.key.profile == "prefetch-profile" && it.state == ChunkMaterializationState.ACTIVE })
        } finally { manager.close() }
    }

    private fun manager(materializer: ChunkMaterializer = FakeMaterializer(), config: ChunkStreamingConfig = config()) =
        ChunkStreamingManager(materializer, config, estimatedBytes = { 2048L })
    private fun config(radius: Int = 2, maxCache: Int = 128) = ChunkStreamingConfig(
        worldExtentM = 10_000.0, chunkSizeM = 250, sampleSpacingM = 25, maximumActiveChunks = 64,
        maximumPrefetchChunks = 64, maximumQueuedRequests = 128, maximumCachedChunks = maxCache,
        estimatedSnapshotBudgetBytes = 1_000_000L)

    private fun awaitCondition(condition: () -> Boolean) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition()) {
            assertTrue(System.nanoTime() < until, "condition did not settle")
            Thread.yield()
        }
    }

    companion object {
        private fun snapshot(key: ChunkKey, status: String = "PASS"): ExperimentalChunkSnapshot {
            val identity = ChunkSpatialIdentity("test-world", "test-config", key, partitionId = "square:250m@0,0")
            val bounds = SpatialBounds(key.x * 250.0, key.y * 250.0, key.x * 250.0 + 250, key.y * 250.0 + 250)
            val region = RegionId(0, 0)
            val revision = ChunkContentRevision("test", emptyList(), "fingerprint-${key.x}-${key.y}")
            val data = ExperimentalChunkSnapshotData(identity, bounds,
                SnapshotRegionQualifications(emptyList(), emptyList(), mapOf(region to status)),
                SnapshotGridData(SnapshotGridGeometry(25, 1, 1, doubleArrayOf(key.x * 250.0), doubleArrayOf(key.y * 250.0)),
                    SnapshotElevationValues(doubleArrayOf(1.0), doubleArrayOf(1.0)), listOf(region), listOf(status)),
                SnapshotFeatureData(emptyList(), emptyList(), emptyList(), emptyList(), TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M),
                SnapshotSourceProvenance(revision, null))
            return ExperimentalChunkSnapshot(data)
        }
    }
}
