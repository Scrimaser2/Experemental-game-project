package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import kotlin.math.hypot

/** River segment, geometry and endpoint rows for one seed (verbatim arithmetic from the original runner). */
internal object TerrainResearchRiverRows {

    fun appendRiverRows(
        seed: Long,
        fields: NoiseFields,
        h: Hydrology,
        strahler: IntArray,
        segmentRows: MutableList<String>,
        geometryRows: MutableList<String>,
        sinuosityRows: MutableList<String>
    ) {
        h.riverPaths.forEachIndexed { riverId, path ->
            appendSegmentRows(seed, riverId, path, fields, h, strahler, segmentRows)
            appendModeGeometry(seed, riverId, path, fields, h, geometryRows, sinuosityRows)
        }
    }

    private fun appendModeGeometry(
        seed: Long,
        riverId: Int,
        path: IntArray,
        fields: NoiseFields,
        h: Hydrology,
        geometryRows: MutableList<String>,
        sinuosityRows: MutableList<String>
    ) {
        val rawPoints = path.map { (it % TerrainResearchCommon.SIZE + .5) to (it / TerrainResearchCommon.SIZE + .5) }
        val smoothPoints = RiverGeometryResolver.smooth(path, h, tilePixels = 1, stepsPerSegment = 8)
            .map { it.x.toDouble() to it.y.toDouble() }
        listOf("RAW_D8_GEOMETRY" to rawPoints, "CURRENT_SMOOTHED_GEOMETRY" to smoothPoints).forEach { (mode, points) ->
            appendGeometryRows(seed, riverId, path, points, mode, h, geometryRows)
            TerrainResearchSinuosity.addSinuosityWindows(
                TerrainResearchSinuosity.SinuosityRequest(sinuosityRows, seed, riverId, path, points, mode, fields, h)
            )
        }
    }

    private fun appendGeometryRows(
        seed: Long,
        riverId: Int,
        path: IntArray,
        points: List<Pair<Double, Double>>,
        mode: String,
        h: Hydrology,
        geometryRows: MutableList<String>
    ) {
        for (i in 0 until points.lastIndex) {
            val (x0, y0) = points[i]
            val (x1, y1) = points[i + 1]
            val dx = (x1 - x0) * TerrainResearchCommon.CELL_METERS
            val dy = (y1 - y0) * TerrainResearchCommon.CELL_METERS
            val length = hypot(dx, dy)
            if (length <= 1e-6) continue
            val angle = TerrainResearchGeometry.screenAngleDegrees(dx, dy)
            val edge = TerrainResearchGeometry.geometryEdgeIndex(i, points.size, path.size)
            geometryRows += listOf(
                TerrainResearchCommon.RESULT_SCHEMA,
                seed,
                riverId,
                i,
                mode,
                x0,
                y0,
                x1,
                y1,
                length,
                angle,
                h.accumulation[path[edge]],
                h.watershedIds[path.first()],
                h.lakeIds[path.first()]
            ).joinToString(",")
        }
    }

    private fun appendSegmentRows(
        seed: Long,
        riverId: Int,
        path: IntArray,
        fields: NoiseFields,
        h: Hydrology,
        strahler: IntArray,
        segmentRows: MutableList<String>
    ) {
        val size = TerrainResearchCommon.SIZE
        val cellMeters = TerrainResearchCommon.CELL_METERS
        for (i in 0 until path.lastIndex) {
            val a = path[i]
            val b = path[i + 1]
            val dx = (b % size - a % size).toDouble() * cellMeters
            val dy = (b / size - a / size).toDouble() * cellMeters
            val len = hypot(dx, dy)
            val flow = h.accumulation[a].toDouble()
            val elevA = fields.height[a / size][a % size] * h.elevationRangeMeters
            val elevB = fields.height[b / size][b % size] * h.elevationRangeMeters
            val startType = if (i == 0) "source" else "channel"
            val endType = if (i == path.lastIndex - 1) riverEndpointType(path.last(), h, fields) else "channel"
            segmentRows += listOf(
                TerrainResearchCommon.RESULT_SCHEMA,
                seed,
                riverId,
                i,
                a % size,
                a / size,
                b % size,
                b / size,
                len,
                TerrainResearchGeometry.screenAngleDegrees(dx, dy),
                (elevA - elevB) / len,
                flow,
                flow,
                RiverWidthResolver.radiusPixels(h.accumulation[a], h.riverThreshold) * 2,
                startType,
                endType,
                h.watershedIds[a],
                h.lakeIds[b],
                strahler[a]
            ).joinToString(",")
        }
    }

    fun riverEndpointType(cell: Int, h: Hydrology, fields: NoiseFields): String {
        if (h.lakeIds[cell] >= 0) return "lake"
        val next = h.downstream[cell]
        if (next == -1) return "mouth"
        if (next !in h.downstream.indices) return "invalidDownstream"
        if (!fields.landMask[next / h.gridSize][next % h.gridSize]) return "mouth"
        if (h.riverMask[next]) return "confluence"
        when (RiverEndpointClassification.modeledLakeEndpoint(next, h.downstream, h.lakeIds, h.lakes)) {
            ModeledLakeEndpoint.LAKE_INLET, ModeledLakeEndpoint.ENDORHEIC_SINK -> return "lake"
            ModeledLakeEndpoint.INVALID_LAKE_CONNECTION -> return "lakeConnectivityDefect"
            null -> Unit
        }
        return "terminal"
    }
}
