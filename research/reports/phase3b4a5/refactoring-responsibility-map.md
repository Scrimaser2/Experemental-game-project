# Refactoring responsibility map

## `StreamingDiagnosticLauncher` (lwjgl3)

Baseline: `render` had 111 Detekt lines, cyclomatic complexity 42, cognitive complexity 39,
nested-block-depth finding. It mixed five responsibilities in one method.

Verified extraction (same class, same call order, no logic change):

| Method | Responsibility | Ownership |
|---|---|---|
| `render` | frame orchestration only | screen |
| `updateView` | pan input, camera clamp/update, interest update, streaming update | screen |
| `drawChunkTiles` | per-chunk tile color and snapshot rendering | screen |
| `tileColor` | chunk lifecycle state to color policy | pure |
| `drawSnapshot` | elevation samples and water-feature overlays of one snapshot | screen |
| `drawBoundaryOverlays` | overlay composition | screen |
| `drawChunkBoundaries` | visible chunk grid | screen |
| `drawRegionBoundaries` | 16 km region grid | screen |
| `drawInterestBounds` | active/prefetch interest rectangles | screen |
| `drawHud` | HUD camera, text batch and statistics lines | screen |

Behavior preservation: every graphics call remains in the same order (`clear`, projection,
`begin`, tiles, boundaries, focus marker, `end`, HUD). No numerical or streaming policy was
touched. Verification: `:lwjgl3:detekt` and `:lwjgl3:test`.

## Other components

No other production component was structurally refactored in this phase.
