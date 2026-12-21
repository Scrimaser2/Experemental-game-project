# Static analysis before/after

Date: 2026-12-21. Fresh seven-scope Detekt run on the closeout candidate
(`--rerun-tasks --continue --no-daemon`), raw XML in `raw/detekt/`, log in
`raw/logs/detekt.log`. Detekt configuration `docs/architecture/detekt.yml` SHA-256
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` (unchanged).

| Scope | 5.4.3 | 5.4.4 | Closeout |
|---|---:|---:|---:|
| `:core:detektMain` | 0 | 0 | 0 |
| `:core:detektResearch` | 0 | 0 | 0 |
| `:core:detekt` | 0 | 0 | 0 |
| `:research:detekt` | 0 | 0 | 0 |
| `:rendering:detekt` | 7 | 7 | 7 |
| `:lwjgl3:detekt` | 0 | 0 | 0 |
| `:android:detekt` | 0 | 0 | 0 |

Aggregate task exit is 1 solely because of the seven inherited Rendering findings
(the run uses `--continue`; all other scopes completed with 0). No suppression,
exclusion or threshold change was made.

## The seven Rendering identities (unique debt 7; aggregate is overlap, not addition)

| Location | Finding |
|---|---|
| `MenuScreen.show` | CognitiveComplexMethod x1 |
| `TileResolver.resolvePixmap` | CognitiveComplexMethod x1 |
| `TileResolver.materialTile` | CognitiveComplexMethod x1 |
| `TileResolver.drawTransitions` | CyclomaticComplexMethod x1 |
| `TileResolver.drawTransitions` | CognitiveComplexMethod x1 |
| `TileResolver.drawCoastlines` | CognitiveComplexMethod x1 |
| `TileResolver.drawCoastlines` | NestedBlockDepth x1 |

185 original research finding IDs remain `RESOLVED_STATIC`; the original ledger is
referenced by exact path/hash in `original-research-finding-ledger.reference.json`.
This is not a rendering qualification and does not start 5.5.
