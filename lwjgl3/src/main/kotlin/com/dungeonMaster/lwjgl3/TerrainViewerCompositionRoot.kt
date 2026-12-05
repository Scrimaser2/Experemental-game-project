package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.dungeonMaster.rendering.terrain.TerrainGpuBudget
import com.dungeonMaster.rendering.terrain.TerrainGpuResourceAccess
import com.dungeonMaster.rendering.terrain.TerrainGpuResourceManager
import com.dungeonMaster.spatial.WorldPosition

/** Per-window dependency bundle. It owns composition, while each service owns its own mutable policy/state. */
internal data class TerrainViewerSession(
    val config: TerrainViewerConfig,
    val camera: PerspectiveCamera,
    val cameraController: TerrainViewerCameraController,
    val terrainRenderer: TerrainRenderer,
    val gpuResources: TerrainGpuResourceAccess<GpuTerrain>,
    val meshLifecycle: TerrainMeshLifecycle<GpuTerrain>,
    val spatialInterest: SpatialInterestController,
    val terrainSurfaces: TerrainSurfaceRegistry
)

/** Constructs viewer dependencies on the graphics thread before the screen starts coordinating them. */
internal object TerrainViewerCompositionRoot {
    fun create(config: TerrainViewerConfig = TerrainViewerConfig()): TerrainViewerSession {
        val graphicsThread = Thread.currentThread()
        val surfaces = TerrainSurfaceRegistry()
        val cameraController = TerrainViewerCameraController()
        val gpu = TerrainGpuResourceManager(
            LibGdxTerrainGpuDevice(),
            TerrainGpuBudget(config.gpuBudget, config.gpuEstimatedBytes),
            assertGraphicsThread = {
            check(Thread.currentThread() === graphicsThread) { "Terrain GPU lifecycle must run on the graphics thread" }
        })
        return TerrainViewerSession(
            config = config,
            camera = PerspectiveCamera(55f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()),
            cameraController = cameraController,
            terrainRenderer = TerrainRenderer(),
            gpuResources = gpu,
            meshLifecycle = TerrainMeshLifecycle(config, gpu, surfaces) { WorldPosition(cameraController.worldX, cameraController.worldZ) },
            spatialInterest = SpatialInterestController(config.spatial, config.interestRadiusChunks),
            terrainSurfaces = surfaces
        )
    }

}
