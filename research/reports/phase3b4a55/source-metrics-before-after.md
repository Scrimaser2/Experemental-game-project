# Source metrics before/after

Measured with `wc -l` and declaration counts on the exact files. No LOC reduction is claimed; the extraction adds named responsibilities and documentation.

| File | Revision | Lines | Functions | Types |
|---|---|---:|---:|---:|
| `rendering/.../MenuScreen.kt` | baseline `b7e2120` | 202 | 13 | 1 |
| `rendering/.../MenuScreen.kt` | candidate | 211 | 17 | 1 |
| `rendering/.../generation/TileResolver.kt` | baseline `b7e2120` | 278 | 17 | 2 |
| `rendering/.../generation/TileResolver.kt` | candidate | 198 | 13 | 1 |
| `rendering/.../generation/TerrainTilePainter.kt` | candidate (new) | 192 | 15 | 3 |

Totals for the touched renderer surface: 480 lines before, 601 after (+121); this is an increase, not a reduction.

## Responsibility boundaries after the change

| Unit | Responsibility |
|---|---|
| `MenuScreen.show` | install stage/input and initial resize |
| `MenuScreen.createStartButtonListener` / `createKeyboardProcessor` | input adapters |
| `MenuScreen.handleMenuKeyDown` / `handleMenuKeyTyped` | keyboard/dialog state machine |
| `TileResolver.resolvePixmap` | allocate, pass order, ownership/cleanup |
| `TileResolver.renderBaseLayer` | base tile drawing and variant capture |
| `TileResolver.resolveMaterialWeights` | plains-only material weights |
| `TerrainTilePainter.drawTransitions` + mask/priority helpers | biome contact overlays |
| `TerrainTilePainter.drawCoastlines` + tile/row helpers | continuous shoreline shelf |
| `MaterialTilePainter` | per-tile material interpolation and pixel write |
| `bilerp` / `blendColors` | exact float/color kernels |

Maximum Detekt complexity in the touched scopes after the change is below the configured thresholds; the fresh `:rendering:detekt` XML is empty.
