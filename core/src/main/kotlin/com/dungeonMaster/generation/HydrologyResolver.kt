package com.dungeonMaster.generation

/**
 * Approximate physical scale. One tile is cellSizeMeters square; one normalized height unit is
 * elevationRangeMeters. Climate inputs and soil infiltration capacity are mm/year; flows and
 * storage are converted to m³/year and m³ using cellAreaM2.
 */
data class HydrologyConfig(
    val cellSizeMeters: Float = 2_000f,
    val elevationRangeMeters: Float = 3_500f,
    val depressionMinDepthMeters: Float = 5f,
    val minimumLakeAreaCells: Int = 3,
    val minimumLakeDepthMeters: Float = 0.5f,
    val lakeInfiltrationMmPerYear: Float = 18f,
    val minimumRiverDischargeM3PerYear: Float = 18_000_000f,
    val maximumRiverSources: Int = 24
) {
    init {
        require(cellSizeMeters > 0f && elevationRangeMeters > 0f)
        require(depressionMinDepthMeters >= 0f && lakeInfiltrationMmPerYear >= 0f)
        require(minimumLakeAreaCells >= 1 && minimumLakeDepthMeters >= 0f)
        require(minimumRiverDischargeM3PerYear >= 0f && maximumRiverSources > 0)
    }
    val cellAreaM2: Double get() = cellSizeMeters.toDouble() * cellSizeMeters
}

data class DepressionBasin(
    val id: Int,
    val cells: IntArray,
    val spillCell: Int,
    val outletCell: Int,
    val spillElevationMeters: Float,
    val maximumVolumeM3: Double,
    val catchmentAreaCells: Float
)

data class Lake(
    val id: Int,
    val basinId: Int,
    val cells: IntArray,
    val surfaceElevationMeters: Float,
    val volumeM3: Double,
    val areaCells: Int,
    val inflowM3PerYear: Double,
    val precipitationM3PerYear: Double,
    val evaporationLossM3PerYear: Double,
    val infiltrationLossM3PerYear: Double,
    val overflowM3PerYear: Double,
    val outletCell: Int,
    val endorheic: Boolean,
    val equilibriumResidualM3PerYear: Double
) {
    val totalInflowM3PerYear get() = inflowM3PerYear + precipitationM3PerYear
    /** Residual is the implied annual storage change for this static snapshot. */
    val storageChangeM3PerYear get() = equilibriumResidualM3PerYear
    val conservationErrorM3PerYear get() = totalInflowM3PerYear - evaporationLossM3PerYear - infiltrationLossM3PerYear - overflowM3PerYear - storageChangeM3PerYear
}

/** Difference between the unmodified terrain flow and the flow that leaves a lake basin. */
data class CascadeTransfer(
    val fromBasinId: Int,
    val toBasinId: Int,
    val baselineFlowM3PerYear: Double,
    val actualFlowM3PerYear: Double,
    val appliedAdjustmentM3PerYear: Double
) {
    val adjustmentM3PerYear get() = actualFlowM3PerYear - baselineFlowM3PerYear
    val conservationErrorM3PerYear get() = baselineFlowM3PerYear + appliedAdjustmentM3PerYear - actualFlowM3PerYear
}

/** Drainage directions and accumulated runoff derived only from the generated height field. */
data class Hydrology(
    val downstream: IntArray,
    val accumulation: FloatArray,
    val localRunoffM3PerYear: FloatArray,
    val landEvaporationM3PerYear: FloatArray,
    val landInfiltrationM3PerYear: FloatArray,
    val landConservationErrorM3PerYear: Double,
    val filledHeight: FloatArray,
    val watershedIds: IntArray,
    val depressionIds: IntArray,
    val basins: List<DepressionBasin>,
    val lakes: List<Lake>,
    val cascadeTransfers: List<CascadeTransfer>,
    val cascadeAdjustments: List<CascadeAdjustmentTransfer>,
    val lakeIds: IntArray,
    val riverMask: BooleanArray,
    val riverThreshold: Float,
    val riverPaths: List<IntArray>,
    val gridSize: Int,
    val cellSizeMeters: Float,
    val elevationRangeMeters: Float
)

/** Priority-Flood drainage, depression inventory, static lake balance and river tracing. */
internal object HydrologyResolver {
    private val neighbors = arrayOf(
        HydrologyNeighbor(-1, -1, 1.4142135f), HydrologyNeighbor(0, -1, 1f), HydrologyNeighbor(1, -1, 1.4142135f),
        HydrologyNeighbor(-1, 0, 1f), HydrologyNeighbor(1, 0, 1f),
        HydrologyNeighbor(-1, 1, 1.4142135f), HydrologyNeighbor(0, 1, 1f), HydrologyNeighbor(1, 1, 1.4142135f)
    )

    fun resolve(
        fields: NoiseFields,
        config: HydrologyConfig = HydrologyConfig(),
        timingsNanos: MutableMap<String, Long>? = null
    ): Hydrology {
        val size = fields.size
        require(size >= 3 && fields.height.all { it.size == size }) { "Hydrology fields must be square and at least 3x3" }
        var stageStart = if (timingsNanos != null) System.nanoTime() else 0L
        val flood = PriorityFloodFill(fields, neighbors).fill()
        val filled = flood.filled
        if (timingsNanos != null) { timingsNanos["priorityFlood"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val downstream = D8FlowDirectionDerivation(fields, filled, flood.parent, neighbors).derive()
        if (timingsNanos != null) { timingsNanos["d8FlowDirection"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val landAccumulator = LandRunoffAccumulator(fields, filled, downstream, config)
        val landBudget = landAccumulator.computeLandBudget()
        val runoff = landBudget.runoff
        val accumulation = landBudget.accumulation
        if (timingsNanos != null) { timingsNanos["flowAccumulation"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val watershedIds = landAccumulator.labelWatersheds()
        if (timingsNanos != null) { timingsNanos["watersheds"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val depressionIds = DepressionLabeler(fields, filled, config, neighbors).label()
        val basins = DepressionBasinBuilder(fields, depressionIds, downstream, accumulation, runoff, filled, config).build()
        if (timingsNanos != null) { timingsNanos["depressionsAndBasins"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }
        val lakeBuild = LegacyLakeCascadeBuilder(fields, depressionIds, basins, downstream, accumulation, runoff, config).build()
        val lakeIds = lakeBuild.lakeIds
        val lakes = lakeBuild.lakes
        val cascadeTransfers = lakeBuild.transfers
        if (timingsNanos != null) { timingsNanos["lakeBalanceAndCascades"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }
        val riverThreshold = config.minimumRiverDischargeM3PerYear
        val (riverMask, riverPaths) = LegacyRiverNetworkTracer(
            RiverTraceSurface(fields, downstream, accumulation, filled, neighbors),
            lakes, lakeIds, RiverSourceSelection(riverThreshold, config.maximumRiverSources)).trace()
        if (timingsNanos != null) { timingsNanos["riverNetwork"] = System.nanoTime() - stageStart }

        return Hydrology(downstream, accumulation, runoff, landBudget.landEvaporation, landBudget.landInfiltration, landBudget.landConservationError,
            filled, watershedIds, depressionIds, basins, lakes, cascadeTransfers, lakeBuild.adjustments, lakeIds,
            riverMask, riverThreshold, riverPaths, size, config.cellSizeMeters, config.elevationRangeMeters)
    }
}
