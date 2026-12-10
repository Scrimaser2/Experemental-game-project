# Phase 3A.4b focused runtime baseline

Generated from source revision 08661c4dc1f9e730826fab9a6a65d7560fe43e43; seed 175-cell canonical worlds; region 16 × 16 km; base 250 m; detail refinement parameters preserved; numerical/fingerprint warm-ups=10; stabilization=2000 ms; measured samples=10 per case and mode; isolated=false; stage metrics captured=true.
JVM: OpenJDK 64-Bit Server VM 23.0.2; architecture=amd64; max heap=2147483648 bytes; OS=Linux 6.12.117+deb13-cloud-amd64; processors=6.
P95 uses nearest-rank `ceil(p × n)`. Allocation bytes use the per-thread JVM counter. Peak heap is the maximum before/after live-heap sample, not the JVM's peak-heap counter. RSS is read from `/proc/self/status` on Linux and is unavailable where that interface is absent.
Runtime evidence records wall-clock timestamps, JVM uptime boundaries, generation-thread CPU time, process CPU time, JIT compilation-time delta, GC counters, and asynchronous GC notification events. GC collection-time counters are cumulative JVM observations and are not exact per-sample stop-the-world pause durations. Runtime and loaded-class identities are retained in `runtime-environment.properties`.

Export mode: SUMMARY; evidence bytes: 1824; evaluated rows: 60; violations: 20; persisted rows: 20; truncated rows: 0. SUMMARY stores bounded failures and compact aggregates; DIAGNOSTIC stores selected case keys plus failures; FULL requires `-Dterrain.research.fullBudgetBytes=<bytes>` and stores all timed rows. Validation and fingerprints run before export filtering.

The `uncached` path repeats spatial-contract projection and graph identity construction on every generation, matching the prior call path. `shared-contracts` reuses both immutable values within a prepared world context. Both paths use identical regional generation and have bitwise fingerprint equality. Cached-provider observation enabled=false; it is outside generation gates and may be disabled for isolated diagnostics.

## Timed generation summary

| Case | Mode | Median ms | P95 ms | Min ms | Max ms | Median allocation bytes | Peak sampled heap bytes | Status |
|---|---|---:|---:|---:|---:|---:|---:|---|
| adaptive-routing (285101, 12,16) | uncached | 161.145 | 179.203 | 156.977 | 179.203 | 586997368 | 529518712 | PASS |
| adaptive-routing (285101, 12,16) | shared-contracts | 154.181 | 187.873 | 151.163 | 187.873 | 574032248 | 546430872 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | uncached | 255.957 | 293.280 | 236.640 | 293.280 | 596351288 | 603623808 | PASS |
| lake-bearing-scoped-balance (24301, 9,14) | shared-contracts | 234.741 | 241.272 | 232.597 | 241.272 | 566621776 | 621549968 | PASS |
| known-unsatisfied (229668, 13,18) | uncached | 352.975 | 369.821 | 339.444 | 369.821 | 555059352 | 628006136 | UNSATISFIED_CONSTRAINTS |
| known-unsatisfied (229668, 13,18) | shared-contracts | 296.837 | 316.284 | 289.612 | 316.284 | 485985672 | 622709544 | UNSATISFIED_CONSTRAINTS |

## Reuse and cache comparison

| Case | Median reduction with shared contracts | Median allocation reduction |
|---|---:|---:|
| adaptive-routing | 4.321% | 2.209% |
| lake-bearing-scoped-balance | 8.289% | 4.985% |
| known-unsatisfied | 15.904% | 12.444% |

## Setup stages

`setup-stages.csv` contains separate cold timings for world initialization, conservative hydrology, graph and inventory construction, regional partitioning, spatial contract projection, graph identity, provider initialization, first regional generation, and neighboring region generation. Median setup timings across the three seeds identify the top three measured setup costs: conservative_hydrology=5096.866 ms, regional_partition=208.381 ms, graph_and_source_inventory=191.360 ms. `regional-generation-stages.csv` separately measures terrain sampling, contract lookup/projection, lake footprint and overlay work, routing, shoreline/bathymetry, water accounting, and runtime validation. The three largest measured regional stages are shoreline_geometry_and_bathymetry=25.530 ms, lake_overlay_generation=10.046 ms, base_drainage_and_conditioning=6.498 ms per generated region (median across the focused corpus). Historical 3A.4a totals use a different qualification scope and are not directly comparable.

## Interpretation and scope

`benchmark-summary.csv` carries timing, allocation, heap, GC, and RSS summaries. `runtime-evidence.csv.gz` is the mode-filtered streamed sample file; `research-export-summary.json` records persistence, truncation, and sampling policy. No full-world resolution benchmark, replay, per-cell export, map rendering, or broad seed campaign is performed.

Corpus: adaptive-routing=285101/12,16 (required seed 285101 adaptive-routing region), lake-bearing-scoped-balance=24301/9,14 (contains authoritative lake 46; scoped balance does not imply geometric qualification), known-unsatisfied=229668/13,18 (known Phase 3A.4a UNSATISFIED_CONSTRAINTS region; status is recorded without qualification changes).
Run duration: 115.385 s. Concurrent generation is serialized by the provider cache lock; asynchronous requests are accepted through a CompletableFuture boundary but no parallel generation is enabled.
