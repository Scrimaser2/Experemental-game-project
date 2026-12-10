# Phase 3A.4b focused runtime baseline

Generated from source revision 1cda2f3f971046b155b29a137e386b7f55fd5db5; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 8448; evaluated rows: 111; violations: 20; persisted rows: 111; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 263.641 | 977.148 | 225.091 | 977.148 | 556457896 | 587069528 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 214.656 | 696.537 | 167.219 | 696.537 | 526734880 | 579360896 | PASS |
| spatial-transit (285101, 11,16) | uncached | 143.663 | 323.447 | 135.917 | 323.447 | 558310456 | 687838688 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 142.584 | 187.849 | 127.969 | 187.849 | 545345224 | 662523184 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 171.701 | 374.013 | 142.880 | 374.013 | 558074384 | 673308432 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 173.767 | 409.958 | 140.705 | 409.958 | 545109152 | 695550976 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 211.547 | 670.071 | 200.571 | 670.071 | 569525896 | 714352264 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 192.277 | 1032.904 | 178.172 | 1032.904 | 539796272 | 712802544 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 312.187 | 316.633 | 305.140 | 316.633 | 556020112 | 738426072 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 266.200 | 274.107 | 265.262 | 274.107 | 486946320 | 706337944 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 18.580% | 5.341% |
| spatial-transit | 0.751% | 2.322% |
| adaptive-routing | -1.203% | 2.323% |
| lake-bearing-scoped-balance | 9.109% | 5.220% |
| known-unsatisfied | 14.731% | 12.423% |

Cached region access median: 0.015 ms. Neighbor generation: 126.369 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=5310.844 ms, graph_and_source_inventory=198.388 ms, regional_partition=177.175 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 137.533 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
