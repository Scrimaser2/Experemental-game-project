# Artifact schema and mode inventory

## Modes

| Mode | Owner | Command | Output | Deterministic |
|---|---|---|---|---|
| CPU native corpus capture | `RenderQualificationTest` (rendering test) | `RENDER_QUALIFICATION_CAPTURE=true RENDER_QUALIFICATION_OUTPUT=<dir> ./gradlew :rendering:test --tests '*RenderQualificationTest*native CPU render corpus*'` | one PNG per case plus `cases.json` | yes, exact RGBA |
| CPU native corpus verification | `RenderQualificationTest` | `RENDER_QUALIFICATION_OUTPUT=<dir> ./gradlew :rendering:test --tests '*RenderQualificationTest*'` | PNGs plus pass/fail against the pinned plan | yes, exact RGBA |
| Landness properties | `TileResolverLandnessTest` | part of `:rendering:test` | JUnit result only | yes |
| GL runtime qualification | `GlRuntimeQualification` (lwjgl3 test main, JavaExec) | `./gradlew :lwjgl3:glRuntimeQualification -PglQualificationOutput=<dir>` | framebuffer PNGs plus `gl-runtime-report.json` | frames marked deterministic; time-seed frame excluded |
| Independent PNG comparison | `tools/compare_png.py` | `python3 tools/compare_png.py compare A.png B.png` | JSON equality report | yes |

## CPU plan schema (`render-qualification-plan/1`)

- `schema`, `planId`, `environment` (`os`, `arch`, `jvm`, `gdx`).
- `atlas`: file `sha256`, `width`, `height`, canonical `rgbaSha256`.
- `cases[]`: `id`, `kind` (`full-map` or `small-world`), `size` (cells), `seed`, `width`, `height`, `rgbaSha256`, `pngSha256`, `worldInputSha256`, `features` (biome cell counts, `lakes`, `lakeCells`, `riverPaths`, `riverCells`).

Full maps use the production `WorldGenerationPipeline()` (5600 map / 32 tile = 175 cells) and therefore render 5600x5600 pixels. Small-world fixtures use `WorldModelGenerator(size)` for sizes 3, 8, 16, 32 and 48; they are explicitly targeted fixtures, not a replacement for the full source-sized maps. Sizes 32 and 48 contain lakes and rivers; all ten biome kinds appear across the corpus.

## GL report schema (`gl-runtime-qualification/1`)

- `failed`, `window` (logical and backbuffer size), `gl` (`vendor`, `renderer`, `version`).
- `glErrors[]` - any nonzero `glGetError` fails the run.
- `captures[]`: `id`, `width`, `height`, `pngSha256`, `deterministic`, sampled `colorSamples`.
- `events[]`: frame, event, detail - includes key handling results, clicks, resize, camera movement, texture handles, seed observations and disposal facts.

## Case IDs

- CPU: `small-world-<size>-seed-<seed>` for the 15 fixtures, `full-map-seed-<seed>` for 24301, 285101, 229668 and 57808 (`0xE1D0`).
- GL: `01-menu-initial`, `02-seed-dialog`, `03-seed-dialog-typed`, `04-world-first`, `05-world-panned`, `06-world-resized`, `07-menu-returned`, `08-menu-dialog-after-return`, `09-world-time-seed` (nondeterministic), `10-menu-final`.

## Harness revisions (recorded, byte-identical across worktrees at each run)

| Harness | SHA-256 | Used for |
|---|---|---|
| `RenderQualificationTest.kt` | `5c9109dd95f18e065a46e429b245f56d25bb629dd37c05cd0db3e9b4d223502c` | reference baseline capture A/B |
| `RenderQualificationTest.kt` | `65e06d062cd6cbe8b4aa04a8c522885bb0bcced245f676f97f0db5a758ab50b999` | candidate verification and the comparator-control fix; case definitions unchanged |
| `GlRuntimeQualification.kt` | `ca117b681d98204d6e381398b39b8e62eb1362c4e0fde33ec7d802604655b5d4` | final reference and candidate GL runs |

## Immutability

The pinned plan is a test resource (`rendering/src/test/resources/render-qualification-plan.json`) committed with the tests. Captures are written to an external output directory; the test never rewrites the pinned resource. Adding cases requires appending a new plan and running both reference and candidate, preserving the old comparison.
