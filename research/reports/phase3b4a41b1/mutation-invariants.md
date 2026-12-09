# Coordinated mutation invariants

| Operation | Coupled state | Verified invariant |
|---|---|---|
| Transit port relocation | crossing→child mapping; imported flow for entry OR expected terminal volume + active terminal set for exit | Volume remains conserved and canonical owner follows the relocated port. Direct success/failure tests. |
| Parent terminal relocation | terminals, expected flow, crossing and transfer assignments, expected terminal maps, zone anchor, boundary destination, mandatory-edge retirement | All dependent mappings target replacement; old endpoint can be reassigned only under existing source/runoff/import conditions. Direct workspace test. |
| Route application | mandatory edge map, path cells, expected destination | Compatible edge reused/extended; unrelated incompatible edge remains unchanged. Direct route tests. |
| Parent/collapsed embedding | parent receiver chain, child route, terminal relationship | Collapsed parent resolves through first distinct child receiver and reaches the target outlet child. Direct tests. |
| Repair before transfer | constructed route and expected terminal | Route must reach active target before physical volume changes; failed route leaves transfer unapplied. |
| Repair after transfer | route/account mutation, subsequent drainage result | Existing partial mutation remains if later drainage fails; no implied transaction rollback. Direct injected failure test. |

Coupled operations stay on `RegionalRoutingWorkspace`. Failure semantics are characterized directly rather than assumed to be atomic rollback.
