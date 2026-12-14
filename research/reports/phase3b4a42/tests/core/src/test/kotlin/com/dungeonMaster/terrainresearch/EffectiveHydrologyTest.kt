package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.GeneratedWorld
import com.dungeonMaster.generation.HydrologyResolver
import com.dungeonMaster.generation.NoiseFields
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.ConservativeLakeInput
import com.dungeonMaster.generation.ConservativeLakeCascadeNode
import com.dungeonMaster.generation.LakeCellTerms
import com.dungeonMaster.generation.HydrologyConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EffectiveHydrologyTest {
    @Test fun `independent ledger accepts a source transfer loss and terminal budget`() {
        val graph = EffectiveHydrologyGraphV1(
            nodes = listOf(EffectiveHydrologyNode("land", "raster"), EffectiveHydrologyNode("ocean", "OCEAN_OUTLET")),
            edges = listOf(EffectiveFlowEdge("d8:0:1", "land", "ocean", 7.0, "RASTER_D8", 0, "fixture source routing")),
            sources = listOf(HydrologicalSource("runoff:0", "land", 10.0, "LAND_RUNOFF")),
            losses = listOf(HydrologicalLoss("land-loss:0", "land", 3.0, "EVAPORATION")),
            terminals = setOf("ocean")
        )
        val audit = EffectiveHydrologyValidator.validate(graph)
        assertTrue(audit.valid, audit.issues.joinToString())
        assertEquals(0.0, audit.balances.sumOf { it.residualM3 }, 0.0)
    }

    @Test fun `validator detects an omitted source or duplicated transfer`() {
        val nodes = listOf(EffectiveHydrologyNode("land", "raster"), EffectiveHydrologyNode("ocean", "ocean"))
        val source = HydrologicalSource("runoff", "land", 10.0, "LAND_RUNOFF")
        val edge = EffectiveFlowEdge("out", "land", "ocean", 10.0, "RASTER_D8", 0, "fixture")
        val omitted = EffectiveHydrologyGraphV1(nodes, listOf(edge), emptyList(), emptyList(), setOf("ocean"))
        assertFalse(EffectiveHydrologyValidator.validate(omitted).valid)
        val duplicated = EffectiveHydrologyGraphV1(nodes, listOf(edge, edge), listOf(source), emptyList(), setOf("ocean"))
        assertTrue(EffectiveHydrologyValidator.validate(duplicated).issues.any { it == "DUPLICATE_EDGE_ID" })
    }

    @Test fun `validator rejects unexplained sinks cycles and invalid volumes`() {
        val nodes = listOf(EffectiveHydrologyNode("a", "raster"), EffectiveHydrologyNode("b", "raster"))
        val cycle = EffectiveHydrologyGraphV1(nodes,
            listOf(EffectiveFlowEdge("ab", "a", "b", 1.0, "D8", provenance = "fixture"),
                EffectiveFlowEdge("ba", "b", "a", 1.0, "D8", provenance = "fixture")),
            listOf(HydrologicalSource("s", "a", 1.0, "RUNOFF")), emptyList(), emptySet())
        val audit = EffectiveHydrologyValidator.validate(cycle)
        assertTrue(audit.issues.any { it.startsWith("CYCLE:") })
        val bad = cycle.copy(edges = listOf(EffectiveFlowEdge("bad", "a", "b", Double.NaN, "D8", provenance = "fixture")))
        assertTrue(EffectiveHydrologyValidator.validate(bad).issues.any { it.startsWith("INVALID_EDGE_FROM_VOLUME:") })
    }

    @Test fun `validator preserves ordered diagnostics when several graph records are malformed`() {
        val graph = EffectiveHydrologyGraphV1(
            nodes = listOf(EffectiveHydrologyNode("land", "RASTER_DRAINAGE", 1.0)),
            edges = listOf(EffectiveFlowEdge("bad", "missing", "missing-target", -1.0, "", provenance = "")),
            sources = listOf(HydrologicalSource("src", "ghost", Double.NaN, "RUNOFF")),
            losses = listOf(HydrologicalLoss("loss", "ghost", -2.0, "LOSS")),
            terminals = setOf("missing-terminal", "land")
        )

        val audit = EffectiveHydrologyValidator.validate(graph, absoluteToleranceM3 = 0.1)

        assertEquals(listOf(
            "INVALID_EDGE_FROM_NODE:bad:missing",
            "INVALID_EDGE_FROM_VOLUME:bad",
            "INVALID_EDGE_TO:bad:missing-target",
            "MISSING_EDGE_PROVENANCE:bad",
            "INVALID_SOURCE_NODE:src:ghost",
            "INVALID_SOURCE_VOLUME:src",
            "INVALID_LOSS_NODE:loss:ghost",
            "INVALID_LOSS_VOLUME:loss",
            "INVALID_TERMINAL_REFERENCE",
            "UNSUPPORTED_STORAGE_CHANGE:land",
            "INVALID_TERMINAL_KIND:land:RASTER_DRAINAGE",
            "NODE_BALANCE:land:-1.0",
            "WORLD_BALANCE:NaN"
        ), audit.issues)
    }

    @Test fun `legacy adapter routes a dry raster world to boundary outlets exactly once`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val landness = Array(3) { FloatArray(3) { 1f } }
        val landMask = Array(3) { BooleanArray(3) { true } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1_000f } }, Array(3) { FloatArray(3) { 200f } },
            Array(3) { FloatArray(3) { 100f } }, landness, landMask)
        val hydrology = HydrologyResolver.resolve(fields)
        assertTrue(hydrology.lakes.isEmpty())
        val graph = EffectiveHydrologyGraphBuilder.fromLegacy(GeneratedWorld(WorldSeed(5), fields, hydrology, emptyArray()))
        val audit = EffectiveHydrologyValidator.validate(graph, absoluteToleranceM3 = 20.0)
        assertTrue(audit.valid, audit.issues.joinToString())
        assertEquals(9, graph.sources.size)
        assertEquals(9, graph.nodes.count { it.kind == "RASTER_DRAINAGE" })
        assertTrue(graph.terminals.isNotEmpty())
        assertEquals(0.0, graph.sources.sumOf { it.annualVolumeM3 } - graph.edges.filter { it.to in graph.terminals }.sumOf { it.annualVolumeM3 } - graph.losses.sumOf { it.annualVolumeM3 }, 20.0)
    }

    @Test fun `independent world inventory catches omitted source even when its flow is removed`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val landness = Array(3) { FloatArray(3) { 1f } }
        val landMask = Array(3) { BooleanArray(3) { true } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1_000f } }, Array(3) { FloatArray(3) { 200f } },
            Array(3) { FloatArray(3) { 100f } }, landness, landMask)
        val world = GeneratedWorld(WorldSeed(6), fields, HydrologyResolver.resolve(fields), emptyArray())
        val graph = EffectiveHydrologyGraphBuilder.fromLegacy(world)
        val victim = graph.sources.first().physicalCellId!!
        val damaged = graph.copy(
            sources = graph.sources.filterNot { it.physicalCellId == victim },
            edges = graph.edges.map { if (it.parentCell == victim) it.copy(annualVolumeM3 = 0.0) else it }
        )
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(damaged, world)
        assertTrue(audit.issues.any { it == "OMITTED_PHYSICAL_SOURCE:$victim" })
    }

    @Test fun `conservative resolver routes analytical dry land source to ocean`() {
        val size = 3
        val scalar = Array(size) { FloatArray(size) { 0.5f } }
        val landness = Array(size) { FloatArray(size) { 1f } }
        val precipitation = Array(size) { FloatArray(size) }
        val infiltration = Array(size) { FloatArray(size) }
        precipitation[1][1] = 1_000f
        infiltration[1][1] = 300f
        val fields = NoiseFields(Array(size) { FloatArray(size) { 0.5f } }, scalar, scalar,
            precipitation, Array(size) { FloatArray(size) }, infiltration, landness,
            Array(size) { BooleanArray(size) { true } })
        val config = HydrologyConfig(cellSizeMeters = 10f, elevationRangeMeters = 100f)
        val legacy = HydrologyResolver.resolve(fields, config)
        val world = GeneratedWorld(WorldSeed(8), fields, legacy, emptyArray())
        val resolved = ConservativeHydrologyResolver.resolveTerrain(fields, legacy, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world, absoluteToleranceM3 = 1e-6)
        assertTrue(audit.valid, audit.issues.joinToString())
        assertEquals(100.0, graph.sources.sumOf { it.annualVolumeM3 }, 1e-8)
        assertEquals(30.0, graph.losses.sumOf { it.annualVolumeM3 }, 1e-8)
        assertEquals(70.0, graph.edges.filter { it.to in graph.terminals }.sumOf { it.annualVolumeM3 }, 1e-8)
    }

    @Test fun `dry depression with no water remains nonlake and conserves its empty inventory`() {
        val size = 7
        val height = Array(size) { FloatArray(size) { 0.5f } }
        for (y in 2..4) for (x in 2..4) height[y][x] = 0.1f
        for (i in 1..5) {
            height[1][i] = 0.8f; height[5][i] = 0.8f
            height[i][1] = 0.8f; height[i][5] = 0.8f
        }
        val scalar = Array(size) { FloatArray(size) { 0.5f } }
        val fields = NoiseFields(height, scalar, scalar, Array(size) { FloatArray(size) },
            Array(size) { FloatArray(size) }, Array(size) { FloatArray(size) },
            Array(size) { FloatArray(size) { 1f } }, Array(size) { BooleanArray(size) { true } })
        val config = HydrologyConfig(cellSizeMeters = 100f, elevationRangeMeters = 100f, depressionMinDepthMeters = 1f)
        val legacy = HydrologyResolver.resolve(fields, config)
        assertTrue(legacy.basins.isNotEmpty())
        assertTrue(legacy.lakes.isEmpty())
        val world = GeneratedWorld(WorldSeed(9), fields, legacy, emptyArray())
        val resolved = ConservativeHydrologyResolver.resolveTerrain(fields, legacy, config)
        assertTrue(resolved.lakes.isEmpty())
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph, world)
        assertTrue(audit.valid, audit.issues.joinToString())
    }

    @Test fun `solved lake overflow can discharge directly to ocean`() {
        val size = 3
        val scalar = Array(size) { FloatArray(size) { 0.5f } }
        val precipitation = Array(size) { FloatArray(size) }
        precipitation[1][1] = 1f
        val fields = NoiseFields(Array(size) { FloatArray(size) { 0.5f } }, scalar, scalar, precipitation,
            Array(size) { FloatArray(size) }, Array(size) { FloatArray(size) }, Array(size) { FloatArray(size) { 1f } },
            Array(size) { BooleanArray(size) { true } })
        val legacy = HydrologyResolver.resolve(fields)
        val land = Array(size) { BooleanArray(size) { true } }.also { it[0][0] = false }
        val coastalFields = fields.copy(landMask = land)
        val world = GeneratedWorld(WorldSeed(10), coastalFields, legacy, emptyArray())
        val input = ConservativeLakeInput(listOf(LakeCellTerms(4, 0.0, 1.0, 0.0, 4_000.0, 0.0, 0.0,
            HydrologyConfig().cellAreaM2)), 1.0, 0.0)
        val resolved = ConservativeHydrologyResolver.resolve(listOf(ConservativeLakeCascadeNode(4, input, outletCell = 0)))
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        assertTrue(graph.edges.any { it.type == "LAKE_OVERFLOW" && it.to == "ocean:0" })
        assertTrue(EffectiveHydrologyValidator.validateAgainstWorld(graph, world).valid)
    }

    @Test fun `solved lake overflow reconnects to ordinary D8 drainage`() {
        val size = 3
        val scalar = Array(size) { FloatArray(size) { 0.5f } }
        val precipitation = Array(size) { FloatArray(size) }
        precipitation[1][1] = 1f
        val fields = NoiseFields(Array(size) { FloatArray(size) { 0.5f } }, scalar, scalar, precipitation,
            Array(size) { FloatArray(size) }, Array(size) { FloatArray(size) }, Array(size) { FloatArray(size) { 1f } },
            Array(size) { BooleanArray(size) { true } })
        val legacy = HydrologyResolver.resolve(fields)
        val world = GeneratedWorld(WorldSeed(11), fields, legacy, emptyArray())
        val input = ConservativeLakeInput(listOf(LakeCellTerms(4, 0.0, 1.0, 0.0, 4_000.0, 0.0, 0.0,
            HydrologyConfig().cellAreaM2)), 1.0, 0.0)
        val resolved = ConservativeHydrologyResolver.resolve(listOf(ConservativeLakeCascadeNode(4, input, outletCell = 1)))
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        assertTrue(graph.edges.any { it.type == "LAKE_OVERFLOW" && it.to == "cell:1" })
        assertTrue(EffectiveHydrologyValidator.validateAgainstWorld(graph, world).valid)
    }

    @Test fun `effective graph rejects invalid downstream receiver`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1f } }, Array(3) { FloatArray(3) }, Array(3) { FloatArray(3) },
            Array(3) { FloatArray(3) { 1f } }, Array(3) { BooleanArray(3) { true } })
        val hydrology = HydrologyResolver.resolve(fields)
        val badDownstream = hydrology.downstream.copyOf().also { it[4] = 9 }
        val world = GeneratedWorld(WorldSeed(12), fields, hydrology.copy(downstream = badDownstream), emptyArray())
        assertThrows(IllegalArgumentException::class.java) { EffectiveHydrologyGraphBuilder.fromLegacy(world) }
    }

    @Test fun `validator detects duplicate physical source ownership by distinct records`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1f } }, Array(3) { FloatArray(3) }, Array(3) { FloatArray(3) },
            Array(3) { FloatArray(3) { 1f } }, Array(3) { BooleanArray(3) { true } })
        val world = GeneratedWorld(WorldSeed(13), fields, HydrologyResolver.resolve(fields), emptyArray())
        val graph = EffectiveHydrologyGraphBuilder.fromLegacy(world)
        val source = graph.sources.first()
        val duplicate = source.copy(id = "independent-id", nodeId = source.nodeId, annualVolumeM3 = source.annualVolumeM3)
        val audit = EffectiveHydrologyValidator.validateAgainstWorld(graph.copy(sources = graph.sources + duplicate), world)
        assertTrue(audit.issues.any { it.startsWith("DUPLICATE_PHYSICAL_SOURCE_OWNER:") })
        assertTrue(audit.issues.any { it.startsWith("PHYSICAL_SOURCE_MISMATCH:") })
    }

    @Test fun `spatial audit rejects a balanced non adjacent raster jump`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1f } }, Array(3) { FloatArray(3) }, Array(3) { FloatArray(3) },
            Array(3) { FloatArray(3) { 1f } }, Array(3) { BooleanArray(3) { true } })
        val world = GeneratedWorld(WorldSeed(14), fields, HydrologyResolver.resolve(fields), emptyArray())
        val malformed = EffectiveFlowEdge("jump", "cell:0", "cell:8", 1.0, "RASTER_D8", 0, "fixture",
            parentRasterPath = listOf(0, 8), entryCoordinate = RasterCoordinate(0, 0),
            exitCoordinate = RasterCoordinate(2, 2), spatialStatus = "RECONSTRUCTED")
        val graph = EffectiveHydrologyGraphV1(
            nodes = listOf(EffectiveHydrologyNode("cell:0", "RASTER_DRAINAGE"), EffectiveHydrologyNode("cell:8", "RASTER_DRAINAGE")),
            edges = listOf(malformed), sources = listOf(HydrologicalSource("source", "cell:0", 1.0, "RUNOFF")),
            losses = emptyList(), terminals = emptySet(), routingReceivers = IntArray(9) { -1 }.also { it[0] = 8 }.toList()
        )
        val audit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        assertFalse(audit.valid)
        assertTrue(audit.issues.any { it.startsWith("SPATIAL_NON_ADJACENT_D8:") })
    }

    @Test fun `spatial audit rejects omitted ocean endpoints and positive flows without paths`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1f } }, Array(3) { FloatArray(3) }, Array(3) { FloatArray(3) },
            Array(3) { FloatArray(3) { 1f } }, Array(3) { BooleanArray(3) { true } })
        val world = GeneratedWorld(WorldSeed(15), fields, HydrologyResolver.resolve(fields), emptyArray())
        val edge = EffectiveFlowEdge("ocean:fixture", "cell:4", "ocean:1", 5.0, "OCEAN_DISCHARGE", 4,
            "fixture", parentRasterPath = listOf(4), entryCoordinate = RasterCoordinate(1, 1),
            exitCoordinate = RasterCoordinate(1, 1), spatialStatus = "RECONSTRUCTED")
        val missingPath = edge.copy(id = "missing-path", parentRasterPath = emptyList(),
            entryCoordinate = null, exitCoordinate = null)
        val overflow = edge.copy(id = "overflow-short", from = "lake:fixture", to = "ocean:1",
            type = "LAKE_OVERFLOW", parentCell = 4)
        val graph = EffectiveHydrologyGraphV1(
            nodes = listOf(EffectiveHydrologyNode("cell:4", "RASTER_DRAINAGE"), EffectiveHydrologyNode("ocean:1", "OCEAN_OUTLET"),
                EffectiveHydrologyNode("lake:fixture", "LAKE")),
            edges = listOf(edge, missingPath, overflow), sources = emptyList(), losses = emptyList(), terminals = setOf("ocean:1")
        )
        val audit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        assertFalse(audit.valid)
        assertTrue(audit.issues.any { it.startsWith("SPATIAL_DESTINATION_ENDPOINT_MISMATCH:ocean:fixture:") })
        assertTrue(audit.issues.any { it.startsWith("POSITIVE_FLOW_WITHOUT_SPATIAL_PATH:missing-path:") })
        assertTrue(audit.issues.any { it.startsWith("LAKE_OVERFLOW_SPILLWAY_PATH_INCOMPLETE:overflow-short:") })
    }

    @Test fun `spillway audit rejects adjacent path that is not authoritative transition`() {
        val scalar = Array(3) { FloatArray(3) { 0.5f } }
        val fields = NoiseFields(Array(3) { FloatArray(3) { 0.5f } }, scalar, scalar,
            Array(3) { FloatArray(3) { 1f } }, Array(3) { FloatArray(3) }, Array(3) { FloatArray(3) },
            Array(3) { FloatArray(3) { 1f } }, Array(3) { BooleanArray(3) { true } })
        val world = GeneratedWorld(WorldSeed(16), fields, HydrologyResolver.resolve(fields), emptyArray())
        val overflow = EffectiveFlowEdge("overflow", "lake:one", "cell:1", 1.0, "LAKE_OVERFLOW", 0,
            "spillway fixture", parentRasterPath = listOf(0, 3),
            entryCoordinate = RasterCoordinate(0, 0), exitCoordinate = RasterCoordinate(0, 1),
            spatialStatus = "RECONSTRUCTED")
        val graph = EffectiveHydrologyGraphV1(
            nodes = listOf(EffectiveHydrologyNode("lake:one", "LAKE"), EffectiveHydrologyNode("cell:1", "RASTER_DRAINAGE")),
            edges = listOf(overflow), sources = emptyList(), losses = emptyList(), terminals = emptySet(),
            lakeEquilibria = listOf(LakeEquilibriumRecord("lake:one", 0.5, 0.5, 1.0, true)),
            routingReceivers = IntArray(9) { -1 }.also { it[0] = 1 }.toList(),
            spillwayByLakeNode = mapOf("lake:one" to (0 to 1))
        )
        val audit = EffectiveHydrologyValidator.validateSpatialPaths(graph, world)
        assertFalse(audit.valid)
        assertTrue(audit.issues.any { it.startsWith("SPATIAL_PATH_NOT_D8:overflow:0:3") })
        assertTrue(audit.issues.any { it.startsWith("SPILLWAY_SOURCE_OR_TRANSITION_MISMATCH:overflow:") })
    }
}
