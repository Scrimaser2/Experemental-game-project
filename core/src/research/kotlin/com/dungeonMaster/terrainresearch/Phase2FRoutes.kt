package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

internal object Phase2FRoutes {
    private val profiles = listOf(
        Phase2FSpatial.MovementProfile("foot", 2.0, 5_000.0, 35.0, mapOf(Biome.FOREST.ordinal to .15, Biome.MOUNTAIN.ordinal to .8, Biome.DESERT.ordinal to .2)),
        Phase2FSpatial.MovementProfile("pack", 5.0, 12_000.0, 25.0, mapOf(Biome.FOREST.ordinal to .3, Biome.MOUNTAIN.ordinal to 1.2, Biome.MARSH.ordinal to .6)),
        Phase2FSpatial.MovementProfile("strenuous", .8, 2_000.0, 45.0, mapOf(Biome.MOUNTAIN.ordinal to .4))
    )

    fun processRoutes(ctx: Phase2FPairContext, common: Phase2FCommonComparison) {
        val routeA = Phase2FRouteMath.routeGrid(common.landMask.first, common.elevations.first, common.rivers.first, common.biomeMap.first, common.labeledLakes.first.cells)
        val routeB = Phase2FRouteMath.routeGrid(common.landMask.second, common.elevations.second, common.rivers.second, common.biomeMap.second, common.labeledLakes.second.cells)
        val anchorPair = ctx.anchors.anchors ?: Phase2FRouteMath.chooseAnchors(routeA.land).also { ctx.anchors.anchors = it }
        val start = Phase2FRouteMath.coarseId(anchorPair.first)
        val goal = Phase2FRouteMath.coarseId(anchorPair.second)
        for (profile in profiles) {
            compareProfile(ctx, routeA, routeB, anchorPair, start, goal, profile)
        }
    }

    private fun compareProfile(
        ctx: Phase2FPairContext,
        routeA: Phase2FRouteGrid,
        routeB: Phase2FRouteGrid,
        anchorPair: Pair<Phase2FSpatial.Point, Phase2FSpatial.Point>,
        start: Int,
        goal: Int,
        profile: Phase2FSpatial.MovementProfile
    ) {
        val pathA = Phase2FSpatial.traverse(
            MovementGrid(70, 70, 5_000.0, routeA.elevation, routeA.land, routeA.river, routeA.biome),
            MovementEndpoints(start, goal),
            profile
        )
        val pathB = Phase2FSpatial.traverse(
            MovementGrid(70, 70, 5_000.0, routeB.elevation, routeB.land, routeB.river, routeB.biome),
            MovementEndpoints(start, goal),
            profile
        )
        val deviation = if (pathA.reachable && pathB.reachable) Phase2FRouteMath.routeDeviation(pathA.path, pathB.path)
        else listOf(Double.NaN, Double.NaN)
        ctx.collectors.traversal += "${ctx.seed},${ctx.detail.name},R${ctx.a},R${ctx.b},${profile.name},${anchorPair.first.x},${anchorPair.first.y},${anchorPair.second.x},${anchorPair.second.y},${pathA.reachable},${pathB.reachable},${pathA.physicalLengthMeters},${pathB.physicalLengthMeters},${pathA.movementCostMeters},${pathB.movementCostMeters},${deviation[0]},${deviation[1]},${pathA.riverCrossings},${pathB.riverCrossings}"
        appendCrossingCandidates(ctx, pathA.path, routeA.river, "R${ctx.a}", profile.name, pathA.reachable)
        appendCrossingCandidates(ctx, pathB.path, routeB.river, "R${ctx.b}", profile.name, pathB.reachable)
        if ((ctx.seed == 24301L || (24301L !in ctx.selected && ctx.seed == ctx.selected.first())) && profile.name == "foot") {
            Phase2FDiagnostics.writeRouteMap(Phase2FDiagnostics.RouteMapRequest(ctx.out, ctx.seed, ctx.detail, ctx.a, ctx.b, pathA.path, pathB.path, routeA.river, routeB.river))
        }
    }

    private fun appendCrossingCandidates(
        ctx: Phase2FPairContext,
        path: List<Int>,
        river: BooleanArray,
        resolutionLabel: String,
        profileName: String,
        reachable: Boolean
    ) {
        if (!reachable) return
        for (id in path) if (river[id]) {
            val p = Phase2FSpatial.Point(((id % 70) + .5) * 5_000.0, ((id / 70) + .5) * 5_000.0)
            ctx.collectors.crossingCandidates += "${ctx.seed},${ctx.detail.name},$resolutionLabel,$profileName,${p.x},${p.y}"
        }
    }
}
