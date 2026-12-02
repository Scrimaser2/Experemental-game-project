# Phase 3A.4d.1 — Final Report

## Verdict

**`PHASE_3A4D1_PARTIALLY_ACCEPTED`**

The L1–L2 contract defects confirmed in code were corrected and the normal core suite passed. Four acceptance cases passed. Case C lacks the adaptive source observations needed for its requested verification; Case D crosses a source region whose status is `UNSATISFIED_CONSTRAINTS`, so physical seam qualification is blocked. These are explicit source limitations, not spatial-engine qualification.

The inherited verdict remains **`PHASE_3A4A_PARTIALLY_QUALIFIED`**. Production geography generation and hydrological algorithms were not changed.

## Implementation

- Point elevation queries now use safe indexed reads. Bulk-copy accessors remain available for consumer-owned arrays.
- Chunk requests reuse regional snapshots and use narrow detached views for ports, footprints, and adaptive detail, avoiding `copyResult()` raster-layer copies on the spatial path.
- Half-open ownership is consistent: exact internal boundaries belong to the positive-side region/cell. Only the maximum world edge is closed. Invalid and out-of-world requests reject explicitly.
- Chunk axes include exact endpoints and retain actual absolute coordinates, including a shorter terminal interval and clipped world-edge chunks. A hard 1,000,000-sample ceiling is checked before coordinate or elevation arrays are allocated.
- Spatial identity includes world/configuration identity and physical partition dimensions, but not sample spacing. Content revision is the separate, deterministic `spatial-content-v3` SHA-256 over identity, exact bounds/grid, elevations, source graph revisions/status/scope, capabilities, water records, and adaptive observations.
- River records retain canonical IDs, coordinates, source/destination regions when available, direction, reported annual volume, available connector geometry, owner region, shared-boundary visibility, and explicit lack of independent route qualification.
- Lake records are filtered using positive-area footprint-cell bounds, retain canonical identity and clipped bounds, and remain unqualified with shoreline/bathymetry unsupported.
- Snapshot arrays, nested feature geometry, boundary descriptors, adaptive observations, maps, and lists are detached or unmodifiable.
- Shared chunk boundaries expose orientation, exact coordinate sequence, both elevation layers, sampled source regions/statuses, crossing IDs, and capability state.

See [spatial-architecture.md](spatial-architecture.md), [coordinate-system.md](coordinate-system.md), [l1-spatial-contract.md](l1-spatial-contract.md), [l2-chunk-contract.md](l2-chunk-contract.md), [water-feature-contract.md](water-feature-contract.md), and [boundary-contract.md](boundary-contract.md).

## Audit resolution

Six review items were confirmed and fixed: per-point regional array copies, missing terminal grid samples, cell ownership documentation mismatch, physical chunk identity collisions, incomplete fingerprints, and dropped crossing coordinates. The lake refiner itself already filtered global lake inventory to regional intersections; the chunk adapter still attached every regional lake to every chunk, and now filters to local footprint bounds. Capability propagation and collection immutability were incomplete and are hardened. Evidence and remaining constraints are in [audit-resolution.md](audit-resolution.md).

## Six-case acceptance

| Case | Outcome | Evidence |
|---|---|---|
| A — seed 24301, region (10,19), lake-free | **PASS** | Neighbor edges, four-chunk corner, 250/25/5/60/1 m grids, exact endpoints, no lake records, mutation isolation, repeated fingerprint, cache eviction/regeneration |
| B — seed 285101, region (11,16), river transit | **PASS** | Actual crossing ID/coordinate, source and destination region, direction, volume, scope, stable repeat, unqualified physical continuity |
| C — seed 285101, region (12,16), adaptive routing | **BLOCKED_BY_SOURCE_LIMITATION** | Provider result is `PASS` but contains 0 adaptive patch nodes, 0 route vertices, and 0 typed routes. The bounded provider does not reproduce the benchmark dependency-closure inputs needed to materialize the requested detail. Adapter preserves all available data and does not fabricate samples. |
| D — seed 24301, regions (10,19)/(11,19), actual L1 boundary | **BLOCKED_BY_SOURCE_LIMITATION** | Shared coordinate and sampled elevations agree. West source is `PASS`; east source is `UNSATISFIED_CONSTRAINTS`; there are 0 common crossing IDs. Physical source seam remains unqualified. |
| E — seed 24301, lake 46, region (9,14) | **PASS** | Local footprint query returns the canonical lake only where its footprint intersects; shoreline/bathymetry remain unsupported and chunk suitability is `UNSUITABLE`. |
| F — seed 229668, region (13,18) | **PASS** | `UNSATISFIED_CONSTRAINTS` and component state `UNSATISFIED` propagate to the chunk; suitability is `UNSUITABLE`. |

All six outcomes are explicit; no mandatory scenario is `NOT_RUN`. The two blocked cases prevent full focused acceptance.

## Verification

- Focused spatial and six-case tests: **12/12 PASS** (7 spatial regression tests + 5 acceptance test methods; Case C is correctly reported as a blocked source condition within a passing assertion test).
- Full normal `:core:test`: **235/235 PASS**, 26 suites, 0 failures, 0 errors, 0 skipped (221.5 s summed test-method time).
- `git diff --check`: PASS.
- No Phase 3A.4a replay, broad seed campaign, or full-region gameplay-resolution materialization was run.

## Allocation and runtime evidence

A real JVM thread-allocation measurement compared 2,601 point reads using the former bulk-copy access pattern against indexed reads on the same cached regional snapshot:

- Before: **170,542,368 allocated bytes**, 5,202 full-array copies, 13.9 ms.
- After: **0 allocated bytes**, 0 full-array copies, 0.330 ms.

Warm post-initialization chunk-generation measurements were single observations after two warm-ups. At 250/25/5/1 m spacing they sampled 4/121/2,601/63,001 points, allocated 65,360/91,200/554,304/11,316,336 bytes, and retained primitive elevation payloads of 64/1,936/41,616/1,008,016 bytes. These measurements include snapshot, feature/fingerprint, and runtime allocations; primitive payload is not complete snapshot size. The 1 m values are nearest-cell resampling, not new physical terrain detail. One first chunk request measured 204.2 ms and included cold regional work; it is not a general runtime claim.

The seed 24301 acceptance provider recorded 22 requests, 20 hits, 2 misses/generated regions, 0 evictions, capacity 2. A separate capacity-1 regression forced eviction and regeneration and verified identical arrays and content fingerprint.

See `metrics/` for compact records. Allocation measurements were collected on the test JVM via `ThreadMXBean`; GC-sensitive heap deltas are not used as peak-memory claims.

## Remaining limits and gameplay suitability

This adapter remains experimental and renderer-independent. `EXPERIMENTAL_BASELINE_ONLY` is not gameplay-ready. Chunks with unsupported/unsatisfied components are `UNSUITABLE`. Adaptive detail is only available when supplied by the source. Lake shoreline/bathymetry, regional seams, independent lake closure/cascades, and global correctness remain unqualified. The inherited 100 m terrain displacement limit is unchanged; the established maximum remains 203.621 m.

## Next stage

Proceed to **Phase 3B.1 — Gameplay Chunk Materialization and Streaming Foundation** after resolving or explicitly accepting the two source-backed blockers in Cases C and D. The phase can implement lifecycle, bounded cache, prioritized/deduplicated/cancellable requests, and resource budgets, while preserving qualification gates and excluding unsupported lake terrain. Do not treat this report as global spatial qualification.

## Reproduction

Commands and source references are in [reproduction.md](reproduction.md). Implementation baseline was HEAD `b182771`; source history includes Phase 3A.4d commit `416e52d`. Implementation and acceptance artifacts: commit `d9d580e79465cccf4dae00741948d77145f6d544`.
