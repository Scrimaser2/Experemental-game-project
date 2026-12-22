# Native CPU pixmap characterization

Reference: `b7e21204e3d6901b349fd11a35402ae1c603f631` (untouched worktree). Candidate: `phase3b4a55-rendering`. Both run the byte-identical harness against the same tracked atlas (`assets/sprites/terrain_atlas.png`, file SHA-256 `2a2e1046...`, 512x864, decoded RGBA SHA-256 `c33085dd...`).

Path under test: the real `TileResolver.resolvePixmap` (internal) fed by the production `WorldGenerationPipeline()` for full maps and by `WorldModelGenerator(size)` for targeted small-domain fixtures. No AWT rewrite and no synthetic grid is used as an oracle; `WorldDiagnosticsTest` remains a separate AWT artifact export and is not treated as a native oracle.

## Immutable plan (`render-qualification-plan/1`)

Captured from the untouched baseline before any production edit. Plan SHA-256 `df1ca9984b386066cf26c6191b522b8c224161fba5d17c750b534f900385bc26` (identical to the test resource). Two independent baseline runs (A and B) produced identical `rgbaSha256`, `pngSha256` and `worldInputSha256` for all 19 cases.

| Case | Kind | Cells | Seed | Output | Lakes | River paths | Canonical RGBA SHA-256 |
|---|---|---:|---:|---|---:|---:|---|
| `small-world-3-seed-1` | small-world | 3 | 1 | 96x96 | 0 | 0 | `9e7970d821587348b37e59da...` |
| `small-world-3-seed-7` | small-world | 3 | 7 | 96x96 | 0 | 0 | `c1d9556292bd02112ae6325f...` |
| `small-world-3-seed-42` | small-world | 3 | 42 | 96x96 | 0 | 0 | `212ea9e4179e69e952429930...` |
| `small-world-8-seed-1` | small-world | 8 | 1 | 256x256 | 0 | 0 | `36c0ec8a0182e791ec170e04...` |
| `small-world-8-seed-7` | small-world | 8 | 7 | 256x256 | 0 | 0 | `bd4c93743d1c9100bb892d78...` |
| `small-world-8-seed-42` | small-world | 8 | 42 | 256x256 | 0 | 0 | `3c1124830a029e587e03f15f...` |
| `small-world-16-seed-1` | small-world | 16 | 1 | 512x512 | 0 | 2 | `422e8e23721e4e42c699c1dd...` |
| `small-world-16-seed-7` | small-world | 16 | 7 | 512x512 | 0 | 1 | `2aab53f47da558b2f3688c9f...` |
| `small-world-16-seed-42` | small-world | 16 | 42 | 512x512 | 0 | 0 | `19361d9b49249e281e0a125c...` |
| `small-world-32-seed-1` | small-world | 32 | 1 | 1024x1024 | 4 | 7 | `555d944f93c7c383a3c78d65...` |
| `small-world-32-seed-7` | small-world | 32 | 7 | 1024x1024 | 2 | 6 | `de273e5f92a48e2228420a9f...` |
| `small-world-32-seed-42` | small-world | 32 | 42 | 1024x1024 | 1 | 3 | `b4bc21688a6ba22c90100192...` |
| `small-world-48-seed-1` | small-world | 48 | 1 | 1536x1536 | 10 | 12 | `7635ecf561ea134703c8a28d...` |
| `small-world-48-seed-7` | small-world | 48 | 7 | 1536x1536 | 3 | 14 | `3854bec5456641d48553e3b2...` |
| `small-world-48-seed-42` | small-world | 48 | 42 | 1536x1536 | 2 | 3 | `13cbd03f49949b2d5d1e02a7...` |
| `full-map-seed-24301` | full-map | 175 | 24301 | 5600x5600 | 52 | 36 | `015126b7477b421ffd35da13...` |
| `full-map-seed-285101` | full-map | 175 | 285101 | 5600x5600 | 4 | 8 | `0fd4df02fe0c1aba5f834c1b...` |
| `full-map-seed-229668` | full-map | 175 | 229668 | 5600x5600 | 103 | 53 | `fc827fc43cdb5c444b574f37...` |
| `full-map-seed-57808` | full-map | 175 | 57808 | 5600x5600 | 61 | 42 | `0f70bcf43a1480d9a9ab8029...` |

The full corpus therefore covers 10 biome kinds, lakes, rivers, coastlines and material transitions at source scale; the small fixtures add boundary-stressing grid sizes 3, 8, 16, 32 and 48 with actual lakes and rivers at 32/48.

## Comparison result

- Candidate run: all 19 cases verified against the plan (exact canonical RGBA, PNG receipt and world-input digest). No missing or extra case.
- The candidate wrote its own 19 PNG captures (`runs/impl-capture-a`); all 19 PNG files are byte-identical to the reference captures, not merely equal after decoding.
- Independent Python standard-library decoder reproduced every digest from the reference PNGs (15 small worlds and all four 5600x5600 maps), without using the JVM hasher.
- Renderer did not mutate domain state: the world-input digest (fields, biomes, hydrology arrays, river paths, lake and basin cells) is identical before and after every render, and the borrowed atlas digest is unchanged and undisposed.

## Negative controls

Executed in `RenderQualificationTest` against real renderer output and, independently, with `tools/compare_png.py selfcheck` against real PNG files: one-pixel channel mutation (N01), swapped rows (N02), wrong resolution (N03), missing capture (N04) and stale receipt (N05) are all rejected. A control that did not reject fails the test.

## Boundaries

- The four mandatory full-map seeds are explicit characterization seeds for this phase; they are not a claim over the full research corpus and they do not re-qualify hydrology science.
- PNG metadata is not compared; decoded pixel values are.
- Small fixtures are supporting targeted evidence, never a replacement for the full source-sized maps.
