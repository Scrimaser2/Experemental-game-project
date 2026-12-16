package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.Phase2FGridOps.flattenToSet
import com.dungeonMaster.terrainresearch.DiagnosticInputs
import com.dungeonMaster.terrainresearch.Phase2FGridOps.flattenToSet
import java.io.File

internal object Phase2FRepresentativeDiagnostics {
    fun representativeDiagnostics(out: File) {
        val table = File(out, "terrain-spatial-stability.csv")
        require(table.isFile) { "Missing $table" }
        val lines = table.readLines().filter(String::isNotBlank)
        val h = lines.first().split(',').withIndex().associate { it.value to it.index }
        val candidates = lines.drop(1).map { it.split(',') }.filter {
            it[h.getValue("detail_mode")] == TerrainDetailMode.FIXED_TERRAIN_SPECTRUM.name && it[h.getValue("resolution_a")] == "R175" && it[h.getValue("resolution_b")] == "R350"
        }
        require(candidates.isNotEmpty()) { "No fixed-spectrum R1/R2 comparisons found" }
        val sorted = candidates.sortedBy { it[h.getValue("land_iou")].toDouble() }
        val selected = listOf("unfavorable" to sorted.first(), "typical" to sorted[sorted.size / 2], "favorable" to sorted.last()).distinctBy { it.second[h.getValue("seed")] }
        val manifest = mutableListOf("case,seed,land_iou")
        val mode = TerrainDetailMode.FIXED_TERRAIN_SPECTRUM
        for ((case, row) in selected) {
            val seed = row[h.getValue("seed")].toLong()
            manifest += "$case,$seed,${row[h.getValue("land_iou")]}"
            renderCase(out, seed, mode)
        }
        write(File(out, "diagnostics"), "representative-map-cases.csv", manifest.first(), manifest.drop(1))
        updateManifestAndReport(out)
        println("Generated representative typical/favorable/unfavorable maps under ${File(out, "diagnostics")}")
    }

    private fun renderCase(out: File, seed: Long, mode: TerrainDetailMode) {
            val l1 = Phase2FGridOps.generateLayer(seed, 175, mode)
            val l2 = Phase2FGridOps.generateLayer(seed, 350, mode)
            val (m1, e1, b1) = common(l1, 175)
            val (m2, e2, b2) = common(l2, 350)
            val ids1 = Phase2FGridOps.labelObjects(l1.world.hydrology.lakeIds, 175)
            val ids2 = Phase2FGridOps.labelObjects(l2.world.hydrology.lakeIds, 350)
            val c1 = Phase2FGridOps.labelObjects(l1.world.hydrology.watershedIds, 175)
            val c2 = Phase2FGridOps.labelObjects(l2.world.hydrology.watershedIds, 350)
            val r1 = Phase2FGridOps.rasterize(Phase2FGridOps.boolToSet(l1.world.hydrology.riverMask, 175))
            val r2 = Phase2FGridOps.rasterize(Phase2FGridOps.boolToSet(l2.world.hydrology.riverMask, 350))
            val s1 = Phase2FGeometryMath.slopeField(e1.flatMap { it.toList() }.toDoubleArray())
            val s2 = Phase2FGeometryMath.slopeField(e2.flatMap { it.toList() }.toDoubleArray())
            val f1 = Phase2FGeometryMath.distanceTransform(Phase2FGridOps.mergeMasks(r1, Phase2FGridOps.rasterize(ids1.cells.flattenToSet())))
            val f2 = Phase2FGeometryMath.distanceTransform(Phase2FGridOps.mergeMasks(r2, Phase2FGridOps.rasterize(ids2.cells.flattenToSet())))
            val inputs = DiagnosticInputs(
                out = out,
                seed = seed,
                detail = mode,
                a = 175,
                b = 350,
                landMask = m1 to m2,
                elevations = e1.flatMap { it.toList() }.toDoubleArray() to e2.flatMap { it.toList() }.toDoubleArray(),
                biomeMap = b1 to b2,
                labeledLakes = ids1 to ids2,
                labeledCatchments = c1 to c2,
                rivers = r1 to r2,
                slopeA = s1,
                slopeB = s2,
                freshA = f1,
                freshB = f2
            )
            Phase2FDiagnostics.writeDiagnostics(inputs)
            val ra = Phase2FRouteMath.routeGrid(m1, e1.flatMap { it.toList() }.toDoubleArray(), r1, b1, ids1.cells)
            val rb = Phase2FRouteMath.routeGrid(m2, e2.flatMap { it.toList() }.toDoubleArray(), r2, b2, ids2.cells)
            val points = Phase2FRouteMath.chooseAnchors(ra.land)
            val start = Phase2FRouteMath.coarseId(points.first)
            val goal = Phase2FRouteMath.coarseId(points.second)
            val p = Phase2FSpatial.MovementProfile("foot", 2.0, 5000.0, 35.0, mapOf(Biome.FOREST.ordinal to .15, Biome.MOUNTAIN.ordinal to .8, Biome.DESERT.ordinal to .2))
            val pa = Phase2FSpatial.traverse(MovementGrid(70, 70, 5000.0, ra.elevation, ra.land, ra.river, ra.biome), MovementEndpoints(start, goal), p)
            val pb = Phase2FSpatial.traverse(MovementGrid(70, 70, 5000.0, rb.elevation, rb.land, rb.river, rb.biome), MovementEndpoints(start, goal), p)
            Phase2FDiagnostics.writeRouteMap(Phase2FDiagnostics.RouteMapRequest(out, seed, mode, 175, 350, pa.path, pb.path, ra.river, rb.river))
    }

    private fun updateManifestAndReport(out: File) {
        val manifestFile = File(out, "manifest.json")
        if (manifestFile.isFile) manifestFile.writeText(manifestFile.readText().replace("control seed 24301 only; run --diagnostics-from after the full paired export for typical/unfavorable/favorable cases", "control seed 24301 plus selected typical/unfavorable/favorable fixed-spectrum seeds"))
        val report = File(out, "qualification-phase-2f-report.md")
        if (report.isFile) report.appendText("\n\nRepresentative typical, favorable and unfavorable maps were selected by the minimum, median and maximum R1/R2 fixed-spectrum land-mask IoU. See `diagnostics/representative-map-cases.csv`.\n")
    }

    private fun common(layer: Phase2FLayer, n: Int): Triple<Array<BooleanArray>, Array<DoubleArray>, List<List<Biome>>> {
        val grid = Phase2FSpatial.Grid(n, n, PHASE2F_EXTENT, PHASE2F_EXTENT)
        val target = Phase2FSpatial.Grid(PHASE2F_COMMON, PHASE2F_COMMON, PHASE2F_EXTENT, PHASE2F_EXTENT)
        val w = layer.world
        val land = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(grid, Array(n) { y -> Array(n) { x -> w.fields.landMask[y][x] } }), target).map { r -> BooleanArray(PHASE2F_COMMON) { r[it] } }.toTypedArray()
        val biomes = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(grid, layer.biomes), target)
        val hgt = Array(n) { y -> DoubleArray(n) { x -> w.fields.height[y][x].toDouble() * 3500 } }
        val elev = Array(PHASE2F_COMMON) { y -> DoubleArray(PHASE2F_COMMON) { x -> Phase2FSpatial.bilinear(hgt, grid, Phase2FSpatial.Point((x + .5) * 1000.0, (y + .5) * 1000.0)) } }
        return Triple(land, elev, biomes)
    }

    private fun write(dir: File, name: String, header: String, rows: List<String>) = File(dir, name).writeText(header + "\n" + rows.joinToString("\n") + if (rows.isEmpty()) "" else "\n")
}
