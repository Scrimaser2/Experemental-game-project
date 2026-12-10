# Phase 3A.4b focused runtime baseline

Generated from source revision 225387939ac40d6a95321e5d8b4088a786a26f89; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 8485; evaluated rows: 111; violations: 20; persisted rows: 111; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 224.651 | 440.611 | 192.644 | 440.611 | 555930640 | 599258608 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 248.968 | 834.420 | 166.254 | 834.420 | 526199256 | 624921272 | PASS |
| spatial-transit (285101, 11,16) | uncached | 147.298 | 229.415 | 130.996 | 229.415 | 558138704 | 637384136 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 144.272 | 176.158 | 127.816 | 176.158 | 545173528 | 636592536 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 150.215 | 261.138 | 132.197 | 261.138 | 557894872 | 642957368 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 153.131 | 198.060 | 126.434 | 198.060 | 544929696 | 651739256 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 218.160 | 426.719 | 197.825 | 426.719 | 569614368 | 637950672 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 221.079 | 370.895 | 175.074 | 370.895 | 539884800 | 644215256 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 484.490 | 575.252 | 350.417 | 575.252 | 554832232 | 685744960 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 404.288 | 562.586 | 326.356 | 562.586 | 485758656 | 727583480 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | -10.825% | 5.348% |
| spatial-transit | 2.054% | 2.323% |
| adaptive-routing | -1.941% | 2.324% |
| lake-bearing-scoped-balance | -1.338% | 5.219% |
| known-unsatisfied | 16.554% | 12.449% |

Cached region access median: 0.022 ms. Neighbor generation: 138.704 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=3138.511 ms, regional_partition=155.077 ms, graph_and_source_inventory=114.123 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 133.504 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
