package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.rendering.terrain.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class TerrainMeshLifecycleTest {
    private class RuntimeWithScheduler(val scheduler: CpuTerrainMeshScheduler) : AutoCloseable {
        override fun close() = scheduler.close()
    }

    private class Handle : AutoCloseable {
        var closed = false
        override fun close() { check(!closed); closed = true }
    }

    private fun snapshot(
        key: ChunkKey = ChunkKey(0, 0),
        worldId: String = "lifecycle-world",
        contentFingerprint: String = "stable"
    ): ExperimentalChunkSnapshot {
        val offsetX = key.x * 50.0
        val coords = doubleArrayOf(offsetX, offsetX + 25.0, offsetX + 50.0)
        val zCoords = doubleArrayOf(0.0, 25.0, 50.0)
        val elevations = DoubleArray(9) { index -> coords[index % 3] * .1 + zCoords[index / 3] * .2 }
        val region = RegionId(0, 0)
        val data = ExperimentalChunkSnapshotData(ChunkSpatialIdentity(worldId, "lifecycle-config", key),
            SpatialBounds(offsetX, 0.0, offsetX + 50.0, 50.0), SnapshotRegionQualifications(listOf(region), emptyList(), mapOf(region to "PASS")),
            SnapshotGridData(SnapshotGridGeometry(25, 3, 3, coords, zCoords), SnapshotElevationValues(elevations, elevations),
                List(9) { region }, List(9) { "PASS" }),
            SnapshotFeatureData(emptyList(), emptyList(), emptyList(), emptyList(), TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M),
            SnapshotSourceProvenance(ChunkContentRevision("lifecycle", emptyList(), contentFingerprint), null))
        return ExperimentalChunkSnapshot(data)
    }

    @Test
    fun surfaceRegistryInvalidatesSameCoordinateWhenWorldContentOrConfigurationChanges() {
        val registry = TerrainSurfaceRegistry()
        val firstSnapshot = snapshot()
        val firstConfig = TerrainSurfaceConfig(seed = 41L)
        val first = registry.resolve(firstSnapshot, firstConfig)
        assertSame(first, registry.resolve(firstSnapshot, firstConfig))

        val otherWorld = registry.resolve(snapshot(worldId = "replacement-world"), firstConfig)
        assertNotSame(first, otherWorld)
        assertSame(otherWorld, registry[ChunkKey(0, 0)])

        val changedContent = registry.resolve(snapshot(worldId = "replacement-world", contentFingerprint = "revision-2"), firstConfig)
        assertNotSame(otherWorld, changedContent)
        val changedConfig = registry.resolve(snapshot(worldId = "replacement-world", contentFingerprint = "revision-2"), TerrainSurfaceConfig(seed = 42L))
        assertNotSame(changedContent, changedConfig)
        assertEquals(1, registry.size)
    }

    private fun config() = TerrainViewerConfig(
        spatial = WorldSpatialConfig(worldExtentM = 1_000.0, chunkSizeM = 50),
        sampleSpacingM = 25,
        mediumLodDistanceM = 50.0,
        farLodDistanceM = 100.0,
        cpuQueueCapacity = 4,
        completionQueueCapacity = 4,
        uploadQueueCapacity = 4,
        uploadBudgetNanos = 100_000_000L
    )

    private fun awaitCondition(description: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (System.nanoTime() < deadline) {
            if (condition()) return
            Thread.yield()
        }
        throw AssertionError("Timed out waiting for " + description)
    }

    @Test
    fun rapidLodOscillationReusesSnapshotAndLeavesOneCurrentGpuResource() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        var position = WorldPosition(25.0, 25.0)
        val manager = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(8, 8L * 1024 * 1024))
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4)
        val lifecycle = TerrainMeshLifecycle(cfg, manager, surfaces) { position }
        lifecycle.attachScheduler(scheduler)

        fun publish(lod: RenderLod) {
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            awaitCondition("CPU completion for " + lod) { scheduler.completionQueueSize() > 0 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            lifecycle.uploadFrame()
            assertEquals(lod, lifecycle.requestedResources.getValue(source.identity.key).lod)
        }

        try {
            publish(RenderLod.NEAR)
            position = WorldPosition(100.0, 25.0)
            publish(RenderLod.MEDIUM)
            position = WorldPosition(200.0, 25.0)
            publish(RenderLod.FAR)
            position = WorldPosition(25.0, 25.0)
            publish(RenderLod.NEAR)

            assertEquals(1, manager.residentCount)
            assertEquals(3L, manager.disposalCount)
            assertEquals(source.identity, manager.snapshot().single().data.identity)
        } finally {
            scheduler.close()
            manager.close()
        }
    }

    @Test
    fun replacingSchedulerDiscardsOldUploadWorkAndRetiresOldRuntimeResources() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        val gpu = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(4, 4L * 1024 * 1024))
        val oldScheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4)
        val newScheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4)
        var position = WorldPosition(25.0, 25.0)
        val lifecycle = TerrainMeshLifecycle(cfg, gpu, surfaces) { position }
        val activation = TerrainViewerRuntimeActivation<RuntimeWithScheduler>(
            invalidatePublication = {},
            install = { lifecycle.attachScheduler(it.scheduler) }
        )
        activation.activate(RuntimeWithScheduler(oldScheduler))

        try {
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            awaitCondition("initial mesh completion") { oldScheduler.completionQueueSize() == 1 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            lifecycle.uploadFrame()
            assertEquals(1, gpu.residentCount)

            position = WorldPosition(200.0, 25.0)
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            awaitCondition("old runtime upload completion") { oldScheduler.completionQueueSize() == 1 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertEquals(1, lifecycle.uploadQueueSize)

            activation.activate(RuntimeWithScheduler(newScheduler))
            assertEquals(0, lifecycle.uploadQueueSize)
            assertTrue(oldScheduler.awaitWorkerTermination(2, TimeUnit.SECONDS))
            assertEquals(0L, oldScheduler.outstandingByteReservation())
            assertEquals(0, gpu.residentCount)
            assertEquals(0, surfaces.size)
        } finally {
            activation.close()
            gpu.close()
        }
    }

    @Test
    fun teleportInvalidatesQueuedOldEpochAndOnlyFarCandidateBecomesResident() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        val startedOld = CountDownLatch(1)
        val releaseOld = CountDownLatch(1)
        val builtFar = CountDownLatch(1)
        val builds = AtomicInteger()
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4, build = { snap, lod, surface ->
            if (builds.incrementAndGet() == 1) {
                startedOld.countDown()
                while (true) {
                    try { releaseOld.await(); break } catch (_: InterruptedException) { }
                }
            } else if (lod == RenderLod.FAR) builtFar.countDown()
            TerrainMeshBuilder.build(snap, lod, surface)
        })
        val manager = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(4, 4L * 1024 * 1024))
        var position = WorldPosition(25.0, 25.0)
        val lifecycle = TerrainMeshLifecycle(cfg, manager, surfaces) { position }
        lifecycle.attachScheduler(scheduler)
        try {
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertTrue(startedOld.await(3, TimeUnit.SECONDS))
            val obsolete = lifecycle.requestedResources.getValue(source.identity.key)
            position = WorldPosition(250.0, 25.0)
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            val current = lifecycle.requestedResources.getValue(source.identity.key)
            assertEquals(RenderLod.FAR, current.lod)
            assertNotEquals(obsolete, current)

            releaseOld.countDown()
            assertTrue(builtFar.await(3, TimeUnit.SECONDS))
            awaitCondition("both old and current CPU completions") { scheduler.completionQueueSize() == 2 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertEquals(1, lifecycle.uploadQueueSize)
            lifecycle.uploadFrame()

            assertEquals(current, manager.snapshot().single().key)
            assertEquals(1, manager.residentCount)
            assertTrue(builds.get() >= 2)
        } finally {
            releaseOld.countDown()
            scheduler.close()
            manager.close()
        }
    }

    @Test
    fun deferredAdmissionDoesNotStarveAnAdmissiblePeerAndLaterMakesProgress() {
        class FairAccess : TerrainGpuResourceAccess<Handle> {
            private val residents = LinkedHashMap<TerrainMeshRequestKey, TerrainGpuResourceView<Handle>>()
            private var deferredFirst = false
            val attempts = mutableListOf<ChunkKey>()
            override val residentCount: Int get() = residents.size
            override val reservedCount: Int get() = 0
            override val estimatedResidentBytes: Long get() = residents.values.sumOf { it.data.estimatedBytes }
            override val estimatedReservedBytes: Long get() = 0L
            override var disposalCount: Long = 0L
                private set
            override fun get(key: TerrainMeshRequestKey) = residents[key]
            override fun snapshot() = residents.values.toList()
            override fun upload(
                key: TerrainMeshRequestKey,
                data: TerrainMeshData,
                replacing: TerrainMeshRequestKey?,
                evictable: (TerrainMeshRequestKey) -> Boolean
            ): TerrainGpuAdmission {
                attempts += key.chunk
                if (key.chunk == ChunkKey(0, 0) && !deferredFirst) {
                    deferredFirst = true
                    return TerrainGpuAdmission.DEFERRED
                }
                if (key in residents) return TerrainGpuAdmission.ADMITTED
                if (replacing != null) retire(replacing)
                residents[key] = TerrainGpuResourceView(key, data, Handle(), System.nanoTime())
                return TerrainGpuAdmission.ADMITTED
            }
            override fun retire(key: TerrainMeshRequestKey): Boolean {
                val removed = residents.remove(key) ?: return false
                removed.resource.close(); disposalCount++
                return true
            }
            override fun close() { residents.keys.toList().forEach(::retire) }
        }

        val cfg = config()
        val sources = listOf(snapshot(ChunkKey(0, 0)), snapshot(ChunkKey(1, 0)))
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { registry -> sources.forEach { registry.resolve(it, surfaceConfig) } }
        val gpu = FairAccess()
        val buildsFinished = CountDownLatch(sources.size)
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4, build = { source, lod, surface ->
            TerrainMeshBuilder.build(source, lod, surface).also { buildsFinished.countDown() }
        })
        val lifecycle = TerrainMeshLifecycle(cfg, gpu, surfaces) { WorldPosition(25.0, 25.0) }
        lifecycle.attachScheduler(scheduler)

        try {
            val keys = sources.map { it.identity.key }.toSet()
            lifecycle.update(sources, keys, surfaceConfig) { true }
            assertTrue(buildsFinished.await(5, TimeUnit.SECONDS), "both CPU mesh builds should finish")
            awaitCondition("both CPU mesh completions") { scheduler.completionQueueSize() == 2 }
            lifecycle.update(sources, keys, surfaceConfig) { true }
            assertEquals(2, lifecycle.uploadQueueSize)

            lifecycle.uploadFrame()
            assertEquals(listOf(ChunkKey(0, 0), ChunkKey(1, 0)), gpu.attempts)
            assertEquals(1, gpu.residentCount, "the deferred first candidate must not block its peer")
            assertEquals(1, lifecycle.uploadQueueSize)
            assertEquals(1, lifecycle.deferredAdmissionCount)

            lifecycle.uploadFrame()
            assertEquals(2, gpu.residentCount)
            assertEquals(0, lifecycle.uploadQueueSize)
            assertEquals(0, lifecycle.deferredAdmissionCount)
            assertEquals(2, gpu.attempts.count { it == ChunkKey(0, 0) })
            assertEquals(0L, scheduler.outstandingByteReservation())
        } finally {
            scheduler.close()
            gpu.close()
        }
    }

    @Test
    fun persistentMeshFailureIsNotRebuiltAfterChunkDeactivationAndReactivation() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        val attempts = AtomicInteger()
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4, build = { _, _, _ ->
            attempts.incrementAndGet()
            throw IllegalArgumentException("invalid mesh fixture")
        })
        val manager = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(4, 4L * 1024 * 1024))
        val lifecycle = TerrainMeshLifecycle(cfg, manager, surfaces) { WorldPosition(25.0, 25.0) }
        lifecycle.attachScheduler(scheduler)

        try {
            repeat(3) { attempt ->
                lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
                awaitCondition("mesh build attempt ${attempt + 1}") { attempts.get() >= attempt + 1 }
                awaitCondition("invalid mesh failure publication") {
                    lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
                    lifecycle.uploadFailureCount >= attempt + 1
                }
            }
            assertEquals(3, attempts.get())
            lifecycle.update(emptyList(), emptySet(), surfaceConfig) { true }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertEquals(3, attempts.get(), "terminal failure history must survive temporary deactivation")
            assertFalse(scheduler.isPending(lifecycle.requestedResources.getValue(source.identity.key)))
        } finally {
            scheduler.close()
            manager.close()
        }
    }

    @Test
    fun invalidGpuMeshDataBecomesTerminalWithoutRetryingTheSameRequest() {
        val source = snapshot()
        val cfg = config()
        val surfaceConfig = TerrainSurfaceConfig.forWorldSeed(cfg.seed)
        val surfaces = TerrainSurfaceRegistry().also { it.resolve(source, surfaceConfig) }
        val deviceAttempts = AtomicInteger()
        val manager = TerrainGpuResourceManager<Handle>(
            TerrainGpuDevice { deviceAttempts.incrementAndGet();
                throw TerrainGpuUploadException(TerrainGpuFailureKind.INVALID_MESH_DATA, "invalid mesh")
            },
            TerrainGpuBudget(4, 4L * 1024 * 1024)
        )
        val scheduler = CpuTerrainMeshScheduler(queueCapacity = 4, completionCapacity = 4)
        val lifecycle = TerrainMeshLifecycle(cfg, manager, surfaces) { WorldPosition(25.0, 25.0) }
        lifecycle.attachScheduler(scheduler)

        try {
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            awaitCondition("CPU mesh completion") { scheduler.completionQueueSize() == 1 }
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            lifecycle.uploadFrame()
            assertEquals(1, lifecycle.permanentlyInadmissibleCount)
            assertEquals(1, deviceAttempts.get())
            lifecycle.update(listOf(source), setOf(source.identity.key), surfaceConfig) { true }
            assertEquals(0, scheduler.completionQueueSize(), "invalid immutable mesh request must not be rebuilt")
            assertEquals(1, deviceAttempts.get())
        } finally {
            scheduler.close()
            manager.close()
        }
    }
}
