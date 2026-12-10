package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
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

private fun threadCpuNanos(bean: java.lang.management.ThreadMXBean): Long =
    if (bean.isCurrentThreadCpuTimeSupported) bean.currentThreadCpuTime else -1L

private fun processCpuNanos(bean: com.sun.management.OperatingSystemMXBean?): Long =
    bean?.processCpuTime ?: -1L

private fun compilationTimeMillis(bean: java.lang.management.CompilationMXBean?): Long =
    if (bean?.isCompilationTimeMonitoringSupported == true) bean.totalCompilationTime else -1L

private fun threadAllocatedBytes(bean: com.sun.management.ThreadMXBean?, threadId: Long): Long =
    if (bean?.isThreadAllocatedMemorySupported == true) bean.getThreadAllocatedBytes(threadId) else -1L

private fun supportedCounterDelta(start: Long, end: Long): Long =
    if (start >= 0L && end >= 0L) end - start else -1L

/** Focused runtime-path benchmark. Research fingerprinting and visualization happen outside timed calls. */
object Phase3A4bRuntimeBenchmark {
    private const val REGION_SIZE_M = 16_000.0
    private const val CELL_SIZE_M = 250
    private val WARMUPS = System.getProperty("terrain.benchmark.warmups")?.toIntOrNull() ?: 1
    private val CAPTURE_STAGES = System.getProperty("terrain.benchmark.captureStages")?.toBooleanStrictOrNull() ?: true
    private const val DEFAULT_SAMPLES = 3

    private data class Prepared(
        val seed: Long,
        val world: com.dungeonMaster.generation.GeneratedWorld,
        val graph: EffectiveHydrologyGraphV1,
        val partition: RegionalPartitionResult,
        val inventory: List<PhysicalCellInventory>,
        val spatial: Map<RegionId, RegionalSpatialFlowContract>,
        val graphIdentity: String,
        val timing: Map<String, Long>
    )

    private data class BenchmarkCase(val name: String, val seed: Long, val region: RegionId, val note: String)
    private data class Sample(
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

    private data class GcEvent(
        val collector: String,
        val id: Long,
        val startUptimeMs: Long,
        val durationMs: Long,
        val action: String,
        val cause: String
    )

    private val gcEvents = Collections.synchronizedList(mutableListOf<GcEvent>())

    @JvmStatic
    fun main(args: Array<String>) {
        val output = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4b-runtime")
        val sampleCount = args.getOrNull(1)?.toIntOrNull() ?: DEFAULT_SAMPLES
        require(sampleCount in 1..10)
        require(WARMUPS in 1..10)
        require(!output.exists() || output.isDirectory)
        require(output.exists() || output.mkdirs()) { "Could not create benchmark output directory: $output" }
        require(output.usableSpace >= 15L * 1024 * 1024 * 1024) { "At least 15 GiB free disk space is required for research output" }
        installGcEventListeners()
        val started = System.nanoTime()
        val config = HydrologyConfig()
        val regionalConfig = RegionalTerrainConfig()
        val seeds = listOf(24301L, 285101L, 229668L).associateWith { prepare(it, config) }
        val cases = selectBenchmarkCases(seeds)
        val exportPolicy = ResearchArtifactPolicy.fromSystemProperties()
        val rows = mutableListOf("case,seed,region,mode,status,sample,nanos,allocated_bytes,heap_used_bytes,gc_count,gc_time_ms,rss_bytes,sample_start_epoch_ms,sample_end_epoch_ms,jvm_uptime_start_ms,jvm_uptime_end_ms,thread_cpu_nanos,process_cpu_nanos,jit_compilation_ms_delta,benchmark_pid,fingerprint,qualification_note")
        val stageRows = mutableListOf("seed,stage,nanos")
        val stageSamples = linkedMapOf<String, MutableList<Long>>()
        seeds.values.forEach { prepared -> prepared.timing.forEach { (name, nanos) ->
            stageRows += "${prepared.seed},$name,$nanos"
            stageSamples.getOrPut(name) { mutableListOf() } += nanos
        } }
        val profiles = linkedMapOf<Pair<String, String>, MutableList<Sample>>()
        val resultByKey = mutableMapOf<Pair<String, String>, RegionalTerrainResult>()
        val regionalStages = linkedMapOf<Triple<String, String, String>, MutableList<Long>>()
        val fieldHashRows = mutableListOf("case,seed,region,mode,sample,component,sha256")
        cases.forEach { case ->
            val prepared = seeds.getValue(case.seed)
            val bounds = prepared.partition.ownership.bounds.firstOrNull { it.id == case.region }
                ?: error("Selected region ${case.region} is outside seed ${case.seed} partition")
            fun generate(precomputed: Boolean, metrics: RegionalGenerationMetrics? = null): RegionalTerrainResult = RegionalTerrainGenerator.generate(
                prepared.world, bounds, REGION_SIZE_M, CELL_SIZE_M, prepared.graph, prepared.partition,
                prepared.inventory, regionalConfig,
                precomputedSpatialContracts = if (precomputed) prepared.spatial else null,
                precomputedGraphIdentity = if (precomputed) prepared.graphIdentity else null,
                metrics = metrics
            )
            val modes = listOf("uncached", "shared-contracts")
            val warmupResults = mutableMapOf<String, RegionalTerrainResult>()
            modes.forEach { mode -> repeat(WARMUPS) {
                val value = generate(mode == "shared-contracts")
                TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(value, case.seed, config, regionalConfig)
                val prior = warmupResults.putIfAbsent(mode, value)
                if (prior != null) requireEquivalent(prior, value, case.name)
            } }
            repeat(sampleCount) { sampleIndex ->
                val orderedModes = if (sampleIndex % 2 == 0) modes else modes.reversed()
                orderedModes.forEach { mode ->
                    val precomputed = mode == "shared-contracts"
                    var phaseSnapshot: Map<String, RegionalStageTiming> = emptyMap()
                    val measured = measure {
                        if (CAPTURE_STAGES) {
                            val stageMetrics = RegionalGenerationMetrics()
                            generate(precomputed, stageMetrics).also { phaseSnapshot = stageMetrics.snapshot() }
                        } else {
                            generate(precomputed)
                        }
                    }
                    val value = measured.first
                    if (case.name == "qualified-lake-free") {
                        require(value.refinedLakeFootprints.isEmpty() && value.lakeShorelines.isEmpty()) {
                            "Lake-free benchmark region unexpectedly materialized lake geometry"
                        }
                    }
                    profiles.getOrPut(case.name to mode) { mutableListOf() } += measured.second
                    phaseSnapshot.forEach { (stage, timing) ->
                        regionalStages.getOrPut(Triple(case.name, mode, stage)) { mutableListOf() } += timing.totalNanos
                    }
                    val fingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(
                        value, case.seed, config, regionalConfig
                    )
                    fingerprint.components.toSortedMap().forEach { (component, hash) ->
                        fieldHashRows += listOf(case.name, case.seed, csv(case.region.toString()), mode,
                            sampleIndex.toString(), component, hash).joinToString(",")
                    }
                    val resultKey = case.name to mode
                    val prior = resultByKey.putIfAbsent(resultKey, value)
                    if (prior != null) requireEquivalent(prior, value, case.name)
                    rows += listOf(case.name, case.seed.toString(), csv(case.region.toString()), mode,
                        value.status, sampleIndex.toString(), measured.second.nanos.toString(),
                        measured.second.allocatedBytes.toString(), measured.second.heapUsedBytes.toString(),
                        measured.second.gcCount.toString(), measured.second.gcMillis.toString(),
                        measured.second.rssBytes.toString(), *measured.second.telemetryColumns().toTypedArray(),
                        fingerprint, csv(case.note)).joinToString(",")
                }
            }
            requireEquivalent(resultByKey.getValue(case.name to "uncached"),
                resultByKey.getValue(case.name to "shared-contracts"), case.name)
        }
        val providerStart = System.nanoTime()
        val provider = CachedRegionalTerrainProvider(285101L)
        stageRows += "285101,provider_context_initialization,${System.nanoTime() - providerStart}"
        val adaptiveRegion = cases.first { it.name == "adaptive-routing" }.region
        val coldRequestStart = System.nanoTime()
        provider.getRegion(adaptiveRegion)
        stageRows += "285101,first_provider_region_generation,${System.nanoTime() - coldRequestStart}"
        val cachedSamples = (1..sampleCount).map { measure { provider.getRegion(adaptiveRegion) } }
        cachedSamples.forEachIndexed { index, pair ->
            val snapshot = pair.first
            val sample = pair.second
            profiles.getOrPut("adaptive-routing" to "cached-provider") { mutableListOf() } += sample
        rows += listOf("adaptive-routing", "285101", csv(adaptiveRegion.toString()), "cached-provider",
                snapshot.status, index.toString(), sample.nanos.toString(), sample.allocatedBytes.toString(),
                sample.heapUsedBytes.toString(), sample.gcCount.toString(), sample.gcMillis.toString(),
            sample.rssBytes.toString(), *sample.telemetryColumns().toTypedArray(), snapshot.graphIdentity,
            csv("same canonical context; no dependency closure"))
                .joinToString(",")
        }
        val neighbor = RegionId(adaptiveRegion.x + 1, adaptiveRegion.y)
        val neighborSample = measure { provider.getRegion(neighbor) }
        profiles.getOrPut("neighbor-region" to "provider-generation") { mutableListOf() } += neighborSample.second
        stageRows += "285101,neighbor_region_generation,${neighborSample.second.nanos}"
        rows += listOf("neighbor-region", "285101", csv(neighbor.toString()), "provider-generation",
            neighborSample.first.status, "0", neighborSample.second.nanos.toString(),
            neighborSample.second.allocatedBytes.toString(), neighborSample.second.heapUsedBytes.toString(),
            neighborSample.second.gcCount.toString(), neighborSample.second.gcMillis.toString(),
            neighborSample.second.rssBytes.toString(), *neighborSample.second.telemetryColumns().toTypedArray(),
            neighborSample.first.graphIdentity,
            csv("adjacent request only; no research dependency closure")).joinToString(",")
        val cacheStats = provider.cacheStatistics()
        val exportWriter = ResearchArtifactWriter(output, exportPolicy, "runtime-evidence.csv.gz")
        exportWriter.use { writer -> rows.drop(1).forEach { row ->
            val fields = parseCsvRow(row)
            writer.record(fields[0], row, violation = fields[4] != "PASS")
        } }
        val exportStats = exportWriter.statistics()
        File(output, "setup-stages.csv").writeText(stageRows.joinToString("\n", postfix = "\n"))
        File(output, "field-hashes.csv").writeText(fieldHashRows.joinToString("\n", postfix = "\n"))
        val regionalStageRows = mutableListOf("case,mode,stage,samples,median_ms,p95_ms,max_ms")
        regionalStages.forEach { (key, values) ->
            val sorted = values.sorted()
            regionalStageRows += listOf(key.first, key.second, key.third, values.size.toString(),
                fmt(percentile(sorted, .5) / 1e6), fmt(percentile(sorted, .95) / 1e6),
                fmt(sorted.last() / 1e6)).joinToString(",")
        }
        File(output, "regional-generation-stages.csv").writeText(regionalStageRows.joinToString("\n", postfix = "\n"))
        File(output, "cache-statistics.csv").writeText(
            "requests,hits,misses,generations,evictions,current_entries,capacity,dependency_regions_generated\n" +
                listOf(cacheStats.requests, cacheStats.hits, cacheStats.misses, cacheStats.generations,
                    cacheStats.evictions, cacheStats.currentEntries, cacheStats.capacity,
                    cacheStats.dependencyRegionsGenerated).joinToString(",") + "\n"
        )
        writeRuntimeEnvironment(output)
        writeGcEvents(output)
        val summaryRows = mutableListOf("case,seed,region,mode,samples,median_ms,p95_ms,min_ms,max_ms,median_allocated_bytes,max_sampled_heap_bytes,gc_count_max,gc_time_ms_max,median_rss_bytes,status")
        cases.forEach { case -> listOf("uncached", "shared-contracts").forEach { mode ->
            val samples = profiles.getValue(case.name to mode)
            val times = samples.map { it.nanos }.sorted()
            val allocations = samples.map { it.allocatedBytes }.sorted()
            val rss = samples.map { it.rssBytes }.filter { it >= 0 }.sorted()
            val result = resultByKey.getValue(case.name to mode)
            summaryRows += listOf(case.name, case.seed.toString(), csv(case.region.toString()), mode,
                samples.size.toString(), fmt(percentile(times, .5) / 1e6), fmt(percentile(times, .95) / 1e6),
                fmt(times.first() / 1e6), fmt(times.last() / 1e6), percentile(allocations, .5).toString(),
                samples.maxOf { it.heapUsedBytes }.toString(), samples.maxOf { it.gcCount }.toString(),
                samples.maxOf { it.gcMillis }.toString(), if (rss.isEmpty()) "NA" else percentile(rss, .5).toString(),
                result.status).joinToString(",")
        } }
        val cached = profiles.getValue("adaptive-routing" to "cached-provider")
        val cachedTimes = cached.map { it.nanos }.sorted()
        summaryRows += listOf("adaptive-routing", "285101", csv(RegionId(12, 16).toString()), "cached-provider",
            cached.size.toString(), fmt(percentile(cachedTimes, .5) / 1e6), fmt(percentile(cachedTimes, .95) / 1e6),
            fmt(cachedTimes.first() / 1e6), fmt(cachedTimes.last() / 1e6),
            percentile(cached.map { it.allocatedBytes }.sorted(), .5).toString(),
            cached.maxOf { it.heapUsedBytes }.toString(), cached.maxOf { it.gcCount }.toString(),
            cached.maxOf { it.gcMillis }.toString(), "NA", "PASS").joinToString(",")
        val neighborSummary = profiles.getValue("neighbor-region" to "provider-generation").single()
        summaryRows += listOf("neighbor-region", "285101", csv(neighbor.toString()), "provider-generation",
            "1", fmt(neighborSummary.nanos / 1e6), fmt(neighborSummary.nanos / 1e6),
            fmt(neighborSummary.nanos / 1e6), fmt(neighborSummary.nanos / 1e6),
            neighborSummary.allocatedBytes.toString(), neighborSummary.heapUsedBytes.toString(),
            neighborSummary.gcCount.toString(), neighborSummary.gcMillis.toString(), "NA", neighborSample.first.status)
            .joinToString(",")
        File(output, "benchmark-summary.csv").writeText(summaryRows.joinToString("\n", postfix = "\n"))
        val report = buildString {
            val topRegionalStages = regionalStages.entries
                .filter { it.key.second == "shared-contracts" }
                .groupBy { it.key.third }
                .mapValues { (_, entries) -> percentile(entries.flatMap { it.value }.sorted(), .5) }
                .entries.sortedByDescending { it.value }.take(3)
            appendLine("# Phase 3A.4b focused runtime baseline")
            appendLine()
            appendLine("Generated from source revision ${gitHead()}; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=$WARMUPS; measured samples=$sampleCount per case and mode; stage metrics captured=$CAPTURE_STAGES.")
            appendLine("JVM: ${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}; architecture=${System.getProperty("os.arch")}; max heap=${Runtime.getRuntime().maxMemory()} bytes; OS=${System.getProperty("os.name")} ${System.getProperty("os.version")}; processors=${Runtime.getRuntime().availableProcessors()}.")
            appendLine("P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.")
            appendLine("Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.")
            appendLine()
            appendLine("Export mode: ${exportPolicy.mode}; evidence bytes: ${exportStats.bytesWritten}; evaluated rows: ${exportStats.measurementsEvaluated}; violations: ${exportStats.violationsObserved}; persisted rows: ${exportStats.recordsPersisted}; truncated rows: ${exportStats.recordsTruncated}. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.")
            appendLine()
            appendLine("The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.")
            appendLine()
            appendLine("## Timed generation summary")
            appendLine()
            appendLine("| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |")
            appendLine("|---|---|---:|---:|---:|---:|---:|---:|---|")
            cases.forEach { case -> listOf("uncached", "shared-contracts").forEach { mode ->
                val samples = profiles.getValue(case.name to mode)
                val times = samples.map { it.nanos }.sorted()
                val first = resultByKey.getValue(case.name to mode)
                appendLine("| ${case.name} (${case.seed}, ${case.region}) | $mode | ${fmt(percentile(times, .5) / 1e6)} | ${fmt(percentile(times, .95) / 1e6)} | ${fmt(times.first() / 1e6)} | ${fmt(times.last() / 1e6)} | ${samples.map { it.allocatedBytes }.sorted().let { percentile(it, .5) }} | ${samples.maxOf { it.heapUsedBytes }} | ${first.status} |")
            } }
            appendLine()
            appendLine("## Reuse and cache comparison")
            appendLine()
            appendLine("| Case | Median reduction with shared contracts | Median allocation reduction |")
            appendLine("|---|---:|---:|")
            cases.forEach { case ->
                val oldSamples = profiles.getValue(case.name to "uncached")
                val newSamples = profiles.getValue(case.name to "shared-contracts")
                val oldTime = percentile(oldSamples.map { it.nanos }.sorted(), .5).toDouble()
                val newTime = percentile(newSamples.map { it.nanos }.sorted(), .5).toDouble()
                val oldAllocation = percentile(oldSamples.map { it.allocatedBytes }.sorted(), .5).toDouble()
                val newAllocation = percentile(newSamples.map { it.allocatedBytes }.sorted(), .5).toDouble()
                appendLine("| ${case.name} | ${fmt((oldTime - newTime) / oldTime * 100.0)}% | ${fmt((oldAllocation - newAllocation) / oldAllocation * 100.0)}% |")
            }
            val cached = profiles.getValue("adaptive-routing" to "cached-provider")
            val neighbor = profiles.getValue("neighbor-region" to "provider-generation")
            appendLine()
            appendLine("Cached region access median: ${fmt(percentile(cached.map { it.nanos }.sorted(), .5) / 1e6)} ms. Neighbor generation: ${fmt(neighbor.single().nanos / 1e6)} ms (${provider.cacheStatistics().generations} unique requests, ${provider.cacheStatistics().hits} hits, ${provider.cacheStatistics().misses} misses, ${provider.cacheStatistics().evictions} evictions; dependency regions generated equals requested unique regions).")
            appendLine()
            appendLine("## Setup stages")
            appendLine()
            appendLine("`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: ${stageSamples.entries.map { it.key to percentile(it.value.sorted(), .5) }.sortedByDescending { it.second }.take(3).joinToString { "${it.first}=${fmt(it.second / 1e6)} ms" }}. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are ${topRegionalStages.joinToString { "${it.key}=${fmt(it.value / 1e6)} ms" }} per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.")
            appendLine()
            appendLine("## Interpretation and scope")
            appendLine()
            appendLine("`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.")
            appendLine()
            appendLine("Corpus: ${cases.joinToString { "${it.name}=${it.seed}/${it.region} (${it.note})" }}.")
            appendLine("Run duration: ${fmt((System.nanoTime() - started) / 1e9)} s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.")
        }
        File(output, "phase3a4b-runtime-report.md").writeText(report)
    }

    private fun prepare(seed: Long, config: HydrologyConfig): Prepared {
        val times = linkedMapOf<String, Long>()
        var start = System.nanoTime()
        val world = WorldModelGenerator(175).generate(WorldSeed(seed), config)
        times["world_initialization"] = System.nanoTime() - start
        start = System.nanoTime()
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        times["conservative_hydrology"] = System.nanoTime() - start
        start = System.nanoTime()
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        times["graph_and_source_inventory"] = System.nanoTime() - start
        start = System.nanoTime()
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, REGION_SIZE_M, seed = seed)
        times["regional_partition"] = System.nanoTime() - start
        start = System.nanoTime()
        val spatial = SpatialTransferProjector.project(partition)
        times["spatial_contract_extraction"] = System.nanoTime() - start
        start = System.nanoTime()
        val identity = RegionalTerrainGenerator.graphIdentity(graph)
        times["graph_identity"] = System.nanoTime() - start
        return Prepared(seed, world, graph, partition, inventory, spatial, identity, times)
    }

    private fun selectCases(prepared: Map<Long, Prepared>): List<BenchmarkCase> {
        val seed24301 = prepared.getValue(24301L)
        val seed285101 = prepared.getValue(285101L)
        val seed229668 = prepared.getValue(229668L)
        val eligible = seed24301.partition.ownership.bounds.map { it.id }.filter { id ->
            seed24301.graph.lakeOwnershipByCell.keys.none { seed24301.partition.ownership.owner(it) == id } &&
                seed24301.graph.floodedLakeByCell.keys.none { seed24301.partition.ownership.owner(it) == id }
        }
        val stageC = listOf(RegionId(10, 19), RegionId(10, 18))
        val lakeFree = stageC.firstOrNull { it in eligible } ?: eligible.firstOrNull()
            ?: error("No lake-free benchmark region found for seed 24301")
        val transit = listOf(RegionId(11, 17), RegionId(11, 16)).firstOrNull { id ->
            seed285101.spatial[id]?.transitSegments?.isNotEmpty() == true
        } ?: RegionId(11, 17)
        val lake46Cells = seed24301.graph.lakeOwnershipByCell.filterValues { it == "lake-node:46" }.keys
        val lakeRegion = lake46Cells.firstOrNull()?.let { seed24301.partition.ownership.owner(it) }
            ?: error("Seed 24301 lake 46 is unavailable in benchmark world")
        return listOf(
            BenchmarkCase("qualified-lake-free", 24301L, lakeFree, "selected Stage C candidate; lake-free parent support"),
            BenchmarkCase("spatial-transit", 285101L, transit, "selected original Stage C transit pair"),
            BenchmarkCase("adaptive-routing", 285101L, RegionId(12, 16), "required seed 285101 adaptive-routing region"),
            BenchmarkCase("lake-bearing-scoped-balance", 24301L, lakeRegion, "contains authoritative lake 46; scoped balance does not imply geometric qualification"),
            BenchmarkCase("known-unsatisfied", 229668L, RegionId(13, 18), "known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes")
        )
    }

    private fun selectBenchmarkCases(prepared: Map<Long, Prepared>): List<BenchmarkCase> {
        val available = selectCases(prepared)
        val configured = System.getProperty("terrain.benchmark.cases")?.trim()?.takeIf { it.isNotEmpty() } ?: "all"
        if (configured == "all") return available
        val requested = configured.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val selected = available.filter { it.name in requested }
        require(selected.map { it.name }.toSet() == requested) {
            "Unknown benchmark cases: ${requested - selected.map { it.name }.toSet()}"
        }
        require(selected.any { it.name == "adaptive-routing" }) {
            "The benchmark provider observation requires adaptive-routing in terrain.benchmark.cases"
        }
        return selected
    }

    private fun <T> measure(action: () -> T): Pair<T, Sample> {
        val allocationBean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        val threadId = Thread.currentThread().id
        val threadBean = ManagementFactory.getThreadMXBean()
        val processBean = ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean
        val compilationBean = ManagementFactory.getCompilationMXBean()
        val heap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        val gcBefore = gcTotals()
        val startEpochMs = System.currentTimeMillis()
        val startUptimeMs = ManagementFactory.getRuntimeMXBean().uptime
        val threadCpuStart = threadCpuNanos(threadBean)
        val processCpuStart = processCpuNanos(processBean)
        val compilationStart = compilationTimeMillis(compilationBean)
        val allocationStart = threadAllocatedBytes(allocationBean, threadId)
        val start = System.nanoTime()
        val value = action()
        val end = System.nanoTime()
        val elapsed = end - start
        val allocationEnd = threadAllocatedBytes(allocationBean, threadId)
        val endEpochMs = System.currentTimeMillis()
        val endUptimeMs = ManagementFactory.getRuntimeMXBean().uptime
        val threadCpuEnd = threadCpuNanos(threadBean)
        val processCpuEnd = processCpuNanos(processBean)
        val compilationEnd = compilationTimeMillis(compilationBean)
        val gcAfter = gcTotals()
        return value to Sample(
            elapsed, startEpochMs, endEpochMs, startUptimeMs, endUptimeMs,
            supportedCounterDelta(threadCpuStart, threadCpuEnd),
            supportedCounterDelta(processCpuStart, processCpuEnd),
            supportedCounterDelta(allocationStart, allocationEnd),
            maxOf(heap, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()),
            gcAfter.first - gcBefore.first, gcAfter.second - gcBefore.second,
            supportedCounterDelta(compilationStart, compilationEnd),
            processRssBytes()
        )
    }

    private fun installGcEventListeners() {
        ManagementFactory.getGarbageCollectorMXBeans().forEach { bean ->
            val emitter = bean as? NotificationEmitter ?: return@forEach
            runCatching {
                emitter.addNotificationListener(NotificationListener { notification, _ ->
                    if (notification.type == com.sun.management.GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION) {
                        runCatching {
                            val info = com.sun.management.GarbageCollectionNotificationInfo.from(notification.userData as CompositeData)
                            val gc = info.gcInfo
                            gcEvents += GcEvent(bean.name, gc.id, gc.startTime, gc.duration, info.gcAction, info.gcCause)
                        }
                    }
                }, null, null)
            }
        }
    }

    private fun writeRuntimeEnvironment(output: File) {
        val runtime = ManagementFactory.getRuntimeMXBean()
        val osBean = ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean
        val properties = linkedMapOf(
            "measurement_schema" to "2",
            "benchmark_pipeline" to "3-generate-plus-fingerprint-and-repeatability-validation",
            "benchmark_revision" to gitHead(),
            "benchmark_pid" to ProcessHandle.current().pid().toString(),
            "java.home" to System.getProperty("java.home"),
            "java.version" to System.getProperty("java.version"),
            "java.vendor" to System.getProperty("java.vendor"),
            "java.vm.name" to System.getProperty("java.vm.name"),
            "java.vm.version" to System.getProperty("java.vm.version"),
            "java.vm.info" to System.getProperty("java.vm.info"),
            "os.arch" to System.getProperty("os.arch"),
            "os.name" to System.getProperty("os.name"),
            "os.version" to System.getProperty("os.version"),
            "available_processors" to Runtime.getRuntime().availableProcessors().toString(),
            "max_heap_bytes" to Runtime.getRuntime().maxMemory().toString(),
            "gc_collectors" to ManagementFactory.getGarbageCollectorMXBeans().joinToString("|") { it.name },
            "compilation_time_supported" to (ManagementFactory.getCompilationMXBean()?.isCompilationTimeMonitoringSupported ?: false).toString(),
            "thread_cpu_time_supported" to ManagementFactory.getThreadMXBean().isCurrentThreadCpuTimeSupported.toString(),
            "process_cpu_time_supported" to (osBean?.processCpuTime?.let { it >= 0 } ?: false).toString(),
            "jvm_input_arguments" to runtime.inputArguments.joinToString(" "),
            "benchmark_class_location" to (Phase3A4bRuntimeBenchmark::class.java.protectionDomain.codeSource?.location?.toString() ?: "unavailable"),
            "regional_generator_class_sha256" to classSha256("com/dungeonMaster/geography/RegionalTerrainGenerator.class"),
            "routing_workspace_class_sha256" to classSha256("com/dungeonMaster/geography/regionalstage/RegionalRoutingWorkspace.class"),
            "harness_sha256" to sha256(File("core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt")),
            "thread_allocated_bytes_supported" to ((ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean)?.isThreadAllocatedMemorySupported ?: false).toString()
        )
        File(output, "runtime-environment.properties").writeText(
            properties.entries.joinToString("\n", postfix = "\n") { (key, value) ->
                "$key=${value.replace("\\", "\\\\").replace("\n", " ").replace("\r", " ")}"
            }
        )
    }

    private fun writeGcEvents(output: File) {
        val expected = gcTotals().first
        repeat(100) {
            if (gcEvents.size >= expected) return@repeat
            Thread.sleep(2)
        }
        val rows = synchronized(gcEvents) {
            gcEvents.sortedBy { it.startUptimeMs }.map { event ->
                listOf(event.collector, event.id, event.startUptimeMs, event.durationMs,
                    csv(event.action), csv(event.cause)).joinToString(",")
            }
        }
        File(output, "gc-notifications.csv").writeText(
            (listOf("collector,gc_id,start_jvm_uptime_ms,duration_ms,action,cause") + rows).joinToString("\n", postfix = "\n")
        )
    }

    private fun classSha256(resourceName: String): String = runCatching {
        Phase3A4bRuntimeBenchmark::class.java.classLoader.getResourceAsStream(resourceName)?.use { stream ->
            MessageDigest.getInstance("SHA-256").digest(stream.readBytes()).joinToString("") { "%02x".format(it) }
        } ?: "NOT_PRESENT"
    }.getOrDefault("UNAVAILABLE")

    private fun sha256(file: File): String = runCatching {
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }.getOrDefault("UNAVAILABLE")

    private fun gcTotals(): Pair<Long, Long> = ManagementFactory.getGarbageCollectorMXBeans().fold(0L to 0L) { total, bean ->
        (total.first + bean.collectionCount.coerceAtLeast(0)) to (total.second + bean.collectionTime.coerceAtLeast(0))
    }

    private fun processRssBytes(): Long = runCatching {
        val processId = ProcessHandle.current().pid().toString()
        val output = ProcessBuilder("ps", "-o", "rss=", "-p", processId).start().inputStream.bufferedReader().readText().trim()
        output.toLongOrNull()?.times(1024) ?: -1L
    }.getOrDefault(-1L)

    private fun requireEquivalent(first: RegionalTerrainResult, other: RegionalTerrainResult, caseName: String) {
        val a = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(first, 0L, HydrologyConfig(), RegionalTerrainConfig())
        val b = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(other, 0L, HydrologyConfig(), RegionalTerrainConfig())
        require(a.sha256 == b.sha256) { "Physical fingerprint changed between repetitions for $caseName" }
        require(Arrays.equals(first.conditionedElevationM, other.conditionedElevationM) &&
            Arrays.equals(first.drainage.downstream, other.drainage.downstream)) { "Physical arrays changed between repetitions for $caseName" }
    }

    private fun percentile(sorted: List<Long>, fraction: Double): Long = sorted[(ceil(sorted.size * fraction).toInt() - 1).coerceIn(0, sorted.lastIndex)]
    private fun fmt(value: Double): String = "%.3f".format(java.util.Locale.ROOT, value)
    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""
    private fun parseCsvRow(row: String): List<String> {
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < row.length) {
            val character = row[index]
            when {
                character == '"' && quoted && index + 1 < row.length && row[index + 1] == '"' -> {
                    field.append('"')
                    index++
                }
                character == '"' -> quoted = !quoted
                character == ',' && !quoted -> {
                    fields += field.toString()
                    field.setLength(0)
                }
                else -> field.append(character)
            }
            index++
        }
        fields += field.toString()
        return fields
    }
    private fun gitHead(): String = runCatching {
        ProcessBuilder("git", "rev-parse", "HEAD").start().inputStream.bufferedReader().readText().trim()
    }.getOrDefault("unknown")
}
