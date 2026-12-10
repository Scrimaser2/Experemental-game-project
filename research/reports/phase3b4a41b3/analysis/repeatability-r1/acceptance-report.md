# VPS routing benchmark analysis

- Release: `rpg-benchmark-phase3b4a41b3-20261210T110435Z-7c4495d39d83` (linux/amd64)
- Historical 3B.4a.4.1b.2 verdict: `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`
- Host qualification: `PASS`
- C-only repeatability: `INCOMPLETE`
- A/B/C comparison: `NOT_RUN`
- Performance verdict: `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`
- Cross-revision fingerprints: `FAIL_OR_INCOMPLETE`

## Evidence

Valid run manifests: 0; invalid attempts retained: 3.
Successful benchmark-process time: 0.00 minutes.
Unavailable telemetry is reported as unavailable and is never treated as zero.

## Telemetry limitations

- preflight-C-r1-p1-20261210T111340Z: unavailable fields cpuset_cpus_effective.
- preflight-C-r1-p2-20261210T111340Z: unavailable fields cpuset_cpus_effective.
- preflight-C-r1-p3-20261210T111340Z: unavailable fields cpuset_cpus_effective.

## Invalid attempts retained

- preflight-C-r1-p1-20261210T111340Z: runtime identity mismatch os.arch: 'amd64' != 'x86_64'; sample validation failed: benchmark output contains a non-PASS generation sample; sample count coverage does not match protocol: {('adaptive-routing', 'uncached'): 0, ('adaptive-routing', 'shared-contracts'): 0, ('lake-bearing-scoped-balance', 'uncached'): 0, ('lake-bearing-scoped-balance', 'shared-contracts'): 0, ('known-unsatisfied', 'uncached'): 0, ('known-unsatisfied', 'shared-contracts'): 0}; field-hash coverage does not exactly match runtime samples
- preflight-C-r1-p2-20261210T111340Z: runtime identity mismatch os.arch: 'amd64' != 'x86_64'; sample validation failed: benchmark output contains a non-PASS generation sample; sample count coverage does not match protocol: {('adaptive-routing', 'uncached'): 0, ('adaptive-routing', 'shared-contracts'): 0, ('lake-bearing-scoped-balance', 'uncached'): 0, ('lake-bearing-scoped-balance', 'shared-contracts'): 0, ('known-unsatisfied', 'uncached'): 0, ('known-unsatisfied', 'shared-contracts'): 0}; field-hash coverage does not exactly match runtime samples
- preflight-C-r1-p3-20261210T111340Z: runtime identity mismatch os.arch: 'amd64' != 'x86_64'; sample validation failed: benchmark output contains a non-PASS generation sample; sample count coverage does not match protocol: {('adaptive-routing', 'uncached'): 0, ('adaptive-routing', 'shared-contracts'): 0, ('lake-bearing-scoped-balance', 'uncached'): 0, ('lake-bearing-scoped-balance', 'shared-contracts'): 0, ('known-unsatisfied', 'uncached'): 0, ('known-unsatisfied', 'shared-contracts'): 0}; field-hash coverage does not exactly match runtime samples

## Statistical contract

Independent units are JVM processes and matched order blocks. Ratios compare per-process medians. The 95% interval uses a 20,000-draw paired-block bootstrap with seed `0x341B2` and linear quantiles. Six blocks still provide a small sample; intervals are coarse. No macOS measurements are pooled with Linux results.

The historical performance verdict is retained above and is not changed by infrastructure preparation.
