# Refactoring checkpoint ledger - Phase 3B.4a.5.3

Starting HEAD: `b16fdeb72e9c53bf800bb3f123fd1069336c1613` (matches the expected starting revision).
Every slice was verified with unchanged Detekt configuration (`docs/architecture/detekt.yml`), the
global/regional differential fingerprints and the architecture gates before commit.

| Checkpoint | Source revision | Changed components | Original findings | Resolved | New findings | Main remainder | Verification | Commit |
|---|---|---|---|---:|---:|---:|---:|---|---|
| A0 | b16fdeb + working tree | `tools/architecture/bytecode_checks.py`, `internal_inventory.py`, `deterministic-policy.json`, `core/build.gradle`, `build.gradle`, `GameplayTerrainSurfaceTest.kt` | 0 targeted | - | 0 | 92 | `architectureCheck` PASS; analyzer unit tests 59 PASS; Python+compiled fixtures extended (nano method site, allowlisted-owner second field, class-literal helper, open internal class) | `cb0d59d` |
| B | cb0d59d + working tree | `generation/BiomeResolver.kt`, `ConservativeLakeSolver.kt`, `NoiseFields.kt`, `HydrologyResolver.kt`, new `generation/LegacyHydrologyStages.kt` | 23 | 23 | 0 | 69 | `:core:test` 288 PASS, `:core:researchTest` 86 PASS; global 18/18 `3f66bda9...`; regional 163/163 `0305a74f...`; Legacy candidate observations byte-identical (32,003,590 bytes, `aadaa5d1...`); ARCH-015 gate PASS; internal API gate PASS | `881e5d6` |
| C | 881e5d6 + working tree | `terrainresearch/IndependentLakeWaterBalance.kt`, `geography/GlobalHydrologyGraph.kt`, new `geography/GlobalHydrologyGraphConstruction.kt`, `geography/ConservativeRegionPartitioner.kt` | 8 | 8 | 0 | 61 | Global/regional fingerprints exact; focused graph/partition/lake tests PASS | `728d255` |
| D | 728d255 + working tree | `ConstrainedRegionalRouter.kt`, `regionalstage/ConflictAwareRegionalRouter.kt`, `RegionalConflictAwarePathSearch.kt`, `RegionalTransitSegmentRouter.kt`, `AdaptiveRegionalRefinement.kt`, `RegionalAdaptiveTransitResolver.kt`, `RegionalDrainageRepairCoordinator.kt`, `RegionalTypedTransitResolver.kt`, `RegionalIncomingPortConnector.kt`, `RegionalDrainageResolver.kt`, `RegionalDrainageResolution.kt`, call sites + tests | 17 | 17 | 1 (immediately eliminated: `AdaptiveRegionalRefinement.TypedConnectorRouter.route` MCC 18 -> split) | 44 (raw 45 incl. one G-lineage LongMethod growth) | `:core:test` PASS; global/regional fingerprints exact; per-file Detekt 0 | `783ebf4` |
| E | 783ebf4 + working tree | `geography/RegionalLakeFootprint.kt`, `RegionalLakeGraph.kt`, `RegionalLakeShoreline.kt`, call sites + tests | 20 | 20 | 0 | 24 | Focused shoreline/lake tests PASS; global/regional fingerprints exact; full detektMain re-run = 24 | `1982aa0` |
| F | 1982aa0 + working tree | `geography/HierarchyPhase3A.kt`, `terrainresearch/Phase2FSpatial.kt`, `terrainresearch/RegionalRiverMetrics.kt`, `terrain/GameplayTerrainSurface.kt` | 19 | 19 | 0 | 5 | Focused hierarchy/spatial/metrics/terrain tests PASS; fingerprints exact | `c50cae5` |
| G | c50cae5 + working tree | `geography/regionalstage/RegionalTerrainGenerator.kt`, `geography/RegionalTerrainSnapshot.kt` + 6 new stage files + detacher | 5 | 5 | 0 | **0** | Generator/snapshot/provider/request-order tests PASS; fingerprints exact; full `:core:detektMain` exit 0 | `3e65efc` (+`d1dab3b` policy sites) |

Notes on finding lineage:

- B: no finding moved to another file unaccounted; `HydrologyResolver` LargeClass removed by distributing
  coherent stages into `LegacyHydrologyStages.kt`; all 23 baseline identities resolved with no replacement.
- D: the only regression was a new `CyclomaticComplexMethod` in a new helper (`TypedConnectorRouter.route`,
  MCC 18); it was split before the checkpoint verification and does not remain. `RegionalTerrainGenerator.generate`
  LongMethod remained on the same lineage and grew by 3 lines when a 12-argument call was replaced by the grouped
  input contract; it is a Checkpoint G target and was not counted as progress.
- E: `RegionalLakeShoreline.kt` 14 findings resolved by responsibility extraction (measured flood,
  deep-interior selection, boundary validation, rasterization/publication).
