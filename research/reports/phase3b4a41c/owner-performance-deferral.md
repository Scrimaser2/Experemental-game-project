# Owner-approved regional routing performance deferral

The project owner authorized architectural work in this phase while deferring the unresolved historical regional routing performance qualification to **Phase 3B.4a.6 — Allocation and Performance Profiling**. This is a risk deferral, not a passed performance gate.

Preserve these historical verdicts verbatim:

- `PHASE_3B4A41B_REGIONAL_ROUTING_PARTIALLY_ACCEPTED`
- `PHASE_3B4A41B1_REGIONAL_ROUTING_ACCEPTANCE_PARTIALLY_CLOSED`
- `PHASE_3B4A41B2_REGIONAL_ROUTING_PERFORMANCE_INCONCLUSIVE`
- `PHASE_3B4A41B3_REGIONAL_ROUTING_PERFORMANCE_BLOCKED_REPEATABILITY`

## Established evidence

- Six valid C-only JVM processes retained 60/60 measured rows and matching field fingerprints.
- Round 2 exceeded the fixed 5% repeatability gate in 10 of 18 case/mode/metric combinations.
- RG03 allocation spread reached about 12.92% uncached and 13.23% with shared contracts.
- The VPS A/B/C comparison was not run; no source-revision performance ratios were established.
- No reproducible revision-dependent production regression or specific JIT/allocation cause was established.

## Deferred infrastructure debt

1. Warm-up and measurement use different stage-instrumentation branches.
2. Primary VPS measurements enable `terrain.benchmark.captureStages=true`.
3. JIT logging must be checked against emitted compilation events.
4. Telemetry must identify the measured JVM rather than only its timeout wrapper.
5. Cgroup telemetry must resolve the measured JVM's actual cgroup hierarchy.
6. Same-revision fingerprints must not be described as cross-revision equality.
7. Discrete allocation regimes require causal investigation.
8. Isolated and multi-scenario execution require separate characterization.
9. Controlled experiments must distinguish runtime configuration effects from source revision effects.

Evidence source: `research/reports/phase3b4a41b3/final-report.md` and the retained corrected repeatability analysis. Historical evidence is not rewritten by this phase.


Current phase preservation:

```text
Regional routing historical performance: BLOCKED_REPEATABILITY
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current lake phase performance observations: NOT_PROVEN
```
