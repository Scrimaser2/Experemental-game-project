# Lake and routing state ownership

This matrix describes the source-level ownership after extraction. Mutable references passed to an orchestration stage remain owned by the active `generate` call unless stated otherwise.

| State | Creator | Mutator/owner | Readers | Publication boundary |
|---|---|---|---|---|
| `refinedLakeFootprints`, authoritative surfaces | `RegionalLakeGeometryPreparation` | Immutable result for the generation call | Terminal-independent shoreline, bathymetry, qualification, snapshot assembly | Read-only map placed in `RegionalSnapshotLakes` |
| Fine shoreline terrain array | `RegionalLakeGeometryPreparation` | No later mutator; sampled once only when footprints exist | Shoreline construction and bathymetry reconciliation | Not published; final shoreline data is published instead |
| Lake terminal identity map | `RegionalLakeTerminalPreparationStage` | Created in sorted parent-cell order; no later mutation | Routing destination integration, spillway feedback, flow/graph evidence | Final lake inflows and graph are published in regional snapshot |
| `terminals`, `expectedByTerminal`, `imported` | Regional generator / boundary prep | `RegionalLakeSpillwayPreparation` before workspace handoff; `RegionalLakeSpillwayFeedback` after base drainage | `RegionalRoutingWorkspace`, drainage resolver, flow/accounting | `RegionalRoutingWorkspace.publish` after feedback and repair |
| Lake spillway outflow/outlet maps | Regional generator | Spillway preparation and feedback mutate these together with imported routing volume | Lake graph integration, water ledger, snapshot assembly | Defensive `toMap()` copies in `RegionalSnapshotLakes` |
| Cascade segment/first-crossing indexes | `RegionalLakeCascadePreparation` | Immutable maps | Transit plan, destination integration, port-flow evidence | Not published as mutable state |
| Zone anchors, expected terminal arrays, parent-anchor mapping | Regional generator | Lake destination integration applies first-cascade override before workspace construction; later existing routing stages own route alignment | Routing workspace, feedback compatibility check, snapshot assembly | Routing result adopts ownership state; snapshot assembler copies public arrays |
| Measured overflow accumulator and spillway terminal cells | `RegionalLakeSpillwayFeedback` | Local result maps/sets; imported routing map is mutated in place | Water balance and diagnostic construction | Scalar maps and lake evidence are copied into snapshot |
| `lakeShorelines`, audited shorelines | Shoreline construction, then bathymetry reconciliation | Each stage returns a completed map; no mutable workspace is retained | Ordered qualification, graph-independent consumers | Audited map is placed in snapshot |
| Cascade-aware port and terminal flow maps | `RegionalLakeFlowEvidenceBuilder` | Completed immutable evidence for this generation | `RegionalWaterAccounting`, lake graph, qualification, snapshot | Flow maps are copied by snapshot assembly |
| Lake graph and validation | `RegionalLakeGraphIntegration` | Completed graph is validated before publication | Qualification and snapshot assembly | Graph is published as the completed result |

Ordering constraints: external spillway imports precede routing workspace construction; measured internal overflow follows base drainage; successful imports may trigger one additional drainage resolution; bounded repair and routing publication follow that mutation; shoreline and bathymetry consume the final conditioned terrain; qualification precedes snapshot publication.

Large arrays do not move between lake stages by copy. The existing final snapshot copy boundaries remain in force.
