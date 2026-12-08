# Computational stage contracts

## `RegionalElevationFieldBuilder`

- Input: immutable read access to `GeneratedWorld`; owned region bounds; integer cell spacing; two configured detail amplitudes.
- Output: `RegionalElevationField(parentElevationM, originalElevationM)`, both newly allocated primitive arrays in row-major `y` then `x` order.
- Determinism: retains the original coordinate arithmetic and exact calls to `HierarchyPhase3A.sampleParentElevation` and `sampleTerrain`; no parallelism or random calls.
- Mutation: builder creates and writes arrays; caller receives ownership and may continue mutation until result publication. No extra copy was added.
- Cost: two `DoubleArray(count)` allocations, same as the prior inline block.
- Physical semantics: sampling only; no qualification or conditioning policy.

## Remaining in `RegionalTerrainGenerator.generate`

Transfer ownership, source allocation, routes, drainage/conditioning, adaptive routing, lake operations, ledger, validation and result assembly are not yet extracted. Inputs remain the current method parameters. Their existing algorithm contracts are intentionally unchanged.
