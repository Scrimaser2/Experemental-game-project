# Routing contracts

## Input

`RegionalRoutingInput` explicitly carries region bounds and dimensions; parent-cell mappings and receivers; ownership and land mask; original and conditioning-reference elevation; precipitation/loss arrays and physical source terms; spatial boundary ports and shared boundary elevations; conditioning/routing limits; and a terrain sampler. Large arrays are passed by reference as read-only computational inputs.

## Mutable state

`RegionalRoutingWorkspace` adopts route ownership, source and port state and owns routing-produced maps, sets, route lists, and reroute restoration snapshots. Its internal mutation methods encode port/terminal changes that must remain coordinated.

## Outputs

The components publish focused records such as `RegionalTransitRoutingResult`, `RegionalTransitSegmentResult`, and `RegionalDrainageRepairResult`. Resolved route/port/terminal/adaptive values are then passed to existing `RegionalSnapshotFlows`, `RegionalSnapshotAdaptive`, and `RegionalSnapshotCore` assembly contracts. There is deliberately no all-generation result wrapper or per-cell object layer. A single aggregate `RegionalRoutingResult` contract has not been introduced; the generator still reads workspace output for snapshot publication.

Canonical transfer and crossing IDs remain unchanged. Output lists/maps retain the previous route ordering, and floating-point arrays are not recomputed by the contract layer.
