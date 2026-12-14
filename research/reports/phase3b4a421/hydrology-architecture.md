# Hydrology architecture at verification

Production source is unchanged at `3a353d3c30d59e4b4f032f7037a88db8f93410b2`. No component below was added, removed or rewired by this phase; the diagram and responsibility table are the verified Phase 3B.4a.4.2 decomposition as exercised by the new fixtures.

```mermaid
flowchart TD
  World[GeneratedWorld and legacy Hydrology]
  Basin[Conservative basin routing and physical terms]
  Runoff[Conservative terrestrial runoff routing]
  Cascade[Conservative basin cascade and equilibrium orchestration]
  Result[ConservativeHydrologyResultV1]
  Topology[Conservative / legacy effective topology preparation]
  Flow[Policy-explicit effective flow propagation]
  Paths[Conservative spatial path reconstruction]
  Graph[EffectiveHydrologyGraphV1]
  Audit[Independent graph / spatial / world auditors]
  Inventory[Physical cell inventory]
  Ownership[Regional ownership]
  Transfers[Physical path transfer reconstruction]
  LakeAccounting[Logical lake accounting allocation]
  Partition[Partition identity and regional ledgers]
  Contract[Regional hydrology contract materialization]
  Generator[RegionalTerrainGenerator coordinator]
  Routing[Existing regional route workspace and coordinators]
  Drainage[Regional drainage topology / conditioning / accumulation]
  FlowEvidence[Generic flow evidence]
  LakeEvidence[Lake cascade flow corrections]
  Snapshot[Immutable regional snapshot assembly]

  World --> Basin --> Runoff --> Cascade --> Result
  World --> Topology
  Result --> Topology
  Topology --> Flow --> Paths --> Graph
  Graph --> Audit
  World --> Audit
  World --> Inventory
  Result --> Inventory
  Graph --> Inventory
  Graph --> Ownership
  Inventory --> Ownership
  Ownership --> Transfers
  Graph --> Transfers
  Ownership --> LakeAccounting
  Inventory --> LakeAccounting
  Transfers --> Partition
  LakeAccounting --> Partition
  Partition --> Contract
  Graph --> Contract
  Inventory --> Contract
  World --> Generator
  Graph --> Generator
  Partition --> Generator
  Inventory --> Generator
  Generator --> Routing
  Routing --> Drainage
  Drainage --> LakeEvidence
  Routing --> LakeEvidence
  LakeEvidence --> FlowEvidence
  FlowEvidence --> Snapshot
  Drainage --> Snapshot
  Routing --> Snapshot
```

## Explicit responsibilities verified by this phase

| Responsibility | Production component | Contract asserted |
|---|---|---|
| Basin physical terms | `ConservativeBasinPhysicalTermPreparation` | Cell area, spill cutoff, precipitation/evaporation/infiltration and dry runoff arithmetic |
| Basin receiver and spill-tree preparation | `ConservativeBasinRoutingPreparation` | Basin ownership, member receivers, spill-port routing, retained basin records and unsupported geometry messages |
| Basin cascade topology and solve orchestration | `ConservativeBasinCascadeTopologyPreparation`, `ConservativeBasinCascadeSolver` | Input-order-independent durable receiver map/order, multi-basin overflow/imports and terminal discharge |
| Effective graph flow | `EffectiveHydrologyFlowPropagation` | Lexicographic ready queue, raw-bit sum equality under reversed input, first-wins duplicate IDs, cycle/missing-destination errors |
| Spatial paths | `ConservativeSpatialPathReconstruction` | Auditable raster/depression/inlet/overflow metadata and exact unsupported statuses without silent repair |
| Physical inventory | `ConservativeRegionPartitioner.physicalInventory`, `RegionalPhysicalInventoryValidation` | Land-cell inventory set, expected/dry/lake precipitation, area, fractions, loss aggregation and source/loss reconciliation |
| Regional ownership and crossings | `RegionalOwnershipPreparation`, `RegionalGraphPathMeasurement`, `RegionalPhysicalBoundaryTransferReconstruction`, `CanonicalBoundaryCrossingGeometry` | Enumeration-permutation ownership equality, horizontal/vertical crossing direction/geometry/volume and canonical transfer IDs |
| Logical lake accounting | `RegionalLakeAccountingAllocation` | Canonical BFS donor/receiver ordering, exact transfer IDs/direction/amount, balance and disconnected-region failures |
| Contract materialization | `RegionalPartitionContractMaterializer`, `RegionalLakeContractMaterializer` | Owned parent cells, topology/destinations/terminals, physical terms/budget, lake membership/elevation/destination and boundary isolation |
| Drainage inputs and topology | `RegionalDrainageResolver`, `RegionalDrainageTopology` | Dimension/numerical/configuration rejection, terminal/anchor/import maps, mandatory adjacency/terminal/cycle messages |
| Drainage conditioning, accumulation and publication | `RegionalDrainageConditioning`, `RegionalDrainageFlowAccumulation` | Equal-elevation canonical ties, exact river threshold boundary, retained result isolation from later calls and caller mutation |
| Regional parent ownership and destinations | `RegionalParentChildOwnershipPreparation`, `RegionalBoundaryFlowPreparation`, `RegionalParentTerminalPreparation`, `RegionalParentDestinationPreparation` | Deterministic parent/child, anchor, source, incoming/outgoing transfer and lake-cell mapping |
| Shared-boundary elevation | `RegionalSharedBoundaryConditioning` | Exact conditioned profile/cap, over-budget message and typed-connector exclusion |
| Generic flow diagnostics | `RegionalFlowEvidenceBuilder` | Terminal/port measurements, exact detail strings and failure-mode NaN semantics |
| Independent source budget | `RegionalSourceBudgetEvidence` | Only owned terrestrial terms are measured; missing land sources/losses surface as discrepancy |
| Failure detail and port publication | `RegionalDestinationMismatchDiagnostics`, `RegionalFailureMessageAssembly` | Full first-child trace and exact combined issue order |
| Retained publication | `ConservativeHydrologyResolver`, `EffectiveHydrologyGraphBuilder`, `ConservativeRegionPartitioner`, `RegionalPartitionResult.contract` | Retained global/partition/contract objects are stable across later world/graph/contract generation |

## Remaining coordinator

`RegionalTerrainGenerator.generate` still owns the interleaved route/lake/drainage feedback sequence. It is not claimed to meet every Detekt threshold; its measurements are unchanged and remain in [static-analysis.md](static-analysis.md) and [remaining-debt.md](remaining-debt.md).

## Compatibility and physical policy

`ConservativeHydrologyResolver.resolveTerrain`, `EffectiveHydrologyGraphBuilder`, `EffectiveHydrologyValidator`, `ConservativeRegionPartitioner`, `RegionalPartitionResult.contract`, `RegionalDrainageResolver.resolve` and `RegionalTerrainGenerator.graphIdentity` remain the established entrypoints. Conservative and legacy topology/flow policy remain separate. Logical lake accounting transfers do not acquire physical boundary geometry. No restricted geography is qualified by this verification.
