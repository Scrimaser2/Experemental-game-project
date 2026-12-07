package com.dungeonMaster.lwjgl3

import com.dungeonMaster.rendering.terrain.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import kotlin.math.hypot

/** Owns desired CPU mesh requests, request generations, upload fairness and bounded retries for one viewer runtime. */
internal class TerrainMeshLifecycle<R : AutoCloseable>(
    private val config: TerrainViewerConfig,
    private val gpu: TerrainGpuResourceAccess<R>,
    private val surfaces: TerrainSurfaceRegistry,
    private val worldPosition: () -> WorldPosition
) {
    private val lodSelector = RenderLodSelector(config.mediumLodDistanceM, config.farLodDistanceM)
    private val previousLods = HashMap<ChunkKey, RenderLod>()
    private val requested = HashMap<ChunkKey, TerrainMeshRequestKey>()
    private val failures = LinkedHashMap<TerrainMeshRequestKey, Int>(16, .75f, true)
    private val permanentlyInadmissible = LinkedHashSet<TerrainMeshRequestKey>()
    private val deferredAdmission = HashSet<TerrainMeshRequestKey>()
    private val epochs = HashMap<ChunkKey, Long>()
    private var nextEpoch = 1L
    private val uploadQueue = FairTerrainUploadQueue<TerrainMeshBuildResult>(config.uploadQueueCapacity)
    private var scheduler: CpuTerrainMeshScheduler? = null
    private var desired: Set<TerrainMeshRequestKey> = emptySet()
    private val lodCounts = RenderLod.entries.associateWith { 0 }.toMutableMap()

    @Volatile var lastMeshBuildMs = 0.0
        private set
    @Volatile var lastMeshQueueWaitMs = 0.0
        private set
    var lastGpuQueueWaitMs = 0.0
        private set
    var lastUploadMs = 0.0
        private set
    var uploadOverruns = 0L
        private set
    var gpuCreates = 0L
        private set

    val requestedResources: Map<ChunkKey, TerrainMeshRequestKey> get() = requested.toMap()
    val desiredResources: Set<TerrainMeshRequestKey> get() = desired.toSet()
    val lodCountsView: Map<RenderLod, Int> get() = lodCounts.toMap()
    val uploadQueueSize: Int get() = uploadQueue.size
    val uploadFailureCount: Int get() = failures.values.sum()
    val deferredAdmissionCount: Int get() = deferredAdmission.size
    val permanentlyInadmissibleCount: Int get() = permanentlyInadmissible.size

    fun attachScheduler(value: CpuTerrainMeshScheduler) {
        if (scheduler === value) return
        val previous = scheduler
        if (previous == null) {
            scheduler = value
            return
        }
        previous?.cancelQueued { true }
        uploadQueue.removeIf { result ->
            previous?.release(result.key)
            true
        }
        requested.clear()
        desired = emptySet()
        epochs.clear()
        previousLods.clear()
        failures.clear()
        permanentlyInadmissible.clear()
        deferredAdmission.clear()
        surfaces.clear()
        gpu.snapshot().forEach { gpu.retire(it.key) }
        scheduler = value
    }

    fun update(
        snapshots: List<ExperimentalChunkSnapshot>,
        activeChunks: Set<ChunkKey>,
        surfaceConfig: TerrainSurfaceConfig,
        isVisible: (R) -> Boolean
    ) {
        requested.keys.retainAll(activeChunks)
        epochs.keys.retainAll(activeChunks)
        previousLods.keys.retainAll(activeChunks)
        val nextDesired = buildDesired(snapshots, surfaceConfig)
        desired = nextDesired
        deferredAdmission.retainAll(nextDesired)
        scheduler?.cancelQueued { key -> key.chunk !in activeChunks || requested[key.chunk] != key }
        collectCompletions()
        gpu.snapshot().forEach { view ->
            if (view.key !in nextDesired && !isVisible(view.resource)) gpu.retire(view.key)
        }
    }

    private fun buildDesired(snapshots: List<ExperimentalChunkSnapshot>, surfaceConfig: TerrainSurfaceConfig): Set<TerrainMeshRequestKey> {
        val position = worldPosition()
        val desiredKeys = HashSet<TerrainMeshRequestKey>()
        lodCounts.keys.forEach { lodCounts[it] = 0 }
        snapshots.sortedBy { snapshot ->
            val centerX = (snapshot.bounds.minX + snapshot.bounds.maxX) * .5
            val centerZ = (snapshot.bounds.minY + snapshot.bounds.maxY) * .5
            hypot(centerX - position.xMeters, centerZ - position.yMeters)
        }.forEach { snapshot ->
            val key = snapshot.identity.key
            val centerX = (snapshot.bounds.minX + snapshot.bounds.maxX) * .5
            val centerZ = (snapshot.bounds.minY + snapshot.bounds.maxY) * .5
            val distance = hypot(centerX - position.xMeters, centerZ - position.yMeters)
            val lod = lodSelector.select(distance, previousLods[key])
            previousLods[key] = lod
            lodCounts[lod] = lodCounts.getValue(lod) + 1
            val surface = surfaces[key] ?: return@forEach
            val request = TerrainMeshRequestKey(key, lod, meshFingerprint(snapshot, surface.contentRevision, surfaceConfig))
            desiredKeys += request
            if (requested[key] != request) epochs[key] = nextEpoch++
            requested[key] = request
            if (gpu.get(request) != null) deferredAdmission.remove(request)
            if (gpu.get(request) == null && request !in permanentlyInadmissible &&
                (failures[request] ?: 0) < MAX_UPLOAD_ATTEMPTS && uploadQueue.size < config.uploadQueueCapacity && scheduler?.isPending(request) != true) {
                scheduler?.submit(request, epochs.getValue(key), snapshot, surface)
            }
        }
        return desiredKeys
    }

    private fun collectCompletions() {
        while (uploadQueue.size < config.uploadQueueCapacity) {
            val result = scheduler?.pollCompleted() ?: break
            lastMeshQueueWaitMs = result.queueWaitNanos / 1_000_000.0
            lastMeshBuildMs = result.buildNanos / 1_000_000.0
            check(uploadQueue.offer(result)) { "CPU completion queue capacity changed while collecting" }
        }
        uploadQueue.removeIf { result ->
            val data = result.data
            val stale = data == null || epochs[data.identity.key] != result.epoch || requested[data.identity.key] != result.key
            if (stale) {
                deferredAdmission.remove(result.key)
                if (data == null && result.failure != null && epochs[result.key.chunk] == result.epoch)
                    recordFailure(result.key)
                scheduler?.release(result.key)
            }
            stale
        }
    }

    /** Attempts a bounded queue snapshot so a deferred head cannot block later admissible resources. */
    fun uploadFrame() {
        val start = System.nanoTime()
        var uploaded = 0
        var attempted = 0
        val candidateLimit = uploadQueue.size
        while (uploaded < config.uploadsPerFrame && attempted < candidateLimit && uploadQueue.size > 0 &&
            System.nanoTime() - start < config.uploadBudgetNanos) {
            val result = checkNotNull(uploadQueue.poll())
            attempted++
            if (upload(result)) uploaded++
        }
        lastUploadMs = (System.nanoTime() - start) / 1_000_000.0
        if (System.nanoTime() - start > config.uploadBudgetNanos) uploadOverruns++
    }

    private fun upload(result: TerrainMeshBuildResult): Boolean {
        val data = result.data ?: run { scheduler?.release(result.key); return false }
        val key = result.key
        if (epochs[data.identity.key] != result.epoch || requested[data.identity.key] != key) {
            scheduler?.release(key)
            return false
        }
        lastGpuQueueWaitMs = (System.nanoTime() - result.completedNanos) / 1_000_000.0
        val old = gpu.snapshot().firstOrNull { it.key.chunk == key.chunk && it.key != key }
        when (gpu.upload(key, data, old?.key) { candidate -> candidate !in desired }) {
            TerrainGpuAdmission.ADMITTED -> {
                deferredAdmission.remove(key)
                gpuCreates++
                scheduler?.release(key)
                return true
            }
            TerrainGpuAdmission.FAILED -> {
                deferredAdmission.remove(key)
                recordFailure(key)
                scheduler?.release(key)
                return true
            }
            TerrainGpuAdmission.PERMANENTLY_INADMISSIBLE -> {
                deferredAdmission.remove(key)
                markPermanentlyInadmissible(key)
                scheduler?.release(key)
            }
            TerrainGpuAdmission.INVALID_MESH_DATA, TerrainGpuAdmission.PERMANENT_RESOURCE_FAILURE -> {
                deferredAdmission.remove(key)
                markPermanentlyInadmissible(key)
                scheduler?.release(key)
            }
            TerrainGpuAdmission.INVALID_GRAPHICS_CONTEXT -> {
                deferredAdmission.remove(key)
                recordFailure(key)
                scheduler?.release(key)
            }
            TerrainGpuAdmission.DEFERRED -> {
                deferredAdmission += key
                uploadQueue.defer(result)
            }
        }
        return false
    }

    private fun meshFingerprint(snapshot: ExperimentalChunkSnapshot, surfaceRevision: String, config: TerrainSurfaceConfig): String =
        listOf(snapshot.identity.stableId, snapshot.contentRevision.fingerprint, surfaceRevision, config.toString(), "terrain-mesh-v1").joinToString("|")

    private fun recordFailure(key: TerrainMeshRequestKey) {
        failures[key] = (failures[key] ?: 0) + 1
        while (failures.size > config.failureHistoryCapacity) failures.remove(failures.keys.first())
    }

    private fun markPermanentlyInadmissible(key: TerrainMeshRequestKey) {
        permanentlyInadmissible.remove(key)
        permanentlyInadmissible.add(key)
        while (permanentlyInadmissible.size > config.failureHistoryCapacity) {
            permanentlyInadmissible.remove(permanentlyInadmissible.first())
        }
    }

    companion object { private const val MAX_UPLOAD_ATTEMPTS = 3 }
}
