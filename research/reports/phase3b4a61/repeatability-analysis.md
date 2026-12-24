# Repeatability analysis - line L (Phase 3B.4a.6.1)

Plan `phase3b4a61-L-local-baseline-v1`, SHA-256
`74406a0c34844a556a3d28fee4fa838a04b634ecb5297c545a7347b623da4bf8`, frozen
before the series. Three independent JVM forks, ten measured samples per
case/mode after ten numeric and ten fingerprint warm-ups plus 2000 ms
stabilization. All three forks are valid: 60/60 FULL-export rows each, distinct
PIDs (67387, 67741, 68242), zero truncation, and all 42 canonical field hashes
per fork are identical to each other and to the historical C evidence.

Gate formula (from `benchmarks/scripts/benchmark_protocol.py::repeatability_gate`,
recovered, not replaced): per-process median per case/mode/metric, then
`relative_spread = max / min - 1`, PASS iff `<= 0.05`. 18 combinations
(6 pairs x 3 metrics).

## Between-fork result (the decision)

| Pair | Metric | fork1 | fork2 | fork3 | Spread | Limit | Decision |
|---|---|---:|---:|---:|---:|---:|---|
| adaptive-routing/shared-contracts | wall_ms | 115.497 | 187.595 | 106.640 | 75.91% | 5% | FAIL |
| adaptive-routing/shared-contracts | thread_cpu_ms | 103.555 | 111.832 | 96.921 | 15.38% | 5% | FAIL |
| adaptive-routing/shared-contracts | allocated_bytes | 588184588 | 587879260 | 588189952 | 0.05% | 5% | PASS |
| adaptive-routing/uncached | wall_ms | 125.624 | 248.021 | 112.843 | 119.79% | 5% | FAIL |
| adaptive-routing/uncached | thread_cpu_ms | 110.945 | 132.427 | 102.382 | 29.35% | 5% | FAIL |
| adaptive-routing/uncached | allocated_bytes | 601151628 | 600746644 | 601157168 | 0.07% | 5% | PASS |
| known-unsatisfied/shared-contracts | wall_ms | 269.655 | 488.763 | 197.810 | 147.09% | 5% | FAIL |
| known-unsatisfied/shared-contracts | thread_cpu_ms | 182.939 | 236.595 | 159.452 | 48.38% | 5% | FAIL |
| known-unsatisfied/shared-contracts | allocated_bytes | 514520552 | 514244040 | 514445472 | 0.05% | 5% | PASS |
| known-unsatisfied/uncached | wall_ms | 346.670 | 345.348 | 271.317 | 27.77% | 5% | FAIL |
| known-unsatisfied/uncached | thread_cpu_ms | 238.350 | 232.044 | 211.560 | 12.66% | 5% | FAIL |
| known-unsatisfied/uncached | allocated_bytes | 583594312 | 583317800 | 583519272 | 0.05% | 5% | PASS |
| lake-bearing-scoped-balance/shared-contracts | wall_ms | 150.102 | 190.276 | 177.249 | 26.76% | 5% | FAIL |
| lake-bearing-scoped-balance/shared-contracts | thread_cpu_ms | 116.797 | 121.031 | 128.983 | 10.43% | 5% | FAIL |
| lake-bearing-scoped-balance/shared-contracts | allocated_bytes | 577255696 | 577157440 | 577504440 | 0.06% | 5% | PASS |
| lake-bearing-scoped-balance/uncached | wall_ms | 182.545 | 326.116 | 290.115 | 78.65% | 5% | FAIL |
| lake-bearing-scoped-balance/uncached | thread_cpu_ms | 134.325 | 140.115 | 150.045 | 11.70% | 5% | FAIL |
| lake-bearing-scoped-balance/uncached | allocated_bytes | 606985240 | 606936316 | 607335916 | 0.07% | 5% | PASS |

**Result: 6/18 PASS (all allocation metrics), 12/18 FAIL (all wall and
thread-CPU metrics). Overall gate FAIL.** The independent recomputation
(`scripts/independent_repeatability.py`, no import of the project decision
helper) reproduces every one of the 18 decisions exactly.

## Within-fork variability

Across the 18 fork/pair/metric groups with ten samples each:

| Metric | CV range |
|---|---|
| wall_ms | 12.13% - 87.76% (median 34.73%) |
| thread_cpu_ms | 4.65% - 46.01% (median 14.74%) |
| allocated_bytes | 0.01% - 0.08% (median 0.01%) |

Wall time is far noisier than CPU time, and allocation is effectively exact.
GC collection time also varied strongly between forks (max per sample up to
449 ms in fork3 versus 4-40 ms in fork1). RSS is `UNAVAILABLE` on macOS.

## Interpretation

- Established: the timing spread is not explained by the workload. Allocation
  (same code path, same generated output) is stable to <0.1%, and every field
  fingerprint is identical across all forks. The spread is in the measured
  wall/CPU intervals.
- Established environment facts: the host was running a VM, WindowServer,
  editors, a third-party `replatform_app` debug process (~288% CPU, not started
  by this task) and agent processes; load averages were 15-34 on 8 logical
  cores during the series and swap was nearly full (about 10 GiB used of 11 GiB).
  No CPU pinning is possible on macOS, and the JVM ran with
  `-XX:ActiveProcessorCount=6` on a shared 8-core host.
- Hypothesis (not established individually): CPU contention and frequency
  variation inflate wall time most; GC scheduling and memory pressure inflate
  thread CPU time; allocation medians are robust because they count bytes and
  do not depend on time.
- Not claimed: any speed-up or regression. No valid comparison exists.

## Proposed single change for the next controlled pilot (not applied)

Repeat the identical three forks during an idle window with no other owner
workload, keeping the plan, warm-ups (10), stabilization (2000 ms), JVM flags,
cases and analysis unchanged. Only then can the host be treated as repeatable;
a different machine or JVM remains non-comparable.

## Decision

`LOCAL_BASELINE = BLOCKED_REPEATABILITY`: 3/3 forks valid, 6/6 pairs present,
but 12/18 gate combinations fail. The experiment is complete and valid - it
faithfully shows that this host cannot produce a repeatable timing baseline.
