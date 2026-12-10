# Phase 3A.4b focused runtime baseline

Generated from source revision 08661c4dc1f9e730826fab9a6a65d7560fe43e43; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 5474; evaluated rows: 71; violations: 20; persisted rows: 71; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 325.403 | 659.357 | 174.216 | 659.357 | 595913096 | 608505904 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 399.829 | 667.276 | 196.940 | 667.276 | 566181944 | 580764304 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 160.392 | 689.234 | 148.100 | 689.234 | 601057592 | 683460576 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 185.162 | 840.741 | 149.901 | 840.741 | 588092352 | 699534576 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 425.454 | 690.171 | 374.670 | 690.171 | 589502256 | 769599800 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 413.542 | 753.054 | 357.080 | 753.054 | 520428456 | 751293632 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | -22.872% | 4.989% |
| adaptive-routing | -15.443% | 2.157% |
| known-unsatisfied | 2.800% | 11.717% |

Cached region access median: 0.019 ms. Neighbor generation: 240.203 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=4283.366 ms, regional_partition=272.657 ms, graph_and_source_inventory=194.841 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 138.653 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
