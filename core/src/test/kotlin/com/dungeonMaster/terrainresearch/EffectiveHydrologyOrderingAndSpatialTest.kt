package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Direct ordering, duplicate-node and spatial reconstruction fixtures for the effective graph. */
class EffectiveHydrologyOrderingAndSpatialTest {
    private fun nodes(vararg idsAndKinds: Pair<String, String>) =
        idsAndKinds.map { (id, kind) -> EffectiveHydrologyNode(id, kind) }

    private fun edge(
        id: String,
        from: String,
        to: String,
        volume: Double = 0.0,
        type: String = "RASTER_D8",
        parentCell: Int? = null,
        path: List<Int> = emptyList(),
        status: String = "UNRECONSTRUCTED"
    ) = EffectiveFlowEdge(id, from, to, volume, type, parentCell, "fixture", path, spatialStatus = status)

    @Test
    fun `topological tie order is the canonical ascending node id and ignores input order`() {
        val nodeList = nodes(
            "a" to "RASTER_DRAINAGE",
            "b" to "RASTER_DRAINAGE",
            "c" to "RASTER_DRAINAGE",
            "join" to "RASTER_DRAINAGE",
            "ocean:0" to "OCEAN_OUTLET"
        )
        val edges = listOf(
            edge("a-join", "a", "join"),
            edge("b-join", "b", "join"),
            edge("c-join", "c", "join"),
            edge("join-out", "join", "ocean:0")
        )
        val sources = listOf(
            HydrologicalSource("sa", "a", 1e16, "LAND_PRECIPITATION", 0),
            HydrologicalSource("sb", "b", 1.0, "LAND_PRECIPITATION", 1),
            HydrologicalSource("sc", "c", 1.0, "LAND_PRECIPITATION", 2)
        )

        val forward = EffectiveHydrologyFlowPropagation.propagate(
            nodeList, edges, sources, emptyList(), EffectiveHydrologyFlowPolicy.CONSERVATIVE, "cycle"
        )
        val reversed = EffectiveHydrologyFlowPropagation.propagate(
            nodeList.reversed(), edges.reversed(), sources.reversed(), emptyList(),
            EffectiveHydrologyFlowPolicy.CONSERVATIVE, "cycle"
        )

        val expected = java.lang.Double.doubleToRawLongBits(1e16)
        assertEquals(expected, java.lang.Double.doubleToRawLongBits(
            forward.edges.single { it.id == "join-out" }.annualVolumeM3
        ))
        assertEquals(forward.edges.associate { it.id to it.annualVolumeM3 },
            reversed.edges.associate { it.id to it.annualVolumeM3 })
    }

    @Test
    fun `duplicate node identities keep the first declaration and reject cycles and missing destinations`() {
        val duplicate = EffectiveHydrologyFlowPropagation.propagate(
            nodes("dup" to "RASTER_DRAINAGE", "dup" to "OCEAN_OUTLET"),
            emptyList(), listOf(HydrologicalSource("s", "dup", 3.0, "FIXTURE", 0)),
            emptyList(), EffectiveHydrologyFlowPolicy.CONSERVATIVE, "cycle"
        )
        assertEquals(1, duplicate.nodes.size)
        assertEquals("RASTER_DRAINAGE", duplicate.nodes.single().kind)
        assertTrue(duplicate.edges.isEmpty())

        val cycle = assertThrows(IllegalArgumentException::class.java) {
            EffectiveHydrologyFlowPropagation.propagate(
                nodes("a" to "RASTER_DRAINAGE", "b" to "RASTER_DRAINAGE"),
                listOf(edge("ab", "a", "b"), edge("ba", "b", "a")), emptyList(), emptyList(),
                EffectiveHydrologyFlowPolicy.CONSERVATIVE, "cycle-message"
            )
        }
        assertEquals("cycle-message", cycle.message)

        val missing = assertThrows(IllegalArgumentException::class.java) {
            EffectiveHydrologyFlowPropagation.propagate(
                nodes("a" to "RASTER_DRAINAGE"),
                listOf(edge("a-missing", "a", "missing")), emptyList(), emptyList(),
                EffectiveHydrologyFlowPolicy.CONSERVATIVE, "cycle"
            )
        }
        assertEquals("Missing destination node missing", missing.message)
    }

    private fun reconstruct(
        edges: List<EffectiveFlowEdge>,
        routing: IntArray = intArrayOf(1, 2, 3, 4, -1),
        flooded: IntArray = intArrayOf(-1, -1, 2, -1, 2),
        watersheds: IntArray = intArrayOf(0, 0, 1, 1, 1),
        lakeIds: Map<String, Int> = mapOf("lake-node:1" to 1, "lake-node:2" to 2),
        spillways: Map<Int, Pair<Int, Int>> = mapOf(1 to (3 to 4))
    ) = ConservativeSpatialPathReconstruction.reconstruct(
        edges, routing, flooded, lakeIds, spillways, watersheds, 5, 5
    )

    @Test
    fun `raster depression lake inlet and overflow routes publish auditable spatial metadata`() {
        val raster = reconstruct(listOf(edge("raster:0:1", "cell:0", "cell:1", 5.0, "RASTER_D8", 0)))
            .single()
        assertEquals(listOf(0, 1), raster.parentRasterPath)
        assertEquals(RasterCoordinate(0, 0), raster.entryCoordinate)
        assertEquals(RasterCoordinate(1, 0), raster.exitCoordinate)
        assertEquals(0, raster.parentCatchmentId)
        assertEquals("RECONSTRUCTED", raster.spatialStatus)

        val depression = reconstruct(listOf(
            edge("internal", "cell:0", "cell:4", type = "INTERNAL_DEPRESSION_DRAINAGE", parentCell = 0)
        )).single()
        assertEquals(listOf(0, 1, 2, 3, 4), depression.parentRasterPath)
        assertEquals("RECONSTRUCTED", depression.spatialStatus)

        val inlet = reconstruct(listOf(
            edge("inlet", "cell:0", "lake-node:2", type = "LAKE_INLET", parentCell = 0)
        )).single()
        assertEquals(listOf(0, 1, 2), inlet.parentRasterPath)
        assertEquals("LAKE_INLET", inlet.lakeSemantics)
        assertEquals("RECONSTRUCTED", inlet.spatialStatus)

        val overflow = reconstruct(listOf(
            edge("overflow", "lake-node:1", "lake-node:2", type = "LAKE_OVERFLOW", parentCell = 3)
        )).single()
        assertEquals(listOf(3, 4), overflow.parentRasterPath)
        assertEquals("LAKE_OVERFLOW", overflow.lakeSemantics)
        assertEquals("RECONSTRUCTED", overflow.spatialStatus)
    }

    @Test
    fun `unsupported spatial routes retain their exact refusal status and are never silently repaired`() {
        val noParent = reconstruct(listOf(edge("no-parent", "cell:0", "cell:1"))).single()
        assertEquals("UNSUPPORTED_NO_PARENT_CELL", noParent.spatialStatus)
        assertTrue(noParent.parentRasterPath.isEmpty())
        assertNull(noParent.entryCoordinate)

        val invalidPort = reconstruct(listOf(
            edge("overflow", "lake-node:1", "lake-node:2", type = "LAKE_OVERFLOW", parentCell = 2)
        )).single()
        assertEquals("UNSUPPORTED_INVALID_SPILLWAY_PORT", invalidPort.spatialStatus)

        val noLakePath = reconstruct(
            listOf(edge("inlet", "cell:3", "lake-node:2", type = "LAKE_INLET", parentCell = 3)),
            flooded = IntArray(5) { -1 }
        ).single()
        assertEquals("UNSUPPORTED_NO_D8_PATH_TO_LAKE", noLakePath.spatialStatus)

        val mismatch = reconstruct(
            listOf(edge("raster:0:1", "cell:0", "cell:1", type = "RASTER_D8", parentCell = 0)),
            routing = intArrayOf(2, 2, 3, 4, -1)
        ).single()
        assertEquals("UNSUPPORTED_RECEIVER_IDENTITY_MISMATCH:0:1", mismatch.spatialStatus)

        val nonAdjacent = reconstruct(listOf(
            edge("raster:0:3", "cell:0", "cell:3", type = "RASTER_D8", parentCell = 0)
        )).single()
        assertEquals("UNSUPPORTED_NON_ADJACENT_PATH_STEP:0:3", nonAdjacent.spatialStatus)
    }
}
