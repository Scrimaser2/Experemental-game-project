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
        val snapshot = ExperimentalChunkSnapshot(
            ChunkSpatialIdentity("gpu-world", "gpu-config", ChunkKey(0, 0)),
            SpatialBounds(0.0, 0.0, 50.0, 50.0), listOf(RegionId(0, 0)), emptyList(), mapOf(RegionId(0, 0) to "PASS"),
            25, elevations, elevations, 3, 3, xs, ys, List(9) { RegionId(0, 0) }, List(9) { "PASS" },
            emptyList(), emptyList(), emptyList(), ChunkContentRevision("gpu", emptyList(), "stable")
        )
        return TerrainMeshBuilder.build(snapshot, RenderLod.NEAR, ReconstructedGameplayTerrainSurface(snapshot))
    }

    private class Handle(val disposed: AtomicInteger = AtomicInteger()) : AutoCloseable {
        override fun close() { disposed.incrementAndGet() }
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
    fun `replacement fallback stays within a full count and byte budget`() {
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
        assertEquals(TerrainGpuAdmission.ADMITTED, manager.upload(new, mesh, old) { it == old })
        assertEquals(1, peakCount)
        assertTrue(peakBytes <= mesh.estimatedBytes)
        assertEquals(1, manager.residentCount)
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
