package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import java.io.File
import java.lang.management.ManagementFactory
import java.security.MessageDigest
import java.util.Arrays
import java.util.Collections
import javax.management.NotificationEmitter
import javax.management.NotificationListener
import javax.management.openmbean.CompositeData
import kotlin.math.ceil

/** Focused runtime-path benchmark. Research fingerprinting and visualization happen outside timed calls. */
object Phase3A4bRuntimeBenchmark {
    internal const val REGION_SIZE_M = 16_000.0
    internal const val CELL_SIZE_M = 250
    internal val WARMUPS = System.getProperty("terrain.benchmark.warmups")?.toIntOrNull() ?: 1
    internal val STABILIZATION_MILLIS = System.getProperty("terrain.benchmark.stabilizationMillis")?.toLongOrNull() ?: 2_000L
    internal val CAPTURE_STAGES = System.getProperty("terrain.benchmark.captureStages")?.toBooleanStrictOrNull() ?: true
    internal val ISOLATED = System.getProperty("terrain.benchmark.isolated")?.toBooleanStrictOrNull() ?: false
    internal val PROVIDER_OBSERVATION = System.getProperty("terrain.benchmark.providerObservation")
        ?.toBooleanStrictOrNull() ?: !ISOLATED
    internal const val DEFAULT_SAMPLES = 3
    internal const val MAX_WARMUPS = 200
    internal const val MAX_SAMPLES = 100
    internal val SEED_BY_CASE = mapOf(
        "qualified-lake-free" to 24301L,
        "spatial-transit" to 285101L,
        "adaptive-routing" to 285101L,
        "lake-bearing-scoped-balance" to 24301L,
        "known-unsatisfied" to 229668L
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val output = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4b-runtime")
        val sampleCount = args.getOrNull(1)?.toIntOrNull() ?: DEFAULT_SAMPLES
        require(sampleCount in 1..MAX_SAMPLES) { "Sample count must be between 1 and $MAX_SAMPLES" }
        require(WARMUPS in 0..MAX_WARMUPS) { "Warm-up count must be between 0 and $MAX_WARMUPS" }
        require(STABILIZATION_MILLIS in 0..60_000L) { "Measurement stabilization must be between 0 and 60000 ms" }
        require(!output.exists() || output.isDirectory)
        require(output.exists() || output.mkdirs()) { "Could not create benchmark output directory: $output" }
        require(output.usableSpace >= 15L * 1024 * 1024 * 1024) { "At least 15 GiB free disk space is required for research output" }
        installGcEventListeners()
        val started = System.nanoTime()
        val config = HydrologyConfig()
        val regionalConfig = RegionalTerrainConfig()
        val requestedCases = requestedCases()
        val seedIds = if (ISOLATED) requestedCases!!.map { SEED_BY_CASE.getValue(it) }.distinct()
        else listOf(24301L, 285101L, 229668L)
        val seeds = seedIds.associateWith { prepare(it, config) }
        val cases = selectBenchmarkCases(seeds, requestedCases)
        require(!PROVIDER_OBSERVATION || cases.any { it.name == "adaptive-routing" }) {
            "The cached-provider observation requires adaptive-routing; disable it for isolated diagnostics"
        }
        val exportPolicy = ResearchArtifactPolicy.fromSystemProperties()
        val evidence = BenchmarkEvidence(config, regionalConfig, started, exportPolicy, sampleCount, output)
        initialiseEvidence(evidence, seeds)
        runCases(cases, seeds, evidence, regionalConfig)
        observeProvider(cases, evidence)
        persist(evidence)
        writeSummaryTables(cases, evidence)
        writeReport(cases, evidence)
    }
}

private fun requestedCases(): Set<String>? {
    val configuredCases = System.getProperty("terrain.benchmark.cases")?.trim()?.takeIf { it.isNotEmpty() } ?: "all"
    val requestedCases = if (configuredCases == "all") null else configuredCases.split(',').map { it.trim() }
        .filter { it.isNotEmpty() }.toSet()
    require(requestedCases == null || requestedCases.isNotEmpty()) { "At least one benchmark case must be selected" }
    require(requestedCases == null || requestedCases.all { it in Phase3A4bRuntimeBenchmark.SEED_BY_CASE }) {
        "Unknown benchmark cases: ${requestedCases.orEmpty() - Phase3A4bRuntimeBenchmark.SEED_BY_CASE.keys}"
    }
    require(!Phase3A4bRuntimeBenchmark.ISOLATED || requestedCases?.size == 1) {
        "Isolated mode requires exactly one explicit case in terrain.benchmark.cases"
    }
    return requestedCases
}

private fun initialiseEvidence(evidence: BenchmarkEvidence, seeds: Map<Long, Prepared>) {
    val jvmUptimeAtMainNanos = ManagementFactory.getRuntimeMXBean().uptime * 1_000_000L
    evidence.protocolRows += listOf("", "", "", "jvm-initialization", 0, jvmUptimeAtMainNanos,
        -1, -1, -1, -1, processRssBytes(), "").joinToString(",")
    seeds.values.forEach { prepared ->
        prepared.timing.forEach { (name, nanos) ->
            evidence.stageRows += "${prepared.seed},$name,$nanos"
            evidence.stageSamples.getOrPut(name) { mutableListOf() } += nanos
        }
    }
}

private fun runCases(cases: List<BenchmarkCase>, seeds: Map<Long, Prepared>, evidence: BenchmarkEvidence, regionalConfig: RegionalTerrainConfig) {
    cases.forEach { case ->
        val prepared = seeds.getValue(case.seed)
        val bounds = prepared.partition.ownership.bounds.firstOrNull { it.id == case.region }
            ?: error("Selected region ${case.region} is outside seed ${case.seed} partition")
        BenchmarkCaseRunner(case, prepared, bounds, evidence, regionalConfig).run()
    }
}

private fun observeProvider(cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    if (!Phase3A4bRuntimeBenchmark.PROVIDER_OBSERVATION) return
    val sampleCount = evidence.sampleCount
    val providerStart = System.nanoTime()
    val provider = CachedRegionalTerrainProvider(285101L)
    evidence.stageRows += "285101,provider_context_initialization,${System.nanoTime() - providerStart}"
    val adaptiveRegion = cases.first { it.name == "adaptive-routing" }.region
    val coldRequestStart = System.nanoTime()
    provider.getRegion(adaptiveRegion)
    evidence.stageRows += "285101,first_provider_region_generation,${System.nanoTime() - coldRequestStart}"
    val cachedSamples = (1..sampleCount).map { measure { provider.getRegion(adaptiveRegion) } }
    cachedSamples.forEachIndexed { index, pair ->
        val snapshot = pair.first
        val sample = pair.second
        evidence.profiles.getOrPut("adaptive-routing" to "cached-provider") { mutableListOf() } += sample
        evidence.rows += listOf("adaptive-routing", "285101", csv(adaptiveRegion.toString()), "cached-provider",
            snapshot.status, index.toString(), sample.nanos.toString(), sample.allocatedBytes.toString(),
            sample.heapUsedBytes.toString(), sample.gcCount.toString(), sample.gcMillis.toString(),
            sample.rssBytes.toString()) + sample.telemetryColumns() + listOf(snapshot.graphIdentity,
            csv("same canonical context; no dependency closure"))
    }
    val neighbor = RegionId(adaptiveRegion.x + 1, adaptiveRegion.y)
    val neighborSample = measure { provider.getRegion(neighbor) }
    evidence.neighborGenerationStatus = neighborSample.first.status
    evidence.profiles.getOrPut("neighbor-region" to "provider-generation") { mutableListOf() } += neighborSample.second
    evidence.stageRows += "285101,neighbor_region_generation,${neighborSample.second.nanos}"
    evidence.rows += listOf("neighbor-region", "285101", csv(neighbor.toString()), "provider-generation",
        neighborSample.first.status, "0", neighborSample.second.nanos.toString(),
        neighborSample.second.allocatedBytes.toString(), neighborSample.second.heapUsedBytes.toString(),
        neighborSample.second.gcCount.toString(), neighborSample.second.gcMillis.toString(),
        neighborSample.second.rssBytes.toString()) + neighborSample.second.telemetryColumns() +
        listOf(neighborSample.first.graphIdentity, csv("adjacent request only; no research dependency closure"))
    val cacheStats = provider.cacheStatistics()
    evidence.providerGenerationInvocations = cacheStats.generations
    evidence.cacheStatisticsRow = listOf(cacheStats.requests, cacheStats.hits, cacheStats.misses,
        cacheStats.generations, cacheStats.evictions, cacheStats.currentEntries, cacheStats.capacity,
        cacheStats.dependencyRegionsGenerated).joinToString(",")
}

private fun persist(evidence: BenchmarkEvidence) {
    val output = evidence.output
    val exportWriter = ResearchArtifactWriter(output, evidence.exportPolicy, "runtime-evidence.csv.gz")
    exportWriter.use { writer ->
        evidence.rows.drop(1).forEach { row ->
            val fields = parseCsvRow(row)
            writer.record(fields[0], row, violation = fields[4] != "PASS")
        }
    }
    evidence.exportStats = exportWriter.statistics()
    File(output, "setup-stages.csv").writeText(evidence.stageRows.joinToString("\n", postfix = "\n"))
    File(output, "protocol-stages.csv").writeText(evidence.protocolRows.joinToString("\n", postfix = "\n"))
    File(output, "field-hashes.csv").writeText(evidence.fieldHashRows.joinToString("\n", postfix = "\n"))
    val regionalStageRows = mutableListOf("case,mode,stage,samples,median_ms,p95_ms,max_ms")
    evidence.regionalStages.forEach { (key, values) ->
        val sorted = values.sorted()
        regionalStageRows += listOf(key.first, key.second, key.third, values.size.toString(),
            fmt(percentile(sorted, .5) / 1e6), fmt(percentile(sorted, .95) / 1e6),
            fmt(sorted.last() / 1e6)).joinToString(",")
    }
    File(output, "regional-generation-stages.csv").writeText(regionalStageRows.joinToString("\n", postfix = "\n"))
    File(output, "cache-statistics.csv").writeText(
        "requests,hits,misses,generations,evictions,current_entries,capacity,dependency_regions_generated\n" +
            (evidence.cacheStatisticsRow?.let { "$it\n" } ?: "")
    )
    val invocationRows = mutableListOf("case,mode,regional_generator_invocations")
    evidence.generationInvocations.forEach { (key, count) ->
        invocationRows += listOf(key.first, key.second, count).joinToString(",")
    }
    if (Phase3A4bRuntimeBenchmark.PROVIDER_OBSERVATION) invocationRows += listOf("provider-observation", "cached-provider", evidence.providerGenerationInvocations)
        .joinToString(",")
    File(output, "regional-generation-invocations.csv").writeText(invocationRows.joinToString("\n", postfix = "\n"))
    writeRuntimeEnvironment(output)
    writeGcEvents(output, evidence)
}

private fun writeSummaryTables(cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    val summaryRows = mutableListOf("case,seed,region,mode,samples,median_ms,p95_ms,min_ms,max_ms,median_allocated_bytes,max_sampled_heap_bytes,gc_count_max,gc_time_ms_max,median_rss_bytes,status")
    cases.forEach { case -> listOf("uncached", "shared-contracts").forEach { mode ->
        val samples = evidence.profiles.getValue(case.name to mode)
        val times = samples.map { it.nanos }.sorted()
        val allocations = samples.map { it.allocatedBytes }.sorted()
        val rss = samples.map { it.rssBytes }.filter { it >= 0 }.sorted()
        val result = evidence.resultByKey.getValue(case.name to mode)
        summaryRows += listOf(case.name, case.seed.toString(), csv(case.region.toString()), mode,
            samples.size.toString(), fmt(percentile(times, .5) / 1e6), fmt(percentile(times, .95) / 1e6),
            fmt(times.first() / 1e6), fmt(times.last() / 1e6), percentile(allocations, .5).toString(),
            samples.maxOf { it.heapUsedBytes }.toString(), samples.maxOf { it.gcCount }.toString(),
            samples.maxOf { it.gcMillis }.toString(), if (rss.isEmpty()) "NA" else percentile(rss, .5).toString(),
            result.status).joinToString(",")
    } }
    if (Phase3A4bRuntimeBenchmark.PROVIDER_OBSERVATION) {
        appendProviderSummaryRows(summaryRows, evidence)
    }
    File(evidence.output, "benchmark-summary.csv").writeText(summaryRows.joinToString("\n", postfix = "\n"))
}

private fun appendProviderSummaryRows(summaryRows: MutableList<String>, evidence: BenchmarkEvidence) {
    val cached = evidence.profiles.getValue("adaptive-routing" to "cached-provider")
    val cachedTimes = cached.map { it.nanos }.sorted()
    summaryRows += listOf("adaptive-routing", "285101", csv(RegionId(12, 16).toString()), "cached-provider",
        cached.size.toString(), fmt(percentile(cachedTimes, .5) / 1e6), fmt(percentile(cachedTimes, .95) / 1e6),
        fmt(cachedTimes.first() / 1e6), fmt(cachedTimes.last() / 1e6),
        percentile(cached.map { it.allocatedBytes }.sorted(), .5).toString(),
        cached.maxOf { it.heapUsedBytes }.toString(), cached.maxOf { it.gcCount }.toString(),
        cached.maxOf { it.gcMillis }.toString(), "NA", "PASS").joinToString(",")
    val neighbor = RegionId(RegionId(12, 16).x + 1, RegionId(12, 16).y)
    val neighborSummary = evidence.profiles.getValue("neighbor-region" to "provider-generation").single()
    summaryRows += listOf("neighbor-region", "285101", csv(neighbor.toString()), "provider-generation",
        "1", fmt(neighborSummary.nanos / 1e6), fmt(neighborSummary.nanos / 1e6),
        fmt(neighborSummary.nanos / 1e6), fmt(neighborSummary.nanos / 1e6),
        neighborSummary.allocatedBytes.toString(), neighborSummary.heapUsedBytes.toString(),
        neighborSummary.gcCount.toString(), neighborSummary.gcMillis.toString(), "NA", evidence.neighborGenerationStatus)
        .joinToString(",")
}

private fun writeReport(cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    val report = StringBuilder()
    appendReportHeader(report, cases, evidence)
    appendTimedSummary(report, cases, evidence)
    appendReuseTable(report, cases, evidence)
    appendSetupSection(report, evidence)
    appendInterpretation(report, cases, evidence)
    File(evidence.output, "phase3a4b-runtime-report.md").writeText(report.toString())
}

private fun appendReportHeader(report: StringBuilder, cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    val b = Phase3A4bRuntimeBenchmark
    val exportStats = evidence.exportStats
    val exportPolicy = evidence.exportPolicy
    report.appendLine("# Phase 3A.4b focused runtime baseline")
    report.appendLine()
    report.appendLine("Generated from source revision ${benchmarkRevision()}; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; numerical/fingerprint warm-ups=${b.WARMUPS}; stabilization=${b.STABILIZATION_MILLIS} ms; measured samples=${evidence.sampleCount} per case and mode; isolated=${b.ISOLATED}; stage metrics captured=${b.CAPTURE_STAGES}.")
    report.appendLine("JVM: ${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}; architecture=${System.getProperty("os.arch")}; max heap=${Runtime.getRuntime().maxMemory()} bytes; OS=${System.getProperty("os.name")} ${System.getProperty("os.version")}; processors=${Runtime.getRuntime().availableProcessors()}.")
    report.appendLine("P95 uses nearest-rank `ceil(p × n)`. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS is read from `/proc/self/status` on Linux and is unavailable where that interface is absent.")
    report.appendLine("Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.")
    report.appendLine()
    report.appendLine("Export mode: ${exportPolicy.mode}; evidence bytes: ${exportStats.bytesWritten}; evaluated rows: ${exportStats.measurementsEvaluated}; violations: ${exportStats.violationsObserved}; persisted rows: ${exportStats.recordsPersisted}; truncated rows: ${exportStats.recordsTruncated}. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.")
    report.appendLine()
    report.appendLine("The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. Cached-provider observation enabled=${b.PROVIDER_OBSERVATION}; it is outside generation gates and may be disabled for isolated diagnostics.")
    report.appendLine()
}

private fun appendTimedSummary(report: StringBuilder, cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    report.appendLine("## Timed generation summary")
    report.appendLine()
    report.appendLine("| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |")
    report.appendLine("|---|---|---:|---:|---:|---:|---:|---:|---|")
    cases.forEach { case -> listOf("uncached", "shared-contracts").forEach { mode ->
        val samples = evidence.profiles.getValue(case.name to mode)
        val times = samples.map { it.nanos }.sorted()
        val first = evidence.resultByKey.getValue(case.name to mode)
        report.appendLine("| ${case.name} (${case.seed}, ${case.region}) | $mode | ${fmt(percentile(times, .5) / 1e6)} | ${fmt(percentile(times, .95) / 1e6)} | ${fmt(times.first() / 1e6)} | ${fmt(times.last() / 1e6)} | ${samples.map { it.allocatedBytes }.sorted().let { percentile(it, .5) }} | ${samples.maxOf { it.heapUsedBytes }} | ${first.status} |")
    } }
    report.appendLine()
}

private fun appendReuseTable(report: StringBuilder, cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    report.appendLine("## Reuse and cache comparison")
    report.appendLine()
    report.appendLine("| Case | Median reduction with shared contracts | Median allocation reduction |")
    report.appendLine("|---|---:|---:|")
    cases.forEach { case ->
        val oldSamples = evidence.profiles.getValue(case.name to "uncached")
        val newSamples = evidence.profiles.getValue(case.name to "shared-contracts")
        val oldTime = percentile(oldSamples.map { it.nanos }.sorted(), .5).toDouble()
        val newTime = percentile(newSamples.map { it.nanos }.sorted(), .5).toDouble()
        val oldAllocation = percentile(oldSamples.map { it.allocatedBytes }.sorted(), .5).toDouble()
        val newAllocation = percentile(newSamples.map { it.allocatedBytes }.sorted(), .5).toDouble()
        report.appendLine("| ${case.name} | ${fmt((oldTime - newTime) / oldTime * 100.0)}% | ${fmt((oldAllocation - newAllocation) / oldAllocation * 100.0)}% |")
    }
    if (Phase3A4bRuntimeBenchmark.PROVIDER_OBSERVATION) {
        val cached = evidence.profiles.getValue("adaptive-routing" to "cached-provider")
        report.appendLine()
        report.appendLine("Cached-provider median: ${fmt(percentile(cached.map { it.nanos }.sorted(), .5) / 1e6)} ms. These retrieval observations remain outside generation performance gates.")
    }
    report.appendLine()
}

private fun appendSetupSection(report: StringBuilder, evidence: BenchmarkEvidence) {
    val topRegionalStages = evidence.regionalStages.entries
        .filter { it.key.second == "shared-contracts" }
        .groupBy { it.key.third }
        .mapValues { (_, entries) -> percentile(entries.flatMap { it.value }.sorted(), .5) }
        .entries.sortedByDescending { it.value }.take(3)
    report.appendLine("## Setup stages")
    report.appendLine()
    report.appendLine("`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: ${evidence.stageSamples.entries.map { it.key to percentile(it.value.sorted(), .5) }.sortedByDescending { it.second }.take(3).joinToString { "${it.first}=${fmt(it.second / 1e6)} ms" }}. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are ${topRegionalStages.joinToString { "${it.key}=${fmt(it.value / 1e6)} ms" }} per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.")
    report.appendLine()
}

private fun appendInterpretation(report: StringBuilder, cases: List<BenchmarkCase>, evidence: BenchmarkEvidence) {
    report.appendLine("## Interpretation and scope")
    report.appendLine()
    report.appendLine("`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.")
    report.appendLine()
    report.appendLine("Corpus: ${cases.joinToString { "${it.name}=${it.seed}/${it.region} (${it.note})" }}.")
    report.appendLine("Run duration: ${fmt((System.nanoTime() - evidence.started) / 1e9)} s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.")
}
