package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TerrainMeshBuilderTest {
    private fun snapshot(width: Int = 11, height: Int = 11, slopeX: Double = .1, slopeY: Double = .2,
                         status: String = "PASS"): ExperimentalChunkSnapshot {
        val xs = DoubleArray(width) { if (it == width - 1) 253.0 else it * 25.0 }
        val ys = DoubleArray(height) { if (it == height - 1) 251.0 else it * 25.0 }
        val elevation = DoubleArray(width * height) { index -> xs[index % width] * slopeX + ys[index / width] * slopeY }
        val region = RegionId(0, 0)
        val data = ExperimentalChunkSnapshotData(ChunkSpatialIdentity("mesh-world", "mesh-config", ChunkKey(0, 0), partitionId = "test"),
            SpatialBounds(0.0, 0.0, 253.0, 251.0), SnapshotRegionQualifications(listOf(region), emptyList(), mapOf(region to status)),
            SnapshotGridData(SnapshotGridGeometry(25, width, height, xs, ys), SnapshotElevationValues(elevation, elevation),
                List(width * height) { region }, List(width * height) { status }),
            SnapshotFeatureData(emptyList(), emptyList(), emptyList(), emptyList(), TerrainConstraintDefaults.FEATURE_INFLUENCE_RADIUS_M),
            SnapshotSourceProvenance(ChunkContentRevision("test", emptyList(), "stable"), null))
        return ExperimentalChunkSnapshot(data)
    }

    @Test fun `LOD creates deterministic indexed surfaces with upward normals and partial terminal intervals`() {
        val source = snapshot()
        val near = TerrainMeshBuilder.build(source, RenderLod.NEAR)
        val medium = TerrainMeshBuilder.build(source, RenderLod.MEDIUM)
        val far = TerrainMeshBuilder.build(source, RenderLod.FAR)
        assertTrue(near.vertexCount > medium.vertexCount && medium.vertexCount > far.vertexCount)
        assertEquals(near.contentFingerprint, medium.contentFingerprint)
        assertEquals(medium.contentFingerprint, far.contentFingerprint)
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
        assertTrue(flat.normals.filterIndexed { index, _ -> index % 3 == 1 }.all { it > 0f })
        assertThrows(IllegalArgumentException::class.java) { TerrainMeshBuilder.build(snapshot(width = 1), RenderLod.NEAR) }
    }

    @Test fun `rendering adapter preserves terrain restriction`() {
        assertTrue(TerrainMeshBuilder.build(snapshot(status = "UNSATISFIED"), RenderLod.NEAR).restricted)
    }

    @Test fun `all LOD meshes retain identical full boundaries and exact footprint coverage`() {
        val source = snapshot()
        val expectedX = source.sampleXCoordinatesM.map { (it - source.bounds.minX).toFloat() }.toSet()
        val expectedZ = source.sampleYCoordinatesM.map { (it - source.bounds.minY).toFloat() }.toSet()
        var referenceSouth: List<Pair<Float, Float>>? = null
        var referenceNorth: List<Pair<Float, Float>>? = null
        var referenceWest: List<Pair<Float, Float>>? = null
        var referenceEast: List<Pair<Float, Float>>? = null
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
            assertEquals(expectedX, south, "$lod south boundary samples")
            assertEquals(expectedX, north, "$lod north boundary samples")
            assertEquals(expectedZ, west, "$lod west boundary samples")
            assertEquals(expectedZ, east, "$lod east boundary samples")
            fun edge(axis: Int, boundary: Float): List<Pair<Float, Float>> = mesh.positions.indices.filter { it % 3 == axis && mesh.positions[it] == boundary }
                .map { index ->
                    val position = index / 3
                    val along = if (axis == 0) mesh.positions[position * 3 + 2] else mesh.positions[position * 3]
                    along to mesh.positions[position * 3 + 1]
                }.sortedBy { it.first }
            val southProfile = edge(2, 0f); val northProfile = edge(2, (source.bounds.maxY - source.bounds.minY).toFloat())
            val westProfile = edge(0, 0f); val eastProfile = edge(0, (source.bounds.maxX - source.bounds.minX).toFloat())
            if (referenceSouth == null) {
                referenceSouth = southProfile; referenceNorth = northProfile; referenceWest = westProfile; referenceEast = eastProfile
            } else {
                assertEquals(referenceSouth, southProfile, "$lod south height profile")
                assertEquals(referenceNorth, northProfile, "$lod north height profile")
                assertEquals(referenceWest, westProfile, "$lod west height profile")
                assertEquals(referenceEast, eastProfile, "$lod east height profile")
            }
            var projectedArea = 0.0
            val uniqueTriangles = HashSet<List<Int>>()
            for (i in mesh.indices.indices step 3) {
                val a = mesh.indices[i].toInt() and 0xffff; val b = mesh.indices[i + 1].toInt() and 0xffff; val c = mesh.indices[i + 2].toInt() and 0xffff
                assertTrue(uniqueTriangles.add(listOf(a, b, c).sorted()), "$lod has a duplicate triangle")
                val ax = mesh.positions[a * 3].toDouble(); val az = mesh.positions[a * 3 + 2].toDouble()
                val bx = mesh.positions[b * 3].toDouble(); val bz = mesh.positions[b * 3 + 2].toDouble()
                val cx = mesh.positions[c * 3].toDouble(); val cz = mesh.positions[c * 3 + 2].toDouble()
                val area = kotlin.math.abs((bx - ax) * (cz - az) - (bz - az) * (cx - ax)) / 2.0
                assertTrue(area > 0.0, "$lod contains a degenerate triangle")
                projectedArea += area
            }
            assertEquals(253.0 * 251.0, projectedArea, 1e-3, "$lod projected coverage")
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
