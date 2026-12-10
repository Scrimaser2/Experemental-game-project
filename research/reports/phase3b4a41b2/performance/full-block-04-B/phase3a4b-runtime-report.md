# Phase 3A.4b focused runtime baseline

Generated from source revision 225387939ac40d6a95321e5d8b4088a786a26f89; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 8337; evaluated rows: 111; violations: 20; persisted rows: 111; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 167.182 | 251.771 | 160.216 | 251.771 | 583333088 | 467012520 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 155.239 | 166.117 | 145.742 | 166.117 | 553608976 | 505277560 | PASS |
| spatial-transit (285101, 11,16) | uncached | 129.981 | 156.383 | 126.467 | 156.383 | 558057680 | 524113816 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 125.240 | 131.634 | 120.408 | 131.634 | 545179448 | 519894160 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 127.149 | 141.608 | 124.755 | 141.608 | 557808040 | 532578208 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 121.854 | 125.014 | 120.013 | 125.014 | 544929808 | 537800240 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 186.485 | 294.423 | 183.544 | 294.423 | 569818944 | 602979504 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 180.274 | 231.348 | 169.965 | 231.348 | 540281200 | 605105760 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 324.911 | 364.644 | 291.957 | 364.644 | 552979288 | 584713008 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 272.786 | 302.438 | 249.231 | 302.438 | 484277216 | 625709384 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 7.144% | 5.096% |
| spatial-transit | 3.648% | 2.308% |
| adaptive-routing | 4.165% | 2.309% |
| lake-bearing-scoped-balance | 3.330% | 5.184% |
| known-unsatisfied | 16.043% | 12.424% |

Cached region access median: 0.014 ms. Neighbor generation: 123.286 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=3284.258 ms, regional_partition=160.298 ms, graph_and_source_inventory=120.494 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 104.672 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
