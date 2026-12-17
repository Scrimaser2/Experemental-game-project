# Source metrics

Measured on the implementation commit (see `final-report.md` for the exact SHA).

## TerrainResearch decomposition

| File | Physical lines |
|---|---:|
| `TerrainResearch.kt` (was 1,443 at start of this continuation; 1,444 at `551c6b7`) | 99 |
| `TerrainResearchOptions.kt` | 145 |
| `TerrainResearchSeedRun.kt` | 255 |
| `TerrainResearchRiverRows.kt` | 146 |
| `TerrainResearchDirections.kt` | 190 |
| `TerrainResearchReport.kt` | 248 |
| `TerrainResearchSummary.kt` | 98 |
| `TerrainResearchBenchmark.kt` | 79 |
| `TerrainResearchDiagnostics.kt` | 225 |
| `TerrainResearchMeasurement.kt` (partial helper, reused) | 221 |
| `TerrainResearchGeometry.kt` (partial helper, reused) | 217 |
| `TerrainResearchSinuosity.kt` (partial helper, reused) | 152 |
| `TerrainResearchCommon.kt` (partial helper, reused) | 64 |

No file carries a Detekt finding; the largest is 255 lines (LargeClass threshold 300).

## Detekt counts (`:core:detektResearch`, actual unfiltered run)

| Revision | Total | TerrainResearch.kt | TerrainHierarchyPhase3A2bReplay.kt |
|---|---:|---:|---:|
| `1790b30` (pre-5.4 reference) | 167 | 25 | 20 |
| `551c6b7` (partial) | 45 | 25 | 20 |
| this continuation | 20 | **0** | 20 (unchanged) |

`:core:detektMain` = 0. Other scopes are recorded in `static-analysis-before-after.md`.
