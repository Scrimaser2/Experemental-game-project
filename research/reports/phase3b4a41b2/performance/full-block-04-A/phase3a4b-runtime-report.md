# Phase 3A.4b focused runtime baseline

Generated from source revision 1cda2f3f971046b155b29a137e386b7f55fd5db5; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 8314; evaluated rows: 111; violations: 20; persisted rows: 111; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 152.983 | 174.532 | 151.388 | 174.532 | 596698264 | 554945784 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 145.705 | 188.612 | 138.056 | 188.612 | 566968032 | 561654816 | PASS |
| spatial-transit (285101, 11,16) | uncached | 133.058 | 137.387 | 130.553 | 137.387 | 601707872 | 560063920 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 126.189 | 133.628 | 124.691 | 133.628 | 588742640 | 540640040 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 129.910 | 131.250 | 129.097 | 131.250 | 601464296 | 564476192 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 124.771 | 127.319 | 123.507 | 127.319 | 588499064 | 515179832 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 252.270 | 282.888 | 191.678 | 282.888 | 610665392 | 666998056 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 241.068 | 267.377 | 179.706 | 267.377 | 580935768 | 660303248 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 367.909 | 408.137 | 312.845 | 408.137 | 591143320 | 683425848 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 325.942 | 360.466 | 268.130 | 360.466 | 522069616 | 680183512 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 4.757% | 4.982% |
| spatial-transit | 5.163% | 2.155% |
| adaptive-routing | 3.956% | 2.156% |
| lake-bearing-scoped-balance | 4.440% | 4.868% |
| known-unsatisfied | 11.407% | 11.685% |

Cached region access median: 0.015 ms. Neighbor generation: 134.350 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=3140.517 ms, regional_partition=158.333 ms, graph_and_source_inventory=114.973 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 106.380 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
