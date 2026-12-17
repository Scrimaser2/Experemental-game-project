package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class TerrainResearchDecompositionTest {
    @TempDir lateinit var temp: Path

    @Test fun `direction index boundaries wrap at 337_5 degrees`() {
        fun at(degrees: Double): Int {
            val r = Math.toRadians(degrees)
            return TerrainResearch.directionIndex(cos(r), sin(r))
        }
        assertEquals(0, at(0.0))
        assertEquals(0, at(22.4))
        assertEquals(1, at(22.5))
        assertEquals(7, at(337.4))
        assertEquals(0, at(337.5))
        assertEquals(2, at(90.0))
        assertEquals(6, at(270.0))
    }

    @Test fun `self intersections exclude adjacent collinear and endpoint touches`() {
        // Collinear overlapping segments: strict predicate gives no crossing.
        assertEquals(0, TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0, 2.0 to 0.0, 1.0 to 0.0, 3.0 to 0.0)))
        // Endpoint touch between non-adjacent segments is not a strict interior crossing.
        assertEquals(0, TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0, 2.0 to 0.0, 2.0 to 2.0, 0.0 to 0.0)))
        // X crossing between segment 0 and segment 2.
        assertEquals(1, TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0, 2.0 to 2.0, 0.0 to 2.0, 2.0 to 0.0)))
    }

    @Test fun `strahler respects excluded mask`() {
        // Cell 1 excluded: cell 0 flows to excluded 1, so order[0] stays 1 and cell 2 (sink) gets contributions only from itself via cell 3? downstream: 0->1(excluded), 2->3, 3->-1
        val orders = TerrainResearch.strahlerOrders(intArrayOf(1, 3, 3, -1), booleanArrayOf(true, false, true, true))
        assertEquals(listOf(1, 0, 1, 1), orders.toList())
    }

    @Test fun `common csv parsing preserves quoted commas quotes and empties`() {
        assertEquals(listOf("a,b", "c\"d", "", "0"), TerrainResearchCommon.parseCsv("\"a,b\",\"c\"\"d\",,0"))
        assertEquals("\"a\"\"b\"", TerrainResearchCommon.csv("a\"b"))
        assertEquals("plain", TerrainResearchCommon.csv("plain"))
    }

    @Test fun `default seed plan replaces last seed with 24301 only for count 200`() {
        val out200 = File(temp.toFile(), "plan200")
        val plan200 = TerrainResearchOptions.buildPlan(mapOf("out" to out200.absolutePath, "count" to "200"))
        assertEquals(200, plan200.seeds.size)
        assertEquals(24301L, plan200.seeds.last())
        assertEquals(17L, plan200.seeds.first())
        val out3 = File(temp.toFile(), "plan3")
        val plan3 = TerrainResearchOptions.buildPlan(mapOf("out" to out3.absolutePath, "count" to "3"))
        assertEquals(listOf(17L, 7936L, 15855L), plan3.seeds)
    }

    @Test fun `duplicate seeds rejected after seeds file stage`() {
        val out = File(temp.toFile(), "dup")
        assertTrue(runCatching {
            TerrainResearchOptions.buildPlan(mapOf("out" to out.absolutePath, "seeds" to "5,5"))
        }.isFailure)
        assertFalse(File(out, "seeds.csv").exists())
    }

    @Test fun `negative practical effect rejected`() {
        val out = File(temp.toFile(), "eff")
        assertTrue(runCatching {
            TerrainResearchOptions.buildPlan(mapOf("out" to out.absolutePath, "seeds" to "5", "min-effect-length" to "-1"))
        }.isFailure)
        // Original ordering: seeds.csv is written before practical-effect validation.
        assertTrue(File(out, "seeds.csv").isFile)
    }

    @Test fun `report-from rejects target inside experiment directory`() {
        val dir = File(temp.toFile(), "exp").apply { mkdirs() }
        File(dir, "manifest.json").writeText("""{"resultSchemaVersion":5,"experimentId":"x","configHash":"abc"}""")
        File(dir, "seeds.csv").writeText("schema_version,seed\n5,24301\n")
        val inside = File(dir, "sub/report.md")
        assertTrue(runCatching {
            TerrainResearchOptions.reportRequest(mapOf("report-from" to dir.absolutePath, "report-out" to inside.absolutePath))
        }.isFailure)
        val outside = File(temp.toFile(), "elsewhere/report.md")
        val request = TerrainResearchOptions.reportRequest(mapOf("report-from" to dir.absolutePath, "report-out" to outside.absolutePath))
        assertEquals(dir.canonicalFile, request.dir)
        assertEquals(listOf(24301L), request.seeds)
    }

    @Test fun `pi based screen angle sanity`() {
        assertEquals(180.0, TerrainResearch.screenAngleDegrees(-1.0, 0.0), 1e-9)
        assertEquals(90.0, TerrainResearch.screenAngleDegrees(0.0, 1.0), 1e-9)
        assertTrue(PI > 3.0)
    }
}
