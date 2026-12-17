# TerrainResearch contract characterization

Executable evidence on `1790b30` vs this continuation, 3 seeds (`24301,285101,229668`),
same `--id`, same options, isolated `--out`.

## Preserved contracts

| Contract | Evidence |
|---|---|
| `RESULT_SCHEMA=5`, `SIZE=175`, `CELL_METERS=2000.0`, `PAIRED_HEADER`, directions E..NE | `seeds.csv` / manifest equality |
| default id `terrain-baseline-v1`, count 200, PNG enabled | `TerrainResearchDecompositionTest` |
| seed formula `i*7919+17` and special `24301` replacement only when `24301 !in list && count == 200` | `TerrainResearchDecompositionTest` |
| explicit seed order preserved, duplicates rejected | `TerrainResearchDecompositionTest` |
| practical-effect ordering/validation, finite non-negative | `TerrainResearchDecompositionTest` |
| generator/config canonical text and hashes (`configHash=d912a36a...` identical in reference and candidate) | run logs |
| `implementationHash` over sorted `core/src/main` sources (production hash), Git HEAD/dirty state | manifest (declared volatile) |
| non-empty output refusal before publication | `TerrainResearchDecompositionTest` |
| `--report-from` requires `--report-out`, saved directory immutable | report-from runs; containment fixture |
| manifest written before seeds processing; seeds.csv stage order | `TerrainResearchDecompositionTest` |

## Compared artifacts (3 seeds)

PNG on: 42 files including 8 diagnostics PNG per visual seed (4 seeds → 32 PNG + 10 CSV/JSON/MD).
PNG off: identical minus diagnostics.
Practical effects run (`--min-effect-length_m=1.0 --min-effect-route_sinuosity=0.01`): config hash
`1270900b...` identical; artifacts equivalent.

All comparisons: EQUIVALENT under `tools/research/policies/terrain-research.json`
(`raw/comparisons/cmp-terrain.json`, `cmp-terrain-nopng.json`, `cmp-terrain-eff.json`,
`cmp-terrain2.json`). PNG files are compared as decoded RGBA pixels; CSV volatile columns are
limited to timing fields (`total_nanos`, performance stage timings, heap).

## Not run

- The full 200-seed default campaign (bounded comparison runs only; shipped defaults unchanged).
- Renderer/GPU diagnostics: not part of TerrainResearch (CPU AWT only).
