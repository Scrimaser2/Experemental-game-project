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
import com.dungeonMaster.geography.EffectiveHydrologyGraphV1
import com.dungeonMaster.geography.RegionOwnership
import com.dungeonMaster.geography.RegionalPartitionResult
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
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

    @Test fun `canonical manifest digest is order independent and matches the python framing`() {
        val entries = mapOf("b.kt" to ByteArray(0), "a.kt" to "hello".toByteArray())
        val digest = ReplayProvenance.canonicalManifestDigest(ReplayProvenance.manifestEntries(entries))
        assertEquals("6ebc5767294aec92efb0ba556b0c24851c002581fac5d3a1c28cbe51a97deaef", digest)
        val reversed = mapOf("a.kt" to "hello".toByteArray(), "b.kt" to ByteArray(0))
        assertEquals(digest, ReplayProvenance.canonicalManifestDigest(ReplayProvenance.manifestEntries(reversed)))
    }

    @Test fun `canonical manifest changes when a replay collaborator changes`() {
        val before = mapOf(
            "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ReplayDriver.kt" to "v1".toByteArray(),
            "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ReplayHashes.kt" to "h".toByteArray()
        )
        val after = before + ("core/src/research/kotlin/com/dungeonMaster/terrainresearch/ReplayDriver.kt" to "v2".toByteArray())
        assertFalse(
            ReplayProvenance.canonicalManifestDigest(ReplayProvenance.manifestEntries(before)) ==
                ReplayProvenance.canonicalManifestDigest(ReplayProvenance.manifestEntries(after)))
    }

    @Test fun `legacy fingerprint ignores replay collaborators but tracks its fixed paths`() {
        val base = ReplayProvenance.LEGACY_PATHS.associateWith { "content".toByteArray() }
        val collaboratorMutated = base + ("ReplayDriver.kt" to "mutated".toByteArray())
        assertEquals(
            ReplayProvenance.legacyFingerprint(base),
            ReplayProvenance.legacyFingerprint(collaboratorMutated))
        val legacyMutated = base + (ReplayProvenance.LEGACY_PATHS.last() to "changed".toByteArray())
        assertFalse(
            ReplayProvenance.legacyFingerprint(base) ==
                ReplayProvenance.legacyFingerprint(legacyMutated))
    }

    @Test fun `missing transfer branch emits only the documented diagnostic rows`() {
        val dir = Files.createTempDirectory("replay-missing").toFile()
        val world = WorldModelGenerator(3).generate(WorldSeed(24301L), HydrologyConfig())
        val partition = RegionalPartitionResult(
            seed = 24301L,
            ownership = RegionOwnership(3, List(9) { RegionId(0, 0) }, emptyList()),
            physicalTransfers = emptyList(), lakeTransfers = emptyList(), ledgers = emptyList(),
            lakeRegionResidualsM3 = emptyMap(), partitionMillis = 0.0, canonicalHash = "fixture")
        val context = ReplaySeedContext(
            seed = 24301L, world = world, hydrologyConfig = HydrologyConfig(),
            graph = EffectiveHydrologyGraphV1(emptyList(), emptyList(), emptyList(), emptyList(), emptySet()),
            partition = partition, inventory = emptyList())
        val provenance = ReplayProvenance(
            sourceRevision = "0".repeat(40), dirtyWorktreeFingerprint = "a".repeat(64),
            sourceTreeId = "1".repeat(40), sourceIdentityStatus = ReplayProvenance.STATUS_NOT_VERIFIED,
            worktreeStatusSha256 = "e".repeat(64), sourceFiles = emptyList(),
            sourceManifestSha256 = ReplayProvenance.canonicalManifestDigest(emptyList()))
        val artifacts = ReplayArtifacts(dir, gzipLargeCsv = false)
        ReplayTransferRun(context, null, "raster:1:2", provenance, artifacts).run()
        // A subsequent case still runs: the missing branch does not stop the driver loop.
        ReplayTransferRun(context, null, "raster:3:4", provenance, artifacts).run()
        assertEquals(3, artifacts.rows.size)
        assertTrue(artifacts.rows[1].startsWith("\"24301\",\"raster:1:2\""))
        assertTrue(artifacts.rows[1].contains("\"MISSING_TRANSFER\""))
        assertTrue(artifacts.rows[1].contains("\"UNSUPPORTED\""))
        assertTrue(artifacts.rows[1].contains("transfer absent from authoritative partition"))
        assertEquals(3, artifacts.failureRows.size)
        assertTrue(artifacts.failureRows[1].contains("\"transfer_presence\""))
        assertTrue(artifacts.failureRows[1].contains("\"UNSUPPORTED\""))
        // No generation/measurement side effects: no checkpoint, spillway or ledger rows.
        assertEquals(1, artifacts.checkpointRows.size)
        assertEquals(1, artifacts.spillwayRows.size)
        assertEquals(1, artifacts.dependencyMetricRows.size)
        artifacts.shorelineSegmentRows.close(); artifacts.terrainStitchedSegmentRows.close()
        artifacts.terrainShorelineRows.close(); artifacts.shorelineCoverageRows.close()
        artifacts.shorelinePolygonRows.close(); artifacts.lakeConditioningRows.close()
        artifacts.bathymetryRows.close(); artifacts.displacementRows.close()
        artifacts.reconciliationRows.close()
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
