# Routing result contract

`RegionalRoutingResult` is an internal final aggregate grouped into route ownership, source state, port state, `RegionalResolvedRoutes`, and `RegionalRoutingEvidence`. Resolved routes carry mandatory downstream edges, inherited/transit cells, adaptive patches and paths, typed connector routes, routing entry assignments, and connector paths. Evidence carries search-budget state, path-search diagnostics, fixed downstream edges, and optional repair diagnostics.

The aggregate is not a second `RegionalTerrainResult`: it excludes lake physics ownership, renderer/streaming state, research export, water-accounting policy, and snapshot assembly. Existing result access is retained through getters over the grouped values.

`RegionalRoutingWorkspace.publish` adopts output arrays and collections without full deep copies, then nulls its route/source/port/buffer roots. A workspace accessor after publication throws. Tests verify backing identity and workspace retirement. Snapshot assembly receives value groups and has no workspace dependency; established snapshot copies remain at existing boundaries.

This is lifecycle-based ownership, not deep immutability by type. Internal properties can reference mutable JVM collections. The generator and downstream consumers treat the transferred data as read-only; `RegionalTerrainResult.copyResult()` detaches arrays and collections for retained copies. The repair diagnostic remains internal and does not change public qualification/status/message semantics. An early route-conflict return keeps the established failed-result path and does not publish a success aggregate.
