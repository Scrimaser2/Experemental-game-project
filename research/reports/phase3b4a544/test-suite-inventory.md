# Test suite inventory (5.4.4)

Date: 2026-12-21. Parsed from actual JUnit XML of the fresh gate run on
`9af723178cf5879ff206e86d99399fd03520679e` (`raw/junit/*.json`), zero failures,
errors and skips.

| Task | Baseline 5.4.3 | 5.4.4 | Suites | Retained |
|---|---:|---:|---:|---|
| `:core:test` | 288 | 288 | 46 | all baseline suites, none shrunk |
| `:core:researchTest` | 114 | **123** | 12 | all baseline suites + `ReplayProvenanceCaptureTest` (9 new) |
| `:rendering:test` | 29 | 29 | 6 | unchanged |
| `:lwjgl3:test` | 30 | 30 | 8 | unchanged |
| **Total** | **461** | **470** | **72** | 461 retained + 9 new |

Suite-level retention check: no baseline suite is missing and no baseline suite
shrunk; the only added suite is `ReplayProvenanceCaptureTest`. The new tests are
`root command failure is not verified`, `failed status command never means clean`,
`successful empty status is clean and nonempty status is dirty`, `tracked inventory
failure or empty inventory is not verified`, `malformed revision or tree is not
verified`, `missing unreadable or symlink source is not verified`, `actual tracked
collaborator mutation is observed and capture preserves status`, `canonical digest
matches independent python framing`, `canonical order is utf8 byte order not utf16`.

Android: `:android:compileDebugKotlin` and `:android:compileReleaseKotlin` are part of
the functional gate; no device execution is claimed.

Tooling self-tests (separate from the functional baseline):

| Suite | Result |
|---|---|
| `tools/architecture/tests` | exit 0 |
| `benchmarks/tests` | exit 0 |
| `tools/research/tests` | 43 tests OK (31 prior identities retained + 12 new) |
