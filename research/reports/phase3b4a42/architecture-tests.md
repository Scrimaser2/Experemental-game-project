# Architecture and platform gates

## Final executions

| Command | Outcome | Evidence |
|---|---|---|
| `architectureCheck` | PASS, exit 0 | `architecture-tests/architectureCheck-final.log` |
| `:lwjgl3:terrainRendererArchitectureCheck` | PASS, exit 0 | Root analysis and `ARCH-TERRAIN` gate output recorded in this report and final suite environment |
| `:android:compileDebugKotlin` | PASS, exit 0 | Standalone command completed; SDK XML v4 compatibility warning only |
| `:core:detektMain` | FAIL, 92 inherited findings | `static-analysis/core-detekt-main-final.xml` |
| `:core:detekt` | FAIL, 238 inherited findings | `static-analysis/core-detekt-full-final.xml` |
| Root `check` | FAIL, Detekt in Core/LWJGL/Rendering/Research | `architecture-tests/check-result.txt` |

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

Core isolation scanned 130 main+research source files and 827 compiled classes. The module dependency direction matched JVM and Android production classpaths; root layout policy passed. The new generation-to-geography and geography-to-research compiled negative fixtures were detected, along with existing workspace publication, stage/orchestrator and cycle fixtures. The renderer gate detected its GPU Mesh and cycle fixtures.

Detekt thresholds remain unchanged. Root `check` is not green and this scoped architecture pass is not equivalent to repository-wide architecture governance acceptance. A remaining mapping of unverified rules is still in [docs/architecture/rule-matrix.md](../../../docs/architecture/rule-matrix.md).
