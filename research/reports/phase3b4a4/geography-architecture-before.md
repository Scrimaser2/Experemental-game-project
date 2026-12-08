# Geography architecture before

At source revision `f5887cca3aa7c86e96630eb79cecc82b9da4e10`, `RegionalTerrainGenerator.generate` owns region sizing, terrain sampling, physical inventory projection, parent/child ownership, boundary transfers, drainage destination resolution, adaptive connector routing, lake refinement, shoreline and spillway handling, water accounting, qualification and result construction. Local functions close over shared arrays and maps through much of the method.

`RegionalDrainageResolver`, `AdaptiveRegionalRefinement`, `RegionalLakeFootprint`, `RegionalLakeGraph`, `RegionalLakeShoreline`, `SpatialTransferProjector`, and `ConservativeRegionPartitioner` are separate top-level production components, but their existence does not make the generator itself cohesive. The generator directly invokes several of them and also implements substantial orchestration/policy internally.

`EffectiveHydrologyGraphBuilder` handles conservative and legacy graph transformation and spatial-path auditing in `EffectiveHydrology.kt`. The repository keeps these components in `core` and independent of rendering frameworks. No geography architecture qualification was added in the prior phase.
