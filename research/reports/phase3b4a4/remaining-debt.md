# Remaining computational architecture debt

| Component | Current responsibility / evidence | Deferral reason and next review condition |
|---|---|---|
| `RegionalTerrainGenerator.generate` | Still coordinates transfer ownership, runoff, routes, drainage, adaptive routing, lake geometry, water accounting, qualification and result assembly in a very large method. | Highest priority. One elevation stage is extracted, but that is not sufficient. Next split requires additional real-provider field-level baselines and contracts for input allocation/assembly before changing coupled routing. |
| `ConservativeHydrologyResolver.resolveTerrain` | Global terrain hydrology orchestration and numerical resolver remain mixed; no Phase 3B.4a.4 extraction. | High numerical/physical risk; characterize source allocation, drainage, conditioning and ledger first. Preserve existing tolerances and restrictions. |
| `EffectiveHydrology.fromConservative` / `validateSpatialPaths` | Graph conversion, identity mapping and spatial path validation remain in current methods. | Requires exact canonical nodes, edges, path ordering and validation evidence before moving graph transformation. |
| `RegionalDrainageResolver.resolve` | Regional drainage policy and routing remain in current resolver. | Existing tests remain, but no broader real-provider baseline or complexity measurement established for this phase. |
| `RegionalLakeShoreline` | Some responsibilities already have distinct top-level objects; lake physical restrictions remain. | Preserve unsupported bathymetry/shoreline and incomplete conservation. No additional decomposition was needed for the one low-risk extraction; audit next with explicit contracts. |
| `AdaptiveRegionalRefinement` | Eligibility, representation, routing, conditioning and validation remain in its current implementation. | Keep algorithms unchanged until representative adaptive cases have exact fingerprints. |
| `ConservativeRegionPartitioner` | Ownership, transfers, inventory, validation and partition assembly remain in one subsystem. | Needs ordering/identity characterization and measured complexity before safe split. |

Current complexity values for this revision were NOT measured. Historical figures in the Phase 3B.4a.4 request are planning references only, not current measurements.
