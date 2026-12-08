# Workspace ownership

`RegionalTerrainGenerator.generate` creates the workspace after it has resolved authoritative child and anchor destinations. Its lifetime is one regional generation call. The generation thread is its sole mutable owner; workers and renderers do not receive it.

`RegionalRouteOwnershipState`, `RegionalRoutingSourceState`, and `RegionalRoutingPortState` group adopted references. The workspace creates route-owned mandatory edges, transit requests/cells, adaptive-route records, and pre-transit restoration arrays. It does not duplicate large terrain or hydrology arrays.

Allowed mutation is performed by routing components: transit segment routing, adaptive routing, route embedding, port relocation, parent embedding, and drainage repair. Read-only consumers include path search and terminal traversal. Snapshot assembly receives copied or immutable published values after routing and validation complete.

Coordinated operations include `relocateTransitPort` and `relocateParentTerminal`, which update related port, volume, terminal, and destination state together. Transit rerouting restores the saved pre-transit mappings before applying the deterministic sorted reroute plan. Failed operations preserve the pre-existing mutation semantics; the refactor adds no rollback behavior.

The workspace intentionally contains no render, streaming, export, qualification, snapshot assembly, or global-world lifecycle policy.
