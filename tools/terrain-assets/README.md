# Terrain material pipeline

The runtime atlas is a deterministic 16-column grid of 32px regions described by `assets/sprites/terrain_atlas.json`. `TileResolver` uses those rows directly; water depth bands and biome transitions remain driven by the existing world fields and masks. Plains use visual-only climate-aware weights for base grass, dry grass, soil and a narrow forest-floor influence. The material weights are deterministic and do not change biome IDs or hydrology.

## Build

Run `./gradlew :lwjgl3:generateTerrainAtlas`. The Kotlin `TerrainAtlasGenerator` imports source sheets, samples the grass, dry-grass and dirt AI sources into 16 deterministic crops, downsamples with LibGDX Pixmap's nearest-neighbor draw, and matches opposing 4px tile borders. It writes the runtime atlas and previews. If the base grass source is absent, the generator falls back to the original plains material.

Run `python3 tools/terrain-assets/validate.py` to check PNG headers, dimensions, color channels, manifest row bounds, and non-overlapping regions. `./gradlew :core:test :lwjgl3:classes` runs the project regression suite and the desktop compile; the 200-seed hydrology test is part of `core:test`.

Artifacts:

- Runtime atlas: `assets/sprites/terrain_atlas.png`
- Region manifest: `assets/sprites/terrain_atlas.json`
- Reproducible built atlas: `assets/terrain/atlas/terrain_atlas.png`
- Grass variants and 3x3 repetition: `assets/terrain/atlas/grass_base_variants.png`, `assets/terrain/atlas/grass_base_tiling_3x3.png`
- 27-row material contact sheet: `assets/terrain/atlas/materials_contact_sheet.png`
- Same-seed CPU render, material distributions, biome transition crops and representative water crops: `diagnostics/terrain-assets/`

The grid atlas uses fixed-size non-overlapping regions and nearest-neighbor sampling. The current atlas has no alpha gutters; adding a free-rotation/packed atlas is not required for this tile grid. New AI materials must be reviewed in the previews before adding them to the manifest as active.
