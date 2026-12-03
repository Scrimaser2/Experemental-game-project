package com.dungeonMaster.spatial

data class RegionCacheStatistics(
    val requests: Long,
    val hits: Long,
    val misses: Long,
    val generations: Long,
    val evictions: Long,
    val currentEntries: Int,
    val capacity: Int,
    val dependencyRegionsGenerated: Long,
    val worldInitializationNanos: Long,
    val conservativeHydrologyNanos: Long,
    val graphConstructionNanos: Long,
    val partitionConstructionNanos: Long,
    val spatialContractConstructionNanos: Long,
    val graphIdentityNanos: Long
)
