# Complete test suite inventory

Fresh execution on the exact final implementation (`c1dba860`), parsed from actual
JUnit XML (`raw/junit/summary.json`), `--rerun-tasks` so no stale or UP-TO-DATE report
is counted.

| Task | Tests | Suites | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 288 | 46 | 0 | 0 | 0 |
| `:core:researchTest` | 114 | 11 | 0 | 0 | 0 |
| `:rendering:test` | 29 | 6 | 0 | 0 | 0 |
| `:lwjgl3:test` | 30 | 8 | 0 | 0 | 0 |
| **Total** | **461** | **71** | **0** | **0** | **0** |

Against the 5.4.2 baseline of 457/71: all original test identities are retained and 4
new tests were added to `ReplayDecompositionCharacterizationTest` (canonical manifest
digest parity with the Python verifier, collaborator-sensitivity, legacy-fingerprint
insensitivity and the MISSING_TRANSFER direct branch). No test was removed or weakened.

Tooling self-tests, kept separate from the functional baseline:

| Suite | Tests | Result |
|---|---:|---|
| `tools/architecture/tests` | 59 | OK |
| `benchmarks/tests` | 26 | OK |
| `tools/research/tests` | 31 | OK (16 original comparator controls + 10 new CMP17–CMP26 + 5 harness-identity) |

Android: `:android:compileDebugKotlin` and `:android:compileReleaseKotlin` succeeded
within the functional gate (exit 0); no device execution is claimed.
