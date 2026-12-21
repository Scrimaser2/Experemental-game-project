# Static analysis before and after (5.4.4)

Date: 2026-12-21. Exact final candidate: `9af723178cf5879ff206e86d99399fd03520679e`.
Detekt configuration unchanged: `docs/architecture/detekt.yml` SHA-256
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`.
No suppression, baseline, relaxed predicate, hidden source-set exclusion or
threshold change was added.

| Scope | Baseline | 5.4.4 final | Identities |
|---|---:|---:|---|
| `:core:detektMain` | 0 | 0 | - |
| `:core:detektResearch` | 0 | 0 | - |
| `:core:detekt` (aggregate) | 0 | 0 | - |
| `:research:detekt` | 0 | 0 | - |
| `:rendering:detekt` | 7 | **7** | inherited, unchanged |
| `:lwjgl3:detekt` | 0 | 0 | - |
| `:android:detekt` | 0 | 0 | - |

The seven rendering identities are exactly:
`MenuScreen.kt:33 CognitiveComplexMethod` (show);
`TileResolver.kt:108 CyclomaticComplexMethod` (drawTransitions);
`TileResolver.kt:26 CognitiveComplexMethod` (resolvePixmap);
`TileResolver.kt:68 CognitiveComplexMethod` (materialTile);
`TileResolver.kt:108 CognitiveComplexMethod` (drawTransitions);
`TileResolver.kt:138 CognitiveComplexMethod` (drawCoastlines);
`TileResolver.kt:138 NestedBlockDepth` (drawCoastlines).

One new finding was introduced and fixed during this phase, without suppression:
`ReplayProvenance.capture` exceeded CyclomaticComplexMethod (18, then 17). It was
split into `gitSnapshot`, `readTrackedFiles` and `capture`, bringing the method below
the configured maximum; the retry run reports zero issues.

The 185-record original research ledger is preserved at
`research/reports/phase3b4a543/finding-ledger.csv` (185/185 `RESOLVED_STATIC`, no
OPEN row, no new identity). Unique project debt remains seven inherited rendering
findings (MenuScreen ×1, TileResolver ×6); aggregates are never summed with
individual scopes. The `--continue` detekt exit is 1 solely because of those seven
inherited rendering findings.
