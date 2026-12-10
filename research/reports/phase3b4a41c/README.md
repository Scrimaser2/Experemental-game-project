# Phase 3B.4a.4.1c evidence package

**Verdict:** `PHASE_3B4A41C_REGIONAL_LAKE_ORCHESTRATION_PARTIALLY_ACCEPTED`

This package records the source-level lake orchestration extraction, focused behavior checks, bounded deterministic comparison, architecture verification, and remaining gaps. It does not qualify lake physics or close the historical performance gate.

## Revision identity

- Task baseline: `3f1115075dffcda0276b7c8e6302c9312f586ad5`
- Production extraction: `0b7ed4ef6134ba6d914e0805b9e3e9ab6e0da102`
- Boundary characterization follow-up: `e6ef744903503b4893f7ecde034be54ba22eddd6`
- `RegionalTerrainGenerator.kt` candidate SHA-256: `3dc32a36281183562150f315807c3c2b35e256e31e1e05b22b47813d36b0fe4f`

## Reports

- [Final report](final-report.md)
- [Acceptance matrix](acceptance-matrix.md)
- [Architecture before and after](lake-architecture.md) · [Before](lake-architecture-before.md) · [After](lake-architecture-after.md)
- [Dependency map](lake-dependency-map.md) · [State ownership](lake-state-ownership.md) · [Publication lifecycle](lake-publication-lifecycle.md) · [Contracts](lake-contracts.md)
- [Spillway feedback](spillway-feedback-model.md) · [Cascade flow accounting](cascade-flow-accounting.md)
- [Shoreline orchestration](shoreline-orchestration.md) · [Bathymetry budget](bathymetry-budget-invariants.md) · [Qualification](lake-qualification-model.md)
- [Characterization corpus](lake-characterization-corpus.md) · [LK01–LK32 matrix](lake-characterization-matrix.md) · [Determinism](determinism-verification.md)
- [Performance observations](performance-observations.md) · [Static analysis](static-analysis.md) · [Architecture tests](architecture-tests.md)
- [Remaining debt](remaining-debt.md) · [Reproduction](reproduction.md) · [Owner-approved performance deferral](owner-performance-deferral.md) · [Manifest](manifest.json)

## Evidence distinctions

- The production extraction and nine focused stage tests are committed.
- The complete requested LK matrix and RG01–RG07 differential corpus are not complete; each gap is explicit in the matrices.
- 42 raw field hashes across three bounded scenarios, two cache modes, and seven components match baseline-to-candidate.
- Bounded timing used one sample per case/mode with no warmup; performance remains `NOT_PROVEN`.
- `architectureCheck` passed. `check` did not pass because the inherited core Detekt aggregate remains at 272 findings.
- Historical regional routing performance remains `BLOCKED_REPEATABILITY`; the owner deferral to Phase 3B.4a.6 remains a deferral.

The compact archive is built from committed source plus the relevant executed test, architecture, static-analysis, and raw performance evidence. Its manifest records each payload hash.
