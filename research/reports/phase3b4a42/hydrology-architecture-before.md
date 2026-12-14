# Hydrology architecture before decomposition

This map is derived from the production source at task baseline `51c863afd9d615b351a029a9a544373602c4ffbe`.

```mermaid
flowchart TD
  World[GeneratedWorld: fields, climate, legacy Hydrology]
  Resolver[ConservativeHydrologyResolver.resolveTerrain]
  Conservative[ConservativeHydrologyResultV1]
  GraphBuilder[EffectiveHydrologyGraphBuilder.fromConservative]
  Graph[EffectiveHydrologyGraphV1]
  Validator[EffectiveHydrologyValidator]
  Inventory[ConservativeRegionPartitioner.physicalInventory]
  Partition[ConservativeRegionPartitioner.partition]
  PartitionResult[RegionalPartitionResult]
  Contract[RegionalPartitionResult.contract]
  Generator[RegionalTerrainGenerator.generate]
  Drainage[RegionalDrainageResolver.resolve]
  LakeStages[Extracted regional lake and routing stages]
  Snapshot[RegionalSnapshotAssembler]

  World --> Resolver --> Conservative --> GraphBuilder --> Graph
  World --> GraphBuilder
  Graph --> Validator
  World --> Validator
  World --> Inventory
  Conservative --> Inventory
  Inventory --> Partition
  Graph --> Partition
  Partition --> PartitionResult --> Contract
  Graph --> Contract
  Inventory --> Contract
  Contract -. direct consumer boundary is not used by generation .-> Generator
  World --> Generator
  Graph --> Generator
  PartitionResult --> Generator
  Inventory --> Generator
  Generator --> Drainage
  Generator --> LakeStages
  Generator --> Snapshot
```

The partition-to-generator dependency shown in code is the call to `RegionalTerrainGenerator.graphIdentity(graph)` inside contract materialization. It is an avoidable reverse responsibility edge; it does not represent a data dependency on generation.

## Ownership and publication observations

| State | Creator / mutable owner | Consumers | Publication boundary |
|---|---|---|---|
| Legacy `downstream`, `filledHeight` | `HydrologyResolver` / `Hydrology` | Conservative resolver, graph builders, partition contracts, regional generator | Existing hydrology result |
| Candidate basin membership and routing receivers | `ConservativeHydrologyResolver.resolveTerrain` local arrays | Conservative lake solve, graph builder | Receiver list and conditioned surface in conservative/effective results |
| Runoff, indegree, candidate receivers and lake candidates | `resolveTerrain` local arrays and collections | Same orchestration only | Not published |
| Effective node, edge, source and loss records | Each graph builder | Independent validator, partitioner, regional contract and generation | `EffectiveHydrologyGraphV1` |
| Node/world residual ledger and spatial path audit | `EffectiveHydrologyValidator` local maps/lists | Research and qualification callers | Immutable audit records |
| Physical inventory | `physicalInventory` local records | Partitioner and regional source allocation | List passed into partition/generation |
| Parent region ownership | `partition` local owner list, then unmodifiable list | Contract materializer and generator | `RegionalPartitionResult.ownership` |
| Physical path contributions and lake accounting residuals | `partition` local collections | Ledger and identity assembly | Unmodifiable transfer, ledger and residual collections |
| Regional downstream/conditioned elevation/accumulation | `RegionalDrainageResolver.resolve` local primitive arrays | Lake feedback/repair, qualification, snapshot assembly | `RegionalDrainageResult` |
| Routing state | Existing `RegionalRoutingWorkspace` | Feedback/repair until `publish` | `RegionalRoutingResult` drops mutable aliases |

## Source-derived responsibility boundaries

- `ConservativeHydrologyResolver.resolveTerrain` prepares candidate basin ownership and receiver trees, derives physical lake terms, accumulates terrestrial runoff, resolves basin topology, performs conservative lake-equilibrium orchestration, cascades overflow, and assembles the result.
- `EffectiveHydrologyGraphBuilder.fromConservative` creates physical ownership and graph topology, propagates flow, and reconstructs raster paths. `fromLegacy` performs its own legacy topology, physical policy, propagation, and publication. Their outlet, endorheic, overflow, and lake-volume rules differ.
- `EffectiveHydrologyValidator` independently validates identities, quantities, graph balances/topology, world source ownership, and path geometry. It reconstructs conservation from graph/world records rather than solver residual declarations.
- `ConservativeRegionPartitioner` derives physical inventory, validates source/loss reconciliation, computes ownership, reconstructs crossings and transfer contributions, allocates lake accounting transfers, assembles regional ledgers and hash identity, and materializes contracts.
- `RegionalDrainageResolver.resolve` validates routing input and mandatory topology, resolves flood receivers, selects fill versus bounded-breach conditioning, accumulates flow, reconstructs node/regional balances and river cells, and publishes differentiated failure records.
- `RegionalTerrainGenerator.generate` coordinates already extracted elevation, boundary, source, routing, lake, repair, shoreline, accounting, qualification and snapshot stages, while retaining generic ownership/destination preparation, shared-boundary conditioning, generic source/port evidence, mismatch diagnostics, connector validation, failure-message assembly and final port publication.

No numerical behavior is changed by this inventory. Existing regional routing and lake stages remain the authoritative owners of their accepted responsibilities.
