# Complete test suite inventory - Phase 3B.4a.5.3

Functional suites (final Checkpoint H run, `--rerun-tasks --continue`, unfiltered;
JUnit XML retained under `raw/final/junit/`):

| Suite | Suites | Tests | Failures | Errors | Skipped | Baseline |
|---|---:|---:|---:|---:|---:|---|
| `:core:test` | 46 | 288 | 0 | 0 | 0 | 287 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 | 86 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 | 29 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 | 30 |
| **Total functional** | **67** | **433** | **0** | **0** | **0** | 432 |

The single added test is `GameplayTerrainSurfaceTest.published resolution profiles reject
external mutation` (AUD-52-01 direct regression). No test was deleted, weakened, skipped or
consolidated; migrated call sites were regrouped mechanically with identical assertions.

Android: `:android:compileDebugKotlin` and `:android:compileReleaseKotlin` PASS (part of
the same final invocation; exit 0).

Separate categories (never summed into the functional total):

- Analyzer Python unit tests: 59 PASS (30 pre-existing + 19 `test_bytecode_checks` +
  10 `test_internal_inventory`), via `python3 -m unittest discover -s tools/architecture/tests`
  and the integrated Gradle logical-dependency task.
- Benchmark infrastructure tests: executed in Checkpoint H (`benchmarks/tests`), count in
  `raw/final/` log; this is infrastructure health, not performance measurement.
- Compiled architecture fixtures: counted per family in
  `architecture-negative-fixtures.md` from the final architecture log.
- Differential observations: global 18, regional 163 (exact hashes in the differential
  reports; extracted files retained).

Headless qualification and all architecture gates are reported in
`headless-runtime-verification.md` / `architecture-qualification-matrix.md` from the same
final run.
