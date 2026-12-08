# Phase 3A.4b focused runtime baseline

Generated from source revision 1cda2f3; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=1; measured samples=5 per case and mode.
JVM: OpenJDK 64-Bit Server VM 21.0.6; architecture=x86_64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.

Export mode: DIAGNOSTIC; evidence bytes: 3851; evaluated rows: 56; violations: 10; persisted rows: 55; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 278.519 | 457.078 | 243.910 | 457.078 | 625144888 | 382237144 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 230.182 | 254.444 | 205.350 | 254.444 | 593779152 | 384302104 | PASS |
| spatial-transit (285101, 11,16) | uncached | 197.323 | 346.651 | 186.886 | 346.651 | 602781064 | 422358904 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 183.576 | 327.475 | 168.590 | 327.475 | 588966520 | 424310312 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 195.947 | 212.947 | 186.232 | 212.947 | 602245240 | 466067752 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 172.707 | 234.558 | 166.848 | 234.558 | 588567216 | 454231104 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 287.117 | 356.126 | 278.649 | 356.126 | 611945712 | 529075136 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 231.908 | 249.761 | 227.149 | 249.761 | 580582008 | 535037776 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 676.713 | 778.506 | 672.758 | 778.506 | 595332488 | 466566864 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 510.089 | 527.106 | 509.438 | 527.106 | 522327768 | 383876496 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 17.355% | 5.017% |
| spatial-transit | 6.967% | 2.292% |
| adaptive-routing | 11.861% | 2.271% |
| lake-bearing-scoped-balance | 19.229% | 5.125% |
| known-unsatisfied | 24.623% | 12.263% |

Cached region access median: 0.023 ms. Neighbor generation: 171.473 ms (2 unique requests, 5 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=6080.139 ms, regional_partition=377.320 ms, graph_and_source_inventory=302.944 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are base_drainage_and_conditioning=9.586 ms, adaptive_and_base_route_embedding=9.386 ms, runtime_validation=6.107 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 103.102 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
