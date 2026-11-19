# Terrain Research — Phase 2D: Multi-Resolution Hydrology Benchmark

Generated: 2026-11-16. Completed 20-seed set: 120/120 configurations; 0 failed. This is a pilot unless all 200 seed configurations complete.

## Measured Facts

R1/R2/R3 represent the same 350 km × 350 km domain at 2,000/1,000/500 m cells. R3 has 16× R1's cells. Fixed-spectrum resamples the same production Value Noise function. Scale-aware mode adds a 10.94 km wavelength band at R2/R3 (amplitude 43.75 m peak) and a 5.47 km band at R3 (21.875 m peak). Frequencies remain at least four samples per wavelength.

| Mode | Grid | Land fraction | Basins | Depressions | Lakes | River network km | Drainage density km/1000 km² | Annual runoff m³ |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| FIXED_TERRAIN_SPECTRUM | 175² | 0.52744163 | 439.90000000 | 114.60000000 | 65.45000000 | 658.84922754 | 5.37836104 | 26807433575.25669500 |
| FIXED_TERRAIN_SPECTRUM | 350² | 0.52901714 | 865.05000000 | 161.45000000 | 67.00000000 | 742.46608897 | 6.06094767 | 26865876938.01402300 |
| FIXED_TERRAIN_SPECTRUM | 700² | 0.52980786 | 1722.80000000 | 177.05000000 | 66.85000000 | 760.50210627 | 6.20818046 | 26894552455.74975000 |
| SCALE_AWARE_DETAIL | 175² | 0.52744163 | 439.90000000 | 114.60000000 | 65.45000000 | 658.84922754 | 5.37836104 | 26807433575.25669500 |
| SCALE_AWARE_DETAIL | 350² | 0.52901714 | 866.15000000 | 161.80000000 | 66.85000000 | 730.18730471 | 5.96071269 | 26865876938.01402300 |
| SCALE_AWARE_DETAIL | 700² | 0.52980786 | 1722.40000000 | 175.25000000 | 68.25000000 | 745.33532778 | 6.08437002 | 26894552455.74975000 |

## Statistical Results

Paired comparisons use the same seeds; 2,000 paired-bootstrap resamples use fixed seed 24301. See `paired-comparisons.csv` for means, medians, 95% intervals, relative effects and correlations. `resolution-interactions.csv` separates the R1→R2 detail-mode interaction. No aggregate quality score is calculated.

## Hydrological Validation

Land water balance is computed with annual mm converted by cell area to m³/year. R1 uses the unchanged 18,000,000 m³/year river threshold and three-cell minimum lake area. R2/R3 scale minimum lake area to the same 12 km² physical threshold. The hydrology resolver's land budget should close by construction; lake/cascade residual exports are reported separately. Existing fixed FLAT_EPSILON is retained and therefore may affect tiny reliefs more at fine cell sizes.

## Performance

`performance.csv` contains stage timers, time per cell, thread allocated bytes where the JVM exposes them, used-heap delta and GC counters. Heap delta is process-wide and coarse; PNG rendering is excluded. Stage timings exposed by current code: noise, Priority-Flood, D8, accumulation, watersheds, depression/basin processing, lake/cascade, river network, biomes and total pipeline.

## Visual Comparisons

Seed 24301 CPU diagnostics are under `diagnostics/seed-24301/{fixed-spectrum,scale-aware}/r{175,350,700}/`. They use common 350×350 px image extents and identical color mapping.

## RPG Suitability

Exploratory walkable-land proxy uses an eight-neighbor physical slope cutoff of 0.12; water proximity uses 3 km; settlement candidate cells satisfy both. These are research heuristics, not game rules.

## Limitations

- The legacy normalized endpoint coordinate convention is intentionally retained for R1 compatibility; cell area still uses extent/grid size. It is not a cell-center sampling convention.
- `minimumLakeAreaCells` is physically scaled, but the production lake model retains its resolution-sensitive topology and technical flat epsilon.
- Water balance outputs from the present resolver do not expose every world input/output/storage term requested by the brief.
- Basin and depression metrics are inventory counts, not spatially matched basins. River geometry sinuosity/anisotropy windows and explicit common-scale overlap maps are not yet part of this runner.
- Full 200-seed evaluation is performed only when invoked with the full seed file and adequate memory/time. A 20-seed pilot is not treated as the full matrix.

## Engineering Recommendation

No production resolution promotion is made from a pilot. The decision requires the full paired evaluation, successful water-balance and river-ending checks, visual review, and CPU/RAM review. Current production remains 175² D8 with production Value Noise.
