# Streaming architecture

`ChunkStreamingManager` remains the serialization and lifecycle owner. It coordinates internal cohesive boundaries: `ChunkCandidateSelector` selects merged compatible consumer footprints; `ChunkInterestReconciler` updates one authoritative map of `ChunkStreamingEntry`; `RequestIdentityFactory` constructs source-aware request keys; `BoundedRequestScheduler` owns queue refill, aging and dispatch; `CompletionPublisher` validates runtime/session/epoch/content before lifecycle mutation; `SnapshotCachePolicy` owns LRU admission and byte accounting.

Worker inputs contain immutable request identity and chunk key. Workers generate snapshots and publish bounded completion records; lifecycle state changes happen under the manager lock. Close invalidates late work and `awaitTermination` reports actual worker termination. Queue, completion slot, cache and consumer count are bounded. Deferred candidates are reconsidered by scheduler progress without requiring another interest update.

Multiple `InterestSourceId`s merge compatible content requests. Required and prefetch semantics remain distinct. Profile and source revisions participate in request identity. Typed snapshot identity is constructed only at dispatch to avoid repeated allocation while candidate selection examines transient keys.

These are nested policy boundaries, not fully standalone injectable components: one manager remains owner of coupled mutable lifecycle state. Multi-consumer, full queue/completion saturation, starvation ageing, noninterruptible shutdown and telemetry lock stress are not completely covered by the final matrix.


## Materialization memory reservation

Before worker dispatch, the manager estimates request memory, makes room by evicting eligible inactive cache entries, and admits only when resident plus already reserved bytes plus the new reservation fit the configured budget. The reservation is keyed by the exact runtime request and released when its completion is consumed or submission fails. `reservedMaterializationBytes` exposes current pending ownership. The default estimator is a heuristic; callers may inject an estimator appropriate to their materializer. A generator that does not terminate retains its reservation until completion is consumed.
