package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionalTerrainSnapshot

/** Maps source qualification evidence to explicit per-feature capabilities. */
internal object SourceQualificationPolicy {
    fun capabilities(snapshot: RegionalTerrainSnapshot): List<ComponentCapability> {
        val terrain = terrainCapability(snapshot)
        val lakes = lakeCapability(snapshot)
        return listOf(
            ComponentCapability("original-elevation", terrain, snapshot.message),
            ComponentCapability("conditioned-elevation", terrain, snapshot.message),
            ComponentCapability("effective-drainage", terrain, snapshot.message),
            ComponentCapability("physical-river-crossings", terrainCapability(snapshot),
                snapshot.message ?: "Canonical crossings are available; independent physical route continuity is not qualified"),
            ComponentCapability("lake-footprint", lakes,
                if (snapshot.lakeIds.isEmpty()) null else snapshot.message ?: "Scoped regional result; independent closure not implied"),
            ComponentCapability("lake-shoreline-and-bathymetry",
                if (snapshot.lakeIds.isEmpty()) SpatialCapability.NOT_APPLICABLE else SpatialCapability.UNSUPPORTED,
                "Historical shoreline and bathymetry qualification remains incomplete")
        )
    }

    private fun terrainCapability(snapshot: RegionalTerrainSnapshot): SpatialCapability = when {
        snapshot.status == "PASS" -> SpatialCapability.AVAILABLE
        snapshot.status.contains("UNSATISFIED") -> SpatialCapability.UNSATISFIED
        snapshot.status.contains("NOT_EVALUATED") -> SpatialCapability.NOT_EVALUATED
        else -> SpatialCapability.PARTIALLY_QUALIFIED
    }

    private fun lakeCapability(snapshot: RegionalTerrainSnapshot): SpatialCapability = when {
        snapshot.lakeIds.isEmpty() -> SpatialCapability.NOT_APPLICABLE
        snapshot.status == "PASS" -> SpatialCapability.PARTIALLY_QUALIFIED
        snapshot.status.contains("UNSATISFIED") -> SpatialCapability.UNSATISFIED
        else -> SpatialCapability.UNSUPPORTED
    }
}
