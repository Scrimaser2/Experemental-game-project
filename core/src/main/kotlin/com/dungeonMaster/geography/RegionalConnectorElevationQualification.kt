package com.dungeonMaster.geography

/** Independently checks each adaptive connector's shared endpoint and conditioned profile. */
internal object RegionalConnectorElevationQualification {
    fun isValid(
        routes: List<TypedAdaptiveConnectorRoute>,
        sharedBoundaryElevationByCrossing: Map<String, Double>,
        drainage: RegionalDrainageResult,
        maxConditioningM: Double
    ): Boolean = routes.all { route ->
        val shared = sharedBoundaryElevationByCrossing[route.crossingId]
        (shared == null || kotlin.math.abs(shared - route.crossingConditionedElevationM) <= 1e-9) &&
            route.vertices.all { kotlin.math.abs(it.conditionedElevationM - it.originalElevationM) <= maxConditioningM + 1e-9 } &&
            route.vertices.zipWithNext()
                .all { (a, b) -> a.conditionedElevationM >= b.conditionedElevationM + .009 } &&
            route.vertices.firstOrNull()
                ?.let { first -> shared == null || first.conditionedElevationM <= shared - .009 } == true &&
            route.vertices.lastOrNull()?.let { last ->
                last.conditionedElevationM >= drainage.conditionedElevationM.getOrElse(route.terminalChildCell) { Double.POSITIVE_INFINITY } + .009
            } == true
    }
}
