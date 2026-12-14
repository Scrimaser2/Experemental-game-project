package com.dungeonMaster.geography

import com.dungeonMaster.generation.*
import com.dungeonMaster.spatial.*

data class RefinedCellId(val coarseCell: Int, val level: Int, val subcell: Int) : Comparable<RefinedCellId> {
    override fun compareTo(other: RefinedCellId): Int =
        compareValuesBy(this, other, RefinedCellId::coarseCell, RefinedCellId::level, RefinedCellId::subcell)
}

data class RefinedPhysicalSource(
    val parentCell: Int,
    val precipitationM3PerYear: Double,
    val lossesM3PerYear: Double,
    val runoffM3PerYear: Double,
    val destinationId: String,
    val sourceSubcell: Int
)

data class RefinedSourceContribution(val parentCell: Int, val runoffM3PerYear: Double, val destinationId: String)

data class RefinedNode(
    val id: RefinedCellId,
    val xM: Double,
    val yM: Double,
    val cellSizeM: Double,
    val elevationM: Double,
    val precipitationM3PerYear: Double,
    val lossesM3PerYear: Double,
    val runoffM3PerYear: Double,
    val sourceContributions: List<RefinedSourceContribution>,
    val conditionedElevationM: Double = elevationM
)

data class TypedPhysicalConnector(
    val crossingId: String,
    val nodeId: RefinedCellId,
    val xM: Double,
    val yM: Double,
    val volumeM3PerYear: Double,
    val source: String,
    val destination: String
)

data class AdaptiveRefinementPatch(
    val coarseCell: Int,
    val level: Int,
    val nodes: List<RefinedNode>,
    val connectors: List<TypedPhysicalConnector>
)

data class AdaptiveFlowPath(
    val flowId: String,
    val path: List<RefinedCellId>,
    val destinationId: String,
    val volumeM3PerYear: Double,
    val importedTransit: Boolean,
    val coarseTransitionChildCell: Int? = null,
    val coarseContinuationChildCells: List<Int> = emptyList()
)

data class AdaptiveConnectorVertex(
    val id: RefinedCellId,
    val xM: Double,
    val yM: Double,
    val originalElevationM: Double,
    val conditionedElevationM: Double
)

data class TypedAdaptiveConnectorRoute(
    val crossingId: String,
    val crossingX_M: Double,
    val crossingY_M: Double,
    val terminalChildCell: Int,
    val volumeM3PerYear: Double,
    val crossingOriginalElevationM: Double,
    val crossingConditionedElevationM: Double,
    val vertices: List<AdaptiveConnectorVertex>
)

enum class RegionalTransferAccounting { OWNERSHIP, SPATIAL }

/** Exportable conservation terms with ownership and physical-crossing accounts kept disjoint. */
data class AdaptiveRegionalLedger(
    val localPrecipitationM3PerYear: Double,
    val localPhysicalLossesM3PerYear: Double,
    val netLocalRunoffM3PerYear: Double,
    val ownershipInflowM3PerYear: Double,
    val ownershipOutflowM3PerYear: Double,
    val spatialCrossingInflowM3PerYear: Double,
    val spatialCrossingOutflowM3PerYear: Double,
    val intermediateTransitInflowM3PerYear: Double,
    val intermediateTransitOutflowM3PerYear: Double,
    val oceanDischargeM3PerYear: Double,
    val worldBoundaryDischargeM3PerYear: Double,
    val otherTerminalDischargeM3PerYear: Double
) {
    init {
        val values = listOf(localPrecipitationM3PerYear, localPhysicalLossesM3PerYear,
            netLocalRunoffM3PerYear, ownershipInflowM3PerYear, ownershipOutflowM3PerYear,
            spatialCrossingInflowM3PerYear, spatialCrossingOutflowM3PerYear,
            intermediateTransitInflowM3PerYear, intermediateTransitOutflowM3PerYear,
            oceanDischargeM3PerYear, worldBoundaryDischargeM3PerYear, otherTerminalDischargeM3PerYear)
        require(values.all { it.isFinite() && it >= 0.0 })
        require(kotlin.math.abs(netLocalRunoffM3PerYear -
            (localPrecipitationM3PerYear - localPhysicalLossesM3PerYear)) <=
            1e-6 * maxOf(1.0, localPrecipitationM3PerYear))
    }

    fun reconstructResidual(accounting: RegionalTransferAccounting): Double {
        val incoming = when (accounting) {
            RegionalTransferAccounting.OWNERSHIP -> ownershipInflowM3PerYear + intermediateTransitInflowM3PerYear
            RegionalTransferAccounting.SPATIAL -> spatialCrossingInflowM3PerYear
        }
        val outgoing = when (accounting) {
            RegionalTransferAccounting.OWNERSHIP -> ownershipOutflowM3PerYear + intermediateTransitOutflowM3PerYear
            RegionalTransferAccounting.SPATIAL -> spatialCrossingOutflowM3PerYear
        }
        return netLocalRunoffM3PerYear + incoming - outgoing - oceanDischargeM3PerYear -
            worldBoundaryDischargeM3PerYear - otherTerminalDischargeM3PerYear
    }
}

data class SharedBoundaryElevation(
    val crossingId: String,
    val xM: Double,
    val yM: Double,
    val upstreamOriginalM: Double,
    val downstreamOriginalM: Double,
    val upstreamConditionedM: Double,
    val downstreamConditionedM: Double,
    val sharedConditionedM: Double,
    val conditioningLimitM: Double
) {
    val discontinuityM: Double get() = downstreamConditionedM - upstreamConditionedM
    val isDownhill: Boolean get() = discontinuityM <= 1e-9
    val profilesCompatible: Boolean get() = kotlin.math.abs(upstreamConditionedM - sharedConditionedM) <= 1e-9 &&
        kotlin.math.abs(downstreamConditionedM - sharedConditionedM) <= 1e-9
    val withinConditioningLimit: Boolean get() =
        kotlin.math.abs(sharedConditionedM - upstreamOriginalM) <= conditioningLimitM + 1e-9 &&
            kotlin.math.abs(sharedConditionedM - downstreamOriginalM) <= conditioningLimitM + 1e-9
    val isCompatible: Boolean get() = isDownhill && profilesCompatible && withinConditioningLimit
}

/** Resolves a physical crossing from both sides at once, independent of region build order. */
object SharedBoundaryElevationResolver {
    fun resolve(crossingId: String, xM: Double, yM: Double, upstreamOriginalM: Double,
                downstreamOriginalM: Double, conditioningLimitM: Double,
                upstreamConditionedM: Double = upstreamOriginalM,
                downstreamConditionedM: Double = downstreamOriginalM): SharedBoundaryElevation {
        require(crossingId.isNotBlank() && xM.isFinite() && yM.isFinite())
        require(upstreamOriginalM.isFinite() && downstreamOriginalM.isFinite() && conditioningLimitM >= 0.0)
        // Shared surface is canonical and symmetric. A downstream drop is retained when present;
        // otherwise the lower original side is selected to avoid introducing an uphill step.
        require(upstreamConditionedM.isFinite() && downstreamConditionedM.isFinite())
        val shared = minOf(upstreamConditionedM, downstreamConditionedM)
        return SharedBoundaryElevation(crossingId, xM, yM, upstreamOriginalM, downstreamOriginalM,
            shared, shared, shared, conditioningLimitM)
    }
}

