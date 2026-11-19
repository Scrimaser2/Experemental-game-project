package com.dungeonMaster.generation

import com.dungeonMaster.terrainresearch.EffectiveHydrologyGraphBuilder
import com.dungeonMaster.terrainresearch.EffectiveHydrologyValidator
import com.dungeonMaster.terrainresearch.EffectiveFlowEdge
import com.dungeonMaster.terrainresearch.EffectiveHydrologyGraphV1
import com.dungeonMaster.terrainresearch.EffectiveHydrologyNode
import com.dungeonMaster.terrainresearch.HydrologicalSource
import com.dungeonMaster.terrainresearch.LakeEquilibriumRecord
import com.dungeonMaster.terrainresearch.RasterCoordinate
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ConservativeHydrologyTest {
    @Test fun `minimal partially flooded depression fixture exercises both resolvers`() {
        val size = 7
        val height = Array(size) { FloatArray(size) { 0.5f } }
        for (y in 2..4) for (x in 2..4) height[y][x] = 0.1f
        for (i in 1..5) {
            height[1][i] = 0.8f; height[5][i] = 0.8f
            height[i][1] = 0.8f; height[i][5] = 0.8f
        }
        val climate = Array(size) { FloatArray(size) { 0.5f } }
        val evaporation = Array(size) { FloatArray(size) { 0f } }
        for (y in 2..4) for (x in 2..4) evaporation[y][x] = 1_000f
        val fields = NoiseFields(height, climate, climate,
            Array(size) { FloatArray(size) { 1_000f } }, evaporation,
            Array(size) { FloatArray(size) { 50f } }, Array(size) { FloatArray(size) { 1f } },
            Array(size) { BooleanArray(size) { true } })
        val config = HydrologyConfig(cellSizeMeters = 100f, elevationRangeMeters = 100f,
            depressionMinDepthMeters = 1f, minimumLakeAreaCells = 3,
            minimumLakeDepthMeters = 0.01f, lakeInfiltrationMmPerYear = 18f)
        val legacy = HydrologyResolver.resolve(fields, config)
        val solved = ConservativeHydrologyResolver.resolveTerrain(fields, legacy, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(GeneratedWorld(WorldSeed(7), fields, legacy, emptyArray()), solved)
        assertTrue(solved.lakes.isNotEmpty())
        assertTrue(solved.lakes.values.flatMap { it.floodedFractions.values }.any { it in 0.0..1.0 && it > 0.0 && it < 1.0 },
            "fixture must exercise fractional flooding")
        assertTrue(graph.edges.all { it.annualVolumeM3.isFinite() && it.annualVolumeM3 >= 0.0 })
        assertTrue(solved.lakes.values.any { !it.spills }, "the supported fixture must include a non-spilling lake")
        assertTrue(solved.lakes.values.any { it.dryCatchmentInflowM3PerYear > 0.0 },
            "dry fractional area must contribute catchment runoff to the lake")
    }
    @Test fun `14 by 14 depression routes internal dry catchment to lake sinks`() {
        val originalWorld = WorldModelGenerator(175).generate(WorldSeed(31693L), HydrologyConfig())
        val source = originalWorld.fields
        val size = 14; val originX = 156; val originY = 99
        fun crop(a: Array<FloatArray>) = Array(size) { y -> FloatArray(size) { x ->
            if (x == 0 || y == 0 || x == size - 1 || y == size - 1) 0.99f else a[originY + y][originX + x]
        } }
        fun crop(a: Array<BooleanArray>) = Array(size) { y -> BooleanArray(size) { x -> a[originY + y][originX + x] } }
        val fields = NoiseFields(crop(source.height), crop(source.temperature), crop(source.moisture),
            crop(source.precipitationMmPerYear), crop(source.evaporationMmPerYear), crop(source.infiltrationMmPerYear),
            crop(source.landness), crop(source.landMask))
        val config = HydrologyConfig()
        val legacy = HydrologyResolver.resolve(fields, config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(fields, legacy, config)
        val world = GeneratedWorld(WorldSeed(31693L), fields, legacy, emptyArray())
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val targetCell = (107 - originY) * size + (164 - originX)
        val targetLake = resolved.lakeOwnerByCell.getValue(targetCell)
        val wetCells = resolved.lakes.getValue(targetLake).floodedFractions.filterValues { it > 0.0 }.keys
        assertEquals(0.0, resolved.lakes.getValue(targetLake).floodedFractions.getValue(targetCell), 0.0)
        fun reachesWet(start: Int, receivers: IntArray): Boolean {
            var at = start
            var steps = 0
            while (at in receivers.indices && steps++ < receivers.size) {
                if (at in wetCells) return true
                val next = receivers[at]
                if (next !in receivers.indices) return false
                at = next
            }
            return false
        }
        assertFalse(reachesWet(targetCell, legacy.downstream), "filled-surface D8 path must bypass this lake")
        assertTrue(reachesWet(targetCell, resolved.routingReceivers), "internal depression route must reach its wet sink")
        val spatial = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        assertTrue(spatial.valid, spatial.issues.joinToString())
        val partialCells = resolved.lakes.values.flatMap { solution ->
            solution.floodedFractions.filterValues { it > 0.0 && it < 1.0 }.keys
        }.toSet()
        assertTrue(graph.edges.any { edge -> edge.to.startsWith("lake-node:") && edge.annualVolumeM3 > 0.0 &&
            edge.parentRasterPath.lastOrNull() in partialCells },
            "a partially flooded cell must capture upstream throughflow")
        resolved.lakes.forEach { (lakeId, solution) ->
            val lakeNodeId = "lake-node:$lakeId"
            val actual = graph.edges.filter { it.to == lakeNodeId }.sumOf { it.annualVolumeM3 }
            val input = resolved.lakeInputs.getValue(lakeId)
            assertEquals(input.externalInflowM3PerYear + solution.dryCatchmentInflowM3PerYear,
                actual, 1.0, "solver and graph inflow for lake $lakeId")
        }
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world, absoluteToleranceM3 = 10.0)
        assertTrue(audit.valid, audit.issues.joinToString())
    }
    @Test fun `terrain lake geometry and effective flows come from conservative equilibrium`() {
        val size = 7
        val height = Array(size) { FloatArray(size) { 0.5f } }
        for (y in 2..4) for (x in 2..4) height[y][x] = 0.1f
        for (i in 1..5) {
            height[1][i] = 0.8f; height[5][i] = 0.8f
            height[i][1] = 0.8f; height[i][5] = 0.8f
        }
        val climate = Array(size) { FloatArray(size) { 0.5f } }
        val fields = NoiseFields(height, climate, climate,
            Array(size) { FloatArray(size) { 1_000f } }, Array(size) { FloatArray(size) { 100f } },
            Array(size) { FloatArray(size) { 50f } }, Array(size) { FloatArray(size) { 1f } },
            Array(size) { BooleanArray(size) { true } })
        val config = HydrologyConfig(cellSizeMeters = 100f, elevationRangeMeters = 100f,
            depressionMinDepthMeters = 1f, minimumLakeAreaCells = 3,
            minimumLakeDepthMeters = 0.01f, lakeInfiltrationMmPerYear = 18f)
        val legacy = HydrologyResolver.resolve(fields, config)
        assertTrue(legacy.lakes.isNotEmpty(), "fixture must contain a depression eligible for comparison")
        val resolved = ConservativeHydrologyResolver.resolveTerrain(fields, legacy, config)
        assertTrue(resolved.lakes.isNotEmpty())
        assertTrue(resolved.lakes.values.any { it.spills })
        assertTrue(resolved.lakes.values.all { kotlin.math.abs(it.balanceResidualM3PerYear) <= 1.0 })
        val world = GeneratedWorld(WorldSeed(7), fields, legacy, emptyArray())
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world, absoluteToleranceM3 = 10.0)
        assertTrue(audit.valid, audit.issues.joinToString())
        assertEquals(resolved.lakes.size, graph.lakeEquilibria.size)
        assertTrue(graph.edges.all { it.parentRasterPath.isNotEmpty() })
        assertTrue(graph.edges.all { it.entryCoordinate != null && it.exitCoordinate != null })
        assertTrue(graph.edges.any { it.type == "LAKE_OVERFLOW" && it.annualVolumeM3 > 0.0 },
            "spilling lake must reconnect to ordinary raster drainage")
        val spatial = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        assertTrue(spatial.issues.none { it.startsWith("SPATIAL_PATH_NOT_D8:") }, spatial.issues.joinToString())
    }

    @Test fun `balanced graph with a wrong lake destination fails spatial validation`() {
        val world = WorldModelGenerator(175).generate(WorldSeed(31693L), HydrologyConfig())
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, HydrologyConfig())
        val actual = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        assertTrue(resolved.lakeInputs.values.any { it.externalInflowM3PerYear > 0.0 },
            "seed terrain must exercise external catchment inflow")
        val outgoing = actual.edges.groupBy { it.from }
        val nodeKinds = actual.nodes.associate { it.id to it.kind }
        val connectsLakesThroughRaster = actual.lakeEquilibria.any { start ->
            val queue = java.util.ArrayDeque<Pair<String, Boolean>>()
            val seen = mutableSetOf<Pair<String, Boolean>>()
            queue.add(start.lakeNodeId to false)
            while (queue.isNotEmpty()) {
                val (node, crossedRaster) = queue.removeFirst()
                if (!seen.add(node to crossedRaster)) continue
                for (edge in outgoing[node].orEmpty()) {
                    val next = edge.to
                    val crossed = crossedRaster || nodeKinds[next] == "RASTER_DRAINAGE"
                    if (next.startsWith("lake-node:") && next != start.lakeNodeId && crossed) return@any true
                    if (next !in actual.terminals) queue.add(next to crossed)
                }
            }
            false
        }
        assertTrue(connectsLakesThroughRaster, "two lakes must connect through intermediate dry raster cells")
        val arrivals = actual.edges.filter { it.to.startsWith("lake-node:") && it.type != "LAKE_OVERFLOW" && it.annualVolumeM3 > 0.0 }
            .distinctBy { it.to }.take(2)
        assertEquals(2, arrivals.size)
        val a = arrivals[0]; val b = arrivals[1]
        val lakeA = a.to; val lakeB = b.to
        val outletA = "test-outlet:a"; val outletB = "test-outlet:b"
        fun at(cell: Int) = RasterCoordinate(cell % world.size, cell / world.size)
        val swappedA = a.copy(id = "wrong-destination:a", to = lakeB)
        val swappedB = b.copy(id = "wrong-destination:b", to = lakeA)
        fun overflow(id: String, lake: String, outlet: String, amount: Double, parent: EffectiveFlowEdge) =
            EffectiveFlowEdge(id, lake, outlet, amount, "LAKE_OVERFLOW", parent.parentCell, "balanced negative-control",
                listOfNotNull(parent.parentRasterPath.lastOrNull()), parent.parentRasterPath.lastOrNull()?.let(::at),
                parent.parentRasterPath.lastOrNull()?.let(::at), "LAKE_OVERFLOW", spatialStatus = "RECONSTRUCTED")
        val mini = EffectiveHydrologyGraphV1(
            nodes = listOf(
                EffectiveHydrologyNode(a.from, "RASTER_DRAINAGE"), EffectiveHydrologyNode(b.from, "RASTER_DRAINAGE"),
                EffectiveHydrologyNode(lakeA, "LAKE"), EffectiveHydrologyNode(lakeB, "LAKE"),
                EffectiveHydrologyNode(outletA, "WORLD_BOUNDARY_OUTLET"), EffectiveHydrologyNode(outletB, "WORLD_BOUNDARY_OUTLET")
            ),
            edges = listOf(swappedA, swappedB,
                overflow("overflow:a", lakeA, outletA, b.annualVolumeM3, a),
                overflow("overflow:b", lakeB, outletB, a.annualVolumeM3, b)),
            sources = listOf(
                HydrologicalSource("source:a", a.from, a.annualVolumeM3, "LAND_PRECIPITATION", a.parentCell),
                HydrologicalSource("source:b", b.from, b.annualVolumeM3, "LAND_PRECIPITATION", b.parentCell)
            ),
            losses = emptyList(), terminals = setOf(outletA, outletB),
            lakeEquilibria = listOf(
                LakeEquilibriumRecord(lakeA, 1.0, 1.0, b.annualVolumeM3, true),
                LakeEquilibriumRecord(lakeB, 1.0, 1.0, a.annualVolumeM3, true)
            ),
            routingReceivers = actual.routingReceivers,
            floodedLakeByCell = actual.floodedLakeByCell
        )
        assertTrue(EffectiveHydrologyValidator.validate(mini, absoluteToleranceM3 = 1.0).valid,
            "the deliberately swapped transfer graph is algebraically balanced")
        val spatial = EffectiveHydrologyValidator.validateSpatialPaths(mini, world)
        assertFalse(spatial.valid)
        assertTrue(spatial.issues.any { it.startsWith("SPATIAL_PATH_WRONG_LAKE_DESTINATION:") }, spatial.issues.joinToString())
    }

    @Test fun `dry depression without an active lake remains conservative`() {
        val size = 7
        val height = Array(size) { FloatArray(size) { 0.5f } }
        for (y in 2..4) for (x in 2..4) height[y][x] = 0.1f
        for (i in 1..5) {
            height[1][i] = 0.8f; height[5][i] = 0.8f
            height[i][1] = 0.8f; height[i][5] = 0.8f
        }
        val zero = Array(size) { FloatArray(size) }
        val fields = NoiseFields(height, zero, zero, zero,
            Array(size) { FloatArray(size) { 200f } }, zero,
            Array(size) { FloatArray(size) { 1f } }, Array(size) { BooleanArray(size) { true } })
        val config = HydrologyConfig(cellSizeMeters = 100f, elevationRangeMeters = 100f,
            depressionMinDepthMeters = 1f, minimumLakeAreaCells = 3)
        val legacy = HydrologyResolver.resolve(fields, config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(fields, legacy, config)
        assertEquals(size * size, resolved.conditionedSurface.size)
        resolved.routingReceivers.forEachIndexed { cell, receiver ->
            if (receiver >= 0) {
                assertTrue(kotlin.math.abs(cell % size - receiver % size) <= 1 &&
                    kotlin.math.abs(cell / size - receiver / size) <= 1 && cell != receiver,
                    "receiver $cell -> $receiver must be an adjacent raster transition")
            }
        }
        assertTrue(legacy.basins.isNotEmpty())
        assertTrue(resolved.lakes.isEmpty())
        val world = GeneratedWorld(WorldSeed(70), fields, legacy, emptyArray())
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        assertTrue(graph.edges.all { it.annualVolumeM3 == 0.0 })
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world, absoluteToleranceM3 = 1.0)
        assertTrue(audit.valid, audit.issues.joinToString())
    }
}
