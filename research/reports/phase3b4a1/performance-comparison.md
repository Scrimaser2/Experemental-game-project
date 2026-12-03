# Performance comparison

## Method

- Baseline source revision: `89e7e331c189f3093d921a32545540a62130be00` (clean tree before production edits).
- Post source revision: `82fca66c1e72f596e8a1d10b4e6b30cdecc9e198`.
- Same benchmark runner `:core:terrainPhase3A4bRuntimeBenchmark`, seeds/cases/config, OpenJDK 21.0.6 x86_64, 2 GiB max heap, 8 processors, 1 warm-up and 1 measured sample per case/mode. Each post run is a separate process/run. Baseline has n=1; two post runs give n=2 per case/mode. Run report includes OS and exact workload.
- Allocation is the JVM per-thread allocation counter. Sampled heap and RSS are coarse observations, not retained-object measurements.

## Paired region generation results

| Case | Mode | Baseline ms / alloc MB | Post run 1 ms | Post run 2 ms | Post median ms | Timing delta vs baseline | Post median alloc MB | Allocation delta vs baseline |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| qualified-lake-free | uncached | 545.985 / 565.21 | 713.680 | 432.715 | 573.197 | +5.0% | 581.65 | +2.9% |
| qualified-lake-free | shared-contracts | 253.444 / 533.41 | 442.497 | 311.617 | 377.057 | +48.8% | 547.16 | +2.6% |
| spatial-transit | uncached | 231.444 / 559.50 | 252.874 | 338.405 | 295.639 | +27.7% | 580.95 | +3.8% |
| spatial-transit | shared-contracts | 201.415 / 545.77 | 207.688 | 550.592 | 379.140 | +88.2% | 567.22 | +3.9% |
| adaptive-routing | uncached | 240.057 / 558.92 | 248.883 | 475.338 | 362.111 | +50.8% | 580.54 | +3.9% |
| adaptive-routing | shared-contracts | 182.766 / 545.27 | 296.446 | 420.137 | 358.292 | +96.0% | 566.78 | +3.9% |
| lake-bearing-scoped-balance | uncached | 352.065 / 571.45 | 343.609 | 1091.739 | 717.674 | +103.8% | 591.65 | +3.5% |
| lake-bearing-scoped-balance | shared-contracts | 268.566 / 539.94 | 268.429 | 405.543 | 336.986 | +25.5% | 560.29 | +3.8% |
| known-unsatisfied | uncached | 628.055 / 558.50 | 729.730 | 1038.844 | 884.287 | +40.8% | 613.23 | +9.8% |
| known-unsatisfied | shared-contracts | 416.744 / 487.73 | 614.822 | 1098.951 | 856.887 | +105.6% | 536.39 | +10.0% |
| adaptive-routing | cached-provider | 0.314 / 0.01 | 0.288 | 0.743 | 0.515 | +64.2% | 0.01 | +0.0% |
| neighbor-region | provider-generation | 185.933 / 539.60 | 212.642 | 250.601 | 231.621 | +24.6% | 586.34 | +8.7% |

## Setup-stage spot checks

Conservative hydrology is a setup stage and the clearest high-cost source of variance. Values below are per seed; post median is the median of two one-sample runs.

| Seed | Baseline s | Post run 1 s | Post run 2 s | Post median s | Change vs baseline |
|---:|---:|---:|---:|---:|---:|
| 24301 | 6.796 | 8.667 | 8.216 | 8.442 | +24.2% |
| 285101 | 0.216 | 0.783 | 0.345 | 0.564 | +160.9% |
| 229668 | 59.550 | 133.711 | 72.238 | 102.974 | +72.9% |

## Interpretation and limits

The paired output is mixed and unstable across the two post runs. The post hydrology timings range substantially between runs for seeds 285101 and 229668; regional timings also vary sharply, while allocated bytes are closer on most paired cases. With only one baseline sample and two post samples, P95/variability cannot be estimated reliably and the observed slowdowns cannot be attributed to the architecture edits. The measured `RegionalTerrainGenerator` and conservative hydrology kernels were not modified in this phase. The measured discrepancies remain an unresolved performance risk; repeat with at least 5 samples per case after controlling idle system/load and report robust dispersion before drawing a conclusion.

The runner reports bitwise equality between its `uncached` and `shared-contracts` paths within each run. That check validates this runner's two execution modes, not pre/post source equivalence. The two known-unsatisfied case results remain `UNSATISFIED_CONSTRAINTS`; no qualification state was changed.

No like-for-like baseline exists for mesh construction or isolated terrain sampling. The baseline runner does not measure renderer GPU upload, LOD churn, collision throughput, or retained-object graphs. No improvement claim is made for those paths.

Raw, ignored outputs are under `research/build/artifacts/phase3b4a1-{baseline,after-final,after-repeat}/`; the baseline and both post reports preserve sample status and environment.
