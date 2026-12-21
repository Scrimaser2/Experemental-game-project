# Phase 2B current characterization (reconstructed archive)

Date: 2026-12-21. Historical authentication is a separate question
(`historical-input-disposition.md`).

## Inputs (regenerated at `1790b30`, source-defined recipe)

`noise-phase-2b-regen` was produced by `:core:terrainNoiseResearch` with
`--count=200 --pilot=false --png=false` and the default A–F variants. Independently
computed SHA-256 of the six inputs and the generator manifest:

| File | SHA-256 |
|---|---|
| evaluation-seeds.csv | `901e8672e0f6dbae4d9587ff3bcaa00be7cc37344eed85d59b22fc58248967ff` |
| hydrology-validation.csv | `20430133303384824bdb1566930f28c83bfbe0df41fd4b41a605443296097fdf` |
| basin-metrics.csv | `694e2d1120bec42fd52d3f941c9343c2e8a6c918fcdcfae1e619d59e2dd970f7` |
| lake-metrics.csv | `3e92fddbd2c51086ab0be5f8db562afdccdc2a32bd534f5ad8b1e19b0fef5d09` |
| depression-metrics.csv | `e60c894e1017332c1fd96ffe47512acad51530f4457e8168c1bcf3e19218199a` |
| river-network-metrics.csv | `8a55d811fd9c00050b4eabe650d3f004ce1a3af01806857d19d1ef697ee2edca` |
| manifest.json (generator) | `2f71571108af554d2f00eb5fdd716e2f10b919ee889bf4424cae9d2274af7c3b` |

`evaluation-seeds.csv` has 200 unique seeds in the exact source order
`i*7919+17` for i=0..199 with the final seed replaced by 24301; verified
independently (`17, 7936, …, 1567979, 24301`).

## Contract (verified in source)

N=175, cell 2000.0 m, elevation range 3500 m, terrain
`SIMPLEX_PRODUCTION_CALIBRATED`, climate `CONTROLLED`, coefficient `0.77466691f`,
routing `PRODUCTION_D8`, tolerance `max(1e-3, abs(expected)*1e-8)`.

## Actual compatibility result

`:core:terrainPhase2BCompatibility` was run on the reference (`1790b30`) and the
candidate (`c1dba86`) with the same staged inputs.

- Candidate exit 0: log line `E-D8 Phase 2B compatibility passed: 350017 per-seed
  checks across 200 seeds`. Manifest: `status=PASS`, `seedCount=200`,
  `checkCount=350017`, `failureCount=0`, `implementationHash=6719a4db…`.
- Reference exit 1 **after the scientific CSV rows were written**: post-processing
  reads the hard-coded `core/src/main/kotlin/.../TerrainPhase2BCompatibilityResearch.kt`,
  which does not exist at `1790b30` (the file is under `core/src/research`). The log
  records the exact `FileNotFoundException` and Gradle `BUILD FAILED`. This is a
  process failure of stale path handling, not a scientific mismatch.
- The two scientific outputs are **byte-identical** between reference and candidate:
  `phase-2b-e-d8-compatibility.csv` SHA-256
  `894f2dac0809f2aa658b5a11c227c079b08a34a832706b6a020dc0b8d6ec1de2` and
  `input-hashes.csv` SHA-256
  `556b98417db1646f58945da545e9d3ae31070133d612c6f39d0b172beefb9d36` on both sides.
- Category counts (generated from the 350,017 rows, all status PASS): basins 124,662;
  depressions 62,331; lakes 161,224; hydrology-validation 1,400; river-network 400.

## Classification

Scientific characterization: **PASS** (exact CSV equality, 350,017 checks, 0
failures, tolerance unchanged; no performance claim). Historical authentication:
**BLOCKED** (no authentic original 200-seed archive; H01 external). The reference
process failure is preserved honestly and not counted as a raw process PASS.
