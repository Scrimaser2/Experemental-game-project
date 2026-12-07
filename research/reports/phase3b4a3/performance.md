# Performance and baseline

## Method

Source baseline: `4d9fd8e2131bf94c48ad0523258e91df1818ac82`; final source under test: working tree after Phase 3B.4a.3 changes. The repeatable runner is `core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3B4A3SpatialStreamingBenchmark.kt`, invoked with `./gradlew :core:spatialStreamingBenchmark -PbenchmarkRevision=<revision> --no-parallel --max-workers=1`.

Both runs used seed 24301, region (10,19), chunk (672,1248), one initialized provider with cache capacity 4, OpenJDK 21.0.6, macOS x86_64, 8 reported processors, 5 warmups and 31 samples. Per-operation repetition count was 1,000 for repeated queries/reconciliation; one operation per sample for chunk generation and end-to-end lifecycle. Fingerprints matched: `7f082c7efa4de8311f6b96884800824e8a75dde68874cc8ad6ab4c31273f4d9b`.

The provider's one-time initialization in the final process measured world initialization 0.390s, conservative hydrology 7.548s and graph construction 0.343s. Initialization is reported for context and excluded from repeated samples. No multi-seed or broad hydrology benchmark was run.

## Median and allocation comparison

Times are median nanoseconds/op, followed by standard deviation in parentheses. Allocations are median bytes/op as reported by per-thread JVM allocation counters.

| Operation | Baseline | Phase 3B.4a.3 | Interpretation |
|---|---:|---:|---|
| Coordinate region lookup | 5.09 (1.18), 24 B | 6.26 (1.33), 24 B | ~23% higher median; low dispersion but small absolute difference. Needs another paired run before attribution. |
| Warm provider lookup | 184.96 (285.66), 229 B | 193.58 (104.34), 229 B | ~5% higher median; baseline dispersion is much larger. |
| Elevation sample | 69.94 (33.17), 319 B | 82.47 (44.34), 319 B | ~18% higher median; high dispersion on both sides. |
| Chunk generation | 1,106,041 (1,036,600), 202,232 B | 1,494,333 (1,627,076), 211,968 B | ~35% higher median, ~4.8% more allocation; time dispersion exceeds the median difference. |
| Surface height + normal | 39.52 (32.67), 175 B | 103.62 (9.47), 175 B | Current run is slower; previous current run was much faster, indicating unstable/JIT-sensitive results. No parity claim. |
| Interest reconciliation | 20,506 (5,798), 21,067 B | 21,099 (5,105), 21,149 B | ~3% higher median and ~0.4% more allocation; effectively close at this sample size. |
| Cache return including interest reconciliation | 16,625 (249,595), 2,592 B | 17,334 (714,936), 2,864 B | ~4% higher median and ~10.5% more allocation; high outliers. |
| Manager construction + async request + completion polling/publication + close | 313,375 (966,855), 29,912 B | 1,368,833 (1,227,613), 68,272 B | ~4.4x median and ~128% more caller-thread allocation. This is a composite lifecycle measurement, not an isolated completion publisher measurement. Large dispersion and run-to-run variance prevent a stable time attribution; allocation increase remains a material residual risk. |

The first current run used eager construction of `snapshotIdentity` for every transient candidate and measured reconciliation at 30,158 ns / 40,245 B. Since typed identity and stable ID are only needed after dispatch, the implementation now constructs them at dispatch. Repeated current runs measured reconciliation between 16,707 and 21,099 ns and about 21 KB/op, versus baseline 20,506 ns and 21 KB/op. This removed most of the initial allocation/time increase while retaining identity equality.

## Limits

This is a focused single-context microbenchmark, not a workload campaign. The current and baseline processes were run sequentially; JIT, scheduler and host noise remain visible, especially for asynchronous completion, chunk generation and surface sampling. The harness directly measures coordinate lookup, provider hit, elevation sample, full chunk generation (which includes dependency, sampling, snapshot and fingerprint work), surface height/normal, interest reconciliation, cached return and composite async publication. It does not isolate dependency discovery, fingerprint generation, queue admission, cache eviction, surface-registry lookup, completion publication alone, RSS, or actual retained heap. Those remain unmeasured. No unsupported performance-parity claim is made; the composite streaming allocation/time increase and noisy core operation medians are recorded as remaining debt for a follow-up focused profile.
