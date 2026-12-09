# Workspace alias inventory

| Field group | Creator / mutable owner | Consumers and lifetime | Published form / copies |
|---|---|---|---|
| `zoneAnchorByChild`, `expectedTerminalByChild` | Source/boundary preparation; workspace adopts arrays | Transit alignment and repair may mutate; diagnostics read | Transferred by reference; generator copies both arrays for snapshot adaptive output. |
| `expectedTerminalByAnchor`, `terminals` | Route/source preparation; workspace adopts map/set | Route embedding, drainage, repair, terminal diagnostics | Transferred; snapshot boundary uses copies/derived maps. |
| `localRunoff`, `physicalSourceParentsByChild` | Source allocation; workspace adopts array and per-cell linked sets | Drainage, repair, water balance, diagnostics | Transferred; runoff follows existing snapshot copy getter; physical parents become detached sets. |
| `expectedByTerminal`, `imported` | Source allocation; workspace adopts maps | Repair and lake accounting; lake spillway adds imports before publish | Transferred; snapshot maps use `toMap()`. |
| `crossingChild`, `portChildByTransferId` | Spatial port assignment; workspace adopts maps | Connectors, lake and transfer diagnostics | Transferred into result; used to form transfer outputs. |
| `mandatoryDownstream`, `inheritedRiverCells`, `transitPathCells` | Workspace route buffers | Transit/parent embedding, repair and diagnostics | Transferred; final snapshot uses existing map/set copies. |
| `boundaryPathDestination` | Workspace buffer | Parent terminal relocation and repair | Intermediate only; not in final aggregate. |
| `expectedTerminalsBeforeTransit`, `anchorsBeforeTransit`, `boundaryDestinationsBeforeTransit` | Workspace initialization/checkpoint | Route/repair pre-state checks | Intermediate only. |
| `transitRouteRequests` | Transit router | Transit coordination | Intermediate only. |
| Adaptive patches/paths, typed routes, entry/path maps | Adaptive and typed resolvers | Connector validation, diagnostics, flow outputs | Transferred; snapshot uses existing list/map copy boundary. |
| `searchBudgetExhausted`, `lastPathSearchDiagnostic` | Conflict-aware path search | Failure classification and diagnostics | Transferred as evidence. Repair diagnostic retained internally too. |

The table is based on current source. Arrays/collections are adopted only where ownership is transferred. Workspace roots are cleared at publication. The generator's temporary buffer aliases have no post-publication reads; subsequent assembly accesses the aggregate.
