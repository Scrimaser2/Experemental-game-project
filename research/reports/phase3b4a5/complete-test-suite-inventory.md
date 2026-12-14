# Complete test suite inventory

## Command

```bash
./gradlew \
  :core:test :core:researchTest :rendering:test :lwjgl3:test :android:compileDebugKotlin \
  --rerun-tasks --continue --no-daemon --console plain
```

Exit status: **0**. `--rerun-tasks` means no task was up-to-date or cached; the Android
`compileDebugKotlin` task also succeeded (SDK XML version warning is environmental).

## Results (from final JUnit XML)

| Task | Suites | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 46 | 287 | 0 | 0 | 0 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **67** | **432** | **0** | **0** | **0** |

Previous baseline: 427 tests / 66 suites. The difference is +5 tests and +1 suite, all newly
added by this phase:

| New test | Class |
|---|---|
| complete published-state inventory and buffer ownership | `GlobalHydrologyRetainedContractTest` (3 -> 4 tests; existing methods strengthened) |
| retained partition contracts | `RegionalPartitionContractTest` (+1) |
| partial failure publication | `RegionalDrainageContractTest` (+1) |
| shared-boundary conditioning isolation (added assertions to an existing test) | `RegionalOrchestrationEvidenceContractTest` |
| Legacy Flow differential corpus | `LegacyFlowCompatibilityTest` (+1 suite, +2 tests) |

No test was removed, renamed or had assertions reduced. Counts were not required to increase; the
increase is a side effect of closing the audited evidence gaps.

## Evidence integrity

- 67 XML files copied to `raw/junit/full-suite/` (core-main 46, core-research 7, rendering 6, lwjgl3 8).
- Every XML parses; suite/test/failure/error/skip attributes were read programmatically.
- Each result path is unique; no module result is counted twice.
- File names correspond to the executed classes at the working-tree revision.
