# Phase 3A.4b focused runtime baseline

Generated from source revision 225387939ac40d6a95321e5d8b4088a786a26f89; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 8181; evaluated rows: 111; violations: 20; persisted rows: 111; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 152.611 | 155.712 | 149.817 | 155.712 | 595903960 | 557847288 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 139.308 | 161.930 | 135.452 | 161.930 | 566172576 | 557818376 | PASS |
| spatial-transit (285101, 11,16) | uncached | 130.905 | 136.256 | 128.550 | 136.256 | 601284664 | 555370472 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 124.540 | 136.791 | 122.913 | 136.791 | 588319464 | 525513976 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 129.881 | 131.815 | 126.966 | 131.815 | 601040096 | 535026344 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 123.929 | 183.429 | 123.100 | 183.429 | 588074896 | 552295048 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 241.534 | 245.435 | 233.922 | 245.435 | 609600888 | 618405560 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 227.518 | 243.821 | 224.638 | 243.821 | 579871296 | 616253200 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 294.567 | 303.400 | 291.514 | 303.400 | 589694448 | 617069672 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 253.423 | 259.938 | 250.345 | 259.938 | 520620688 | 594383696 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 8.716% | 4.989% |
| spatial-transit | 4.862% | 2.156% |
| adaptive-routing | 4.583% | 2.157% |
| lake-bearing-scoped-balance | 5.803% | 4.877% |
| known-unsatisfied | 13.968% | 11.713% |

Cached region access median: 0.012 ms. Neighbor generation: 123.624 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=3196.898 ms, regional_partition=152.956 ms, graph_and_source_inventory=113.085 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 102.953 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
