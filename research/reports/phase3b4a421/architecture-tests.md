# Architecture and platform gates

## Final executions

| Command | Outcome | Evidence |
|---|---|---|
| `architectureCheck` | PASS, exit 0 | `architecture-tests/architectureCheck-final.log` |
| `:lwjgl3:terrainRendererArchitectureCheck` | PASS, exit 0 | `architecture-tests/renderer-gate.log` |
| `:android:compileDebugKotlin` | PASS, exit 0 | `architecture-tests/android-compile-result.txt` |
| `:core:detektMain` | FAIL, 92 inherited findings | `static-analysis/core-detekt-main-final.xml` |
| `:core:detekt` | FAIL, 238 inherited findings | `static-analysis/core-detekt-full-final.xml` |
| `:research:detekt` | FAIL, 18 inherited findings | `static-analysis/research-detekt-final.xml` |
| `:rendering:detekt` | FAIL, 7 inherited findings | `static-analysis/rendering-detekt-final.xml` |
| `:lwjgl3:detekt` | FAIL, 4 inherited findings | `static-analysis/lwjgl3-detekt-final.xml` |
| Root `check` | FAIL, inherited Detekt only | `architecture-tests/check-result.txt` |

The Android compilation emitted only the known SDK XML v4 compatibility warning. No source, dependency direction, scope declaration or architecture threshold changed in this phase.

The final compiled scopes were discovered automatically and nonempty:

| Scope | Classes |
|---|---:|
| spatial | 74 |
| streaming | 36 |
| regionalProvider | 2 |
| canonicalTerrain | 21 |
| globalHydrology | 68 |
| geography | 394 |
| regionalGeneration | 121 |

Core isolation scanned 130 main+research source files and 834 compiled class files. The module dependency direction matched JVM and Android production classpaths; root layout policy passed (ARCH-022). Negative fixtures were detected for forbidden regional workspace publication, regional orchestration dependency, logical cycle, global-hydrology-to-geography dependency, geography-to-research dependency and unlisted GPU dependency. The renderer gate detected the Mesh and cycle negative fixtures.

Root `check` is not green and this scoped architecture pass is not equivalent to repository-wide architecture governance acceptance. Remaining mapping is in [docs/architecture/rule-matrix.md](../../../docs/architecture/rule-matrix.md).
