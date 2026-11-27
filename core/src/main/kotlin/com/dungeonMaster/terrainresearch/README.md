# Terrain Research

## Hierarchical terrain prototype (Phase 3A)

The isolated L0-to-L1 prototype is implemented in `HierarchyPhase3A.kt`; it does not connect to
game-facing generation. `RegionBounds` uses southwest-origin physical metres; L0 interpolation uses
the legacy endpoint grid, and regional samples use cell centres. Contracts carry stable river-edge,
catchment, lake, and destination identities. Regional detail is world-coordinate keyed (2 km/12 m
and 1 km/4 m peak bands), so the same physical point has the same detail independent of region order.

Run the report and starter artifacts into a new/empty output directory:

```bash
./gradlew :core:terrainHierarchyPhase3A -PresearchArgs='build/terrain-research/hierarchy-phase-3a'
```

The current engineering decision is **CONDITIONAL**. A constrained D8 corridor router routes paired
mandatory major-river ports and measures any upstream elevation raising. The pilot still rejects all
cases where regional water balance, port matching or lake routing is unresolved. Local tributaries,
complete catchment routing and full lake continuity are documented limitations. Run the focused
regressions with `./gradlew :core:test --tests com.dungeonMaster.terrainresearch.HierarchyPhase3ATest`.
The report includes the five-seed, ten-region pilot, predeclared gates and failure inventory.

`TerrainResearch` is a CPU-only collector in a package separate from the game-facing generation code. It calls the existing `NoiseFields`, `HydrologyResolver`, `BiomeResolver`, and `RiverGeometryResolver`; it does not introduce alternative terrain or hydrology algorithms. Production classes do not reference this package.

Run from the repository root:

```bash
./gradlew :core:terrainResearch
./gradlew :core:terrainResearch -PresearchArgs='--id=trial-01 --count=200 --out=build/terrain-research/trial-01'
./gradlew :core:terrainResearch -PresearchArgs='--id=paired --seeds=24301,17,7936 --out=build/terrain-research/paired'
./gradlew :core:terrainResearch -PresearchArgs='--report-from=build/terrain-research/terrain-baseline-v1'
```

Options are `--id`, `--count`, `--seeds` (comma-separated longs), `--out`, `--png=false` to skip diagnostics, and optional practical-effect thresholds such as `--min-effect-length_m=5000` or `--min-effect-axis_anisotropy=0.02`. The output directory must be missing or empty; this prevents accidental mutation of an existing baseline. The default set is the 200-seed arithmetic sequence `index * 7919 + 17` with the last seed replaced by 24301. The exact ordered set and canonical configuration are recorded in the output.

`manifest.json` carries schema and algorithm versions and SHA-256 `configHash`. Result schema 5 renames the window-averaged accumulation field to `mean_accumulated_runoff_m3_per_year`; it is routed annual runoff volume, not instantaneous discharge. The paired route sinuosity now compares each complete source-to-outlet route with the same D8 endpoints. Fixed-distance sinuosity windows remain descriptive measurements for each geometry independently. Do not compare changed fields directly with older schemas as if their semantics were unchanged. The manifest distinguishes generator configuration from implementation and records available Git, JVM, Kotlin, and source-hash metadata; unavailable Git metadata is JSON `null`. CSVs have fixed column ordering and explicit units in column names. All computation and PNG output use CPU APIs; no LibGDX graphics context is started. Diagnostics include seed 24301 and the minimum, median, and maximum land-fraction seeds selected from the experiment. Each has `rivers-raw.png`, `rivers-smoothed.png`, `rivers-side-by-side.png`, `river-direction-histogram.png`, and `river-sinuosity-comparison.png`.

## Multi-resolution hydrology benchmark (Phase 2D)

Run the 20-seed pilot first, then the full paired 200-seed matrix into a new output directory:

```bash
./gradlew :core:terrainResolutionResearch -PresearchArgs='--count=20 --out=build/terrain-research/resolution-phase-2d-pilot'
./gradlew :core:terrainResolutionResearch -PresearchArgs='--out=build/terrain-research/resolution-phase-2d'
```

The full run reads the exact ordered seed list from `terrain-baseline-v6-final/seeds.csv`, includes seed 24301, and evaluates R1/R2/R3 under both `FIXED_TERRAIN_SPECTRUM` and `SCALE_AWARE_DETAIL`. Options include `--seeds=1,2`, `--seed-file=...`, `--resolutions=175,350`, `--png=false`, and `--out=...`. Output directories must be missing or empty. The runner uses production Value Noise, D8, Priority-Flood, lake hypsometry, cascades and biomes. R2/R3 pass physical cell size through `HydrologyConfig`; minimum lake area preserves the R1 threshold of 12 km². The 1 GiB Java heap cap guards the 700² case. It writes checkpoint CSVs after every configuration, then paired bootstrap estimates and diagnostic PNGs.

Scale-aware detail adds structured value-noise bands with explicit physical wavelengths: 10.94 km at R2/R3 and 5.47 km at R3, with peak height amplitudes 43.75 m and 21.875 m. Four or more grid samples per wavelength are required. The R1 terrain path and all production defaults remain unchanged. `production-compatibility.csv` compares R1 fixed-spectrum hydrology counts with baseline v6; archived baselines are never rewritten.

Result schema 1 writes per-seed metrics, hydrological validation, performance, RPG proxy metrics, paired bootstrap comparisons, resolution × detail interactions, seed-24301 common-extent maps, and analysis charts under `build/terrain-research/resolution-phase-2d/`. A pilot report is explicitly labeled as such and is not a production promotion recommendation.

## D8 vs D-infinity flow (Phase 2C)

The experimental `DInfinityFlowRouter` uses Tarboton-style eight triangular facets, continuous angles in radians CCW from east, and at most two fractional receiver edges. It is isolated from production hydrology. Run a 20-seed pilot (always including control seed 24301) or the fixed Phase 2B 200-seed set into a new output directory:

```bash
./gradlew :core:terrainFlowResearch -PresearchArgs='--out=build/terrain-research/flow-phase-2c-pilot'
./gradlew :core:terrainFlowResearch -PresearchArgs='--full=true --out=build/terrain-research/flow-phase-2c-full'
./gradlew :core:terrainFlowPerformanceResearch -PresearchArgs='--out=build/terrain-research/flow-phase-2c-performance'
./gradlew :core:terrainPhase2BCompatibility -PresearchArgs='--out=build/terrain-research/flow-phase-2c-e-d8-compatibility'
```

The runner pairs D8 and D-infinity on one `NoiseFields` instance per seed/terrain. Terrain E uses the saved calibration coefficient `0.77466691`. Output includes per-seed metrics, paired bootstrap comparisons, performance summaries, validation, and gzip-compressed per-cell CSV (`flow-directions.csv.gz`, `fractional-edges.csv.gz`, `flow-accumulation.csv.gz`). Output is explicitly `FLOW_ONLY`: the production lake balance currently consumes D8 downstream and accumulation arrays, so no D-infinity lake, fractional-watershed, or river-network comparison is claimed. Output directories must be empty to protect earlier experiments.

## Comparative noise benchmark (Phase 2A)

Run a pilot, followed by the 200-seed paired experiment, into new output directories:

```bash
./gradlew :core:terrainNoiseResearch -PresearchArgs='--id=noise-pilot --count=20 --pilot=true --out=build/terrain-research/noise-pilot'
./gradlew :core:terrainNoiseResearch -PresearchArgs="--id=noise-benchmark-v4 --seeds=$(tail -n +2 core/build/terrain-research/terrain-baseline-v6-final/seeds.csv | cut -d, -f2 | paste -sd, -) --out=build/terrain-research/noise-benchmark-v4"
```

The task accepts `--count`, `--seeds=comma,separated,longs`, `--variants=VALUE_BASELINE,OPENSIMPLEX2,OPENSIMPLEX2_RIDGED`, `--climate-mode=controlled|coupled`, `--out`, `--png=false`, and `--pilot=true`. Variant names accept hyphens instead of underscores. The default is controlled climate. The output directory must be empty. This research result has its own schema version and does not overwrite baseline v6. It emits configuration, per-seed paired, spectral, summary, performance, failure, seed-list, manifest, report and CPU PNG diagnostic files.

OpenSimplex2 uses the already-declared SquidGrid 4.0.11 implementation (`com.github.yellowstonegames.grid.OpenSimplex2`, Apache-2.0); its research fBm has five normalized octaves at base frequency 2.4, lacunarity 2 and gain 0.5. The existing 0.15 domain warp and the production Value Noise path are preserved. Timing uses one warmup plus five repeats per seed/variant, reporting median and P95 over seed-level medians and resolver timing stages. The result schema and report document remaining limits, including the absence of radial PSD and coupled-climate comparison.

Angles in direction exports use screen coordinates (x right, y down): 0° east, 90° south, increasing clockwise. This is not a geographic bearing. Strahler order is calculated over the directed subgraph induced by `riverMask`, in source-to-outlet topological order; a cycle is an error. Self-intersection counts are per individual route and include only strict crossings between non-adjacent segment interiors. Shared downstream paths and normal confluence endpoints are not intersections. Smoothed subsegments map to their source D8 edge using the actual number of output subdivisions per source edge, rather than a hard-coded divisor. `HydrologyResolver` accumulates runoff as `runoff_mm_per_year * cell_area_m2 / 1000`, so the field is m³/year. Window mean accumulation is length-weighted over the geometry's own segments, including partial boundary segments.

The collector exports fixed-distance sinuosity windows, raw/smoothed direction histograms and paired bootstrap estimates. Window slope is evaluated only over each window: directed mean slope is `(height_start - height_end) / window_length`, and total elevation variation is `sum(abs(delta height)) / window_length`; intermediate heights are linearly interpolated along corresponding D8 edges. Window mean accumulated runoff is length-weighted over the same interval. Paired route sinuosity uses identical source-to-outlet D8 routes and endpoints; fixed-distance windows are descriptive only and are not paired. River length and anisotropy in the paired comparison remain route-based: common downstream edges are counted once for every source-to-outlet route. They are not unique-network measures and must not be interpreted as total unique river-network length. Terrain slope raster measurements use forward differences, not a central difference scheme. Limits are listed in the generated `report.md`: PSD and a numerical raster-gap measure are omitted; the five-run P95 is only a coarse estimate; heap is process-wide and allocations are not measured. Geometric depression volumes are computed to the Priority-Flood filled spill level; potential basins remain a separate production inventory.

## River topology audit (Phase 2E)

`TerrainTopologyAudit` replays the exact configuration list from a Phase 2D directory and independently follows each extracted terminal's production D8 downstream references. It writes endpoint inventory/classification, trace, and graph invariant CSVs into a separate empty directory; it does not modify production constants or archived experiments. Run:

```bash
./gradlew :core:terrainTopologyAudit -PresearchArgs='--source=build/terrain-research/resolution-phase-2d --out=build/terrain-research/topology-phase-2e-replay'
```

Do not treat the legacy `unexplained_river_endings` metric as a hydrology defect count. It is an extracted-river endpoint heuristic; hydrological validity requires tracing the underlying flow graph and checking lake/outlet semantics. Phase 2E promotion remains conditional until the replay, endpoint-level review, synthetic regressions, and full paired rerun complete.

## River topology validation (Phase 2E)

The Phase 2D aggregate `terminal` heuristic was replayed against production D8 and lake state. All 158 endpoints were supported lake connections (157 spilling lake inlets and one explicit endorheic sink); full traces ended at ocean (79), world boundary (76), or endorheic sink (3). The endpoint classifier now verifies lake membership and lake model overflow/outlet state before accepting an inlet. It is used by both resolution research metrics and river segment export.

The full paired 200-seed × 3-resolution × 2-detail benchmark completed 1,200/1,200 with zero failures. All terrain, basin, lake, river geometry, hydrology balance and suitability values exactly matched Phase 2D; only `unexplained_river_endings` changed, to zero. The independent D8 replay found zero invalid references, cycles, path-edge mismatches, invalid lake outlets, non-finite balances or long disconnected river fragments. A pre-existing minimum path length omits short raster fragments: every omitted cell joins an exported path or valid sink within at most three D8 steps.

The engineering decision is PASS for topology validation; R2 is eligible for additional production suitability review. Production remains 175² and no automatic promotion occurred. Full reports, manifests, endpoint traces, paired comparisons, performance comparison, synthetic test references and visual diagnostics are in `build/terrain-research/topology-phase-2e/`.

## Spatial stability and production resolution qualification (Phase 2F)

`Phase2FSpatial` provides research-only primitives in physical meters: the legacy endpoint sample transform, bilinear continuous interpolation, conservative physical-area categorical majority resampling, raster overlap/error metrics, geometric point/polyline distance, connected land components, segment crossing tests, many-to-many object overlap (preserving splits/merges), and weighted-graph shortest paths with explicit unreachable results. It does not alter production coordinate conventions or generation defaults. Synthetic analytical checks are in `Phase2FSpatialTest`.

Run the Phase 2F common-coordinate qualification with `./gradlew :core:terrainPhase2FResearch -PresearchArgs='--out=build/terrain-research/qualification-phase-2f'`. It reads the ordered 200 paired seeds from the Phase 2D archive by default; use `--count=1` for a pilot or `--seeds=...` to select explicit seeds. `--report-from=build/terrain-research/qualification-phase-2f` regenerates the fixed-seed 2,000-resample paired bootstrap summary; after the full export, `--diagnostics-from=build/terrain-research/qualification-phase-2f` selects minimum/median/maximum R1/R2 land IoU seeds and writes representative maps. Output directories must be missing or empty for a new run.

The runner generates R1/R2/R3 fixed-spectrum and scale-aware worlds and compares them on a 350×350 common physical grid over 350×350 km. Continuous elevation is bilinearly sampled; land, biome, lake and catchment classes use conservative area-majority resampling. The legacy endpoint coordinate convention remains intact. It emits land/elevation/slope/biome/coast metrics, many-to-many lake correspondence with 12–24 km² near-threshold and ≥1,000 km² large-lake classes, physically sized drainage catchments with local/regional/continental classes, river coverage/displacement, three documented 5 km movement profiles, one paired origin-destination per seed, route river crossings, threshold-grid settlement suitability and performance observations. Control seed 24301 receives common-extent maps and 80×80 km magnifications; `--diagnostics-from` adds typical/favorable/unfavorable seed maps. Explicit predeclared metric thresholds are stored in the report and manifest; no aggregate score is used.

Predeclared R2-vs-R1 gates are: land IoU ≥ 0.98; elevation MAE ≤ 25 m and RMSE ≤ 50 m; biome agreement ≥ 0.90; median/P95 coastline displacement ≤ 2/5 km; river coverage within 4 km ≥ 0.80; settlement-candidate IoU ≥ 0.75; and R2/R1 median generation time ≤ 2.0. Thresholds are evaluated independently, with paired-bootstrap CIs where emitted. These are research decision gates, not production gameplay rules.

The full 200-seed run completed 1,200/1,200 configurations. It concludes **KEEP_R1**: R2 fails the predeclared median 4 km river-overlap gate (0.638 vs 0.80), settlement-candidate stability gate (0.639 vs 0.75), and generation-time ratio gate (2.68× vs 2.0×). Terrain-mask agreement and elevation metrics pass their gates. The qualification report and manifest contain the paired CIs, worst-case seeds, visual cases and remaining limitations. Production remains at R1 (175²).

## Conservative lake accounting (Phase 3A.1b)

Phase 3A.1b introduces a validator-only `EffectiveHydrologyGraphV1` contract in `EffectiveHydrology.kt`. It is not connected to the production resolver. The current decision is **FAIL** because basin-member runoff replacement and effective cascade edge volumes remain unresolved. The isolated investigation output is `build/terrain-research/hierarchy-phase-3a1b/`; its report documents the accounting finding and marks unrun or unverified artifacts explicitly. Production remains at 175² and continues to use the legacy implementation.

## Regional partition integration (Phase 3A.1c)

`ConservativeRegionPartitioner` partitions an already resolved in-memory `EffectiveHydrologyGraphV1` and physical-cell inventory. It returns immutable ownership, physical boundary transfers, separate lake-accounting transfers, regional water ledgers and reusable `RegionalHydrologyContract` values. Mandatory river connections are derived from the resolved receiver graph. Accounting-only lake transfers are not physical rivers or regional ports. The integration does not alter production defaults; production remains on the legacy resolver at 175×175.

Run the five original reference seeds or the 20-seed R1 qualification into a new empty output directory:

```bash
./gradlew :core:terrainRegionalPartitionQualification -PresearchArgs='build/terrain-research/phase-3a1c-regional-replay reference'
./gradlew :core:terrainRegionalPartitionQualification -PresearchArgs='build/terrain-research/phase-3a1c-regional-qualification qualification'
```

Each global hydrology result is reused across 16 km / 32 km partitions and three construction orders. The final five-seed Python equivalence CSV, 20-seed qualification report and stage timings are archived under `build/terrain-research/hierarchy-phase-3a1c-20-seed-qualification-final-v2/`.

## Regional lake geometry and drainage refinement (Phase 3A.3)

Regional lake fragments reference the global lake ID, surface elevation, flooded parent fractions, accounting ownership, and authoritative spillway. They do not calculate a separate regional water level. Parent physical terms are split into land and lake precipitation/loss budgets before L1 allocation. The 250 m land grid remains unchanged; shoreline geometry uses a local 4× overlay (62.5 m subcells) restricted to each lake's fractional L1 footprint.

The contour area tolerance is derived from rasterization resolution rather than selected per lake: `area_error_bound = shoreline_length × cell_diagonal + π × (cell_diagonal / 2)²`, where `cell_diagonal = √2 × 62.5 m`. This bounds boundary-cell displacement and corner uncertainty at the fixed local overlay resolution. Each authoritative L1 flooded fraction is allocated as weighted subcell coverage in stable terrain-height and cell-ID order, preserving fractional area without rounding small flooded fractions to zero. Wetted subcells above the authoritative surface receive a separate bed-only correction to 1 cm below the surface; this is recorded and does not alter L1 land terrain, routing, or source budgets. Qualification exports measured subcell coverage, area discrepancy, the bound, original/refined bed values, and maximum wet-subcell terrain elevation. Features narrower than a 62.5 m subcell remain below the current geometric resolution and require a finer local overlay in later qualification.

For region `r`, the land/D8 residual is `Rr = local land precipitation − local land losses + physical imports + transit imports + measured routed lake spillway input + lake accounting inflow − physical/transit/accounting outflow − terminal discharge`; lake cells feeding a local spillway are intermediate and are excluded from terminal discharge. Measured local spillway input is reconstructed from routed lake inflow + local lake precipitation − local lake losses + imported lake accounting terms, then checked against authoritative overflow. For logical lake `l`, the balance is `Rl = local lake precipitation − local lake losses + terrestrial/imported river inflows + upstream lake inflows − downstream lake outflows − spillway discharge − supported storage change`; the existing model has no storage-change term unless explicitly represented. Regional accounting transfers reconcile ownership shares and are not physical discharge. A stitched group cancels every internal physical crossing and internal lake ownership transfer once. Do not sum lake water into the land residual a second time.

`RegionalLakeBoundaryValidator` compares global lake identity, authoritative surface, and fractional-grid wet-cell occupancy on adjacent shared region edges. `LakeSpillwayProfileValidator` checks that outlet profiles start at the authoritative surface and do not rise downstream. Positive and negative fixtures exercise both. The completed selected 14-transfer qualification reports 40/40 original rows, 142/142 support regions, 403/403 lake boundary checks, 19/19 stitched masks, 80/80 authoritative spillway-source reconstructions, and 26/26 assembled crossing elevation checks passing; all generated support regions are also checked in isolation and in three orders. The 17-row lake water ledger deliberately marks authoritative-graph-only rows `AUTHORITATIVE_GRAPH_TERMS_ONLY_REGIONAL_MEASUREMENT_INCOMPLETE`: this replay is not an all-world lake-catchment run. The fixed 62.5 m shoreline overlay, large bed-only corrections (up to 139.296 m), and a measured +381.2% Stage C regional-generation time versus the Phase 3A.2d baseline remain follow-up topics for Phase 3A.4. See the repository report `phase3a3-lake-contract-progress.md`, fixture mapping `phase3a3-fixture-matrix.md`, and generated replay README/CSVs under `build/terrain-research/phase3a3-final-qualification-20261127/`. Phase 3A.3 remains research-only; production generation and hydrology defaults are unchanged.
