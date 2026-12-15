# Complete test suite inventory

Final execution: `./gradlew :core:test :core:researchTest :rendering:test
:lwjgl3:test --rerun-tasks --continue --no-daemon --console plain`
(unfiltered, fresh; raw JUnit XML preserved under `raw/final/junit/`).

## Functional JUnit suites

| Suite | Classes (XML files) | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 46 | 287 | 0 | 0 | 0 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **67** | **432** | **0** | **0** | **0** |

Identical totals to the Phase 3B.4a.5.1 baseline; no test was deleted,
skipped, or weakened. Machine-readable inventory:
`raw/final/junit-inventory.json`.

## Other categories (counted separately, never added to the 432)

| Category | Count | Result |
|---|---:|---|
| Analyzer unit tests (`tools/architecture/tests`, Python unittest) | 30 | PASS (25 package-graph incl. 10 AUD-51 regressions + 5 module-resolution) |
| Compiled graph fixture scenarios (`:core:logicalDependencyArchitectureCheck`) | 20 scenarios | PASS |
| Deterministic-kernel fixtures (Java + Kotlin compiled) | 7 fixture groups | PASS |
| Internal-boundary/signature/platform fixtures (compiled Java+Kotlin) | 19 fixture classes in 6 groups | PASS |
| Test-isolation fixtures (compiled + archive) | 4 groups | PASS |
| Isolated Gradle resolution fixtures | 4 scenarios + 2 layout scenarios | PASS |
| Headless JVM controls (separate JVMs) | 8 runs (1 pinned + 6 negative + 1 permitted) | PASS |
| Preserved spatial/renderer compiled fixtures | unchanged sets | PASS inside their gates |
| Benchmark infrastructure tests (`benchmarks/tests`) | 26 | PASS |

Android compilation: `:android:compileDebugKotlin` PASS,
`:android:compileReleaseKotlin` PASS (final verification run).
