package com.dungeonMaster.geography

import com.dungeonMaster.generation.GeneratedWorld

data class RegionalTerrainConfig(
    val detail2KmPeakAmplitudeM: Double = 12.0,
    val detail1KmPeakAmplitudeM: Double = 4.0,
    val maxConditioningM: Double = 100.0,
    val riverThresholdM3PerYear: Double = 18_000_000.0
) {
    init {
        require(detail2KmPeakAmplitudeM >= 0.0 && detail1KmPeakAmplitudeM >= 0.0)
        require(maxConditioningM >= 0.0 && riverThresholdM3PerYear >= 0.0)
    }
}

/**
 * Complete input contract for one regional generation. Authoritative world/graph/partition
 * authorities and region geometry are required; configuration, boundary overrides, lake
 * feedback and precomputed identities/metrics retain their established defaults and reuse.
 */
internal data class RegionalTerrainGenerationRequest(
    val world: GeneratedWorld,
    val bounds: OwnedRegionBounds,
    val regionSizeM: Double,
    val cellSizeM: Int,
    val graph: EffectiveHydrologyGraphV1,
    val partition: RegionalPartitionResult,
    val physicalInventory: List<PhysicalCellInventory>,
    val config: RegionalTerrainConfig = RegionalTerrainConfig(),
    val sharedBoundaryElevationByCrossing: Map<String, Double> = emptyMap(),
    val lakeSpillwayImports: List<RegionalLakeSpillwayImport> = emptyList(),
    val lakeCascadeTransfers: List<RegionalLakeCascadeTransfer> = emptyList(),
    val precomputedSpatialContracts: Map<RegionId, RegionalSpatialFlowContract>? = null,
    val precomputedGraphIdentity: String? = null,
    val metrics: RegionalGenerationMetrics? = null
)

/** Source-reconstructed logical lake outflow routed into its authoritative outlet-owner region. */
data class RegionalLakeSpillwayImport(
    val lakeId: String,
    val spillwayEdgeId: String,
    val outletParentCell: Int,
    val downstreamNode: String,
    val annualVolumeM3PerYear: Double
) {
    init {
        require(lakeId.isNotBlank() && spillwayEdgeId.isNotBlank() && downstreamNode.isNotBlank())
        require(outletParentCell >= 0 && annualVolumeM3PerYear.isFinite() && annualVolumeM3PerYear >= 0.0)
    }
}

/** Reconstructed authoritative transfer between two logical lakes; never injected into land runoff. */
data class RegionalLakeCascadeTransfer(
    val id: String,
    val fromLakeId: String,
    val toLakeId: String,
    val annualVolumeM3PerYear: Double,
    val spillwayParentCell: Int? = null,
    val outletParentCell: Int? = null,
    val parentRasterPath: List<Int> = emptyList()
) {
    init {
        require(id.isNotBlank() && fromLakeId.isNotBlank() && toLakeId.isNotBlank() && fromLakeId != toLakeId)
        require(annualVolumeM3PerYear.isFinite() && annualVolumeM3PerYear >= 0.0)
        require((spillwayParentCell == null) == (outletParentCell == null))
        require(parentRasterPath.isEmpty() || (parentRasterPath.size >= 2 &&
            parentRasterPath.first() == spillwayParentCell && parentRasterPath[1] == outletParentCell))
    }
}

data class RegionalPhysicalBoundaryPort(
    val transferId: String,
    val crossingX_M: Double,
    val crossingY_M: Double,
    val direction: String,
    val annualVolumeM3PerYear: Double,
    val fromCell: Int,
    val toCell: Int,
    val adjacentChildCell: Int,
    val drainageDestinationChildCell: Int,
    val intermediateRegions: List<RegionId>,
    val crossingSequenceIndex: Int = 0,
    val crossingId: String = transferId,
    val routingEntryChildCell: Int = adjacentChildCell,
    val adaptiveConnectorPath: List<RefinedCellId> = emptyList()
)

/** Physical regional D8 balance; lake-node and accounting-only terms are parallel diagnostics. */
data class RegionalResolvedWaterLedger(
    val region: RegionId,
    val landPrecipitationM3PerYear: Double,
    val lakePrecipitationM3PerYear: Double,
    val landLossesM3PerYear: Double,
    val lakeLossesM3PerYear: Double,
    val physicalBoundaryInflowM3PerYear: Double,
    val transitInflowM3PerYear: Double,
    val lakeSpillwayInflowM3PerYear: Double,
    val lakeAccountingInflowM3PerYear: Double,
    val physicalBoundaryOutflowM3PerYear: Double,
    val transitOutflowM3PerYear: Double,
    val lakeAccountingOutflowM3PerYear: Double,
    val terminalDischargeM3PerYear: Double,
    val residualM3PerYear: Double
)

/** One generated, research-only L1 region and its separately retained physical inventory. */
data class RegionalTerrainResult(
    val status: String,
    val region: RegionId,
    val bounds: OwnedRegionBounds,
    val cellSizeM: Int,
    val width: Int,
    val height: Int,
    val parentElevationM: DoubleArray,
    val originalElevationM: DoubleArray,
    val conditionedElevationM: DoubleArray,
    val precipitationM3PerYear: DoubleArray,
    val lossesM3PerYear: DoubleArray,
    val localNetRunoffM3PerYear: DoubleArray,
    val drainage: RegionalDrainageResult,
    val mandatoryConnectionCount: Int,
    val boundaryVolumeDiscrepancyM3PerYear: Double,
    val graphIdentity: String,
    val message: String? = null,
    val inheritedRiverCells: Set<Int> = emptySet(),
    val actualBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val expectedBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val parentCellToChild: Map<Int, Int> = emptyMap(),
    val importedBoundaryFlowByChild: Map<Int, Double> = emptyMap(),
    val importedBoundaryFlowByTransfer: Map<String, Double> = emptyMap(),
    val authoritativeDestinationByAnchor: Map<Int, Int> = emptyMap(),
    val mandatoryDownstream: Map<Int, Int> = emptyMap(),
    val physicalSourceParentsByChild: Map<Int, Set<Int>> = emptyMap(),
    val physicalBoundaryPorts: List<RegionalPhysicalBoundaryPort> = emptyList(),
    val actualBoundaryFlowByPort: Map<String, Double> = emptyMap(),
    val expectedBoundaryFlowByPort: Map<String, Double> = emptyMap(),
    val spatialFlowContract: RegionalSpatialFlowContract? = null,
    val transitPathCells: Set<Int> = emptySet(),
    val routingAnchorByChild: IntArray? = null,
    val expectedTerminalByChild: IntArray? = null,
    val adaptiveRefinementPatches: List<AdaptiveRefinementPatch> = emptyList(),
    val adaptiveFlowPaths: List<AdaptiveFlowPath> = emptyList(),
    val typedAdaptiveConnectorRoutes: List<TypedAdaptiveConnectorRoute> = emptyList(),
    val sharedBoundaryElevationByCrossing: Map<String, Double> = emptyMap(),
    val lakeInflowByTerminalCellM3PerYear: Map<Int, Double> = emptyMap(),
    val lakeInflowByLakeM3PerYear: Map<String, Double> = emptyMap(),
    val regionalLakeGraph: RegionalLakeGraph? = null,
    val refinedLakeFootprints: Map<String, RegionalLakeFootprintFragment> = emptyMap(),
    val lakeShorelines: Map<String, RegionalLakeShorelineGeometry> = emptyMap(),
    val logicalDestinationByAnchor: Map<Int, RegionalRouteDestination> = emptyMap(),
    val lakeSpillwayOutflowM3PerYear: Map<String, Double> = emptyMap(),
    val lakeSpillwayOutletChildByLake: Map<String, Int> = emptyMap(),
    val lakeSpillwayOutletNodeByLake: Map<String, String> = emptyMap(),
    val resolvedWaterLedger: RegionalResolvedWaterLedger? = null
)

