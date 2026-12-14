# Hydrology state ownership

| State | Creator / mutable owner | Consumers | Publication and lifetime |
|---|---|---|---|
| Legacy downstream and filled surface | Existing `HydrologyResolver` / `Hydrology` | Conservative resolver, graph construction, contracts and regional generation | Existing hydrology result remains authoritative for legacy policy |
| Basin membership and receiver trees | `ConservativeBasinRoutingPreparation` within one solve | Terrestrial routing and basin cascade | Local prepared stage data; only established receivers/surface enter final results |
| Basin terms and runoff accumulators | `ConservativeBasinPhysicalTermPreparation`, `ConservativeTerrestrialRunoffRouting` | `ConservativeBasinCascadeSolver` | Local arrays/collections; no workspace published |
| Lake equilibrium and cascade attribution | `ConservativeBasinCascadeSolver` and established lake solver | Conservative result and effective graph | Existing logical lake IDs, solution values and terminal discharge are published |
| Effective graph records | Conservative or legacy topology preparation and `EffectiveHydrologyFlowPropagation` | Validator, partitioner, contract and regional consumers | `EffectiveHydrologyGraphV1`; no mutable builder workspace retained |
| Independent graph ledger | `EffectiveHydrologyLedgerReconstruction` / audit components | Validation result and research reports | Local reconstruction; solver-declared residuals are not reused as proof |
| Physical cell inventory | `ConservativeRegionPartitioner` inventory preparation | Partition, regional allocation and generation | Published records retain original cell identity and terms |
| Region ownership and transfers | `RegionalOwnershipPreparation`, transfer reconstruction | Partition ledger and contracts | Existing immutable ownership/transfer collections and canonical IDs |
| Lake accounting residuals | `RegionalLakeAccountingAllocation` | Ledger and contract consumers | Accounting transfer records only; no fabricated raster path |
| Regional downstream/elevation/accumulation arrays | One `RegionalDrainageResolution` and its primitive workspace | Lake feedback/repair, diagnostics, qualification, snapshot | `RegionalDrainageResult` preserves established failure-stage arrays and values |
| Routing maps, primitive arrays and route collections | One `RegionalRoutingWorkspace` | Route embedding, lake feedback and bounded repair | `publish()` transfers output collections and drops workspace aliases before diagnostics/snapshot |
| Lake cascade corrections | `RegionalLakeFlowEvidenceBuilder` | Generic flow evidence and regional ledger/graph assembly | Narrow maps for cascade IDs, source-lake inflows and additional crossing volumes |
| Generic regional flow observations | `RegionalFlowEvidenceBuilder` | Qualification and snapshot/accounting | Reconstructed from published routing and drainage outputs; no lake equilibrium policy |
| Connector and shared-boundary evidence | `RegionalConnectorElevationQualification`, `RegionalSharedBoundaryConditioning` | Regional qualification/snapshot | Read-only observations and conditioned elevation result within configured budget |

## Mutation and order constraints

- Primitive arrays stay local to their computation stage or pass through an explicit single-use owner. Stage inputs identify their source fields instead of capturing unrelated mutable generation state.
- Global runoff and basin traversals retain their established queue, collection and floating-point order. Effective graph node/edge order and canonical IDs remain part of the published contract.
- Regional routing mutations that affect mandatory edges, terminals, ports and destinations remain coordinated through the route workspace owner operations. Routing publication occurs only after lake feedback and bounded repair.
- Physical boundary transfer reconstruction and logical lake accounting allocation have separate collections, identities and ledger terms.
- Snapshot assembly copies the same public immutable data as before; no newly published contract retains an active mutable routing or hydrology workspace.

See [published-result-stability.md](published-result-stability.md) for what was and was not freshly re-executed in this phase.
