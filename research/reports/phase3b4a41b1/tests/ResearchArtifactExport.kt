package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPOutputStream

/** Artifact persistence policy; validation itself always runs in the caller before records are offered. */
enum class ResearchExportMode { SUMMARY, DIAGNOSTIC, FULL }

data class ResearchArtifactPolicy(
    val mode: ResearchExportMode = ResearchExportMode.SUMMARY,
    val diagnosticBudgetBytes: Long = 100L * 1024 * 1024,
    val fullBudgetBytes: Long? = null,
    val minimumFreeDiskBytes: Long = 15L * 1024 * 1024 * 1024,
    val summaryTargetBytes: Long = 5L * 1024 * 1024,
    val diagnosticSelection: Set<String> = emptySet(),
    val representativeFailureLimit: Int = 100
) {
    init {
        require(diagnosticBudgetBytes >= 0 && (fullBudgetBytes == null || fullBudgetBytes >= 0))
        require(minimumFreeDiskBytes >= 0 && summaryTargetBytes >= 0 && representativeFailureLimit >= 0)
        require(mode != ResearchExportMode.FULL || fullBudgetBytes != null) {
            "FULL export requires an explicit fullBudgetBytes value"
        }
    }

    companion object {
        /** Parses a deliberate mode choice; absent or invalid options retain compact SUMMARY defaults. */
        fun fromSystemProperties(): ResearchArtifactPolicy {
            val mode = System.getProperty("terrain.research.export")
                ?.uppercase()?.let { runCatching { ResearchExportMode.valueOf(it) }.getOrNull() }
                ?: ResearchExportMode.SUMMARY
            val fullBudget = System.getProperty("terrain.research.fullBudgetBytes")?.toLongOrNull()
            val diagnosticBudget = System.getProperty("terrain.research.diagnosticBudgetBytes")?.toLongOrNull()
                ?: 100L * 1024 * 1024
            val selected = System.getProperty("terrain.research.selection")
                ?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)?.toSet().orEmpty()
            require(mode != ResearchExportMode.FULL || fullBudget != null) {
                "Set -Dterrain.research.fullBudgetBytes=<bytes> for FULL export"
            }
            return ResearchArtifactPolicy(mode = mode, diagnosticBudgetBytes = diagnosticBudget,
                fullBudgetBytes = fullBudget, diagnosticSelection = selected)
        }
    }
}

data class ResearchExportStatistics(
    val measurementsEvaluated: Long,
    val violationsObserved: Long,
    val recordsPersisted: Long,
    val recordsTruncated: Long,
    val exportComplete: Boolean,
    val bytesWritten: Long,
    val samplingPolicy: String
)

/** Streams selected evidence to a compressed file while retaining aggregate validation counts. */
class ResearchArtifactWriter(
    private val outputDirectory: File,
    private val policy: ResearchArtifactPolicy = ResearchArtifactPolicy(),
    private val fileName: String = "research-evidence.csv.gz"
) : AutoCloseable {
    private val output: File
    private val raw: FileOutputStream
    private val counted: CountingOutputStream
    private val writer: BufferedWriter
    private val budget: Long = when (policy.mode) {
        ResearchExportMode.SUMMARY -> policy.summaryTargetBytes
        ResearchExportMode.DIAGNOSTIC -> policy.diagnosticBudgetBytes
        ResearchExportMode.FULL -> requireNotNull(policy.fullBudgetBytes)
    }
    private var bytesWritten = 0L
    private var projectedBytes = 24L
    private var measurements = 0L
    private var violations = 0L
    private var persisted = 0L
    private var truncated = 0L
    private var closed = false
    private var failureSamples = 0

    init {
        require(fileName.isNotBlank() && !fileName.contains("/"))
        require(outputDirectory.exists() || outputDirectory.mkdirs()) { "Could not create $outputDirectory" }
        require(outputDirectory.usableSpace >= policy.minimumFreeDiskBytes) {
            "Research export requires ${policy.minimumFreeDiskBytes} bytes free on ${outputDirectory.absolutePath}"
        }
        output = File(outputDirectory, fileName)
        raw = FileOutputStream(output)
        counted = CountingOutputStream(raw)
        writer = BufferedWriter(OutputStreamWriter(GZIPOutputStream(counted), StandardCharsets.UTF_8), 32 * 1024)
    }

    /** Counts every evaluated item and violation; the budget affects only which optional rows persist. */
    @Synchronized
    fun record(key: String, row: String, violation: Boolean = false) {
        check(!closed) { "Artifact writer is closed" }
        measurements++
        if (violation) violations++
        val selected = when (policy.mode) {
            ResearchExportMode.SUMMARY -> violation && failureSamples < policy.representativeFailureLimit
            ResearchExportMode.DIAGNOSTIC -> key in policy.diagnosticSelection || violation
            ResearchExportMode.FULL -> true
        }
        if (!selected) {
            if (violation) truncated++
            return
        }
        val line = row + "\n"
        val estimate = line.toByteArray(StandardCharsets.UTF_8).size.toLong()
        // DEFLATE can expand incompressible data slightly; reserve a conservative per-row margin.
        if (projectedBytes + estimate + 64L > budget) {
            truncated++
            return
        }
        writer.write(line)
        writer.flush()
        projectedBytes += estimate + 64L
        bytesWritten = counted.count
        persisted++
        if (violation) failureSamples++
    }

    /** Emits a compact aggregate header and final counts after all requested validation has completed. */
    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        writer.close()
        bytesWritten = output.length()
        // Metadata is sidecar text so the evidence stream remains incrementally writable.
        File(outputDirectory, "research-export-summary.json").writeText(
            """{"mode":"${policy.mode}","measurementsEvaluated":$measurements,"violationsObserved":$violations,"recordsPersisted":$persisted,"recordsTruncated":$truncated,"exportComplete":${truncated == 0L},"bytesWritten":$bytesWritten,"samplingPolicy":"${samplingPolicy()}"}"""
        )
    }

    @Synchronized
    fun statistics(): ResearchExportStatistics = ResearchExportStatistics(
        measurements, violations, persisted, truncated, truncated == 0L, bytesWritten, samplingPolicy()
    )

    private fun samplingPolicy(): String = when (policy.mode) {
        ResearchExportMode.SUMMARY -> "aggregate-only; first ${policy.representativeFailureLimit} violations"
        ResearchExportMode.DIAGNOSTIC -> "selected keys plus violations; ${policy.diagnosticBudgetBytes} byte compressed-stream budget"
        ResearchExportMode.FULL -> "all rows in request order; ${policy.fullBudgetBytes} byte compressed-stream budget"
    }

    private class CountingOutputStream(output: OutputStream) : FilterOutputStream(output) {
        var count: Long = 0
            private set

        override fun write(value: Int) {
            out.write(value)
            count++
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            out.write(buffer, offset, length)
            count += length
        }
    }
}
