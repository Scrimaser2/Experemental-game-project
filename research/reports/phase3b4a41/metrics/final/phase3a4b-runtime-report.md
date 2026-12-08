# Phase 3A.4b focused runtime baseline

Candidate source is commit b0183f0247eba6f4d79bfb5b78b6c65695070eae plus the uncommitted source payload inventoried in the phase3b4a41 manifest. The benchmark runner records the checked-out HEAD only; it does not fingerprint dirty files. Seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=1; measured samples=1 per case and mode.
JVM: OpenJDK 64-Bit Server VM 21.0.6; architecture=x86_64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.

Export mode: FULL; evidence bytes: 2480; evaluated rows: 12; violations: 2; persisted rows: 12; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 369.593 | 369.593 | 369.593 | 369.593 | 559680584 | 239941984 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 284.977 | 284.977 | 284.977 | 284.977 | 527274832 | 268777824 | PASS |
| spatial-transit (285101, 11,16) | uncached | 241.682 | 241.682 | 241.682 | 241.682 | 559639488 | 233952712 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 203.051 | 203.051 | 203.051 | 203.051 | 545712984 | 231701136 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 243.575 | 243.575 | 243.575 | 243.575 | 559080272 | 363106168 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 177.602 | 177.602 | 177.602 | 177.602 | 545433848 | 412460272 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 367.070 | 367.070 | 367.070 | 367.070 | 572151320 | 364181200 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 296.527 | 296.527 | 296.527 | 296.527 | 540846432 | 412415696 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 803.905 | 803.905 | 803.905 | 803.905 | 560192816 | 420885608 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 392.422 | 392.422 | 392.422 | 392.422 | 487358088 | 362259456 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 22.894% | 5.790% |
| spatial-transit | 15.984% | 2.488% |
| adaptive-routing | 27.085% | 2.441% |
| lake-bearing-scoped-balance | 19.218% | 5.471% |
| known-unsatisfied | 51.186% | 13.002% |

Cached region access median: 0.180 ms. Neighbor generation: 199.881 ms (2 unique requests, 1 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=7323.476 ms, regional_partition=381.492 ms, graph_and_source_inventory=273.676 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are adaptive_and_base_route_embedding=17.407 ms, base_drainage_and_conditioning=12.809 ms, runtime_validation=7.512 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 89.034 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
