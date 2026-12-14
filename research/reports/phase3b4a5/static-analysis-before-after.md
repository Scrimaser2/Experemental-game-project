# Static analysis before / after

Same Detekt version, configuration, thresholds and source scopes for both columns.

| Task | Before | After this phase | Status |
|---|---:|---:|---|
| `:core:detektMain` | 92 | 92 | FAIL |
| `:core:detekt` (combined) | 238 | 238 | FAIL |
| `:core:detektResearch` | 167 | 167 | FAIL |
| `:research:detekt` | 18 | 18 | FAIL |
| `:rendering:detekt` | 7 | 7 | FAIL |
| `:lwjgl3:detekt` | 4 | **0** | **PASS** |
| `:android:detekt` | 0 | 0 | PASS |
| Non-overlapping module total | 267 | **263** | FAIL |
| Distinct per-source-set total | 288 | **284** | FAIL |

The lwjgl3 reduction is 4 findings removed, 0 introduced, from the cohesive extraction described in
`refactoring-responsibility-map.md`. No other module was changed.

No suppression, baseline entry, threshold change or rule deactivation was used. Target
`0 findings` everywhere is **not reached**; the phase cannot claim static-analysis closure.
