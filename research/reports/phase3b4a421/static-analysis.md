# Static analysis and complexity

## Detekt results

| Scope | Phase 3B.4a.4.2 | Current | Difference |
|---|---:|---:|---:|
| Core `detektMain` | 92 findings | 92 findings | 0 |
| Full Core Detekt | 238 findings | 238 findings | 0 |
| LWJGL Detekt in root check | 4 findings | 4 findings | 0 |
| Rendering Detekt in root check | 7 findings | 7 findings | 0 |
| Research module Detekt in root check | 18 findings | 18 findings | 0 |

Production source is byte-identical to the prior phase (`3a353d3c30d59e4b4f032f7037a88db8f93410b2`), so the finding set is expected to be unchanged. A normalized identity comparison — file, Detekt rule, line and message shape with measured numbers normalized — confirms **0 added and 0 removed identities** in every scope. The identity-set SHA-256 values are identical to the Phase 3B.4a.4.2 reports:

| Scope | Normalized identity SHA-256 |
|---|---|
| Core main | `aafab9316353e536e8f691a5880e81f157573ea031665ea58e5a445eaadc8c09` |
| Full Core | `316575942ac4c740a834709080cdcf5164044a2e92445d8a400b2da658b30252` |
| Rendering | `875df08228ac706127b321407e2725d23cd709e803c15415a70a9f7089eb2dbb` |
| LWJGL3 | `36a9a0069f17f13ed9ff87a8cc583a6fc83f995d96c54ade0215ab6a852d743a` |
| Research | `a85be7ec380921576b9ca9eb774445973dc35f6375a35836fb0d63081ca6cec8` |

Raw reports are in `static-analysis/`; the comparison is `normalized-finding-comparison.json`. No Detekt rule, threshold, suppression or baseline was changed.

## Root check

The repository root `check` remains `FAIL`. Detekt reported 238 Core, 4 LWJGL, 7 Rendering and 18 Research findings. These are inherited findings, not introduced by the verification fixtures; the task-owned test files are not part of the production Detekt source sets.

## Complexity status

The `RegionalTerrainGenerator` coordinator and other inherited findings remain at their prior measured values. This phase did not refactor production code, so it makes no new complexity-improvement claim and does not hide the coordinator's remaining size.
