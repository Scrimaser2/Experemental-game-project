package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.io.File

/** Per-seed generation and observational row collection for the terrain baseline collector. */
internal object TerrainResearchSeedRun {

    internal class Collectors {
        val rows = mutableListOf<TerrainResearchMeasurement.Row>()
        val lakeRows = mutableListOf<String>()
        val depressionRows = mutableListOf<String>()
        val segmentRows = mutableListOf<String>()
        val geometryRows = mutableListOf<String>()
        val sinuosityRows = mutableListOf<String>()
        val directionalRows = mutableListOf<String>()
        val pairedRows = mutableListOf<String>()
        val distributionRows = mutableListOf<String>()
        val performance = mutableListOf<String>()
        val potentialRows = mutableListOf<String>()
        val cascadeRows = mutableListOf<String>()
    }

    private data class GeneratedSeed(
        val fields: NoiseFields,
        val hydrology: Hydrology,
        val timing: LinkedHashMap<String, Long>,
        val total: Long
    )

    fun runSeed(seed: Long, index: Int, seedCount: Int, collectors: Collectors) {
        val generated = generateSeed(seed)
        val fields = generated.fields
        val h = generated.hydrology
        val row = TerrainResearchMeasurement.measure(seed, fields, h, generated.timing, generated.total)
        collectors.rows += row
        val strahler = TerrainResearchGeometry.strahlerOrders(h)
        collectors.distributionRows += TerrainResearchMeasurement.terrainDistributions(seed, fields, h)
        collectors.depressionRows += depressionRows(seed, fields, h)
        collectors.potentialRows += basinRows(seed, h)
        collectors.lakeRows += lakeRows(seed, fields, h)
        TerrainResearchRiverRows.appendRiverRows(seed, fields, h, strahler, collectors.segmentRows, collectors.geometryRows, collectors.sinuosityRows)
        collectors.directionalRows += TerrainResearchDirections.directionRows(seed, h)
        collectors.pairedRows += TerrainResearchDirections.pairedRiverMetrics(seed, h, fields)
        collectors.cascadeRows += cascadeRows(seed, h)
        collectors.performance += TerrainResearchBenchmark.benchmark(seed)
        println("[${index + 1}/$seedCount] seed=$seed totalMs=${generated.total / 1e6}")
    }

    private fun generateSeed(seed: Long): GeneratedSeed {
        val timing = linkedMapOf<String, Long>()
        val start = System.nanoTime()
        val fields = NoiseFields.generate(TerrainResearchCommon.SIZE, WorldSeed(seed))
        timing["noise"] = System.nanoTime() - start
        val hydroStart = System.nanoTime()
        val h = HydrologyResolver.resolve(fields, HydrologyConfig(), timing)
        System.nanoTime() - hydroStart
        val bioStart = System.nanoTime()
        BiomeResolver.resolve(fields, h)
        timing["biomes"] = System.nanoTime() - bioStart
        val total = System.nanoTime() - start
        return GeneratedSeed(fields, h, timing, total)
    }

    private fun depressionRows(seed: Long, fields: NoiseFields, h: Hydrology): List<String> {
        val size = TerrainResearchCommon.SIZE
        val schema = TerrainResearchCommon.RESULT_SCHEMA
        val groups = h.depressionIds.indices.filter { h.depressionIds[it] >= 0 }.groupBy { h.depressionIds[it] }
        return groups.toSortedMap().map { (depressionId, cells) ->
            val minCell = cells.minByOrNull { fields.height[it / size][it % size] }!!
            val minElevation = fields.height[minCell / size][minCell % size] * h.elevationRangeMeters
            val spill = cells.maxOf { h.filledHeight[it].toDouble() * h.elevationRangeMeters }
            val volume = cells.sumOf {
                (spill - fields.height[it / size][it % size] * h.elevationRangeMeters).coerceAtLeast(0.0) * HydrologyConfig().cellAreaM2
            }
            listOf(
                schema,
                seed,
                depressionId,
                cells.size,
                minCell % size,
                minCell / size,
                minElevation,
                spill,
                (spill - minElevation).coerceAtLeast(0.0),
                volume
            ).joinToString(",")
        }
    }

    private fun basinRows(seed: Long, h: Hydrology): List<String> {
        val size = TerrainResearchCommon.SIZE
        val schema = TerrainResearchCommon.RESULT_SCHEMA
        return h.basins.map { basin ->
            listOf(
                schema,
                seed,
                basin.id,
                basin.cells.size,
                basin.spillCell % size,
                basin.spillCell / size,
                basin.spillElevationMeters,
                basin.maximumVolumeM3,
                basin.catchmentAreaCells
            ).joinToString(",")
        }
    }

    private fun lakeRows(seed: Long, fields: NoiseFields, h: Hydrology): List<String> {
        val size = TerrainResearchCommon.SIZE
        val schema = TerrainResearchCommon.RESULT_SCHEMA
        val cellMeters = TerrainResearchCommon.CELL_METERS
        return h.lakes.map { lake ->
            val maxDepth = lake.cells.maxOfOrNull {
                (lake.surfaceElevationMeters - fields.height[it / size][it % size] * h.elevationRangeMeters).coerceAtLeast(0f)
            } ?: 0f
            listOf(
                schema,
                seed,
                lake.id,
                lake.basinId,
                lake.areaCells,
                lake.areaCells * cellMeters * cellMeters / 1e6,
                lake.volumeM3,
                lake.volumeM3 / (lake.areaCells * cellMeters * cellMeters),
                maxDepth,
                lake.surfaceElevationMeters,
                h.basins.getOrNull(lake.basinId)?.spillElevationMeters ?: "",
                lake.totalInflowM3PerYear,
                lake.evaporationLossM3PerYear,
                lake.infiltrationLossM3PerYear,
                lake.overflowM3PerYear,
                lake.endorheic,
                lake.equilibriumResidualM3PerYear,
                lake.conservationErrorM3PerYear
            ).joinToString(",")
        }
    }

    private fun cascadeRows(seed: Long, h: Hydrology): List<String> {
        val schema = TerrainResearchCommon.RESULT_SCHEMA
        return h.cascadeTransfers.map { transfer ->
            listOf(
                schema,
                seed,
                transfer.fromBasinId,
                transfer.toBasinId,
                transfer.baselineFlowM3PerYear,
                transfer.actualFlowM3PerYear,
                transfer.appliedAdjustmentM3PerYear,
                transfer.conservationErrorM3PerYear
            ).joinToString(",")
        }
    }

    fun writeArtifacts(out: java.io.File, id: String, hash: String, seeds: List<Long>, collectors: Collectors, practicalEffects: Map<String, Double>) {
        val writeTable = TerrainResearchCommon::writeTable
        writeRows(out, collectors.rows)
        writeTable(
            File(out, "hydrology-metrics.csv"),
            "schema_version,seed,land_cells,basin_count,lake_count,flowing_lakes,endorheic_lakes,cascade_links,land_balance_error_m3_per_year,river_paths,river_cells",
            collectors.rows.map { it.hydroCsv }
        )
        writeTable(File(out, "depressions.csv"), "schema_version,seed,depression_id,cells,min_x,min_y,min_elevation_m,spill_height_m,max_depth_m,max_volume_m3", collectors.depressionRows)
        writeTable(File(out, "potential-basins.csv"), "schema_version,seed,basin_id,cells,spill_x,spill_y,spill_height_m,max_volume_m3,catchment_area_cells", collectors.potentialRows)
        writeTable(
            File(out, "lakes.csv"),
            "schema_version,seed,lake_id,basin_id,area_cells,area_km2,volume_m3,mean_depth_m,max_depth_m,surface_m,spill_m,inflow_m3_per_year,evaporation_m3_per_year,infiltration_m3_per_year,overflow_m3_per_year,endorheic,equilibrium_residual_m3_per_year,conservation_error_m3_per_year",
            collectors.lakeRows
        )
        writeRemainingArtifacts(out, id, hash, seeds, collectors, practicalEffects)
    }

    private fun writeRemainingArtifacts(out: File, id: String, hash: String, seeds: List<Long>, collectors: Collectors, practicalEffects: Map<String, Double>) {
        val writeTable = TerrainResearchCommon::writeTable
        writeTable(
            File(out, "river-segments.csv"),
            "schema_version,seed,river_id,segment_id,start_x,start_y,end_x,end_y,length_m,azimuth_deg,local_slope_m_per_m,accumulated_runoff_m3_per_year,accumulation_m3_per_year,width_px,start_type,end_type,watershed_id,lake_id,strahler_order",
            collectors.segmentRows
        )
        writeTable(
            File(out, "river-geometry.csv"),
            "schema_version,seed,river_id,segment_id,mode,x0_cells,y0_cells,x1_cells,y1_cells,length_m,azimuth_deg,accumulated_runoff_m3_per_year,watershed_id,lake_id",
            collectors.geometryRows
        )
        writeTable(
            File(out, "river-sinuosity.csv"),
            "schema_version,seed,river_id,mode,window_length_m,path_length_m,straight_distance_m,sinuosity,mean_directed_slope_m_per_m,total_elevation_variation_m_per_m,mean_accumulated_runoff_m3_per_year",
            collectors.sinuosityRows
        )
        writeTable(File(out, "directional-metrics.csv"), "schema_version,seed,mode,weighting,direction,count_or_weight,axis_anisotropy", collectors.directionalRows)
        writeTable(File(out, "raw-smoothed-paired.csv"), TerrainResearchCommon.PAIRED_HEADER, collectors.pairedRows)
        TerrainResearchSummary.writePairedSummary(File(out, "raw-smoothed-bootstrap.csv"), collectors.pairedRows, practicalEffects)
        writeTable(
            File(out, "terrain-distributions.csv"),
            "schema_version,seed,metric,unit,q05,q25,median,q75,q95,mean,max,flat_fraction_below_0_01,steep_fraction_at_least_0_05",
            collectors.distributionRows
        )
        writeTable(
            File(out, "cascade-transfers.csv"),
            "schema_version,seed,from_basin_id,to_basin_id,baseline_flow_m3_per_year,actual_flow_m3_per_year,applied_adjustment_m3_per_year,conservation_error_m3_per_year",
            collectors.cascadeRows
        )
        writeTable(
            File(out, "performance.csv"),
            "schema_version,seed,stage,repeats,median_nanos,p95_nanos,min_nanos,max_nanos,jvm_version,jvm_args,processor_count,heap_used_bytes",
            collectors.performance
        )
        TerrainResearchSummary.writeStat(File(out, "summary.json"), collectors.rows)
        File(out, "report.md").writeText(TerrainResearchReport.report(id, hash, seeds, out))
    }

    private fun writeRows(out: File, rows: List<TerrainResearchMeasurement.Row>) {
        val head =
            "schema_version,seed,height_min_norm,height_max_norm,height_mean_norm,height_median_norm,height_std_norm,land_fraction,slope_mean_m_per_m,slope_median_m_per_m,slope_max_m_per_m,autocorr_lag1,land_cells,basins,lakes,flowing_lakes,endorheic_lakes,cascade_links,land_conservation_error_m3_per_year,river_paths,river_cells,total_nanos,direction_E,direction_SE,direction_S,direction_SW,direction_W,direction_NW,direction_N,direction_NE"
        TerrainResearchCommon.writeTable(
            java.io.File(out, "terrain-metrics.csv"),
            head,
            rows.map { terrainMetricsRow(it) }
        )
    }

    private fun terrainMetricsRow(it: TerrainResearchMeasurement.Row): String {
        val fixed = listOf(
            TerrainResearchCommon.RESULT_SCHEMA,
            it.seed,
            it.heightMin,
            it.heightMax,
            it.heightMean,
            it.heightMedian,
            it.heightStd,
            it.landFraction,
            it.slopeMean,
            it.slopeMedian,
            it.slopeMax,
            it.autocorr1,
            it.landCells,
            it.basins,
            it.lakes,
            it.flowing,
            it.endorheic,
            it.cascade,
            it.landError,
            it.rivers,
            it.riverCells,
            it.totalNanos
        )
        return (fixed + it.directions.toList()).joinToString(",")
    }
}
