# Remaining debt

## Current phase acceptance gaps

- GH25: retained global conservative/effective result stability across subsequent generation is `NOT_PROVEN`.
- RP24: retained partition/contract stability through later partition and contract calls is `NOT_PROVEN`.
- Several basin-order, multi-basin overflow and unsupported topology branches remain `PARTIAL` rather than direct independent fixtures.
- Drainage invalid dimension/numerical/terminal/import/anchor matrices and the exact threshold boundary triples are incomplete.
- Some regional partition crossing direction, donor ordering and malformed contract combinations are only partially isolated.
- Regional generator remains a 450-LOC coordinator with Detekt complexity/length findings; full stage computation has been extracted and this code remains above the review LOC target.
- Current hydrology performance is `NOT_PROVEN`; no matched throughput/allocation comparison was run.

## Repository-wide verification debt

- `architectureCheck`: PASS with current scopes, but broader repository architecture gaps remain in `docs/architecture/rule-matrix.md`.
- Core `detektMain`: 92 findings; normalized 34 fewer than baseline, 0 new identities.
- Full Core Detekt: 238 findings; normalized 34 fewer than baseline, 0 new identities.
- Root Detekt/check also reports 4 LWJGL, 7 Rendering and 18 Research findings. Root `check` is `FAIL`.
- Phase 3B.4a.5 is the next architecture qualification/static analysis phase, not performed here.

## Preserved performance debt

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
```

Keep the historical macOS/VPS repeatability failures, allocation regimes, incomplete A/B/C evidence, instrumentation mismatch, JVM process/cgroup telemetry issues and lake performance unknowns for Phase 3B.4a.6. These verdicts remain historical and are not changed by this phase.

## Physical restrictions

RG05 remains `UNSATISFIED_CONSTRAINTS`. Existing restricted geography and lake unsupported outcomes remain as before. This bounded corpus and structural equivalence are not a physical qualification of all geography.
