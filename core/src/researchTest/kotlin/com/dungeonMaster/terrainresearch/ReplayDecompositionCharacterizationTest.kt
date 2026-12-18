package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.OwnedRegionBounds
import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalDrainageResult
import com.dungeonMaster.geography.RegionalLakeEdgeKind
import com.dungeonMaster.geography.RegionalLakeGraph
import com.dungeonMaster.geography.RegionalLakeGraphEdge
import com.dungeonMaster.geography.RegionalLakeShorelineGeometry
import com.dungeonMaster.geography.RegionalTerrainConfig
import com.dungeonMaster.geography.RegionalTerrainResult
import com.dungeonMaster.generation.HydrologyConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

class ReplayDecompositionCharacterizationTest {
    private fun minimalResult(wetCells: Set<Int>, terrainMeasurement: Boolean = false): RegionalTerrainResult {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 4_000.0, 4_000.0)
        val drainage = RegionalDrainageResult("PASS", IntArray(16) { -1 }, DoubleArray(16),
            DoubleArray(16), emptySet(), emptySet(), 0.0, DoubleArray(16), 0.0)
        val geometry = RegionalLakeShorelineGeometry("lake-a", 20.0, wetCells,
            wetCells.associateWith { 1.0 }, emptyList(), 0.0, 0.0, 1, 0,
            terrainFloodMeasurement = if (terrainMeasurement)
                com.dungeonMaster.geography.RegionalLakeTerrainFloodMeasurement(wetCells, 0.0, 0.0, wetCells.size)
            else null)
        return RegionalTerrainResult("PASS", bounds.id, bounds, 250, 4, 4,
            DoubleArray(16), DoubleArray(16), DoubleArray(16), DoubleArray(16),
            DoubleArray(16), DoubleArray(16), drainage, 0, 0.0, "graph",
            lakeShorelines = mapOf("lake-a" to geometry))
    }

    @Test fun `csv quoting preserves delimiters quotes and empty tokens`() {
        assertEquals("\"\"", ReplayCsv.quote(""))
        assertEquals("\"a,b\"", ReplayCsv.quote("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", ReplayCsv.quote("say \"hi\""))
        assertEquals("\"line\nbreak\"", ReplayCsv.quote("line\nbreak"))
    }

    @Test fun `csv sink writes header rows and gzip suffix`() {
        val dir = Files.createTempDirectory("replay-csv").toFile()
        val plain = dir.resolve("rows.csv")
        ReplayCsvSink(plain, "a,b").use { sink ->
            sink += "1,2"
            sink += "3,4"
        }
        assertEquals("a,b\n1,2\n3,4\n", plain.readText())
        val gzip = dir.resolve("rows.csv.gz")
        ReplayCsvSink(gzip, "a,b").use { sink -> sink += "5,6" }
        val decoded = java.util.zip.GZIPInputStream(gzip.inputStream()).bufferedReader().readText()
        assertEquals("a,b\n5,6\n", decoded)
    }

    @Test fun `options preserve corpus order and ignore malformed filters`() {
        val dir = Files.createTempDirectory("replay-options").toFile()
        val all = ReplayOptions.from(arrayOf(dir.absolutePath))
        assertEquals(14, all.selectedCases.size)
        val filtered = ReplayOptions.from(arrayOf(dir.absolutePath, "285101:22495:22321,24301:27905:28079,bad"))
        assertEquals(listOf(24301L to "raster:27905:28079", 285101L to "raster:22495:22321"),
            filtered.selectedCases)
        val empty = ReplayOptions.from(arrayOf(dir.absolutePath, "not-a-case"))
        assertTrue(empty.selectedCases.isEmpty())
    }

    @Test fun `options reject a non-directory output path`() {
        val file = Files.createTempFile("replay-out", ".txt").toFile()
        assertThrows(IllegalArgumentException::class.java) { ReplayOptions.from(arrayOf(file.absolutePath)) }
    }

    @Test fun `shoreline stitcher extracts the canonical mask perimeter`() {
        val stitched = ReplayShorelineStitcher.stitchLakeShoreline(listOf(minimalResult(setOf(0, 1, 16, 17))), "lake-a")!!
        assertEquals(4, stitched.wetSubcellCount)
        assertEquals(1, stitched.connectedComponents)
        assertEquals(0, stitched.openOutlineVertices)
        assertEquals(8, stitched.segments.size)
        assertEquals(1, stitched.sourceFragments)

        val disconnected = ReplayShorelineStitcher.stitchLakeShoreline(listOf(minimalResult(setOf(0, 10))), "lake-a")!!
        assertEquals(2, disconnected.connectedComponents)
        assertEquals(8, disconnected.segments.size)
    }

    @Test fun `terrain threshold stitching requires measured masks`() {
        assertNull(ReplayShorelineStitcher.stitchLakeShoreline(listOf(minimalResult(setOf(0))), "lake-a", terrainThreshold = true))
        assertEquals(1, ReplayShorelineStitcher.stitchLakeShoreline(
            listOf(minimalResult(setOf(0), terrainMeasurement = true)), "lake-a", terrainThreshold = true)!!.wetSubcellCount)
    }

    @Test fun `graph path queries follow authoritative edges`() {
        val graph = RegionalLakeGraph(setOf("a", "b", "c"),
            listOf(RegionalLakeGraphEdge("e1", "a", "b", RegionalLakeEdgeKind.LAKE_CASCADE, 1.0),
                RegionalLakeGraphEdge("e2", "b", "c", RegionalLakeEdgeKind.SPILLWAY_OUTFLOW, 1.0)))
        assertTrue(ReplayGraphPaths.graphHasPath(graph, "a", "c"))
        assertFalse(ReplayGraphPaths.graphHasPath(graph, "c", "a"))
        assertTrue(ReplayGraphPaths.graphHasPath(graph, "a", "a"))
    }

    @Test fun `whole state hash is stable for the canonical fixture`() {
        val baseline = hashFixture()
        assertEquals("1ad94a7e890f144450cc7aeba9dbca9b446ab9fa6ff40e01af0cfd1223b5d7e9",
            TerrainHierarchyPhase3A2bReplay.hashResult(baseline))
        assertEquals("5111000fa52ebd90666c8026dfefc2cad5bfd2265c9d0ae4f773f0a180197dd1",
            TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(
                baseline, 42L, HydrologyConfig(), RegionalTerrainConfig()).sha256)
    }

    private fun hashFixture(): RegionalTerrainResult {
        val bounds = OwnedRegionBounds(RegionId(0, 0), 0.0, 0.0, 250.0, 250.0)
        val drainage = RegionalDrainageResult("PASS", intArrayOf(-1), doubleArrayOf(10.0),
            doubleArrayOf(2.0), setOf(0), emptySet(), 0.0, doubleArrayOf(0.0), 0.0)
        return RegionalTerrainResult("PASS", bounds.id, bounds, 250, 1, 1,
            doubleArrayOf(10.0), doubleArrayOf(10.0), doubleArrayOf(10.0), doubleArrayOf(4.0),
            doubleArrayOf(1.0), doubleArrayOf(3.0), drainage, 0, 0.0, "graph")
    }
}
