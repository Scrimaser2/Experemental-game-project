# Complete test suite inventory

Fresh execution (`--rerun-tasks`) on the 5.4.2 candidate. Counts parsed from JUnit XML.

## Functional suites

| Scope | Suites | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 46 | 288 | 0 | 0 | 0 |
| `:core:researchTest` | 11 | 110 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **71** | **457** | **0** | **0** | **0** |

All 449 baseline tests are retained unchanged (including the 433 historical tests and the 16
added in 5.4.1); the candidate adds 8 focused Replay characterization tests
(`ReplayDecompositionCharacterizationTest`), for 457.
No existing test was removed, weakened or replaced.

The same totals (457 tests, 0 failures/errors/skips) were re-executed by the clean-worktree
root `check` at the implementation commit; fresh JUnit XML is preserved under `raw/junit/`
(core-test, core-researchTest, rendering-test, lwjgl3-test).

## Android

- `:android:compileDebugKotlin` EXIT 0.
- `:android:compileReleaseKotlin` EXIT 0.

## Tooling self-tests (separate totals, not functional tests)

| Suite | Tests | Result |
|---|---:|---|
| `tools/architecture/tests` | 59 | OK |
| `benchmarks/tests` | 26 | OK |
| `tools/research/tests` | 21 | OK |

Logs: `raw/logs/tool-arch.log`, `raw/logs/tool-bench.log`, `raw/logs/tool-research.log`.
