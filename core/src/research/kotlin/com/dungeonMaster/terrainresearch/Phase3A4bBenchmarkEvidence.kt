package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
import java.util.Collections

internal data class BenchmarkSample(
    val nanos: Long,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val startUptimeMs: Long,
    val endUptimeMs: Long,
    val threadCpuNanos: Long,
    val processCpuNanos: Long,
    val allocatedBytes: Long,
    val heapUsedBytes: Long,
    val gcCount: Long,
    val gcMillis: Long,
    val jitCompilationMillis: Long,
    val rssBytes: Long
) {
    fun telemetryColumns(): List<String> = listOf(
        startEpochMs, endEpochMs, startUptimeMs, endUptimeMs, threadCpuNanos,
        processCpuNanos, jitCompilationMillis, ProcessHandle.current().pid()
    ).map(Any::toString)
}

internal data class BenchmarkGcEvent(
    val collector: String,
    val id: Long,
    val startUptimeMs: Long,
    val durationMs: Long,
    val action: String,
    val cause: String
)

/** Mutable collection state for one benchmark invocation; owned by the run, not by individual cases. */
internal class BenchmarkEvidence(
    val config: HydrologyConfig,
    val regionalConfig: RegionalTerrainConfig,
    val started: Long,
    val exportPolicy: ResearchArtifactPolicy,
    val sampleCount: Int,
    val output: java.io.File
) {
    lateinit var exportStats: ResearchExportStatistics
    val rows = mutableListOf("case,seed,region,mode,status,sample,nanos,allocated_bytes,heap_used_bytes,gc_count,gc_time_ms,rss_bytes,sample_start_epoch_ms,sample_end_epoch_ms,jvm_uptime_start_ms,jvm_uptime_end_ms,thread_cpu_nanos,process_cpu_nanos,jit_compilation_ms_delta,benchmark_pid,fingerprint,qualification_note")
    val protocolRows = mutableListOf("case,seed,mode,stage,index,wall_nanos,thread_cpu_nanos,process_cpu_nanos,allocated_bytes,jit_compilation_ms_delta,rss_bytes,fingerprint")
    val stageRows = mutableListOf("seed,stage,nanos")
    val stageSamples = linkedMapOf<String, MutableList<Long>>()
    val profiles = linkedMapOf<Pair<String, String>, MutableList<BenchmarkSample>>()
    val resultByKey = mutableMapOf<Pair<String, String>, RegionalTerrainResult>()
    val regionalStages = linkedMapOf<Triple<String, String, String>, MutableList<Long>>()
    val generationInvocations = linkedMapOf<Pair<String, String>, Int>()
    val fieldHashRows = mutableListOf("case,seed,region,mode,sample,component,sha256")
    var cacheStatisticsRow: String? = null
    var neighborGenerationStatus = "NA"
    var providerGenerationInvocations = 0L
    val gcEvents = Collections.synchronizedList(mutableListOf<BenchmarkGcEvent>())
}
