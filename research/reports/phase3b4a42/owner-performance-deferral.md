# Owner-authorized performance deferral

## Historical phase verdicts preserved

| Phase | Preserved verdict |
|---|---|
| 3B.4a.4.1b | `PHASE_3B4A41B_REGIONAL_ROUTING_PARTIALLY_ACCEPTED` |
| 3B.4a.4.1b.1 | `PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED` |
| 3B.4a.4.1b.2 | `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE` |
| 3B.4a.4.1b.3 | `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY` |
| 3B.4a.4.1c | `PHASE_3B4A41C_REGIONAL_LAKE_ORCHESTRATION_PARTIALLY_ACCEPTED` |
| 3B.4a.4.1c.1 | `PHASE_3B4A41C1_REGIONAL_LAKE_CONTRACTS_CLOSED` |

## Explicit risk authorization

```text
Regional routing performance: BLOCKED_REPEATABILITY
Regional lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
```

The authorization allows architectural development to continue while deferring the unresolved historical qualification to Phase 3B.4a.6. It is not a pass, does not claim complete routing/lake performance acceptance and does not permit ignoring a newly demonstrated production regression. No new performance deferral was granted by this phase.

## Deferred historical investigation

Preserve the following unresolved evidence without restarting the campaign here:

- RG03 uncached JVM allocation regimes near 532 MiB, 573 MiB and 601 MiB.
- Repeatability failures on macOS and the Linux VPS and previously observed runtime timing variability.
- Incomplete original A/B/C qualification and unknown JIT/allocation mechanisms.
- Warm-up versus measurement instrumentation mismatch in the historical infrastructure.
- JVM PID/cgroup telemetry limitations and incomplete historical JIT logging.
- Regional lake performance remains `NOT_PROVEN`.

The Phase 3B.4a.6 campaign should use matched source revisions, harnesses, environments and per-case execution modes; preserve complete raw exports; keep diagnostic instrumentation separate from primary measurements; and report inconclusive results as inconclusive. This phase ran only the benchmark infrastructure unit suite, 26/26, not the performance campaign.
