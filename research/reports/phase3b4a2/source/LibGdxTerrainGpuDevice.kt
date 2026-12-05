package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.math.Vector3
import com.dungeonMaster.rendering.terrain.TerrainGpuDevice
import com.dungeonMaster.rendering.terrain.TerrainMeshData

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
        val mesh = Mesh(true, data.vertexCount, data.indices.size,
            VertexAttribute(Usage.Position, 3, "a_position"), VertexAttribute(Usage.Normal, 3, "a_normal"),
            VertexAttribute(Usage.ColorUnpacked, 3, "a_color"))
        uploadTerrainBuffers(data, object : TerrainBufferUploadTarget {
            override fun setVertices(values: FloatArray) { mesh.setVertices(values) }
            override fun setIndices(values: ShortArray) { mesh.setIndices(values) }
            override fun close() = mesh.dispose()
        })
        return GpuTerrain(mesh, data)
    }
}
