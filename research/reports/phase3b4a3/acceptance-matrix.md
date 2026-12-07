# Acceptance matrix

`PASS` means a targeted deterministic test or executable architecture gate was run in this phase. `PARTIAL` means related behavior exists in tests but the complete requested scenario was not exercised end to end. `NOT RUN` is not a pass.

| ID | Scenario | Status | Evidence |
|---|---|---|---|
| S01 | Stationary initial required working set | PARTIAL | Existing bounded queue/deferred tests; no full real-provider stationary readiness run. |
| S02 | Multiple overlapping consumers | PARTIAL | Shared candidate selection and existing multi-interest coverage; no full synthetic-consumer matrix. |
| S03 | Removal of one shared consumer | PARTIAL | Interest reconciliation uses shared authoritative lifecycle; no new isolated end-to-end assertion. |
| S04 | Required-to-prefetch transition | PASS | `ChunkStreamingTest` required/prefetch lifecycle coverage. |
| S05 | Compatible request deduplication | PASS | Streaming candidate selection and dedup tests. |
| S06 | Incompatible materialization profiles | PASS | Regression test verifies prefetch profile cannot activate via another profile. |
| S07 | Changed source content revision | PASS | Typed identity and cache key revision coverage. |
| S08 | Different world, same chunk coordinates | PASS | `TerrainMeshLifecycleTest.surfaceRegistryInvalidatesSameCoordinateWhenWorldContentOrConfigurationChanges`. |
| S09 | Pending queue saturation | PARTIAL | Existing bounded-queue tests; no full parameterized saturation matrix. |
| S10 | Completion queue saturation | PARTIAL | Bounded publication behavior exists; not all saturation outcomes were run in this phase. |
| S11 | Cache count and byte exhaustion | PARTIAL | Existing budget admission and eviction coverage; not a separate exhaustive matrix. |
| S12 | Deferred progress without movement | PASS | Existing required work deferred by queue cap completes without another interest update. |
| S13 | Priority change and starvation prevention | PARTIAL | Deterministic candidate priority and mesh deferred-peer progress covered; no request-age campaign. |
| S14 | Cancellation followed by equivalent request | PARTIAL | Epoch/dedup behavior covered in existing streaming tests; not separately re-audited. |
| S15 | Stale completion after teleport | PASS | Existing `teleportInvalidatesQueuedOldEpochAndOnlyFarCandidateBecomesResident`. |
| S16 | Worker failure | PASS | Existing explicit streaming and mesh worker failure tests. |
| S17 | Noninterruptible completion after shutdown | PARTIAL | Scheduler lifecycle exposes termination state; full coordinated scenario not run here. |
| S18 | Runtime replacement with pending GPU work | PASS | New deterministic scheduler replacement test asserts old upload/resource retirement. |
| S19 | Restricted source propagation | PARTIAL | Existing qualification/status tests preserved; no new provider campaign. |
| S20 | Independently unqualified regional seam | PARTIAL | Existing shared-boundary qualification semantics retained; not tested with the requested combination matrix. |
| S21 | Protected feature halo across chunk boundaries | PASS | Constraint halo uses configured influence radius and regional dependencies; spatial contract regression suite passed. |
| S22 | Exact maximum-world-coordinate ownership | PASS | Canonical coordinate edge ownership regression. |
| S23 | Non-default world/chunk configurations | PASS | Spatial config tests include non-default sizes and partial edge geometry. |
| S24 | Eviction and deterministic regeneration | PASS | Spatial test verifies identical fingerprint and elevations after cache eviction. |
| S25 | Nonblocking telemetry during generation | PARTIAL | Telemetry snapshot remains lock-bounded; no blocked-worker stress test in this phase. |
| S26 | Surface registry content invalidation | PASS | Added world/content/config invalidation regression. |
| S27 | World seed and terrain seed consistency | PASS | Bootstrap test verifies non-default seed propagation; launcher diagnostics use runtime seed. |
| S28 | Failed unpublished GPU candidate cleanup | PASS | Added fake-device test verifies failure lockout and surfaces cleanup failure. |

Architecture discovery/negative fixtures: **PASS**. Complete behavioral acceptance campaign: **NOT COMPLETE**.
