# Performance and baseline

## Method

Source baseline: `4d9fd8e2131bf94c48ad0523258e91df1818ac82`; final source under test: working tree after Phase 3B.4a.3 changes. The repeatable runner is `core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3B4A3SpatialStreamingBenchmark.kt`, invoked with `./gradlew :core:spatialStreamingBenchmark -PbenchmarkRevision=<revision> --no-parallel --max-workers=1`.

Both runs used seed 24301, region (10,19), chunk (672,1248), one initialized provider with cache capacity 4, OpenJDK 21.0.6, macOS x86_64, 8 reported processors, 5 warmups and 31 samples. Per-operation repetition count was 1,000 for repeated queries/reconciliation; one operation per sample for chunk generation and end-to-end lifecycle. Fingerprints matched: `7f082c7efa4de8311f6b96884800824e8a75dde68874cc8ad6ab4c31273f4d9b`.

The provider's one-time initialization in the final current process measured world initialization 0.316s, conservative hydrology 4.908s and graph construction 0.353s. Initialization is reported for context and excluded from repeated samples. No multi-seed or broad hydrology benchmark was run.

## Median and allocation comparison

Times are median nanoseconds/op, followed by standard deviation in parentheses. Allocations are median bytes/op as reported by per-thread JVM allocation counters.

| Operation | Baseline | Phase 3B.4a.3 | Interpretation |
|---|---:|---:|---|
| Coordinate region lookup | 4.93 (5.54), 24 B | 8.57 (1.26), 24 B | Current median is 3.6 ns higher; absolute cost remains below 9 ns. Repeat paired samples before attributing. |
| Warm provider lookup | 285.50 (288.56), 229 B | 179.92 (270.97), 229 B | Within the broad host/JIT dispersion. |
| Elevation sample | 75.03 (28.06), 319 B | 76.66 (22.43), 319 B | Within noise. |
| Chunk generation | 1,300,667 (1,383,082), 202,232 B | 1,236,209 (1,183,567), 211,968 B | Current median ~5% faster; allocations ~4.8% higher. Dispersion is high. |
| Surface height + normal (in-bounds, supported terrain) | 2,097 (627), 3,583 B | 1,871 (134), 3,775 B | Current median ~11% faster; allocations ~5.4% higher. Both are now measuring available terrain queries. |
| Interest reconciliation | 19,326 (9,196), 21,689 B | 19,858 (4,907), 21,917 B | Similar median and allocation volume. |
| Cache return including interest reconciliation | 14,333 (75,053), 2,592 B | 14,459 (300,917), 2,936 B | Similar median; allocations ~13% higher, with current outliers. |
| Completion publication (`update()` only, one result already queued) | 75,917 (138,635), 21,288 B | 29,625 (83,176), 1,344 B | Direct identity field matching avoids rebuilding nested IDs/hashing on publication: ~61% lower median and ~94% fewer caller-thread allocations. Both timings have high dispersion. |
| Manager construction + async request + paced completion polling/publication + close | 747,334 (604,107), 28,056 B | 616,875 (406,370), 29,872 B | Current median ~17% lower; allocations ~6.5% higher. Composite includes construction, worker startup and 100 μs paced polling. |

The first current run used eager construction of `snapshotIdentity` for every transient candidate and measured reconciliation at 30,158 ns / 40,245 B. Construction moved to dispatch. A later profile showed `CompletionPublisher` recreated nested identity values and a stable digest for every publication. Direct field matching preserves world/configuration/partition/chunk/schema and request content checks while reducing isolated publication allocation from about 21.3 KB/op on baseline to 1.3 KB/op. The E2E runner uses identical 100 μs paced polling on both revisions to avoid counting its busy-poll statistics allocations as workload.

## Limits

This is a focused single-context microbenchmark, not a workload campaign. The current and baseline processes were run sequentially; JIT, scheduler and host noise remain visible, especially for chunk generation, region lookup and async publication. Surface queries now use positions inside the real snapshot bounds and are asserted `AVAILABLE`; earlier surface timing figures measured immediate out-of-bounds returns and are invalid. The harness directly measures coordinate lookup, provider hit, elevation sample, full chunk generation (dependency, sampling, snapshot and fingerprint combined), in-bounds surface height/normal, interest reconciliation, cached return, isolated completion processing and composite async publication. It does not isolate dependency discovery, fingerprint generation, queue admission, cache eviction, surface-registry lookup, RSS or actual retained heap. Those remain unmeasured. E2E allocations/time are close to baseline under matched polling, and no unexplained large streaming publication regression remains in the isolated path.
