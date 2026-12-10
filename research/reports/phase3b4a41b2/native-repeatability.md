# Native C repeatability and completed comparison

## Stage 1 repeatability

Stage 1 completed three independent C processes using Corretto 23 ARM64, ten warmups, and ten measured samples for each case/mode. Each process produced 60 generation samples and passed runtime, source identity, fingerprint and sample-count validation. All samples and manifests remain under `performance/native-C-repeat-pipeline3-01/` through `-03/`.

| Case | Mode | Wall max/min | Thread CPU max/min | Allocation max/min |
|---|---|---:|---:|---:|
| RG03 adaptive-routing | uncached | 1.854 | 1.173 | 1.000214 |
| RG03 adaptive-routing | shared-contracts | 1.983 | 1.178 | 1.000220 |
| RG05 known-unsatisfied | uncached | 2.485 | 1.686 | 1.000006 |
| RG05 known-unsatisfied | shared-contracts | 2.507 | 2.055 | 1.000214 |
| RG01 qualified-lake-free | uncached | 1.643 | 1.184 | 1.001521 |
| RG01 qualified-lake-free | shared-contracts | 1.606 | 1.196 | 1.001633 |

Allocation is highly repeatable, while wall and generation-thread CPU times are not. Stage 1 therefore failed the predeclared 5% time-stability signal.

## JIT and host activity

JIT compilation-time deltas above 25 ms occurred in 27/60, 27/60 and 18/60 measured samples in the three pipeline-3 processes; maxima were 4,257 ms, 4,024 ms and 3,623 ms. The compilation counter can aggregate compiler threads and is not an elapsed-time component. A second JFR diagnostic recorded 27 compilation events within its 24-second profile, including generation methods and `hashResult`; compilation activity remained observable after the revised warm-up.

Host snapshots during repeatability and comparative processes recorded high activity from the Android emulator, a virtual machine, Yandex renderer, and other system/app processes. One later snapshot reported the emulator at 492.9% CPU, with benchmark JVM at 82.2%, alongside virtualization and Codex activity. These observations are evidence of competition, not a complete explanation of thread-CPU spread. No processes were stopped and benchmark JVMs did not overlap.

## Stages 2 and 3

Despite Stage 1 variability, the predeclared six priority blocks and three full-corpus blocks were completed under the fixed protocol. The comparisons are useful paired evidence, but do not erase the repeatability limitation: nine median ratios exceeded 1.05, and six primary C/A bootstrap upper bounds reached or exceeded 1.10. Exact per-block ratios and intervals are in `performance-comparison.md` and `performance/native-comparison-summary.csv`.

All measured source hashes match across A/B/C for 4,620 comparison rows. No outcome-based sample exclusion was used. The result remains inconclusive rather than accepted or regression-confirmed.
