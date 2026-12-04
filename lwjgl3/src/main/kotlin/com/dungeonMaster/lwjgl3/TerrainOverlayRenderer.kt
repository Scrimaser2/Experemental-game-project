package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.dungeonMaster.rendering.terrain.TerrainGpuResourceView
import com.dungeonMaster.spatial.CanonicalWaterFeature
import com.dungeonMaster.spatial.ExperimentalChunkSnapshot
import com.dungeonMaster.spatial.SpatialBounds
import com.dungeonMaster.spatial.WorldPosition
import com.dungeonMaster.terrain.GameplayTerrainSurface
import com.dungeonMaster.terrain.TerrainQueryStatus
import com.dungeonMaster.terrain.TerrainHeightResult
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Draws spatial diagnostics projected onto immutable gameplay-surface queries. */
internal class TerrainOverlayRenderer(
    private val lines: ShapeRenderer,
    private val surfaceAt: (Double, Double) -> TerrainHeightResult?
) {
    fun render(
        camera: PerspectiveCamera,
        worldX: Double,
        worldZ: Double,
        spatial: com.dungeonMaster.spatial.WorldSpatialConfig,
        resources: List<TerrainGpuResourceView<GpuTerrain>>,
        snapshots: List<ExperimentalChunkSnapshot>,
        groundElevationM: Double?
    ) {
        lines.projectionMatrix = camera.combined
        lines.begin(ShapeRenderer.ShapeType.Line)
        drawChunkOutlines(worldX, worldZ, resources)
        drawRegionalBoundaries(worldX, worldZ, spatial)
        drawWaterDiagnostics(worldX, worldZ, snapshots, groundElevationM)
        lines.end()
    }

    private fun drawChunkOutlines(worldX: Double, worldZ: Double, resources: List<TerrainGpuResourceView<GpuTerrain>>) {
        resources.forEach { view ->
            val resource = view.resource
            val bounds = resource.data.bounds
            val dx = (bounds.maxX - bounds.minX) / 10.0
            val dz = (bounds.maxY - bounds.minY) / 10.0
            val color = if (resource.data.restricted) Color.MAGENTA else Color(1f, 1f, 1f, .5f)
            for (step in 0 until 10) {
                val xa = bounds.minX + step * dx; val xb = if (step == 9) bounds.maxX else xa + dx
                val za = bounds.minY + step * dz; val zb = if (step == 9) bounds.maxY else za + dz
                projectedLine(xa, bounds.minY, xb, bounds.minY, color, worldX, worldZ)
                projectedLine(xa, bounds.maxY, xb, bounds.maxY, color, worldX, worldZ)
                projectedLine(bounds.minX, za, bounds.minX, zb, color, worldX, worldZ)
                projectedLine(bounds.maxX, za, bounds.maxX, zb, color, worldX, worldZ)
            }
        }
    }

    private fun drawRegionalBoundaries(worldX: Double, worldZ: Double, spatial: com.dungeonMaster.spatial.WorldSpatialConfig) {
        val regionSize = spatial.regionSizeM
        val radius = regionSize * .5
        val firstX = floor((worldX - radius) / regionSize).toInt()
        val lastX = floor((worldX + radius) / regionSize).toInt()
        val firstZ = floor((worldZ - radius) / regionSize).toInt()
        val lastZ = floor((worldZ + radius) / regionSize).toInt()
        for (regionX in firstX..lastX) {
            val x = regionX * regionSize
            var z = max(0.0, worldZ - radius)
            val end = min(spatial.worldExtentM, worldZ + radius)
            while (z < end) {
                val next = min(end, z + spatial.chunkSizeM)
                projectedLine(x, z, x, next, Color.CYAN, worldX, worldZ)
                z = next
            }
        }
        for (regionZ in firstZ..lastZ) {
            val z = regionZ * regionSize
            var x = max(0.0, worldX - radius)
            val end = min(spatial.worldExtentM, worldX + radius)
            while (x < end) {
                val next = min(end, x + spatial.chunkSizeM)
                projectedLine(x, z, next, z, Color.CYAN, worldX, worldZ)
                x = next
            }
        }
    }

    private fun drawWaterDiagnostics(worldX: Double, worldZ: Double, snapshots: List<ExperimentalChunkSnapshot>, ground: Double?) {
        snapshots.forEach { snapshot -> snapshot.waterFeatures.forEach { feature ->
            drawWaterPoint(feature, worldX, worldZ)
            feature.clippedBounds?.let { drawWaterBounds(it, worldX, worldZ, ground) }
        } }
    }

    private fun drawWaterPoint(feature: CanonicalWaterFeature, worldX: Double, worldZ: Double) {
        feature.position?.let { point ->
            val x = (point.xMeters - worldX).toFloat(); val z = (point.yMeters - worldZ).toFloat()
            lines.color = if (feature.qualified) Color.BLUE else Color.ORANGE
            surfaceAt(point.xMeters, point.yMeters)?.takeIf { it.status == TerrainQueryStatus.AVAILABLE }?.let { height ->
                val y = (height.elevationM!! + OVERLAY_OFFSET_M).toFloat()
                lines.line(x - 9f, y, z, x + 9f, y, z)
                lines.line(x, y, z - 9f, x, y, z + 9f)
            }
        }
    }

    private fun drawWaterBounds(bounds: SpatialBounds, worldX: Double, worldZ: Double, ground: Double?) {
        val x0 = (bounds.minX - worldX).toFloat(); val x1 = (bounds.maxX - worldX).toFloat()
        val z0 = (bounds.minY - worldZ).toFloat(); val z1 = (bounds.maxY - worldZ).toFloat()
        lines.color = Color.MAGENTA
        val y = (ground ?: 0.0).toFloat() + 8f
        lines.line(x0, y, z0, x1, y, z0); lines.line(x1, y, z0, x1, y, z1)
        lines.line(x1, y, z1, x0, y, z1); lines.line(x0, y, z1, x0, y, z0)
    }

    private fun projectedLine(x0: Double, z0: Double, x1: Double, z1: Double, color: Color, worldX: Double, worldZ: Double) {
        val start = surfaceAt(x0, z0); val end = surfaceAt(x1, z1)
        if (start?.status != TerrainQueryStatus.AVAILABLE || end?.status != TerrainQueryStatus.AVAILABLE) return
        lines.color = color
        lines.line((x0 - worldX).toFloat(), (start.elevationM!! + OVERLAY_OFFSET_M).toFloat(), (z0 - worldZ).toFloat(),
            (x1 - worldX).toFloat(), (end.elevationM!! + OVERLAY_OFFSET_M).toFloat(), (z1 - worldZ).toFloat())
    }

    private companion object { const val OVERLAY_OFFSET_M = 0.75 }
}
