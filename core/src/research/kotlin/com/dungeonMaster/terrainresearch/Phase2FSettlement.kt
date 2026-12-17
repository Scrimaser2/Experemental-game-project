package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.Phase2FGridOps.flattenToSet

internal object Phase2FSettlement {
    fun processSettlementAndDiagnostics(ctx: Phase2FPairContext, common: Phase2FCommonComparison) {
        val rivers = common.rivers
        val labeledLakes = common.labeledLakes
        val elevations = common.elevations
        val landMask = common.landMask
        val biomeMap = common.biomeMap
        val labeledCatchments = common.labeledCatchments
        val freshA = Phase2FGridOps.mergeMasks(rivers.first, Phase2FGridOps.rasterize(labeledLakes.first.cells.flattenToSet()))
        val freshB = Phase2FGridOps.mergeMasks(rivers.second, Phase2FGridOps.rasterize(labeledLakes.second.cells.flattenToSet()))
        val freshDistA = Phase2FGeometryMath.distanceTransform(freshA)
        val freshDistB = Phase2FGeometryMath.distanceTransform(freshB)
        val slopeA = Phase2FGeometryMath.slopeField(elevations.first)
        val slopeB = Phase2FGeometryMath.slopeField(elevations.second)
        for (maxSlope in listOf(5.0, 10.0)) for (maxRelief in listOf(100.0, 250.0)) for (maxWater in listOf(3_000.0, 5_000.0)) {
            val setA = Phase2FRouteMath.settlementMask(landMask.first, slopeA, elevations.first, freshDistA, maxSlope, maxRelief, maxWater)
            val setB = Phase2FRouteMath.settlementMask(landMask.second, slopeB, elevations.second, freshDistB, maxSlope, maxRelief, maxWater)
            val ov = Phase2FSpatial.maskOverlap(setA, setB)
            ctx.collectors.settlement += "${ctx.seed},${ctx.detail.name},R${ctx.a},R${ctx.b},$maxSlope,$maxRelief,$maxWater,${Phase2FGridOps.count(setA)},${Phase2FGridOps.count(setB)},${ov.iou},${Phase2FGridOps.count(setA) * 1_000_000.0},${Phase2FGridOps.count(setB) * 1_000_000.0}"
        }
        if (ctx.seed == 24301L || (24301L !in ctx.selected && ctx.seed == ctx.selected.first())) {
            val inputs = DiagnosticInputs(
                out = ctx.out,
                seed = ctx.seed,
                detail = ctx.detail,
                a = ctx.a,
                b = ctx.b,
                landMask = landMask,
                elevations = elevations,
                biomeMap = biomeMap,
                labeledLakes = labeledLakes,
                labeledCatchments = labeledCatchments,
                rivers = rivers,
                slopeA = slopeA,
                slopeB = slopeB,
                freshA = freshDistA,
                freshB = freshDistB
            )
            Phase2FDiagnostics.writeDiagnostics(inputs)
        }
    }
}