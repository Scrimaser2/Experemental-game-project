# Hydrology architecture after decomposition

Production source in the task baseline is `51c863afd9d615b351a029a9a544373602c4ffbe`. The initial implementation checkpoint is `939b705`; the final production source revision is `3a353d3c30d59e4b4f032f7037a88db8f93410b2`.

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

## Explicit responsibilities

| Responsibility | Production component | Contract retained |
|---|---|---|
| Basin receiver and spill-tree preparation | `ConservativeBasinRoutingPreparation` | Existing candidate membership, neighbor order, receiver identity and cycle behavior |
| Basin physical terms | `ConservativeBasinPhysicalTermPreparation` | Existing cell area, climate, losses, ownership and input order |
| Terrestrial runoff routing | `ConservativeTerrestrialRunoffRouting` | Existing deterministic indegree and queue traversal; sequential accumulation |
| Basin cascade topology and solve orchestration | `ConservativeBasinCascadeTopologyPreparation`, `ConservativeBasinCascadeSolver` | Existing basin order, equilibrium solver, overflow and result publication |
| Conservative/legacy graph topology | `ConservativeEffectiveHydrologyTopologyPreparation`, `LegacyEffectiveHydrologyTopologyPreparation` | Separate policy inputs, identity construction and deterministic record order |
| Effective graph flow | `EffectiveHydrologyFlowPropagation` | Explicit `CONSERVATIVE` and `LEGACY` policy branches |
| Spatial paths | `ConservativeSpatialPathReconstruction` | Existing bounded receiver traversal, route classes, statuses and ordering |
| Independent graph validation | `EffectiveHydrologyIdentityChecks`, `EffectiveHydrologyReferenceQuantityChecks`, `EffectiveHydrologyLedgerReconstruction`, `EffectiveHydrologyTopologyAudit`, `EffectiveHydrologyWorldBalanceAudit`, `EffectiveHydrologyWorldSourceAuditor` | Reconstructs evidence from graph/world records, not solver residuals |
| Path validation | `EffectiveHydrologySpatialPathAuditor` | Independent geometry and receiver observations with ordered issues |
| Physical inventory and input validation | `ConservativeRegionPartitioner` and focused inventory helpers | Existing graph reconciliation, cell ownership and physical terms |
| Regional ownership | `RegionalOwnershipPreparation` | Existing boundary and exact world-edge rules |
| Physical transfers and crossings | `RegionalGraphPathMeasurement`, `RegionalPhysicalBoundaryTransferReconstruction`, `CanonicalBoundaryCrossingGeometry` | Existing path order, aggregation order and canonical crossing IDs |
| Logical lake accounting | `RegionalLakeAccountingAllocation` | Accounting-only transfers remain distinct from raster crossings |
| Partition ledgers and identity | `RegionalWaterLedgerAssembly`, `RegionalPartitionIdentity` | Existing arithmetic, record order, serialization and digest |
| Contract publication | `RegionalPartitionContractMaterializer`, `RegionalLakeContractMaterializer` | Existing contract API, geometry and authoritative destination rules |
| Drainage topology | `RegionalDrainageTopology` | Existing sentinels, adjacency, order and cycle behavior |
| Drainage conditioning | `RegionalDrainageConditioning` | Existing fill/breach selection, thresholds and displacement budget |
| Drainage accumulation | `RegionalDrainageFlowAccumulation` | Existing arithmetic, terminals, independent residuals and river threshold |
| Regional parent ownership and destinations | `RegionalParentChildOwnershipPreparation`, `RegionalBoundaryFlowPreparation`, `RegionalParentTerminalPreparation`, `RegionalParentDestinationPreparation` | Existing ownership and lake-override sequencing |
| Shared-boundary elevation | `RegionalSharedBoundaryConditioning` | Existing port iteration, connector exclusions, correction and budget rules |
| Generic flow diagnostics | `RegionalFlowEvidenceBuilder` | Terminal and physical-port observations from published routes and drainage |
| Lake cascade corrections | `RegionalLakeFlowEvidenceBuilder` | Source-lake first-crossing exception and additional cascade flow only |
| Failure detail and port publication | `RegionalDestinationMismatchDiagnostics`, `RegionalFailureMessageAssembly`, `RegionalPhysicalPortPublication` | Existing selection, text order, canonical identities and completed-routing ownership |

## Remaining coordinator

`RegionalTerrainGenerator.generate` still coordinates the non-linear route/feedback sequence. It no longer owns the extracted graph mathematics, independent validators, partition transfer calculations, lake allocation, drainage kernels, shared-boundary policy, source-budget observation, generic flow diagnostics or final port record construction. The final method remains long and carries a long input signature; its measured Detekt values and remaining limitations are in `static-analysis.md` and `remaining-generator-responsibilities.md`. This is a scoped decomposition, not a claim that every method meets repository Detekt thresholds.

## Compatibility and physical policy

`ConservativeHydrologyResolver.resolveTerrain`, `EffectiveHydrologyGraphBuilder` and `EffectiveHydrologyValidator` remain the established entrypoints. `RegionalPartitionResult.contract`, `RegionalDrainageResolver.resolve` and `RegionalTerrainGenerator.graphIdentity` remain compatibility entrypoints. Internal contract materialization calls `EffectiveHydrologyGraphIdentity` directly; partitioning no longer depends on the generator.

Conservative and legacy effective graph builders retain separate topology preparation and distinct outflow rules. Graph validation continues to validate malformed input independently. Logical lake accounting transfers do not acquire physical boundary geometry. No physical qualification restriction is promoted by this refactor.
