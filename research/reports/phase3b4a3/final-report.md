# Phase 3B.4a.3 — Spatial and streaming architecture

## Verdict

`PHASE_3B4A3_SPATIAL_STREAMING_PARTIALLY_ACCEPTED`

The spatial and streaming code now has explicit coordinate, identity, dependency, materialization, reconciliation, snapshot and cache boundaries. Focused architecture and functional checks pass, and the S01–S28 deterministic scenario matrix has targeted evidence for every row. The phase remains partial because repository `check` is blocked by existing core Detekt debt, the default pre-materialization reservation estimate is not a measured upper bound, the representative real-provider route is headless only, and a broad before/after terrain corpus comparison was not run.

Preserved historical verdict: `PHASE_3B4A2_RENDERER_PARTIALLY_ACCEPTED`.

## Revisions

- Phase 3B.4a.2 reference implementation: `6f3bd4cf55f8024f865ba49b2dda66e493f030aa`.
- Source baseline used for this phase's before/after comparison: `4d9fd8e2131bf94c48ad0523258e91df1818ac82`.
- Phase implementation history: `3ce16aa`, `4e6bff0`, `e268c97`, `b76864d` (decomposition), `ad69ed2` (reports), `3056695` (completion telemetry and S10/S13/S14 regression coverage), `f03b316` (real-provider scenario and benchmark evidence).

## Implemented

- `WorldCoordinateSystem` owns world bounds and coordinate-to-region/chunk mapping, including maximum-edge ownership and partial chunks.
- Typed location, content, canonical surface, materialized snapshot, runtime session and request epoch identities separate persistent content from transient request state.
- `ChunkDependencyResolver` resolves footprint and elevation/feature influence dependencies before provider sampling.
- `RegionalElevationSampler` and `SpatialFeatureExtractor` separate grid sampling/source anchors from feature and constraint-halo extraction. `ExperimentalChunkGenerator` now coordinates these operations.
- `ExperimentalChunkSnapshotData` groups publication data; snapshot construction detaches mutable elevation arrays and grid accessors return detached coordinate buffers.
- `ChunkCandidateSelector`, `ChunkInterestReconciler`, request identity, bounded scheduler, completion publisher and cache policy separate manager policies while preserving one authoritative lifecycle map.
- Surface registry content identity, runtime replacement cleanup, configured world seed propagation and failed GPU candidate disposal handling are corrected and covered by tests.
- Architecture gates discover compiled spatial/streaming classes automatically and detect newly introduced forbidden dependencies in negative fixtures.
- Persistent governance was added to `AGENTS.md` and `docs/architecture/README.md`.

## Verification

- Core tests: **188/188 passed**.
- Final targeted `ChunkStreamingTest`: **22/22 passed**; final full module run includes the real-provider integration route and reservation regression.
- Rendering tests: **29/29 passed**.
- Desktop tests: **30/30 passed**.
- Android `compileDebugKotlin`: passed (SDK XML v4 compatibility warning only).
- `architectureCheck`: passed; spatial (74), streaming (36), regional provider (2) and canonical terrain (21) compiled production classes analyzed. New forbidden dependency fixture detected.
- `:lwjgl3:terrainRendererArchitectureCheck`: passed; terrain screen, lifecycle, scheduler and research isolation checks plus GPU/cycle negative fixtures passed.
- `:core:detektMain`: failed with **132 findings**. Parsed scoped spatial/streaming/materializer/provider production files: **0 findings**. `./gradlew check` was rerun for this phase; see [static analysis](static-analysis.md) for its exact outcome.
- Focused seed 24301 benchmark: before/after chunk fingerprint exactly matched. Its bounded comparison and caveats are in [performance](performance.md).
- Snapshot immutability regression test passed as part of the full core suite.

## Acceptance limits

- The targeted S01–S28 scenario matrix is covered. Its cases combine focused unit/state-machine tests and renderer fakes; it is not equivalent to a full real-provider integration route.
- No end-to-end real-provider campaign covered stationary readiness, movement reversal, teleport, region crossing, eviction return, restricted territory, deferred progress and runtime replacement together.
- Regional provider mathematical internals were left unchanged; orchestration remains in the existing provider boundary because no safe independent ownership split was demonstrated in this phase.
- Completion benchmark includes manager creation, async request, paced polling, publication and close; isolated completion processing is reported separately. Timing dispersion remains high.
- No graphical smoke test or full pre/post corpus comparison for source anchors, feature IDs, normals and collision queries was run. Pre-materialization reservation now bounds queued/running estimated bytes together with resident snapshots; its default estimator remains an estimate.
- No geography qualification was expanded and hydrology mathematics were not changed.

## Next phase

Recommend **Phase 3B.4a.4 — Geography and Hydrology Characterization, Computational Pipeline Decomposition** after closing the remaining Phase 3B.4a.3 streaming performance and real-provider evidence gaps.
