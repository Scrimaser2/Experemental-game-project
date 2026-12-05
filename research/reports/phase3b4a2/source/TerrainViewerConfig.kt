package com.dungeonMaster.lwjgl3

import com.dungeonMaster.spatial.WorldSpatialConfig

/** Immutable opt-in viewer settings composed at bootstrap. */
internal data class TerrainViewerConfig(
    val seed: Long = 24301L,
    val spatial: WorldSpatialConfig = WorldSpatialConfig.BASELINE,
    val providerMapSize: Int = 5_600,
    val sampleSpacingM: Int = 5,
    val maximumActiveChunks: Int = 81,
    val maximumQueuedRequests: Int = 96,
    val interestRadiusChunks: Int = 4,
    val mediumLodDistanceM: Double = 450.0,
    val farLodDistanceM: Double = 900.0,
    val uploadQueueCapacity: Int = 32,
    val gpuBudget: Int = 128,
    val gpuEstimatedBytes: Long = 64L * 1024 * 1024,
    val uploadsPerFrame: Int = 2,
    val uploadBudgetNanos: Long = 2_000_000L,
    val cpuQueueCapacity: Int = 63,
    val completionQueueCapacity: Int = 32,
    val cpuOutstandingBytes: Long = 64L * 1024 * 1024,
    val failureHistoryCapacity: Int = 256
) {
    init {
        require(providerMapSize > 0 && sampleSpacingM > 0 && maximumActiveChunks > 0 && maximumQueuedRequests > 0)
        require(interestRadiusChunks >= 0 && mediumLodDistanceM > 0.0 && farLodDistanceM > mediumLodDistanceM)
        require(uploadQueueCapacity > 0 && gpuBudget > 0 && gpuEstimatedBytes > 0L)
        require(uploadsPerFrame > 0 && uploadBudgetNanos > 0L && cpuQueueCapacity > 0 && completionQueueCapacity > 0 && cpuOutstandingBytes > 0L)
        require(failureHistoryCapacity > 0)
    }
}
