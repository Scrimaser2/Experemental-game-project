# Final report

## Verdict

`PHASE_3B4A41_REGIONAL_GENERATOR_PARTIALLY_ACCEPTED`

Meaningful production decomposition is implemented and verified, but the principal routing monolith remains. This report does not claim full architectural acceptance or physical qualification beyond the previously supported cases.

## Revisions

- Baseline/current HEAD: `b0183f0247eba6f4d79bfb5b78b6c65695070eae`.
- Reference implementation commit: `b47918013c3dcfd1fcf7828262919be635c7f003`.
- Pre-refactor runtime benchmark identifies source `b0183f0` and uses the original committed generator.
- Final implementation is uncommitted. SHA-256 of tracked `git diff --binary`: `c7117a18e7fc1e9a7ac8aab918abcd1725ff213c5724969fe192823b840ea041`; untracked stage/test files are individually inventoried in `manifest.json`.

## Decomposition

Before: `RegionalTerrainGenerator.generate()` owned grid and boundary mapping, source allocation, transit/adaptive route embedding, drainage orchestration, lake footprint and shoreline work, accounting, qualification, and direct result construction. The file was 2,603 lines.

After: `generate()` coordinates six production stages under `com.dungeonMaster.geography.regionalstage`:

- `RegionalBoundaryPreparation`: spatial contracts, canonical crossing-to-child ownership, transfer ports, and transit destinations.
- `RegionalSourceAllocation`: source-owned arrays, physical footprint weights, precipitation/loss/runoff, and parent provenance.
- `RegionalWaterAccounting`: regional land/lake/boundary/transit ledger and conservation residual.
- `RegionalQualification`: physical constraint decision and historical status precedence.
- `RegionalSnapshotAssembler`: publishes the existing public result without deriving physical values.
- `RegionalLakeGraphAssembly`: assembles already-resolved land, shoreline, spillway, cascade, and physical-port graph edges.

`RegionalElevationFieldBuilder` was already present before this phase. The public result type and its serialization-facing fields are unchanged. Stage contracts and buffer rules are in [stage-contracts.md](stage-contracts.md) and [buffer-ownership.md](buffer-ownership.md).

## Complexity

| Metric | Baseline | Final | Change |
|---|---:|---:|---:|
| `generate()` cognitive complexity | 1,146 | 1,123 | -23 |
| `generate()` cyclomatic complexity | 830 | 787 | -43 |
| Detekt method LOC | 1,544 historical report | 1,483 | -61 |
| Generator file physical lines | 2,603 | 2,425 | -178 |
| Core `detektMain` findings | 132 historical | 131 | -1 |

All new regional stage classes have zero findings in the final available `main.xml`. The remaining `generate()` complexity is far above the configured 15 threshold and remains the primary blocker.

## Verification

- Core functional tests: **196/196 PASS**.
- Rendering tests: **29/29 PASS**.
- Desktop tests: **30/30 PASS**.
- Android `compileDebugKotlin`: **PASS** (existing SDK XML v4 compatibility warning).
- CPU research regression tests: **84/84 PASS**.
- `architectureCheck`: **PASS**; discovered 19 regional-stage JVM classes and executed a negative research-dependency fixture.
- `:core:detektMain`: **FAIL**, 131 repository-wide main-source findings; no new stage findings.
- `./gradlew check`: **FAIL** at `:core:detekt`, 277 repository-wide findings, consistent with documented existing debt. Functional suites were run separately and passed.
- `git diff --check`: **PASS**.

## Review package

The compact review ZIP contains 129 source, test, characterization, metrics and architecture evidence files. It passed `zipfile.testzip()` and the manifest checksum validation. Its compressed size is approximately 0.28 MB, below the requested 3–5 MB target because the bounded evidence is small and no raw rasters or historical datasets were included; it remains well under the 10 MB maximum. The archive and five requested standalone report files were copied to `~/Desktop/rpg_dev/` and verified against their canonical hashes.

## Characterization and performance

The original real-provider seed 24301 region `(0,0)` remains exactly equal with digest `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`. The known restricted case `(229668, 13,18)` retains status `UNSATISFIED_CONSTRAINTS` and exact aggregate digest `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`. Other corpus cases retain their baseline qualification statuses; their component hashes are identical between uncached and shared-contract request modes after refactoring.

Pre/post regional timing and per-thread allocation were captured for five real paths with one sample per mode. Single-sample timings vary materially (about -19% to +14% for shared-contract mode), so no performance improvement/regression conclusion is made. Allocation deltas are under 2% in these samples. The sample count is too small for a no-regression acceptance claim.

## Remaining responsibility inside `generate()`

Adaptive transit routing (`findConflictAwarePath`, `tryAdaptiveTransit`, `tryTypedAdaptiveTransit`, `connectPath`, and relocation/reconciliation loops), parent route embedding, drainage retry/correction coordination, lake spillway integration, shoreline orchestration, and the final coupled validation diagnostics remain in the generator. These blocks share mutable route anchors, expected-terminal arrays, mandatory downstream edges, port assignments, and multiple repair passes. This phase did not move them into a replacement context object. They require a separate stage-by-stage extraction backed by the missing RG06/RG07 baselines and richer routing/lake field-level comparison.

Next phase: **Phase 3B.4a.4.2 — Global and Regional Hydrology Component Decomposition.** Do not begin vegetation work or the subsequent Phase 3B.4a.5.
