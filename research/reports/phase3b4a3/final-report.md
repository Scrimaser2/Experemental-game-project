# Final report

## Verdict

`PHASE_3B4A3_SPATIAL_PARTIALLY_ACCEPTED`

The implementation creates authoritative coordinate, identity and dependency boundaries; separates multi-consumer candidate selection and interest reconciliation; moves fingerprint serialization and source qualification into focused components; and repairs the identified cache, runtime replacement, seed and GPU candidate cleanup cases. The new spatial jdeps gate discovers compiled production classes automatically and detects an unlisted forbidden dependency fixture.

The phase does **not** meet its complete acceptance criteria. Five scoped core Detekt findings remain, the normal repository `check` remains blocked by historical findings outside this scope, no controlled before/after performance study was completed, and the complete 28-scenario/real-provider graphical campaign was not run. These gaps are listed rather than represented as passes.

## Preserved baseline

- Base source revision: `4d9fd8e2131bf94c48ad0523258e91df1818ac82`.
- Historical Phase 3B.4a.2 verdict remains `PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED`.
- No hydrology mathematics or qualification campaign was changed or launched.

## Implemented

- Shared `WorldCoordinateSystem` owns region/chunk mapping, edge ownership and supported grid bounds.
- Typed spatial/content/snapshot/runtime/request identities distinguish location, content and runtime generations.
- `ChunkDependencyResolver` resolves footprint, sample, anchor and constraint-halo regions before provider loads.
- `ChunkCandidateSelector` and `ChunkInterestReconciler` separate footprint/policy decisions from the manager's authoritative lifecycle map.
- `SpatialSnapshotFingerprintBuilder` receives a structured input and serializes canonical field groups in the existing byte order.
- `SourceQualificationPolicy` maps regional evidence to explicit feature capabilities.
- `TerrainSurfaceRegistry` includes world/configuration/content revision in cache validity.
- Runtime replacement retires old scheduler work and GPU state; runtime activation rollback and initial interest publication are covered.
- Configured world seed reaches terrain-surface setup and diagnostics.
- Failed unpublished GPU-candidate cleanup locks further allocation and surfaces disposal failure.
- Architecture analysis auto-discovers complete compiled package scopes and uses fully qualified class identities.

## Verification

- Full core suite at the integration checkpoint: **183/183 passed**; after the final fingerprint/qualification extraction, affected focused spatial and streaming suites passed **27/27**.
- Rendering tests: **29/29 passed**.
- Desktop tests: **30/30 passed** after fixing a racy test wait to observe lifecycle failure publication.
- Focused spatial and streaming tests after the final spatial-policy/fingerprint extraction: **27/27 passed**.
- Android `compileDebugKotlin`: passed in the full module verification command (SDK XML version warning only).
- `architectureCheck` and `:lwjgl3:terrainRendererArchitectureCheck`: passed; negative fixtures were detected.
- `:core:detektMain`: **137 findings**, including 5 in spatial/streaming scope.
- `:rendering:detektMain`: 7 legacy findings; `:lwjgl3:detektMain`: 7 legacy findings.
- `./gradlew check`: blocked by core Detekt. The final `./gradlew check` run failed in `:core:detekt` with 281 findings.

## Limits

No graphical smoke test, controlled performance/allocation comparison, complete real-provider streaming scenario, or full S01–S28 campaign was executed. Exact fingerprint equality is protected by deterministic/hash-order tests and the byte encoding order was preserved; there is no archived before-source corpus covering all requested terrain, surface, normal and collision cases.
