# Per-scenario decisions - line L

All six P0 pairs ran in three independent JVMs (forks 1-3, 10 measured samples
each). "Performance admitted" means the 5% repeatability gate passed for that
pair; it did not.

| Scenario | Mode | Numerical result | Status | Allocation gate | Wall/CPU gate | Decision |
|---|---|---|---|---|---|---|
| RG03 adaptive-routing | uncached | aggregate fingerprint `4ca5167d…` = historical C | PASS | PASS (0.07%) | FAIL (119.79% / 29.35%) | correctness qualified; performance NOT admitted |
| RG03 adaptive-routing | shared-contracts | aggregate fingerprint `4ca5167d…` = historical C | PASS | PASS (0.05%) | FAIL (75.91% / 15.38%) | correctness qualified; performance NOT admitted |
| RG04 lake-bearing-scoped-balance | uncached | aggregate fingerprint `164b3639…` = historical C | PASS | PASS (0.07%) | FAIL (78.65% / 11.70%) | correctness qualified; performance NOT admitted |
| RG04 lake-bearing-scoped-balance | shared-contracts | aggregate fingerprint `164b3639…` = historical C | PASS | PASS (0.06%) | FAIL (26.76% / 10.43%) | correctness qualified; performance NOT admitted |
| RG05 known-unsatisfied | uncached | aggregate fingerprint `f2d79e49…` = historical C; `UNSATISFIED_CONSTRAINTS` preserved in all 30 samples | UNSATISFIED_CONSTRAINTS (expected) | PASS (0.05%) | FAIL (27.77% / 12.66%) | expected outcome preserved; performance NOT admitted |
| RG05 known-unsatisfied | shared-contracts | aggregate fingerprint `f2d79e49…` = historical C; `UNSATISFIED_CONSTRAINTS` preserved in all 30 samples | UNSATISFIED_CONSTRAINTS (expected) | PASS (0.05%) | FAIL (147.09% / 48.38%) | expected outcome preserved; performance NOT admitted |

RG04's scoped balance does not imply geometric lake qualification; only the
existing lake criteria are preserved (the case status is `PASS` and the region
contains authoritative lake 46).

## Median-of-process-medians (descriptive only, not a baseline)

| Scenario | Mode | wall ms | thread CPU ms | allocated bytes |
|---|---|---:|---:|---:|
| RG03 adaptive-routing | uncached | 162.162 | 115.251 | 601018480 |
| RG03 adaptive-routing | shared-contracts | 136.577 | 104.103 | 588084600 |
| RG04 lake-bearing | uncached | 266.259 | 141.495 | 607085824 |
| RG04 lake-bearing | shared-contracts | 172.543 | 122.271 | 577305859 |
| RG05 known-unsatisfied | uncached | 321.112 | 227.318 | 583477128 |
| RG05 known-unsatisfied | shared-contracts | 318.743 | 192.995 | 514403355 |

These values must not be quoted as a performance baseline: the repeatability
gate failed for every timing metric.

## P1 scenarios

| Scenario | Status |
|---|---|
| Standard world generation (`qualified-lake-free`, seed 24301 / 175-cell world) | NOT_RUN - the host failed the timing gate for P0; a P1 timing series on the same host would add no admissible measurement |
| Spatial streaming (`:core:spatialStreamingBenchmark`) | NOT_RUN - same reason; the micro-benchmark has no repeatability gate of its own |
