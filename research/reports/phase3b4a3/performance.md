# Performance and baseline

## Method

Source baseline: `4d9fd8e2131bf94c48ad0523258e91df1818ac82`; final source under test: working tree after Phase 3B.4a.3 changes. The repeatable runner is `core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3B4A3SpatialStreamingBenchmark.kt`, invoked with `./gradlew :core:spatialStreamingBenchmark -PbenchmarkRevision=<revision> --no-parallel --max-workers=1`.

Both runs used seed 24301, region (10,19), chunk (672,1248), one initialized provider with cache capacity 4, OpenJDK 21.0.6, macOS x86_64, 8 reported processors, 5 warmups and 31 samples. Per-operation repetition count was 1,000 for repeated queries/reconciliation; one operation per sample for chunk generation and end-to-end lifecycle. Fingerprints matched: `7f082c7efa4de8311f6b96884800824e8a75dde68874cc8ad6ab4c31273f4d9b`.

The provider's one-time initialization in this process measured world initialization 0.323s, conservative hydrology 6.386s and graph construction 0.376s. Initialization is reported for context and excluded from repeated samples. No multi-seed or broad hydrology benchmark was run.

## Median and allocation comparison

Times are median nanoseconds/op, followed by standard deviation in parentheses. Allocations are median bytes/op as reported by per-thread JVM allocation counters.

| Operation | Baseline | Phase 3B.4a.3 | Interpretation |
|---|---:|---:|---|
| Coordinate region lookup | 5.09 (1.18), 24 B | 4.93 (0.94), 24 B | Within noise. |
| Warm provider lookup | 184.96 (285.66), 229 B | 180.04 (122.65), 229 B | Within noise. |
| Elevation sample | 69.94 (33.17), 319 B | 77.13 (30.22), 319 B | ~10% slower median; dispersion is large relative to difference. |
| Chunk generation | 1,106,041 (1,036,600), 202,232 B | 1,143,959 (1,646,869), 211,968 B | ~3.4% slower median and ~4.8% more allocation; high dispersion. |
| Surface height + normal | 39.52 (32.67), 175 B | 21.45 (46.92), 143 B | Highly variable; no reliable speed claim. |
| Interest reconciliation | 20,506 (5,798), 21,067 B | 16,707 (3,683), 21,573 B | ~18.5% faster median; allocation ~2.4% higher. |
| Cache return including interest reconciliation | 16,625 (249,595), 2,592 B | 14,458 (174,509), 2,936 B | ~13% faster median; ~13% more allocation; high outliers and small measured path. |
| Manager construction + async request + completion polling/publication + close | 313,375 (966,855), 29,912 B | 395,708 (875,800), 72,232 B | ~26% slower median and ~141% more caller-thread allocation; large dispersion. This is a composite lifecycle measurement, not an isolated completion publisher measurement. Treat as a material residual performance risk. |

The first current run used eager construction of `snapshotIdentity` for every transient candidate and measured reconciliation at 30,158 ns / 40,245 B. Since typed identity and stable ID are only needed after dispatch, the implementation now constructs them at dispatch. The repeated current run improved reconciliation to 16,707 ns / 21,573 B while retaining identity equality. This was an evidence-driven hot-path correction.

## Limits

This is a focused single-context microbenchmark, not a workload campaign. The current and baseline processes were run sequentially; JIT, scheduler and host noise remain visible, especially for asynchronous completion and surface sampling. The harness directly measures coordinate lookup, provider hit, elevation sample, full chunk generation (which includes dependency, sampling, snapshot and fingerprint work), surface height/normal, interest reconciliation, cached return and composite async publication. It does not isolate dependency discovery, fingerprint generation, queue admission, cache eviction, surface-registry lookup, completion publication alone, RSS, or actual retained heap. Those remain unmeasured. No unsupported performance-parity claim is made; the composite streaming allocation/time increase is recorded as remaining debt for a follow-up focused profile.
