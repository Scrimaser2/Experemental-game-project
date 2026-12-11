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
            val shared = sharedBoundaryElevationByCrossing[port.crossingId] ?: return@forEach
            if (routingResult.typedAdaptiveConnectorRoutes.any { it.crossingId == port.crossingId }) return@forEach
            var at = routingResult.adaptiveRoutingEntryByPort[port.crossingId] ?: routingResult.crossingChild[port.crossingId] ?: return@forEach
            if (at !in sharedProfileElevation.indices) return@forEach
            sharedProfileElevation[at] = minOf(sharedProfileElevation[at], shared - .01)
            val seen = hashSetOf<Int>()
            while (at in resolvedDrainage.downstream.indices && seen.add(at)) {
                val next = resolvedDrainage.downstream[at]
                if (next !in sharedProfileElevation.indices) break
                sharedProfileElevation[next] = minOf(sharedProfileElevation[next], sharedProfileElevation[at] - .01)
                at = next
            }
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
}
