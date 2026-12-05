package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.Gdx
import com.dungeonMaster.rendering.terrain.TerrainGpuDevice
import com.dungeonMaster.rendering.terrain.TerrainGpuFailureKind
import com.dungeonMaster.rendering.terrain.TerrainMeshData
import com.dungeonMaster.rendering.terrain.TerrainGpuUploadException

internal class GpuTerrain(val mesh: Mesh, val data: TerrainMeshData, val translation: Vector3 = Vector3(), var lastUse: Long = System.nanoTime()) : AutoCloseable {
    override fun close() = mesh.dispose()
}

/** Narrow upload seam so failure cleanup can be verified without constructing a GL-backed Mesh. */
internal interface TerrainBufferUploadTarget : AutoCloseable {
    fun setVertices(values: FloatArray)
    fun setIndices(values: ShortArray)
}

internal fun uploadTerrainBuffers(data: TerrainMeshData, target: TerrainBufferUploadTarget) {
    try {
        val vertices = FloatArray(data.vertexCount * 9)
        for (i in 0 until data.vertexCount) {
            val p = i * 3; val o = i * 9
            for (j in 0..2) {
                vertices[o + j] = data.positions[p + j]
                vertices[o + 3 + j] = data.normals[p + j]
                vertices[o + 6 + j] = data.colors[p + j]
            }
        }
        target.setVertices(vertices)
        target.setIndices(data.indices)
    } catch (failure: Throwable) {
        try { target.close() } catch (cleanupFailure: Throwable) { failure.addSuppressed(cleanupFailure) }
        throw failure
    }
}

/** LibGDX allocation adapter; the policy owner invokes this only on the graphics thread. */
internal class LibGdxTerrainGpuDevice : TerrainGpuDevice<GpuTerrain> {
    override fun upload(data: TerrainMeshData): GpuTerrain {
        validateMeshData(data)
        if (Gdx.gl20 == null) {
            throw TerrainGpuUploadException(TerrainGpuFailureKind.INVALID_GRAPHICS_CONTEXT, "OpenGL context is unavailable")
        }
        val mesh = try {
            Mesh(true, data.vertexCount, data.indices.size,
                VertexAttribute(Usage.Position, 3, "a_position"), VertexAttribute(Usage.Normal, 3, "a_normal"),
                VertexAttribute(Usage.ColorUnpacked, 3, "a_color"))
        } catch (failure: Exception) {
            throw TerrainGpuUploadException(TerrainGpuFailureKind.RECOVERABLE_UPLOAD,
                "Unable to allocate terrain mesh", failure)
        }
        try {
            uploadTerrainBuffers(data, object : TerrainBufferUploadTarget {
                override fun setVertices(values: FloatArray) { mesh.setVertices(values) }
                override fun setIndices(values: ShortArray) { mesh.setIndices(values) }
                override fun close() = mesh.dispose()
            })
        } catch (failure: Exception) {
            throw TerrainGpuUploadException(TerrainGpuFailureKind.RECOVERABLE_UPLOAD,
                "Unable to upload terrain mesh buffers", failure)
        }
        return GpuTerrain(mesh, data)
    }

    private fun validateMeshData(data: TerrainMeshData) {
        val vertices = data.vertexCount
        val valid = vertices > 0 && data.positions.size % 3 == 0 &&
            data.normals.size == data.positions.size && data.colors.size == data.positions.size &&
            data.indices.isNotEmpty() && data.indices.size % 3 == 0 &&
            data.positions.all { it.isFinite() } && data.normals.all { it.isFinite() } &&
            data.colors.all { it.isFinite() } &&
            data.indices.all { (it.toInt() and 0xffff) < vertices }
        if (!valid) {
            throw TerrainGpuUploadException(TerrainGpuFailureKind.INVALID_MESH_DATA, "Terrain mesh buffers are inconsistent")
        }
    }
}
