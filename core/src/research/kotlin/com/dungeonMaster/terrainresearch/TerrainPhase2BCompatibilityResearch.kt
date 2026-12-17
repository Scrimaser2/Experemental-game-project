package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/** Replays calibrated E-D8 and compares archived Phase 2B per-seed hydrology exports. */
object TerrainPhase2BCompatibilityResearch {
    private const val N = 175
    private const val CELL = 2_000.0
    private const val RANGE = 3_500.0
    private const val VARIANT = "SIMPLEX_PRODUCTION_CALIBRATED"
    private data class Check(val seed: Long, val category: String, val id: String, val field: String, val expected: Double, val actual: Double)

    @JvmStatic fun main(args: Array<String>) {
        val opts = args.mapNotNull { it.removePrefix("--").takeIf { x -> '=' in x } }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")
        val archive = File(root, "core/build/terrain-research/noise-phase-2b")
        val seeds = File(archive, "evaluation-seeds.csv").readLines().drop(1).filter(String::isNotBlank).map { it.substringAfter(',').toLong() }
        require(seeds.size == 200 && 24301L in seeds)
        val out = File(opts["out"] ?: "research/build/artifacts/flow-phase-2c-e-d8-compatibility").canonicalFile
        require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Refusing to overwrite non-empty compatibility output: $out" }; out.mkdirs()
        val baseline = listOf("hydrology-validation.csv", "basin-metrics.csv", "lake-metrics.csv", "depression-metrics.csv", "river-network-metrics.csv")
            .associateWith { file -> File(archive, file).readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }.filter { it[2] == VARIANT }.groupBy { it[1].toLong() } }
        val checks = ArrayList<Check>(); val inputHashes = ArrayList<String>()
        for (seed in seeds) {
            val fields = NoiseFields.generate(N, WorldSeed(seed), TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED,
                TerrainClimateMode.CONTROLLED, 0.77466691f)
            val h = HydrologyResolver.resolve(fields)
            inputHashes += "$seed,${hash(fields)}"
            compareRows(checks, seed, "basins", baseline.getValue("basin-metrics.csv")[seed].orEmpty(), h.basins.map { b ->
                listOf(b.id.toString(), b.cells.size.toString(), fmt(b.cells.size * CELL * CELL), fmt(b.catchmentAreaCells * CELL * CELL), fmt(b.spillElevationMeters.toDouble()), fmt(b.maximumVolumeM3))
            }, listOf("basin_id", "depression_cells", "depression_area_m2", "catchment_area_m2", "spill_elevation_m", "potential_volume_m3"))
            compareRows(checks, seed, "depressions", baseline.getValue("depression-metrics.csv")[seed].orEmpty(),
                h.depressionIds.filter { it >= 0 }.toSet().sorted().map { id ->
                    val count = h.depressionIds.count { it == id }; listOf(id.toString(), count.toString(), fmt(count * CELL * CELL))
                }, listOf("depression_id", "cell_count", "area_m2"))
            compareRows(checks, seed, "lakes", baseline.getValue("lake-metrics.csv")[seed].orEmpty(), h.lakes.map { lake ->
                val maxDepth = lake.cells.maxOfOrNull { (lake.surfaceElevationMeters - fields.height[it / N][it % N] * RANGE.toFloat()).coerceAtLeast(0f) } ?: 0f
                listOf(lake.id.toString(), lake.basinId.toString(), lake.areaCells.toString(), fmt(lake.areaCells * CELL * CELL), fmt(lake.volumeM3), fmt(maxDepth.toDouble()),
                    fmt(lake.surfaceElevationMeters.toDouble()), fmt(lake.totalInflowM3PerYear), fmt(lake.evaporationLossM3PerYear), fmt(lake.infiltrationLossM3PerYear),
                    fmt(lake.overflowM3PerYear), lake.endorheic.toString(), fmt(lake.equilibriumResidualM3PerYear), fmt(lake.conservationErrorM3PerYear))
            }, listOf("lake_id", "basin_id", "area_cells", "area_m2", "volume_m3", "max_depth_m", "surface_elevation_m", "inflow_m3_per_year", "evaporation_loss_m3_per_year", "infiltration_loss_m3_per_year", "overflow_m3_per_year", "endorheic", "equilibrium_residual_m3_per_year", "conservation_error_m3_per_year"))
            val validation = baseline.getValue("hydrology-validation.csv").getValue(seed).single()
            val hydrologyValues = listOf(downstreamCycleCount(h.downstream).toString(), h.lakes.count { it.volumeM3 < 0.0 }.toString(), h.lakes.count { !it.conservationErrorM3PerYear.isFinite() }.toString(),
                fmt(h.lakes.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0), fmt(h.lakes.maxOfOrNull { abs(it.equilibriumResidualM3PerYear) } ?: 0.0),
                fmt(h.cascadeTransfers.maxOfOrNull { abs(it.conservationErrorM3PerYear) } ?: 0.0), fmt(h.landConservationErrorM3PerYear))
            compareSingle(checks, seed, "hydrology-validation", validation,
                listOf("downstream_cycles", "negative_lake_volumes", "nonfinite_lake_conservation", "max_abs_lake_conservation_error_m3_per_year", "max_abs_lake_equilibrium_residual_m3_per_year", "max_abs_cascade_conservation_error_m3_per_year", "land_conservation_error_m3_per_year"), hydrologyValues, 3)
            val oldRivers = baseline.getValue("river-network-metrics.csv").getValue(seed).single()
            val unique = linkedSetOf<Long>()
            h.riverPaths.forEach { path -> for (i in 0 until path.lastIndex) { val a = minOf(path[i], path[i + 1]); val b = maxOf(path[i], path[i + 1]); unique += (a.toLong() shl 32) or (b.toLong() and 0xffffffffL) } }
            val length = unique.sumOf { edge -> val a = (edge ushr 32).toInt(); val b = edge.toInt(); hypot(((a % N) - (b % N)).toDouble() * CELL, ((a / N) - (b / N)).toDouble() * CELL) }
            checkValue(checks, seed, "river-network", "network", "unique_edge_count", oldRivers[3].toDouble(), unique.size.toDouble())
            checkValue(checks, seed, "river-network", "network", "unique_length_m", oldRivers[4].toDouble(), length)
        }
        val failures = checks.filter { !isPass(it) }
        File(out, "phase-2b-e-d8-compatibility.csv").writeText("schema_version,seed,category,id,field,phase2b_value,current_value,delta,tolerance,status\n" + checks.joinToString("\n") { row(it) })
        File(out, "input-hashes.csv").writeText("schema_version,seed,fields_sha256\n" + inputHashes.joinToString("\n") { "1,$it" })
        File(out, "manifest.json").writeText("""{"schemaVersion":1,"status":"${if (failures.isEmpty()) "PASS" else "FAIL"}","terrain":"$VARIANT","routing":"PRODUCTION_D8","seedCount":${seeds.size},"calibrationCoefficient":0.77466691,"sourceManifest":"noise-phase-2b/manifest.json","checkCount":${checks.size},"failureCount":${failures.size},"implementationHash":"${hashText(File(root,"core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt").readText())}"}""")
        check(failures.isEmpty()) { "E-D8 Phase 2B compatibility failed: ${failures.take(8)}" }
        println("E-D8 Phase 2B compatibility passed: ${checks.size} per-seed checks across ${seeds.size} seeds")
    }

    private fun compareRows(checks: MutableList<Check>, seed: Long, category: String, old: List<List<String>>, current: List<List<String>>, columns: List<String>) {
        val byId = current.associateBy { it.first() }
        val oldById = old.associateBy { it[3] }
        check(byId.keys == oldById.keys) { "$category ID set changed for seed=$seed" }
        for ((id, oldRow) in oldById) {
            compareRow(checks, seed, category, id, oldRow, byId.getValue(id), columns)
        }
    }
    private fun compareRow(checks: MutableList<Check>, seed: Long, category: String, id: String, oldRow: List<String>, newRow: List<String>, columns: List<String>) {
        for (column in columns) {
            compareCell(checks, seed, category, id, oldRow, newRow, columns, column)
        }
    }
    private fun compareCell(checks: MutableList<Check>, seed: Long, category: String, id: String, oldRow: List<String>, newRow: List<String>, columns: List<String>, column: String) {
        val index = columns.indexOf(column)
        val oldValue = oldValue(column, idFieldFor(category), id, index, oldRow)
        val newValue = newValue(column, columns, newRow)
        checkValue(checks, seed, category, id, column, oldValue, newValue)
    }
    private fun idFieldFor(category: String): String =
        when (category) { "basins" -> "basin_id"; "depressions" -> "depression_id"; else -> "lake_id" }
    private fun oldValue(column: String, idField: String, id: String, index: Int, oldRow: List<String>): Double {
        if (column == idField) return id.toDouble()
        if (column == "endorheic") return if (oldRow[3 + index] == "true") 1.0 else 0.0
        return oldRow[3 + index].toDouble()
    }
    private fun newValue(column: String, columns: List<String>, newRow: List<String>): Double = when {
        column == "endorheic" -> if (newRow[columns.indexOf(column)] == "true") 1.0 else 0.0
        else -> newRow[columns.indexOf(column)].toDouble()
    }
    private fun compareSingle(checks: MutableList<Check>, seed: Long, category: String, old: List<String>, columns: List<String>, current: List<String>, start: Int) {
        columns.forEachIndexed { i, field -> checkValue(checks, seed, category, "", field, old[start + i].toDouble(), current[i].toDouble()) }
    }
    private fun checkValue(checks: MutableList<Check>, seed: Long, category: String, id: String, field: String, expected: Double, actual: Double) {
        checks += Check(seed, category, id, field, expected, actual)
    }
    private fun isPass(c: Check): Boolean = abs(c.actual - c.expected) <= maxOf(1e-3, abs(c.expected) * 1e-8)
    private fun row(c: Check): String = "1,${c.seed},${c.category},${c.id},${c.field},${fmt(c.expected)},${fmt(c.actual)},${fmt(c.actual-c.expected)},${fmt(maxOf(1e-3,abs(c.expected)*1e-8))},${if (isPass(c)) "PASS" else "FAIL"}"
    private fun hash(f: NoiseFields): String { val md=MessageDigest.getInstance("SHA-256"); listOf(f.height,f.temperature,f.moisture,f.precipitationMmPerYear,f.evaporationMmPerYear,f.infiltrationMmPerYear,f.landness).forEach { a -> a.forEach { r -> r.forEach { md.update(java.nio.ByteBuffer.allocate(4).putFloat(it).array()) } } }; f.landMask.forEach { r -> r.forEach { md.update((if(it)1 else 0).toByte()) } }; return md.digest().joinToString("") { "%02x".format(it) } }
    private fun downstreamCycleCount(downstream: IntArray): Int {
        val indegree = IntArray(downstream.size)
        downstream.forEach { if (it >= 0) indegree[it]++ }
        val queue = java.util.ArrayDeque<Int>()
        for (i in indegree.indices) if (indegree[i] == 0) queue.add(i)
        var visited = 0
        while (queue.isNotEmpty()) {
            val i = queue.removeFirst(); visited++
            val next = downstream[i]
            if (next >= 0 && --indegree[next] == 0) queue.add(next)
        }
        return downstream.size - visited
    }
    private fun hashText(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun fmt(v: Double) = String.format(Locale.ROOT,"%.9g",v)
}
