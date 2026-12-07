package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.rendering.terrain.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.ReconstructedGameplayTerrainSurface
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

class CpuTerrainMeshSchedulerTest {
    private fun snapshot(chunk: ChunkKey): ExperimentalChunkSnapshot {
        val xs = doubleArrayOf(0.0, 25.0, 50.0)
        val ys = doubleArrayOf(0.0, 25.0, 50.0)
        val elevations = DoubleArray(9) { index -> xs[index % 3] * .1 + ys[index / 3] * .2 }
        val region = RegionId(0, 0)
        val data = ExperimentalChunkSnapshotData(ChunkSpatialIdentity("scheduler-world", "scheduler-config", chunk),
            SpatialBounds(0.0, 0.0, 50.0, 50.0), SnapshotRegionQualifications(listOf(region), emptyList(), mapOf(region to "PASS")),
            SnapshotGridData(SnapshotGridGeometry(25, 3, 3, xs, ys), SnapshotElevationValues(elevations, elevations),
                List(9) { region }, List(9) { "PASS" }),
            SnapshotFeatureData(emptyList(), emptyList(), emptyList(), emptyList(), TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M),
            SnapshotSourceProvenance(ChunkContentRevision("scheduler", emptyList(), "stable"), null))
        return ExperimentalChunkSnapshot(data)
    }

    private fun awaitResult(scheduler: CpuTerrainMeshScheduler): TerrainMeshBuildResult {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (System.nanoTime() < deadline) {
            scheduler.pollCompleted()?.let { return it }
            Thread.sleep(2)
        }
        throw AssertionError("mesh work did not complete before timeout")
    }

    @Test fun `equivalent work stays deduplicated until caller publishes or discards it`() {
        val builds = AtomicInteger()
        val surface = ReconstructedGameplayTerrainSurface(snapshot(ChunkKey(1, 2)))
        val scheduler = CpuTerrainMeshScheduler(build = { source, lod, terrain ->
            builds.incrementAndGet()
            TerrainMeshBuilder.build(source, lod, terrain)
        })
        val key = TerrainMeshRequestKey(ChunkKey(1, 2), RenderLod.NEAR, "same-content")
        try {
            val source = snapshot(key.chunk)
            assertTrue(scheduler.submit(key, 1, source, surface))
            assertFalse(scheduler.submit(key, 2, source, surface))
            val result = awaitResult(scheduler)
            assertNotNull(result.data)
            assertTrue(scheduler.isPending(key))
            assertFalse(scheduler.submit(key, 2, source, surface))
            scheduler.release(key)
            assertTrue(scheduler.submit(key, 3, source, surface))
            val replacement = awaitResult(scheduler)
            assertEquals(3L, replacement.epoch)
            scheduler.release(key)
            assertEquals(2, builds.get())
        } finally {
            scheduler.close()
        }
    }

    @Test fun `bounded completion queue applies back pressure without dropping a finished mesh`() {
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 2, completionCapacity = 1)
        val surface = ReconstructedGameplayTerrainSurface(snapshot(ChunkKey(0, 0)))
        try {
            val first = TerrainMeshRequestKey(ChunkKey(0, 0), RenderLod.NEAR, "first")
            val second = TerrainMeshRequestKey(ChunkKey(1, 0), RenderLod.NEAR, "second")
            assertTrue(scheduler.submit(first, 1, snapshot(first.chunk), surface))
            assertTrue(scheduler.submit(second, 1, snapshot(second.chunk), surface))
            val result1 = awaitResult(scheduler)
            assertEquals(first, result1.key)
            scheduler.release(result1.key)
            val result2 = awaitResult(scheduler)
            assertEquals(second, result2.key)
            assertNotNull(result2.data)
            scheduler.release(result2.key)
        } finally {
            scheduler.close()
        }
    }

    @Test fun `cpu mesh byte reservation bounds outstanding work until publication`() {
        val source = snapshot(ChunkKey(0, 0))
        val reservation = source.width.toLong() * source.height * 36L +
            (source.width - 1L) * (source.height - 1L) * 12L
        val scheduler = CpuTerrainMeshScheduler(maximumOutstandingBytes = reservation)
        val surface = ReconstructedGameplayTerrainSurface(source)
        val first = TerrainMeshRequestKey(source.identity.key, RenderLod.NEAR, "bounded")
        val second = TerrainMeshRequestKey(ChunkKey(1, 0), RenderLod.NEAR, "over-budget")
        try {
            assertTrue(scheduler.submit(first, 1, source, surface))
            assertEquals(reservation, scheduler.outstandingByteReservation())
            assertFalse(scheduler.submit(second, 1, snapshot(second.chunk), surface))
            val result = awaitResult(scheduler)
            assertEquals(first, result.key)
            scheduler.release(first)
            assertEquals(0L, scheduler.outstandingByteReservation())
        } finally {
            scheduler.close()
        }
    }

    @Test fun `non interruptible build cannot publish after close`() {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val builderFinished = CountDownLatch(1)
        val scheduler = CpuTerrainMeshScheduler(build = { source, lod, surface ->
            started.countDown()
            var complete = false
            while (!complete) {
                try { finish.await(); complete = true } catch (_: InterruptedException) { }
            }
            builderFinished.countDown()
            throw IllegalStateException("completed after close")
        })
        val source = snapshot(ChunkKey(7, 8))
        val key = TerrainMeshRequestKey(source.identity.key, RenderLod.NEAR, "late")
        val queuedSource = snapshot(ChunkKey(8, 8))
        val queuedKey = TerrainMeshRequestKey(queuedSource.identity.key, RenderLod.NEAR, "cancelled")
        assertTrue(scheduler.submit(key, 1, source, ReconstructedGameplayTerrainSurface(source)))
        assertTrue(scheduler.submit(queuedKey, 1, queuedSource, ReconstructedGameplayTerrainSurface(queuedSource)))
        assertTrue(started.await(3, TimeUnit.SECONDS))
        val runningReservation = source.width.toLong() * source.height * 36L +
            (source.width - 1L) * (source.height - 1L) * 12L
        scheduler.close()
        assertTrue(scheduler.isPending(key), "running work owns its reservation until it exits")
        assertFalse(scheduler.workerTerminated(), "close must not claim non-interruptible work has terminated")
        assertFalse(scheduler.isPending(queuedKey), "queued work is cancelled during close")
        assertEquals(runningReservation, scheduler.outstandingByteReservation())
        finish.countDown()
        assertTrue(builderFinished.await(3, TimeUnit.SECONDS))
        // The build completed, but executor termination is separately observable and not assumed here.
        assertNull(scheduler.pollCompleted())
        val releasedDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (scheduler.outstandingByteReservation() != 0L && System.nanoTime() < releasedDeadline) Thread.yield()
        assertEquals(0L, scheduler.outstandingByteReservation())
        assertTrue(scheduler.awaitWorkerTermination(3, TimeUnit.SECONDS))
        assertThrows(IllegalStateException::class.java) {
            scheduler.submit(key, 2, source, ReconstructedGameplayTerrainSurface(source))
        }
        scheduler.close()
    }

    @Test fun `fatal worker error is surfaced and releases its CPU reservation`() {
        val surfaced = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val observed = CountDownLatch(1)
        val fatal = AssertionError("fatal mesh worker failure")
        val scheduler = CpuTerrainMeshScheduler(
            build = { _, _, _ -> throw fatal },
            onFatalWorkerFailure = { surfaced.set(it); observed.countDown() }
        )
        val source = snapshot(ChunkKey(11, 12))
        val key = TerrainMeshRequestKey(source.identity.key, RenderLod.NEAR, "fatal")
        assertTrue(scheduler.submit(key, 1, source, ReconstructedGameplayTerrainSurface(source)))
        assertTrue(observed.await(3, TimeUnit.SECONDS))
        assertSame(fatal, surfaced.get())
        assertFalse(scheduler.isPending(key))
        assertEquals(0L, scheduler.outstandingByteReservation())
        assertNull(scheduler.pollCompleted(), "fatal errors must not be converted to recoverable build results")
        scheduler.close()
    }
}
