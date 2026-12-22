# Renderer entrypoint and ownership map

Starting revision: `b7e21204e3d6901b349fd11a35402ae1c603f631`. Paths below are repository-relative and were read at that revision.

## Call flow

- `lwjgl3` `Lwjgl3Launcher.main` builds `Lwjgl3Application(Main(), configuration)`; the production configuration is 1920x1080, vsync on, refresh-rate+1 foreground FPS.
- `Main.create` constructs `GameAssets` and calls `showMenu`, which switches to a new `MenuScreen`.
- `MenuScreen` draws the menu with the shared `SpriteBatch`, `ShapeRenderer`, `BitmapFont` and menu background texture. Start activation sets `startGameRequested`; the next render either opens the seed dialog or calls `Main.startNewGame(seed)`.
- `Main.startNewGame` calls `GameAssets.generateWorld(seed)` (new `Texture` first, old disposed, then assigned) and switches to `WorldMapScreen`.
- `Main.switchTo` disposes the previous screen before `Game.setScreen(next)`; `Game.setScreen` then calls `hide()` on the disposed screen and `show()`/`resize()` on the next. `MenuScreen.hide` is the `ScreenAdapter` no-op; `MenuScreen.dispose` disposes its `Stage`.
- `WorldMapScreen` borrows `assets.worldMap`, pans/zooms a camera and returns to the menu on Escape/Back or the HUD click region.
- `Main.dispose` calls `Game.dispose` (hides the current screen) and then disposes the shared assets exactly once.

## World generation

- `WorldMapGenerator.MAP_SIZE = 5600`, `TILE_SIZE = 32`, default seed `0xE1D0`; `WorldGenerationPipeline()` defaults to the same 5600/32.
- `WorldGenerationPipeline.generateWorld` requires `mapSize % tileSize == 0` and delegates to `WorldModelGenerator(mapSize / tileSize)`, i.e. a 175x175 cell grid.
- `GeneratedWorld` = immutable seed, `NoiseFields`, `Hydrology` and `biomes`.
- The texture and the diagnostic Pixmap are therefore 5600x5600 pixels (175 cells x 32 px).

## TileResolver ownership

- `resolve` (public) calls `resolvePixmap`, uploads `Texture(map)` with Nearest min/mag filters and disposes `map` in `finally`.
- `resolvePixmap` allocates an RGBA8888 `Pixmap` (SourceOver), paints base tiles, transitions, rivers, coastlines, lake surfaces and terrain features in that order, and returns it caller-owned on success.
- On any `Throwable` the method disposes its own map and rethrows; the borrowed atlas is never disposed.
- `sampleLandness` (public) is the continuous bilinear scalar sampler used by the coastline pass and diagnostics.

## Shared asset ownership (GameAssets)

| Resource | Creator | Owner | Borrowers | Retirement |
|---|---|---|---|---|
| `SpriteBatch batch` | GameAssets | GameAssets | MenuScreen, WorldMapScreen | `GameAssets.dispose` |
| `ShapeRenderer shapes` | GameAssets | GameAssets | MenuScreen, WorldMapScreen | `GameAssets.dispose` |
| `BitmapFont font` (+ FreeType generator) | GameAssets | GameAssets | MenuScreen, WorldMapScreen | generator disposed after font creation; font disposed in `GameAssets.dispose` |
| `Pixmap terrainAtlasPixmap` | GameAssets | GameAssets | TileResolver (borrowed) | `GameAssets.dispose` |
| `Texture terrainAtlas` | GameAssets | GameAssets | TileResolver via Pixmap source | `GameAssets.dispose` |
| `Texture worldMap` | GameAssets (initial), replaced by `generateWorld` | GameAssets | WorldMapScreen | replaced texture disposed after the new one exists; final in `GameAssets.dispose` |
| `Texture menuBackground` | MenuArtworkGenerator | GameAssets | MenuScreen | `GameAssets.dispose` |
| `Stage` + hit actor + input processor | MenuScreen.show | MenuScreen | shared input multiplexer | `MenuScreen.dispose` |
| World map texture | TileResolver.resolve | caller (`GameAssets`) | WorldMapScreen | caller |

## Menu input ownership

- `MenuScreen.show` builds a `Stage(ScreenViewport())` with one hit-area actor and installs `InputMultiplexer(stage, keyboardInput)` (stage first).
- The stage owns the mouse path; the keyboard adapter owns Enter/Space activation, Backspace editing, Escape close and digit typing.
- `resize` recomputes the hit-area bounds from the same button geometry used for drawing; zero or negative sizes are ignored.
- Each `Main.showMenu` creates a new `MenuScreen`, so `show` runs once per instance on the supported path.

## GPU terrain subsystem (unchanged in this phase)

- `TerrainGpuResourceManager` is the sole owner of resident GPU handles and pre-allocation reservations, graphics-thread confined, with `TerrainGpuDevice` injection.
- `CpuTerrainMeshScheduler` and `FairTerrainUploadQueue` own CPU-side request state; `TerrainMeshLifecycle`/`TerrainRenderer` in `lwjgl3` own GL allocation, upload, replacement and disposal.
- The existing 29 renderer tests cover these CPU/fake-device policies; the GL qualification harness covers the actual menu/world texture path.
