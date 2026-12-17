package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.Phase2FGridOps.flattenToSet
import kotlin.math.hypot

internal object Phase2FComparison {
    fun processPair(ctx: Phase2FPairContext) {
        val common = buildCommon(ctx)
        appendTerrainRow(ctx, common)
        appendLakeRows(ctx, common)
        appendCatchmentRows(ctx, common)
        appendRiverRow(ctx, common)
        Phase2FRoutes.processRoutes(ctx, common)
        Phase2FSettlement.processSettlementAndDiagnostics(ctx, common)
    }

    private fun buildCommon(ctx: Phase2FPairContext): Phase2FCommonComparison {
        val a = ctx.a
        val b = ctx.b
        val x = ctx.layerA.world
        val y = ctx.layerB.world
        val gridA = Phase2FSpatial.Grid(a, a, PHASE2F_EXTENT, PHASE2F_EXTENT)
        val gridB = Phase2FSpatial.Grid(b, b, PHASE2F_EXTENT, PHASE2F_EXTENT)
        val targetGrid = Phase2FSpatial.Grid(PHASE2F_COMMON, PHASE2F_COMMON, PHASE2F_EXTENT, PHASE2F_EXTENT)
        val landA = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridA, Array(a) { yy -> Array(a) { xx -> x.fields.landMask[yy][xx] } }), targetGrid)
        val landB = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridB, Array(b) { yy -> Array(b) { xx -> y.fields.landMask[yy][xx] } }), targetGrid)
        val biomeMapA = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridA, x.biomes), targetGrid)
        val biomeMapB = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridB, y.biomes), targetGrid)
        val heightA = Array(a) { yy -> DoubleArray(a) { xx -> x.fields.height[yy][xx].toDouble() * 3500.0 } }
        val heightB = Array(b) { yy -> DoubleArray(b) { xx -> y.fields.height[yy][xx].toDouble() * 3500.0 } }
        val masksA = Array(PHASE2F_COMMON) { BooleanArray(PHASE2F_COMMON) }
        val masksB = Array(PHASE2F_COMMON) { BooleanArray(PHASE2F_COMMON) }
        val elevationsA = DoubleArray(PHASE2F_COMMON * PHASE2F_COMMON)
        val elevationsB = DoubleArray(PHASE2F_COMMON * PHASE2F_COMMON)
        val agreement = computeCellAgreement(
            CellAgreementInput(
                masks = masksA to masksB,
                elevations = elevationsA to elevationsB,
                biomeMap = biomeMapA to biomeMapB,
                height = heightA to heightB,
                grids = gridA to gridB,
                worlds = x to y,
                sizes = a to b,
                targetGrid = targetGrid
            )
        )
        val labeledObjects = extractLabeledObjects(x, y, a, b)
        val lA = labeledObjects.lakesA
        val lB = labeledObjects.lakesB
        val cA = labeledObjects.catchmentsA
        val cB = labeledObjects.catchmentsB
        val rA = labeledObjects.riversA
        val rB = labeledObjects.riversB
        return Phase2FCommonComparison(
            landMask = masksA to masksB,
            elevations = elevationsA to elevationsB,
            biomeMap = biomeMapA to biomeMapB,
            biomeCounts = agreement.biomeA to agreement.biomeB,
            agreement = agreement.biomesAgree to agreement.landAgree,
            labeledLakes = lA to lB,
            labeledCatchments = cA to cB,
            rivers = rA to rB
        )
    }

    private data class CellAgreement(
        val biomesAgree: Long,
        val landAgree: Long,
        val biomeA: IntArray,
        val biomeB: IntArray
    )

    private class CellAgreementInput(
        val masks: Pair<Array<BooleanArray>, Array<BooleanArray>>,
        val elevations: Pair<DoubleArray, DoubleArray>,
        val biomeMap: Pair<List<List<Biome>>, List<List<Biome>>>,
        val height: Pair<Array<DoubleArray>, Array<DoubleArray>>,
        val grids: Pair<Phase2FSpatial.Grid, Phase2FSpatial.Grid>,
        val worlds: Pair<GeneratedWorld, GeneratedWorld>,
        val sizes: Pair<Int, Int>,
        val targetGrid: Phase2FSpatial.Grid
    )

    private fun computeCellAgreement(input: CellAgreementInput): CellAgreement {
        val masksA = input.masks.first
        val masksB = input.masks.second
        val elevationsA = input.elevations.first
        val elevationsB = input.elevations.second
        val biomeMapA = input.biomeMap.first
        val biomeMapB = input.biomeMap.second
        val heightA = input.height.first
        val heightB = input.height.second
        val gridA = input.grids.first
        val gridB = input.grids.second
        val x = input.worlds.first
        val y = input.worlds.second
        val a = input.sizes.first
        val b = input.sizes.second
        val targetGrid = input.targetGrid
        val landA = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridA, Array(a) { yy -> Array(a) { xx -> x.fields.landMask[yy][xx] } }), targetGrid)
        val landB = Phase2FSpatial.areaMajority(Phase2FSpatial.Raster(gridB, Array(b) { yy -> Array(b) { xx -> y.fields.landMask[yy][xx] } }), targetGrid)
        var biomesAgree = 0L
        var landAgree = 0L
        val biomeA = IntArray(11)
        val biomeB = IntArray(11)
        for (cy in 0 until PHASE2F_COMMON) for (cx in 0 until PHASE2F_COMMON) {
            val p = Phase2FSpatial.Point((cx + 0.5) * PHASE2F_EXTENT / PHASE2F_COMMON, (cy + 0.5) * PHASE2F_EXTENT / PHASE2F_COMMON)
            val i = cy * PHASE2F_COMMON + cx
            masksA[cy][cx] = landA[cy][cx]
            masksB[cy][cx] = landB[cy][cx]
            elevationsA[i] = Phase2FSpatial.bilinear(heightA, gridA, p)
            elevationsB[i] = Phase2FSpatial.bilinear(heightB, gridB, p)
            val ba = biomeMapA[cy][cx].ordinal
            val bb = biomeMapB[cy][cx].ordinal
            biomeA[ba]++
            biomeB[bb]++
            if (ba == bb) biomesAgree++
            if (masksA[cy][cx] == masksB[cy][cx]) landAgree++
        }
        return CellAgreement(biomesAgree, landAgree, biomeA, biomeB)
    }

    private data class LabeledObjects(
        val lakesA: Phase2FLabeledObjects,
        val lakesB: Phase2FLabeledObjects,
        val catchmentsA: Phase2FLabeledObjects,
        val catchmentsB: Phase2FLabeledObjects,
        val riversA: Array<BooleanArray>,
        val riversB: Array<BooleanArray>
    )

    private fun extractLabeledObjects(
        x: GeneratedWorld,
        y: GeneratedWorld,
        a: Int,
        b: Int
    ): LabeledObjects {
        val lA = Phase2FGridOps.labelObjects(x.hydrology.lakeIds, a)
        val lB = Phase2FGridOps.labelObjects(y.hydrology.lakeIds, b)
        val cA = Phase2FGridOps.labelObjects(x.hydrology.watershedIds, a)
        val cB = Phase2FGridOps.labelObjects(y.hydrology.watershedIds, b)
        val rA = Phase2FGridOps.rasterize(Phase2FGridOps.boolToSet(x.hydrology.riverMask, a))
        val rB = Phase2FGridOps.rasterize(Phase2FGridOps.boolToSet(y.hydrology.riverMask, b))
        return LabeledObjects(lA, lB, cA, cB, rA, rB)
    }

    private fun appendTerrainRow(ctx: Phase2FPairContext, common: Phase2FCommonComparison) {
        val overlap = Phase2FSpatial.maskOverlap(common.landMask.first, common.landMask.second)
        val err = Phase2FSpatial.errorStats(common.elevations.first, common.elevations.second)
        val ca = Phase2FSpatial.components(common.landMask.first)
        val cb = Phase2FSpatial.components(common.landMask.second)
        val elevQ = Phase2FGeometryMath.quantiles(common.elevations.first, common.elevations.second)
        val slopeQ = Phase2FGeometryMath.slopeQuantiles(common.elevations.first, common.elevations.second)
        val coastA = Phase2FGeometryMath.boundary(common.landMask.first)
        val coastB = Phase2FGeometryMath.boundary(common.landMask.second)
        val coastDistanceA = Phase2FGeometryMath.distanceTransform(coastA)
        val coastDistanceB = Phase2FGeometryMath.distanceTransform(coastB)
        val coastStats = Phase2FGeometryMath.symmetricDistances(coastA, coastB, coastDistanceA, coastDistanceB)
        if (true) {
            val seed = ctx.seed
            val detail = ctx.detail
            val a = ctx.a
            val b = ctx.b
            ctx.collectors.terrain += "$seed,${detail.name},R$a,R$b,${overlap.iou},${common.agreement.second.toDouble() / (PHASE2F_COMMON * PHASE2F_COMMON)},${err.mae},${err.rmse},${common.agreement.first.toDouble() / (PHASE2F_COMMON * PHASE2F_COMMON)},${ca.count},${cb.count},${ca.sizes.firstOrNull() ?: 0},${cb.sizes.firstOrNull() ?: 0},${ca.sizes.count { it <= 12 }},${cb.sizes.count { it <= 12 }},${ca.sizes.filter { it <= 12 }.sum()},${cb.sizes.filter { it <= 12 }.sum()},${elevQ.joinToString(",")},${slopeQ.joinToString(",")},${coastStats.joinToString(",")},${Biome.values().indices.joinToString(",") { ((common.biomeCounts.second[it] - common.biomeCounts.first[it]) * 1_000_000.0).toString() }}"
        }
    }

    private fun appendLakeRows(ctx: Phase2FPairContext, common: Phase2FCommonComparison) {
        val lA = common.labeledLakes.first
        val lB = common.labeledLakes.second
        val lOv = Phase2FSpatial.objectOverlaps(lA.cells, lB.cells)
        val degreeA = lOv.groupingBy { it.first }.eachCount()
        val degreeB = lOv.groupingBy { it.second }.eachCount()
        for (link in lOv) ctx.collectors.lakes += lakeObjectRow(ctx, common, link, degreeA, degreeB)
        appendDisappearedLakes(ctx, common, degreeA)
        appendNewLakes(ctx, common, degreeB)
        appendLakeSummaries(ctx, common, lOv)
    }

    private fun lakeEventKind(degreeA: Int, degreeB: Int): String = when {
        degreeA > 1 && degreeB > 1 -> "complex"
        degreeA > 1 -> "split"
        degreeB > 1 -> "merge"
        else -> "one_to_one"
    }

    private fun lakeObjectRow(
        ctx: Phase2FPairContext,
        common: Phase2FCommonComparison,
        link: Triple<Int, Int, Double>,
        degreeA: Map<Int, Int>,
        degreeB: Map<Int, Int>
    ): String {
        val (u, v, iou) = link
        val lA = common.labeledLakes.first
        val lB = common.labeledLakes.second
        val x = ctx.layerA.world
        val y = ctx.layerB.world
        val a = ctx.a
        val b = ctx.b
        val lakeA = x.hydrology.lakes.firstOrNull { it.id == lA.ids[u] }
        val lakeB = y.hydrology.lakes.firstOrNull { it.id == lB.ids[v] }
        val centerA = Phase2FGridOps.centroid(lA.cells[u])
        val centerB = Phase2FGridOps.centroid(lB.cells[v])
        val spillA = lakeA?.outletCell?.let { Phase2FGridOps.cellPoint(it, a) }
        val spillB = lakeB?.outletCell?.let { Phase2FGridOps.cellPoint(it, b) }
        val kind = lakeEventKind(degreeA.getValue(u), degreeB.getValue(v))
        return "${ctx.seed},${ctx.detail.name},R$a,R$b,$kind,${lA.ids[u]},${lB.ids[v]},$iou,${hypot(centerA.x - centerB.x, centerA.y - centerB.y)},${lakeA?.surfaceElevationMeters?.let { lakeB?.surfaceElevationMeters?.minus(it) } ?: ""},${(lB.cells[v].size - lA.cells[u].size) * 1_000_000.0},${lakeA?.let { lakeB?.volumeM3?.minus(it.volumeM3) } ?: ""},${if (spillA != null && spillB != null) hypot(spillA.x - spillB.x, spillA.y - spillB.y) else ""},${if (lakeA != null && lakeB != null) lakeA.endorheic == lakeB.endorheic else ""},${lakeA?.volumeM3 ?: ""},${lakeB?.volumeM3 ?: ""},${Phase2FGridOps.lakeAreaClass(lA.cells[u].size)},${Phase2FGridOps.lakeAreaClass(lB.cells[v].size)}"
    }

    private fun appendDisappearedLakes(ctx: Phase2FPairContext, common: Phase2FCommonComparison, degreeA: Map<Int, Int>) {
        val lA = common.labeledLakes.first
        val x = ctx.layerA.world
        val seed = ctx.seed
        val detail = ctx.detail
        val a = ctx.a
        val b = ctx.b
        lA.ids.indices.filter { it !in degreeA }.forEach { i ->
            ctx.collectors.lakes += listOf(seed, detail.name, "R$a", "R$b", "disappeared", lA.ids[i], "", "", "", "", "", "", "", "", x.hydrology.lakes.firstOrNull { it.id == lA.ids[i] }?.volumeM3 ?: "", "", Phase2FGridOps.lakeAreaClass(lA.cells[i].size), "").joinToString(",")
        }
    }

    private fun appendNewLakes(ctx: Phase2FPairContext, common: Phase2FCommonComparison, degreeB: Map<Int, Int>) {
        val lB = common.labeledLakes.second
        val seed = ctx.seed
        val detail = ctx.detail
        val a = ctx.a
        val b = ctx.b
        lB.ids.indices.filter { it !in degreeB }.forEach { i ->
            ctx.collectors.lakes += listOf(seed, detail.name, "R$a", "R$b", "new", "", lB.ids[i], "", "", "", "", "", "", "", "", "", "", Phase2FGridOps.lakeAreaClass(lB.cells[i].size)).joinToString(",")
        }
    }

    private fun appendLakeSummaries(ctx: Phase2FPairContext, common: Phase2FCommonComparison, lOv: List<Triple<Int, Int, Double>>) {
        val lA = common.labeledLakes.first
        val lB = common.labeledLakes.second
        val lakeCoverageA = lA.cells.flattenToSet()
        val lakeCoverageB = lB.cells.flattenToSet()
        val lakeCoverageIou = Phase2FGridOps.coverageIou(lakeCoverageA, lakeCoverageB)
        val bestLakeA = lOv.groupBy { it.first }.mapValues { (_, links) -> links.maxOf { it.third } }
        val bestLakeB = lOv.groupBy { it.second }.mapValues { (_, links) -> links.maxOf { it.third } }
        val lakeObjectIou = (lA.ids.indices.sumOf { bestLakeA[it] ?: 0.0 } + lB.ids.indices.sumOf { bestLakeB[it] ?: 0.0 }) / (lA.ids.size + lB.ids.size).coerceAtLeast(1)
        val seed = ctx.seed
        val detail = ctx.detail
        val a = ctx.a
        val b = ctx.b
        ctx.collectors.lakes += listOf(seed, detail.name, "R$a", "R$b", "area_weighted_summary", "", "", lakeCoverageIou, "", "", (lakeCoverageB.size - lakeCoverageA.size) * 1_000_000.0, "", "", "", ctx.layerA.world.hydrology.lakes.sumOf { it.volumeM3 }, ctx.layerB.world.hydrology.lakes.sumOf { it.volumeM3 }, "", "").joinToString(",")
        ctx.collectors.lakes += listOf(seed, detail.name, "R$a", "R$b", "object_weighted_summary", "", "", lakeObjectIou, "", "", "", "", "", "", "", "", "", "").joinToString(",")
    }

    private fun appendCatchmentRows(ctx: Phase2FPairContext, common: Phase2FCommonComparison) {
        val cA = common.labeledCatchments.first
        val cB = common.labeledCatchments.second
        val cOv = Phase2FSpatial.objectOverlaps(cA.cells, cB.cells)
        val cDegreeA = cOv.groupingBy { it.first }.eachCount()
        val cDegreeB = cOv.groupingBy { it.second }.eachCount()
        val seed = ctx.seed
        val detail = ctx.detail
        val a = ctx.a
        val b = ctx.b
        for ((u, v, iou) in cOv) {
            val event = lakeEventKind(cDegreeA.getValue(u), cDegreeB.getValue(v))
            ctx.collectors.catchments += "$seed,${detail.name},R$a,R$b,$event,${cA.ids[u]},${cB.ids[v]},$iou,${cA.cells[u].size * 1_000_000.0},${cB.cells[v].size * 1_000_000.0},${Phase2FGridOps.catchmentAreaClass(cA.cells[u].size)},${Phase2FGridOps.catchmentAreaClass(cB.cells[v].size)}"
        }
        cA.ids.indices.filter { it !in cDegreeA }.forEach { i ->
            ctx.collectors.catchments += "$seed,${detail.name},R$a,R$b,disappeared,${cA.ids[i]},,,,,${Phase2FGridOps.catchmentAreaClass(cA.cells[i].size)},"
        }
        cB.ids.indices.filter { it !in cDegreeB }.forEach { i ->
            ctx.collectors.catchments += "$seed,${detail.name},R$a,R$b,new,,${cB.ids[i]},,,,,${Phase2FGridOps.catchmentAreaClass(cB.cells[i].size)}"
        }
        val catchCoverageIou = Phase2FGridOps.coverageIou(cA.cells.flattenToSet(), cB.cells.flattenToSet())
        ctx.collectors.catchments += "$seed,${detail.name},R$a,R$b,area_weighted_summary,,,${catchCoverageIou},${cA.cells.sumOf { it.size } * 1_000_000.0},${cB.cells.sumOf { it.size } * 1_000_000.0},,"
    }

    private fun appendRiverRow(ctx: Phase2FPairContext, common: Phase2FCommonComparison) {
        val rA = common.rivers.first
        val rB = common.rivers.second
        val riverTol = Phase2FGeometryMath.toleranceStats(rA, rB)
        val seed = ctx.seed
        val detail = ctx.detail
        val a = ctx.a
        val b = ctx.b
        ctx.collectors.rivers += "$seed,${detail.name},R$a,R$b,${Phase2FGridOps.count(rA)},${Phase2FGridOps.count(rB)},${riverTol.joinToString(",")},${ctx.layerA.world.hydrology.riverPaths.size},${ctx.layerB.world.hydrology.riverPaths.size}"
    }
}
