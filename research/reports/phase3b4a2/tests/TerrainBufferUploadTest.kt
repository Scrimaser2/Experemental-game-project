package com.dungeonMaster.lwjgl3

import com.dungeonMaster.rendering.terrain.RenderLod
import com.dungeonMaster.rendering.terrain.TerrainMeshData
import com.dungeonMaster.rendering.terrain.TerrainGpuFailureKind
import com.dungeonMaster.rendering.terrain.TerrainGpuUploadException
import com.dungeonMaster.spatial.ChunkKey
import com.dungeonMaster.spatial.ChunkSpatialIdentity
import com.dungeonMaster.spatial.SpatialBounds
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TerrainBufferUploadTest {
    private open class Target(private val failOn: String) : TerrainBufferUploadTarget {
        var closed = 0
        var verticesCalled = false
        var indicesCalled = false
        var fatalVertexFailure: Throwable? = null
        override fun setVertices(values: FloatArray) {
            verticesCalled = true
            fatalVertexFailure?.let { throw it }
            if (failOn == "vertices") error("vertex upload failed")
        }
        override fun setIndices(values: ShortArray) {
            indicesCalled = true
            if (failOn == "indices") error("index upload failed")
        }
        override open fun close() { closed++ }
    }

    private val data = TerrainMeshData(
        ChunkSpatialIdentity("upload-world", "upload-config", ChunkKey(0, 0)),
        "content", RenderLod.NEAR,
        positions = floatArrayOf(0f, 0f, 0f), normals = floatArrayOf(0f, 1f, 0f),
        colors = floatArrayOf(0.2f, 0.3f, 0.4f), indices = shortArrayOf(0),
        bounds = SpatialBounds(0.0, 0.0, 1.0, 1.0), minElevationM = 0.0, maxElevationM = 0.0,
        restricted = false
    )

    @Test
    fun `vertex upload failure disposes the partially allocated target exactly once`() {
        val target = Target("vertices")
        val failure = assertThrows(IllegalStateException::class.java) { uploadTerrainBuffers(data, target) }
        assertEquals("vertex upload failed", failure.message)
        assertTrue(target.verticesCalled)
        assertFalse(target.indicesCalled)
        assertEquals(1, target.closed)
    }

    @Test
    fun `index upload failure disposes target after vertices were uploaded`() {
        val target = Target("indices")
        val failure = assertThrows(IllegalStateException::class.java) { uploadTerrainBuffers(data, target) }
        assertEquals("index upload failed", failure.message)
        assertTrue(target.verticesCalled)
        assertTrue(target.indicesCalled)
        assertEquals(1, target.closed)
    }

    @Test
    fun `cleanup failure is retained as suppressed while upload error propagates`() {
        val target = object : Target("vertices") {
            override fun close() { super.close(); error("dispose failed") }
        }
        val failure = assertThrows(IllegalStateException::class.java) { uploadTerrainBuffers(data, target) }
        assertEquals("vertex upload failed", failure.message)
        assertEquals("dispose failed", failure.suppressed.single().message)
        assertEquals(1, target.closed)
    }

    @Test
    fun `fatal graphics error also disposes the partially allocated target`() {
        val target = Target("none")
        val fatal = AssertionError("fatal graphics error")
        target.fatalVertexFailure = fatal
        val failure = assertThrows(AssertionError::class.java) { uploadTerrainBuffers(data, target) }
        assertSame(fatal, failure)
        assertEquals(1, target.closed)
    }

    @Test
    fun `invalid mesh buffers are classified before requiring an OpenGL context`() {
        val failure = assertThrows(TerrainGpuUploadException::class.java) {
            LibGdxTerrainGpuDevice().upload(data)
        }
        assertEquals(TerrainGpuFailureKind.INVALID_MESH_DATA, failure.kind)
    }

    @Test
    fun `missing OpenGL context is classified before native allocation`() {
        val validTriangle = data.copy(
            positions = floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f),
            normals = floatArrayOf(0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f),
            colors = floatArrayOf(.2f, .3f, .4f, .2f, .3f, .4f, .2f, .3f, .4f),
            indices = shortArrayOf(0, 1, 2)
        )
        val failure = assertThrows(TerrainGpuUploadException::class.java) {
            LibGdxTerrainGpuDevice().upload(validTriangle)
        }
        assertEquals(TerrainGpuFailureKind.INVALID_GRAPHICS_CONTEXT, failure.kind)
    }
}
