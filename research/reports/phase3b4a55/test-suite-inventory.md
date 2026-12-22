# Test suite inventory

Baseline from the 5.4.4 closeout raw JUnit XML (exact identities, not summaries). Candidate from the final fresh gate run (`raw/junit-final.json`, `raw/junit-comparison.json`).

| Module | Baseline tests | Baseline suites | Candidate tests | Candidate suites |
|---|---:|---:|---:|---:|
| core/test | 288 | 46 | 288 | 46 |
| core/researchTest | 123 | 12 | 123 | 12 |
| rendering/test | 29 | 6 | 38 | 9 |
| lwjgl3/test | 30 | 8 | 30 | 8 |
| **total** | **470** | **72** | **479** | **75** |

- Every one of the 470 baseline identities (module + classname + testcase name, including parameterized identities) is retained exactly; `missing` is empty and `failedOrSkipped` is empty.
- Nine tests are added, all in rendering: `RenderQualificationTest` (3: 19-case pinned corpus, small-fixture determinism/domain stability, comparator negative controls), `TileResolverLandnessTest` (4 sampling properties), `TileResolverOwnershipTest` (2: caller ownership on success, exactly-once disposal on injected painting failure).
- No test was disabled, skipped, weakened or removed.
- Suite identity is compared as a set per module, never by count alone.
- The real GL runtime harness is a separate `JavaExec` scenario (`glRuntimeQualification`), not a JUnit suite; it is not hidden by test filtering because it is explicitly invoked and its exit code and report are collected.
- Android: `:android:compileDebugKotlin` and `:android:compileReleaseKotlin` succeeded (fresh class outputs); no emulator or device was used, so this is compile-only.
