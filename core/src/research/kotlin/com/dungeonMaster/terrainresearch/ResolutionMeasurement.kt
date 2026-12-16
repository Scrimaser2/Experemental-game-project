package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal class ResolutionMeasureContext(
    val seed: Long,
    val size: Int,
    val detail: TerrainDetailMode,
    val cellMeters: Double,
    val cellArea: Double,
    val totalAreaKm2: Double,
    val fields: NoiseFields,
    val hydrology: Hydrology
)

/** Builds the resolution metrics from recorded pipeline observations; all arithmetic matches the baseline loops. */
internal object ResolutionMeasurement {
    fun measure(seed: Long, size: Int, detail: TerrainDetailMode): ResolutionResult {
        val cellMeters = ResolutionResearchMath.cellSizeMeters(RESOLUTION_WORLD_METERS, size)
        val minLakeCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2_000.0, cellMeters)
        val config = HydrologyConfig(
            cellSizeMeters = cellMeters.toFloat(),
            elevationRangeMeters = RESOLUTION_ELEVATION_RANGE_METERS,
            minimumLakeAreaCells = minLakeCells,
            minimumRiverDischargeM3PerYear = 18_000_000f
        )
        val runtime = Runtime.getRuntime()
        System.gc()
        val beforeUsed = runtime.totalMemory() - runtime.freeMemory()
        val allocBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val allocBefore = allocBean?.takeIf { it.isThreadAllocatedMemorySupported }?.let {
            if (!it.isThreadAllocatedMemoryEnabled) it.isThreadAllocatedMemoryEnabled = true
            it.getThreadAllocatedBytes(Thread.currentThread().id)
        }
        val gcBefore = ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionCount) }
        val gcTimeBefore = ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionTime) }
        val timings = linkedMapOf<String, Long>()
        val t0 = System.nanoTime()
        val fields = NoiseFields.generate(
            size, WorldSeed(seed), TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.CONTROLLED,
            detailMode = detail
        )
        timings["noiseGeneration"] = System.nanoTime() - t0
        val terrainElapsed = System.nanoTime() - t0
        val hydrology = HydrologyResolver.resolve(fields, config, timings)
        val hydroElapsed = System.nanoTime() - t0 - timings.getValue("noiseGeneration")
        val biomeStart = System.nanoTime()
        BiomeResolver.resolve(fields, hydrology)
        timings["biomes"] = System.nanoTime() - biomeStart
        val totalNanos = System.nanoTime() - t0
        val allocAfter = allocBean?.takeIf { it.isThreadAllocatedMemorySupported }?.getThreadAllocatedBytes(Thread.currentThread().id)
        val used = runtime.totalMemory() - runtime.freeMemory()
        val cellArea = config.cellAreaM2
        val totalAreaKm2 = size * size * cellArea / 1e6
        val context = ResolutionMeasureContext(seed, size, detail, cellMeters, cellArea, totalAreaKm2, fields, hydrology)
        val m = linkedMapOf<String, Double>()
        m.putAll(terrainBasinMetrics(context))
        m.putAll(lakeMetrics(context))
        m.putAll(ResolutionRiverMetrics.riverMetrics(context))
        m.putAll(hydrologyBalanceMetrics(context))
        m.putAll(ResolutionSuitability.suitabilityMetrics(context))
        m.putAll(performanceMetrics(used, beforeUsed, allocBefore, allocAfter, gcBefore, gcTimeBefore, totalAreaKm2))
        timings["fullPipeline"] = totalNanos
        timings["terrainGeneration"] = terrainElapsed
        timings["hydrologyTotal"] = hydroElapsed
        return ResolutionResult(seed, size, detail, m, timings)
    }

    private fun performanceMetrics(
        used: Long, beforeUsed: Long, allocBefore: Long?, allocAfter: Long?,
        gcBefore: Long, gcTimeBefore: Long, totalAreaKm2: Double
    ): Map<String, Double> {
        val memory = max(0L, used - beforeUsed).toDouble()
        return linkedMapOf(
            "heap_delta_bytes" to memory,
            "allocated_bytes" to if (allocBefore != null && allocAfter != null) (allocAfter - allocBefore).toDouble() else Double.NaN,
            "gc_count" to (ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionCount) } - gcBefore).toDouble(),
            "gc_time_ms" to (ManagementFactory.getGarbageCollectorMXBeans().sumOf { max(0L, it.collectionTime) } - gcTimeBefore).toDouble(),
            "total_area_km2" to totalAreaKm2
        )
    }

    private fun terrainBasinMetrics(ctx: ResolutionMeasureContext): Map<String, Double> {
        val h = ctx.hydrology
        val fields = ctx.fields
        val size = ctx.size
        val cellArea = ctx.cellArea
        val totalAreaKm2 = ctx.totalAreaKm2
        val cellMeters = ctx.cellMeters
        val land = fields.landMask.sumOf { line -> line.count { it }.toLong() }
        val allLand = land.toDouble()
        val elevationMean = fields.height.sumOf { it.sumOf(Float::toDouble) } / (size.toDouble() * size)
        val areaByWatershed = watershedAreaByOutlet(h)
        val catchmentAreas = areaByWatershed.values.map { it * cellArea / 1e6 }
        val basinAreas = h.basins.map { it.cells.size * cellArea / 1e6 }
        val depressionGroups = h.depressionIds.filter { it >= 0 }.groupingBy { it }.eachCount()
        val depressionAreas = depressionGroups.values.map { it * cellArea / 1e6 }
        val spillwayElevations = h.basins.map { it.spillElevationMeters.toDouble() }
        val depressCells = depressionGroups.values.sum()
        val depression = depressionStats(h, fields, size, cellArea)
        return linkedMapOf(
            "cell_size_m" to cellMeters, "cell_area_km2" to cellArea / 1e6, "world_area_km2" to totalAreaKm2,
            "land_fraction" to allLand / (size * size), "mean_height_normalized" to elevationMean,
            "basin_count" to h.basins.size.toDouble(), "drainage_outlet_count" to areaByWatershed.size.toDouble(),
            "land_cells" to allLand, "cascade_links" to h.cascadeTransfers.size.toDouble(),
            "mean_basin_area_km2" to basinAreas.resolutionAverageOrZero(), "median_basin_area_km2" to resolutionMedian(basinAreas),
            "max_basin_area_km2" to (basinAreas.maxOrNull() ?: 0.0),
            "largest_basin_fraction_land" to ((basinAreas.maxOrNull() ?: 0.0) / (land * cellArea / 1e6).coerceAtLeast(1e-12)),
            "mean_catchment_area_km2" to catchmentAreas.resolutionAverageOrZero(), "max_catchment_area_km2" to (catchmentAreas.maxOrNull() ?: 0.0),
            "catchment_area_max_km2" to (catchmentAreas.maxOrNull() ?: 0.0), "catchment_area_mean_km2" to catchmentAreas.resolutionAverageOrZero(),
            "depression_count" to depressionGroups.size.toDouble(), "depression_cells" to depressCells.toDouble(),
            "depression_density_per_1000_km2" to (depressionGroups.size * 1000.0 / totalAreaKm2),
            "depression_area_km2" to depressCells * cellArea / 1e6, "depression_mean_depth_m" to (depression.depthSum / depressCells.coerceAtLeast(1)),
            "depression_median_area_km2" to resolutionMedian(depressionAreas), "depression_max_area_km2" to (depressionAreas.maxOrNull() ?: 0.0),
            "depression_max_depth_m" to depression.maxDepth, "depression_potential_volume_km3" to (depression.volume / 1e9),
            "potential_lake_basins" to h.basins.size.toDouble(),
            "spillway_elevation_mean_m" to spillwayElevations.resolutionAverageOrZero(), "spillway_elevation_median_m" to resolutionMedian(spillwayElevations)
        )
    }

    private data class DepressionStats(val volume: Double, val depthSum: Double, val maxDepth: Double)

    private fun watershedAreaByOutlet(h: Hydrology): HashMap<Int, Int> {
        val areaByWatershed = HashMap<Int, Int>()
        h.watershedIds.forEach { if (it >= 0) areaByWatershed[it] = (areaByWatershed[it] ?: 0) + 1 }
        return areaByWatershed
    }

    private fun depressionStats(h: Hydrology, fields: NoiseFields, size: Int, cellArea: Double): DepressionStats {
        var depVolume = 0.0
        var depDepth = 0.0
        var depMax = 0.0
        h.depressionIds.forEachIndexed { i, id ->
            if (id >= 0) {
                val depth = ((h.filledHeight[i] - fields.height[i / size][i % size]) * RESOLUTION_ELEVATION_RANGE_METERS).toDouble().coerceAtLeast(0.0)
                depVolume += depth * cellArea
                depDepth += depth
                depMax = max(depMax, depth)
            }
        }
        return DepressionStats(depVolume, depDepth, depMax)
    }

    private fun lakeMetrics(ctx: ResolutionMeasureContext): Map<String, Double> {
        val h = ctx.hydrology
        val fields = ctx.fields
        val size = ctx.size
        val cellArea = ctx.cellArea
        val cellMeters = ctx.cellMeters
        val lakeAreaKm2 = h.lakes.sumOf { it.areaCells * cellArea / 1e6 }
        val lakeVolumeKm3 = h.lakes.sumOf { it.volumeM3 } / 1e9
        val lakeMeanDepths = h.lakes.map { it.volumeM3 / (it.areaCells * cellArea) }
        val lakeMaxDepth = h.lakes.maxOfOrNull { lake ->
            lake.cells.maxOfOrNull { i ->
                (lake.surfaceElevationMeters - fields.height[i / size][i % size] * RESOLUTION_ELEVATION_RANGE_METERS).toDouble().coerceAtLeast(0.0)
            } ?: 0.0
        } ?: 0.0
        val shoreline = lakeShorelineMeters(h, size, cellMeters)
        val lakeErrorAbs = h.lakes.sumOf { abs(it.conservationErrorM3PerYear) }
        val cascadeError = h.cascadeTransfers.sumOf { abs(it.conservationErrorM3PerYear) } +
            h.cascadeAdjustments.sumOf { abs(it.conservationErrorM3PerYear) }
        return linkedMapOf(
            "lake_count" to h.lakes.size.toDouble(),
            "flowing_lakes" to h.lakes.count { !it.endorheic }.toDouble(), "endorheic_lakes" to h.lakes.count { it.endorheic }.toDouble(),
            "lake_area_km2" to lakeAreaKm2, "lake_volume_km3" to lakeVolumeKm3,
            "lake_mean_depth_m" to (h.lakes.sumOf { it.volumeM3 } / h.lakes.sumOf { it.areaCells * cellArea }.coerceAtLeast(1.0)),
            "lake_median_mean_depth_m" to resolutionMedian(lakeMeanDepths), "lake_max_depth_m" to lakeMaxDepth,
            "lake_shoreline_km" to (shoreline / 1000.0),
            "lake_area_median_km2" to resolutionMedian(h.lakes.map { it.areaCells * cellArea / 1e6 }),
            "lake_volume_median_km3" to resolutionMedian(h.lakes.map { it.volumeM3 / 1e9 }),
            "lake_surface_elevation_mean_m" to h.lakes.map { it.surfaceElevationMeters.toDouble() }.resolutionAverageOrZero(),
            "lake_conservation_error_abs_m3_year" to lakeErrorAbs,
            "cascade_transfer_error_abs_m3_year" to cascadeError
        )
    }

    private fun lakeShorelineMeters(h: Hydrology, size: Int, cellMeters: Double): Double {
        var shoreline = 0.0
        for (i in h.lakeIds.indices) if (h.lakeIds[i] >= 0) shoreline += shorelineSides(h, size, i) * cellMeters
        return shoreline
    }

    private fun shorelineSides(h: Hydrology, size: Int, i: Int): Int {
        val x = i % size
        val y = i / size
        return horizontalShorelineSides(h, size, i, x) + verticalShorelineSides(h, size, i, y)
    }

    private fun horizontalShorelineSides(h: Hydrology, size: Int, i: Int, x: Int): Int {
        var sides = 0
        if (x == 0 || h.lakeIds[i - 1] < 0) sides++
        if (x == size - 1 || h.lakeIds[i + 1] < 0) sides++
        return sides
    }

    private fun verticalShorelineSides(h: Hydrology, size: Int, i: Int, y: Int): Int {
        var sides = 0
        if (y == 0 || h.lakeIds[i - size] < 0) sides++
        if (y == size - 1 || h.lakeIds[i + size] < 0) sides++
        return sides
    }

    private fun hydrologyBalanceMetrics(ctx: ResolutionMeasureContext): Map<String, Double> {
        val h = ctx.hydrology
        val fields = ctx.fields
        val size = ctx.size
        val cellArea = ctx.cellArea
        val runoffTotal = h.localRunoffM3PerYear.sumOf { it.toDouble() }
        val annualPrecipitation = annualPrecipitation(fields, size, cellArea)
        val annualEvaporation = h.landEvaporationM3PerYear.sumOf { it.toDouble() }
        val annualInfiltration = h.landInfiltrationM3PerYear.sumOf { it.toDouble() }
        val accumulationValues = h.accumulation.filter { it > 0f }.map { it.toDouble() }
        return linkedMapOf(
            "annual_precipitation_m3" to annualPrecipitation,
            "annual_runoff_m3" to runoffTotal, "annual_land_evaporation_m3" to annualEvaporation,
            "annual_land_infiltration_m3" to annualInfiltration,
            "land_balance_relative_error" to (abs(h.landConservationErrorM3PerYear) / annualPrecipitation.coerceAtLeast(1.0)),
            "flow_accumulation_mean_m3_year" to accumulationValues.resolutionAverageOrZero(),
            "flow_accumulation_median_m3_year" to resolutionMedian(accumulationValues),
            "flow_accumulation_p95_m3_year" to resolutionPercentile(accumulationValues, 0.95),
            "flow_accumulation_max_m3_year" to (accumulationValues.maxOrNull() ?: 0.0),
            "land_conservation_error_m3_year" to h.landConservationErrorM3PerYear,
            "river_threshold_m3_year" to h.riverThreshold.toDouble()
        )
    }

    private fun annualPrecipitation(fields: NoiseFields, size: Int, cellArea: Double): Double {
        var annualPrecipitation = 0.0
        for (y in 0 until size) for (x in 0 until size) if (fields.landMask[y][x]) {
            annualPrecipitation += fields.precipitationMmPerYear[y][x] * cellArea / 1000.0
        }
        return annualPrecipitation
    }
}
