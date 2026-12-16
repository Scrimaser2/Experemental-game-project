# Remaining debt (Phase 3B.4a.5.4)

1. `TerrainHierarchyPhase3A2bReplay.kt` (20 findings): main remains a 1221-line function with MCC 533 / cognitive 526; `hashResult`, `hashResultComponents`, `hashContract`, `writeL1LayerArtifacts`, `stitchLakeShoreline`, `independentlyMeasureLake`, `lakeScope` and one SpreadOperator also remain. A full staged decomposition (case selection → preparation → transit replay → lake evidence → routing context → output groups) was planned but not completed in this session.
2. `TerrainResearch.kt` (25 findings): main, `measure`, `directionRows`, `pairedRiverMetrics`, `countSelfIntersections`, `writePairedSummary`, `benchmark`, `report`, `renderDiagnostics` and the one SpreadOperator remain. Partial helper extraction (`TerrainResearchMeasurement`, `TerrainResearchGeometry`, `TerrainResearchCommon`, `TerrainResearchSinuosity`) exists, but the coordinator files still exceed thresholds.

No suppressions, exclusions, threshold changes or baseline entries were used. The remaining findings are genuine complexity debt that still requires real responsibility extraction.
