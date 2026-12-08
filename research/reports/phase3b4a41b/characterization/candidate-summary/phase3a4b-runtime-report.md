# Phase 3A.4b focused runtime baseline

Generated from source revision 2253879; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=1; measured samples=5 per case and mode.
JVM: OpenJDK 64-Bit Server VM 21.0.6; architecture=x86_64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.

Export mode: SUMMARY; evidence bytes: 1015; evaluated rows: 56; violations: 10; persisted rows: 10; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 287.456 | 356.536 | 259.447 | 356.536 | 558393304 | 576064504 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 202.569 | 250.789 | 177.733 | 250.789 | 526842432 | 542215080 | PASS |
| spatial-transit (285101, 11,16) | uncached | 260.268 | 359.834 | 196.367 | 359.834 | 600833920 | 528191208 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 241.888 | 339.284 | 174.205 | 339.284 | 545707888 | 566323896 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 188.326 | 247.723 | 181.819 | 247.723 | 559049184 | 536154856 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 162.714 | 240.107 | 157.538 | 240.107 | 545318448 | 590680808 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 294.344 | 391.497 | 283.365 | 391.497 | 571423472 | 565035336 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 237.172 | 361.035 | 226.967 | 361.035 | 540057992 | 569373176 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 808.887 | 888.997 | 787.497 | 888.997 | 611811080 | 618551864 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 670.733 | 880.288 | 529.854 | 880.288 | 538806448 | 596639736 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 29.531% | 5.650% |
| spatial-transit | 7.062% | 9.175% |
| adaptive-routing | 13.600% | 2.456% |
| lake-bearing-scoped-balance | 19.424% | 5.489% |
| known-unsatisfied | 17.079% | 11.933% |

Cached region access median: 0.021 ms. Neighbor generation: 168.545 ms (2 unique requests, 5 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=6839.920 ms, regional_partition=417.959 ms, graph_and_source_inventory=300.819 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are base_drainage_and_conditioning=9.116 ms, adaptive_and_base_route_embedding=7.312 ms, runtime_validation=5.373 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 110.675 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
