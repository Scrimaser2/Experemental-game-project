package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.Lake

internal enum class ModeledLakeEndpoint {
    LAKE_INLET,
    ENDORHEIC_SINK,
    INVALID_LAKE_CONNECTION
}

/** Classifies a D8 successor that belongs to a lake using the lake model's outlet state. */
internal object RiverEndpointClassification {
    fun modeledLakeEndpoint(
        nextCell: Int,
        downstream: IntArray,
        lakeIds: IntArray,
        lakes: List<Lake>
    ): ModeledLakeEndpoint? {
        if (nextCell !in lakeIds.indices) return null
        val lakeId = lakeIds[nextCell]
        if (lakeId < 0) return null
        val lake = lakes.firstOrNull { it.id == lakeId } ?: return ModeledLakeEndpoint.INVALID_LAKE_CONNECTION
        if (lake.endorheic) return ModeledLakeEndpoint.ENDORHEIC_SINK
        if (!lake.overflowM3PerYear.isFinite() || lake.overflowM3PerYear <= 0.0) return ModeledLakeEndpoint.INVALID_LAKE_CONNECTION
        if (lake.outletCell !in downstream.indices || lakeIds[lake.outletCell] == lakeId) {
            return ModeledLakeEndpoint.INVALID_LAKE_CONNECTION
        }
        return ModeledLakeEndpoint.LAKE_INLET
    }
}
