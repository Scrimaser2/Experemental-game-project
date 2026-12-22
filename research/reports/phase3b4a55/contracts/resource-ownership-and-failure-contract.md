# Resource ownership and failure contract

Scope: renderer paths changed in this phase plus the menu/world screen lifecycle actually exercised by the GL harness. The terrain GPU subsystem is unchanged.

| Resource | Type | Creator | Owner | Borrowers | Publication | Retirement | Error cleanup | Thread | Lifetime |
|---|---|---|---|---|---|---|---|---|---|
| Render map (temporary) | native `Pixmap` | `TileResolver.resolvePixmap` | resolver call | painting passes | returned to caller on success | `resolve` disposes after texture upload; failure disposes in catch | catch `Throwable`: dispose once, rethrow | caller thread | one render |
| Output map | native `Pixmap` | `TileResolver.resolvePixmap` | caller (`WorldMapGenerator.createPixmap` consumer) | diagnostics | return value | caller disposes | n/a | caller thread | caller-owned |
| World texture | GL `Texture` | `TileResolver.resolve` | caller (`GameAssets.worldMap`) | `WorldMapScreen` | created from map, Nearest min/mag | caller disposes; `GameAssets.generateWorld` disposes the replaced texture after the replacement exists | `finally` disposes the map; a failed `Texture` creation propagates | render thread | until replacement or close |
| Terrain atlas pixmap | native `Pixmap` | `GameAssets` | `GameAssets` | `TileResolver` reads only | constructor field | `GameAssets.dispose` | n/a | render thread | application |
| Terrain atlas texture | GL `Texture` | `GameAssets` | `GameAssets` | menu/world draws | Nearest filters | `GameAssets.dispose` | n/a | render thread | application |
| Menu background | GL `Texture` | `MenuArtworkGenerator` | `GameAssets` | `MenuScreen` | Nearest filters; source pixmap disposed inside `apply` | `GameAssets.dispose` | n/a | render thread | application |
| `SpriteBatch`/`ShapeRenderer` | GL utilities | `GameAssets` | `GameAssets` | both screens | shared | `GameAssets.dispose` | n/a | render thread | application |
| `BitmapFont` | GL texture + data | `GameAssets` | `GameAssets` | both screens | FreeType generator disposed after font creation | `GameAssets.dispose` | generator `finally` | render thread | application |
| Menu `Stage` + hit actor | scene2d | `MenuScreen.show` | `MenuScreen` | input multiplexer | added to stage | `MenuScreen.dispose` | n/a | render thread | one screen instance |
| Input processor | `InputMultiplexer` | `MenuScreen.show` / `WorldMapScreen.show` | current screen | `Gdx.input` | assigned on show | replaced by next screen | n/a | render thread | screen |
| CPU mesh requests/completions | plain data | scheduler consumers | `CpuTerrainMeshScheduler` | upload queue | bounded queue | existing lifecycle | existing tests | worker + render | unchanged |
| GPU reservations/residents | generic handles | `TerrainGpuResourceManager` | manager | renderer | reservation before allocation | retire/replace/close, each exactly once | failed candidate disposed; failed publication surfaces via `lastUploadFailure` | graphics thread confined | unchanged |

## Failure semantics

- `TileResolver.resolvePixmap` disposes its map exactly once when any painting pass throws, then rethrows the original failure. The allocator seam lets a test observe `Pixmap.isDisposed` on the exact instance the production path allocated.
- `TileResolver.resolve` disposes the map in `finally` even when `Texture` upload fails; the atlas stays valid because it is borrowed.
- `GameAssets.generateWorld` creates the replacement texture first, disposes the old one only after success, and assigns afterwards; a failed creation retains the old texture.
- `Main.switchTo` disposes the previous screen before `setScreen`; screens do not own the shared assets, so the assets survive screen switches.
- `Main.dispose` disposes the shared assets exactly once.

## Verification split

- Observed at runtime (GL harness): world texture handle replacement and deletion, Nearest filters, live handles after resize/navigation, all texture handles and the atlas pixmap released at dispose.
- Observed in native tests: caller ownership on success, disposal on injected failure, atlas intact, world inputs unmodified.
- Source proof only: exact disposal count for the internal map on failure (the catch block disposes once and rethrows); no RSS-based leak claim is made.
