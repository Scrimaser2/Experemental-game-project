# Lake result publication lifecycle

## Mutable lifetime

1. `generate` owns temporary regional maps, arrays, routing inputs, and the active `RegionalRoutingWorkspace`.
2. Preparation stages return footprint, surface, cascade, and identity maps. Large terrain arrays are shared by reference within the synchronous generation call; they are not copied at each stage.
3. External spillway preparation mutates the active routing import, expected-terminal, terminal, and lake attribution maps before workspace construction.
4. Measured spillway feedback can mutate the same import and attribution state after base drainage. This remains before bounded repair and routing publication.
5. `RegionalRoutingWorkspace.publish` remains the ownership transfer for routing state. It runs only after lake feedback and repair.
6. Shoreline and bathymetry stages return completed geometry/audit values. They do not retain mutable preparation workspaces.
7. Flow maps, graph evidence, qualification diagnostics, and lake maps are passed to the existing snapshot assembler. Existing snapshot copy boundaries detach published collections and arrays.

## Publication guarantees and limits

- There is no single aggregate lake workspace or result retaining mutable aliases.
- Routing publication occurs after legitimate spillway mutation and repair.
- Tests cover retained snapshot fingerprint stability after later regional requests for the tested seeds/orders.
- The bounded archive includes complete production source for these boundaries; the phase does not add a new exhaustive alias audit for every snapshot field.
- Ownership transfer by reference is used only where existing routing publication already drops mutable aliases; array copies remain at established public snapshot boundaries.
