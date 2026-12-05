package com.dungeonMaster.lwjgl3

import com.dungeonMaster.runtime.streaming.ChunkStreamingStatistics

internal object TerrainHudFormatter {
    fun worldLine(x: Double, z: Double, regionSize: Double, chunkX: Long, chunkZ: Long, groundM: Double?, groundLoaded: Boolean,
                  cameraY: Float, absolute: Boolean, cameraHeight: Double): String {
        val ground = groundM?.let { "%.1f".format(it) + if (groundLoaded) "m" else "m last valid/loading" } ?: "loading/restricted"
        val cameraMode = if (absolute) "absolute" else if (groundLoaded) "AGL ${cameraHeight.toInt()}m" else "terrain reference loading"
        return "Region (${kotlin.math.floor(x / regionSize).toInt()},${kotlin.math.floor(z / regionSize).toInt()}) · chunk ($chunkX,$chunkZ) · ground $ground · camera ${"%.1f".format(cameraY)}m ($cameraMode)"
    }

    fun frameLine(x: Double, z: Double, fps: Int, median: Float, p95: Float): String =
        "World (${x.toLong()}, ${z.toLong()}) m · FPS $fps · frame median ${"%.2f".format(median)} ms · P95 ${"%.2f".format(p95)} ms"

    fun streamingLine(view: ChunkStreamingStatistics?): String =
        "Geo active ${view?.activeChunks ?: 0} · prefetch candidates ${view?.prefetchCandidates ?: 0} · queue ${view?.queuedRequests ?: 0} · deferred ${view?.deferredCandidates ?: 0} · in-flight ${view?.inFlightTasks ?: 0}"

    fun queues(cpuQueue: Int, cpuCapacity: Int, completed: Int, completionCapacity: Int, uploads: Int, uploadCapacity: Int,
               resident: Int, gpuBudget: Int, reserved: Int, visible: Int, culled: Int, culling: Boolean): String =
        "CPU worker queue $cpuQueue/$cpuCapacity · completed $completed/$completionCapacity · GPU uploads $uploads/$uploadCapacity · resident $resident/$gpuBudget + reserved $reserved · visible $visible · culled $culled · culling ${if (culling) "on" else "off"}"

    fun gpu(near: Int, medium: Int, far: Int, residentBytes: Long, reservedBytes: Long,
            byteBudget: Long, failures: Int, deferred: Int, inadmissible: Int,
            creates: Long, disposals: Long, disposalFailure: String?): String =
        "LOD near $near · medium $medium · far $far · estimated GPU bytes resident ${residentBytes / 1024} KiB + reserved ${reservedBytes / 1024} KiB / ${byteBudget / 1024 / 1024} MiB · upload failures $failures · deferred $deferred · inadmissible $inadmissible · GPU create/dispose attempts $creates/$disposals${disposalFailure?.let { " · dispose failure $it" } ?: ""}"

    fun timing(view: ChunkStreamingStatistics?, meshWait: Double, meshBuild: Double, gpuWait: Double, gpuUpload: Double, firstVisibleMs: Double?): String =
        "Geo wait/gen ${"%.1f".format((view?.lastQueueWaitNanos ?: 0L) / 1e6)}/${"%.1f".format((view?.lastMaterializationNanos ?: 0L) / 1e6)} ms · mesh wait/build ${"%.2f".format(meshWait)}/${"%.2f".format(meshBuild)} ms · GPU wait/upload ${"%.2f".format(gpuWait)}/${"%.2f".format(gpuUpload)} ms · first visible ${firstVisible(firstVisibleMs)} ms"

    fun provider(view: ChunkStreamingStatistics?): String =
        "Provider L1 hits ${view?.l1ProviderCache?.hits ?: 0} · misses ${view?.l1ProviderCache?.misses ?: 0} · cached ${view?.l1ProviderCache?.currentEntries ?: 0}"

    fun firstVisible(value: Double?): String = value?.let { "%.0f".format(it) } ?: "pending"
}
