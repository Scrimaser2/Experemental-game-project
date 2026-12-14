# Static analysis and complexity

## Detekt results

| Scope | Baseline | Current final source | Difference |
|---|---:|---:|---:|
| Core `detektMain` | 126 findings | 92 findings | 34 fewer |
| Full Core Detekt | 272 findings | 238 findings | 34 fewer |
| LWJGL Detekt in root check | — | 4 findings | Existing module debt |
| Rendering Detekt in root check | — | 7 findings | Existing module debt |
| Research Detekt in root check | — | 18 findings | Existing module debt |

The baseline reports are retained under `research/reports/phase3b4a41c1/static-analysis/`; current Core XML, Markdown and SARIF reports are retained in this phase's `static-analysis/` folder. Identity comparison uses file, Detekt rule and normalized message/function identity; it normalizes measured complexity and method-length numbers, but does not suppress or discard any rule. Result: 0 new normalized Core main identities, 34 removed identities; 0 new normalized full-Core identities, 34 removed identities. New decomposition-stage files have no unresolved main Detekt findings.

The repository root `check` remains `FAIL`: Detekt reported 238 Core, 4 LWJGL, 7 Rendering and 18 Research findings. No Detekt rules, thresholds, suppressions or baselines were weakened. The required `:core:detektMain` and `:core:detekt` tasks both executed and failed on those findings.

## Measured coordinator change

| `RegionalTerrainGenerator` metric | Baseline at `51c863a` | Current |
|---|---:|---:|
| Physical file lines | 922 | 631 |
| `generate` Detekt LOC | 630 | 450 |
| `generate` cognitive complexity | 151 | 36 |
| `generate` cyclomatic complexity | 156 | 37 |

The orchestration body is substantially smaller, but remains above the 250–350 LOC engineering review target and still has `LongMethod`, `LongParameterList`, cognitive and cyclomatic findings. It remains the owner of the required non-linear stage order; its exact residual responsibilities are described in [remaining-generator-responsibilities.md](remaining-generator-responsibilities.md). The residual complexity has not been declared solved or moved wholesale to another class.

Principal source measurements and normalized identities are in `static-analysis/`. The exact final commands were `:core:detektMain`, `:core:detekt`, and root `check`; outputs are from the final source state.
