# Phase 3A.4b focused runtime baseline

Generated from source revision 1cda2f3; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=1; measured samples=5 per case and mode.
JVM: OpenJDK 64-Bit Server VM 21.0.6; architecture=x86_64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.

Export mode: SUMMARY; evidence bytes: 1012; evaluated rows: 56; violations: 10; persisted rows: 10; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 280.794 | 382.880 | 246.807 | 382.880 | 558501808 | 555882664 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 234.783 | 370.768 | 189.185 | 370.768 | 527097688 | 626786184 | PASS |
| spatial-transit (285101, 11,16) | uncached | 340.336 | 378.687 | 209.242 | 378.687 | 689437176 | 565835000 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 322.789 | 583.649 | 156.477 | 583.649 | 675788800 | 622458104 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 182.783 | 226.527 | 180.764 | 226.527 | 559070096 | 586527160 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 166.654 | 400.737 | 160.049 | 400.737 | 545421720 | 641053112 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 341.290 | 397.111 | 274.803 | 397.111 | 572489216 | 627400368 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 237.167 | 411.643 | 225.203 | 411.643 | 541190432 | 637181960 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 767.545 | 1090.307 | 687.000 | 1090.307 | 657754928 | 627904480 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 552.754 | 902.409 | 505.196 | 902.409 | 584922336 | 624342720 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 16.386% | 5.623% |
| spatial-transit | 5.156% | 1.980% |
| adaptive-routing | 8.824% | 2.441% |
| lake-bearing-scoped-balance | 30.509% | 5.467% |
| known-unsatisfied | 27.984% | 11.073% |

Cached region access median: 0.021 ms. Neighbor generation: 226.660 ms (2 unique requests, 5 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=8251.640 ms, regional_partition=367.079 ms, graph_and_source_inventory=272.299 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are adaptive_and_base_route_embedding=11.498 ms, base_drainage_and_conditioning=9.510 ms, runtime_validation=5.943 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 157.388 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
