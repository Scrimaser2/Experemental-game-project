# Phase 3A.4b focused runtime baseline

Generated from source revision 08661c4dc1f9e730826fab9a6a65d7560fe43e43; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=10; measured samples=10 per case and mode; stage metrics captured=false.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=aarch64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: FULL; evidence bytes: 8164; evaluated rows: 111; violations: 20; persisted rows: 111; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 162.115 | 190.661 | 155.682 | 190.661 | 582458336 | 566926432 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 147.808 | 168.089 | 144.420 | 168.089 | 552926176 | 527758272 | PASS |
| spatial-transit (285101, 11,16) | uncached | 130.480 | 151.361 | 127.838 | 151.361 | 558044864 | 564907080 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 126.238 | 136.955 | 123.305 | 136.955 | 545172216 | 543954136 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 130.165 | 142.635 | 128.498 | 142.635 | 557801352 | 561364504 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 126.282 | 133.148 | 123.311 | 133.148 | 544928704 | 557721784 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 244.467 | 300.523 | 235.534 | 300.523 | 569417192 | 629508816 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 233.098 | 248.700 | 222.786 | 248.700 | 539885032 | 608587864 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 305.708 | 480.575 | 296.703 | 480.575 | 554513680 | 618844840 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 262.130 | 445.980 | 258.108 | 445.980 | 485765736 | 583193256 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 8.825% | 5.070% |
| spatial-transit | 3.251% | 2.307% |
| adaptive-routing | 2.983% | 2.308% |
| lake-bearing-scoped-balance | 4.650% | 5.186% |
| known-unsatisfied | 14.255% | 12.398% |

Cached region access median: 0.013 ms. Neighbor generation: 124.767 ms (2 unique requests, 10 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=3508.688 ms, regional_partition=160.793 ms, graph_and_source_inventory=160.674 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are  per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 111.764 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
