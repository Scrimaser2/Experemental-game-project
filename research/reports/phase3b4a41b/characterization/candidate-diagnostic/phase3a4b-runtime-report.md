# Phase 3A.4b focused runtime baseline

Generated from source revision 2253879; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; warm-up=1; measured samples=5 per case and mode.
JVM: OpenJDK 64-Bit Server VM 21.0.6; architecture=x86_64; max heap=2147483648 bytes; OS=Mac OS X 26.3.1; processors=8.
P95 uses nearest-rank `ceil(p × n)`; with three samples P95 is the sample maximum. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS uses per-sample `ps` RSS when available.

Export mode: DIAGNOSTIC; evidence bytes: 3888; evaluated rows: 56; violations: 10; persisted rows: 55; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. `cached-provider` includes repeated cached access and an adjacent region request; its world/context initialization is reported separately.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| qualified-lake-free (24301, 10,19) | uncached | 278.870 | 345.440 | 249.989 | 345.440 | 598732872 | 519016688 | PASS |
| qualified-lake-free (24301, 10,19) | shared-contracts | 224.988 | 234.161 | 178.405 | 234.161 | 567321920 | 531990224 | PASS |
| spatial-transit (285101, 11,16) | uncached | 225.814 | 331.350 | 183.766 | 331.350 | 634581144 | 429385368 | PASS |
| spatial-transit (285101, 11,16) | shared-contracts | 197.251 | 319.229 | 159.332 | 319.229 | 589108080 | 460304288 | PASS |
| adaptive-routing (285101, 12,16) | uncached | 182.833 | 203.928 | 182.530 | 203.928 | 602046960 | 550468968 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 166.907 | 198.011 | 156.433 | 198.011 | 588703000 | 507365928 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 287.775 | 380.299 | 274.867 | 380.299 | 611467144 | 598639528 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 233.174 | 279.713 | 220.414 | 279.713 | 580173568 | 595437896 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 911.820 | 920.585 | 903.348 | 920.585 | 664045984 | 580132880 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 752.291 | 823.812 | 735.096 | 823.812 | 555916528 | 530715752 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| qualified-lake-free | 19.322% | 5.246% |
| spatial-transit | 12.649% | 7.166% |
| adaptive-routing | 8.711% | 2.216% |
| lake-bearing-scoped-balance | 18.974% | 5.118% |
| known-unsatisfied | 17.496% | 16.283% |

Cached region access median: 0.023 ms. Neighbor generation: 163.825 ms (2 unique requests, 5 hits, 2 misses, 0 evictions; dependency regions generated equals requested unique regions).

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=6846.137 ms, regional_partition=363.369 ms, graph_and_source_inventory=318.102 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are base_drainage_and_conditioning=8.455 ms, adaptive_and_base_route_embedding=6.977 ms, runtime_validation=5.188 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: qualified-lake-free=24301/10,19 (selected Stage C candidate; lake-free parent support), spatial-transit=285101/11,16 (selected original Stage C transit pair), adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 111.767 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
