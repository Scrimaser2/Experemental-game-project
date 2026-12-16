# Research entrypoint inventory (verified from Gradle scripts)

## `:core` research source set (JavaExec, `-PresearchArgs` split on whitespace)

| Task | FQCN |
|---|---|
| terrainResearch | com.dungeonMaster.terrainresearch.TerrainResearch |
| terrainNoiseResearch | com.dungeonMaster.terrainresearch.TerrainNoiseResearch |
| terrainFlowResearch | com.dungeonMaster.terrainresearch.TerrainFlowResearch |
| terrainFlowPerformanceResearch | com.dungeonMaster.terrainresearch.TerrainFlowPerformanceResearch |
| terrainFlowScalingResearch | com.dungeonMaster.terrainresearch.TerrainFlowScalingResearch |
| terrainPhase2BCompatibility | com.dungeonMaster.terrainresearch.TerrainPhase2BCompatibilityResearch |
| terrainResolutionResearch | com.dungeonMaster.terrainresearch.TerrainResolutionResearch |
| terrainTopologyAudit | com.dungeonMaster.terrainresearch.TerrainTopologyAudit |
| terrainPhase2FResearch | com.dungeonMaster.terrainresearch.TerrainPhase2FResearch |
| terrainHierarchyPhase3A | com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A (research file HierarchyPhase3A.kt) |
| terrainHierarchyPhase3A1 | com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A1 |
| terrainHierarchyPhase3A1bImplementation | com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A1bImplementation |
| terrainHierarchyPhase3A2 | com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A2 |
| terrainHierarchyPhase3A2bReplay | com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A2bReplay (+ `terrain.research.csv.gz` via `-PcompressedResearchArtifacts`) |
| terrainPhase3A4aOriginalStageCReplay | com.dungeonMaster.terrainresearch.TerrainHierarchyPhase3A4aOriginalStageCReplay |
| terrainPhase3A4bRuntimeBenchmark | com.dungeonMaster.terrainresearch.Phase3A4bRuntimeBenchmark (system-property forwarding per prompt §12) |
| terrainRegionalPartitionQualification | com.dungeonMaster.terrainresearch.TerrainRegionalPartitionQualification |
| spatialStreamingBenchmark | com.dungeonMaster.terrainresearch.Phase3B4A3SpatialStreamingBenchmark (not a Detekt target; contract preserved) |

2g heap for terrainResolutionResearch, terrainHierarchyPhase3A2, terrainHierarchyPhase3A2bReplay, terrainPhase3A4aOriginalStageCReplay, terrainPhase3A4bRuntimeBenchmark, terrainRegionalPartitionQualification.

## Standalone `:research` module

| Task | FQCN |
|---|---|
| generateTerrainAtlas | com.dungeonMaster.TerrainAtlasGenerator |
| terrainAssetDiagnostics | com.dungeonMaster.generation.TerrainAssetDiagnostics |
| terrainRendererMicrobenchmark | com.dungeonMaster.terrainresearch.TerrainRendererMicrobenchmark (not a Detekt target) |

Option grammars/defaults are source-defined per runner and are preserved verbatim by the refactor; this inventory is completed with per-runner execution receipts in `research-execution-matrix.md`.
