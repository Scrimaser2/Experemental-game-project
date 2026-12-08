# Streaming residual fixes

## Estimated ownership model

Admission now calculates unique estimated snapshot bytes from snapshots held by lifecycle entries, the inactive LRU cache, and completed-but-unpublished records, using object identity to avoid counting the same shared snapshot twice. Pending/running generation reservations are added separately. Completion publication atomically moves the estimate from reservation ownership to completion ownership while holding the lifecycle lock. Processing moves the completion to an entry snapshot under the same lock.

The `estimatedBytes` and `estimatedRequestBytes` values are estimates. The default request estimate is not proven to upper-bound temporary JVM allocation. This model does not bound actual JVM allocation, retained heap, or process RSS.

## Capacity results

- An estimate larger than the configured estimated budget fails as configuration-inadmissible.
- A request whose estimate cannot currently fit after eligible cache eviction remains deferred rather than FAILED.
- Deferred requests are reconsidered during scheduler progress; consumer removal also immediately reconciles and retries.
- Active/restricted snapshots participate in admission. Shared instances are deduplicated.

## Shutdown

Close rejects new work, clears queued/deferred requests, resident entry snapshots, LRU contents, and queued completions. A genuinely running task keeps its reservation until it terminates. A late worker checks the closed state before publication, drops its generated snapshot, and releases the reservation without requiring `update()`. A completed worker result already in the completion queue is cleared and its running marker is removed. `awaitTermination` reports actual executor termination. Close does not wait for generation.

## Snapshot publication

`ExperimentalChunkSnapshot` no longer retains the `ExperimentalChunkSnapshotData` construction record as an object property. It continues copying the published elevation arrays and exposes detached array getters.

## Evidence

`ChunkStreamingTest`: 23 tests, 0 failures; includes budget deferral/progress and late shutdown cleanup. `SpatialTerrainContractTest`: 10 tests, 0 failures. These are focused tests, not the complete repository suite. Estimator-to-allocation calibration is deferred.
