# Phase 3B.2 Streaming Audit Resolution

Source baseline: `a94a59f4210a98d2d388fb6529a57d438dbd8162` (actual Phase 3B.1 implementation HEAD).

| Audit finding | Baseline evidence | Resolution / status |
|---|---|---|
| Provider cache stats can wait on generation | `ChunkStreamingManager.statistics()` called `generator.providerCacheStatistics()` while holding its coordinator monitor; provider statistics synchronized on the generation lock | Fixed: provider publishes immutable `RegionCacheStatistics` snapshots via `AtomicReference`; manager samples stats on the materializer worker after generation and exposes the last sample. Freshness is last completed worker sample; fields are internally consistent at publication. |
| ACTIVE survives REQUIRED → PREFETCH | Reconciliation only deactivated entries no longer in the union of allowed interest | Fixed: activation now follows whether any admitted consumer requires the key; prefetch residency is cached, and shared REQUIRED ownership preserves ACTIVE. |
| Deferred requests can stall | Requests beyond queue capacity were skipped and forgotten | Fixed: bounded deferred map is refilled on update and after completion/capacity release; no camera movement required. |
| Materialization profile isolation | Request/cache key contained profile; generator interface does not consume profile | Partially addressed: profile remains part of request/resource identity and cache key. The current generator has one baseline realization and does not provide profile-specific materialization. |
| Exact max-world-edge ownership | Center calculation used `floor(extent / chunkSize)` | Fixed: center ownership clamps to `ceil(extent/chunkSize)-1` in candidate and activation calculations. Canonical region ownership already used the closed-edge rule. |
| Worker shutdown | `close()` waited five seconds on caller and then called `shutdownNow()` | Fixed: `close()` initiates cancellation and returns without waiting; `awaitTermination` is an explicit off-render-thread observation. Noninterruptible generation can remain pending until its source operation returns. |
| Dynamic queue comparator | Aging depended on current time inside `PriorityQueue` comparator | Fixed: comparator is stable (required, consumer priority, enqueue time, stable key); aging no longer mutates ordering implicitly. |
| Runtime metric accuracy | `READY` was not populated; retained byte count mixed cache and active estimates; utilization is elapsed wall-clock ratio | Partially fixed/documented: provider telemetry is asynchronously sampled. Some existing counters remain estimates and utilization is not CPU utilization; see streaming architecture and acceptance matrix. |

Critical concurrency behavior requires target tests below to pass before being considered verified. Source changes alone are not runtime evidence.
