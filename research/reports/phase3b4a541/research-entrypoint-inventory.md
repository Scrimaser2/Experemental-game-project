# Research entrypoint inventory

Discovered from actual `core/build.gradle` / `research/build.gradle` task registration
(not from a copied task list), plus the standalone research module.

## `:core` JavaExec research tasks (18)

| Task | Main class | Qualified in this continuation |
|---|---|---|
| `terrainResearch` | `TerrainResearch` | Yes (3 seeds, PNG on/off, practical effects, report-only) |
| `terrainNoiseResearch` | `TerrainNoiseResearch` | Yes (2 seeds, pilot, PNG) |
| `terrainFlowResearch` | `TerrainFlowResearch` | Yes (2 seeds, repeats=1, FLOW_ONLY D8+DINF) |
| `terrainFlowPerformanceResearch` | `TerrainFlowPerformanceResearch` | Yes (seed 24301) |
| `terrainFlowScalingResearch` | `TerrainFlowScalingResearch` | Yes (all source sizes) |
| `terrainPhase2BCompatibility` | `TerrainPhase2BCompatibilityResearch` | BLOCKED_INPUT (no genuine 200-seed Phase 2B archive); provenance path tested independently |
| `terrainResolutionResearch` | `TerrainResolutionResearch` | Yes (2 seeds, 175+350, PNG off; PNG-on mode fails on a missing input in both revisions) |
| `terrainTopologyAudit` | `TerrainTopologyAudit` | Yes (on the reference 2D output) |
| `terrainPhase2FResearch` | `TerrainPhase2FResearch` | Yes (2 seeds, both modes, report-from, diagnostics-from) |
| `terrainHierarchyPhase3A` | `TerrainHierarchyPhase3A` | Yes (fixed pilot seeds) |
| `terrainHierarchyPhase3A1` | `TerrainHierarchyPhase3A1` | Yes |
| `terrainHierarchyPhase3A1bImplementation` | `TerrainHierarchyPhase3A1bImplementation` | Yes |
| `terrainHierarchyPhase3A2` | `TerrainHierarchyPhase3A2` | Yes (2 seeds, 250 m, 16 km) |
| `terrainPhase3A4aOriginalStageCReplay` | `TerrainHierarchyPhase3A4aOriginalStageCReplay` | Yes |
| `terrainRegionalPartitionQualification` | `TerrainRegionalPartitionQualification` | Yes (`seed=24301` mode) |
| `terrainPhase3A4bRuntimeBenchmark` | `Phase3A4bRuntimeBenchmark` | Yes (2 cases × 2 modes, 1 sample; harness override positive/negative) |
| `spatialStreamingBenchmark` | `SpatialStreamingBenchmark` | NOT_RUN: unchanged runner; performance qualification deferred to 3B.4a.6 |
| `terrainHierarchyPhase3A2bReplay` | `TerrainHierarchyPhase3A2bReplay` | DEFERRED to .5.4.2: file, 20 findings and caller contracts preserved |

## `:research` standalone tasks (3)

| Task | Entry class | Status |
|---|---|---|
| `generateTerrainAtlas` | `com.dungeonMaster.TerrainAtlasGenerator` | Executed on isolated staged asset trees |
| `terrainAssetDiagnostics` | `com.dungeonMaster.generation.TerrainAssetDiagnostics` | Executed on isolated staged asset trees |
| `terrainRendererMicrobenchmark` | `com.dungeonMaster.terrainresearch.TerrainRendererMicrobenchmark` | NOT_RUN: unchanged renderer microbenchmark; full performance qualification deferred |

Also `:core:headlessRuntimeQualification` is a separate-JVM qualification task (not a research
runner) and is executed in the final gates.

## Execution notes

- Research tasks forward `-PresearchArgs="..."` with whitespace splitting.
- Native libGDX desktop natives are not on the `:research` runtime classpath in the repository;
  the asset tasks were executed with a verification-only init script
  (`tools/research/asset-args.init.gradle`) that injects the natives and forwards isolated
  staged paths. No build file was modified.
