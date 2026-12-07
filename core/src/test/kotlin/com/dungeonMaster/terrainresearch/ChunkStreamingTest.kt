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
            estimatedBytes = { 2_048L })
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

    @Test fun `real seed 24301 chunk materializes asynchronously in supported region`() {
        val provider = CachedRegionalTerrainProvider(seed = 24301L, mapSize = 5_600, cacheCapacity = 2)
        val l1 = L1SpatialContract(provider, "seed:24301", "regional-terrain-v1|250m")
        val materializer = ExperimentalChunkGenerator(l1, ChunkConfig(chunkSizeM = 250, sampleSpacingM = 25))
        val manager = ChunkStreamingManager(materializer, ChunkStreamingConfig(worldExtentM = 350_000.0, chunkSizeM = 250,
            sampleSpacingM = 25, maximumActiveChunks = 4, maximumPrefetchChunks = 0,
            maximumQueuedRequests = 4, maximumCachedChunks = 4, estimatedSnapshotBudgetBytes = 1_000_000L))
        try {
            val begin = System.nanoTime()
            manager.updateInterest(InterestSourceId("integration-camera"),
                SpatialInterest(WorldPosition(168_125.0, 312_125.0), 0, 0, prefetchEnabled = false))
            val schedulingNanos = System.nanoTime() - begin
            assertTrue(schedulingNanos < TimeUnit.SECONDS.toNanos(1), "interest update blocked on materialization")
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
            val updateNanos = ArrayList<Long>()
            while (manager.statistics().completedRequests == 0L && manager.statistics().failedRequests == 0L && System.nanoTime() < deadline) {
                val updateStart = System.nanoTime(); manager.update(); updateNanos += System.nanoTime() - updateStart; Thread.yield()
            }
            manager.update()
            val view = manager.lifecycle().single()
            assertEquals(ChunkMaterializationState.ACTIVE, view.state, "${view.failure} ${manager.statistics()}")
            assertEquals("PASS", view.snapshot?.qualificationStatuses?.get(RegionId(10, 19)))
            val sortedUpdates = updateNanos.sorted()
            val updateP95 = sortedUpdates.getOrNull((sortedUpdates.size * .95).toInt().coerceAtMost(sortedUpdates.lastIndex)) ?: 0L
            val updateMax = sortedUpdates.maxOrNull() ?: 0L
            println("STREAMING_REAL seed=24301 region=(10,19) scheduling_ms=${schedulingNanos / 1e6} materialization_ms=${manager.statistics().lastMaterializationNanos / 1e6} update_samples=${updateNanos.size} update_p95_ms=${updateP95 / 1e6} update_max_ms=${updateMax / 1e6} source=${view.snapshot?.qualificationStatuses} streaming=${manager.statistics()} provider_cache=${provider.cacheStatistics()}")
        } finally { manager.close() }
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
