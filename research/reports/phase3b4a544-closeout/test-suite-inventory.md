# Test suite inventory (fresh final gate)

Date: 2026-12-21. Derived from the fresh JUnit XML of the closeout candidate
(`--rerun-tasks`), machine receipt `raw/junit/inventory.json`.

| Module / task | Suites | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 46 | 288 | 0 | 0 | 0 |
| `:core:researchTest` | 12 | 123 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **72** | **470** | **0** | **0** | **0** |

Baseline retained: 461 functional tests at 5.4.4 start plus the 9 ReplayProvenance
controls added in 5.4.4 = 470. No test was deleted, disabled, skipped or narrowed.

## Python tooling suites (independent of Gradle)

| Suite | Tests | Exit |
|---|---:|---:|
| `tools/architecture/tests` | 59 | 0 |
| `benchmarks/tests` | 26 | 0 |
| `tools/research/tests` | 58 (43 prior + 15 new scope controls) | 0 |

## Historical identity limit

Suite-level counts match the retained baseline exactly. A per-name comparison of
all 470 testcase identities against historical XML is not claimed where the old
XML is unavailable; the source diff removes no Kotlin test and the fresh XML is
retained in full for the next gate.
