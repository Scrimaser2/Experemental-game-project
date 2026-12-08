# Hydrology architecture

## Global hydrology

`ConservativeHydrologyResolver.resolveTerrain` remains the global orchestration and mathematical resolution boundary in `core/src/main/kotlin/com/dungeonMaster/generation/ConservativeHydrologyResolver.kt`. Current Detekt reports cyclomatic complexity 96, cognitive complexity 203, and method length 227. It remains unchanged in this phase.

`EffectiveHydrologyGraphBuilder.fromConservative` / `fromLegacy` transform the authoritative global result into effective graph representations. `validateSpatialPaths` checks path geometry; graph validation checks conservation and identities. These responsibilities are still grouped in the existing implementation.

## Regional hydrology

`RegionalDrainageResolver` builds local drainage and applies existing bounded conditioning. `AdaptiveRegionalRefinement` owns patch refinement, typed connector routing, conditioning, and checks. `RegionalLakeFootprint`, `RegionalLakeGraph`, and `RegionalLakeShoreline` contain separate lake/shoreline policies and validation, while the regional generator orchestrates them and combines physical accounting.

`ConservativeRegionPartitioner` still combines ownership, physical inventory/transfers, contract creation, validation and partition assembly.

No hydrological algorithm, physical tolerance, 100 m inherited terrain-conditioning limit, physical-source rule, lake reconstruction behavior, or qualification status was modified. Hotspot extraction is deferred until the characterization corpus covers these outputs.
