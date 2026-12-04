package com.dungeonMaster.lwjgl3

import com.badlogic.gdx.graphics.Camera
import com.dungeonMaster.rendering.terrain.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.terrain.TerrainSurfaceConfig
import java.util.ArrayDeque
import kotlin.math.hypot

/** Owns desired CPU mesh requests, request generations, upload fairness and bounded retries for one viewer runtime. */
internal class TerrainMeshLifecycle(
    private val config: TerrainViewerConfig,
    private val gpu: TerrainGpuResourceManager<GpuTerrain>,
    private val surfaces: TerrainSurfaceRegistry,
    private val worldPosition: () -> WorldPosition
) {
    private val lodSelector = RenderLodSelector(config.mediumLodDistanceM, config.farLodDistanceM)
    private val previousLods = HashMap<ChunkKey, RenderLod>()
    private val requested = HashMap<ChunkKey, TerrainMeshRequestKey>()
    private val failures = HashMap<TerrainMeshRequestKey, Int>()
    private val permanentlyInadmissible = HashSet<TerrainMeshRequestKey>()
    private val epochs = HashMap<ChunkKey, Long>()
    private var nextEpoch = 1L
    private val uploadQueue = ArrayDeque<TerrainMeshBuildResult>(config.uploadQueueCapacity)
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

    val requestedResources: Map<ChunkKey, TerrainMeshRequestKey> get() = requested
    val desiredResources: Set<TerrainMeshRequestKey> get() = desired
    val lodCountsView: Map<RenderLod, Int> get() = lodCounts
    val uploadQueueSize: Int get() = uploadQueue.size
    val uploadFailureCount: Int get() = failures.values.sum()

    fun attachScheduler(value: CpuTerrainMeshScheduler) { scheduler = value }

    fun update(
        snapshots: List<ExperimentalChunkSnapshot>,
        activeChunks: Set<ChunkKey>,
        surfaceConfig: TerrainSurfaceConfig,
        camera: Camera,
        resourceBounds: (GpuTerrain) -> com.badlogic.gdx.math.collision.BoundingBox
    ) {
        requested.keys.retainAll(activeChunks)
        epochs.keys.retainAll(activeChunks)
        previousLods.keys.retainAll(activeChunks)
        val nextDesired = buildDesired(snapshots, surfaceConfig)
        desired = nextDesired
        failures.keys.retainAll(nextDesired)
        permanentlyInadmissible.retainAll(nextDesired)
        scheduler?.cancelQueued { key -> key.chunk !in activeChunks || requested[key.chunk] != key }
        collectCompletions()
        gpu.snapshot().forEach { view ->
            if (view.key !in nextDesired && !camera.frustum.boundsInFrustum(resourceBounds(view.resource))) gpu.retire(view.key)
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
            uploadQueue.addLast(result)
        }
        uploadQueue.removeIf { result ->
            val data = result.data
            val stale = data == null || epochs[data.identity.key] != result.epoch || requested[data.identity.key] != result.key
            if (stale) {
                if (data == null && result.failure != null && epochs[result.key.chunk] == result.epoch)
                    failures[result.key] = (failures[result.key] ?: 0) + 1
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
        while (uploaded < config.uploadsPerFrame && attempted < candidateLimit && uploadQueue.isNotEmpty() &&
            System.nanoTime() - start < config.uploadBudgetNanos) {
            val result = uploadQueue.removeFirst()
            attempted++
            if (upload(result)) uploaded++
        }
        lastUploadMs = (System.nanoTime() - start) / 1_000_000.0
        if (lastUploadMs > 2.0) uploadOverruns++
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
                gpuCreates++
                scheduler?.release(key)
                return true
            }
            TerrainGpuAdmission.FAILED -> {
                failures[key] = (failures[key] ?: 0) + 1
                scheduler?.release(key)
                return true
            }
            TerrainGpuAdmission.PERMANENTLY_INADMISSIBLE -> {
                permanentlyInadmissible += key
                scheduler?.release(key)
            }
            TerrainGpuAdmission.DEFERRED -> uploadQueue.addLast(result)
        }
        return false
    }

    private fun meshFingerprint(snapshot: ExperimentalChunkSnapshot, surfaceRevision: String, config: TerrainSurfaceConfig): String =
        listOf(snapshot.identity.stableId, snapshot.contentRevision.fingerprint, surfaceRevision, config.toString(), "terrain-mesh-v1").joinToString("|")

    companion object { private const val MAX_UPLOAD_ATTEMPTS = 3 }
}
