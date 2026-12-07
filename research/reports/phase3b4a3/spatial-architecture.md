# Spatial architecture

## Ownership

`WorldCoordinateSystem` is the authoritative world/region/chunk coordinate owner. `ChunkDependencyResolver` computes canonical region dependencies before provider access. `RegionalElevationSampler` operates on loaded immutable regional snapshots to sample grids and collect source anchors. `SpatialFeatureExtractor` handles water/adaptive features and configured constraint influence halos. `SourceQualificationPolicy` determines capability from explicit source evidence. `ExperimentalChunkGenerator` coordinates these components and snapshot publication instead of implementing every operation.

`ExperimentalChunkSnapshotData` groups qualifications, geometry/elevation buffers, feature metadata and source provenance. Published snapshots defensively detach input elevation arrays and grid coordinate arrays. `SpatialSnapshotFingerprintBuilder` preserves canonical encoding order.

## Identity and coordinates

- `SpatialChunkId` means world/configuration/partition plus chunk coordinates.
- `CanonicalSurfaceId` adds source content revision, surface configuration and algorithm version.
- `MaterializedSnapshotId` adds representation profile.
- `RuntimeSessionId` and `ChunkRequestId` identify a transient publication attempt, never persistent content.
- Coordinate boundaries, maximum-world ownership and partial chunks are centralized in `WorldCoordinateSystem` using shared `WorldSpatialConfig`.

## Verification and limits

Core spatial contract and streaming tests passed within core 184/184. The real seed 24301 chunk retained the same content fingerprint before and after refactoring. The full requested multi-case pre/post corpus (anchors, features, normals, collision and multiple profiles) is not archived, so deterministic equivalence is partial. Qualification limitations remain unchanged.
