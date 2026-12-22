# Static analysis before/after

Detekt 2.0.0-alpha.3, configuration `docs/architecture/detekt.yml` SHA-256 `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` (unchanged). No suppression, baseline entry, exclusion, source-set change or threshold change was made.

## Seven production scopes

| Scope | Before | After |
|---|---:|---:|
| `:core:detektMain` | 0 | 0 |
| `:core:detektResearch` | 0 | 0 |
| `:core:detekt` | 0 | 0 |
| `:research:detekt` | 0 | 0 |
| `:rendering:detekt` | **7** | **0** |
| `:lwjgl3:detekt` | 0 | 0 |
| `:android:detekt` | 0 | 0 |

Unique debt 7 -> 0; the aggregate count is overlap (one method can carry two rules), not addition. Before counts come from the 5.4.4 closeout; the rendering baseline was freshly reproduced at `b7e2120` (raw XML SHA-256 `a3e41f45bf51d72104b2e73edbb30361ba396f0227a01b6344d2dd249d84c983`, identical to the task brief). After counts come from the final fresh seven-scope run (`--rerun-tasks --continue --no-daemon`, task exit 0); every scope XML is empty with SHA-256 `f491e274f0d208f81c3edbc7c1097c30db590a3822fcf579468ac814d9ccc62b` in `raw/detekt/final/`.

## The seven Rendering identities

| ID | Location (baseline) | Rule | Metric | After |
|---|---|---|---:|---|
| REN-01 | `MenuScreen.show` | CognitiveComplexMethod | 17 | no finding |
| REN-02 | `TileResolver.resolvePixmap` | CognitiveComplexMethod | 18 | no finding |
| REN-03 | `TileResolver.materialTile` | CognitiveComplexMethod | 23 | no finding |
| REN-04 | `TileResolver.drawTransitions` | CyclomaticComplexMethod | 26 | no finding |
| REN-05 | `TileResolver.drawTransitions` | CognitiveComplexMethod | 31 | no finding |
| REN-06 | `TileResolver.drawCoastlines` | CognitiveComplexMethod | 20 | no finding |
| REN-07 | `TileResolver.drawCoastlines` | NestedBlockDepth | violation | no finding |

Intermediate checkpoint: after the MenuScreen extraction only, a fresh rendering Detekt run reported exactly the remaining six TileResolver findings with unchanged metrics (`raw/detekt/rendering-checkpoint1.xml`).

## Original research ledger

The 185 original research finding IDs remain `RESOLVED_STATIC` in `research/reports/phase3b4a543/finding-ledger.csv` (SHA-256 `6be3fafb...`), untouched; see `original-research-ledger.reference.json`. This phase's seven-finding ledger is separate.
