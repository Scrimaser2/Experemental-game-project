package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TerrainMeshBuilderTest {
    private fun snapshot(width: Int = 11, height: Int = 11, slopeX: Double = .1, slopeY: Double = .2): ExperimentalChunkSnapshot {
        val xs = DoubleArray(width) { if (it == width - 1) 253.0 else it * 25.0 }
        val ys = DoubleArray(height) { if (it == height - 1) 251.0 else it * 25.0 }
        val elevation = DoubleArray(width * height) { index -> xs[index % width] * slopeX + ys[index / width] * slopeY }
        return ExperimentalChunkSnapshot(ChunkSpatialIdentity("mesh-world", "mesh-config", ChunkKey(0, 0), partitionId = "test"),
            SpatialBounds(0.0, 0.0, 253.0, 251.0), listOf(RegionId(0, 0)), emptyList(), mapOf(RegionId(0, 0) to "PASS"),
            25, elevation, elevation, width, height, xs, ys, List(width * height) { RegionId(0, 0) }, List(width * height) { "PASS" },
            emptyList(), emptyList(), emptyList(), ChunkContentRevision("test", emptyList(), "stable"))
    }

    @Test fun `LOD creates deterministic indexed surfaces with upward normals and partial terminal intervals`() {
        val source = snapshot()
        val near = TerrainMeshBuilder.build(source, RenderLod.NEAR)
        val medium = TerrainMeshBuilder.build(source, RenderLod.MEDIUM)
        val far = TerrainMeshBuilder.build(source, RenderLod.FAR)
        assertTrue(near.vertexCount > medium.vertexCount && medium.vertexCount > far.vertexCount)
        assertTrue(near.positions.any { it == 253f })
        assertTrue(near.positions.any { it == 251f })
        assertEquals(near.positions.toList(), TerrainMeshBuilder.build(source, RenderLod.NEAR).positions.toList())
        assertEquals(near.normals.toList(), TerrainMeshBuilder.build(source, RenderLod.NEAR).normals.toList())
        assertTrue(near.normals.filterIndexed { index, _ -> index % 3 == 1 }.all { it > 0f })
        assertEquals(10 * 10 * 6, near.indices.size)
        assertTrue(near.indices.all { (it.toInt() and 0xffff) < near.vertexCount })
    }

    @Test fun `flat surface has finite upward normals and invalid dimensions are rejected`() {
        val flat = TerrainMeshBuilder.build(snapshot(slopeX = 0.0, slopeY = 0.0), RenderLod.NEAR)
        assertTrue(flat.normals.all { it.isFinite() })
        assertTrue(flat.normals.filterIndexed { index, _ -> index % 3 == 1 }.all { it > .999f })
        assertThrows(IllegalArgumentException::class.java) { TerrainMeshBuilder.build(snapshot(width = 1), RenderLod.NEAR) }
    }

    @Test fun `all LOD meshes retain exactly matching canonical boundary polylines`() {
        val source = snapshot()
        val expectedX = source.sampleXCoordinatesM.map { (it - source.bounds.minX).toFloat() }.toSet()
        val expectedZ = source.sampleYCoordinatesM.map { (it - source.bounds.minY).toFloat() }.toSet()
        RenderLod.entries.forEach { lod ->
            val mesh = TerrainMeshBuilder.build(source, lod)
            val south = mesh.positions.indices.filter { it % 3 == 2 && mesh.positions[it] == 0f }
                .map { mesh.positions[it - 2] }.toSet()
            val north = mesh.positions.indices.filter { it % 3 == 2 && mesh.positions[it] == (source.bounds.maxY - source.bounds.minY).toFloat() }
                .map { mesh.positions[it - 2] }.toSet()
            val west = mesh.positions.indices.filter { it % 3 == 0 && mesh.positions[it] == 0f }
                .map { mesh.positions[it + 2] }.toSet()
            val east = mesh.positions.indices.filter { it % 3 == 0 && mesh.positions[it] == (source.bounds.maxX - source.bounds.minX).toFloat() }
                .map { mesh.positions[it + 2] }.toSet()
            assertEquals(expectedX, south, "$lod south edge")
            assertEquals(expectedX, north, "$lod north edge")
            assertEquals(expectedZ, west, "$lod west edge")
            assertEquals(expectedZ, east, "$lod east edge")
            assertTrue(mesh.normals.filterIndexed { index, _ -> index % 3 == 1 }.all { it > 0f })
        }
    }

    @Test fun `camera-relative conversion preserves precision near world edge`() {
        val relative = cameraRelativePosition(WorldPosition(349_999.875, 350_000.0), WorldPosition(349_999.5, 349_999.5), 120.0)
        assertEquals(0.375f, relative[0])
        assertEquals(0.5f, relative[2])
        assertEquals(120f, relative[1])
    }

    @Test fun `LOD selector has hysteresis around threshold`() {
        val selector = RenderLodSelector(100.0, 300.0)
        assertEquals(RenderLod.NEAR, selector.select(105.0, RenderLod.NEAR))
        assertEquals(RenderLod.MEDIUM, selector.select(105.0, RenderLod.MEDIUM))
        assertEquals(RenderLod.FAR, selector.select(340.0, RenderLod.MEDIUM))
    }
}
