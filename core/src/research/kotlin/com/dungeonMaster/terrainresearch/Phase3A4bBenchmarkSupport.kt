package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*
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

internal data class Prepared(
    val seed: Long,
    val world: GeneratedWorld,
    val graph: EffectiveHydrologyGraphV1,
    val partition: RegionalPartitionResult,
    val inventory: List<PhysicalCellInventory>,
    val spatial: Map<RegionId, RegionalSpatialFlowContract>,
    val graphIdentity: String,
    val timing: Map<String, Long>
)

internal data class BenchmarkCase(val name: String, val seed: Long, val region: RegionId, val note: String)

private val gcEvents = Collections.synchronizedList(mutableListOf<BenchmarkGcEvent>())

internal fun <T> measure(action: () -> T): Pair<T, BenchmarkSample> {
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
    return value to BenchmarkSample(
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

internal fun prepare(seed: Long, config: HydrologyConfig): Prepared {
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
    val partition = ConservativeRegionPartitioner.partition(graph, inventory, Phase3A4bRuntimeBenchmark.REGION_SIZE_M, seed = seed)
    times["regional_partition"] = System.nanoTime() - start
    start = System.nanoTime()
    val spatial = SpatialTransferProjector.project(partition)
    times["spatial_contract_extraction"] = System.nanoTime() - start
    start = System.nanoTime()
    val identity = RegionalTerrainGenerator.graphIdentity(graph)
    times["graph_identity"] = System.nanoTime() - start
    return Prepared(seed, world, graph, partition, inventory, spatial, identity, times)
}

internal fun selectCases(prepared: Map<Long, Prepared>): List<BenchmarkCase> {
    val selected = mutableMapOf<String, BenchmarkCase>()
    prepared[24301L]?.let { seed24301 ->
        val eligible = seed24301.partition.ownership.bounds.map { it.id }.filter { id ->
            seed24301.graph.lakeOwnershipByCell.keys.none { seed24301.partition.ownership.owner(it) == id } &&
                seed24301.graph.floodedLakeByCell.keys.none { seed24301.partition.ownership.owner(it) == id }
        }
        val stageC = listOf(RegionId(10, 19), RegionId(10, 18))
        val lakeFree = stageC.firstOrNull { it in eligible } ?: eligible.firstOrNull()
            ?: error("No lake-free benchmark region found for seed 24301")
        val lake46Cells = seed24301.graph.lakeOwnershipByCell.filterValues { it == "lake-node:46" }.keys
        val lakeRegion = lake46Cells.firstOrNull()?.let { seed24301.partition.ownership.owner(it) }
            ?: error("Seed 24301 lake 46 is unavailable in benchmark world")
        selected["qualified-lake-free"] = BenchmarkCase("qualified-lake-free", 24301L, lakeFree,
            "selected Stage C candidate; lake-free parent support")
        selected["lake-bearing-scoped-balance"] = BenchmarkCase("lake-bearing-scoped-balance", 24301L,
            lakeRegion, "contains authoritative lake 46; scoped balance does not imply geometric qualification")
    }
    prepared[285101L]?.let { seed285101 ->
        val transit = listOf(RegionId(11, 17), RegionId(11, 16)).firstOrNull { id ->
            seed285101.spatial[id]?.transitSegments?.isNotEmpty() == true
        } ?: RegionId(11, 17)
        selected["spatial-transit"] = BenchmarkCase("spatial-transit", 285101L, transit,
            "selected original Stage C transit pair")
        selected["adaptive-routing"] = BenchmarkCase("adaptive-routing", 285101L, RegionId(12, 16),
            "required seed 285101 adaptive-routing region")
    }
    if (prepared.containsKey(229668L)) selected["known-unsatisfied"] = BenchmarkCase("known-unsatisfied",
        229668L, RegionId(13, 18), "known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes")
    return listOf("qualified-lake-free", "spatial-transit", "adaptive-routing", "lake-bearing-scoped-balance",
        "known-unsatisfied").mapNotNull(selected::get)
}

internal fun selectBenchmarkCases(prepared: Map<Long, Prepared>, requested: Set<String>?): List<BenchmarkCase> {
    val available = selectCases(prepared)
    if (requested == null) return available
    val selected = available.filter { it.name in requested }
    require(selected.map { it.name }.toSet() == requested) {
        "Benchmark cases unavailable for the selected world contexts: ${requested - selected.map { it.name }.toSet()}"
    }
    return selected
}

internal fun installGcEventListeners() {
    ManagementFactory.getGarbageCollectorMXBeans().forEach { bean ->
        val emitter = bean as? NotificationEmitter ?: return@forEach
        runCatching {
            emitter.addNotificationListener(NotificationListener { notification, _ ->
                if (notification.type == com.sun.management.GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION) {
                    runCatching {
                        val info = com.sun.management.GarbageCollectionNotificationInfo.from(notification.userData as CompositeData)
                        val gc = info.gcInfo
                        gcEvents += BenchmarkGcEvent(bean.name, gc.id, gc.startTime, gc.duration, info.gcAction, info.gcCause)
                    }
                }
            }, null, null)
        }
    }
}

internal fun writeRuntimeEnvironment(output: File) {
    val runtime = ManagementFactory.getRuntimeMXBean()
    val osBean = ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean
    val properties = linkedMapOf(
        "measurement_schema" to "3",
        "benchmark_pipeline" to "4-separated-warmup-isolated-scenario-and-linux-telemetry",
        "benchmark_revision" to benchmarkRevision(),
        "benchmark_isolated" to Phase3A4bRuntimeBenchmark.ISOLATED.toString(),
        "benchmark_provider_observation" to Phase3A4bRuntimeBenchmark.PROVIDER_OBSERVATION.toString(),
        "benchmark_warmups" to Phase3A4bRuntimeBenchmark.WARMUPS.toString(),
        "benchmark_stabilization_millis" to Phase3A4bRuntimeBenchmark.STABILIZATION_MILLIS.toString(),
        "jvm_start_epoch_ms" to runtime.startTime.toString(),
        "jvm_uptime_at_benchmark_start_ms" to runtime.uptime.toString(),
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
        "regional_generator_class_sha256" to classSha256("com/dungeonMaster/geography/regionalstage/RegionalTerrainGenerator.class"),
        "routing_workspace_class_sha256" to classSha256("com/dungeonMaster/geography/regionalstage/RegionalRoutingWorkspace.class"),
        "harness_sha256" to (System.getProperty("terrain.benchmark.harnessSha256")
            ?: File("core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt")
                .takeIf { it.isFile }?.let(::sha256) ?: "UNAVAILABLE"),
        "thread_allocated_bytes_supported" to ((ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean)?.isThreadAllocatedMemorySupported ?: false).toString()
    )
    File(output, "runtime-environment.properties").writeText(
        properties.entries.joinToString("\n", postfix = "\n") { (key, value) ->
            "$key=${value.replace("\\", "\\\\").replace("\n", " ").replace("\r", " ")}"
        }
    )
}

internal fun writeGcEvents(output: File, evidence: BenchmarkEvidence) {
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

internal fun classSha256(resourceName: String): String = runCatching {
    Phase3A4bRuntimeBenchmark::class.java.classLoader.getResourceAsStream(resourceName)?.use { stream ->
        MessageDigest.getInstance("SHA-256").digest(stream.readBytes()).joinToString("") { "%02x".format(it) }
    } ?: "NOT_PRESENT"
}.getOrDefault("UNAVAILABLE")

internal fun sha256(file: File): String = runCatching {
    MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}.getOrDefault("UNAVAILABLE")

internal fun gcTotals(): Pair<Long, Long> = ManagementFactory.getGarbageCollectorMXBeans().fold(0L to 0L) { total, bean ->
    (total.first + bean.collectionCount.coerceAtLeast(0)) to (total.second + bean.collectionTime.coerceAtLeast(0))
}

internal fun processRssBytes(): Long = runCatching {
    val rssKilobytes = File("/proc/self/status").useLines { lines ->
        lines.firstOrNull { it.startsWith("VmRSS:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull()
    }
    rssKilobytes?.times(1024) ?: -1L
}.getOrDefault(-1L)

internal fun protocolRow(case: BenchmarkCase, mode: String, stage: String, index: Int, sample: BenchmarkSample,
                        fingerprint: String): String = listOf(
    case.name, case.seed, mode, stage, index, sample.nanos, sample.threadCpuNanos,
    sample.processCpuNanos, sample.allocatedBytes, sample.jitCompilationMillis,
    sample.rssBytes, fingerprint
).joinToString(",")

internal fun requireEquivalent(first: RegionalTerrainResult, other: RegionalTerrainResult, caseName: String) {
    val a = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(first, 0L, HydrologyConfig(), RegionalTerrainConfig())
    val b = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(other, 0L, HydrologyConfig(), RegionalTerrainConfig())
    require(a.sha256 == b.sha256) { "Physical fingerprint changed between repetitions for $caseName" }
    require(Arrays.equals(first.conditionedElevationM, other.conditionedElevationM) &&
        Arrays.equals(first.drainage.downstream, other.drainage.downstream)) { "Physical arrays changed between repetitions for $caseName" }
}

internal fun percentile(sorted: List<Long>, fraction: Double): Long =
    sorted[(ceil(sorted.size * fraction).toInt() - 1).coerceIn(0, sorted.lastIndex)]

internal fun fmt(value: Double): String = "%.3f".format(java.util.Locale.ROOT, value)

internal fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""

internal fun parseCsvRow(row: String): List<String> {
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

internal fun gitHead(): String = runCatching {
    ProcessBuilder("git", "rev-parse", "HEAD").start().inputStream.bufferedReader().readText().trim()
}.getOrDefault("unknown")

internal fun benchmarkRevision(): String = System.getProperty("terrain.benchmark.revision")
    ?.takeIf { it.isNotBlank() } ?: gitHead()

/** One benchmark case: warmups, measured samples, fingerprints and repeat-equivalence checks. */
internal class BenchmarkCaseRunner(
    private val case: BenchmarkCase,
    private val prepared: Prepared,
    private val bounds: OwnedRegionBounds,
    private val evidence: BenchmarkEvidence,
    private val regionalConfig: RegionalTerrainConfig
) {
    private val modes = listOf("uncached", "shared-contracts")

    fun run() {
        val warmupResults = runWarmups()
        repeat(evidence.sampleCount) { sampleIndex -> runSample(sampleIndex) }
        requireEquivalent(
            evidence.resultByKey.getValue(case.name to "uncached"),
            evidence.resultByKey.getValue(case.name to "shared-contracts"), case.name
        )
    }

    private fun generate(precomputed: Boolean, metrics: RegionalGenerationMetrics? = null): RegionalTerrainResult {
        val mode = if (precomputed) "shared-contracts" else "uncached"
        evidence.generationInvocations[case.name to mode] = (evidence.generationInvocations[case.name to mode] ?: 0) + 1
        return RegionalTerrainGenerator.generate(
            RegionalTerrainGenerationRequest(
                prepared.world, bounds, Phase3A4bRuntimeBenchmark.REGION_SIZE_M, Phase3A4bRuntimeBenchmark.CELL_SIZE_M,
                prepared.graph, prepared.partition, prepared.inventory, regionalConfig,
                precomputedSpatialContracts = if (precomputed) prepared.spatial else null,
                precomputedGraphIdentity = if (precomputed) prepared.graphIdentity else null,
                metrics = metrics
            )
        )
    }

    private fun runWarmups(): MutableMap<String, RegionalTerrainResult> {
        val warmupResults = mutableMapOf<String, RegionalTerrainResult>()
        modes.forEach { mode -> runWarmupMode(mode, warmupResults) }
        return warmupResults
    }

    private fun runWarmupMode(mode: String, warmupResults: MutableMap<String, RegionalTerrainResult>) {
        repeat(Phase3A4bRuntimeBenchmark.WARMUPS) { warmupIndex ->
            val numerical = measure { generate(mode == "shared-contracts") }
            val value = numerical.first
            evidence.protocolRows += protocolRow(case, mode, "numerical-warmup", warmupIndex, numerical.second, "")
            val fingerprinted = measure {
                TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(value, case.seed, evidence.config, regionalConfig)
            }
            evidence.protocolRows += protocolRow(case, mode, "fingerprint-warmup", warmupIndex, fingerprinted.second,
                fingerprinted.first.sha256)
            val prior = warmupResults.putIfAbsent(mode, value)
            if (prior != null) requireEquivalent(prior, value, case.name)
        }
        val stabilizationStart = System.nanoTime()
        if (Phase3A4bRuntimeBenchmark.STABILIZATION_MILLIS > 0) Thread.sleep(Phase3A4bRuntimeBenchmark.STABILIZATION_MILLIS)
        evidence.protocolRows += listOf(case.name, case.seed, mode, "measurement-stabilization", 0,
            System.nanoTime() - stabilizationStart, -1, -1, -1, -1, processRssBytes(), "")
            .joinToString(",")
    }

    private fun runSample(sampleIndex: Int) {
        val orderedModes = if (sampleIndex % 2 == 0) modes else modes.reversed()
        orderedModes.forEach { mode -> runSampleMode(mode, sampleIndex) }
    }

    private fun runSampleMode(mode: String, sampleIndex: Int) {
        val precomputed = mode == "shared-contracts"
        var phaseSnapshot: Map<String, RegionalStageTiming> = emptyMap()
        val measured = measure {
            if (Phase3A4bRuntimeBenchmark.CAPTURE_STAGES) {
                val stageMetrics = RegionalGenerationMetrics()
                generate(precomputed, stageMetrics).also { phaseSnapshot = stageMetrics.snapshot() }
            } else {
                generate(precomputed)
            }
        }
        val value = measured.first
        validateLakeFree(value)
        evidence.profiles.getOrPut(case.name to mode) { mutableListOf() } += measured.second
        phaseSnapshot.forEach { (stage, timing) ->
            evidence.regionalStages.getOrPut(Triple(case.name, mode, stage)) { mutableListOf() } += timing.totalNanos
        }
        val fingerprint = TerrainHierarchyPhase3A2bReplay.regionalStateFingerprint(value, case.seed, evidence.config, regionalConfig)
        recordFieldHashes(mode, sampleIndex, fingerprint)
        val resultKey = case.name to mode
        val prior = evidence.resultByKey.putIfAbsent(resultKey, value)
        if (prior != null) requireEquivalent(prior, value, case.name)
        evidence.rows += (listOf(case.name, case.seed.toString(), csv(case.region.toString()), mode,
            value.status, sampleIndex.toString(), measured.second.nanos.toString(),
            measured.second.allocatedBytes.toString(), measured.second.heapUsedBytes.toString(),
            measured.second.gcCount.toString(), measured.second.gcMillis.toString(),
            measured.second.rssBytes.toString()) + measured.second.telemetryColumns() +
            listOf(fingerprint, csv(case.note))).joinToString(",")
    }

    private fun validateLakeFree(value: RegionalTerrainResult) {
        if (case.name != "qualified-lake-free") return
        require(value.refinedLakeFootprints.isEmpty() && value.lakeShorelines.isEmpty()) {
            "Lake-free benchmark region unexpectedly materialized lake geometry"
        }
    }

    private fun recordFieldHashes(mode: String, sampleIndex: Int, fingerprint: TerrainHierarchyPhase3A2bReplay.RegionalStateFingerprint) {
        fingerprint.components.toSortedMap().forEach { (component, hash) ->
            evidence.fieldHashRows += listOf(case.name, case.seed, csv(case.region.toString()), mode,
                sampleIndex.toString(), component, hash).joinToString(",")
        }
    }
}
