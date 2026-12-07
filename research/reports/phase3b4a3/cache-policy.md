# Snapshot cache policy

Cache keys are content-aware `MaterializationRequestKey`s with world/configuration, authoritative source revision, partition/chunk, sampling/refinement identity and profile. `SnapshotCachePolicy` owns LRU insert, count/estimated-byte admission, activation eviction and estimated retained bytes. Required residency is managed by lifecycle reconciliation, not the cache. Eviction/regeneration fingerprint equality and byte admission are tested. JVM heap/RSS is not inferred from estimated snapshot bytes; exhaustive multi-world/profile/restricted cache matrix remains partial.
