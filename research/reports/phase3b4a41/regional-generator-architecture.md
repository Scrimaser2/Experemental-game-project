# Regional generator architecture summary

## Stage boundaries

`RegionalTerrainGenerator.generate()` now calls `RegionalBoundaryPreparation`, `RegionalSourceAllocation`, `RegionalWaterAccounting`, `RegionalQualification`, `RegionalLakeGraphAssembly`, and `RegionalSnapshotAssembler`. Existing `RegionalElevationFieldBuilder`, `RegionalDrainageResolver`, `RegionalLakeFootprintRefiner`, `AdaptiveRegionalRefinement`, and `RegionalLakeShoreline` remain in their current owners. The stage contracts are specific records; there is no shared `GenerationContext`.

## Dependency order

```mermaid
flowchart TD
  Generator --> ElevationBuilder
  Generator --> BoundaryPreparation
  BoundaryPreparation --> ParentChildMapping
  ParentChildMapping --> SourceAllocation
  SourceAllocation --> AdaptiveAndTransitRouting
  AdaptiveAndTransitRouting --> DrainageResolver
  DrainageResolver --> LakeSpillwayAndShorelineCoordination
  DrainageResolver --> WaterAccounting
  LakeSpillwayAndShorelineCoordination --> LakeGraphAssembly
  WaterAccounting --> Qualification
  LakeGraphAssembly --> Qualification
  Qualification --> SnapshotAssembler
```

The middle routing/shoreline boxes still execute inside `generate()` and are the main unfinished responsibility. Their feedback through route anchors, terminals and port ownership remains coupled.

## Qualification

Architecture scope discovery covers the `geography/regionalstage` package and found 19 classes. `architectureCheck` passes and the compiled forbidden research fixture is detected. New-stage Detekt findings: zero. `generate()` remains cognitive 1,123 / cyclomatic 787 / 1,483 Detekt LOC, so verdict remains partial.

Detailed evidence: [final-report.md](final-report.md), [stage-contracts.md](stage-contracts.md), [remaining-debt.md](remaining-debt.md).
