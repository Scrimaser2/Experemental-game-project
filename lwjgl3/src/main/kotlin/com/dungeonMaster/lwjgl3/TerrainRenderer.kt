package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.dungeonMaster.rendering.terrain.TerrainGpuResourceManager
import com.dungeonMaster.rendering.terrain.TerrainGpuResourceView
import com.dungeonMaster.rendering.terrain.TerrainMeshRequestKey

internal data class TerrainRenderStats(val drawCalls: Int, val visible: Int, val culled: Int, val vertices: Int, val triangles: Int, val cullingDisabledFrames: Long)

/** Submits admitted GPU resources and applies the renderer-only visibility policy. */
internal class TerrainRenderer {
    fun render(
        camera: PerspectiveCamera,
        shader: ShaderProgram,
        gpuResources: TerrainGpuResourceManager<GpuTerrain>,
        resources: List<TerrainGpuResourceView<GpuTerrain>>,
        requested: Map<com.dungeonMaster.spatial.ChunkKey, TerrainMeshRequestKey>,
        worldX: Double,
        worldZ: Double,
        cullingEnabled: Boolean
    ): TerrainRenderStats {
        var drawCalls = 0; var visible = 0; var culled = 0; var vertices = 0; var triangles = 0; var cullingDisabled = 0L
        shader.bind()
        shader.setUniformMatrix("u_projView", camera.combined)
        shader.setUniformf("u_lightDir", -.4f, -.8f, -.3f)
        com.badlogic.gdx.Gdx.gl.glEnable(GL20.GL_CULL_FACE)
        com.badlogic.gdx.Gdx.gl.glCullFace(GL20.GL_BACK)
        resources.forEach { view ->
            val key = view.key
            val resource = view.resource
            gpuResources.get(key)
            val wanted = requested[key.chunk]
            if (wanted == null || key != wanted && (gpuResources.get(wanted) != null || wanted.fingerprint != key.fingerprint)) return@forEach
            val bounds = resource.data.bounds
            val translation = Vector3((bounds.minX - worldX).toFloat(), 0f, (bounds.minY - worldZ).toFloat())
            resource.translation.set(translation)
            resource.lastUse = System.nanoTime()
            val box = com.badlogic.gdx.math.collision.BoundingBox(
                Vector3((bounds.minX - worldX).toFloat(), resource.data.minElevationM.toFloat(), (bounds.minY - worldZ).toFloat()),
                Vector3((bounds.maxX - worldX).toFloat(), resource.data.maxElevationM.toFloat(), (bounds.maxY - worldZ).toFloat()))
            if (cullingEnabled && !camera.frustum.boundsInFrustum(box)) { culled++; return@forEach }
            if (!cullingEnabled) cullingDisabled++
            visible++; drawCalls++
            vertices += resource.data.vertexCount
            triangles += resource.data.triangleCount
            shader.setUniformMatrix("u_world", Matrix4().setToTranslation(translation))
            shader.setUniformf("u_restricted", if (resource.data.restricted) 1f else 0f)
            resource.mesh.render(shader, GL20.GL_TRIANGLES)
        }
        com.badlogic.gdx.Gdx.gl.glDisable(GL20.GL_CULL_FACE)
        return TerrainRenderStats(drawCalls, visible, culled, vertices, triangles, cullingDisabled)
    }
}
