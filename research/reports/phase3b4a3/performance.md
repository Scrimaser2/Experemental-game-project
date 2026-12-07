# Performance and baseline

## Baseline record

The source baseline is commit `4d9fd8e2131bf94c48ad0523258e91df1818ac82`. Focused spatial/streaming tests passed on the pre-change worktree. The repository test suite also emits a point-access allocation characterization, but this phase did not capture controlled repeated before/after samples for all operations in the brief.

## Measurements not completed

No comparable median/dispersion set was collected for coordinate conversion, dependency discovery, snapshot assembly, fingerprinting, warm provider access, L2 generation, reconciliation, queue admission, completion publication, cache eviction, surface lookup/query, or end-to-end allocation volume. No hardware/JVM/warm-up/sample-count record exists for a phase-specific benchmark. Therefore no claim of performance parity or a regression threshold comparison is made.

The concrete limitation is absence of a bounded phase-specific harness that reuses one initialized regional context and times these operations separately; no historical hydrology campaign was run to synthesize a substitute. This remains an acceptance gap.
