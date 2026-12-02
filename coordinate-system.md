# Canonical Coordinate System

## Existing source convention

The regional partitioner represents physical positions and region bounds in meters. The world origin is `(0,0)` and both axes increase with the corresponding raster index. The current partition extent is 350,000 m, region bounds are half-open, and the final world edge is closed and assigned to the final region. A region can be partial at the world edge. L1 terrain values are stored at cell centers: `min + (index + 0.5) * cellSizeM`.

## Public contract

- `WorldPosition(xMeters, yMeters)`: finite coordinates in meters from origin `(0,0)`.
- `RegionId(x,y)`: stable integer region grid coordinate.
- `ChunkKey(x,y)`: stable signed integer chunk grid coordinate, chunk size is configuration.
- `SpatialBounds`: physical half-open bounds for ownership; world maximum edges are accepted by lookup and belong to the last region.
- Elevations and conditioning are meters relative to the source terrain elevation datum; this phase does not assert an external geodetic datum.
- Out-of-world sampling throws. No wrapping is applied.

Region ownership is `floor(position / regionSize)` except an exact maximum world coordinate, which maps to the last region. L1 lookup uses `floor((position - region.min) / cellSize)` and clamps only to valid cell indices for the closed world edge. This is a nearest cell-center *ownership* lookup, not interpolation. Coordinates remain `Double` to retain meter precision at the current world scale.

Chunk bounds are derived from integer key times configured chunk size, clipped to world bounds; therefore edge chunks can be partial. Chunk sample positions are absolute world positions, so adjacent chunks query identical values at a shared coordinate. The current 250 m chunk and 250 m sample spacing yields four corner samples for a full chunk. This is an experimental contract, not a gameplay resolution recommendation.
