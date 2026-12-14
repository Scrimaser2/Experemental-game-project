package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.*

import com.dungeonMaster.spatial.*

/** Values used to close the land-flow ledger after routing has produced terminal fluxes. */
internal data class RegionalWaterAccountingInput(
    val region: RegionId,
    val precipitationM3PerYear: DoubleArray,
    val lossesM3PerYear: DoubleArray,
    val physicalInventory: List<PhysicalCellInventory>,
    val ownership: RegionOwnership,
    val spatialPorts: List<SpatialBoundaryPort>,
    val outgoingSpatialPorts: List<SpatialBoundaryPort>,
    val transitPorts: List<RegionalPhysicalBoundaryPort>,
    val transitSegments: List<RegionalTransitSegment>,
    val actualFlowByPort: Map<String, Double>,
    val drainage: RegionalDrainageResult,
    val totalOutflowM3PerYear: Double,
    val lakeAccountingInM3PerYear: Double,
    val lakeAccountingOutM3PerYear: Double,
    val externalLakeSpillwayInflowM3PerYear: Double,
    val routedLakeNodeInputM3PerYear: Double
)

/** Builds the regional physical ledger without changing qualification or research reporting. */
internal class RegionalWaterAccounting {
    fun evaluate(input: RegionalWaterAccountingInput): RegionalResolvedWaterLedger {
        val landPrecipitation = input.precipitationM3PerYear.sum()
        val landLosses = input.lossesM3PerYear.sum()
        val lakeTerms = input.physicalInventory.asSequence()
            .filter { it.lakeId != null && input.ownership.owner(it.cell) == input.region }
            .map(PhysicalWaterTermSplitter::split).toList()
        val lakePrecipitation = lakeTerms.sumOf { it.lakePrecipitationM3PerYear }
        val lakeLosses = lakeTerms.sumOf { it.lakeLossesM3PerYear }
        val transitCrossingIds = input.transitPorts.mapTo(hashSetOf()) { it.crossingId }
        val physicalBoundaryInflow = input.spatialPorts.asSequence()
            .filter { it.destinationRegion == input.region && it.crossingId !in transitCrossingIds }
            .sumOf { it.annualVolumeM3PerYear }
        val transitInflow = input.transitSegments.sumOf { it.annualVolumeM3PerYear }
        val physicalBoundaryOutflow = input.outgoingSpatialPorts.asSequence()
            .filter { it.crossingId !in transitCrossingIds }
            .sumOf { port -> input.actualFlowByPort[port.crossingId] ?: 0.0 }
        val transitOutflow = input.transitPorts.filter { it.direction == "OUT" }
            .sumOf { input.drainage.accumulationM3PerYear.getOrElse(it.drainageDestinationChildCell) { 0.0 } }
        val terminalDischarge = (input.totalOutflowM3PerYear - physicalBoundaryOutflow - transitOutflow).coerceAtLeast(0.0)
        val lakeSpillwayInflow = input.externalLakeSpillwayInflowM3PerYear
        return RegionalResolvedWaterLedger(
            input.region, landPrecipitation, lakePrecipitation, landLosses, lakeLosses,
            physicalBoundaryInflow, transitInflow, lakeSpillwayInflow, input.lakeAccountingInM3PerYear,
            physicalBoundaryOutflow, transitOutflow, input.lakeAccountingOutM3PerYear, terminalDischarge,
            landPrecipitation + physicalBoundaryInflow + transitInflow + lakeSpillwayInflow +
                input.routedLakeNodeInputM3PerYear - landLosses - physicalBoundaryOutflow - transitOutflow - terminalDischarge
        )
    }
}
