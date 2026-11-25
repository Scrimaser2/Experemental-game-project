# Phase 3A.3 — Implementation and Qualification Status

## Implemented in this working tree

- Extended the regional hydrology contract with immutable views of authoritative logical lake IDs, lake surfaces, parent flooded fractions and physical intersections, ownership, lake precipitation/losses, accounting transfers, physical crossings, graph edges, spillway parent cells/destination, terminal state, and upstream/downstream lakes. The global effective graph remains the source of truth; regional contract construction does not solve lake levels or discharge again.
- Split each physical source into land precipitation, land loss, lake precipitation, and lake loss, and distribute these four terms independently to regional children.
- Resolved parent routes to the first authoritative flooded lake and routed terrestrial accumulation into logical lake nodes. Added a typed graph validator for lake inflows, spillways, cascades, cycles, invalid references, and bypasses.
- Added a deterministic fractional area refiner. It clips parent flooded fractions to the physical region and checks area conservation. A fractional cell is not asserted to define a unique vector shoreline.
- Fixed source-budget validation so that graph sources attached to `cell:*` are compared with terrestrial runoff, while lake sources remain accounted at `lake-node:*`.
- Added focused lake contract fixtures (16 currently pass using the direct compiler/JUnit stub runner described below).

## Focused replay evidence

The seven requested transfer IDs were replayed across 19 generated regional rows. Results: 17 `UNSUPPORTED_LAKE_SHORELINE`, one `UNSUPPORTED_TOPOLOGY_EMBEDDING`, and one `UNSATISFIED_CONSTRAINTS`. Thus none of the eight original lake rows is qualified PASS. The first blocker is intentional: the current parent representation provides area fractions but no unique shoreline geometry. The latter two rows retain a route embedding failure (seed 31693, `raster:2896:2720`, region 12,2; parent route 4298) and a collapsed receiver-chain destination failure (seed 31693, `raster:1504:1328`, region 13,0). Focused regional mass-balance residuals are on the order of 1e-6 m³/year and boundary/port discrepancies are below 1e-6 m³/year in the emitted rows; those results do not compensate for geometry or graph failures.

Fractional footprint area checks passed for all emitted footprints with near floating-point level area discrepancy. `shoreline-geometry-validation.csv` deliberately reports `NOT_QUALIFIED_FRACTIONAL_ONLY`, and `spillway-validation.csv` reports `OUTFLOW_ROUTE_NOT_IMPLEMENTED`. Actual outgoing quantities are not copied from expected graph discharge. The prior 31693 lake-touching cross-region elevation checks and the full 40-row replay have not passed qualification.

## Qualification limits and remaining work

This is not a completed Phase 3A.3 qualification. The implementation does not yet provide vector shorelines, actual spatial spillway/outlet routes, stitched lake balances and port provenance, lake-aware cross-region elevation continuity, the full 28-case synthetic matrix, original 10-region/9-transfer regression, 40-row extended replay, full core suite, benchmark comparison, or the complete requested artifact set and stitched exports. Existing lake-free behavior has not been re-qualified in this change set. Do not proceed to production integration or Phase 3B based on this status.

Standard Gradle verification is blocked in this environment by the unavailable project JDK 21 and incomplete Gradle dependency resolution. Main Kotlin sources compiled directly with the cached Kotlin 2.3.20 compiler and cached dependency jars. Focused lake tests were compiled and invoked with temporary JUnit stubs outside the repository; all 16 passed. The direct compiler and focused replay are useful evidence, but they do not replace the complete regression suite.

Production terrain generation remains unchanged. Phase 3B interface guidance remains: consume the authoritative L1 original/conditioned terrain, effective rivers and physical quantities, global lake IDs/surfaces/footprints/shorelines/spillways, adaptive patches, and canonical boundary constraints; do not recompute global hydrology. The interface is not yet qualified for gameplay consumption.
