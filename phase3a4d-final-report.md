# Phase 3A.4d — L1 Output Contract and Experimental L2 Integration

## Verdict

**Spatial contract and minimal experimental L2 integration implemented; qualification remains focused and incomplete.** Production geography generation is unchanged. The new adapter reuses `CachedRegionalTerrainProvider`. The Phase 3A.4a result remains `PHASE_3A4A_PARTIALLY_QUALIFIED`; no historical physical blockers or tolerances were changed.

## Architecture and coordinate contract

See [spatial-architecture.md](spatial-architecture.md), [coordinate-system.md](coordinate-system.md), [l1-spatial-contract.md](l1-spatial-contract.md), [terrain-capabilities.md](terrain-capabilities.md), and [l2-chunk-contract.md](l2-chunk-contract.md).

- World positions use finite `Double` meters from origin `(0,0)`; X and Y follow the regional raster axes. Elevation values are meters in the source datum (no external geodetic datum is asserted).
- Current world extent is 350,000 m. Region bounds are half-open, except the closed maximum world edge, which belongs to the final region. Out-of-world requests throw; coordinates do not wrap.
- L1 terrain values are cell-centered. The public sampler chooses the containing cell center by floor-index ownership (ties therefore choose the lower raster index) and does not interpolate between cells or across regions.
- Chunk keys are signed integers in configurable chunk units. Default chunks are 250 m square with 250 m sample spacing; world-edge chunks are clipped. Absolute world coordinates make matching chunk-edge queries repeatable.
- Spatial identity hashes schema, world identity, configuration identity, and chunk key. Content revision is separate and fingerprints sampled original/conditioned values and water feature IDs.

## Implemented behavior

- `L1SpatialContract` wraps the existing regional provider and exposes region lookup, original and conditioned elevation, component capability states, and a regional detail view that retains adaptive sample positions and elevations.
- `ExperimentalChunkGenerator` materializes immutable snapshots on request and reuses one regional snapshot per source region within each chunk request.
- Snapshots expose stable spatial identity, source regions and statuses, clipped bounds, capabilities, sample dimensions, detached elevation arrays, canonical physical river crossing IDs, and a content fingerprint.
- Lake footprints remain discoverable as identifiers, while lake shoreline/bathymetry are explicitly unsupported for gameplay. Regional `PASS` is not interpreted as independent lake closure or global correctness.
- Production entry points and default world generation were not modified.

## Focused evidence

Corpus: seed `24301`, existing lake-free case, region `(10,19)`. Two neighboring unique 250 m chunks (`(640,1216)` and `(641,1216)`) plus one repeat were generated. Each has four corner samples at 250 m spacing. Shared absolute-coordinate original and conditioned elevations compared exactly. Stable spatial IDs and content fingerprints repeated exactly. Region generation was one miss; the two later requests were cache hits (capacity 2, no eviction).

Two final-run measurements of first chunk generation were 0.768 s and 0.783 s (median 0.776 s). These are single-run JVM test timings including chunk sampling, capability assembly, and hashing; they are not a broad performance claim. The two elevation arrays contain 64 bytes of primitive sample payload (two arrays × four doubles). Observed live-heap deltas varied with GC (+21.7 MiB in one run and negative in another), so peak memory is not established.

Coordinate checks cover origin, exact region boundary, closed world edge, and negative-coordinate rejection. Deterministic identity checks cover same location and changes in location/world identity. See `metrics/` for compact records.

## Qualification inventory and limits

Only the focused lake-free chunk case was executed through the new L2 adapter. The following requested cases remain unverified in this phase and must be run before claiming readiness for gameplay materialization:

- River crossing identity preservation and crossing continuity.
- Adaptive routing case `(285101, region 12,16)` through the regional detail view.
- Actual neighboring L1 region seam, including source physical seam qualification.
- Lake-bearing case and unsupported shoreline/bathymetry propagation.
- Known unsatisfied case `(229668, region 13,18)` propagation through L2.
- Four-chunk corner, chunk world-edge, request-order corpus, and broader consumer mutation isolation checks.

No visual diagnostic was produced: the existing tools are research-map oriented and a new visualization would exceed this bounded adapter pass. Compact numerical evidence is retained instead. There is no new hydrological algorithm or physical qualification campaign.

Inherited Phase 3A.4a blockers remain: incomplete independent lake balances and cascade measurements, unqualified shoreline geometry/seams, incompatible shared shoreline intervals, and maximum terrain displacement above the unchanged 100 m limit (203.621 m in the established report).

## Verification

- Focused spatial tests: **3/3 PASS**.
- Complete `:core:test`: **226/226 PASS**, 25 suites, 0 failures, 0 errors, 0 skipped.
- `git diff --check`: PASS.
- No 20-seed or 200-seed campaign and no full Phase 3A.4a replay were run.

## Runtime/cache evidence

The focused provider run recorded 3 requests, 2 hits, 1 miss, 1 generated region, 0 evictions, and cache capacity 2. This confirms reuse for repeated/equivalent local chunk requests; it does not measure large-region streaming or memory pressure.

## Recommended next stage

Do not treat this focused adapter evidence as full acceptance for Phase 3B.1. First close the unverified supported-case checks above. Then proceed to **Phase 3B.1 — Gameplay Chunk Materialization and Streaming Foundation** with a bounded cache, priority requests, cancellation, async-compatible generation, camera-independent activation, and initial visualization. Keep lake geometry excluded until independently qualified.

## Revision references

- Baseline inspected: `35c1115` (`feat: add bounded L1 regional runtime provider`), worktree initially clean.
- Earlier phase references: Phase 3A.3 `ed0cda2`; Phase 3A.4a implementation `e781bbc`; Phase 3A.4a finalization `08b9694`; Phase 3A.4b implementation `763a969b9ecda323a2ae05ddace61fae057a5ac2`.
- This report describes the implementation and focused measurements in the current working tree. A phase commit was not created.
