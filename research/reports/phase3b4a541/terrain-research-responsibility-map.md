# TerrainResearch responsibility map

Original declaration → final owner → consumers → targeted tests → artifact comparison.

`TerrainResearch` keeps its FQCN and `@JvmStatic main`.

| Original declaration | Final owner | Consumers | Tests | Artifact comparison |
|---|---|---|---|---|
| `main` (333 Detekt lines) | `TerrainResearch.main` dispatcher | Gradle `terrainResearch`, researchTest | determinism + schema tests | 3 seeds, PNG on/off, practical effects, report-from |
| option parsing, seed plan, config canonicalisation, manifest | `TerrainResearchOptions` | `main` | `TerrainResearchDecompositionTest` (seed plan, duplicates, effects, report containment) | manifest/summary equality |
| per-seed generation + row orchestration | `TerrainResearchSeedRun` | `main` | determinism/schema tests | all CSV families |
| `measure` (MCC 24) | `TerrainResearchMeasurement` | `TerrainResearchSeedRun` | determinism, schema width | `terrain-metrics.csv`, `hydrology-metrics.csv` |
| `terrainDistributions` | `TerrainResearchMeasurement` | `TerrainResearchSeedRun` | schema width | `terrain-distributions.csv` |
| `strahlerOrders`, `screenAngleDegrees`, `directionIndex`, `geometryEdgeIndex`, `routeSinuosity`, `lengthWeightedMean`, `countSelfIntersections` | `TerrainResearchGeometry` | `TerrainResearch` delegating facade, seed run, sinuosity, directions | existing `TerrainResearchTest` entrypoints preserved | river/geometry/paired CSVs |
| `addSinuosityWindows` (MCC 19) | `TerrainResearchSinuosity` (+ `SinuosityInterpolator`) | river rows | schema width | `river-sinuosity.csv` |
| `q`, CSV/JSON escaping, `parseCsv`, `sha256`, `writeTable` | `TerrainResearchCommon` | all research helpers | `common csv parsing preserves quoted commas quotes and empties` | all CSVs |
| `directionRows` (MCC 18, CC 30) | `TerrainResearchDirections` | seed run | direction boundary fixture | `directional-metrics.csv` |
| `pairedRiverMetrics` | `TerrainResearchDirections` | seed run, diagnostics | self-intersection fixtures | `raw-smoothed-paired.csv` |
| river segment/geometry rows, `riverEndpointType` | `TerrainResearchRiverRows` | seed run | schema width | `river-segments.csv`, `river-geometry.csv` |
| `benchmark` | `TerrainResearchBenchmark` | seed run | source parity | `performance.csv` |
| `writePairedSummary` (bootstrap) | `TerrainResearchSummary` | seed run | source parity | `raw-smoothed-bootstrap.csv` |
| `writeStat` (summary.json) | `TerrainResearchSummary` | seed run | source parity | `summary.json` |
| `report` (198 Detekt lines) | `TerrainResearchReport` (opening/middle/methods sections) | main, report-from | report-from tests | `report.md` exact except timing lines |
| `renderDiagnostics` (MCC 22, CC 41) + `renderMetricChart` + `parseCsv` | `TerrainResearchDiagnostics` | main (PNG enabled) | PNG-on/off runs | `diagnostics/**/*.png` decoded pixel equality |
| `writeRows` SpreadOperator (CR-133) | `TerrainResearchSeedRun.terrainMetricsRow` builds a `List<Any>` without spread | seed run | exact header/row equality | `terrain-metrics.csv` |

Helper files from the partial revision (`TerrainResearchMeasurement`, `TerrainResearchGeometry`,
`TerrainResearchSinuosity`, `TerrainResearchCommon`) were reused only after equivalence review;
all are consumed and none remain as dead parallel implementations.
