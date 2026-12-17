# Static analysis before/after

Detekt 2.0.0-alpha.3, same configuration and thresholds (`docs/architecture/detekt.yml`
unchanged, SHA-256 `2e554be1...`). Actual unfiltered Gradle runs; raw XML preserved.

| Scope | Pre-5.4 reference `1790b30` | Partial `551c6b7` | This continuation |
|---|---:|---:|---:|
| `:core:detektMain` | 0 | 0 | **0** |
| `:core:detektResearch` | 167 | 45 | **20** |
| `:core:detekt` aggregate | 156 | not verified | **19** |
| `:research:detekt` | 18 | 0 | **0** |
| `:rendering:detekt` | 7 | 7 | **7** (identical by lineage) |
| `:lwjgl3:detekt` | 0 | not rerun | **0** |
| `:android:detekt` | 0 | not rerun | **0** |
| Unique non-overlapping findings | 192 | 52 | **27** |
| Research findings only | 185 | 45 | **20** |

## Aggregate reconciliation

The `:core:detekt` aggregate (19) analyzes a broader effective scope than
`:core:detektResearch` (20). All 19 aggregate findings are Replay findings - a subset of the
20 research findings (one Replay finding is not reported by the aggregate analysis). They
overlap and must not be added: unique Core research debt is 20. Aggregate zero was never
claimed here.

## Identity checks

- The 20 Replay findings are identical (file, rule, message) to `551c6b7`.
- The 7 Rendering findings are identical to the 5.4 baseline XML.
- No new finding identity appeared anywhere; `TerrainResearch.kt` and every new helper have 0.

## Ledger

`finding-ledger.csv`: 185 original records, **165 RESOLVED_STATIC**, **20 OPEN_DEFERRED_REPLAY**
(multiset reconciliation by file/rule/message, not set subtraction). Scientific qualification
is tracked separately and is not implied by static resolution.
