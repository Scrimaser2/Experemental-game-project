# Phase 3B.4a.4.2.1 — Global and Regional Hydrology Verification

## Verdict

`PHASE_3B4A421_GLOBAL_REGIONAL_HYDROLOGY_VERIFICATION_COMPLETE`

The 31 previously unresolved GH/RP/RD/RO contracts now have direct executable evidence. Production source is unchanged at `3a353d3c30d59e4b4f032f7037a88db8f93410b2`; the task commit `f3168e7` adds six JUnit contract classes and no production diff. The prior decomposition verdict is preserved.

## Results

- 91/91 characterization rows PASS (was 60 PASS / 29 PARTIAL / 2 NOT_PROVEN).
- 427 functional tests across 66 XML files, 0 failures/errors/skips.
- Global differential 18/18 exact; regional differential 163 observations in both modes.
- GH25 retained global publication and RP24 retained partition/contract publication now directly fingerprinted across a second world.
- `architectureCheck`, renderer architecture check and Android Kotlin compilation pass.
- Core/Research Detekt sets are identity-identical to the prior phase; root `check` remains failed on inherited findings.
- Current hydrology performance remains `NOT_PROVEN`; historical routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN` and the owner deferral to Phase 3B.4a.6 are unchanged.

## Evidence map

- [Final report](final-report.md)
- [Acceptance matrix](acceptance-matrix.md)
- [Global matrix](global-characterization-matrix.md)
- [Partition matrix](partition-characterization-matrix.md)
- [Drainage matrix](drainage-characterization-matrix.md)
- [Regional orchestration matrix](regional-orchestration-characterization-matrix.md)
- [Global differential](global-differential-characterization.md)
- [Regional differential](regional-differential-characterization.md)
- [Hydrology architecture](hydrology-architecture.md)
- [Architecture gates](architecture-tests.md)
- [Static analysis](static-analysis.md)
- [Performance observations](performance-observations.md)
- [Remaining debt](remaining-debt.md)
- [Reproduction](reproduction.md)
- [Complete test suite inventory](complete-test-suite-inventory.md)

Raw JUnit XML, hashes, Detekt reports, architecture logs and differential fingerprints are in the sibling `test-results/`, `characterization/`, `static-analysis/` and `architecture-tests/` folders. `manifest.sha256` lists every published file.

## Limits

`PASS` here means direct characterization of current bounded behavior, not physical qualification of all geography. RG05 remains `UNSATISFIED_CONSTRAINTS`; no restricted outcome was promoted. This phase performs no algorithm change, no tolerance or threshold change, no performance campaign and no Detekt remediation.
