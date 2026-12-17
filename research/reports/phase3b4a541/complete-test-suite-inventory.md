# Complete test suite inventory

Actual JUnit XML counts (preserved raw XML in the evidence tree; not a copied task list).

| Suite | Tests | Failures | Errors | Skipped | Suites |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 288 | 0 | 0 | 0 | 46 |
| `:core:researchTest` | 102 (86 original + 16 new) | 0 | 0 | 0 | 10 |
| `:rendering:test` | 29 | 0 | 0 | 0 | 6 |
| `:lwjgl3:test` | 30 | 0 | 0 | 0 | 8 |
| **Total functional** | **449** | 0 | 0 | 0 | 70 |

- The original 433 functional tests are all retained (288/86/29/30); the 16 new tests add
  evidence (TerrainResearch decomposition contracts, Phase 2F anchor lifetime, harness
  identity) without replacing any assertion.
- `:android:compileDebugKotlin` / `:android:compileReleaseKotlin`: executed in the full final
  run (see `raw/logs/`), no source change in the Android module.
- Analyzer Python tests: **59, OK** (`tools/architecture/tests`).
- Benchmark infrastructure tests: **26, OK** (`benchmarks/tests`).
- Comparator/verification tests: **21, OK** (`tools/research/tests`, includes CMP01–CMP16).
- Architecture compiled fixtures: executed by `architectureCheck` (see
  `architecture-qualification-matrix.md`); counted separately from functional tests.
