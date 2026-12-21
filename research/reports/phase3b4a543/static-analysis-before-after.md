# Static analysis before/after (final)

Configuration unchanged: `docs/architecture/detekt.yml` SHA-256
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`. No rule weakened,
no suppression added, no source set excluded.

| Scope | Finding count | Identities |
|---|---:|---|
| `:core:detektMain` | 0 | - |
| `:core:detektResearch` | 0 | - |
| `:core:detekt` (aggregate) | 0 | - |
| `:research:detekt` | 0 | - |
| `:rendering:detekt` | **7** | inherited, unchanged |
| `:lwjgl3:detekt` | 0 | - |
| `:android:detekt` | 0 | - |

The seven rendering identities are exactly:
`MenuScreen.kt:33 CognitiveComplexMethod` (show);
`TileResolver.kt:108 CyclomaticComplexMethod` (drawTransitions);
`TileResolver.kt:26 CognitiveComplexMethod` (resolvePixmap);
`TileResolver.kt:68 CognitiveComplexMethod` (materialTile);
`TileResolver.kt:108 CognitiveComplexMethod` (drawTransitions);
`TileResolver.kt:138 CognitiveComplexMethod` (drawCoastlines);
`TileResolver.kt:138 NestedBlockDepth` (drawCoastlines).

Original 185-record research ledger: 185/185 `RESOLVED_STATIC`, no OPEN row, no new
identity (`finding-ledger.csv`). Unique project debt remains seven inherited rendering
findings (MenuScreen ×1, TileResolver ×6); aggregate scopes are never added together.

The `--continue` aggregate detekt exit is 1 because of the inherited rendering findings;
the scoped research criterion is the truthful reconciliation above, not a green root
build.
