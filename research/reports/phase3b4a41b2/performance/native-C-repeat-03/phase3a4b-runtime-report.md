# Phase 3A.4b focused runtime baseline

Generated from source revision 08661c4dc1f9e730826fab9a6a65d7560fe43e43; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=5; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 5420; evaluated rows: 71; violations: 20; persisted rows: 71; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 163.970 | 312.018 | 154.406 | 312.018 | 596171392 | 641618152 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 151.945 | 208.059 | 141.108 | 208.059 | 566487912 | 654224832 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 134.875 | 215.047 | 131.469 | 215.047 | 601208792 | 605346272 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 126.735 | 151.427 | 123.824 | 151.427 | 588223024 | 612828704 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 336.493 | 360.414 | 302.951 | 360.414 | 587191344 | 603077880 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 286.976 | 394.001 | 255.510 | 394.001 | 518117488 | 663270056 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 7.334% | 4.979% |
| adaptive-routing | 6.036% | 2.160% |
| known-unsatisfied | 14.716% | 11.763% |

Cached region access median: 0.014 ms. Neighbor generation: 138.368 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=3459.827 ms, regional_partition=165.968 ms, graph_and_source_inventory=122.671 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 87.293 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
