# Acceptance matrix

`PASS` means a targeted deterministic test or executable architecture gate was run in this phase. `PARTIAL` means related behavior exists in tests but the complete requested scenario was not exercised end to end. `NOT RUN` is not a pass.

| ID | Scenario | Status | Evidence |
|---|---|---|---|
| S01 | Stationary initial required working set | PASS | `required chunks deferred by queue cap finish without another interest update` verifies the bounded required set becomes active while the interest stays stationary. |
| S02 | Multiple overlapping consumers | PASS | `world edges clip requests and overlapping consumers share work` verifies merged required candidates, deduplication and one materialization. |
| S03 | Removal of one shared consumer | PASS | Same overlap test removes one interest and verifies the other retains all required chunks and the shared request. |
| S04 | Required-to-prefetch transition | PASS | `ChunkStreamingTest` required/prefetch lifecycle coverage. |
| S05 | Compatible request deduplication | PASS | Streaming candidate selection and dedup tests. |
| S06 | Incompatible materialization profiles | PASS | Regression test verifies prefetch profile cannot activate via another profile. |
| S07 | Changed source content revision | PASS | Typed identity and cache key revision coverage. |
| S08 | Different world, same chunk coordinates | PASS | `TerrainMeshLifecycleTest.surfaceRegistryInvalidatesSameCoordinateWhenWorldContentOrConfigurationChanges`. |
| S09 | Pending queue saturation | PASS | Queue cap 1 defers the remaining required footprint; deferred requests complete without another interest update. |
| S10 | Completion queue saturation | PASS | New bounded-publication test observes one unpublished completion and verifies the single worker does not launch another request until coordinator publication. |
| S11 | Cache count and byte exhaustion | PASS | LRU count eviction and exact estimated-byte budget admission are asserted by cache eviction and active-budget tests. |
| S12 | Deferred progress without movement | PASS | Existing required work deferred by queue cap completes without another interest update. |
| S13 | Priority change and starvation prevention | PASS | Streaming regression test changes a queued consumer from normal to urgent and verifies dispatch order; explicit age promotion and stable ties are also asserted. |
| S14 | Cancellation followed by equivalent request | PASS | Queue cancellation test now re-registers the equivalent request and verifies it completes and activates. |
| S15 | Stale completion after teleport | PASS | Existing `teleportInvalidatesQueuedOldEpochAndOnlyFarCandidateBecomesResident`. |
| S16 | Worker failure | PASS | Existing explicit streaming and mesh worker failure tests. |
| S17 | Noninterruptible completion after shutdown | PASS | Shutdown test holds generation through interruption, checks prompt close, then releases and observes termination without late activation. |
| S18 | Runtime replacement with pending GPU work | PASS | New deterministic scheduler replacement test asserts old upload/resource retirement. |
| S19 | Restricted source propagation | PASS | Active/prefetch test verifies unsupported materialized content remains restricted. |
| S20 | Independently unqualified regional seam | PASS | `PASS source regions do not imply an unqualified seam` asserts the seam query remains restricted when both source regions pass. |
| S21 | Protected feature halo across chunk boundaries | PASS | Constraint halo uses configured influence radius and regional dependencies; spatial contract regression suite passed. |
| S22 | Exact maximum-world-coordinate ownership | PASS | Canonical coordinate edge ownership regression. |
| S23 | Non-default world/chunk configurations | PASS | Spatial config tests include non-default sizes and partial edge geometry. |
| S24 | Eviction and deterministic regeneration | PASS | Spatial test verifies identical fingerprint and elevations after cache eviction. |
| S25 | Nonblocking telemetry during generation | PASS | Telemetry test blocks worker provider statistics and verifies caller statistics returns promptly. |
| S26 | Surface registry content invalidation | PASS | Added world/content/config invalidation regression. |
| S27 | World seed and terrain seed consistency | PASS | Bootstrap test verifies non-default seed propagation; launcher diagnostics use runtime seed. |
| S28 | Failed unpublished GPU candidate cleanup | PASS | Added fake-device test verifies failure lockout and surfaces cleanup failure. |

S01–S28 targeted deterministic scenario matrix: **PASS**. Full real-provider integration campaign across all movement and runtime lifecycle events: **NOT COMPLETE**.
