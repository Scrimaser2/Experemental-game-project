# Architecture evidence

## Canonical boundaries

- Coordinate ownership is centralized in `WorldCoordinateSystem`; adapters delegate to it.
- `SpatialChunkId`, `CanonicalSurfaceId`, `MaterializedSnapshotId`, `RuntimeSessionId` and `ChunkRequestId` keep location, content and runtime publication generations distinct.
- Dependency resolution returns canonical sorted region dependencies before regional snapshots are fetched.
- Candidate selection and interest reconciliation operate on streaming domain types and the manager's single authoritative lifecycle map.
- Workers capture a typed request/session identity and publish through a bounded completion queue; update-thread code checks that identity before lifecycle mutation.
- Qualification remains distinct from materialization and surface availability.
- Surface registry identity includes world, configuration, source/content revision and algorithm/surface configuration.

## Executable gates

Latest `architectureCheck` and `:lwjgl3:terrainRendererArchitectureCheck` passed.

Automatic jdeps discovery reported:

| Scope | Production JVM classes |
|---|---:|
| Spatial | 59 |
| Streaming | 32 |
| Regional provider | 2 |
| Canonical terrain | 21 |

A newly added spatial test fixture was auto-discovered and its forbidden GPU dependency was rejected without changing an allowlist. Existing renderer `Mesh` and dependency-cycle negative fixtures were detected. Full resolved JVM and Android production classpaths were scanned; declared Gradle project direction and root layout checks passed.

These checks establish bytecode dependency direction. They do not prove all lifecycle semantics; the behavioral tests in the acceptance matrix provide separate evidence.

## Scope limits

The new gate does not implement all remaining repository-wide logical architecture rules. No rendering, hydrology, terrain synthesis, or qualification algorithm was redesigned.
