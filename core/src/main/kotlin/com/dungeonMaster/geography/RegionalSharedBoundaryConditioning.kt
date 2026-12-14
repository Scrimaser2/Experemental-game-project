package com.dungeonMaster.geography

import com.dungeonMaster.geography.regionalstage.RegionalRoutingResult

/** Applies the shared crossing elevation constraint to the published child drainage profile. */
internal object RegionalSharedBoundaryConditioning {
    fun apply(
        resolvedDrainage: RegionalDrainageResult,
        spatialPorts: List<SpatialBoundaryPort>,
        sharedBoundaryElevationByCrossing: Map<String, Double>,
        routingResult: RegionalRoutingResult,
        originalElevationM: DoubleArray,
        region: RegionId,
        maxConditioningM: Double
    ): RegionalDrainageResult {
        val sharedProfileElevation = resolvedDrainage.conditionedElevationM.copyOf()
        spatialPorts.filter { it.destinationRegion == region }.sortedBy { it.crossingId }.forEach { port ->
            applyPortConstraint(port, sharedProfileElevation, sharedBoundaryElevationByCrossing,
                routingResult, region, resolvedDrainage.downstream)
        }
        val actualMaximumConditioning = maxOf(
            resolvedDrainage.maximumConditioningM,
            sharedProfileElevation.indices.maxOfOrNull { cell ->
                kotlin.math.abs(sharedProfileElevation[cell] - originalElevationM[cell])
            } ?: 0.0)
        return resolvedDrainage.copy(
            conditionedElevationM = sharedProfileElevation,
            maximumConditioningM = actualMaximumConditioning,
            status = if (actualMaximumConditioning > maxConditioningM + 1e-9) "UNSATISFIED_CONSTRAINTS" else resolvedDrainage.status,
            message = if (actualMaximumConditioning > maxConditioningM + 1e-9)
                "Shared-boundary conditioning exceeds $maxConditioningM m" else resolvedDrainage.message
        )
    }

    private fun applyPortConstraint(
        port: SpatialBoundaryPort,
        profile: DoubleArray,
        sharedByCrossing: Map<String, Double>,
        routingResult: RegionalRoutingResult,
        region: RegionId,
        downstream: IntArray
    ) {
        val shared = sharedByCrossing[port.crossingId] ?: return
        if (routingResult.typedAdaptiveConnectorRoutes.any { it.crossingId == port.crossingId }) return
        var at = routingResult.adaptiveRoutingEntryByPort[port.crossingId]
            ?: routingResult.crossingChild[port.crossingId] ?: return
        if (at !in profile.indices) return
        profile[at] = minOf(profile[at], shared - .01)
        val seen = hashSetOf<Int>()
        while (at in downstream.indices && seen.add(at)) {
            val next = downstream[at]
            if (next !in profile.indices) break
            profile[next] = minOf(profile[next], profile[at] - .01)
            at = next
        }
    }
}
