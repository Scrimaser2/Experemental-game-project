# Static analysis

| Command | Outcome | Detail |
|---|---|---|
| `:core:detektMain` | FAIL | 131 total main findings versus historical 132. No findings reference any `geography/regionalstage` source. Existing `RegionalTerrainGenerator.generate()` is cognitive 1,123, cyclomatic 787 and 1,483 Detekt LOC. |
| `./gradlew check` | FAIL | Stops at `:core:detekt`, 277 configured findings; no rules, thresholds, suppressions or baselines were weakened. |
| `git diff --check` | PASS | No whitespace errors. |

The extracted components have no file-wide suppressions. The remaining generator is not accepted as a justified mathematical kernel: it still coordinates mixed routing, conditioning, lake geometry and validation responsibilities. No complexity exception was added.
