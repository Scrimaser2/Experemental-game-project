# Performance observations

## Preserved status

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

The owner-approved deferral is not a performance pass and was not used to conceal any defect.

## This phase

No performance campaign was run: no VPS execution, no repeated timing samples, no benchmark harness
change. Phase 3B.4a.6 (`JVM Allocation, Repeatability and Performance Qualification`) remains
responsible for allocation regimes, JIT/escape-analysis diagnostics, local/VPS repeatability and
matched comparisons.

## Structural safety of the changes

| Change | Additional numerical work |
|---|---|
| GH25/RP24/RD22 tests | test-only; no production path |
| ARCH-015 scan | build-time bytecode scan; no runtime path |
| ARCH-024 launcher | verification-only source set; no production path |
| `StreamingDiagnosticLauncher` extraction | same graphics calls in the same order; no numerical loop touched |

No performance equivalence is claimed. Unchanged work counts would not prove measured performance
equivalence, and no measurement was taken.

## Historical allocation regimes

The RG03 allocation regimes (approximately 532, 574 and 601 MiB) remain historical observations.
Their underlying mechanism is not established, and no code was changed to remove them.
