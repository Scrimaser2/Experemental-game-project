# R12 pixel witnesses (AUD-55-02)

Test: `rendering/src/test/kotlin/com/dungeonMaster/generation/TilePainterWitnessTest.kt`
Pinned expectations: `rendering/src/test/resources/render-witness-plan.json`
(SHA-256 `fbb0953d8bbaf34a9d1fd998ba6a4a3a87bc46d7b1e2a028eef480a5b6f8a576`).

## Rule under test

R12: the rendering pipeline's presentation output is qualified by actual native Pixmap pixels.
The existing `RenderQualificationTest` pins whole-map digests for 19 cases; this test adds
*addressed* observations (cell, pixel, RGBA, 8x8 neighbourhood digest) for the seven required
groups plus overlap and no-overlap witnesses.

## Selection is independent of the final pixel

A witness is selected only by:

- predicates over immutable world inputs (biome, material weights, lake mask, river mask,
  landness), or
- real pass attribution:
  - a sentinel-filled blank map run through `TerrainTilePainter.drawTransitions` /
    `drawCoastlines` - only pixels the pass actually writes are eligible;
  - a second render with `hydrology.copy(riverPaths = emptyList())` - river pixels are exactly
    the differing pixels;
  - `LakeSurfaceMask.rasterize` - lake pixels come from the mask itself.

Expected RGBA and local digest are captured from the immutable baseline at `a6c99d69` and pinned.
The verify run re-renders and compares; it never recomputes expectations from the candidate map.

## Observations (all verified in this revision)

| Group | Case | Seed | Size | Cell | Pixel | Attributed features | Layer | Expected RGBA | Source of expectation | Actual | Result |
|---|---|---|---|---:|---|---|---|---|---|---|---|---|
| material | small-world-16-seed-1 | 1 | 16 | (2,2) | (80,80) | PLAINS, grass 0.3336 / dry 0.5448 / dirt 0.0512 / forest 0.0704 | base `MaterialTilePainter` blend | `147492ff` | baseline pin | equal | PASS |
| variants-a | small-world-16-seed-1 | 1 | 16 | (0,1) | (16,48) | COAST tile `e1fcfb23...` | base atlas variant blit | `917e63ff` | baseline pin | equal | PASS |
| variants-b | small-world-16-seed-1 | 1 | 16 | (1,1) | (48,48) | COAST tile `32b46e7e...` (same biome, different tile) | base atlas variant blit | `d3a572ff` | baseline pin | equal | PASS |
| transition | small-world-16-seed-1 | 1 | 16 | (0,1) | (0,56) | COAST, pixel attributed by `drawTransitions` | biome transition pass | `8b8552ff` | baseline pin | equal | PASS |
| coast | small-world-16-seed-1 | 1 | 16 | (0,0) | (0,0) | landness -0.2527, attributed by `drawCoastlines` | coastline shelf | `002b3bff` | baseline pin | equal | PASS |
| lake | small-world-32-seed-1 | 1 | 32 | (6,9) | (192,296) | lakeId 0, subcell (0,1) from `LakeSurfaceMask` | lake surface (4x mask) | `2b816cff` | baseline pin | equal | PASS |
| river | small-world-16-seed-1 | 1 | 16 | (2,1) | (75,52) | riverMask true, 2 river paths; differs from river-free render | river strokes | `6a6044ff` | baseline pin | equal | PASS |
| overlap | small-world-16-seed-1 | 1 | 16 | (2,1) | (88,56) | transition + coast attributed independently | multiple layers | `e3b487ff` | baseline pin | equal | PASS |
| no-overlap | small-world-16-seed-1 | 1 | 16 | (1,1) | (39,49) | no pass attributed, not a lake | base layer only | `b68e56ff` | baseline pin | equal | PASS |
| edge | small-world-16-seed-1 | 1 | 16 | (15,15) | (511,511) | bottom-right map corner 512x512 | base layer at border | `003345ff` | baseline pin | equal | PASS |

The local digest is SHA-256 over the 8x8 `getPixel` neighbourhood (clamped), so it is independent
of native channel order. `R12_WITNESSES_VERIFIED groups=10` is the passing run output.

`riverCells` alone is not accepted as river colour proof: the river witness pixel is selected by
the river-free differential, and its digest is pinned.

## Sensitivity (one-off copies, not committed)

Two independent mutations were run in a disposable detached worktree
(`phase3b4a56-work/fixtures/witness-mutation`), never in the candidate:

| Mutation | Observed failure | Evidence |
|---|---|---|
| `drawCoastlines` disabled | `witness groups not found in the fixed case list: [coast]` | `raw/pixel-witnesses/coast-disabled.log` |
| default transition row 21 -> 18 | `overlap: 8x8 local digest expected <9440f7e2...> but was <f178a318...>` | `raw/pixel-witnesses/transition-row-changed.log`, `raw/pixel-witnesses/transition-row-changed.junit.xml` |

Both failures are the intended assertion (the affected group), not a compile error or a missing
classpath. `TileResolverOwnershipTest` is unchanged and still runs, preserving ownership coverage
when a mutation is excluded.

## Reproduce

```sh
./gradlew :rendering:test --tests 'com.dungeonMaster.generation.TilePainterWitnessTest' --rerun-tasks --no-build-cache --no-daemon
```
