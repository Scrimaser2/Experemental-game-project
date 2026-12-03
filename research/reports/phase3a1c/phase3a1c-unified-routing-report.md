# Phase 3A.1c unified spatial hydrology routing

## Result

**Complete for the requested implementation and five-seed validation.** The conservative resolver and effective graph now use one shared receiver raster for drainage inside depressions. The graph preserves the physical path from dry depression cells through internal terrain to flooded lake cells; lake overflow continues through its spill receiver. External terrain keeps the existing Priority-Flood D8 routing.

## Resolution

The mismatch came from two independent routing interpretations. The resolver previously assigned runoff to the first geometric candidate basin reached by legacy D8, while the graph could send dry basin cells straight to a lake even when their path did not reach flooded terrain. The resolver now builds deterministic downhill receivers on original terrain within each depression; internal minima drain toward the basin outlet. It solves lake states over elevation events and accepts only states whose flooded cells match the routed equilibrium. The resulting receiver array is also serialized in `EffectiveHydrologyGraphV1` and used to build and validate spatial paths.

For seed 31693, cell 18714 in lake basin 77 has original elevation 1478.144 m, filled elevation 1486.451 m, and flooded fraction 0. Its legacy filled-surface D8 path bypassed wet terrain. The shared internal route is `18714 → 18713 → 18712`, reaching flooded cell 18712 and lake 77. The spatial validator now checks receiver adjacency and that lake-bound paths end in cells assigned to the destination lake. A balanced negative-control graph with swapped lake destinations is rejected.

## Validation

The replay ran the required seed order: 31693, 229668, 24301, 871107, 285101. All five returned `PASS`, with zero unresolved equilibria, zero unsupported spatial paths, and valid spatial audits. Across all seed/lake reconciliation rows, the maximum absolute solver-versus-graph inflow delta is 3.73×10⁻⁹ m³/year. The largest global residual is 2.29×10⁻⁵ m³/year and the largest node residual is 2.38×10⁻⁵ m³/year.

The executable synthetic terrain coverage includes partial flooding, internal routing that bypasses filled-surface D8, dry catchment contributions, spilling and non-spilling lakes, a dry depression with no active lake, partially flooded throughflow cells, and a negative control for wrong lake destinations. Small fixtures exercise resolver and graph integration; the full seed replay additionally exercises external inflow and lake-to-lake routing through raster drainage nodes.

Checks completed:

- Focused `ConservativeHydrologyTest` suite: passed.
- Full `:core:test` suite: passed.
- `:core:terrainHierarchyPhase3A1bImplementation` five-seed replay: all passed.
- No prohibited benchmark or regional qualification was run.

## Artifacts

Replay outputs are under `build/terrain-research/hydrology-phase3a1c-final-verified/`: `seed-summary.csv`, `spatial-path-validation.csv`, `global-water-balance.csv`, `lake-accounting-reconciliation.csv`, `representative-basin.csv`, and compressed `effective-spatial-flow-paths.csv.gz`. The implementation-generated summary is `implementation-report.md` in that directory.
