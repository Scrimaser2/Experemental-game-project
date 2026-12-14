# Phase 3B.4a.4.2 — Global and Regional Hydrology Decomposition

## Verdict

`PHASE_3B4A42_GLOBAL_REGIONAL_HYDROLOGY_DECOMPOSITION_PARTIALLY_ACCEPTED`

The principal global and regional hydrology responsibilities were extracted and committed. The final global/regional differential suites and complete functional suite pass; new compiled architecture scopes and negative fixtures pass. The phase remains partial because a few requested direct contracts are `PARTIAL` or `NOT_PROVEN`, repository Detekt/root check remains failed, and current hydrology performance is not qualified.

## Key revisions and evidence

- Baseline: [`51c863a`](baseline-revisions.md).
- Initial source checkpoint: `939b705`.
- Final production source: `3a353d3c30d59e4b4f032f7037a88db8f93410b2`.
- Full test summary: [`complete-test-suite-inventory.md`](complete-test-suite-inventory.md), 394 tests/60 XML/0 failures, errors or skips.
- Global comparison: [`global-differential-characterization.md`](global-differential-characterization.md), 18/18 exact.
- Regional comparison: [`regional-differential-characterization.md`](regional-differential-characterization.md), 163 observations; RG01–RG07 in both modes.
- Scoped architecture gates: [`architecture-tests.md`](architecture-tests.md), `architectureCheck` pass.
- Static analysis: [`static-analysis.md`](static-analysis.md), 34 fewer normalized Core findings and zero new identities; `check` still fails on inherited module findings.
- Performance and remaining debt: [`performance-observations.md`](performance-observations.md) and [`remaining-debt.md`](remaining-debt.md).
- Historical phase verdicts and owner deferral: [`owner-performance-deferral.md`](owner-performance-deferral.md).

## Review map

- [Final report](final-report.md)
- [Acceptance matrix](acceptance-matrix.md)
- [Hydrology architecture after decomposition](hydrology-architecture-after.md)
- [Dependency map](hydrology-dependency-map.md)
- [State ownership](hydrology-state-ownership.md)
- [Global matrix](global-characterization-matrix.md)
- [Partition matrix](partition-characterization-matrix.md)
- [Drainage matrix](drainage-characterization-matrix.md)
- [Regional orchestration matrix](regional-orchestration-characterization-matrix.md)
- [Reproduction commands](reproduction.md)

Raw global/regional observations, complete JUnit XML, architecture output, Detekt XML and source snapshots are included under this folder and in the compact external archive.
