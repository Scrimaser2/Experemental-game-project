# Source metrics - Phase 3B.4a.5.3

Measurement definitions are identical before/after: physical lines (`wc -l`) of the named
files at `b16fdeb` vs the final tree, plus Detekt findings under the unchanged config.
Cognitive/cyclomatic values are quoted only where the retained XML measured them (baseline);
after refactoring the claim is the binary "0 findings at the same thresholds", not invented
per-method numbers. A missing warning is never reported as an exact complexity value.

## Per-file physical lines (baseline -> final)

| File | Baseline | Final | Notes |
|---|---:|---:|---|
| generation/BiomeResolver.kt | 69 | 113 | shoreline + aquatic workspace in-file |
| generation/ConservativeLakeSolver.kt | 152 | 202 | sweep workspace + selector in-file |
| generation/NoiseFields.kt | 186 | 238 | TerrainNoiseSampler in-file |
| generation/HydrologyResolver.kt | 495 | 145 | stages extracted to new file below |
| generation/LegacyHydrologyStages.kt | 0 | 566 | new: flood, D8, land budget, depressions, basins, lake cascade, river tracer |
| geography/GlobalHydrologyGraph.kt | 229 | 144 | construction extracted |
| geography/GlobalHydrologyGraphConstruction.kt | 0 | 144 | new |
| geography/ConservativeRegionPartitioner.kt | 478 | 485 | issue collectors extracted in-file |
| terrainresearch/IndependentLakeWaterBalance.kt | 117 | 132 | 3 helpers in-file |
| geography/ConstrainedRegionalRouter.kt | 76 | 127 | conditioning outcome + search workspace |
| geography/RegionalDrainageResolver.kt | 55 | 36 | facade over grouped input |
| geography/regionalstage/AdaptiveRegionalRefinement.kt | 310 | 422 | grouped contracts + connector router + conditioning passes |
| geography/regionalstage/ConflictAwareRegionalRouter.kt | 135 | 229 | search/route-set workspaces |
| geography/RegionalLakeFootprint.kt | 136 | 181 | coverage accumulator |
| geography/RegionalLakeGraph.kt | 145 | 175 | ordered validation stages |
| geography/RegionalLakeShoreline.kt | 591 | 784 | flood search, interior selection, boundary validation, rasterization workspaces |
| geography/HierarchyPhase3A.kt | 228 | 339 | contract extractor workspace in-file |
| terrain/GameplayTerrainSurface.kt | 291 | 294 | per-cell grid sample extraction |
| terrainresearch/Phase2FSpatial.kt | 171 | 252 | movement search workspace |
| terrainresearch/RegionalRiverMetrics.kt | 118 | 151 | graph/tributary stages |
| geography/RegionalTerrainSnapshot.kt | 138 | 60 | detacher extracted |
| geography/RegionalTerrainResultDetacher.kt | 0 | 110 | new |
| geography/regionalstage/RegionalTerrainGenerator.kt | 500 | 46 | coordinator only |
| regionalstage/RegionalRegionPreparation.kt | 0 | 110 | new stage |
| regionalstage/RegionalLakeDestinationAssembly.kt | 0 | 206 | new stage |
| regionalstage/RegionalRoutingEmbeddingStage.kt | 0 | 149 | new stage |
| regionalstage/RegionalDrainageFeedbackStage.kt | 0 | 119 | new stage |
| regionalstage/RegionalFlowEvidenceStage.kt | 0 | 180 | new stage |
| regionalstage/RegionalQualificationAssembly.kt | 0 | 108 | new stage |

Subsystem honesty check (prompt Section 10): the legacy global-generation subsystem grew in
total lines (HydrologyResolver stages carry KDoc/ownership documentation and explicit
result types), but every method is now under all thresholds and the former LargeClass
coordinator is 145 lines. Regional generator orchestration: former monolith 500 lines in one
object -> coordinator 46 lines plus six stage files totalling 872 lines; complexity is
distributed across real stage boundaries, not hidden - each stage file is individually
Detekt-clean and its methods are under thresholds (verified by full-task detektMain = 0).

Verification-infrastructure size changes (AUD-52-09): `tools/architecture/bytecode_checks.py`
492 -> ~980 lines (Code walker, class references, schema validation, identity dedup);
new `tools/architecture/internal_inventory.py` (~280 lines) replaced ~25 lines of Groovy
regex inside `core/build.gradle`; new unit tests `test_bytecode_checks.py` +
`test_internal_inventory.py` (29 tests). `core/build.gradle` net growth is fixture additions
for the new controls, recorded in `audit-52-remediation.md`.
