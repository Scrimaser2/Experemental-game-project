package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.rendering.terrain.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.ReconstructedGameplayTerrainSurface
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger

class TerrainGpuResourceManagerTest {
    private fun data(): TerrainMeshData {
        val xs = doubleArrayOf(0.0, 25.0, 50.0)
        val ys = doubleArrayOf(0.0, 25.0, 50.0)
        val elevations = DoubleArray(9) { index -> xs[index % 3] * .1 + ys[index / 3] * .2 }
        val region = RegionId(0, 0)
        val snapshotData = ExperimentalChunkSnapshotData(ChunkSpatialIdentity("gpu-world", "gpu-config", ChunkKey(0, 0)),
            SpatialBounds(0.0, 0.0, 50.0, 50.0), SnapshotRegionQualifications(listOf(region), emptyList(), mapOf(region to "PASS")),
            SnapshotGridData(SnapshotGridGeometry(25, 3, 3, xs, ys), SnapshotElevationValues(elevations, elevations),
                List(9) { region }, List(9) { "PASS" }),
            SnapshotFeatureData(emptyList(), emptyList(), emptyList(), emptyList(), TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M),
            SnapshotSourceProvenance(ChunkContentRevision("gpu", emptyList(), "stable"), null))
        val snapshot = ExperimentalChunkSnapshot(snapshotData)
        return TerrainMeshBuilder.build(snapshot, RenderLod.NEAR, ReconstructedGameplayTerrainSurface(snapshot))
    }

    private class Handle(
        val disposed: AtomicInteger = AtomicInteger(),
        private val onClose: () -> Unit = {}
    ) : AutoCloseable {
        override fun close() { disposed.incrementAndGet(); onClose() }
    }

    @Test
    fun `count and byte reservations precede device allocation and release exactly once`() {
        val mesh = data()
        val allocations = AtomicInteger()
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice { allocations.incrementAndGet(); Handle() },
            TerrainGpuBudget(1, mesh.estimatedBytes)
        )
        val first = TerrainMeshRequestKey(ChunkKey(0, 0), RenderLod.NEAR, "a")
        val second = TerrainMeshRequestKey(ChunkKey(1, 0), RenderLod.NEAR, "b")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(first, mesh))
        assertEquals(TerrainGpuAdmission.DEFERRED, manager.upload(second, mesh))
        assertEquals(1, allocations.get())
        assertEquals(1, manager.residentCount)
        assertEquals(0, manager.reservedCount)
        assertTrue(manager.retire(first))
        assertFalse(manager.retire(first))
        assertEquals(0, manager.residentCount)
        manager.close()
    }

    @Test
    fun `oversized resources are permanently rejected and failed uploads release reservations`() {
        val mesh = data()
        val fail = TerrainGpuResourceManager(
            TerrainGpuDevice<Handle> { throw IllegalStateException("upload failed") },
            TerrainGpuBudget(2, mesh.estimatedBytes)
        )
        val key = TerrainMeshRequestKey(ChunkKey(0, 0), RenderLod.NEAR, "failure")
        assertEquals(TerrainGpuAdmission.FAILED, fail.upload(key, mesh))
        assertEquals(0, fail.reservedCount)
        assertEquals(0L, fail.estimatedReservedBytes)
        fail.close()
        val tiny = TerrainGpuResourceManager(TerrainGpuDevice { Handle() }, TerrainGpuBudget(1, 1))
        assertEquals(TerrainGpuAdmission.PERMANENTLY_INADMISSIBLE, tiny.upload(key, mesh))
        assertEquals(0, tiny.residentCount)
        tiny.close()
    }

    @Test
    fun `typed upload failures distinguish invalid data permanent resources and missing context`() {
        val mesh = data()
        val key = TerrainMeshRequestKey(ChunkKey(0, 0), RenderLod.NEAR, "typed-failure")
        val failures = listOf(
            TerrainGpuFailureKind.INVALID_MESH_DATA to TerrainGpuAdmission.INVALID_MESH_DATA,
            TerrainGpuFailureKind.RECOVERABLE_UPLOAD to TerrainGpuAdmission.FAILED,
            TerrainGpuFailureKind.PERMANENT_RESOURCE to TerrainGpuAdmission.PERMANENT_RESOURCE_FAILURE,
            TerrainGpuFailureKind.INVALID_GRAPHICS_CONTEXT to TerrainGpuAdmission.INVALID_GRAPHICS_CONTEXT
        )
        failures.forEachIndexed { index, (kind, admission) ->
            val attempts = AtomicInteger()
            val manager = TerrainGpuResourceManager(
                TerrainGpuDevice<Handle> { attempts.incrementAndGet(); throw TerrainGpuUploadException(kind, kind.name) },
                TerrainGpuBudget(2, mesh.estimatedBytes * 2)
            )
            assertEquals(admission, manager.upload(key.copy(fingerprint = "failure-$index"), mesh))
            assertEquals(0, manager.reservedCount)
            assertEquals(kind.name, manager.lastUploadFailure?.message)
            if (kind == TerrainGpuFailureKind.INVALID_GRAPHICS_CONTEXT) {
                assertEquals(admission, manager.upload(key.copy(fingerprint = "context-retry"), mesh))
                assertEquals(1, attempts.get(), "unavailable context must stop repeated device calls")
            }
            manager.close()
        }
    }

    @Test
    fun `successful lod replacement retains only candidate and releases previous resource once`() {
        val mesh = data()
        val closed = AtomicInteger()
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice { Handle(closed) },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2)
        )
        val old = TerrainMeshRequestKey(ChunkKey(2, 3), RenderLod.FAR, "same-source")
        val candidate = TerrainMeshRequestKey(ChunkKey(2, 3), RenderLod.NEAR, "same-source")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old, mesh))
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(candidate, mesh, old))
        assertNull(manager.get(old))
        assertNotNull(manager.get(candidate))
        assertEquals(1, manager.residentCount)
        assertEquals(0, manager.reservedCount)
        assertEquals(1, closed.get())
        manager.close()
        assertEquals(2, closed.get())
    }

    @Test
    fun `replacement is deferred rather than evicting old lod when overlap cannot fit`() {
        val mesh = data()
        var peakCount = 0
        var peakBytes = 0L
        lateinit var manager: TerrainGpuResourceManager<Handle>
        val device = TerrainGpuDevice {
            peakCount = maxOf(peakCount, manager.residentCount + manager.reservedCount)
            peakBytes = maxOf(peakBytes, manager.estimatedResidentBytes + manager.estimatedReservedBytes)
            Handle()
        }
        manager = TerrainGpuResourceManager(device, TerrainGpuBudget(1, mesh.estimatedBytes))
        val old = TerrainMeshRequestKey(ChunkKey(8, 8), RenderLod.FAR, "same")
        val new = TerrainMeshRequestKey(ChunkKey(8, 8), RenderLod.NEAR, "same")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old, mesh))
        assertEquals(TerrainGpuAdmission.DEFERRED, manager.upload(new, mesh, old) { it == old })
        assertEquals(1, peakCount)
        assertTrue(peakBytes <= mesh.estimatedBytes)
        assertEquals(1, manager.residentCount)
        assertNotNull(manager.get(old))
        assertNull(manager.get(new))
        manager.close()
    }

    @Test
    fun `old lod remains owned during candidate allocation and until successful publication`() {
        val mesh = data()
        lateinit var manager: TerrainGpuResourceManager<Handle>
        var old: TerrainMeshRequestKey? = null
        var allocationSawOld = false
        var calls = 0
        val device = TerrainGpuDevice {
            calls++
            allocationSawOld = old?.let(manager::get) != null
            Handle()
        }
        manager = TerrainGpuResourceManager(device, TerrainGpuBudget(2, mesh.estimatedBytes * 2))
        old = TerrainMeshRequestKey(ChunkKey(3, 5), RenderLod.FAR, "same")
        val next = TerrainMeshRequestKey(ChunkKey(3, 5), RenderLod.NEAR, "same")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old!!, mesh))
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(next, mesh, old))
        assertTrue(allocationSawOld)
        assertNull(manager.get(old!!))
        assertNotNull(manager.get(next))
        manager.close()
    }

    @Test
    fun `fatal allocation releases reservation and propagates`() {
        val mesh = data()
        val manager = TerrainGpuResourceManager<Handle>(
            TerrainGpuDevice { throw AssertionError("fatal allocation failure") },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2)
        )
        val key = TerrainMeshRequestKey(ChunkKey(0, 0), RenderLod.NEAR, "fatal")
        assertThrows(AssertionError::class.java) { manager.upload(key, mesh) }
        assertEquals(0, manager.reservedCount)
        assertEquals(0L, manager.estimatedReservedBytes)
        manager.close()
    }

    @Test
    fun `failed retirement removes the handle before surfacing and never retries disposal`() {
        val mesh = data()
        val closes = AtomicInteger()
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice { object : AutoCloseable { override fun close() { closes.incrementAndGet(); error("dispose") } } },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2)
        )
        val key = TerrainMeshRequestKey(ChunkKey(9, 9), RenderLod.NEAR, "dispose-fail")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(key, mesh))
        assertTrue(manager.retire(key))
        assertFalse(manager.retire(key))
        assertEquals(1, closes.get())
        assertEquals(0, manager.residentCount)
        assertEquals("dispose", manager.lastDisposalFailure?.message)
        manager.close()
    }

    @Test
    fun `failed eviction is surfaced without allocating an additional resource`() {
        val mesh = data()
        val allocations = AtomicInteger()
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice {
                allocations.incrementAndGet()
                if (allocations.get() == 1) object : AutoCloseable { override fun close() { error("dispose") } }
                else Handle()
            },
            TerrainGpuBudget(1, mesh.estimatedBytes)
        )
        val first = TerrainMeshRequestKey(ChunkKey(0, 0), RenderLod.NEAR, "first")
        val next = TerrainMeshRequestKey(ChunkKey(1, 0), RenderLod.NEAR, "next")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(first, mesh))
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(next, mesh, evictable = { true }))
        assertEquals(1, allocations.get())
        assertEquals(0, manager.residentCount)
        assertEquals("dispose", manager.lastDisposalFailure?.message)
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(next, mesh))
        assertEquals(1, allocations.get(), "unknown native disposal state must stop later allocations")
        manager.close()
    }

    @Test
    fun `replacement stays published when previous handle disposal fails and disables later allocation`() {
        val mesh = data()
        var allocations = 0
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice {
                allocations++
                val isOld = allocations == 1
                object : AutoCloseable {
                    override fun close() { if (isOld) error("old handle disposal failed") }
                }
            },
            TerrainGpuBudget(3, mesh.estimatedBytes * 3)
        )
        val old = TerrainMeshRequestKey(ChunkKey(5, 5), RenderLod.FAR, "old")
        val next = TerrainMeshRequestKey(ChunkKey(5, 5), RenderLod.NEAR, "next")
        val other = TerrainMeshRequestKey(ChunkKey(6, 5), RenderLod.NEAR, "other")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old, mesh))
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(next, mesh, old))
        assertNotNull(manager.get(next))
        assertNull(manager.get(old))
        assertEquals("old handle disposal failed", manager.lastDisposalFailure?.message)
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(other, mesh))
        assertEquals(2, allocations)
        manager.close()
    }

    @Test
    fun `recoverable candidate failure keeps old lod and releases overlap reservation`() {
        val mesh = data()
        val disposed = AtomicInteger()
        var calls = 0
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice { calls++; if (calls == 2) error("temporary driver failure"); Handle(disposed) },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2)
        )
        val old = TerrainMeshRequestKey(ChunkKey(4, 5), RenderLod.FAR, "revision")
        val next = TerrainMeshRequestKey(ChunkKey(4, 5), RenderLod.MEDIUM, "revision")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old, mesh))
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(next, mesh, old))
        assertNotNull(manager.get(old))
        assertNull(manager.get(next))
        assertEquals(1, manager.residentCount)
        assertEquals(0, manager.reservedCount)
        assertEquals(0L, manager.estimatedReservedBytes)
        manager.close()
        assertEquals(1, disposed.get())
    }

    @Test
    fun `resident publication failure closes only the candidate and retains the old lod`() {
        val mesh = data()
        val candidateDisposals = AtomicInteger()
        val oldDisposals = AtomicInteger()
        val old = TerrainMeshRequestKey(ChunkKey(7, 4), RenderLod.FAR, "old-revision")
        val candidate = TerrainMeshRequestKey(ChunkKey(7, 4), RenderLod.NEAR, "new-revision")
        val backing = object : TerrainGpuResidentStore<Handle> {
            private val entries = LinkedHashMap<TerrainMeshRequestKey, TerrainGpuResourceView<Handle>>()
            override val size: Int get() = entries.size
            override val estimatedBytes: Long get() = entries.values.sumOf { it.data.estimatedBytes }
            override fun get(key: TerrainMeshRequestKey) = entries[key]
            override fun put(view: TerrainGpuResourceView<Handle>) {
                if (view.key == candidate) error("resident publication failed")
                entries[view.key] = view
            }
            override fun remove(key: TerrainMeshRequestKey) = entries.remove(key)
            override fun firstEvictable(
                excludedKey: TerrainMeshRequestKey?,
                evictable: (TerrainMeshRequestKey) -> Boolean
            ): TerrainGpuResourceView<Handle>? {
                for (resident in entries.values) {
                    if (resident.key != excludedKey && evictable(resident.key)) return resident
                }
                return null
            }
            override fun snapshot() = entries.values.toList()
            override fun clear() = entries.clear()
        }
        var creations = 0
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice {
                creations++
                val count = if (creations == 1) oldDisposals else candidateDisposals
                Handle(count)
            },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2),
            residents = backing
        )

        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old, mesh))
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(candidate, mesh, old))

        assertNotNull(manager.get(old))
        assertNull(manager.get(candidate))
        assertEquals(1, manager.residentCount)
        assertEquals(0, manager.reservedCount)
        assertEquals(0L, manager.estimatedReservedBytes)
        assertEquals(1, candidateDisposals.get(), "unpublished candidate must be released once")
        assertEquals(0, oldDisposals.get(), "valid old LOD must remain owned")
        assertEquals("resident publication failed", manager.lastUploadFailure?.message)

        manager.close()
        assertEquals(1, oldDisposals.get())
        assertEquals(1, candidateDisposals.get())
    }

    @Test
    fun `failed unpublished candidate cleanup locks out further gpu allocations`() {
        val mesh = data()
        val cleanupFailure = IllegalStateException("native candidate cleanup failed")
        val oldDisposals = AtomicInteger()
        var creations = 0
        val old = TerrainMeshRequestKey(ChunkKey(8, 4), RenderLod.FAR, "old-revision")
        val candidate = TerrainMeshRequestKey(ChunkKey(8, 4), RenderLod.NEAR, "new-revision")
        val residents = object : TerrainGpuResidentStore<Handle> {
            private val entries = LinkedHashMap<TerrainMeshRequestKey, TerrainGpuResourceView<Handle>>()
            override val size: Int get() = entries.size
            override val estimatedBytes: Long get() = entries.values.sumOf { it.data.estimatedBytes }
            override fun get(key: TerrainMeshRequestKey) = entries[key]
            override fun put(view: TerrainGpuResourceView<Handle>) {
                if (view.key == candidate) error("candidate publication failed")
                entries[view.key] = view
            }
            override fun remove(key: TerrainMeshRequestKey) = entries.remove(key)
            override fun firstEvictable(excludedKey: TerrainMeshRequestKey?, evictable: (TerrainMeshRequestKey) -> Boolean) =
                entries.values.firstOrNull { it.key != excludedKey && evictable(it.key) }
            override fun snapshot() = entries.values.toList()
            override fun clear() = entries.clear()
        }
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice {
                creations++
                if (creations == 1) Handle(oldDisposals) else Handle(onClose = { throw cleanupFailure })
            },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2),
            residents = residents
        )

        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(old, mesh))
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(candidate, mesh, old))
        assertEquals(cleanupFailure, manager.lastDisposalFailure)
        assertEquals("candidate publication failed", manager.lastUploadFailure?.message)
        assertEquals(1, manager.residentCount, "the valid old resource remains owned")
        assertEquals(0, manager.reservedCount)
        assertEquals(1L, manager.disposalCount, "the candidate cleanup attempt is counted")
        assertEquals(TerrainGpuAdmission.FAILED, manager.upload(candidate, mesh, old))
        assertEquals(2, creations, "uncertain native ownership prevents more allocation")
        manager.close()
        assertEquals(1, oldDisposals.get())
    }

    @Test
    fun repeatedManagerDisposalClosesEachAcceptedHandleExactlyOnce() {
        val mesh = data()
        val disposed = AtomicInteger()
        val manager = TerrainGpuResourceManager(
            TerrainGpuDevice { Handle(disposed) },
            TerrainGpuBudget(2, mesh.estimatedBytes * 2)
        )
        val key = TerrainMeshRequestKey(ChunkKey(6, 9), RenderLod.NEAR, "close-once")
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(key, mesh))
        manager.close()
        manager.close()
        assertEquals(1, disposed.get())
        assertEquals(1L, manager.disposalCount)
        assertEquals(0, manager.residentCount)
        assertThrows(IllegalStateException::class.java) { manager.upload(key, mesh) }
    }

}
