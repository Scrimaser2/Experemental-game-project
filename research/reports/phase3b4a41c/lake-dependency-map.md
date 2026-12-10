# Lake orchestration dependency map

The generator remains responsible for the regional interleaving and owns generic routing/drainage setup. Lake policy is delegated to bounded stages in `geography.regionalstage`; mathematical kernels remain in their established geographic classes.

```mermaid
graph TD
  A[Authoritative inventory + graph] --> B[Geometry preparation]
  B --> C[Terminal registration]
  C --> D[Spillway + cascade preparation]
  D --> E[Routing destination integration]
  E --> F[Routing workspace]
  F --> G[Base drainage]
  G --> H[Measured spillway feedback]
  H -->|accepted imports| I[Conditional drainage recomputation]
  H -->|conflict| J[Preserve conflict and skip recompute]
  I --> K[Bounded routing repair]
  J --> K
  K --> L[Routing publication]
  L --> M[Shoreline construction]
  M --> N[Bathymetry reconciliation]
  N --> O[Flow evidence + water balance]
  O --> P[Lake graph integration]
  P --> Q[Ordered qualification]
  Q --> R[Regional snapshot]
```

## Boundaries

| Boundary | Inputs | Outputs / mutations | Existing algorithm reused |
|---|---|---|---|
| `RegionalLakeGeometryPreparation` | World, bounds, authoritative inventory, graph, partition, config | Footprints, surface map, 4x sampled terrain; empty sampled grid if no footprints | `RegionalLakeFootprintRefiner`, terrain sampler |
| `RegionalLakeTerminalPreparationStage` | Flooded parent cells, ownership, child mapper, terminal set | Logical lake IDs and optional collision; mutates terminals only after collision scan | None; identity coordination only |
| `RegionalLakeCascadePreparation` | Cascade transfers, physical transfer IDs | Canonical segment and first-crossing maps | Existing transfer identity |
| `RegionalLakeSpillwayPreparation` | Imports/cascades and routing maps | Coupled import mutations and cascade port evidence | Existing ownership/volume rules |
| `RegionalLakeRoutingDestinationIntegration` | Lake terminals/cascades and route arrays | Expected terminal, zone anchor, parent anchor, logical destination | Existing routing contracts |
| `RegionalLakeSpillwayFeedback` | Completed base drainage and routing maps | Actual imports, conflicts, optionally re-resolved drainage | Existing D8 drainage resolver |
| `RegionalLakeShorelineConstruction` | Footprints, terrain, water surfaces, hydrology corrections | Shoreline geometry and independent flood measurements | Wet selector, rasterizer, flood measurer |
| `RegionalLakeBathymetryReconciliation` | Shorelines, footprints, original/conditioned terrain, corrections, budget | Audited shoreline and flood measurement | Existing bathymetry auditor and flood measurer |
| Flow/balance stages | Routing result, drainage, partition and lake maps | Immutable flow evidence and accounting observations | Existing water accounting semantics |
| `RegionalLakeGraphIntegration` | Transfers, lake inflow/outflow and graph identity | Port graph, lake graph, validation evidence | Existing graph assembly and validator |
| `RegionalLakeShorelineQualificationEvidence` | Footprints, surfaces and audited shorelines | First failure and footprint validity | Existing regional qualification remains final owner |

The lake stages do not depend on the generator. Shared routing structures are passed by explicit input records at the mutating seams. No universal `LakeContext` is introduced.
