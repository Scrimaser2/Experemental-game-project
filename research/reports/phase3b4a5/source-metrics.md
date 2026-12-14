# Source metrics (baseline measurement)

Measurements come from the same Detekt 2.0.0-alpha.3 configuration used for acceptance
(`docs/architecture/detekt.yml`). They are the maximum reported value per file, not estimates
inferred from the absence of a finding.

## Production core hotspots (`core/src/main`)

| File | Physical lines | Max cyclomatic | Max cognitive | Longest method (LOC) |
|---|---:|---:|---:|---:|
| `geography/RegionalLakeShoreline.kt` | 591 | 66 | 102 | 100 |
| `geography/RegionalTerrainGenerator.kt` | 631 | 37 | - | 450 |
| `generation/HydrologyResolver.kt` | 495 | 41 | 59 | 97 |
| `geography/GlobalHydrologyGraph.kt` | - | 63 | 62 | 62 |
| `geography/regionalstage/ConflictAwareRegionalRouter.kt` | - | 44 | 55 | - |
| `geography/HierarchyPhase3A.kt` | 228 | 41 | 50 | 51 |
| `geography/AdaptiveRegionalRefinement.kt` | 469 | 27 | 28 | 61 |
| `terrainresearch/Phase2FSpatial.kt` | - | 33 | 39 | - |
| `terrainresearch/RegionalRiverMetrics.kt` | - | 33 | 38 | 65 |

`RegionalTerrainGenerator.generate` has 450 Detekt lines and cyclomatic 37; the previously
reported cognitive 36 is not independently established by the retained baseline XML (no cognitive
finding for that method), so it is not asserted.

## Research source set hotspots (`core/src/research`)

| File | Max cyclomatic | Max cognitive | Longest method (LOC) |
|---|---:|---:|---:|
| `TerrainHierarchyPhase3A2bReplay.kt` | 533 | 526 | 1 220 |
| `TerrainHierarchyPhase3A2.kt` | 189 | 252 | 369 |
| `TerrainTopologyAudit.kt` | 121 | 164 | 189 |
| `TerrainPhase2FResearch.kt` | 77 | 145 | 175 |
| `TerrainResolutionResearch.kt` | 84 | 119 | 191 |
| `TerrainNoiseResearch.kt` | 88 | 120 | 168 |
| `TerrainResearch.kt` | - | - | 333 |

## Refactored in this phase

`lwjgl3/StreamingDiagnosticLauncher.kt`: `render` before extraction had 111 Detekt lines,
cyclomatic 42, cognitive 39 and a nested-block-depth finding. After extraction (see
`refactoring-responsibility-map.md`) the module's final Detekt status is recorded in
`static-analysis.md`.
