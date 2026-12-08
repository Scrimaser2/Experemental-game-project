# Static analysis

| Metric | Baseline `1cda2f3` | Candidate `2253879` |
|---|---:|---:|
| `RegionalTerrainGenerator.kt` physical lines | 2,425 | 1,272 |
| `generate` Detekt LOC | 1,483 | 957 |
| `generate` cyclomatic complexity | 787 | 303 |
| `generate` cognitive complexity | 1,123 | 296 |
| `detektMain` findings | 131 | 126 |
| Full core Detekt findings | 277 (previous phase record) | 272 |

No thresholds, baselines, or suppressions were changed. New orchestration classes have no Detekt findings. Remaining regional routing findings are:

- `RegionalTerrainGenerator.generate`: CC 303, cognitive 296, LOC 957, large class, long parameter list. Remaining work is mostly lake/shoreline processing, final validation, and snapshot integration.
- `RegionalTerrainGenerator.constrainedPath`: CC 29, cognitive 43. This retained deterministic helper is used by existing tests, not by `generate`'s routing flow.
- Existing bounded `ConflictAwareRegionalRouter.findPath`: CC 44, cognitive 55, long parameter list; `findRoutes`: CC 24, cognitive 38. These are cohesive numerical route kernels and remain fully scanned; no suppression was added.

The other 272 full Detekt findings are repository-wide existing debt. Full raw reports are included in `metrics/`. Exact complexity values for methods below configured warning thresholds are not emitted by this Detekt report; no estimates are presented as measured values.
