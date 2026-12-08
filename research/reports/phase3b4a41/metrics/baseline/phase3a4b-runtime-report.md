# Phase 3A.4b focused runtime baseline

Generated from source revision b0183f0; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=1; measured samples=1 per case and mode.
JVM: OpenJDK 64-Bit Server VM 21.0.6; architecture=x86_64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.

Export mode: SUMMARY; evidence bytes: 282; evaluated rows: 12; violations: 2; persisted rows: 2; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 380.961 | 380.961 | 380.961 | 380.961 | 565129808 | 371852288 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 249.579 | 249.579 | 249.579 | 249.579 | 527106000 | 496300272 | PASS |
| spatial-transit (285101, 11,16) | uncached | 232.829 | 232.829 | 232.829 | 232.829 | 559403504 | 405351072 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 218.726 | 218.726 | 218.726 | 218.726 | 545803912 | 336541096 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 220.712 | 220.712 | 220.712 | 220.712 | 558881568 | 468565104 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 218.500 | 218.500 | 218.500 | 218.500 | 545150984 | 416279208 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 323.076 | 323.076 | 323.076 | 323.076 | 571945880 | 402800936 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 270.260 | 270.260 | 270.260 | 270.260 | 539675000 | 595390352 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 744.726 | 744.726 | 744.726 | 744.726 | 559760104 | 452362368 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 386.588 | 386.588 | 386.588 | 386.588 | 487084408 | 540967040 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 34.487% | 6.728% |
| spatial-transit | 6.057% | 2.431% |
| adaptive-routing | 1.002% | 2.457% |
| lake-bearing-scoped-balance | 16.348% | 5.642% |
| known-unsatisfied | 48.090% | 12.983% |

Cached region access median: 0.345 ms. Neighbor generation: 179.788 ms (2 unique requests, 1 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=5538.046 ms, regional_partition=337.169 ms, graph_and_source_inventory=282.087 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are base_drainage_and_conditioning=18.846 ms, adaptive_and_base_route_embedding=16.346 ms, runtime_validation=6.637 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 88.586 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
