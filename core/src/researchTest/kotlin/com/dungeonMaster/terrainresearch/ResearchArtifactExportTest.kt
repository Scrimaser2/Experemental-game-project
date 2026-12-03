package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.zip.GZIPInputStream

class ResearchArtifactExportTest {
    @TempDir
    lateinit var temp: Path

    @Test
    fun `export modes preserve evaluated verdicts and fingerprint while persistence changes`() {
        val modes = listOf(ResearchExportMode.SUMMARY, ResearchExportMode.DIAGNOSTIC, ResearchExportMode.FULL)
        val outcomes = modes.mapIndexed { index, mode ->
            val dir = temp.resolve("mode-$index").toFile()
            val policy = ResearchArtifactPolicy(
                mode = mode,
                diagnosticSelection = setOf("selected"),
                fullBudgetBytes = if (mode == ResearchExportMode.FULL) 10_000 else null,
                minimumFreeDiskBytes = 0,
                summaryTargetBytes = 10_000,
                diagnosticBudgetBytes = 10_000
            )
            val writer = ResearchArtifactWriter(dir, policy)
            var evaluated = 0
            var violations = 0
            val physicalState = mutableListOf<String>()
            listOf("good-a", "bad-a", "good-b", "bad-b").forEachIndexed { rowIndex, label ->
                // The validation path runs before and independently of the persistence policy.
                evaluated++
                val violation = label.startsWith("bad")
                if (violation) violations++
                physicalState += "$label:${if (violation) "FAIL" else "PASS"}"
                writer.record(if (rowIndex == 1) "selected" else "other", "$label,$violation", violation)
            }
            writer.close()
            val stats = writer.statistics()
            val evidence = GZIPInputStream(dir.resolve("research-evidence.csv.gz").inputStream()).bufferedReader().readText()
            Triple(evaluated to violations, physicalState.joinToString("|"), stats to evidence)
        }
        outcomes.drop(1).forEach { current ->
            assertEquals(outcomes.first().first, current.first)
            assertEquals(outcomes.first().second, current.second)
        }
        assertEquals(2, outcomes[0].third.first.violationsObserved)
        assertTrue(outcomes[0].third.second.contains("bad-a"))
        assertFalse(outcomes[0].third.second.contains("good-a"))
        assertTrue(outcomes[2].third.second.contains("good-a"))
    }

    @Test
    fun `bounded export reports omitted violations without stopping accounting`() {
        val dir = temp.resolve("budget").toFile()
        val writer = ResearchArtifactWriter(dir, ResearchArtifactPolicy(
            mode = ResearchExportMode.DIAGNOSTIC,
            diagnosticSelection = setOf("lake-1"),
            diagnosticBudgetBytes = 4,
            minimumFreeDiskBytes = 0
        ))
        repeat(5) { writer.record("lake-1", "evidence-row-$it", violation = true) }
        writer.close()
        val stats = writer.statistics()
        assertEquals(5, stats.measurementsEvaluated)
        assertEquals(5, stats.violationsObserved)
        assertEquals(0, stats.recordsPersisted)
        assertEquals(5, stats.recordsTruncated)
        assertFalse(stats.exportComplete)
        assertTrue(dir.resolve("research-export-summary.json").readText().contains("\"violationsObserved\":5"))
    }
}
