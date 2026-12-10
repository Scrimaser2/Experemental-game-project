# VPS routing benchmark analysis

- Release: `rpg-benchmark-phase3b4a41b3-20261210T114307Z-a3f319d17a11` (linux/amd64)
- Historical 3B.4a.4.1b.2 verdict: `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`
- Host qualification: `PASS`
- C-only repeatability: `FAIL`
- A/B/C comparison: `BLOCKED_REPEATABILITY`
- Performance verdict: `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY`
- Cross-revision fingerprints: `PASS`

## Evidence

Valid run manifests: 6; invalid attempts retained: 0.
Successful benchmark-process time: 12.12 minutes.
Unavailable telemetry is reported as unavailable and is never treated as zero.

## Telemetry limitations

- preflight-C-r1-p1-20261210T120330Z: unavailable fields cpu_stat, cpuset_cpus_effective.
- preflight-C-r1-p2-20261210T120330Z: unavailable fields cpuset_cpus_effective.
- preflight-C-r1-p3-20261210T120330Z: unavailable fields cpuset_cpus_effective.
- preflight-C-r2-p1-20261210T122353Z: unavailable fields cpuset_cpus_effective.
- preflight-C-r2-p2-20261210T122353Z: unavailable fields cpuset_cpus_effective.
- preflight-C-r2-p3-20261210T122353Z: unavailable fields cpuset_cpus_effective.

## Statistical contract

Independent units are JVM processes and matched order blocks. Ratios compare per-process medians. The 95% interval uses a 20,000-draw paired-block bootstrap with seed `0x341B2` and linear quantiles. Six blocks still provide a small sample; intervals are coarse. No macOS measurements are pooled with Linux results.

The historical performance verdict is retained above and is not changed by infrastructure preparation.
