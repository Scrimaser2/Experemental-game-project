# Canonical Coordinate System

World positions are finite `Double` meters from origin `(0,0)`, with axes increasing with the source raster indices. `SpatialBounds` requires finite endpoints and nonnegative extents. The current default world extent is 350,000 m, region size is 16,000 m, and L1 cell size is 250 m.

## Ownership

Region and base-cell ownership are half-open: an exact internal boundary belongs to the region or cell on its positive X/Y side (`floor((coordinate - origin) / size)`). The world maximum edge is closed and assigned to the final region and final valid cell. Origin belongs to region/cell `(0,0)`. Negative, beyond-world, NaN, and infinite coordinates are rejected; there is no wraparound or general clamping.

A sample reports the requested absolute position and the original/conditioned values of its owning L1 cell. No interpolation is performed. Adaptive nodes are separate observations with their own stable refined-cell IDs, absolute positions, and elevations; they do not imply a continuous fine-resolution surface.

## Chunks

Chunk keys address a square partition aligned to world origin. Bounds are `[min,max)` except for clipped closed maximum world edges. A sampling axis starts at the exact minimum, advances by integer multiples of requested spacing, then includes the exact maximum once. A shorter terminal interval is represented by the stored absolute coordinate. This avoids coordinate reconstruction and floating accumulation drift. Adjacent chunks derive shared boundary coordinates from the same integer chunk boundary. Sample count is checked before coordinate or elevation arrays are allocated. `ChunkConfig.maximumSamples` defaults to and cannot exceed the hard 1,000,000-sample limit.

A partial world-edge chunk stores its clipped bounds and exact terminal coordinates. Invalid zero/negative chunk dimensions or spacing are rejected by configuration validation. Out-of-world chunks are rejected; only the closed maximum world edge is accepted.
